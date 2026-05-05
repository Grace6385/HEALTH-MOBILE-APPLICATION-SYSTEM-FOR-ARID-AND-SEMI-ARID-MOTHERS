package com.example.healthmother.fragments.report;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.healthmother.R;
import com.example.healthmother.engine.knowledge.AvoidanceLookup;
import com.example.healthmother.engine.knowledge.FoodLookup;
import com.example.healthmother.engine.knowledge.MealPlanner;
import com.example.healthmother.utils.AccessibilityUtils;
import com.example.healthmother.utils.AppExecutors;
import com.example.healthmother.utils.ReportExporter;
import com.example.healthmother.viewmodel.ReportViewModel;
import com.example.healthmother.viewmodel.SymptomViewModel;
import com.google.android.material.button.MaterialButton;

/**
 * ReportFragment
 *
 * Save PDF: the button is added programmatically at the bottom of
 * layoutHasResult after the report renders — no XML change required.
 * This avoids the "Cannot resolve symbol 'btn_save_pdf'" error that
 * occurs when the layout file has not been updated yet.
 */
public class ReportFragment extends Fragment {

    private SymptomViewModel symptomViewModel;
    private ReportViewModel  reportViewModel;

    private View         layoutNoResult;
    private LinearLayout layoutHasResult;

    // Save PDF button — created programmatically, no XML ID needed
    private MaterialButton btnSavePdf = null;

    // Hold the current report so the button can access it
    private ReportViewModel.Report currentReport = null;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_report, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        symptomViewModel = new ViewModelProvider(requireActivity()).get(SymptomViewModel.class);
        reportViewModel  = new ViewModelProvider(this).get(ReportViewModel.class);

        layoutNoResult  = view.findViewById(R.id.layout_no_result);
        layoutHasResult = view.findViewById(R.id.layout_has_result);

        // "Check My Symptoms" button in the empty state
        MaterialButton btnSymptoms = view.findViewById(R.id.btn_go_to_symptoms);
        if (btnSymptoms != null) {
            btnSymptoms.setOnClickListener(v ->
                    Navigation.findNavController(v).navigate(R.id.symptomInputFragment));
        }

        // Observe analysis result
        symptomViewModel.getResult().observe(getViewLifecycleOwner(), result -> {
            if (result != null) {
                reportViewModel.buildReport(result);
            } else {
                showNoResult();
            }
        });

