package com.example.healthmother.fragments.onboarding;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.healthmother.R;
import com.example.healthmother.activities.OnboardingActivity;
import com.example.healthmother.utils.PrefsManager;
import com.example.healthmother.utils.PregnancyCalculator;
import com.example.healthmother.utils.ValidationUtils;
import com.example.healthmother.viewmodel.OnboardingViewModel;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Calendar;

/**
 * PregnancyDetailsFragment — Onboarding Step 2
 *
 * "Complete Registration" now calls goToStep3() so the user
 * proceeds to PIN setup before accessing the app.
 * Pregnancy data is persisted here as before.
 */
public class PregnancyDetailsFragment extends Fragment {

    private OnboardingViewModel viewModel;

    private TextInputLayout layoutLmp;
    private TextView        tvLmpValue;
    private View            previewCard;
    private TextView        tvWeeks, tvTrimester, tvDueDate, tvRemaining;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_pregnancy_details, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(requireActivity()).get(OnboardingViewModel.class);

        bindViews(view);
        observeViewModel();

        tvLmpValue.setOnClickListener(v -> showDatePicker());
        layoutLmp.setEndIconOnClickListener(v -> showDatePicker());

        view.findViewById(R.id.btn_complete_registration)
                .setOnClickListener(v -> onComplete());
    }

    private void bindViews(View view) {
        layoutLmp   = view.findViewById(R.id.layout_lmp);
        tvLmpValue  = view.findViewById(R.id.tv_lmp_value);
        previewCard = view.findViewById(R.id.card_lmp_preview);
        tvWeeks     = view.findViewById(R.id.tv_preview_weeks);
        tvTrimester = view.findViewById(R.id.tv_preview_trimester);
        tvDueDate   = view.findViewById(R.id.tv_preview_due_date);
        tvRemaining = view.findViewById(R.id.tv_preview_remaining);
    }

    private void observeViewModel() {
        viewModel.getPregnancyResult().observe(getViewLifecycleOwner(), result -> {
            if (result != null && result.isValid()) {
                updatePreviewCard(result);
                previewCard.setVisibility(View.VISIBLE);
                layoutLmp.setError(null);
            } else {
                previewCard.setVisibility(View.GONE);
                if (result != null && result.errorKey != null) {
                    int id = getResources().getIdentifier(
                            result.errorKey, "string", requireContext().getPackageName());
                    layoutLmp.setError(id != 0 ? getString(id) : result.errorKey);
                }
            }
        });

        String savedLmp = viewModel.getLmpDateValue();
        if (!savedLmp.isEmpty()) {
            tvLmpValue.setText(PregnancyCalculator.formatForDisplay(savedLmp));
        }
    }

    private void showDatePicker() {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.WEEK_OF_YEAR, -20);

        DatePickerDialog dialog = new DatePickerDialog(
                requireContext(),
                (picker, y, m, d) -> {
                    String isoDate = String.format("%04d-%02d-%02d", y, m + 1, d);
                    tvLmpValue.setText(PregnancyCalculator.formatForDisplay(isoDate));
                    viewModel.setLmpDate(isoDate);
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        );

        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        Calendar minCal = Calendar.getInstance();
        minCal.add(Calendar.WEEK_OF_YEAR, -45);
        dialog.getDatePicker().setMinDate(minCal.getTimeInMillis());

        dialog.show();
    }

    private void updatePreviewCard(PregnancyCalculator.Result result) {
        tvWeeks.setText(String.valueOf(result.weeksPregnant));
        tvTrimester.setText(PregnancyCalculator.trimesterOrdinal(result.trimester));
        tvDueDate.setText(result.dueDateDisplay);
        tvRemaining.setText(String.valueOf(result.weeksRemaining));
    }

    private void onComplete() {
        String lmp = viewModel.getLmpDateValue();

        String lmpErr = ValidationUtils.validateLmpDate(lmp);
        if (lmpErr != null) {
            int id = getResources().getIdentifier(
                    lmpErr, "string", requireContext().getPackageName());
            layoutLmp.setError(id != 0 ? getString(id) : lmpErr);
            return;
        }

        PregnancyCalculator.Result result = viewModel.getPregnancyResult().getValue();
        if (result == null || !result.isValid()) {
            layoutLmp.setError(getString(R.string.error_lmp_invalid));
            return;
        }

        // Persist all data collected so far
        PrefsManager prefs = new PrefsManager(requireContext());
        prefs.savePatientName(viewModel.getNameValue());
        prefs.savePatientPhone(viewModel.getPhoneValue());
        prefs.savePatientRegion(viewModel.getRegionValue());
        prefs.savePatientLanguage(viewModel.getLanguageValue());
        prefs.saveLmpDate(lmp);
        prefs.savePregnancyData(
                result.weeksPregnant,
                result.trimester,
                result.dueDateIso,
                result.weeksRemaining
        );
        prefs.setOnboardingComplete(true);

        // Clear any analysis history from a previous session so the home
        // screen starts clean for this newly registered user.
        prefs.clearLastAnalysis();

        // ── Go to PIN setup step (step 3) ─────────────────────────────────
        // finishOnboarding() is now called by SetPinFragment after PIN is saved.
        if (getActivity() instanceof OnboardingActivity) {
            ((OnboardingActivity) getActivity()).goToStep3();
        }
    }
}