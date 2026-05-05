package com.example.healthmother.engine;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * OnnxInferenceEngine
 * ═══════════════════════════════════════════════════════════════════════
 * Runs the MamaSheria dual-ONNX inference pipeline entirely on-device.
 *
 * Pipeline (mirrors infer.py exactly):
 *   symptom text + severity
 *     → TF-IDF vectorise (5000 features)   buildInput()
 *     → append severity_num + asal_num      → float[1][5002]
 *     → mamasheria_category.onnx            → 9-class category + probabilities
 *     → mamasheria_action.onnx              → 3-class action + probabilities
 *     → OnnxResult
 *
 * TF-IDF replication notes (must match Python exactly):
 *   - Tokeniser regex: [a-z][a-z ]{1,}  (greedy, includes embedded spaces)
 *   - Bigrams: tokens[i] + " " + tokens[i+1]
 *   - TF: sublinear — tf_val = 1 + ln(count)
 *   - Multiply each by idf[vocab[term]]
 *   - L2-normalise the full 5000-element vector
 *   - Append severity_num (mild=0, moderate=1, severe=2, emergency=3)
 *   - Append asal_num = 3 (Kenya ASAL region, always high)
 *
 * Note on sparse vectors:
 *   The vocab was built from long PubMed/ICD-11 clinical abstracts.
 *   Short user input produces zero or near-zero TF-IDF features.
 *   The models classify primarily from severity_num + asal_num, which
 *   reliably maps urgency. IcdConditionLookup handles specific condition
 *   matching via keyword overlap on the raw symptom text.
 *
 * Assets (app/src/main/assets/ml/):
 *   mamasheria_category.onnx   840 KB
 *   mamasheria_action.onnx     239 KB
 *   tfidf_vocab.json           550 KB
 *   tfidf_params.json          115 KB
 * ═══════════════════════════════════════════════════════════════════════
 */
public final class OnnxInferenceEngine {

    private static final String TAG = "OnnxInferenceEngine";

    // Asset paths
    private static final String ASSET_CATEGORY_MODEL = "ml/mamasheria_category.onnx";
    private static final String ASSET_ACTION_MODEL   = "ml/mamasheria_action.onnx";
    private static final String ASSET_VOCAB          = "ml/tfidf_vocab.json";
    private static final String ASSET_PARAMS         = "ml/tfidf_params.json";

    // Feature dimensions
    static final int N_TFIDF    = 5000;
    static final int N_FEATURES = 5002; // N_TFIDF + severity_num + asal_num

    // Severity map (matches Python sev_map)
    private static final Map<String, Float> SEV_MAP;
    static {
        SEV_MAP = new HashMap<>();
        SEV_MAP.put("mild",      0f);
        SEV_MAP.put("moderate",  1f);
        SEV_MAP.put("severe",    2f);
        SEV_MAP.put("emergency", 3f);
    }
    private static final float ASAL_NUM = 3f; // Kenya ASAL — always high

    // Label sets (matches category_labels.json and action_labels.json)
    static final List<String> CATEGORY_LABELS = Arrays.asList(
            "cardiovascular", "gastrointestinal", "general",
            "haematological", "infectious", "mental_health",
            "neonatal", "nutritional", "obstetric"
    );
    static final List<String> ACTION_LABELS = Arrays.asList(
            "chw_review", "refer_now", "self_care"
    );

    // Python regex: [a-z][a-z ]{1,}  — greedy, includes embedded spaces
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[a-z][a-z ]{1,}");

    // Loaded artefacts
    private Map<String, Integer> vocab;
    private float[]              idfValues;
    private boolean              sublinearTf = true;

    private OrtEnvironment ortEnv;
    private OrtSession     categorySession;
    private OrtSession     actionSession;

    private volatile boolean ready = false;

    // ═══════════════════════════════════════════════════════════════════════
    // RESULT TYPE
    // ═══════════════════════════════════════════════════════════════════════

    /** Holds sorted category and action distributions from ONNX. */
    public static final class OnnxResult {
        /** Category predictions sorted descending by probability. */
        public final List<LabelScore> categories;
        /** Action predictions sorted descending by probability. */
        public final List<LabelScore> actions;

        OnnxResult(List<LabelScore> categories, List<LabelScore> actions) {
            this.categories = Collections.unmodifiableList(categories);
            this.actions    = Collections.unmodifiableList(actions);
        }

        public String topCategory()    { return categories.isEmpty() ? "general"    : categories.get(0).label; }
        public String topAction()      { return actions.isEmpty()    ? "chw_review" : actions.get(0).label; }
        public float  actionConfidence(){ return actions.isEmpty()   ? 0f           : actions.get(0).score; }
    }