        // Observe assembled Report
        reportViewModel.getReport().observe(getViewLifecycleOwner(), report -> {
            if (report != null) {
                currentReport = report;
                renderReport(report);
            } else {
                currentReport = null;
                showNoResult();
            }
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // PDF EXPORT
    // ═══════════════════════════════════════════════════════════════════════

    private void savePdf() {
        if (currentReport == null) {
            Toast.makeText(requireContext(),
                    "No report to save yet.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (btnSavePdf != null) {
            btnSavePdf.setEnabled(false);
            btnSavePdf.setText("Saving…");
        }

        final ReportViewModel.Report reportToSave = currentReport;

        AppExecutors.io().execute(() -> {
            ReportExporter.ExportResult result =
                    ReportExporter.export(requireContext(), reportToSave);

            AppExecutors.main().execute(() -> {
                if (!isAdded()) return;

                if (btnSavePdf != null) {
                    btnSavePdf.setEnabled(true);
                    btnSavePdf.setText("⬇  Save as PDF");
                }

                if (result.success) {
                    Toast.makeText(requireContext(),
                            "Saved to Downloads:\n" + result.fileName,
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(requireContext(),
                            "Could not save PDF:\n" + result.errorMessage,
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // RENDERING
    // ═══════════════════════════════════════════════════════════════════════

    private void renderReport(ReportViewModel.Report r) {
        if (layoutNoResult  != null) layoutNoResult.setVisibility(View.GONE);
        if (layoutHasResult == null) return;

        layoutHasResult.setVisibility(View.VISIBLE);
        layoutHasResult.removeAllViews();
        layoutHasResult.setPadding(px(18), 0, px(18), px(32));

        // Reset the button reference so it is re-created fresh each render
        btnSavePdf = null;

        // 1. Patient snapshot
        addSectionHeader(layoutHasResult, "PATIENT SUMMARY");
        addCard(layoutHasResult, layout -> {
            addLabelValue(layout, "Patient",
                    r.patientName.isEmpty() ? "Not recorded" : r.patientName);
            addLabelValue(layout, "Region",
                    r.region.isEmpty() ? "Kenya" : r.region);
            addLabelValue(layout, "Report date", r.reportDate);
            if (r.weeksPregnant > 0) {
                addLabelValue(layout, "Gestation", r.weeksPregnant + " weeks ("
                        + r.trimesterOrdinal() + " trimester)");
            }
            if (!r.dueDate.equals("Not set")) {
                addLabelValue(layout, "Due date", r.dueDate);
            }
        });

        // 2. Diagnosis summary
        addSectionHeader(layoutHasResult, "DIAGNOSIS SUMMARY");
        addCard(layoutHasResult, layout -> {
            TextView tvCondition = view(layout);
            tvCondition.setText(r.conditionName);
            tvCondition.setTextSize(17);
            tvCondition.setTypeface(null, Typeface.BOLD);
            tvCondition.setTextColor(color(R.color.text_primary));
            tvCondition.setPadding(0, 0, 0, px(6));
            layout.addView(tvCondition);

            addLabelValue(layout, "Severity", r.severity.display());
            if (r.icd11Code != null && !r.icd11Code.isEmpty())
                addLabelValue(layout, "ICD-11 code", r.icd11Code);
            if (r.category != null && !r.category.isEmpty())
                addLabelValue(layout, "Category", r.category.replace("_", " "));
            addLabelValue(layout, "Engine confidence", r.confidencePercent + "%");
            addLabelValue(layout, "Engine version", r.engineVersion);
        });

        // 3. Clinical explanation
        if (r.explanation != null && !r.explanation.isEmpty()) {
            addSectionHeader(layoutHasResult, "CLINICAL EXPLANATION");
            addCard(layoutHasResult, layout -> {
                TextView tv = view(layout);
                tv.setText(r.explanation);
                tv.setTextSize(13);
                tv.setTextColor(color(R.color.text_primary));
                tv.setLineSpacing(px(3), 1f);
                layout.addView(tv);
            });
        }

        // 4. Recommended actions
        if (r.actions != null && !r.actions.isEmpty()) {
            addSectionHeader(layoutHasResult, "RECOMMENDED ACTIONS");
            addCard(layoutHasResult, layout -> {
                for (int i = 0; i < r.actions.size(); i++) {
                    layout.addView(numberedRow(i + 1, r.actions.get(i)));
                }
            });
        }

        // 5. Warning signs
        if (r.alerts != null && !r.alerts.isEmpty()) {
            addSectionHeader(layoutHasResult, "WARNING SIGNS — SEEK CARE IF");
            addCard(layoutHasResult, layout -> {
                for (String alert : r.alerts) {
                    layout.addView(bulletRow(alert, R.color.alert_red));
                }
            });
        }

        // 6. Prognosis
        if (r.prognosis != null && !r.prognosis.isEmpty()) {
            addSectionHeader(layoutHasResult, "PROGNOSIS");
            addCard(layoutHasResult, layout -> {
                TextView tv = view(layout);
                tv.setText(r.prognosis);
                tv.setTextSize(13);
                tv.setTextColor(color(R.color.text_primary));
                tv.setLineSpacing(px(3), 1f);
                layout.addView(tv);
            });
        }

        // 7. Nutritional guidance
        if (r.nutritionRationale != null && !r.nutritionRationale.isEmpty()) {
            addSectionHeader(layoutHasResult, "NUTRITIONAL GUIDANCE");
            addCard(layoutHasResult, layout -> {
                TextView tv = view(layout);
                tv.setText(r.nutritionRationale);
                tv.setTextSize(13);
                tv.setTextColor(color(R.color.text_secondary));
                tv.setLineSpacing(px(3), 1f);
                layout.addView(tv);
            });
        }

        // 8. Recommended foods
        if (r.recommendedFoods != null && !r.recommendedFoods.isEmpty()) {
            addSectionHeader(layoutHasResult, "RECOMMENDED FOODS (ASAL-AVAILABLE)");
            addCard(layoutHasResult, layout -> {
                for (FoodLookup.FoodItem food : r.recommendedFoods) {
                    layout.addView(foodRow(food));
                }
            });
        }

        // 9. Foods to avoid
        if (r.foodsToAvoid != null && !r.foodsToAvoid.isEmpty()) {
            addSectionHeader(layoutHasResult, "FOODS TO AVOID");
            addCard(layoutHasResult, layout -> {
                for (AvoidanceLookup.AvoidItem item : r.foodsToAvoid) {
                    layout.addView(avoidRow(item));
                }
            });
        }

        // 10. Daily meal plan
        if (r.mealPlan != null && !r.mealPlan.isEmpty()) {
            addSectionHeader(layoutHasResult, "DAILY MEAL PLAN");
            addCard(layoutHasResult, layout -> {
                for (MealPlanner.MealSlot slot : r.mealPlan) {
                    layout.addView(mealRow(slot));
                }
            });
        }

        // 11. Disclaimer
        addCard(layoutHasResult, layout -> {
            layout.setBackgroundResource(0);
            TextView tv = view(layout);
            tv.setText(r.disclaimer);
            tv.setTextSize(11);
            tv.setTextColor(color(R.color.text_secondary));
            tv.setLineSpacing(px(3), 1f);
            layout.addView(tv);
        });

        // ── Save PDF button — added programmatically below all sections ──
        // No XML change required: we create the button here and append it.
        btnSavePdf = new MaterialButton(requireContext());
        btnSavePdf.setText("⬇  Save as PDF");
        btnSavePdf.setTextSize(14);
        btnSavePdf.setAllCaps(false);
        btnSavePdf.setTextColor(color(R.color.white));
        btnSavePdf.setBackgroundColor(color(R.color.green_primary));
        btnSavePdf.setCornerRadius(px(12));
        btnSavePdf.setContentDescription("Save this report as a PDF file to Downloads");
        btnSavePdf.setOnClickListener(v -> savePdf());

        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin    = px(8);
        btnLp.bottomMargin = px(16);
        btnSavePdf.setLayoutParams(btnLp);
        layoutHasResult.addView(btnSavePdf);

        // Accessibility
        AccessibilityUtils.announceResult(
                layoutHasResult, r.conditionName, r.severity.display());
        AccessibilityUtils.vibrateForSeverity(requireContext(), r.severity);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // BUILDERS
    // ═══════════════════════════════════════════════════════════════════════

    interface CardBuilder { void build(LinearLayout layout); }

    private void addSectionHeader(LinearLayout parent, String title) {
        TextView tv = new TextView(requireContext());
        tv.setText(title);
        tv.setTextSize(10);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(color(R.color.green_primary));
        tv.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin    = px(16);
        lp.bottomMargin = px(6);
        tv.setLayoutParams(lp);
        tv.setContentDescription(title + " section");
        parent.addView(tv);
    }

    private void addCard(LinearLayout parent, CardBuilder builder) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(14), px(14), px(14), px(14));
        card.setBackgroundResource(R.drawable.bg_card_white);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(4);
        card.setLayoutParams(lp);
        builder.build(card);
        parent.addView(card);
    }

    private void addLabelValue(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(6);
        row.setLayoutParams(lp);

        TextView tvLabel = new TextView(requireContext());
        tvLabel.setText(label);
        tvLabel.setTextSize(12);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(color(R.color.text_secondary));
        tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.38f));
        row.addView(tvLabel);

        TextView tvValue = new TextView(requireContext());
        tvValue.setText(value);
        tvValue.setTextSize(12);
        tvValue.setTextColor(color(R.color.text_primary));
        tvValue.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0.62f));
        row.addView(tvValue);

        parent.addView(row);
    }

    private View numberedRow(int n, String text) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(10);
        row.setLayoutParams(lp);

        int sz = px(24);
        TextView num = new TextView(requireContext());
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(sz, sz);
        nlp.rightMargin = px(10);
        nlp.topMargin   = px(1);
        num.setLayoutParams(nlp);
        num.setText(String.valueOf(n));
        num.setGravity(Gravity.CENTER);
        num.setTextSize(11);
        num.setTypeface(null, Typeface.BOLD);
        num.setTextColor(color(R.color.white));
        num.setBackgroundResource(R.drawable.bg_number_circle);
        AccessibilityUtils.hideFromAccessibility(num);

        TextView tv = view(row);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(color(R.color.text_primary));
        tv.setLineSpacing(px(2), 1f);

        row.addView(num);
        row.addView(tv);
        return row;
    }

    private View bulletRow(String text, int colorRes) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(8);
        row.setLayoutParams(lp);

        TextView bullet = new TextView(requireContext());
        bullet.setText("•");
        bullet.setTextSize(14);
        bullet.setTextColor(color(colorRes));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = px(8);
        blp.topMargin   = px(1);
        bullet.setLayoutParams(blp);
        AccessibilityUtils.hideFromAccessibility(bullet);

        TextView tv = view(row);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(color(R.color.text_primary));
        tv.setLineSpacing(px(2), 1f);

        row.addView(bullet);
        row.addView(tv);
        return row;
    }

    private View foodRow(FoodLookup.FoodItem item) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(12);
        card.setLayoutParams(lp);

        TextView tvName = view(card);
        tvName.setText(item.name);
        tvName.setTextSize(13);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(color(R.color.text_primary));
        card.addView(tvName);

        TextView tvReason = view(card);
        tvReason.setText(item.reason);
        tvReason.setTextSize(12);
        tvReason.setTextColor(color(R.color.green_primary));
        tvReason.setPadding(0, px(2), 0, 0);
        card.addView(tvReason);

        if (item.howTo != null && !item.howTo.isEmpty()) {
            TextView tvHow = view(card);
            tvHow.setText(item.howTo);
            tvHow.setTextSize(12);
            tvHow.setTextColor(color(R.color.text_secondary));
            tvHow.setPadding(0, px(1), 0, 0);
            card.addView(tvHow);
        }

        View div = new View(requireContext());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        dlp.topMargin = px(10);
        div.setLayoutParams(dlp);
        div.setBackgroundColor(color(R.color.border_light));
        AccessibilityUtils.hideFromAccessibility(div);
        card.addView(div);
        return card;
    }

    private View avoidRow(AvoidanceLookup.AvoidItem item) {
        LinearLayout outer = new LinearLayout(requireContext());
        outer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(10);
        outer.setLayoutParams(lp);

        LinearLayout nameRow = new LinearLayout(requireContext());
        nameRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView bullet = new TextView(requireContext());
        bullet.setText("•");
        bullet.setTextSize(14);
        bullet.setTextColor(color(R.color.alert_red));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.rightMargin = px(8);
        bullet.setLayoutParams(blp);
        AccessibilityUtils.hideFromAccessibility(bullet);

        TextView tvName = view(nameRow);
        tvName.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvName.setText(item.name);
        tvName.setTextSize(13);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setTextColor(color(R.color.text_primary));

        nameRow.addView(bullet);
        nameRow.addView(tvName);
        outer.addView(nameRow);

        if (item.reason != null && !item.reason.isEmpty()) {
            TextView tvR = view(outer);
            tvR.setText(item.reason);
            tvR.setTextSize(12);
            tvR.setTextColor(color(R.color.text_secondary));
            tvR.setPadding(px(18), px(2), 0, 0);
            outer.addView(tvR);
        }
        return outer;
    }

    private View mealRow(MealPlanner.MealSlot slot) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(10);
        row.setLayoutParams(lp);

        LinearLayout labelRow = new LinearLayout(requireContext());
        labelRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView tvLabel = view(labelRow);
        tvLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvLabel.setText(slot.label);
        tvLabel.setTextSize(12);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(color(R.color.green_primary));

        TextView tvNutrient = view(labelRow);
        tvNutrient.setText(slot.keyNutrient);
        tvNutrient.setTextSize(10);
        tvNutrient.setTextColor(color(R.color.text_secondary));

        labelRow.addView(tvLabel);
        labelRow.addView(tvNutrient);
        row.addView(labelRow);

        TextView tvSug = view(row);
        tvSug.setText(slot.suggestion);
        tvSug.setTextSize(12);
        tvSug.setTextColor(color(R.color.text_primary));
        tvSug.setLineSpacing(px(2), 1f);
        tvSug.setPadding(0, px(3), 0, 0);
        row.addView(tvSug);

        View div = new View(requireContext());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        dlp.topMargin = px(8);
        div.setLayoutParams(dlp);
        div.setBackgroundColor(color(R.color.border_light));
        AccessibilityUtils.hideFromAccessibility(div);
        row.addView(div);
        return row;
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private void showNoResult() {
        currentReport = null;
        btnSavePdf    = null;
        if (layoutNoResult   != null) layoutNoResult.setVisibility(View.VISIBLE);
        if (layoutHasResult  != null) layoutHasResult.setVisibility(View.GONE);
    }

    private TextView view(ViewGroup parent) {
        return new TextView(requireContext());
    }

    private int color(int colorRes) {
        return getResources().getColor(colorRes, null);
    }

    private int px(int dp) {
        return Math.round(dp * requireContext().getResources().getDisplayMetrics().density);
    }
}