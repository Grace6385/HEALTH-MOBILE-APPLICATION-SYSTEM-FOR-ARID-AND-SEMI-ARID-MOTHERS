package com.example.healthmother.engine.knowledge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * MlNutritionData
 * ═══════════════════════════════════════════════════════════════════════
 * Complete nutrition guide embedded from the MamaSheria ML model
 * (infer.py NUTRITION_GUIDE + get_nutrition() logic).
 *
 * All ASAL-sourced foods, avoidance lists, and daily meal plans are
 * derived entirely from the ML model — no JSON database required.
 *
 * Usage:
 *   MlNutritionData.NutritionResult r =
 *       MlNutritionData.resolve(conditionName, category, symptomText);
 *   r.foods      → List<FoodLookup.FoodItem>
 *   r.avoidance  → List<AvoidanceLookup.AvoidItem>
 *   r.mealPlan   → List<MealPlanner.MealSlot>
 *   r.rationale  → String
 * ═══════════════════════════════════════════════════════════════════════
 */
public final class MlNutritionData {

    // ── Result type ───────────────────────────────────────────────────────
    public static final class NutritionResult {
        public final List<FoodLookup.FoodItem>       foods;
        public final List<AvoidanceLookup.AvoidItem> avoidance;
        public final List<MealPlanner.MealSlot>      mealPlan;
        public final String                          rationale;

