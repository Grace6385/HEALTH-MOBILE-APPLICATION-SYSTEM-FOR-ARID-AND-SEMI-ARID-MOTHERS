package com.example.healthmother.engine.knowledge;

import android.content.Context;
import android.util.Log;

import com.example.healthmother.engine.OnnxInferenceEngine;
import com.example.healthmother.model.Severity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * IcdConditionLookup
 * ═══════════════════════════════════════════════════════════════════════
 * Loads category_conditions_lookup.json (2,444 ICD-11 conditions across
 * 9 categories) and finds the best matching conditions for a given
 * symptom text using keyword overlap scoring.
 *
 * Matching strategy (mirrors find_matching_conditions() in infer.py):
 *   1. Split symptom text into lowercase words.
 *   2. For each condition in each category:
 *        score = word_overlap(input, condition.symptoms)
 *               + word_overlap(input, condition.title) × 2   (title weighted 2×)
 *   3. Weight each condition's raw score by the ONNX category probability
 *      for the condition's category (conditions in the ONNX-predicted
 *      category rank higher for the same keyword score).
 *   4. Deduplicate by ICD-11 code, return top-5.
 *
 * Why search ALL categories:
 *   The ONNX category model is severity-driven (see OnnxInferenceEngine
 *   notes). It correctly routes urgency but category prediction is less
 *   reliable for short inputs. Searching all 9 categories weighted by
 *   ONNX confidence ensures the best keyword match wins regardless of
 *   which category it falls in.
 *
 * Asset: app/src/main/assets/ml/category_conditions_lookup.json  (671 KB)
 *
 * Thread-safety: loadIfNeeded() is synchronised; lookup() is read-only
 * after load and safe to call from multiple threads.
 * ═══════════════════════════════════════════════════════════════════════
 */
public final class IcdConditionLookup {

    private static final String TAG = "IcdConditionLookup";
    private static final String ASSET_LOOKUP = "ml/category_conditions_lookup.json";

    // Word tokeniser for keyword overlap scoring
    private static final Pattern WORD_PATTERN = Pattern.compile("[a-z]+");

    // Cached lookup data: category → list of IcdCondition
    private final Map<String, List<IcdCondition>> byCategory = new HashMap<>();
    private volatile boolean loaded = false;

    // ── Singleton ─────────────────────────────────────────────────────────
    private static volatile IcdConditionLookup INSTANCE;

