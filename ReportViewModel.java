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
import com.example.healthmother.model.Severity;
import com.example.healthmother.utils.AppExecutors;
import com.example.healthmother.utils.DateUtils;
import com.example.healthmother.utils.PrefsManager;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

/**
 * ReportViewModel — ML-only version.
 *
 * Assembles the Report from AnalysisResult + PrefsManager + MlNutritionData.
 * KnowledgeBase / FoodLookup / AvoidanceLookup / MealPlanner are gone.
 * The icd11Code comes directly from AnalysisResult.conditionId (which
 * OnnxInferenceEngine now stores the ICD-11 code in).
 */
public class ReportViewModel extends AndroidViewModel {

    // ── Report value object ───────────────────────────────────────────────
    public static final class Report {
        public final String patientName;
        public final String region;
        public final String reportDate;
        public final int    weeksPregnant;
        public final int    trimester;
        public final String dueDate;

        public final String   conditionName;
        public final String   icd11Code;
        public final String   category;
        public final Severity severity;
        public final int      confidencePercent;
        public final String   explanation;
        public final String   prognosis;
        public final String   engineVersion;

        public final List<String> actions;
        public final List<String> alerts;

        public final List<FoodLookup.FoodItem>       recommendedFoods;
        public final List<AvoidanceLookup.AvoidItem> foodsToAvoid;
        public final List<MealPlanner.MealSlot>      mealPlan;
        public final String                          nutritionRationale;
        public final String                          disclaimer;

        Report(String patientName, String region, String reportDate,
               int weeksPregnant, int trimester, String dueDate,
               String conditionName, String icd11Code, String category,
               Severity severity, int confidencePercent,
               String explanation, String prognosis, String engineVersion,
               List<String> actions, List<String> alerts,
               List<FoodLookup.FoodItem> recommendedFoods,
               List<AvoidanceLookup.AvoidItem> foodsToAvoid,
               List<MealPlanner.MealSlot> mealPlan,
               String nutritionRationale, String disclaimer) {
            this.patientName       = patientName;
            this.region            = region;
            this.reportDate        = reportDate;
            this.weeksPregnant     = weeksPregnant;
            this.trimester         = trimester;
            this.dueDate           = dueDate;
            this.conditionName     = conditionName;
            this.icd11Code         = icd11Code;
            this.category          = category;
            this.severity          = severity;
            this.confidencePercent = confidencePercent;
            this.explanation       = explanation;
            this.prognosis         = prognosis;
            this.engineVersion     = engineVersion;
            this.actions           = actions;
            this.alerts            = alerts;
            this.recommendedFoods  = recommendedFoods;
            this.foodsToAvoid      = foodsToAvoid;
            this.mealPlan          = mealPlan;
            this.nutritionRationale= nutritionRationale;
            this.disclaimer        = disclaimer;
        }

        public String trimesterOrdinal() {
            switch (trimester) {
                case 1:  return "1st";
                case 2:  return "2nd";
                case 3:  return "3rd";
                default: return trimester + "th";
            }
        }
    }

    private final MutableLiveData<Report>  report    = new MutableLiveData<>(null);
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private String lastConditionId = null;

    public ReportViewModel(@NonNull Application application) {
        super(application);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // BUILD
    // ═══════════════════════════════════════════════════════════════════════

    public void buildReport(AnalysisResult result) {
        if (result == null) { report.setValue(null); return; }

        String cid = result.conditionId != null ? result.conditionId : "";
        if (cid.equals(lastConditionId != null ? lastConditionId : "")) return;
        lastConditionId = cid;

        isLoading.setValue(true);

        AppExecutors.io().execute(() -> {
            PrefsManager prefs = new PrefsManager(getApplication());

            String name       = prefs.getPatientName();
            String region     = prefs.getPatientRegion();
            int    weeks      = prefs.getWeeksPregnant();
            int    trimester  = prefs.getTrimester();
            String dueDate    = formatDate(prefs.getDueDate());
            String reportDate = DateUtils.todayDisplay();

            // icd11Code is now stored directly in conditionId by OnnxInferenceEngine
            String icd11Code = result.conditionId != null ? result.conditionId : "";

            // Nutrition from ML model
            MlNutritionData.NutritionResult nr =
                    MlNutritionData.resolve(result.conditionName, null, result.conditionName);

            String disclaimer =
                    "This report was generated by the MamaSheria diagnostic engine ("
                    + result.modelVersion + ") using clinical guidelines from the "
                    + "World Health Organization and Kenya Ministry of Health RMNCH Protocol. "
                    + "It is intended to support Community Health Workers and does not replace "
                    + "clinical judgement. All RED FLAG conditions require immediate facility referral.";

            Report built = new Report(
                    name.isEmpty() ? "Patient" : name,
                    region.isEmpty() ? "Kenya" : region,
                    reportDate, weeks, trimester, dueDate,
                    result.conditionName,
                    icd11Code,
                    "",  // category not stored in AnalysisResult — omit from report
                    result.severity,
                    result.confidencePercent(),
                    result.explanation,
                    result.prognosis,
                    result.modelVersion,
                    result.actions,
                    result.alerts,
                    nr.foods,
                    nr.avoidance,
                    nr.mealPlan,
                    nr.rationale,
                    disclaimer
            );

            AppExecutors.main().execute(() -> {
                report.setValue(built);
                isLoading.setValue(false);
            });
        });
    }

    public LiveData<Report>  getReport()    { return report; }
    public LiveData<Boolean> getIsLoading() { return isLoading; }

    private String formatDate(String isoDate) {
        if (isoDate == null || isoDate.isEmpty()) return "Not set";
        try {
            java.util.Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate);
            return new SimpleDateFormat("d MMM yyyy", Locale.US).format(d);
        } catch (Exception e) { return isoDate; }
    }
}