    /** A label paired with its predicted probability. */
    public static final class LabelScore {
        public final String label;
        public final float  score;
        LabelScore(String label, float score) { this.label = label; this.score = score; }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // INIT
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Loads all assets and creates ONNX sessions.
     * Call once from a background thread (AppExecutors.io()).
     * After this returns true, infer() is thread-safe.
     */
    public boolean init(Context context) {
        try {
            Log.i(TAG, "Initialising…");
            long t0 = System.currentTimeMillis();

            vocab = loadVocab(context);
            loadParams(context);

            ortEnv = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions opts = new OrtSession.SessionOptions();
            opts.setIntraOpNumThreads(2);

            categorySession = ortEnv.createSession(readAssetBytes(context, ASSET_CATEGORY_MODEL), opts);
            actionSession   = ortEnv.createSession(readAssetBytes(context, ASSET_ACTION_MODEL),   opts);

            ready = true;
            Log.i(TAG, "Ready in " + (System.currentTimeMillis() - t0) + "ms");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Init failed", e);
            return false;
        }
    }

    public boolean isReady() { return ready; }

    // ═══════════════════════════════════════════════════════════════════════
    // INFERENCE
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Runs the full pipeline for the given symptom text.
     * Thread-safe after init(). Must be called from a background thread.
     *
     * @param symptomText combined symptom text (free text + chip tags)
     * @param severity    "mild" | "moderate" | "severe" | "emergency"
     */
    public OnnxResult infer(String symptomText, String severity) {
        if (!ready) {
            Log.w(TAG, "infer() called before init()");
            return defaultResult();
        }
        try {
            float[][] X   = buildInput(symptomText, severity);
            List<LabelScore> cats = runSession(categorySession, X, CATEGORY_LABELS);
            List<LabelScore> acts = runSession(actionSession,   X, ACTION_LABELS);
            return new OnnxResult(cats, acts);
        } catch (Exception e) {
            Log.e(TAG, "Inference failed", e);
            return defaultResult();
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // TF-IDF VECTORISER  — exact Java mirror of infer.py vectorise() + build_input()
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Builds the float[1][5002] input tensor.
     * Indices 0..4999 = L2-normalised TF-IDF vector.
     * Index 5000 = severity_num.
     * Index 5001 = asal_num (always 3).
     */
    float[][] buildInput(String text, String severity) {
        float[] tfidf  = vectorise(text);
        float   sevNum = SEV_MAP.getOrDefault(severity, 1f);

        float[][] X = new float[1][N_FEATURES];
        System.arraycopy(tfidf, 0, X[0], 0, N_TFIDF);
        X[0][N_TFIDF]     = sevNum;
        X[0][N_TFIDF + 1] = ASAL_NUM;
        return X;
    }

    /**
     * Python vectorise():
     *
     *   tokens = re.findall(r"[a-z][a-z ]{1,}", text.lower())
     *   terms  = tokens + [tokens[i]+" "+tokens[i+1] for consecutive pairs]
     *   tf[t]  = count of t in terms, for t in vocab
     *   vec[vocab[t]] = (1 + log(count)) * idf[vocab[t]]
     *   vec /= L2_norm(vec)
     */
    float[] vectorise(String text) {
        String lower = text.toLowerCase();

        // Step 1: greedy tokenise with Python regex
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN_PATTERN.matcher(lower);
        while (m.find()) tokens.add(m.group());

        // Step 2: unigrams + consecutive bigrams
        List<String> terms = new ArrayList<>(tokens);
        for (int i = 0; i < tokens.size() - 1; i++) {
            terms.add(tokens.get(i) + " " + tokens.get(i + 1));
        }

        // Step 3: count term frequency for vocab members only
        Map<String, Integer> tf = new HashMap<>();
        for (String term : terms) {
            if (vocab.containsKey(term)) {
                tf.put(term, tf.getOrDefault(term, 0) + 1);
            }
        }

        // Step 4: compute TF-IDF
        float[] vec = new float[N_TFIDF];
        for (Map.Entry<String, Integer> e : tf.entrySet()) {
            int   idx   = vocab.get(e.getKey());
            int   count = e.getValue();
            if (idx < N_TFIDF) {
                // sublinear_tf is always true in tfidf_params.json
                float tfVal = sublinearTf
                        ? (float)(1.0 + Math.log(count))  // natural log — matches Python math.log
                        : (float) count;
                vec[idx] = tfVal * idfValues[idx];
            }
        }

        // Step 5: L2 normalise
        double sumSq = 0.0;
        for (float v : vec) sumSq += (double) v * v;
        if (sumSq > 0.0) {
            float norm = (float) Math.sqrt(sumSq);
            for (int i = 0; i < vec.length; i++) vec[i] /= norm;
        }

        return vec;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ONNX SESSION RUNNER
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Runs one session and parses the LightGBM probability output.
     *
     * LightGBM ONNX output format:
     *   outputs[0] = int64 tensor — predicted class index
     *   outputs[1] = Sequence<Map<Long,Float>> — class → probability, one entry per sample
     */
    private List<LabelScore> runSession(OrtSession session,
                                        float[][] X,
                                        List<String> labels) throws Exception {
        OnnxTensor inputTensor = OnnxTensor.createTensor(ortEnv, X);
        String     inputName   = session.getInputNames().iterator().next();

        Map<String, OnnxTensor> inputs = new HashMap<>();
        inputs.put(inputName, inputTensor);

        OrtSession.Result result = session.run(inputs);

        float[] proba = new float[labels.size()];

        try {
            Object probOutput = result.get(1).getValue();

            if (probOutput instanceof Map[]) {
                // Standard LightGBM format
                @SuppressWarnings("unchecked")
                Map<Long, Float>[] maps = (Map<Long, Float>[]) probOutput;
                if (maps.length > 0) {
                    for (Map.Entry<Long, Float> e : maps[0].entrySet()) {
                        int idx = e.getKey().intValue();
                        if (idx >= 0 && idx < proba.length) proba[idx] = e.getValue();
                    }
                }
            } else if (probOutput instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<Object, Float> map = (Map<Object, Float>) probOutput;
                for (Map.Entry<Object, Float> e : map.entrySet()) {
                    int idx = ((Number) e.getKey()).intValue();
                    if (idx >= 0 && idx < proba.length) proba[idx] = e.getValue();
                }
            } else {
                // Uniform fallback
                Log.w(TAG, "Unexpected output type: "
                        + (probOutput == null ? "null" : probOutput.getClass().getName()));
                Arrays.fill(proba, 1f / labels.size());
            }
        } finally {
            inputTensor.close();
            result.close();
        }

        // Build sorted LabelScore list
        List<LabelScore> scores = new ArrayList<>(labels.size());
        for (int i = 0; i < labels.size(); i++) {
            scores.add(new LabelScore(labels.get(i), proba[i]));
        }
        scores.sort((a, b) -> Float.compare(b.score, a.score));
        return scores;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ASSET LOADING
    // ═══════════════════════════════════════════════════════════════════════

    private Map<String, Integer> loadVocab(Context ctx) throws Exception {
        String     json = readAssetString(ctx, ASSET_VOCAB);
        JSONObject obj  = new JSONObject(json);
        Map<String, Integer> map = new HashMap<>(obj.length() * 2);
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            map.put(key, obj.getInt(key));
        }
        Log.d(TAG, "Vocab: " + map.size() + " entries");
        return map;
    }

    private void loadParams(Context ctx) throws Exception {
        String     json = readAssetString(ctx, ASSET_PARAMS);
        JSONObject obj  = new JSONObject(json);

        sublinearTf = obj.optBoolean("sublinear_tf", true);

        JSONArray arr = obj.getJSONArray("idf_values");
        idfValues = new float[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            idfValues[i] = (float) arr.getDouble(i);
        }
        Log.d(TAG, "IDF values loaded: " + idfValues.length);
    }

    private String readAssetString(Context ctx, String path) throws Exception {
        InputStream    is     = ctx.getAssets().open(path);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(is, StandardCharsets.UTF_8), 65536);
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = reader.read(buf)) != -1) sb.append(buf, 0, n);
        reader.close();
        return sb.toString();
    }

