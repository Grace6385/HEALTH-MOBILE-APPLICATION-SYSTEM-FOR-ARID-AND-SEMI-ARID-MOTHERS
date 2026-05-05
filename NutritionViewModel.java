package com.example.healthmother.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.healthmother.engine.knowledge.AvoidanceLookup;
import com.example.healthmother.engine.knowledge.FoodLookup;
import com.example.healthmother.engine.knowledge.MealPlanner;
import com.example.healthmother.engine.knowledge.MlNutritionData;
import com.example.healthmother.model.AnalysisResult;
import com.example.healthmother.utils.AppExecutors;

import java.util.List;

/**
 * NutritionViewModel — ML-only version.
 *
 * Replaces all KnowledgeBase / FoodLookup / AvoidanceLookup / MealPlanner
 * calls with MlNutritionData.resolve(), which derives the nutrition plan
 * entirely from the ML model's embedded NUTRITION_GUIDE (infer.py).
 *
 * The AnalysisResult.conditionId field now carries the ICD-11 code,
 * and conditionName + the category derived from the ONNX result
 * drive nutrition routing.
 */
public class NutritionViewModel extends AndroidViewModel {

    private final MutableLiveData<List<FoodLookup.FoodItem>>      foods
            = new MutableLiveData<>();
    private final MutableLiveData<List<AvoidanceLookup.AvoidItem>> avoidance
            = new MutableLiveData<>();
    private final MutableLiveData<List<MealPlanner.MealSlot>>     mealPlan
            = new MutableLiveData<>();
    private final MutableLiveData<String>  rationale     = new MutableLiveData<>("");
    private final MutableLiveData<String>  conditionName = new MutableLiveData<>("");
    private final MutableLiveData<Boolean> isLoading     = new MutableLiveData<>(false);

    private String lastConditionId = null;

    public NutritionViewModel(@NonNull Application application) {
        super(application);
    }

    /**
     * Loads nutrition data for the given AnalysisResult.
     * Skips reload if conditionId is unchanged.
     *
     * @param result  AnalysisResult from SymptomViewModel. May be null.
     */
    public void load(AnalysisResult result) {
        String condId   = result != null && result.conditionId   != null ? result.conditionId   : "";
        String condName = result != null && result.conditionName != null ? result.conditionName : "General Pregnancy";

        if (condId.equals(lastConditionId != null ? lastConditionId : "")) return;
        lastConditionId = condId;

        isLoading.setValue(true);
        conditionName.setValue(condName);

        // Extract fields needed before background thread
        final String fCondName    = condName;
        final String fSymptomText = ""; // raw text no longer needed — conditionName carries enough signal

        AppExecutors.io().execute(() -> {
            // Derive category hint from conditionId format (not strictly needed —
            // MlNutritionData uses keyword matching on conditionName)
            MlNutritionData.NutritionResult nr =
                    MlNutritionData.resolve(fCondName, null, fCondName);

            AppExecutors.main().execute(() -> {
                foods.setValue(nr.foods);
                avoidance.setValue(nr.avoidance);
                mealPlan.setValue(nr.mealPlan);
                rationale.setValue(nr.rationale);
                isLoading.setValue(false);
            });
        });
    }

    /**
     * Convenience overload — load by conditionId + conditionName only.
     * Used by NutritionFragment when it receives conditionId from SymptomViewModel.
     */
    public void load(String conditionId, String condName) {
        AnalysisResult proxy = new AnalysisResult(
                conditionId, condName != null ? condName : "",
                com.example.healthmother.model.Severity.LOW, 0f,
                "", java.util.Collections.emptyList(),
                java.util.Collections.emptyList(), "", "");
        load(proxy);
    }

    public void forceReload(String conditionId, String condName) {
        lastConditionId = null;
        load(conditionId, condName);
    }

    public LiveData<List<FoodLookup.FoodItem>>       getFoods()         { return foods; }
    public LiveData<List<AvoidanceLookup.AvoidItem>> getAvoidance()     { return avoidance; }
    public LiveData<List<MealPlanner.MealSlot>>      getMealPlan()      { return mealPlan; }
    public LiveData<String>                          getRationale()     { return rationale; }
    public LiveData<String>                          getConditionName() { return conditionName; }
    public LiveData<Boolean>                         getIsLoading()     { return isLoading; }
}
