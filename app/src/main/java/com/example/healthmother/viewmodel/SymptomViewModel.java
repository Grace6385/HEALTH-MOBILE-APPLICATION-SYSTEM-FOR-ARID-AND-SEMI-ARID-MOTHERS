package com.example.healthmother.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.healthmother.engine.RecommendationEngine;
import com.example.healthmother.model.AnalysisResult;
import com.example.healthmother.utils.AppExecutors;
import com.example.healthmother.utils.PrefsManager;

import java.util.ArrayList;
import java.util.List;

/**
 * SymptomViewModel — Activity-scoped, shared by all 3 downstream screens.
 *
 * ML initialisation:
 *   On first construction, a background thread calls engine.initMl() to
 *   load the ONNX models and ICD lookup. isModelReady LiveData updates
 *   when loading completes. While loading, analysis still works via the
 *   JSON fallback path (zero user-visible delay).
 */
public class SymptomViewModel extends AndroidViewModel {

    // ── LiveData ──────────────────────────────────────────────────────────
    private final MutableLiveData<String>         symptomText  = new MutableLiveData<>("");
    private final MutableLiveData<List<String>>   selectedTags = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<AnalysisResult> result       = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean>        isAnalysing  = new MutableLiveData<>(false);
    private final MutableLiveData<String>         errorMsg     = new MutableLiveData<>(null);
    /**
     * True once the ONNX models have finished loading.
     * Observers can show a subtle "ML ready" indicator, but the UI
     * must never block on this — JSON fallback works immediately.
     */
    private final MutableLiveData<Boolean>        isModelReady = new MutableLiveData<>(false);

    // ── Engine ────────────────────────────────────────────────────────────
    private final RecommendationEngine engine;

    public SymptomViewModel(@NonNull Application application) {
        super(application);
        engine = new RecommendationEngine(application);
        // Kick off ML init in background — non-blocking
        AppExecutors.io().execute(() -> {
            boolean ok = engine.initMl(application);
            AppExecutors.main().execute(() -> isModelReady.setValue(ok));
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PUBLIC ACTIONS
    // ═══════════════════════════════════════════════════════════════════════

    public void setSymptomText(String text) {
        symptomText.setValue(text);
        if (text != null && !text.trim().isEmpty()) errorMsg.setValue(null);
    }

    public void toggleTag(String tag) {
        List<String> cur = selectedTags.getValue();
        List<String> upd = cur != null ? new ArrayList<>(cur) : new ArrayList<>();
        if (upd.contains(tag)) upd.remove(tag);
        else upd.add(tag);
        selectedTags.setValue(upd);
    }

    /** Clears everything — text, tags, result, error. */
    public void clearAll() {
        symptomText.setValue("");
        selectedTags.setValue(new ArrayList<>());
        result.setValue(null);
        errorMsg.setValue(null);
        isAnalysing.setValue(false);
    }

    /**
     * Clears ONLY the result, leaving symptomText and selectedTags intact.
     * Used by the "Refine symptoms" flow on the result screen.
     */
    /** Clears all selected chip tags. Called when the clear icon is tapped. */
    public void clearTags() {
        selectedTags.setValue(new java.util.ArrayList<>());
    }

    public void clearResult() {
        result.setValue(null);
        errorMsg.setValue(null);
    }

    public void analyse() {
        String       text = symptomText.getValue() != null ? symptomText.getValue() : "";
        List<String> tags = selectedTags.getValue() != null
                ? new ArrayList<>(selectedTags.getValue()) : new ArrayList<>();

        if (text.trim().isEmpty() && tags.isEmpty()) {
            errorMsg.setValue("Please describe your symptoms or tap a symptom chip above.");
            return;
        }

        isAnalysing.setValue(true);
        errorMsg.setValue(null);

        final String       capturedText = text;
        final List<String> capturedTags = tags;

        AppExecutors.io().execute(() -> {
            AnalysisResult analysisResult = engine.analyse(capturedText, capturedTags);

            AppExecutors.main().execute(() -> {
                isAnalysing.setValue(false);

                if (analysisResult.conditionName.equals("Input Needed")
                        || analysisResult.conditionName.equals("Analysis Error")) {
                    errorMsg.setValue(analysisResult.explanation);
                    return;
                }

                result.setValue(analysisResult);
                errorMsg.setValue(null);

                if (analysisResult.hasMatch()) {
                    new PrefsManager(getApplication()).saveLastAnalysis(
                            analysisResult.conditionName,
                            analysisResult.severity.display(),
                            System.currentTimeMillis()
                    );
                }
            });
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // LIVEDATA GETTERS
    // ═══════════════════════════════════════════════════════════════════════

    public LiveData<String>         getSymptomText()  { return symptomText; }
    public LiveData<List<String>>   getSelectedTags() { return selectedTags; }
    public LiveData<AnalysisResult> getResult()       { return result; }
    public LiveData<Boolean>        getIsAnalysing()  { return isAnalysing; }
    public LiveData<String>         getErrorMsg()     { return errorMsg; }
    public LiveData<Boolean>        getIsModelReady() { return isModelReady; }
    public boolean                  hasResult()       { return result.getValue() != null
            && result.getValue().hasMatch(); }
}