    private byte[] readAssetBytes(Context ctx, String path) throws Exception {
        InputStream is  = ctx.getAssets().open(path);
        byte[]      buf = is.readAllBytes();
        is.close();
        return buf;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // DEFAULTS / CLEANUP
    // ═══════════════════════════════════════════════════════════════════════

    private OnnxResult defaultResult() {
        List<LabelScore> cats = new ArrayList<>();
        cats.add(new LabelScore("general",       0.30f));
        cats.add(new LabelScore("obstetric",     0.20f));
        cats.add(new LabelScore("infectious",    0.15f));
        cats.add(new LabelScore("haematological",0.10f));
        for (String lbl : new String[]{"nutritional","cardiovascular","gastrointestinal","mental_health","neonatal"}) {
            cats.add(new LabelScore(lbl, 0.05f));
        }
        List<LabelScore> acts = new ArrayList<>();
        acts.add(new LabelScore("chw_review", 0.7f));
        acts.add(new LabelScore("self_care",  0.2f));
        acts.add(new LabelScore("refer_now",  0.1f));
        return new OnnxResult(cats, acts);
    }

    public void close() {
        try {
            if (categorySession != null) categorySession.close();
            if (actionSession   != null) actionSession.close();
            if (ortEnv          != null) ortEnv.close();
        } catch (Exception e) {
            Log.w(TAG, "Error closing sessions", e);
        }
    }
}
