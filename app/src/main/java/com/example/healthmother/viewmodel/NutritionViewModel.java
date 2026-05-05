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
 * NutritionViewModel — ML-only.
 *
 * All nutrition data comes from MlNutritionData.resolve(), which is a
 * complete Java port of infer.py's NUTRITION_GUIDE + get_nutrition().
 *
 * The old NutritionFragment had its own hardcoded getFoodsForCondition()
 * with only 3 categories. That is now deleted — NutritionFragment
 * observes this ViewModel's LiveData instead.
 */
public class NutritionViewModel extends AndroidViewModel {

    private final MutableLiveData<List<FoodLookup.FoodItem>>       foods
            = new MutableLiveData<>();
    private final MutableLiveData<List<AvoidanceLookup.AvoidItem>> avoidance
            = new MutableLiveData<>();
    private final MutableLiveData<List<MealPlanner.MealSlot>>      mealPlan
            = new MutableLiveData<>();
    private final MutableLiveData<String>  rationale     = new MutableLiveData<>("");
    private final MutableLiveData<String>  conditionName = new MutableLiveData<>("");
    private final MutableLiveData<Boolean> isLoading     = new MutableLiveData<>(false);

    // Cache key — prevents reloading when navigating between tabs
    private String lastKey = null;

    public NutritionViewModel(@NonNull Application application) {
        super(application);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PRIMARY LOAD — called by NutritionFragment with full AnalysisResult
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Resolves nutrition from a full AnalysisResult.
     * Uses conditionName + symptomHint for precise keyword routing,
     * matching infer.py's get_nutrition(category, symptom_text, condition_title).
     *
     * @param result      AnalysisResult from SymptomViewModel
     * @param symptomHint raw symptom text — used for keyword matching
     */
    public void loadFromResult(AnalysisResult result, String symptomHint) {
        if (result == null) return;

        String key = result.conditionId != null ? result.conditionId : result.conditionName;
        if (key != null && key.equals(lastKey)) return;
        lastKey = key;

        isLoading.setValue(true);
        conditionName.setValue(result.conditionName != null ? result.conditionName : "");

        final String condName   = result.conditionName != null ? result.conditionName : "";
        final String catHint    = extractCategory(result.modelVersion, result.explanation);
        final String symptomStr = symptomHint != null ? symptomHint : condName;

        AppExecutors.io().execute(() -> {
            // MlNutritionData.resolve() mirrors infer.py get_nutrition() exactly:
            //   keyword matches on symptom text first, then category fallback
            MlNutritionData.NutritionResult nr =
                    MlNutritionData.resolve(condName, catHint, symptomStr);

            AppExecutors.main().execute(() -> {
                foods.setValue(nr.foods);
                avoidance.setValue(nr.avoidance);
                mealPlan.setValue(nr.mealPlan);
                rationale.setValue(nr.rationale);
                isLoading.setValue(false);
            });
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // SECONDARY LOAD — called by ReportViewModel and old call sites
    // ═══════════════════════════════════════════════════════════════════════

    public void load(String conditionId, String condName) {
        String key = conditionId != null && !conditionId.isEmpty() ? conditionId : condName;
        if (key != null && key.equals(lastKey)) return;
        lastKey = key;

        isLoading.setValue(true);
        conditionName.setValue(condName != null ? condName : "");

        final String cn = condName != null ? condName : "";

        AppExecutors.io().execute(() -> {
            MlNutritionData.NutritionResult nr =
                    MlNutritionData.resolve(cn, null, cn);

            AppExecutors.main().execute(() -> {
                foods.setValue(nr.foods);
                avoidance.setValue(nr.avoidance);
                mealPlan.setValue(nr.mealPlan);
                rationale.setValue(nr.rationale);
                isLoading.setValue(false);
            });
        });
    }

    public void forceReload(String conditionId, String condName) {
        lastKey = null;
        load(conditionId, condName);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // LIVEDATA GETTERS
    // ═══════════════════════════════════════════════════════════════════════

    public LiveData<List<FoodLookup.FoodItem>>       getFoods()         { return foods; }
    public LiveData<List<AvoidanceLookup.AvoidItem>> getAvoidance()     { return avoidance; }
    public LiveData<List<MealPlanner.MealSlot>>      getMealPlan()      { return mealPlan; }
    public LiveData<String>                          getRationale()     { return rationale; }
    public LiveData<String>                          getConditionName() { return conditionName; }
    public LiveData<Boolean>                         getIsLoading()     { return isLoading; }

    // ═══════════════════════════════════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Tries to extract category keyword from explanation text.
     * e.g. "Category: Infectious" → "infectious"
     * Used as the category fallback in MlNutritionData.resolve().
     */
    private String extractCategory(String modelVersion, String explanation) {
        if (explanation == null) return null;
        String lower = explanation.toLowerCase();
        String[] cats = {"obstetric","mental_health","infectious","haematological",
                "nutritional","cardiovascular","gastrointestinal","neonatal","general"};
        for (String cat : cats) {
            if (lower.contains(cat.replace("_", " ")) || lower.contains(cat)) return cat;
        }
        return null;
    }
}