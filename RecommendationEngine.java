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
import java.util.Set;

/**
 * RecommendationEngine — ML-only, pure ONNX pipeline.
 * ═══════════════════════════════════════════════════════════════════════
 * All diagnosis is driven by:
 *   OnnxInferenceEngine  — urgency + category classification
 *   IcdConditionLookup   — 2,444 ICD-11 conditions via keyword overlap
 *
 * mamasheria_db.json, KnowledgeBase, ConditionLookup, SymptomExtractor
 * are no longer used and have been removed.
 * ═══════════════════════════════════════════════════════════════════════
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

    /** Initialises ONNX models — call once from AppExecutors.io(). */
    public boolean initMl(Context context) {
        boolean ok = onnxEngine.init(context);
        Log.i(TAG, "ONNX init: " + (ok ? "OK" : "FAILED"));
        return ok;
    }

    public boolean isUsingMl() { return onnxEngine.isReady(); }
    public boolean isReady()   { return true; } // always ready — no DB dependency

    // ═══════════════════════════════════════════════════════════════════════
    // MAIN ENTRY POINT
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

        // Build combined input
        StringBuilder combined = new StringBuilder();
        if (freeText != null && !freeText.trim().isEmpty()) combined.append(freeText.trim());
        if (chipTags != null && !chipTags.isEmpty()) {
            if (combined.length() > 0) combined.append(" ");
            combined.append(String.join(" ", chipTags));
        }
        String inputText = combined.toString().trim();

        if (inputText.isEmpty()) {
            return buildValidationResult("Please describe your symptoms before analysing.");
        }

        // Basic off-topic check — reject clearly non-medical input
        if (isOffTopic(inputText)) {
            return buildValidationResult(
                    "Please describe physical symptoms related to your pregnancy. "
                    + "For example: headache, fever, swelling, fatigue.");
        }

        // Hard red-flag override — always fires before ONNX
        String redFlag = checkHardRedFlags(inputText);
        if (redFlag != null) {
            return buildRedFlagResult(redFlag, inputText);
        }

        // ONNX not yet ready — return a holding result
        if (!onnxEngine.isReady()) {
            return buildLoadingResult();
        }

        // Derive severity from input keywords
        String severity = deriveSeverity(inputText);

        // Run ONNX
        OnnxInferenceEngine.OnnxResult onnx = onnxEngine.infer(inputText, severity);
        Log.d(TAG, "ONNX: cat=" + onnx.topCategory()
                + " action=" + onnx.topAction()
                + " conf=" + onnx.actionConfidence());

        // ICD-11 keyword lookup across all categories weighted by ONNX
        List<IcdConditionLookup.ScoredIcdCondition> matches =
                icdLookup.lookup(inputText, onnx.categories, 5);

        if (matches.isEmpty()) {
            return buildNoMatchResult();
        }

        IcdConditionLookup.IcdCondition primary = matches.get(0).condition;

        // Severity: merge ONNX action with condition's own action
        Severity sev = IcdConditionLookup.mergedSeverity(onnx.topAction(), primary.actionStr);

        // Confidence from ONNX action model
        float confidence = Math.min(onnx.actionConfidence(), MAX_CONFIDENCE);

        // Build explanation
        String explanation = buildExplanation(primary, onnx, matches);

        // Build actions
        List<String> actions = buildActions(onnx.topAction(), sev, inputText);

        // Build alerts
        List<String> alerts = buildAlerts(sev, onnx.topCategory(), inputText);

        // Prognosis
        String prognosis = buildPrognosis(sev);

        return new AnalysisResult(
                primary.icd11Code,     // conditionId = ICD-11 code
                primary.title,
                sev,
                confidence,
                explanation,
                actions,
                alerts,
                prognosis,
                ENGINE_VERSION
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // BUILDERS
    // ═══════════════════════════════════════════════════════════════════════

    private String buildExplanation(IcdConditionLookup.IcdCondition primary,
                                    OnnxInferenceEngine.OnnxResult onnx,
                                    List<IcdConditionLookup.ScoredIcdCondition> matches) {
        StringBuilder sb = new StringBuilder();
        sb.append(primary.title);
        if (!primary.icd11Code.isEmpty()) sb.append(" (ICD-11: ").append(primary.icd11Code).append(")");

        String cat = primary.category.replace("_", " ");
        sb.append("\n\nCategory: ").append(cat.substring(0, 1).toUpperCase()).append(cat.substring(1));

        if (matches.size() > 1) {
            List<String> diffs = new ArrayList<>();
            for (int i = 1; i < Math.min(4, matches.size()); i++) {
                String t = matches.get(i).condition.title;
                if (!t.equals(primary.title)) diffs.add(t);
            }
            if (!diffs.isEmpty()) {
                sb.append("\n\nOther possible conditions to rule out: ")
                  .append(String.join(", ", diffs)).append(".");
            }
        }

        String action = onnx.topAction();
        if ("refer_now".equals(action)) {
            sb.append("\n\n⚠ This symptom pattern requires urgent assessment at a health facility.");
        } else if ("chw_review".equals(action)) {
            sb.append("\n\nYour Community Health Worker should assess these symptoms today.");
        }

        return sb.toString().trim();
    }

    private List<String> buildActions(String onnxAction, Severity severity, String text) {
        List<String> actions = new ArrayList<>();
        String lower = text.toLowerCase();

        if ("refer_now".equals(onnxAction) || severity == Severity.CRITICAL) {
            actions.add("Go to the nearest health facility immediately — do not wait.");
            actions.add("If you cannot walk, ask someone to carry you or call for transport.");
            actions.add("Tell the health worker your exact symptoms on arrival.");
            actions.add("Bring your ANC card or maternal health booklet.");
            actions.add("Someone should stay with you at all times.");
            actions.add("Linda Mama helpline: 0800 720 022 (free, 24 hours).");
        } else if ("chw_review".equals(onnxAction)) {
            actions.add("Visit your Community Health Worker today.");
            if (containsAny(lower, "fever","malaria","chills","sweating")) {
                actions.add("Take paracetamol 500mg to reduce fever — safe in pregnancy.");
                actions.add("Visit your CHW today — fever needs a malaria test.");
            }
            if (containsAny(lower, "nausea","vomiting","cannot eat")) {
                actions.add("Eat dry crackers before getting out of bed.");
                actions.add("Drink small sips of water frequently to avoid dehydration.");
            }
            actions.add("Drink at least 8 cups of clean water daily.");
            actions.add("Rest — avoid heavy lifting and strenuous work.");
            actions.add("Take your iron and folic acid tablets if you have them.");
            actions.add("If symptoms worsen, go to hospital the same day.");
            actions.add("Keep your next ANC appointment.");
        } else {
            actions.add("Rest as much as possible — let others help at home.");
            actions.add("Drink at least 8 cups of clean water daily.");
            actions.add("Take your iron and folic acid tablets every day.");
            actions.add("Monitor your symptoms for 24–48 hours.");
            actions.add("If symptoms do not improve, see a CHW or go to clinic.");
            actions.add("Keep your next ANC appointment.");
        }
        return actions;
    }

    private List<String> buildAlerts(Severity severity, String category, String inputText) {
        List<String> alerts = new ArrayList<>();

        if (severity == Severity.CRITICAL) {
            alerts.add("🚨 Go to a health facility or hospital IMMEDIATELY — do not wait.");
        }

        switch (category != null ? category : "") {
            case "obstetric":
                alerts.add("Fits or seizures at any time");
                alerts.add("Bleeding soaking more than one pad per hour");
                alerts.add("Severe headache that does not go away");
                alerts.add("Blurred vision or flashing lights");
                alerts.add("No fetal movement for 2+ hours");
                break;
            case "cardiovascular":
                alerts.add("Chest pain or tightness");
                alerts.add("Difficulty breathing at rest");
                alerts.add("Fainting or loss of consciousness");
                break;
            case "infectious":
                alerts.add("Fever above 39°C that does not come down");
                alerts.add("Confusion or difficulty waking up");
                alerts.add("Difficulty breathing");
                break;
            case "mental_health":
                alerts.add("Thoughts of harming yourself or your baby — tell someone immediately");
                break;
            default:
                alerts.add("Sudden severe pain anywhere");
                alerts.add("Loss of consciousness");
                break;
        }

        addIfAbsent(alerts, "Any vaginal bleeding — report immediately");
        addIfAbsent(alerts, "Baby stops moving or moves much less than usual");
        addIfAbsent(alerts, "Sudden severe headache with blurred vision");
        addIfAbsent(alerts, "Fits, seizures, or loss of consciousness");
        return alerts;
    }

    private String buildPrognosis(Severity severity) {
        switch (severity) {
            case CRITICAL:
                return "This condition requires immediate medical attention. Early intervention significantly "
                        + "improves outcomes for both mother and baby. Do not delay transport to a health facility.";
            case URGENT:
                return "With prompt care at a health facility, the outlook is good. "
                        + "Please attend a clinic or hospital today — do not wait until tomorrow.";
            case MODERATE:
                return "This condition can be managed with correct care and regular ANC visits. "
                        + "Monitor symptoms closely. If anything worsens, contact your CHW immediately.";
            default:
                return "Continue your regular ANC visits and maintain a healthy diet. "
                        + "Most pregnancy discomforts improve with rest and proper nutrition. "
                        + "Report any new or worsening symptoms to your CHW.";
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RED-FLAG OVERRIDE
    // ═══════════════════════════════════════════════════════════════════════

    private static final List<String[]> RED_FLAG_PATTERNS = Arrays.asList(
            new String[]{"eclampsia",          "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"seizure",             "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"fits",                "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"convuls",             "Eclampsia (fits/seizures in pregnancy)"},
            new String[]{"cord prolapse",       "Cord prolapse — emergency"},
            new String[]{"cord coming",         "Cord prolapse — emergency"},
            new String[]{"cord visible",        "Cord prolapse — emergency"},
            new String[]{"postpartum haemorrhage","Postpartum Haemorrhage"},
            new String[]{"heavy bleed",         "Postpartum Haemorrhage"},
            new String[]{"soaking pad",         "Postpartum Haemorrhage"},
            new String[]{"no fetal movement",   "Reduced fetal movement — urgent assessment"},
            new String[]{"baby not moving",     "Reduced fetal movement — urgent assessment"},
            new String[]{"baby not kicking",    "Reduced fetal movement — urgent assessment"}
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

        return new AnalysisResult(
                null, label, Severity.CRITICAL, 0.90f,
                "The symptoms you described indicate a life-threatening emergency. "
                        + "Immediate action is required — do not delay.",
                actions, alerts,
                "Outcomes depend entirely on speed of access to emergency care. "
                        + "Every minute matters. Go to hospital NOW.",
                ENGINE_VERSION
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // HOLDING / ERROR RESULTS
    // ═══════════════════════════════════════════════════════════════════════

    private AnalysisResult buildLoadingResult() {
        return new AnalysisResult(
                null, "Analysis Engine Loading", Severity.LOW, 0f,
                "The diagnostic model is still loading. Please wait a moment and try again.",
                Collections.singletonList("Please tap 'Analyse' again in a few seconds."),
                Collections.emptyList(), "", ENGINE_VERSION
        );
    }

    private AnalysisResult buildNoMatchResult() {
        List<String> actions = new ArrayList<>();
        actions.add("Describe your symptoms in more detail — include where the pain is, how long, and how severe.");
        actions.add("You can also tap the symptom chips above to add specific symptoms.");
        actions.add("If you are unsure, contact your Community Health Worker for guidance.");
        actions.add("Continue taking your iron and folic acid supplements daily.");

        List<String> alerts = new ArrayList<>();
        addUniversalAlerts(alerts);

        return new AnalysisResult(
                null, "Symptoms Not Matched", Severity.LOW, 0f,
                "The symptoms you described did not clearly match a specific condition. "
                        + "Please provide more detail or contact your CHW.",
                actions, alerts,
                "If symptoms are severe or you are worried, always seek care from a health facility.",
                ENGINE_VERSION
        );
    }

    private AnalysisResult buildValidationResult(String message) {
        return new AnalysisResult(
                null, "Input Needed", Severity.LOW, 0f, message,
                Collections.singletonList("Please describe your symptoms clearly."),
                Collections.emptyList(), "", ENGINE_VERSION
        );
    }

    private AnalysisResult buildErrorResult(String message) {
        return new AnalysisResult(
                null, "Analysis Error", Severity.LOW, 0f, message,
                Collections.singletonList("Please contact your Community Health Worker."),
                Collections.emptyList(), "", ENGINE_VERSION
        );
    }

    // ═══════════════════════════════════════════════════════════════════════
    // UTILITIES
    // ═══════════════════════════════════════════════════════════════════════

    private boolean isOffTopic(String text) {
        String lower = text.toLowerCase().trim();
        // Reject if text is very short and contains no symptom-like words
        if (lower.length() < 3) return true;
        // Known off-topic patterns
        String[] offTopicKeywords = {
                "politics","election","vote","president","government","divorce",
                "lawyer","court","football","cricket","stock","bitcoin","price of"
        };
        for (String kw : offTopicKeywords) if (lower.contains(kw)) return true;
        return false;
    }

    private String deriveSeverity(String text) {
        String lower = text.toLowerCase();
        if (containsAny(lower,"emergency","dying","unconscious","fitting","seizure",
                "collapsed","cannot breathe","stopped breathing")) return "emergency";
        if (containsAny(lower,"severe","very bad","intense","extreme",
                "terrible","worst","unbearable")) return "severe";
        if (containsAny(lower,"mild","slight","little","bit","minor")) return "mild";
        return "moderate";
    }

    private void addUniversalAlerts(List<String> alerts) {
        addIfAbsent(alerts, "Any vaginal bleeding — report immediately");
        addIfAbsent(alerts, "Baby stops moving or moves much less than usual");
        addIfAbsent(alerts, "Sudden severe headache with blurred vision");
        addIfAbsent(alerts, "Fits, seizures, or loss of consciousness");
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) if (text.contains(kw)) return true;
        return false;
    }

    private static void addIfAbsent(List<String> list, String item) {
        if (!list.contains(item)) list.add(item);
    }
}
