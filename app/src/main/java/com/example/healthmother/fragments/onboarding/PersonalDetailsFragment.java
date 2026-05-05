package com.example.healthmother.fragments.onboarding;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.healthmother.R;
import com.example.healthmother.activities.OnboardingActivity;
import com.example.healthmother.utils.ValidationUtils;
import com.example.healthmother.viewmodel.OnboardingViewModel;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * PersonalDetailsFragment — Onboarding Page 1
 * ─────────────────────────────────────────────────────────────
 * Fields: Full name*, Phone, County/Region*, Language
 * Validates on "Continue" press. Shows inline errors.
 * Saves valid data into OnboardingViewModel.
 *
 * Layout: res/layout/fragment_personal_details.xml
 */
public class PersonalDetailsFragment extends Fragment {

    private OnboardingViewModel viewModel;

    private TextInputLayout    layoutName, layoutPhone, layoutRegion;
    private TextInputEditText  editName, editPhone;
    private AutoCompleteTextView dropRegion, dropLanguage;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_personal_details, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(requireActivity()).get(OnboardingViewModel.class);

        bindViews(view);
        populateDropdowns();
        restoreState();

        view.findViewById(R.id.btn_continue).setOnClickListener(v -> onContinue());
    }

    private void bindViews(View view) {
        layoutName   = view.findViewById(R.id.layout_name);
        layoutPhone  = view.findViewById(R.id.layout_phone);
        layoutRegion = view.findViewById(R.id.layout_region);
        editName     = view.findViewById(R.id.edit_name);
        editPhone    = view.findViewById(R.id.edit_phone);
        dropRegion   = view.findViewById(R.id.drop_region);
        dropLanguage = view.findViewById(R.id.drop_language);
    }

    private void populateDropdowns() {
        String[] regions = getResources().getStringArray(R.array.regions);
        ArrayAdapter<String> regionAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, regions);
        dropRegion.setAdapter(regionAdapter);

        String[] languages = getResources().getStringArray(R.array.languages);
        ArrayAdapter<String> langAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_dropdown_item_1line, languages);
        dropLanguage.setAdapter(langAdapter);
    }

    private void restoreState() {
        String name = viewModel.getNameValue();
        String phone = viewModel.getPhoneValue();
        String region = viewModel.getRegionValue();
        String language = viewModel.getLanguageValue();
        if (!name.isEmpty())     editName.setText(name);
        if (!phone.isEmpty())    editPhone.setText(phone);
        if (!region.isEmpty())   dropRegion.setText(region, false);
        if (!language.isEmpty()) dropLanguage.setText(language, false);
    }

    private void onContinue() {
        String name     = editName.getText()   != null ? editName.getText().toString().trim()   : "";
        String phone    = editPhone.getText()  != null ? editPhone.getText().toString().trim()   : "";
        String region   = dropRegion.getText() != null ? dropRegion.getText().toString().trim() : "";
        String language = dropLanguage.getText() != null ? dropLanguage.getText().toString().trim() : "";
        if (language.isEmpty()) language = "English";

        boolean valid = true;

        String nameErr = ValidationUtils.validateName(name);
        if (nameErr != null) {
            layoutName.setError(getString(resolveStringId(nameErr)));
            valid = false;
        } else {
            layoutName.setError(null);
        }

        String phoneErr = ValidationUtils.validatePhone(phone);
        if (phoneErr != null) {
            layoutPhone.setError(getString(resolveStringId(phoneErr)));
            valid = false;
        } else {
            layoutPhone.setError(null);
        }

        String regionErr = ValidationUtils.validateRegion(region);
        if (regionErr != null) {
            layoutRegion.setError(getString(resolveStringId(regionErr)));
            valid = false;
        } else {
            layoutRegion.setError(null);
        }

        if (!valid) return;

        viewModel.setName(name);
        viewModel.setPhone(phone);
        viewModel.setRegion(region);
        viewModel.setLanguage(language);

        if (getActivity() instanceof OnboardingActivity) {
            ((OnboardingActivity) getActivity()).goToStep2();
        }
    }

    /** Map error key string to R.string.* resource id. */
    private int resolveStringId(String key) {
        int id = getResources().getIdentifier(key, "string", requireContext().getPackageName());
        return id != 0 ? id : R.string.error_generic;
    }
}