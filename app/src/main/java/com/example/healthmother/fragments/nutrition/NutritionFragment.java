package com.example.healthmother.fragments.nutrition;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.healthmother.R;
import com.example.healthmother.engine.knowledge.AvoidanceLookup;
import com.example.healthmother.engine.knowledge.FoodLookup;
import com.example.healthmother.engine.knowledge.MealPlanner;
import com.example.healthmother.engine.knowledge.MlNutritionData;
import com.example.healthmother.model.AnalysisResult;
import com.example.healthmother.viewmodel.NutritionViewModel;
import com.example.healthmother.viewmodel.SymptomViewModel;
import com.google.android.material.button.MaterialButton;

import java.util.List;

/**
 * NutritionFragment — ML-only nutrition display.
 *
 * Replaced the old hardcoded getFoodsForCondition() (3 categories, generic)
 * with proper calls to NutritionViewModel → MlNutritionData, which covers
 * all 17 symptom categories from infer.py's NUTRITION_GUIDE + get_nutrition().
 *
 * Data flow:
 *   SymptomViewModel.getResult()
 *     → NutritionViewModel.load(conditionName, category, symptomText)
 *       → MlNutritionData.resolve()
 *         → foods / avoidance / meal plan / rationale LiveData
 *           → UI
 */
public class NutritionFragment extends Fragment {

    private SymptomViewModel   symptomViewModel;
    private NutritionViewModel nutritionViewModel;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_nutrition, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Activity-scoped — shared with SymptomResultFragment
        symptomViewModel = new ViewModelProvider(requireActivity())
                .get(SymptomViewModel.class);

        // Fragment-scoped — owns nutrition data
        nutritionViewModel = new ViewModelProvider(this)
                .get(NutritionViewModel.class);

        // Wire "Check symptoms first" button
        MaterialButton btnCheck = view.findViewById(R.id.btn_go_to_symptoms);
        if (btnCheck != null) {
            btnCheck.setOnClickListener(v ->
                    Navigation.findNavController(v).navigate(R.id.symptomInputFragment));
        }

        // Observe analysis result — when it changes, load nutrition
        symptomViewModel.getResult().observe(getViewLifecycleOwner(), result -> {
            if (result != null && isValidMedicalResult(result)) {
                // Use the raw symptom text the user typed — NOT result.explanation.
                // The explanation contains clinical text (e.g. "...swelling or blurred
                // vision...") that would incorrectly trigger the wrong nutrition category.
                // The raw symptom text ("headache") routes nutrition correctly.
                String rawSymptoms = symptomViewModel.getSymptomText().getValue();
                String symptomHint = (rawSymptoms != null && !rawSymptoms.isEmpty())
                        ? rawSymptoms
                        : result.conditionName;
                nutritionViewModel.loadFromResult(result, symptomHint);
            } else {
                // No result, off-topic input, or no-match — show empty state,
                // never show generic nutrition for unmatched/invalid input.
                showNoResultState(view);
            }
        });

        // Observe nutrition data LiveData
        nutritionViewModel.getFoods().observe(getViewLifecycleOwner(), foods -> {
            if (foods != null) renderFoods(view, foods);
        });

        nutritionViewModel.getAvoidance().observe(getViewLifecycleOwner(), avoidance -> {
            if (avoidance != null) renderAvoidance(view, avoidance);
        });

        nutritionViewModel.getMealPlan().observe(getViewLifecycleOwner(), mealPlan -> {
            if (mealPlan != null) renderMealPlan(view, mealPlan);
        });

        // Rationale paragraph removed — not shown to end users

        // "Nutrition plan for: X" subtitle removed — not shown to users
        View nutritionConditionView = view.findViewById(R.id.tv_nutrition_condition);
        if (nutritionConditionView != null) nutritionConditionView.setVisibility(View.GONE);

