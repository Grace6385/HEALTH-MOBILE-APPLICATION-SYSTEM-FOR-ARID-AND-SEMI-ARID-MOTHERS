package com.example.healthmother.engine;

import android.content.Context;
import android.util.Log;

import com.example.healthmother.engine.knowledge.IcdConditionLookup;
import com.example.healthmother.model.AnalysisResult;
import com.example.healthmother.model.Severity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * RecommendationEngine — ML-only, pure ONNX pipeline.
 *
 * Explanation text, action steps and nutrition routing are exact Java ports
 * of infer.py:
 *   get_meaning()  → buildExplanation()
 *   get_steps()    → buildActions()
 *   get_nutrition() is handled by MlNutritionData (already ported)
 *
 * The mismatch between Python CLI output and the Android screen was caused
 * by the old buildActions() using a single generic chw_review list instead
 * of the symptom-specific overrides from get_steps(). This is now fixed.
 */
public final class RecommendationEngine {

    private static final String TAG            = "RecommendationEngine";
    private static final String ENGINE_VERSION = "mamasheria_onnx_v2.0";
    private static final float  MAX_CONFIDENCE = 0.95f;

    private final OnnxInferenceEngine onnxEngine;
    private final IcdConditionLookup  icdLookup;

    public RecommendationEngine(Context context) {
        this.onnxEngine = new OnnxInferenceEngine();
        this.icdLookup  = IcdConditionLookup.getInstance(context);
    }

    public boolean initMl(Context context) {
        boolean ok = onnxEngine.init(context);
        Log.i(TAG, "ONNX init: " + (ok ? "OK" : "FAILED"));
        return ok;
    }

    public boolean isUsingMl() { return onnxEngine.isReady(); }
    public boolean isReady()   { return true; }

    // ═══════════════════════════════════════════════════════════════════════
    // ENTRY POINT
    // ═══════════════════════════════════════════════════════════════════════