        NutritionResult(List<FoodLookup.FoodItem> foods,
                        List<AvoidanceLookup.AvoidItem> avoidance,
                        List<MealPlanner.MealSlot> mealPlan,
                        String rationale) {
            this.foods     = foods;
            this.avoidance = avoidance;
            this.mealPlan  = mealPlan;
            this.rationale = rationale;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PUBLIC ENTRY POINT
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Resolves the nutrition plan for a given analysis result.
     *
     * Mirrors infer.py get_nutrition(category, symptom_text, condition_title).
     *
     * @param conditionName  The ICD-11 condition title from the ML result.
     * @param category       The ONNX category (e.g. "infectious", "obstetric").
     * @param symptomText    The raw symptom text typed by the user.
     */
    public static NutritionResult resolve(String conditionName,
                                          String category,
                                          String symptomText) {
        String st = ((symptomText != null ? symptomText : "") + " "
                + (conditionName != null ? conditionName : "")).toLowerCase();

        String key = pickNutritionKey(st, category);

        List<FoodLookup.FoodItem>       foods    = foodsFor(key);
        List<AvoidanceLookup.AvoidItem> avoidance = avoidanceFor(key);
        List<MealPlanner.MealSlot>      mealPlan  = mealPlanFor(key);
        String                          rationale = rationaleFor(key, category);

        return new NutritionResult(foods, avoidance, mealPlan, rationale);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // KEY RESOLUTION — mirrors infer.py get_nutrition()
    // ═══════════════════════════════════════════════════════════════════════

    private static String pickNutritionKey(String st, String category) {
        if (containsAny(st, "nausea","vomit","cannot eat","morning sickness","hyperemesis"))
            return "nausea";
        if (containsAny(st, "urination","urinary","bladder","burning urin","frequent urin","uti"))
            return "urinary";
        if (containsAny(st, "contraction","preterm","waters broke","watery discharge","rupture of membranes"))
            return "default";
        if (containsAny(st, "back pain","backache","lower back","spine")
                && !containsAny(st, "contraction","watery discharge"))
            return "back_pain";
        if (containsAny(st, "swelling","swollen feet","swollen hands","oedema","edema","puffiness"))
            return "oedema";
        if (containsAny(st, "anaem","anemia","pallor","pale","haemoglobin","hemoglobin",
                "iron defici","blood loss","sickle","thalassaem","iron deficiency"))
            return "anaemia";
        if (containsAny(st, "fatigue","weakness","weak","tired","exhausted",
                "shortness of breath","lightheaded","dizzy"))
            return "fatigue";
        if (containsAny(st, "cough blood","night sweat","tuberculosis","tb "))
            return "malaria";
        if (containsAny(st, "malaria","fever","chills","sweating","parasit",
                "tubercul","infect","sepsis"))
            return "malaria";
        if (containsAny(st, "preeclampsia","eclampsia","blood pressure","hypertens",
                "headache blurred","blurred vision"))
            return "preeclampsia";
        if (containsAny(st, "headache","head pain"))
            return "preeclampsia";
        if (containsAny(st, "depress","sad","crying","bonding","anxiety","mental",
                "mood","psycho","emotional","postnatal"))
            return "depression";
        if (containsAny(st, "breast tenderness","breast pain","mastitis","nipple"))
            return "default";
        if (containsAny(st, "stomach pain","abdominal pain","stomach cramp","belly pain"))
            return "nausea";
        if (containsAny(st, "yellow skin","yellow eyes","jaundice",
                "itching hands feet","cholestasis"))
            return "jaundice";
        if (containsAny(st, "no fetal movement","baby not kicking",
                "baby not moving","fetal movement","not kicking","not moving"))
            return "fatigue";
        if (containsAny(st, "chest pain","leg swelling one","one leg swollen","dvt","pulmonary"))
            return "fatigue";
        if (containsAny(st, "cord visible","cord prolapse","cord coming"))
            return "default";

        // Category fallback
        if (category == null) return "default";
        switch (category) {
            case "obstetric":       return "preeclampsia";
            case "mental_health":   return "depression";
            case "infectious":      return "malaria";
            case "haematological":  return "anaemia";
            case "nutritional":     return "fatigue";
            case "cardiovascular":  return "preeclampsia";
            case "gastrointestinal":return "nausea";
            default:                return "default";
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // FOODS TO EAT  — exact data from infer.py NUTRITION_GUIDE
    // ═══════════════════════════════════════════════════════════════════════

    private static List<FoodLookup.FoodItem> foodsFor(String key) {
        switch (key) {
            case "anaemia": return foods(
                f("Moringa leaves (mlonge)",
                  "Contains 25x more iron than spinach — directly builds blood",
                  "Dry leaves in shade, grind to powder, add 2 teaspoons to uji or stew daily"),
                f("Dried termites (kumbe/mchwa)",
                  "13mg iron per 100g — the highest iron food available in ASAL areas",
                  "Collect during rains, roast on pan or sun-dry, eat as snack or add to stew"),
                f("Omena / dagaa (dried lake fish)",
                  "Whole small fish with bones — high iron, calcium and omega-3 fats",
                  "Fry with onion, tomato and kale, eat with ugali wa mtama"),
                f("Camel milk (maziwa ya ngamia)",
                  "More iron and vitamin C than cow milk — boosts blood production",
                  "Drink 1–2 cups of fresh camel milk daily, morning and evening"),
                f("Goat liver (ini ya mbuzi)",
                  "Liver is the richest source of iron and vitamin B12 available in ASAL",
                  "Fry with onion, eat once or twice a week — do not overcook"),
                f("Cowpeas / kunde (black-eyed peas)",
                  "Plant iron plus folate — essential for baby brain development",
                  "Boil until soft, mix with omena or goat meat for a complete meal"),
                f("Baobab fruit (mbuyu)",
                  "Very high vitamin C — doubles the iron absorbed from other foods",
                  "Mix 1 tablespoon of dried pulp powder in water, drink with iron-rich meals")
            );

            case "malaria": return foods(
                f("Baobab fruit (mbuyu)",
                  "280mg vitamin C per 100g — strongest natural immune booster in ASAL",
                  "Mix dried pulp in water or porridge, drink 2–3 times daily during fever"),
                f("Camel milk (maziwa ya ngamia)",
                  "Anti-inflammatory fats and high vitamin C support faster recovery",
                  "Drink fresh, warm camel milk — small sips if stomach is upset"),
                f("Sweet potato (viazi vitamu)",
                  "High beta-carotene becomes vitamin A — critical for fighting infection",
                  "Boil or roast with skin on — eat skin for maximum vitamin A"),
                f("Sorghum porridge thin (uji wa mtama)",
                  "Easy to digest during fever, provides energy without burdening the stomach",
                  "Cook very thin, drink warm — add a pinch of salt and sugar for electrolytes"),
                f("Goat meat broth (supu ya nyama ya mbuzi)",
                  "Protein and zinc in broth support immune recovery and strength",
                  "Boil goat bones and meat with onion for 1 hour, drink the broth warm"),
                f("Amaranth leaves (mchicha)",
                  "High iron and vitamin C — replaces blood cells destroyed by malaria",
                  "Boil lightly with onion, eat with ugali — do not overcook or vitamins are lost"),
                f("Wild hibiscus (mrenda/hibiscus leaves)",
                  "Rich in vitamin C and antioxidants — supports fever recovery",
                  "Boil fresh or dried leaves, drink as tea with a little honey")
            );

            case "preeclampsia": return foods(
                f("Moringa (mlonge)",
                  "Natural calcium and magnesium — both help relax blood vessels and lower pressure",
                  "Add 1–2 teaspoons of leaf powder to food or porridge daily"),
                f("Baobab (mbuyu)",
                  "High potassium — potassium naturally counteracts the effect of salt on blood pressure",
                  "Mix pulp powder in water, drink 1 cup daily"),
                f("Camel milk",
                  "Studies in East Africa show camel milk has natural blood pressure lowering properties",
                  "Drink 1 cup of fresh camel milk daily"),
                f("Sorghum ugali (ugali wa mtama)",
                  "Low glycaemic — does not spike blood sugar which worsens high blood pressure",
                  "Cook as stiff ugali, eat with vegetables and small amount of goat meat"),
                f("Amaranth grain (mchicha mbegu)",
                  "High magnesium and potassium — both essential for blood pressure control",
                  "Cook as porridge or grind with sorghum for ugali"),
                f("Sesame seeds (simsim)",
                  "High calcium and magnesium — supports healthy blood pressure in pregnancy",
                  "Toast lightly, grind and add to porridge or stew")
            );

            case "depression": return foods(
                f("Camel milk (maziwa ya ngamia)",
                  "Contains tryptophan which the brain converts to serotonin — the mood hormone",
                  "Drink 1 warm cup in the morning and 1 in the evening"),
                f("Moringa (mlonge)",
                  "Rich in B vitamins especially B6 and folate — directly supports brain chemistry",
                  "Add leaf powder to tea, porridge or any food — eat daily"),
                f("Eggs (mayai)",
                  "Complete protein with all amino acids needed to make mood-regulating brain chemicals",
                  "Boil or fry 1–2 eggs daily — scrambled eggs with tomato and onion"),
                f("Goat meat (nyama ya mbuzi)",
                  "Zinc from red meat is clinically proven to reduce symptoms of depression",
                  "Eat a small portion of goat meat stew 3–4 times per week"),
                f("Sorghum or millet porridge (uji)",
                  "Complex carbohydrates maintain steady blood sugar — blood sugar crashes worsen depression",
                  "Drink fermented uji in the morning — fermentation increases B vitamins"),
                f("Groundnuts / peanuts (karanga)",
                  "High in niacin (B3) and healthy fats — supports nervous system health",
                  "Eat a small handful of roasted groundnuts daily as a snack"),
                f("Cowpeas (kunde)",
                  "Folate deficiency is linked to depression — cowpeas are the best local folate source",
                  "Boil and eat with ugali or mix into stew twice a week")
            );

            case "nausea": return foods(
                f("Ginger (tangawizi)",
                  "Clinical evidence confirms ginger reduces pregnancy nausea and is completely safe",
                  "Peel and boil 3–4 slices of fresh ginger in 2 cups water for 10 minutes, sip warm"),
                f("Sorghum dry crackers / thin uji",
                  "Dry starchy food absorbs stomach acid that causes nausea — helps keep food down",
                  "Eat a few dry biscuits or crackers before getting out of bed in the morning"),
                f("Camel milk (small sips)",
                  "Easily digested, anti-inflammatory, gentle on the stomach lining",
                  "Drink small sips of warm fresh camel milk — do not drink a large amount at once"),
                f("Baobab (mbuyu) dissolved in water",
                  "Provides vitamin C and electrolytes lost through vomiting without burdening stomach",
                  "Mix half a teaspoon of dried pulp in a cup of water, sip slowly"),
                f("ORS solution (maji ya chumvi na sukari)",
                  "Replaces salts and fluids lost through vomiting to prevent dangerous dehydration",
                  "Mix 1 litre clean water + 6 teaspoons sugar + half teaspoon salt, sip throughout day")
            );

            case "urinary": return foods(
                f("Clean water (maji safi) — minimum 10 cups",
                  "Flushing the bladder with water is the most effective treatment for UTI in pregnancy",
                  "Drink a glass of water every hour — urine should be pale yellow, not dark"),
                f("Baobab fruit (mbuyu)",
                  "Very high vitamin C makes urine acidic which kills the bacteria causing UTI",
                  "Mix 1–2 teaspoons pulp powder in water, drink 3 times daily"),
                f("Camel milk",
                  "Natural antimicrobial properties — helps fight bladder infection",
                  "Drink 1–2 cups daily alongside plenty of water"),
                f("Moringa tea",
                  "Moringa has antimicrobial and anti-inflammatory properties that support urinary health",
                  "Boil 1 teaspoon of dried moringa leaf powder in water for 5 minutes, drink warm")
            );

            case "oedema": return foods(
                f("Baobab (mbuyu)",
                  "High potassium helps kidneys flush out excess fluid causing swelling",
                  "Mix pulp in water, drink 1 cup daily"),
                f("Moringa (mlonge)",
                  "Calcium and magnesium in moringa reduce fluid retention",
                  "Add leaf powder to food daily"),
                f("Cucumber / watermelon (tango / tikiti)",
                  "High water content with potassium — natural diuretic that reduces swelling",
                  "Eat fresh as a snack or with meals when available"),
                f("Amaranth (mchicha)",
                  "Potassium and magnesium — both reduce fluid retention naturally",
                  "Boil lightly, eat with ugali daily")
            );

            case "back_pain": return foods(
                f("Camel milk",
                  "Calcium and phosphorus build strong bones and reduce muscle cramps causing back pain",
                  "Drink 1–2 cups daily"),
                f("Moringa",
                  "Calcium content — 17x more than cow milk — supports spine and muscle health",
                  "Add powder to food daily"),
                f("Sesame seeds (simsim)",
                  "Highest calcium of any seed — supports bone health during pregnancy",
                  "Toast and grind, add to porridge or ugali"),
                f("Goat bone broth (supu ya mifupa)",
                  "Collagen and minerals from boiled bones reduce joint and back pain",
                  "Boil goat bones for 2 hours, drink the broth daily"),
                f("Omena (dried fish with bones)",
                  "Calcium from fish bones supports the spine under the extra weight of pregnancy",
                  "Cook with tomato and onion, eat bones too — they are soft when well cooked")
            );

            case "fatigue": return foods(
                f("Moringa (mlonge)",
                  "Iron, B vitamins and protein all in one food — directly fights pregnancy fatigue",
                  "2 teaspoons of dried leaf powder in morning uji — do this every single day"),
                f("Sorghum fermented uji (uji wa mtama wa ugali)",
                  "Fermentation increases B vitamins and iron availability — best energy food for pregnancy",
                  "Ferment sorghum flour overnight, cook as thin porridge in the morning"),
                f("Goat liver (ini ya mbuzi)",
                  "Iron and B12 in liver restore energy faster than any plant food",
                  "Fry with onion once or twice a week — small portion is enough"),
                f("Cowpeas (kunde)",
                  "Iron and protein together — slow release energy that lasts through the day",
                  "Boil and eat with ugali for lunch — add omena for complete nutrition"),
                f("Baobab juice",
                  "Vitamin C from baobab doubles the iron absorbed from all other foods you eat",
                  "Mix 1 tablespoon pulp in water, drink with every iron-rich meal"),
                f("Camel milk",
                  "Complete protein and natural sugars — rapid energy with sustained release",
                  "Drink fresh morning and evening")
            );

            case "jaundice": return foods(
                f("Baobab (mbuyu)",
                  "Supports liver function and provides vitamin C",
                  "Mix in water, drink 2 cups daily"),
                f("Moringa",
                  "Liver-protective antioxidants — reduces liver inflammation",
                  "Add leaf powder to food daily"),
                f("Sorghum thin porridge",
                  "Easy on the liver and digestive system",
                  "Cook very thin, eat as main meals"),
                f("Baobab water (plain)",
                  "Keeps the body hydrated which is essential for liver recovery",
                  "Sip throughout the day")
            );

            default: return foods(  // "default" — general pregnancy
                f("Moringa leaves (mlonge)",
                  "The most nutritious food available in ASAL — provides iron, calcium, vitamins A and C",
                  "Add 2 teaspoons of dried leaf powder to any food, porridge or tea daily"),
                f("Camel milk (maziwa ya ngamia)",
                  "Complete nutrition for pregnancy — protein, iron, vitamins, healthy fats, anti-inflammatory",
                  "Drink 1–2 cups of fresh camel milk every day throughout pregnancy"),
                f("Baobab fruit (mbuyu)",
                  "Highest vitamin C of any local food — boosts iron absorption and immune system",
                  "Mix 1 tablespoon dried pulp powder in water or porridge, drink daily"),
                f("Sorghum (mtama)",
                  "Best local grain for pregnancy — sustained energy, iron, fibre and drought-resistant",
                  "Eat as fermented uji porridge in morning and ugali with vegetables for lunch or dinner"),
                f("Cowpeas / kunde",
                  "High protein, iron and folate — prevents neural tube defects and anaemia",
                  "Boil until soft, mix with omena or vegetables, eat twice a week"),
                f("Goat meat (nyama ya mbuzi)",
                  "Red meat provides complete protein and zinc — both critical for baby growth",
                  "Eat a small portion of boiled or stewed goat meat 2–3 times per week")
            );
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // FOODS TO AVOID
    // ═══════════════════════════════════════════════════════════════════════

    private static List<AvoidanceLookup.AvoidItem> avoidanceFor(String key) {
        List<AvoidanceLookup.AvoidItem> list = new ArrayList<>();

        // Condition-specific avoidance
        switch (key) {
            case "preeclampsia":
            case "oedema":
                list.add(a("Excess salt (chumvi)",
                        "Salt causes the body to retain fluid which raises blood pressure dangerously. Season with lemon juice or tomato instead."));
                list.add(a("Fatty fried foods",
                        "High fat increases blood pressure and cholesterol — eat boiled or grilled foods."));
                list.add(a("Processed/packaged foods",
                        "Usually very high in sodium — cook from fresh ingredients."));
                break;
            case "nausea":
                list.add(a("Fatty or spicy foods",
                        "Fat slows stomach emptying and spice irritates the stomach lining — both worsen nausea."));
                list.add(a("Large meals",
                        "Eat small portions frequently — a full stomach worsens morning sickness."));
                list.add(a("Strong smells (cooking oil, fish sauce)",
                        "Triggers nausea reflex — cook outside or in ventilated spaces if possible."));
                break;
            case "urinary":
                list.add(a("Tea and coffee (chai na kahawa)",
                        "Caffeine irritates the bladder and worsens burning and frequency of urination."));
                list.add(a("Sugary drinks and sodas",
                        "Sugar feeds bacteria — worsens urinary tract infections."));
                break;
            case "malaria":
                list.add(a("Raw or undercooked meat",
                        "Immune system is already stressed — food-borne illness on top is dangerous."));
                list.add(a("Alcohol (pombe ya aina yoyote)",
                        "Alcohol weakens immunity further and interacts with malaria treatment."));
                break;
            case "depression":
                list.add(a("Alcohol",
                        "Alcohol is a depressant — directly worsens postnatal depression and is unsafe in pregnancy."));
                list.add(a("Skipping meals",
                        "Blood sugar crashes trigger mood dips — eat regular small meals."));
                break;
            case "jaundice":
                list.add(a("All fatty and fried foods",
                        "Increases the work the liver must do — eat only boiled and plain foods."));
                list.add(a("Traditional herbal medicines (dawa ya miti)",
                        "Many herbs are liver-toxic and can make jaundice much worse."));
                list.add(a("Alcohol",
                        "Completely avoid — alcohol destroys liver cells already under stress."));
                break;
        }

        // Universal pregnancy avoidance (always added)
        addIfAbsent(list, a("Raw or undercooked meat / eggs",
                "Risk of Salmonella and Listeria — both are dangerous to the unborn baby."));
        addIfAbsent(list, a("Alcohol (pombe ya aina yoyote)",
                "No safe amount of alcohol exists in pregnancy — causes foetal harm."));
        addIfAbsent(list, a("Soft unpasteurised cheeses and raw milk",
                "Risk of Listeria infection which causes miscarriage."));
        addIfAbsent(list, a("Excess strong tea / coffee",
                "Caffeine reduces iron absorption — take your iron tablets 1 hour away from tea."));
        addIfAbsent(list, a("Ibuprofen and aspirin",
                "Not safe in pregnancy — take paracetamol for pain relief instead."));

        return list;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // DAILY MEAL PLAN
    // ═══════════════════════════════════════════════════════════════════════

    private static List<MealPlanner.MealSlot> mealPlanFor(String key) {
        switch (key) {
            case "anaemia": return meals(
                slot("Morning",      "Fermented sorghum uji (uji wa mtama) with 2 teaspoons moringa powder + 1 cup camel milk",  "Iron + Vitamin C"),
                slot("Mid-morning",  "Baobab fruit water (1 tbsp pulp in water) — drink between meals",                          "Vitamin C (boosts iron absorption)"),
                slot("Lunch",        "Omena fish fried with kale, served with sorghum ugali",                                    "Iron + Calcium + Omega-3"),
                slot("Afternoon",    "Handful of roasted groundnuts or dried termites (kumbe)",                                  "Iron + Protein"),
                slot("Evening",      "Goat liver stew with cowpeas and sorghum ugali — liver once or twice a week",              "Iron + Vitamin B12 + Folate"),
                slot("Bedtime",      "1 cup warm camel milk",                                                                    "Iron + Protein")
            );
            case "malaria": return meals(
                slot("Morning",      "Thin sorghum uji with a pinch of salt and sugar, small sips of warm camel milk",           "Electrolytes + Easy digestion"),
                slot("Mid-morning",  "Baobab water — 2–3 cups throughout the morning",                                          "Vitamin C + Immune support"),
                slot("Lunch",        "Goat meat broth (supu) with boiled sweet potato and amaranth leaves",                     "Zinc + Vitamin A + Iron"),
                slot("Afternoon",    "Wild hibiscus tea with a little honey",                                                    "Antioxidants"),
                slot("Evening",      "Boiled sweet potato with lightly cooked mchicha — no heavy meals",                        "Vitamin A + Iron"),
                slot("Bedtime",      "Warm camel milk — small cup",                                                              "Recovery support")
            );
            case "preeclampsia": return meals(
                slot("Morning",      "Sorghum ugali with moringa sauce — no added salt",                                         "Magnesium + Blood pressure support"),
                slot("Mid-morning",  "1 cup baobab water",                                                                      "Potassium"),
                slot("Lunch",        "Small portion of goat meat stew with amaranth grain — season with lemon, not salt",        "Magnesium + Protein"),
                slot("Afternoon",    "Sesame seed paste (simsim) on dry sorghum flatbread",                                     "Calcium + Magnesium"),
                slot("Evening",      "Camel milk with boiled vegetables — no salt",                                             "Blood pressure minerals"),
                slot("Bedtime",      "Moringa leaf tea (1 tsp powder in hot water)",                                            "Calcium + Magnesium")
            );
            case "nausea": return meals(
                slot("Before rising","2–3 dry sorghum crackers or biscuits — eat before sitting up",                            "Settles stomach acid"),
                slot("Morning",      "Ginger tea (3 slices fresh ginger boiled 10 min) — sip slowly when able",                 "Anti-nausea"),
                slot("Mid-morning",  "Thin sorghum uji or rice — only when nausea reduces",                                     "Easy-to-digest energy"),
                slot("Lunch",        "Plain boiled sweet potato with a pinch of salt — small portion",                          "Potassium + Energy"),
                slot("Afternoon",    "ORS water or baobab water — sip continuously",                                            "Rehydration"),
                slot("Evening",      "Plain thin ugali with very mild vegetable broth — no spices or oil",                      "Energy without triggers"),
                slot("Bedtime",      "Small sips of warm camel milk if tolerated",                                              "Protein + Gentle nutrition")
            );
            case "depression": return meals(
                slot("Morning",      "Fermented sorghum uji with moringa powder + 1 warm cup camel milk",                       "B vitamins + Serotonin precursors"),
                slot("Mid-morning",  "2 boiled eggs with a sliced tomato",                                                      "Complete protein + Mood support"),
                slot("Lunch",        "Goat meat stew with cowpeas and sorghum ugali",                                           "Zinc + Folate + Protein"),
                slot("Afternoon",    "Handful of groundnuts (karanga) and baobab water",                                        "Niacin + Vitamin C"),
                slot("Evening",      "Omena fish with mchicha and ugali",                                                       "Iron + Omega-3 + B12"),
                slot("Bedtime",      "Warm camel milk",                                                                         "Tryptophan + Serotonin support")
            );
            case "fatigue": return meals(
                slot("Morning",      "Fermented sorghum uji with 2 tsp moringa powder + 1 cup camel milk",                      "Iron + B vitamins + Protein"),
                slot("Mid-morning",  "Baobab water — drink with any iron-rich snack",                                           "Vitamin C (doubles iron absorption)"),
                slot("Lunch",        "Cowpeas stew with omena and sorghum ugali",                                               "Iron + Protein + Slow-release energy"),
                slot("Afternoon",    "Roasted groundnuts or dried termites",                                                    "Iron + Protein"),
                slot("Evening",      "Goat liver or goat meat with vegetables and ugali",                                       "Iron + B12 + Zinc"),
                slot("Bedtime",      "1 cup camel milk",                                                                        "Protein + Energy")
            );
            case "oedema": return meals(
                slot("Morning",      "Sorghum uji — no added salt + 1 cup baobab water",                                        "Potassium + Low sodium"),
                slot("Mid-morning",  "Fresh watermelon or cucumber slices when available",                                      "Natural diuretic + Potassium"),
                slot("Lunch",        "Amaranth leaves with omena — season with lemon only, no salt",                            "Magnesium + Potassium"),
                slot("Afternoon",    "Baobab water",                                                                            "Potassium"),
                slot("Evening",      "Boiled vegetables with a small portion of goat meat — no salt",                           "Minerals + Protein"),
                slot("Bedtime",      "Moringa tea",                                                                             "Calcium + Magnesium")
            );
            case "urinary": return meals(
                slot("Morning",      "2 large glasses of clean water immediately on waking",                                    "Bladder flush"),
                slot("Mid-morning",  "Baobab water — 2 teaspoons pulp in water",                                               "Vitamin C (acidifies urine)"),
                slot("Lunch",        "Boiled vegetables with ugali — drink water throughout",                                   "Hydration + Nutrients"),
                slot("Afternoon",    "Moringa tea",                                                                             "Antimicrobial support"),
                slot("Evening",      "Camel milk with boiled sweet potato",                                                     "Antimicrobial + Nutrition"),
                slot("Bedtime",      "1 large glass of clean water",                                                            "Overnight bladder flush")
            );
            default: return meals(  // general pregnancy
                slot("Morning",      "Fermented sorghum uji with moringa powder and camel milk",                                "Iron + Protein + Vitamins"),
                slot("Mid-morning",  "Baobab water or fresh fruit when available",                                             "Vitamin C + Hydration"),
                slot("Lunch",        "Sorghum ugali with omena or goat meat stew and green vegetables",                        "Iron + Protein + Folate"),
                slot("Afternoon",    "Roasted groundnuts or cowpeas snack",                                                    "Protein + Healthy fats"),
                slot("Evening",      "Vegetables stew with beans/lentils and ugali — take iron tablet after eating",           "Iron + Folate + Fibre"),
                slot("Bedtime",      "1 cup warm camel milk",                                                                  "Protein + Calcium")
            );
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RATIONALE
    // ═══════════════════════════════════════════════════════════════════════

    private static String rationaleFor(String key, String category) {
        switch (key) {
            case "anaemia":
                return "Your body needs 3x more iron in pregnancy than normal. Moringa, liver, omena and camel milk are the most iron-rich foods available in ASAL areas. Eating vitamin C (baobab) with every iron-rich meal doubles the iron your body absorbs.";
            case "malaria":
                return "Fever and infection deplete your body's nutrients rapidly. The priority is hydration, immune support (vitamin C from baobab) and easy-to-digest energy. Strong-tasting or fatty foods worsen fever nausea — keep meals light and frequent.";
            case "preeclampsia":
                return "High blood pressure in pregnancy responds to potassium, magnesium and calcium — all found in baobab, moringa, camel milk and sesame seeds. Reducing salt is the single most important dietary change you can make today.";
            case "depression":
                return "Brain chemistry depends on B vitamins, zinc, folate and protein — all found in camel milk, moringa, goat meat, cowpeas and eggs. Eating regularly (no skipping meals) keeps blood sugar stable, which directly stabilises mood.";
            case "nausea":
                return "Eating small dry carbohydrates (sorghum crackers) before rising absorbs stomach acid. Ginger tea has strong clinical evidence for reducing pregnancy nausea. Rehydration with ORS or baobab water prevents dangerous dehydration from vomiting.";
            case "urinary":
                return "Drinking 10+ cups of water daily flushes bacteria from the bladder — this is the most effective self-care for urinary infection in pregnancy. Baobab vitamin C acidifies the urine which kills bacteria. Avoid caffeine which irritates the bladder.";
            case "oedema":
                return "Swelling is caused by fluid retention. Potassium (baobab, amaranth) helps your kidneys remove excess fluid. The single most important change is eliminating added salt from your diet — salt causes your body to hold water.";
            case "back_pain":
                return "Back pain in pregnancy is often caused by the extra weight straining muscles and the spine. Calcium and magnesium (camel milk, moringa, sesame seeds) strengthen bones and reduce muscle cramps. Gentle movement and warm compresses also help.";
            case "fatigue":
                return "Pregnancy fatigue is usually caused by iron deficiency anaemia. Iron from moringa and liver, combined with vitamin C from baobab to aid absorption, will improve your energy within 2–3 weeks. Take your iron tablets daily and eat iron-rich foods at every meal.";
            case "jaundice":
                return "When the liver is under stress it needs easily digestible, low-fat foods. Baobab and moringa support liver function. All fatty, fried, spicy foods and any traditional herbal medicines must be avoided as they increase the liver's workload.";
            default:
                return "Good nutrition is essential throughout pregnancy. Focus on iron (moringa, liver, omena), protein (camel milk, goat meat, beans), folate (cowpeas), and vitamin C (baobab). Take your iron and folic acid tablets daily and keep all ANC appointments.";
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    private static FoodLookup.FoodItem f(String name, String reason, String howTo) {
        return new FoodLookup.FoodItem(name, reason, howTo);
    }

    private static AvoidanceLookup.AvoidItem a(String name, String reason) {
        return new AvoidanceLookup.AvoidItem(name, reason);
    }

    private static MealPlanner.MealSlot slot(String label, String suggestion, String keyNutrient) {
        return new MealPlanner.MealSlot(label, suggestion, keyNutrient);
    }

    @SafeVarargs
    private static <T> List<T> foods(T... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    private static List<MealPlanner.MealSlot> meals(MealPlanner.MealSlot... slots) {
        return new ArrayList<>(Arrays.asList(slots));
    }

    private static void addIfAbsent(List<AvoidanceLookup.AvoidItem> list,
                                    AvoidanceLookup.AvoidItem item) {
        for (AvoidanceLookup.AvoidItem existing : list) {
            if (existing.name.equals(item.name)) return;
        }
        list.add(item);
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) if (text.contains(kw)) return true;
        return false;
    }

    private MlNutritionData() {}
}