        nutritionViewModel.getIsLoading().observe(getViewLifecycleOwner(), loading -> {
            View planContent = view.findViewById(R.id.layout_plan_content);
            if (planContent != null && loading != null) {
                // Keep content visible (avoids flash), loading is fast
            }
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RENDER FOODS TO EAT
    // Uses FoodItem.name (bold), .reason (green — why), .howTo (secondary — how)
    // Matches Python CLI output: name / Why / How
    // ═══════════════════════════════════════════════════════════════════════

    private void renderFoods(View root, List<FoodLookup.FoodItem> foods) {
        LinearLayout container = root.findViewById(R.id.foods_container);
        if (container == null) return;
        container.removeAllViews();

        View noResult = root.findViewById(R.id.layout_no_result);
        View planContent = root.findViewById(R.id.layout_plan_content);
        if (noResult != null) noResult.setVisibility(View.GONE);
        if (planContent != null) planContent.setVisibility(View.VISIBLE);

        for (FoodLookup.FoodItem food : foods) {
            container.addView(buildFoodRow(food.name, food.reason, food.howTo));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RENDER AVOIDANCE
    // ═══════════════════════════════════════════════════════════════════════

    private void renderAvoidance(View root, List<AvoidanceLookup.AvoidItem> avoidance) {
        LinearLayout container = root.findViewById(R.id.avoid_container);
        if (container == null) return;
        container.removeAllViews();

        for (AvoidanceLookup.AvoidItem item : avoidance) {
            // Show name + reason if reason is present
            String text = item.name;
            if (item.reason != null && !item.reason.isEmpty()) {
                text = item.name + " — " + item.reason;
            }
            container.addView(buildAvoidRow(text));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RENDER MEAL PLAN
    // ═══════════════════════════════════════════════════════════════════════

    private void renderMealPlan(View root, List<MealPlanner.MealSlot> mealPlan) {
        LinearLayout container = root.findViewById(R.id.meal_plan_container);
        if (container == null) return;
        container.removeAllViews();

        for (MealPlanner.MealSlot slot : mealPlan) {
            container.addView(buildMealRow(slot.label, slot.suggestion, slot.keyNutrient));
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RENDER RATIONALE
    // ═══════════════════════════════════════════════════════════════════════

    private void renderRationale(View root, String rationale) {
        // Rationale paragraph hidden — users don't need the clinical explanation
        TextView tv = root.findViewById(R.id.tv_nutrition_rationale);
        if (tv != null) tv.setVisibility(View.GONE);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // VIEW BUILDERS
    // ═══════════════════════════════════════════════════════════════════════

    private View buildFoodRow(String name, String reason, String howTo) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(0, 0, 0, dp(14));

        TextView tvName = new TextView(requireContext());
        tvName.setText(name);
        tvName.setTextSize(14);
        tvName.setTypeface(null, android.graphics.Typeface.BOLD);
        tvName.setTextColor(getResources().getColor(R.color.text_primary, null));

        card.addView(tvName);

        if (reason != null && !reason.isEmpty()) {
            TextView tvReason = new TextView(requireContext());
            tvReason.setText(reason);
            tvReason.setTextSize(12);
            tvReason.setTextColor(getResources().getColor(R.color.green_primary, null));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(2);
            tvReason.setLayoutParams(lp);
            card.addView(tvReason);
        }

        if (howTo != null && !howTo.isEmpty()) {
            TextView tvHow = new TextView(requireContext());
            tvHow.setText(howTo);
            tvHow.setTextSize(12);
            tvHow.setTextColor(getResources().getColor(R.color.text_secondary, null));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(1);
            tvHow.setLayoutParams(lp);
            card.addView(tvHow);
        }

        // Divider
        View div = new View(requireContext());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        divLp.topMargin = dp(12);
        div.setLayoutParams(divLp);
        div.setBackgroundColor(getResources().getColor(R.color.border_light, null));
        card.addView(div);

        return card;
    }

    private View buildAvoidRow(String text) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(8));

        TextView bullet = new TextView(requireContext());
        bullet.setText("\u2022");
        bullet.setTextSize(14);
        bullet.setTextColor(getResources().getColor(R.color.alert_red, null));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        bullet.setLayoutParams(lp);

        TextView tv = new TextView(requireContext());
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(getResources().getColor(R.color.text_primary, null));

        row.addView(bullet);
        row.addView(tv);
        return row;
    }

    private View buildMealRow(String label, String suggestion, String keyNutrient) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(0, 0, 0, dp(12));

        TextView tvLabel = new TextView(requireContext());
        tvLabel.setText(label);
        tvLabel.setTextSize(12);
        tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        tvLabel.setTextColor(getResources().getColor(R.color.green_primary, null));
        card.addView(tvLabel);

        TextView tvSuggestion = new TextView(requireContext());
        tvSuggestion.setText(suggestion);
        tvSuggestion.setTextSize(13);
        tvSuggestion.setTextColor(getResources().getColor(R.color.text_primary, null));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        tvSuggestion.setLayoutParams(slp);
        card.addView(tvSuggestion);

        if (keyNutrient != null && !keyNutrient.isEmpty()) {
            TextView tvNutrient = new TextView(requireContext());
            tvNutrient.setText(keyNutrient);
            tvNutrient.setTextSize(11);
            tvNutrient.setTextColor(getResources().getColor(R.color.text_secondary, null));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(1);
            tvNutrient.setLayoutParams(nlp);
            card.addView(tvNutrient);
        }

        // Divider
        View div = new View(requireContext());
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        divLp.topMargin = dp(10);
        div.setLayoutParams(divLp);
        div.setBackgroundColor(getResources().getColor(R.color.border_light, null));
        card.addView(div);

        return card;
    }

    private void showNoResultState(View view) {
        View noResult  = view.findViewById(R.id.layout_no_result);
        View planContent = view.findViewById(R.id.layout_plan_content);
        if (noResult != null)   noResult.setVisibility(View.VISIBLE);
        if (planContent != null) planContent.setVisibility(View.GONE);
    }


    /**
     * Returns true only when the result is a genuine matched medical condition
     * that warrants showing a nutrition plan.
     *
     * Returns false for:
     *   - "Symptoms Not Matched"  — user typed non-medical text (e.g. "table")
     *   - "Input Needed"          — empty or too-vague input
     *   - "Analysis Error"        — engine failure
     *   - "Analysis Engine Loading" — ONNX not ready yet
     */
    private boolean isValidMedicalResult(com.example.healthmother.model.AnalysisResult r) {
        if (r == null) return false;
        String name = r.conditionName != null ? r.conditionName : "";
        // Reject all non-match sentinel names
        if (name.equals("Symptoms Not Matched")) return false;
        if (name.equals("Input Needed"))          return false;
        if (name.equals("Analysis Error"))        return false;
        if (name.equals("Analysis Engine Loading")) return false;
        // Must have a real ICD-11 code or a non-empty condition name
        boolean hasCode = r.conditionId != null && !r.conditionId.isEmpty();
        boolean hasName = !name.isEmpty();
        return hasCode || hasName;
    }

    /**
     * Strips ICD clinical suffixes not useful to end users.
     * "Headache, not elsewhere classified" → "Headache"
     */
    private String cleanConditionName(String name) {
        if (name == null) return "";
        String clean = name;
        String[] suffixes = {
                ", not elsewhere classified",
                ", unspecified",
                " not elsewhere classified",
                " unspecified",
                " (NEC)", ", NEC", " NOS", ", NOS",
        };
        for (String s : suffixes) {
            int idx = clean.toLowerCase().indexOf(s.toLowerCase());
            if (idx != -1) clean = clean.substring(0, idx);
        }
        return clean.trim();
    }

    private int dp(int v) {
        return Math.round(v * requireContext().getResources().getDisplayMetrics().density);
    }
}