    public static IcdConditionLookup getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (IcdConditionLookup.class) {
                if (INSTANCE == null) {
                    INSTANCE = new IcdConditionLookup();
                    INSTANCE.loadIfNeeded(context.getApplicationContext());
                }
            }
        }
        return INSTANCE;
    }

    private IcdConditionLookup() {}

    // ═══════════════════════════════════════════════════════════════════════
    // DATA TYPES
    // ═══════════════════════════════════════════════════════════════════════

    /** A single ICD-11 condition entry from the lookup JSON. */
    public static final class IcdCondition {
        public final String icd11Code;
        public final String title;
        public final String category;
        public final String severityStr;  // "moderate" | "severe" | "emergency"
        public final String actionStr;    // "self_care" | "chw_review" | "refer_now"
        public final String symptoms;
        /** Cached lowercase words from symptoms + title (for fast overlap scoring). */
        final Set<String> symptomWords;
        final Set<String> titleWords;

        IcdCondition(String icd11Code, String title, String category,
                     String severityStr, String actionStr, String symptoms) {
            this.icd11Code   = icd11Code;
            this.title       = title;
            this.category    = category;
            this.severityStr = severityStr;
            this.actionStr   = actionStr;
            this.symptoms    = symptoms;
            this.symptomWords = tokeniseWords(symptoms.toLowerCase());
            this.titleWords   = tokeniseWords(title.toLowerCase());
        }
    }

    /** A condition paired with its weighted match score. */
    public static final class ScoredIcdCondition {
        public final IcdCondition condition;
        public final float        score;

        ScoredIcdCondition(IcdCondition c, float score) {
            this.condition = c;
            this.score     = score;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // LOOKUP
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Finds the best matching ICD-11 conditions for the given symptom text.
     *
     * Searches all 9 categories, weighted by the ONNX category probabilities.
     * Returns up to {@code topK} deduplicated results, sorted by score desc.
     *
     * @param symptomText  Raw symptom text from the user.
     * @param onnxCategories  Sorted list of category predictions from OnnxInferenceEngine.
     *                        Pass an empty list to use equal weights across all categories.
     * @param topK  Maximum number of results to return (typically 5).
     */
    public List<ScoredIcdCondition> lookup(String symptomText,
                                           List<OnnxInferenceEngine.LabelScore> onnxCategories,
                                           int topK) {
        if (!loaded) return Collections.emptyList();

        Set<String> inputWords = tokeniseWords(symptomText.toLowerCase());
        if (inputWords.isEmpty()) return Collections.emptyList();

        // Build category → ONNX confidence map
        Map<String, Float> catConf = new HashMap<>();
        for (OnnxInferenceEngine.LabelScore ls : onnxCategories) {
            catConf.put(ls.label, ls.score);
        }

        // Score every condition across all categories
        List<ScoredIcdCondition> all = new ArrayList<>();
        for (Map.Entry<String, List<IcdCondition>> entry : byCategory.entrySet()) {
            String               category   = entry.getKey();
            List<IcdCondition>   conditions = entry.getValue();
            float                catWeight  = catConf.getOrDefault(category, 0.05f);

            for (IcdCondition cond : conditions) {
                int kwScore = keywordOverlap(inputWords, cond.symptomWords)
                            + keywordOverlap(inputWords, cond.titleWords) * 2;
                if (kwScore > 0) {
                    float weighted = kwScore * catWeight;
                    all.add(new ScoredIcdCondition(cond, weighted));
                }
            }
        }

        // Sort by weighted score descending
        all.sort((a, b) -> Float.compare(b.score, a.score));

        // Deduplicate by ICD-11 code and collect top-K
        Set<String>              seen   = new HashSet<>();
        List<ScoredIcdCondition> result = new ArrayList<>();
        for (ScoredIcdCondition s : all) {
            String icd = s.condition.icd11Code;
            if (!icd.isEmpty() && seen.contains(icd)) continue;
            seen.add(icd);
            result.add(s);
            if (result.size() >= topK) break;
        }

        return result;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SEVERITY / ACTION MAPPING
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Maps the ICD condition's action string to the app Severity enum.
     * The action from the condition JSON takes precedence when available;
     * the ONNX action string is used as a secondary override.
     *
     * Mapping:
     *   refer_now  → CRITICAL
     *   chw_review → MODERATE
     *   self_care  → LOW
     */
    public static Severity mapActionToSeverity(String actionStr) {
        if (actionStr == null) return Severity.MODERATE;
        switch (actionStr.toLowerCase()) {
            case "refer_now":  return Severity.CRITICAL;
            case "chw_review": return Severity.MODERATE;
            case "self_care":  return Severity.LOW;
            default:           return Severity.MODERATE;
        }
    }

    /**
     * Merges the ONNX action prediction with the condition-level action.
     * The stricter (higher urgency) of the two wins — we never downgrade
     * an ONNX refer_now to self_care just because the condition says so.
     */
    public static Severity mergedSeverity(String onnxAction, String conditionAction) {
        Severity fromOnnx      = mapActionToSeverity(onnxAction);
        Severity fromCondition = mapActionToSeverity(conditionAction);
        return fromOnnx.ordinal() > fromCondition.ordinal() ? fromOnnx : fromCondition;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // LOAD
    // ═══════════════════════════════════════════════════════════════════════

    /** Loads and parses the lookup JSON. Idempotent — only loads once. */
    public synchronized void loadIfNeeded(Context context) {
        if (loaded) return;
        try {
            long t0 = System.currentTimeMillis();
            Log.d(TAG, "Loading category_conditions_lookup.json…");

            String json = readAssetString(context, ASSET_LOOKUP);
            JSONObject root = new JSONObject(json);

            java.util.Iterator<String> cats = root.keys();
            int total = 0;
            while (cats.hasNext()) {
                String     category   = cats.next();
                JSONArray  arr        = root.getJSONArray(category);
                List<IcdCondition> list = new ArrayList<>(arr.length());

                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    list.add(new IcdCondition(
                            obj.optString("icd11_code", ""),
                            obj.optString("title", ""),
                            category,
                            obj.optString("severity", "moderate"),
                            obj.optString("action", "chw_review"),
                            obj.optString("symptoms", "")
                    ));
                }
                byCategory.put(category, list);
                total += list.size();
            }

            loaded = true;
            Log.i(TAG, "Loaded " + total + " ICD-11 conditions in "
                    + (System.currentTimeMillis() - t0) + "ms");

        } catch (Exception e) {
            Log.e(TAG, "Failed to load ICD condition lookup", e);
        }
    }

    public boolean isLoaded() { return loaded; }

    // ═══════════════════════════════════════════════════════════════════════
    // UTILITIES
    // ═══════════════════════════════════════════════════════════════════════

    /** Splits text into lowercase words (2+ chars). */
    private static Set<String> tokeniseWords(String text) {
        Set<String> words = new HashSet<>();
        Matcher m = WORD_PATTERN.matcher(text);
        while (m.find()) {
            String w = m.group();
            if (w.length() >= 2) words.add(w);
        }
        return words;
    }

    /** Count of words in {@code input} that also appear in {@code reference}. */
    private static int keywordOverlap(Set<String> input, Set<String> reference) {
        int count = 0;
        for (String w : input) {
            if (reference.contains(w)) count++;
        }
        return count;
    }

    private static String readAssetString(Context ctx, String path) throws Exception {
        InputStream    is     = ctx.getAssets().open(path);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(is, StandardCharsets.UTF_8), 65536);
        StringBuilder  sb     = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = reader.read(buf)) != -1) sb.append(buf, 0, n);
        reader.close();
        return sb.toString();
    }
}
