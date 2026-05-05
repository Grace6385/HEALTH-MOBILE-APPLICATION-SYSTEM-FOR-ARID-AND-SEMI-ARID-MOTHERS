package com.example.healthmother.fragments.symptoms;

import android.content.Intent;
import android.net.Uri;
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
import androidx.navigation.NavController;
import androidx.navigation.Navigation;

import com.example.healthmother.R;
import com.example.healthmother.model.AnalysisResult;
import com.example.healthmother.model.Severity;
import com.example.healthmother.utils.AccessibilityUtils;
import com.example.healthmother.utils.Constants;
import com.example.healthmother.viewmodel.SymptomViewModel;
import com.google.android.material.button.MaterialButton;

public class SymptomResultFragment extends Fragment {

    private SymptomViewModel viewModel;
    private View             bannerContainer;
    private TextView         tvSeverityLabel, tvConditionName, tvConfidence;
    private TextView         tvExplanation, tvPrognosis;
    private LinearLayout     actionsContainer, alertsContainer;
    private View             alertsSection;
    private MaterialButton   btnNutrition, btnReport, btnCallChw, btnRefine;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_symptom_result, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(SymptomViewModel.class);

        bannerContainer  = view.findViewById(R.id.banner_container);
        tvSeverityLabel  = view.findViewById(R.id.tv_severity_label);
        tvConditionName  = view.findViewById(R.id.tv_condition_name);
        tvConfidence     = view.findViewById(R.id.tv_confidence);
        tvExplanation    = view.findViewById(R.id.tv_explanation);
        tvPrognosis      = view.findViewById(R.id.tv_prognosis);
        actionsContainer = view.findViewById(R.id.actions_container);
        alertsSection    = view.findViewById(R.id.alerts_section);
        alertsContainer  = view.findViewById(R.id.alerts_container);
        btnNutrition     = view.findViewById(R.id.btn_see_nutrition);
        btnReport        = view.findViewById(R.id.btn_generate_report);
        btnCallChw       = view.findViewById(R.id.btn_call_chw);
        btnRefine        = view.findViewById(R.id.btn_refine_symptoms);

        // Hide model confidence — not useful for end users
        if (tvConfidence != null) tvConfidence.setVisibility(View.GONE);

        AccessibilityUtils.setDescription(btnNutrition,  "View personalised nutrition plan");
        AccessibilityUtils.setDescription(btnReport,     "Generate full health report");
        AccessibilityUtils.setDescription(btnCallChw,    "Call Linda Mama community health helpline");
        AccessibilityUtils.setDescription(btnRefine,     "Go back to edit your symptoms and re-analyse");