    public AnalysisResult analyse(String freeText, List<String> selectedChipTags) {
        try {
            return doAnalyse(freeText, selectedChipTags);
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error during analysis", e);
            return buildErrorResult("An internal error occurred. Please try again.");
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PIPELINE
    // ═══════════════════════════════════════════════════════════════════════

    private AnalysisResult doAnalyse(String freeText, List<String> chipTags) {

        StringBuilder combined = new StringBuilder();
        if (freeText != null && !freeText.trim().isEmpty()) combined.append(freeText.trim());
        if (chipTags != null && !chipTags.isEmpty()) {
            if (combined.length() > 0) combined.append(" ");
            combined.append(String.join(" ", chipTags));
        }
        String inputText = combined.toString().trim();

        if (inputText.isEmpty())
            return buildValidationResult("Please describe your symptoms before analysing.");
        if (isOffTopic(inputText))
            return buildValidationResult(
                    "Please describe physical symptoms related to your pregnancy. " +
                            "For example: headache, fever, swelling, fatigue.");

        // Hard red-flag override — always before ONNX
        String redFlag = checkHardRedFlags(inputText);
        if (redFlag != null) return buildRedFlagResult(redFlag, inputText);

        if (!onnxEngine.isReady()) return buildLoadingResult();

        String severity = deriveSeverity(inputText);

        OnnxInferenceEngine.OnnxResult onnx = onnxEngine.infer(inputText, severity);
        Log.d(TAG, "ONNX cat=" + onnx.topCategory() + " action=" + onnx.topAction()
                + " conf=" + onnx.actionConfidence());

        List<IcdConditionLookup.ScoredIcdCondition> matches =
                icdLookup.lookup(inputText, onnx.categories, 5);

        if (matches.isEmpty()) return buildNoMatchResult();

        IcdConditionLookup.IcdCondition primary = matches.get(0).condition;
        String conditionTitle = primary.title;

        Severity sev = IcdConditionLookup.mergedSeverity(onnx.topAction(), primary.actionStr);
        float confidence = Math.min(onnx.actionConfidence(), MAX_CONFIDENCE);

        // ── Exact ports of infer.py functions ──────────────────────────────
        String explanation = getMeaning(conditionTitle, onnx.topCategory(), inputText,
                matches, onnx);
        List<String> actions = getSteps(onnx.topAction(), conditionTitle, inputText);
        List<String> alerts  = getRedFlags(onnx.topCategory(), sev);
        String prognosis     = buildPrognosis(sev);

        return new AnalysisResult(
                primary.icd11Code, conditionTitle, sev, confidence,
                explanation, actions, alerts, prognosis, ENGINE_VERSION);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // get_meaning() — exact port of infer.py
    // Searches (condition_title + symptom_text) for keyword matches and
    // returns the specific clinical explanation text.
    // ═══════════════════════════════════════════════════════════════════════

    private String getMeaning(String conditionTitle,
                              String category,
                              String symptomText,
                              List<IcdConditionLookup.ScoredIcdCondition> matches,
                              OnnxInferenceEngine.OnnxResult onnx) {

        // symptomText only — conditionTitle may contain misleading clinical words
        String combined = symptomText.toLowerCase();

        // Return the meaning for the symptom keyword that appears EARLIEST
        // in the user's input. For single-symptom input this is identical
        // to before. For multi-symptom input ("back pain headache") this
        // returns the meaning for whichever symptom the user typed first.
        String meaning = findMeaningByPosition(combined, category);
        return meaning != null ? meaning : "";
    }

    /**
     * Finds the meaning whose keyword appears EARLIEST in the symptom text.
     * For "back pain headache", returns back pain meaning (back pain is first).
     * For "headache back pain", returns headache meaning (headache is first).
     */
    private String findMeaningByPosition(String symptomText, String category) {
        // Map each keyword to the meaning it triggers (same as findMeaning order)
        String[][] keywordMeanings = {
                {"malaria",           "Malaria is a blood infection spread by mosquito bites. In pregnancy it causes severe anaemia, premature birth and low birth weight."},
                {"anaemia",           "Anaemia means your blood lacks enough red blood cells to carry oxygen. This makes you feel tired and weak and can harm your baby."},
                {"anemia",            "Anaemia means your blood lacks enough red blood cells to carry oxygen. This makes you feel tired and weak and can harm your baby."},
                {"pre-eclampsia",     "Pre-eclampsia is dangerous high blood pressure in pregnancy. It can become eclampsia very quickly — this is a medical emergency."},
                {"preeclampsia",      "Pre-eclampsia is dangerous high blood pressure in pregnancy. It can become eclampsia very quickly — this is a medical emergency."},
                {"eclampsia",         "Eclampsia causes fits/seizures during pregnancy. This is life-threatening — go to hospital immediately."},
                {"postpartum",        "Heavy bleeding after delivery is a leading cause of maternal death. You need urgent medical help now."},
                {"depression",        "Postnatal depression is a real illness, not weakness. You need support and possibly treatment. You are not alone."},
                {"postnatal",         "Postnatal depression is a real illness, not weakness. You need support and possibly treatment. You are not alone."},
                {"tuberculosis",      "TB is a lung infection spread through the air. It can harm your baby if not treated. TB treatment is safe during pregnancy."},
                {" tb ",              "TB is a lung infection spread through the air. It can harm your baby if not treated. TB treatment is safe during pregnancy."},
                {"hiv",               "HIV in pregnancy can be managed with antiretroviral medicines. With correct treatment your baby will almost certainly be HIV-negative."},
                {"diabetes",          "Gestational diabetes means high blood sugar during pregnancy. It needs monitoring and diet control."},
                {"urinary tract infection", "A urinary tract infection (UTI) means bacteria have entered your bladder or kidneys. In pregnancy UTIs are dangerous — they can trigger premature labour. You need antibiotic treatment today."},
                {"uti",               "A urinary tract infection (UTI) means bacteria have entered your bladder or kidneys. In pregnancy UTIs are dangerous — they can trigger premature labour. You need antibiotic treatment today."},
                {"preterm labour",    "Contractions before 37 weeks mean your baby may be coming too early. Go to the nearest health facility NOW — do not wait."},
                {"preterm labor",     "Contractions before 37 weeks mean your baby may be coming too early. Go to the nearest health facility NOW — do not wait."},
                {"rupture of membranes", "Watery fluid leaking before your due date may mean your waters have broken. This increases infection risk. Go to hospital immediately."},
                {"waters broke",      "Watery fluid leaking before your due date may mean your waters have broken. This increases infection risk. Go to hospital immediately."},
                {"breast tenderness", "Breast tenderness is normal in pregnancy due to hormones. If one breast becomes red, hard and very painful with fever, see a health worker — this may be mastitis."},
                {"mastitis",          "Breast tenderness is normal in pregnancy due to hormones. If one breast becomes red, hard and very painful with fever, see a health worker — this may be mastitis."},
                {"frequent urination","Frequent urination is common in pregnancy. However if urination is also painful or burning, you may have a urinary tract infection which needs treatment."},
                {"upper abdominal",   "Pain in the upper right abdomen during pregnancy is a warning sign of HELLP syndrome or pre-eclampsia affecting the liver. Go to hospital immediately if severe."},
                {"abdominal pain",    "Abdominal pain in pregnancy must always be assessed. Severe constant pain can signal placental abruption, ectopic pregnancy or preterm labour — all emergencies."},
                {"stomach pain",      "Abdominal pain in pregnancy must always be assessed. Severe constant pain can signal placental abruption, ectopic pregnancy or preterm labour — all emergencies."},
                {"itching",           "Intense itching in pregnancy — especially on the hands and feet at night — can be a sign of obstetric cholestasis, a liver condition that can harm your baby."},
                {"yellow skin",       "Yellow skin or eyes in pregnancy (jaundice) indicates the liver is not working properly. Go to hospital today."},
                {"jaundice",          "Yellow skin or eyes in pregnancy (jaundice) indicates the liver is not working properly. Go to hospital today."},
                {"chest pain",        "Chest pain in pregnancy must always be taken seriously. It can indicate a pulmonary embolism which is life-threatening. Go to hospital immediately."},
                {"no fetal movement", "If your baby has stopped moving or is moving much less than usual, this is a medical emergency. Go to hospital immediately."},
                {"baby not kicking",  "Reduced fetal movement is always urgent. If fewer than 10 movements in 2 hours, go to hospital immediately."},
                {"baby not moving",   "Reduced fetal movement is always urgent. If fewer than 10 movements in 2 hours, go to hospital immediately."},
                {"haemorrhage",       "Haemorrhage means serious bleeding. In pregnancy this can be life-threatening. You need medical help urgently."},
                {"hemorrhage",        "Haemorrhage means serious bleeding. In pregnancy this can be life-threatening. You need medical help urgently."},
                {"bleeding",          "Bleeding during or after pregnancy is always serious. Even if it seems small, you must see a health worker today."},
                {"lightheadedness",   "Lightheadedness in pregnancy can be caused by anaemia, low blood pressure, or dehydration. Rest, drink water, and see your CHW."},
                {"lightheaded",       "Lightheadedness in pregnancy can be caused by anaemia, low blood pressure, or dehydration. Rest, drink water, and see your CHW."},
                {"swelling",          "Swelling of the feet, hands or face can be normal but can also be a sign of pre-eclampsia — high blood pressure dangerous for you and your baby."},
                {"nausea",            "Nausea and vomiting in pregnancy is common. If you cannot keep any food or water down, this needs treatment to protect you and your baby."},
                {"vomiting",          "Repeated vomiting causes dehydration which is dangerous. Drink small sips of water or ORS frequently and see your CHW if it does not improve."},
                {"dizziness",         "Dizziness during pregnancy is often caused by anaemia or low blood pressure. Stand up slowly, rest when dizzy, and take your iron tablets daily."},
                {"dizzy",             "Dizziness during pregnancy is often caused by anaemia or low blood pressure. Stand up slowly, rest when dizzy, and take your iron tablets daily."},
                {"back pain",         "Back pain is very common in pregnancy due to the weight of the growing baby. Rest, gentle movement, and warmth can help. Tell your CHW if pain is severe."},
                {"backache",          "Back pain is very common in pregnancy due to the weight of the growing baby. Rest, gentle movement, and warmth can help. Tell your CHW if pain is severe."},
                {"headache",          "Headaches in pregnancy can be normal but a severe headache with swelling or blurred vision is a warning sign of pre-eclampsia — go to hospital immediately."},
                {"head pain",         "Headaches in pregnancy can be normal but a severe headache with swelling or blurred vision is a warning sign of pre-eclampsia — go to hospital immediately."},
                {"fatigue",           "Extreme tiredness in pregnancy is often caused by anaemia. Eating iron-rich foods and taking your iron tablets daily will help."},
                {"tired",             "Extreme tiredness in pregnancy is often caused by anaemia. Eating iron-rich foods and taking your iron tablets daily will help."},
                {"fistula",           "A fistula is an opening between organs that should not be connected, usually caused by prolonged difficult labour. It needs surgical treatment."},
                {"blurred vision",    "Blurred vision in pregnancy — especially with headache or swelling — is a warning sign of pre-eclampsia. This is a medical emergency. Go to hospital immediately if your vision is disturbed."},
                {"blurry vision",     "Blurred vision in pregnancy — especially with headache or swelling — is a warning sign of pre-eclampsia. This is a medical emergency. Go to hospital immediately if your vision is disturbed."},
                {"vision",            "Changes in vision during pregnancy need urgent assessment. Blurred or disturbed vision can be a sign of pre-eclampsia or anaemia. See a health worker today."},
                {"breathless",        "Breathlessness in pregnancy can be caused by anaemia (low blood), fluid around the lungs, or a problem with the heart. Any breathlessness at rest or when doing simple tasks must be assessed by a health worker today."},
                {"difficulty breathing","Breathlessness in pregnancy can be caused by anaemia, fluid around the lungs, or a heart problem. Any breathlessness at rest must be assessed urgently."},
                {"shortness of breath","Breathlessness in pregnancy can be caused by anaemia, fluid around the lungs, or a heart problem. Any breathlessness at rest must be assessed urgently."},
                {"cannot breathe",    "Difficulty breathing in pregnancy is a medical emergency. Sit upright and call for help immediately."},
        };

        // Find the keyword that appears earliest in the symptom text
        int bestPos = Integer.MAX_VALUE;
        String bestMeaning = null;

        for (String[] km : keywordMeanings) {
            int pos = symptomText.indexOf(km[0]);
            if (pos != -1 && pos < bestPos) {
                bestPos = pos;
                bestMeaning = km[1];
            }
        }

        if (bestMeaning != null) return bestMeaning;

        // Category fallback
        return findMeaning(symptomText, category);
    }

    /**
     * Mirrors the CONDITION_MEANINGS + EXTENDED_MEANINGS lookup in infer.py.
     * Searches combined (condition + symptom text) for the first matching key.
     */
    private String findMeaning(String combined, String category) {
        // CONDITION_MEANINGS (from infer.py)
        if (combined.contains("malaria"))
            return "Malaria is a blood infection spread by mosquito bites. In pregnancy it causes severe anaemia, premature birth and low birth weight.";
        if (combined.contains("anaemia") || combined.contains("anemia"))
            return "Anaemia means your blood lacks enough red blood cells to carry oxygen. This makes you feel tired and weak and can harm your baby.";
        if (combined.contains("pre-eclampsia") || combined.contains("preeclampsia"))
            return "Pre-eclampsia is dangerous high blood pressure in pregnancy. It can become eclampsia (fits/seizures) very quickly — this is a medical emergency.";
        if (combined.contains("eclampsia"))
            return "Eclampsia causes fits/seizures during pregnancy. This is life-threatening — go to hospital immediately.";
        if (combined.contains("postpartum"))
            return "Heavy bleeding after delivery is a leading cause of maternal death. You need urgent medical help now.";
        if (combined.contains("depression") || combined.contains("postnatal"))
            return "Postnatal depression is a real illness, not weakness. You need support and possibly treatment. You are not alone.";
        if (combined.contains("tuberculosis") || combined.contains(" tb "))
            return "TB is a lung infection spread through the air. It can harm your baby if not treated. TB treatment is safe during pregnancy and provided free at health facilities.";
        if (combined.contains("hiv"))
            return "HIV in pregnancy can be managed with antiretroviral medicines. With correct treatment your baby will almost certainly be HIV-negative.";
        if (combined.contains("diabetes"))
            return "Gestational diabetes means high blood sugar during pregnancy. It needs monitoring and diet control.";

        // EXTENDED_MEANINGS (from infer.py)
        if (combined.contains("urinary tract infection") || combined.contains("uti"))
            return "A urinary tract infection (UTI) means bacteria have entered your bladder or kidneys. In pregnancy UTIs are dangerous because they can spread to the kidneys and trigger premature labour. You need antibiotic treatment from a health worker today. Drink at least 10 cups of water daily.";
        if (combined.contains("preterm labour") || combined.contains("preterm labor"))
            return "Contractions before 37 weeks of pregnancy mean your baby may be coming too early. A premature baby has underdeveloped lungs and brain and needs hospital care immediately. Go to the nearest health facility NOW — do not wait to see if contractions stop.";
        if (combined.contains("rupture of membranes") || combined.contains("waters broke"))
            return "Watery fluid leaking from your vagina before your due date may mean your waters have broken early. This is serious because it increases the risk of infection reaching your baby. Go to hospital immediately.";
        if (combined.contains("breast tenderness") || combined.contains("mastitis"))
            return "Breast tenderness is normal in pregnancy due to hormones. If one breast becomes red, hard and very painful with fever, see a health worker immediately — this may be mastitis.";
        if (combined.contains("frequent urination"))
            return "Frequent urination is common in pregnancy because your growing uterus presses on the bladder. However if urination is also painful or burning, you may have a urinary tract infection which needs treatment.";
        if (combined.contains("upper abdominal"))
            return "Pain in the upper right abdomen during pregnancy is a warning sign of HELLP syndrome or pre-eclampsia affecting the liver. This is a medical emergency. Go to hospital immediately if pain is severe.";
        if (combined.contains("abdominal pain") || combined.contains("stomach pain"))
            return "Abdominal pain in pregnancy must always be assessed. Severe constant pain can signal placental abruption, ectopic pregnancy or preterm labour — all of which are emergencies. Do not wait to see if it improves.";
        if (combined.contains("itching"))
            return "Intense itching in pregnancy — especially on the hands and feet at night — can be a sign of obstetric cholestasis, a liver condition that can harm your baby. This must be assessed by a health worker.";
        if (combined.contains("yellow skin") || combined.contains("jaundice"))
            return "Yellow skin or eyes in pregnancy (jaundice) indicates the liver is not working properly. This can be caused by hepatitis, obstetric cholestasis or severe pre-eclampsia. Go to hospital today.";
        if (combined.contains("chest pain"))
            return "Chest pain in pregnancy must always be taken seriously. It can indicate a pulmonary embolism (blood clot in the lung) which is life-threatening, or severe anaemia, or heart problems. Go to hospital immediately.";
        if (combined.contains("no fetal movement") || combined.contains("baby not kicking") || combined.contains("baby not moving"))
            return "If your baby has stopped moving or is moving much less than usual, this is a medical emergency. Go to hospital immediately for a fetal heart rate check. Do not wait.";
        if (combined.contains("haemorrhage") || combined.contains("hemorrhage"))
            return "Haemorrhage means serious bleeding. In pregnancy this can be life-threatening for both mother and baby. You need medical help urgently.";
        if (combined.contains("bleeding"))
            return "Bleeding during or after pregnancy is always serious. Even if it seems small, you must see a health worker today.";
        if (combined.contains("lightheadedness") || combined.contains("lightheaded"))
            return "Lightheadedness or dizziness in pregnancy can be caused by anaemia, low blood pressure, or dehydration. Rest, drink water, and see your CHW.";
        if (combined.contains("swelling"))
            return "Swelling of the feet, hands or face in pregnancy can be normal but can also be a sign of pre-eclampsia — high blood pressure that is dangerous for you and your baby.";
        if (combined.contains("nausea"))
            return "Nausea and vomiting in pregnancy is common, especially in the first trimester. If you cannot keep any food or water down, this needs treatment to protect you and your baby.";
        if (combined.contains("vomiting"))
            return "Repeated vomiting in pregnancy causes dehydration which is dangerous. Drink small sips of water or ORS frequently and see your CHW if it does not improve.";
        if (combined.contains("dizziness") || combined.contains("dizzy"))
            return "Dizziness during pregnancy is often caused by anaemia or low blood pressure. Stand up slowly, rest when dizzy, and take your iron tablets daily.";
        if (combined.contains("back pain") || combined.contains("backache"))
            return "Back pain is very common in pregnancy due to the weight of the growing baby. Rest, gentle movement, and warmth can help. Tell your CHW if pain is severe.";
        if (combined.contains("headache") || combined.contains("head pain"))
            return "Headaches in pregnancy can be normal but a severe headache with swelling or blurred vision is a warning sign of pre-eclampsia — go to hospital immediately.";
        if (combined.contains("fatigue") || combined.contains("tired"))
            return "Extreme tiredness in pregnancy is often caused by anaemia. Eating iron-rich foods and taking your iron tablets daily will help.";
        if (combined.contains("fistula"))
            return "A fistula is an opening between organs that should not be connected, usually caused by prolonged difficult labour. It causes leaking and needs surgical treatment.";

        // Category fallback meanings
        switch (category != null ? category : "") {
            case "obstetric":       return "This condition is related to your pregnancy. Your health and your baby's health depend on getting the right care. See a health worker promptly.";
            case "mental_health":   return "Your feelings and mental health are just as important as your physical health. Postnatal mental health conditions are real illnesses that respond well to support and treatment.";
            case "infectious":      return "This appears to be an infection. Infections during pregnancy need prompt treatment to protect both you and your baby.";
            case "nutritional":     return "Your body needs extra nutrients during pregnancy. Eating the right foods and taking supplements will help you and your baby grow strong.";
            case "haematological":  return "Your symptoms may be related to anaemia or a blood condition. In pregnancy your body needs 3x more iron than normal. Take your iron tablets daily and eat iron-rich foods like moringa, liver and omena.";
            case "cardiovascular":  return "This involves your heart or blood vessels. During pregnancy your heart works harder than usual. Any chest pain, palpitations or breathlessness needs assessment.";
            case "gastrointestinal":return "This is a digestive system condition. Keeping yourself hydrated and nourished is especially important during pregnancy.";
            case "neonatal":        return "This condition relates to your newborn baby. Newborns need close monitoring in their first weeks of life.";
            default:                return "Your symptoms suggest a health condition that needs assessment. A health worker can examine you properly and give the right treatment.";
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // get_steps() — exact port of infer.py
    //
    // Logic:
    //   1. Determine base step type (bleeding / eclampsia / fever / mental_health / default)
    //   2. Check symptom text for specific overrides — if found, return those INSTEAD
    //   3. Otherwise return the base steps from ACTION_STEPS
    // ═══════════════════════════════════════════════════════════════════════

    private List<String> getSteps(String action,
                                  String conditionTitle,
                                  String symptomText) {

        String st = symptomText.toLowerCase();

        // ── Step 1: symptom-specific steps from user input FIRST ──────────
        // Uses ONLY the raw symptom text — never conditionTitle.
        // This ensures "back pain + headache" always returns steps that match
        // the first specific symptom found in what the user typed, not what
        // the ICD condition title says.
        List<String> extra = getExtraSteps(st);
        if (!extra.isEmpty()) return extra;

        // ── Step 2: base step type from symptom text only ─────────────────
        // Only use conditionTitle as a tiebreaker when no specific symptom
        // keyword is matched — and only for action-level routing (bleeding,
        // eclampsia, fever, mental_health), not for condition meaning.
        String stype = "default";
        if (containsAny(st, "bleed","haemorrhage","hemorrhage"))              stype = "bleeding";
        else if (containsAny(st, "eclampsia","seizure","fits","convuls"))     stype = "eclampsia";
        else if (containsAny(st, "fever","malaria","infect","chills","sweating")) stype = "fever";
        else if (containsAny(st, "depress","anxiety","bonding","sadness","crying","mental")) stype = "mental_health";

        // ── Step 3: base steps from ACTION_STEPS ──────────────────────────
        return getBaseSteps(action, stype);
    }

    /**
     * Mirrors the "extra" section of get_steps().
     * Returns non-empty list when a specific symptom keyword is matched.
     */
    private List<String> getExtraSteps(String st) {

        // Blurred vision — pre-eclampsia warning sign
        if (containsAny(st, "blurred vision","blurry vision","vision blurred","blurred"))
            return steps(
                    "Go to hospital or health facility today — do not wait",
                    "Blurred vision in pregnancy is a warning sign of pre-eclampsia",
                    "Lie down and rest — avoid bright lights",
                    "Do NOT drive yourself — ask someone to take you",
                    "Note when the vision problem started and if you also have headache or swelling",
                    "Call 0800 720 022 (Linda Mama) for guidance"
            );

        // Breathlessness — needs urgent assessment
        if (containsAny(st, "breathless","difficulty breathing","cannot breathe","shortness of breath"))
            return steps(
                    "Sit upright — do not lie flat, this makes breathlessness worse",
                    "Visit your CHW or health facility today — breathlessness needs assessment",
                    "Rest completely — avoid any physical exertion",
                    "Loosen any tight clothing around your chest or waist",
                    "If breathlessness is sudden or severe, go to hospital immediately",
                    "Call 0800 720 022 (Linda Mama) if breathlessness is getting worse quickly"
            );

        // Bleeding — highest priority, always specific steps regardless of action level
        if (containsAny(st, "bleeding","bleed","haemorrhage","hemorrhage","heavy blood",
                "blood soaking","soaking pad"))
            return steps(
                    "Lie down and raise your legs above the level of your heart",
                    "Apply firm pressure with a clean cloth — do not remove it",
                    "Call 0800 720 022 (Linda Mama) immediately — free, 24 hours",
                    "Go to hospital NOW — do not wait to see if it slows",
                    "Do NOT take any medicines without being told to by a health worker",
                    "Someone must stay with you at all times until you reach the hospital"
            );

        if (containsAny(st, "swelling","oedema","edema","swollen feet","swollen hands"))
            return steps(
                    "Lie down and elevate your feet above the level of your heart for 30 minutes, 3 times a day",
                    "Avoid standing for long periods",
                    "Remove tight shoes or clothing",
                    "Avoid adding extra salt to your food",
                    "If face and hands also swell suddenly, go to hospital immediately — this may be pre-eclampsia"
            );

        if (containsAny(st, "nausea","vomiting","cannot eat","vomit"))
            return steps(
                    "Eat small amounts every 1–2 hours instead of big meals",
                    "Avoid greasy, spicy, or strong-smelling foods",
                    "Drink small sips of water or ORS solution frequently — do not wait until thirsty",
                    "Try dry crackers or plain biscuits in the morning before getting out of bed",
                    "Ginger tea (tangawizi) can help reduce nausea — boil fresh ginger in water",
                    "If you cannot keep any fluid down for 6+ hours, go to hospital immediately"
            );

        if (containsAny(st, "dizziness","lightheaded","dizzy","faint"))
            return steps(
                    "Sit or lie down immediately when you feel dizzy — do not stand up suddenly",
                    "Stand up slowly from sitting or lying position",
                    "Drink a glass of water immediately",
                    "Eat something small — low blood sugar can cause dizziness",
                    "Avoid standing in the sun or hot environments",
                    "Take your iron tablets daily — anaemia is a common cause of dizziness in pregnancy"
            );

        if (containsAny(st, "contraction","preterm","waters broke","watery discharge",
                "leaking fluid","rupture of membranes"))
            return steps(
                    "Go to the nearest health facility immediately — do not wait",
                    "Lie down on your LEFT side while waiting for transport — do not walk around",
                    "Do NOT push or bear down under any circumstances",
                    "Time how far apart the contractions are and tell the health worker",
                    "Bring your ANC card to the hospital",
                    "Call 0800 720 022 (Linda Mama) for guidance while travelling to hospital"
            );

        if (containsAny(st, "back pain","back ache","lower back"))
            return steps(
                    "Rest lying on your left side with a pillow between your knees",
                    "Apply a warm cloth to the painful area — not hot",
                    "Do gentle stretching — slowly arch and flatten your back",
                    "Avoid lifting heavy objects",
                    "Wear flat shoes — high heels worsen back pain in pregnancy",
                    "If pain is severe or spreads to your legs, see your CHW today"
            );

        if (containsAny(st, "fatigue","weakness","tired","pale","pallor"))
            return steps(
                    "Take your iron and folic acid tablets every day without missing",
                    "Rest during the hottest part of the day",
                    "Eat iron-rich foods at every meal — see the nutrition guide below",
                    "Drink vitamin C foods with iron foods — this doubles iron absorption",
                    "Avoid drinking tea or coffee with meals — they block iron absorption",
                    "Get tested for anaemia at your next ANC visit"
            );

        if (containsAny(st, "fits","seizure","convuls","eclampsia"))
            return steps(
                    "Lay the woman on her LEFT side to prevent choking",
                    "Do NOT put anything in her mouth during a seizure",
                    "Protect her head from hard surfaces",
                    "Go to hospital immediately after the seizure stops",
                    "Note the time and duration of the seizure",
                    "Give magnesium sulphate if a trained health worker is present"
            );

        // headache — only if NOT accompanied by fits/seizure/blurred vision
        if (containsAny(st, "headache","head pain")
                && !containsAny(st, "fits","seizure","blurred"))
            return steps(
                    "Rest in a cool, quiet, dark room",
                    "Drink 2 glasses of water immediately — dehydration causes headache",
                    "Take paracetamol 500mg if pain is severe (safe in pregnancy)",
                    "Do NOT take aspirin or ibuprofen — not safe in pregnancy",
                    "If headache is severe and does not improve, or comes with swelling or blurred vision, go to hospital immediately — this may be pre-eclampsia"
            );

        if (containsAny(st, "urination burning","burning urin","frequent urin",
                "urinary","uti","bladder"))
            return steps(
                    "Drink at least 10 cups of clean water today — start immediately",
                    "Visit your CHW today for antibiotic treatment — UTI in pregnancy must be treated",
                    "Do NOT hold urine — go to the toilet as soon as you feel the urge",
                    "Wipe from front to back after using the toilet to prevent bacteria spreading",
                    "Avoid tea, coffee and sugary drinks — they worsen bladder irritation",
                    "If you develop fever, chills or back pain, go to hospital immediately — the infection may have reached your kidneys"
            );

        if (containsAny(st, "breast tenderness","breast pain","breast sore","mastitis"))
            return steps(
                    "Wear a supportive bra day and night — this reduces discomfort significantly",
                    "Apply a warm clean cloth to the breast for 10 minutes to relieve pain",
                    "If breastfeeding, continue feeding — stopping makes mastitis worse",
                    "Gently massage the breast toward the nipple if you feel a hard lump",
                    "If one breast becomes red, very hard and you develop fever, go to hospital immediately — this is mastitis which needs antibiotics",
                    "This tenderness is caused by pregnancy hormones and is completely normal"
            );

        if (containsAny(st, "stomach pain","abdominal pain","stomach cramp","belly pain"))
            return steps(
                    "Note exactly where the pain is — upper, lower, left or right side",
                    "Note if the pain is constant or comes and goes",
                    "Rest and drink water",
                    "Take paracetamol 500mg if pain is severe — safe in pregnancy",
                    "Go to hospital immediately if pain is severe, constant or comes with bleeding, fever or vomiting",
                    "Do NOT take ibuprofen or aspirin — not safe in pregnancy"
            );

        if (containsAny(st, "no fetal movement","baby not kicking","baby not moving","reduced movement"))
            return steps(
                    "Go to hospital immediately — do not wait",
                    "Do not eat or drink waiting to feel movement — go now",
                    "Time how long since you last felt movement",
                    "The health worker will check the baby heartbeat with a machine",
                    "This is always urgent — better to check and find all is well than to wait"
            );

        if (containsAny(st, "itching","itch all over","itching hands feet","cholestasis"))
            return steps(
                    "See your CHW or health worker today — do not wait",
                    "Avoid hot baths and showers — heat worsens itching",
                    "Wear loose cotton clothing",
                    "Do not scratch — it damages the skin and worsens itching",
                    "Ask the health worker to check your liver function — a blood test is needed",
                    "Avoid oily and spicy foods which can worsen liver symptoms"
            );

        if (containsAny(st, "yellow skin","yellow eyes","jaundice","liver"))
            return steps(
                    "Go to hospital today — yellowing needs a blood test to find the cause",
                    "Rest completely — do not do heavy work",
                    "Avoid all alcohol completely",
                    "Eat light easily digestible foods — thin porridge, boiled vegetables",
                    "Do not take any traditional herbal medicines — they can damage the liver further",
                    "Tell the health worker about all medicines you are taking"
            );

        if (containsAny(st, "chest pain","difficulty breathing","cannot breathe")
                && !containsAny(st, "cough","cold"))
            return steps(
                    "Go to hospital immediately — chest pain in pregnancy is always serious",
                    "Sit upright — do not lie flat",
                    "Call 0800 720 022 while travelling to hospital",
                    "Do not drive yourself — ask someone to take you",
                    "Loosen any tight clothing around your chest",
                    "Tell the health worker when the pain started and if it spreads to your arm or jaw"
            );

        if (containsAny(st, "leg swelling one","one leg swollen","one leg pain","leg redness warmth"))
            return steps(
                    "Go to hospital immediately — one swollen painful leg may be a blood clot",
                    "Do not massage or rub the leg — this can dislodge the clot",
                    "Keep the leg elevated while waiting for transport",
                    "Do not walk long distances",
                    "This is an emergency — blood clots in pregnancy can move to the lungs"
            );

        return Collections.emptyList(); // no specific match — use base steps
    }

    /**
     * Mirrors the ACTION_STEPS base bank in infer.py.
     */
    private List<String> getBaseSteps(String action, String stype) {
        if ("refer_now".equals(action)) {
            if ("bleeding".equals(stype))
                return steps(
                        "Lie down and raise your legs above your heart",
                        "Apply firm pressure with a clean cloth — do not remove it",
                        "Go to hospital NOW — this is life-threatening",
                        "Call 0800 720 022 while travelling",
                        "If misoprostol was given by a CHW, take it now"
                );
            if ("eclampsia".equals(stype))
                return steps(
                        "Lay the woman on her LEFT side to prevent choking",
                        "Do NOT put anything in her mouth during a seizure",
                        "Protect her head from hard surfaces",
                        "Go to hospital immediately after the seizure stops",
                        "Note the time and duration of the seizure"
                );
            return steps( // refer_now default
                    "Go to the nearest health facility immediately — do not wait",
                    "If you cannot walk, ask someone to carry you or call for transport",
                    "Tell the health worker your exact symptoms on arrival",
                    "Bring your ANC card / maternal health booklet",
                    "Someone should stay with you at all times",
                    "Linda Mama helpline: 0800 720 022 (free, 24hr)"
            );
        }

        if ("chw_review".equals(action)) {
            if ("fever".equals(stype))
                return steps(
                        "Take paracetamol 500mg to reduce fever (safe in pregnancy)",
                        "Sponge your body with cool water",
                        "Drink extra fluids — water, soup, or ORS solution",
                        "Visit your CHW today — fever needs malaria testing",
                        "Do NOT take aspirin or ibuprofen in pregnancy",
                        "If fever is very high or you have fits, go to hospital immediately"
                );
            if ("mental_health".equals(stype))
                return steps(
                        "Talk to someone you trust — do not keep feelings inside",
                        "Ask family to help with the baby so you can rest",
                        "Eat regular meals and sleep when the baby sleeps",
                        "Visit your CHW — they can connect you to support",
                        "Postnatal depression is an illness, not your fault",
                        "If you feel like harming yourself or your baby, tell someone immediately"
                );
            return steps( // chw_review default
                    "Visit your Community Health Worker today",
                    "Drink at least 8 cups of clean water daily",
                    "Rest — avoid heavy lifting and strenuous work",
                    "Eat small frequent meals — do not skip meals",
                    "Take your iron and folic acid tablets if you have them",
                    "If symptoms worsen, go to hospital the same day",
                    "Keep your next ANC appointment"
            );
        }

        // self_care default
        return steps(
                "Rest as much as possible — let others help at home",
                "Drink at least 8 cups of clean water daily",
                "Eat nutritious foods — see the nutrition guide below",
                "Take your iron and folic acid tablets every day",
                "Monitor your symptoms for 24–48 hours",
                "If symptoms do not improve, see a CHW or go to clinic",
                "Keep your next ANC appointment"
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RED FLAGS — mirrors infer.py RED_FLAGS dict
    // ═══════════════════════════════════════════════════════════════════════

    private List<String> getRedFlags(String category, Severity severity) {
        List<String> alerts = new ArrayList<>();

        if (severity == Severity.CRITICAL)
            alerts.add("🚨 Go to a health facility or hospital IMMEDIATELY — do not wait.");

        switch (category != null ? category : "") {
            case "obstetric":
                alerts.add("Fits or seizures at any time");
                alerts.add("Unconsciousness or sudden confusion");
                alerts.add("Bleeding soaking more than one pad per hour");
                alerts.add("Severe headache that does not go away");
                alerts.add("Blurred vision or flashing lights");
                alerts.add("No fetal movement for 2+ hours");
                alerts.add("Severe upper abdominal pain");
                break;
            case "cardiovascular":
                alerts.add("Chest pain or tightness");
                alerts.add("Difficulty breathing at rest");
                alerts.add("Fainting or loss of consciousness");
                alerts.add("Very rapid or irregular heartbeat");
                alerts.add("Severe headache with face/hand swelling");
                break;
            case "infectious":
                alerts.add("Fever above 39°C that does not come down");
                alerts.add("Confusion or difficulty waking up");
                alerts.add("Difficulty breathing");
                alerts.add("No urine for 8+ hours");
                alerts.add("Blood in urine or stools");
                alerts.add("Seizures with fever");
                break;
            case "nutritional":
                alerts.add("Severe weakness — cannot stand up");
                alerts.add("Severe swelling of face and hands");
                alerts.add("Unconsciousness or confusion");
                alerts.add("Heart racing at rest");
                break;
            case "mental_health":
                alerts.add("Thoughts of harming yourself or your baby — tell someone immediately");
                alerts.add("Hearing or seeing things that are not there");
                alerts.add("Complete inability to care for yourself or baby");
                alerts.add("Extreme agitation");
                break;
            case "gastrointestinal":
                alerts.add("Blood in vomit or stool");
                alerts.add("Severe dehydration — no urine, very dark urine");
                alerts.add("Cannot keep any fluid down for 6+ hours");
                alerts.add("Severe abdominal pain");
                break;
            default:
                alerts.add("Loss of consciousness");
                alerts.add("Seizures");
                alerts.add("Difficulty breathing");
                alerts.add("Severe pain anywhere");
                alerts.add("High fever with stiff neck");
                break;
        }

        addIfAbsent(alerts, "Any vaginal bleeding — report immediately");
        addIfAbsent(alerts, "Baby stops moving or moves much less than usual");
        addIfAbsent(alerts, "Sudden severe headache with blurred vision");
        addIfAbsent(alerts, "Fits, seizures, or loss of consciousness");
        return alerts;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RED-FLAG HARD OVERRIDE
    // ═══════════════════════════════════════════════════════════════════════

    private static final List<String[]> RED_FLAG_PATTERNS = Arrays.asList(
            new String[]{"eclampsia",            "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"seizure",              "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"fits",                 "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"convuls",              "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"cord prolapse",        "Cord prolapse — emergency"},
            new String[]{"cord coming",          "Cord prolapse — emergency"},
            new String[]{"cord visible",         "Cord prolapse — emergency"},
            new String[]{"postpartum haemorrhage","Postpartum Haemorrhage"},
            new String[]{"heavy bleed",          "Postpartum Haemorrhage"},
            new String[]{"soaking pad",          "Postpartum Haemorrhage"},
            new String[]{"no fetal movement",    "Reduced fetal movement — urgent assessment"},
            new String[]{"baby not moving",      "Reduced fetal movement — urgent assessment"},
            new String[]{"baby not kicking",     "Reduced fetal movement — urgent assessment"}
    );

    private String checkHardRedFlags(String text) {
        String lower = text.toLowerCase();
        for (String[] p : RED_FLAG_PATTERNS) if (lower.contains(p[0])) return p[1];
        return null;
    }

    private AnalysisResult buildRedFlagResult(String label, String inputText) {
        List<String> actions = new ArrayList<>();
        actions.add("🚨 Go to the nearest health facility or hospital IMMEDIATELY.");
        actions.add("Do NOT wait — this is a medical emergency.");
        actions.add("Call 0800 720 022 (Linda Mama, free, 24 hours).");
        actions.add("Someone must stay with you until help arrives.");
        actions.add("Bring your ANC card or maternal health booklet.");
        if (containsAny(inputText.toLowerCase(), "eclampsia","seizure","fits","convuls")) {
            actions.add("Lay the patient on her LEFT side to prevent choking.");
            actions.add("Do NOT put anything in her mouth during a seizure.");
        }
        List<String> alerts = new ArrayList<>();
        alerts.add("This is a life-threatening emergency requiring immediate hospital care.");
        addUniversalAlerts(alerts);
        return new AnalysisResult(null, label, Severity.CRITICAL, 0.90f,
                "The symptoms you described indicate a life-threatening emergency. " +
                        "Immediate action is required — do not delay.",
                actions, alerts,
                "Outcomes depend entirely on speed of access to emergency care. " +
                        "Every minute matters. Go to hospital NOW.", ENGINE_VERSION);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PROGNOSIS
    // ═══════════════════════════════════════════════════════════════════════

    private String buildPrognosis(Severity severity) {
        switch (severity) {
            case CRITICAL:
                return "This condition requires immediate medical attention. Early intervention " +
                        "significantly improves outcomes for both mother and baby. Do not delay.";
            case URGENT:
                return "With prompt care at a health facility, the outlook is good. " +
                        "Please attend a clinic or hospital today — do not wait until tomorrow.";
            case MODERATE:
                return "This condition can be managed with correct care and regular ANC visits. " +
                        "Monitor symptoms closely. If anything worsens, contact your CHW immediately.";
            default:
                return "Continue your regular ANC visits and maintain a healthy diet. " +
                        "Most pregnancy discomforts improve with rest and proper nutrition. " +
                        "Report any new or worsening symptoms to your CHW.";
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // UTILITY
    // ═══════════════════════════════════════════════════════════════════════

    private static List<String> steps(String... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) if (text.contains(kw)) return true;
        return false;
    }

    private static void addIfAbsent(List<String> list, String item) {
        if (!list.contains(item)) list.add(item);
    }

    private void addUniversalAlerts(List<String> alerts) {
        addIfAbsent(alerts, "Any vaginal bleeding — report immediately");
        addIfAbsent(alerts, "Baby stops moving or moves much less than usual");
        addIfAbsent(alerts, "Sudden severe headache with blurred vision");
        addIfAbsent(alerts, "Fits, seizures, or loss of consciousness");
    }

    private boolean isOffTopic(String text) {
        String lower = text.toLowerCase().trim();
        if (lower.length() < 3) return true;
        for (String kw : new String[]{"politics","election","vote","president",
                "government","divorce","lawyer","court","football","cricket",
                "stock","bitcoin","price of"})
            if (lower.contains(kw)) return true;
        return false;
    }

    private String deriveSeverity(String text) {
        String lower = text.toLowerCase();
        if (containsAny(lower,"emergency","dying","unconscious","fitting","seizure",
                "collapsed","cannot breathe","stopped breathing")) return "emergency";
        if (containsAny(lower,"severe","very bad","intense","extreme",
                "terrible","worst","unbearable")) return "severe";
        if (containsAny(lower,"mild","slight","little","minor")) return "mild";
        return "moderate";
    }

    private AnalysisResult buildLoadingResult() {
        return new AnalysisResult(null, "Analysis Engine Loading", Severity.LOW, 0f,
                "The diagnostic model is still loading. Please wait a moment and try again.",
                Collections.singletonList("Please tap 'Analyse' again in a few seconds."),
                Collections.emptyList(), "", ENGINE_VERSION);
    }

    private AnalysisResult buildNoMatchResult() {
        List<String> actions = new ArrayList<>();
        actions.add("Describe your symptoms in more detail — include where the pain is, how long, and how severe.");
        actions.add("You can also tap the symptom chips above to add specific symptoms.");
        actions.add("If you are unsure, contact your Community Health Worker for guidance.");
        actions.add("Continue taking your iron and folic acid supplements daily.");
        List<String> alerts = new ArrayList<>();
        addUniversalAlerts(alerts);
        return new AnalysisResult(null, "Symptoms Not Matched", Severity.LOW, 0f,
                "The symptoms you described did not clearly match a specific condition. " +
                        "Please provide more detail or contact your CHW.",
                actions, alerts,
                "If symptoms are severe or you are worried, always seek care from a health facility.",
                ENGINE_VERSION);
    }

    private AnalysisResult buildValidationResult(String message) {
        return new AnalysisResult(null, "Input Needed", Severity.LOW, 0f, message,
                Collections.singletonList("Please describe your symptoms clearly."),
                Collections.emptyList(), "", ENGINE_VERSION);
    }

    private AnalysisResult buildErrorResult(String message) {
        return new AnalysisResult(null, "Analysis Error", Severity.LOW, 0f, message,
                Collections.singletonList("Please contact your Community Health Worker."),
                Collections.emptyList(), "", ENGINE_VERSION);
    }
}