        btnNutrition.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.nutritionFragment));
        btnReport.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.reportFragment));
        btnCallChw.setOnClickListener(v ->
                startActivity(new Intent(Intent.ACTION_DIAL,
                        Uri.parse("tel:" + Constants.LINDA_MAMA_NUMBER))));
        btnRefine.setOnClickListener(this::refineSymptoms);

        viewModel.getResult().observe(getViewLifecycleOwner(), result -> {
            if (result != null) populate(result);
        });
    }

    private void refineSymptoms(View anchorView) {
        viewModel.clearResult();
        NavController nav = Navigation.findNavController(anchorView);
        nav.navigateUp();
    }

    private void populate(AnalysisResult r) {
        applyBannerStyle(r.severity);
        tvSeverityLabel.setText(r.severity.display());

        // Clean condition name — strip clinical suffixes the user doesn't need
        // Use symptom text the user typed to pick a plain-English name
        String rawSymptoms = viewModel.getSymptomText() != null
                && viewModel.getSymptomText().getValue() != null
                ? viewModel.getSymptomText().getValue() : "";
        tvConditionName.setText(getFriendlyName(r.conditionName, rawSymptoms));

        // tvConfidence is hidden — no change needed here

        // Explanation contains only the clinical meaning text (no ICD header)
        tvExplanation.setText(r.explanation);
        if (tvPrognosis != null) tvPrognosis.setText(r.prognosis);

        actionsContainer.removeAllViews();
        for (int i = 0; i < r.actions.size(); i++)
            actionsContainer.addView(actionRow(i + 1, r.actions.get(i)));

        if (r.alerts != null && !r.alerts.isEmpty()) {
            alertsSection.setVisibility(View.VISIBLE);
            alertsContainer.removeAllViews();
            for (String a : r.alerts) alertsContainer.addView(alertRow(a));
        } else {
            alertsSection.setVisibility(View.GONE);
        }

        AccessibilityUtils.announceResult(bannerContainer, r.conditionName, r.severity.display());
        AccessibilityUtils.vibrateForSeverity(requireContext(), r.severity);
        AccessibilityUtils.markAsLiveRegion(bannerContainer);
        AccessibilityUtils.setDescription(bannerContainer,
                r.severity.display() + " — " + getFriendlyName(r.conditionName, rawSymptoms));
    }

    /**
     * Returns a user-friendly condition name.
     *
     * Priority:
     *   1. If symptom text matches a known keyword → return plain-English name
     *   2. Otherwise strip ICD noise suffixes from the ICD title
     *
     * This prevents scientific ICD labels like
     * "Structural developmental anomalies of urinary tract" being shown
     * when the user typed "burning urine".
     */
    private String getFriendlyName(String icdName, String symptomText) {
        // Search BOTH what the user typed AND the ICD name.
        // If rawSymptoms is empty (LiveData not ready), the ICD name itself
        // ("Acute gastrointestinal bleeding") still triggers the right mapping.
        String st = (symptomText != null ? symptomText : "") + " "
                + (icdName    != null ? icdName     : "");
        st = st.toLowerCase();
        String nm = icdName != null ? icdName.toLowerCase() : "";

        // Symptom-keyword → friendly name (most specific first)
        if (containsAny(st, "burning urin","urination","frequent urin","uti","bladder","urinary"))
            return "Urinary tract infection";
        if (containsAny(st, "back pain","backache","lower back"))
            return "Back pain";
        if (containsAny(st, "headache","head pain"))
            return "Headache";
        if (containsAny(st, "nausea","vomit","cannot eat","morning sickness"))
            return "Nausea";
        if (containsAny(st, "swelling","swollen feet","swollen hands","oedema","edema"))
            return "Swelling";
        if (containsAny(st, "malaria"))
            return "Malaria";
        if (containsAny(st, "fever","chills","sweating"))
            return "Fever";
        if (containsAny(st, "dizziness","dizzy","lightheaded","faint"))
            return "Dizziness";
        if (containsAny(st, "fatigue","tiredness"))
            return "Fatigue";
        if (containsAny(st, "weakness","weak"))
            return "Weakness";
        if (containsAny(st, "pale","pallor"))
            return "Anaemia";
        if (containsAny(st, "chest pain"))
            return "Chest pain";
        if (containsAny(st, "breathlessness","breathless","difficulty breathing",
                "cannot breathe","shortness of breath"))
            return "Breathlessness";
        if (containsAny(st, "bleeding","blood"))
            return "Bleeding";
        if (containsAny(st, "abdominal pain","stomach pain","belly pain","cramp"))
            return "Abdominal pain";
        if (containsAny(st, "blurred vision","blurry vision","vision blurred",
                "disturbed vision"))
            return "Blurred vision";
        if (containsAny(st, "postnatal depression"))
            return "Postnatal depression";
        if (containsAny(st, "depression"))
            return "Depression";
        if (containsAny(st, "anxiety"))
            return "Anxiety";
        if (containsAny(st, "sad","crying","mental health"))
            return "Mental health concern";
        if (containsAny(st, "preeclampsia","eclampsia","fits","seizure"))
            return "Pre-eclampsia";
        if (containsAny(st, "contraction","preterm","labour","labor"))
            return "Preterm labour";
        if (containsAny(st, "no fetal movement","baby not moving","baby not kicking"))
            return "Reduced fetal movement";
        if (containsAny(st, "itching","itch"))
            return "Itching in pregnancy";
        if (containsAny(st, "yellow skin","yellow eyes","jaundice"))
            return "Jaundice";
        if (containsAny(st, "leg swelling one","one leg swollen","dvt"))
            return "Leg swelling";
        if (containsAny(st, "breast","mastitis","nipple"))
            return "Breast tenderness";
        if (containsAny(st, "anaemia","anemia","haemoglobin","hemoglobin","iron defici"))
            return "Anaemia";
        if (containsAny(st, "blood pressure","hypertension","hypertens"))
            return "High blood pressure";

        // Fall back: clean the ICD name of noise phrases
        if (icdName == null) return "";
        String clean = icdName;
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

    private boolean containsAny(String text, String... keywords) {
        for (String kw : keywords) if (text.contains(kw)) return true;
        return false;
    }

    /**
     * Kept for compatibility — wraps getFriendlyName with no symptom text.
     */
    private String cleanConditionName(String name) {
        return getFriendlyName(name, "");
    }

    private void applyBannerStyle(Severity sev) {
        int bg, labelColor, titleColor;
        switch (sev) {
            case CRITICAL:
                bg = R.drawable.bg_severity_critical;
                labelColor = R.color.sev_critical_label;
                titleColor = R.color.sev_critical_title;
                break;
            case URGENT:
                bg = R.drawable.bg_severity_urgent;
                labelColor = R.color.sev_urgent_label;
                titleColor = R.color.sev_urgent_title;
                break;
            case MODERATE:
                bg = R.drawable.bg_severity_moderate;
                labelColor = R.color.sev_moderate_label;
                titleColor = R.color.sev_moderate_title;
                break;
            default:
                bg = R.drawable.bg_severity_low;
                labelColor = R.color.sev_low_label;
                titleColor = R.color.sev_low_title;
                break;
        }
        bannerContainer.setBackgroundResource(bg);
        tvSeverityLabel.setTextColor(getResources().getColor(labelColor, null));
        tvConditionName.setTextColor(getResources().getColor(titleColor, null));
        if (tvConfidence != null)
            tvConfidence.setTextColor(getResources().getColor(labelColor, null));
    }

    private View actionRow(int n, String text) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(2), 0, dp(16));
        row.setContentDescription("Action " + n + ": " + text);

        TextView num = new TextView(requireContext());
        int sz = dp(28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        lp.rightMargin = dp(12);
        lp.topMargin   = dp(1);
        num.setLayoutParams(lp);
        num.setText(String.valueOf(n));
        num.setGravity(android.view.Gravity.CENTER);
        num.setTextSize(12);
        num.setTypeface(null, android.graphics.Typeface.BOLD);
        num.setTextColor(getResources().getColor(R.color.white, null));
        num.setBackgroundResource(R.drawable.bg_number_circle);
        AccessibilityUtils.hideFromAccessibility(num);

        TextView tv = new TextView(requireContext());
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTextColor(getResources().getColor(R.color.text_primary, null));
        tv.setLineSpacing(dp(3), 1f);
        tv.setIncludeFontPadding(true);
        AccessibilityUtils.hideFromAccessibility(tv);

        row.addView(num);
        row.addView(tv);
        return row;
    }

    private View alertRow(String text) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 0, 0, dp(10));
        row.setContentDescription("Warning: " + text);

        View dot = new View(requireContext());
        int sz = dp(8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        lp.rightMargin = dp(10);
        lp.topMargin   = dp(6);
        dot.setLayoutParams(lp);
        dot.setBackgroundResource(R.drawable.bg_alert_dot);
        AccessibilityUtils.hideFromAccessibility(dot);

        TextView tv = new TextView(requireContext());
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(getResources().getColor(R.color.sev_critical_title, null));
        tv.setLineSpacing(dp(2), 1f);
        AccessibilityUtils.hideFromAccessibility(tv);

        row.addView(dot);
        row.addView(tv);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * requireContext().getResources().getDisplayMetrics().density);
    }
}