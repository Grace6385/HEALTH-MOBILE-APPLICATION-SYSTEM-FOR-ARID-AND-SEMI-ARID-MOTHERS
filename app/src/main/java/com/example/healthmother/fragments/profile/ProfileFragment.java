package com.example.healthmother.fragments.profile;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.healthmother.R;
import com.example.healthmother.activities.LoginActivity;
import com.example.healthmother.utils.PrefsManager;
import com.example.healthmother.viewmodel.ProfileViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

public class ProfileFragment extends Fragment {

    private ProfileViewModel viewModel;
    private PrefsManager     prefs;

    private TextView  tvInitials, tvName, tvRegion;
    private ImageView ivAvatar;
    private View      btnChangeAvatar;
    private TextView  tvPhoneValue, tvLanguageValue;
    private TextView  tvLmp, tvWeeks, tvTrimester, tvDueDate, tvRemaining;
    private TextView  tvLanguageSetting;
    private MaterialButton btnLanguage, btnSetPin, btnRemovePin, btnLogout;
    private Switch    switchBiometric;

    private ActivityResultLauncher<Intent> photoPickerLauncher;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new PrefsManager(requireContext());
        photoPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK
                            && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            prefs.saveAvatarPath(uri.toString());
                            loadAvatar(uri.toString());
                        }
                    }
                });
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(ProfileViewModel.class);
        bindViews(view);
        observeViewModel();
        setupButtons();
        loadAvatar(prefs.getAvatarPath());
    }

    private void bindViews(View view) {
        tvInitials        = view.findViewById(R.id.tv_avatar_initials);
        tvName            = view.findViewById(R.id.tv_profile_name);
        tvRegion          = view.findViewById(R.id.tv_profile_region);
        ivAvatar          = view.findViewById(R.id.iv_avatar);
        btnChangeAvatar   = view.findViewById(R.id.btn_change_avatar);
        tvPhoneValue      = view.findViewById(R.id.tv_phone_value);
        tvLanguageValue   = view.findViewById(R.id.tv_language_value);
        tvLmp             = view.findViewById(R.id.tv_lmp_value);
        tvWeeks           = view.findViewById(R.id.tv_weeks_value);
        tvTrimester       = view.findViewById(R.id.tv_trimester_value);
        tvDueDate         = view.findViewById(R.id.tv_due_date_value);
        tvRemaining       = view.findViewById(R.id.tv_remaining_value);
        tvLanguageSetting = view.findViewById(R.id.tv_language_setting);
        btnLanguage       = view.findViewById(R.id.btn_language);
        btnSetPin         = view.findViewById(R.id.btn_set_pin);
        btnRemovePin      = view.findViewById(R.id.btn_remove_pin);
        switchBiometric   = view.findViewById(R.id.switch_biometric);
        btnLogout         = view.findViewById(R.id.btn_logout);
    }

    private void observeViewModel() {
        viewModel.getInitials().observe(getViewLifecycleOwner(), i -> tvInitials.setText(i));
        viewModel.getName().observe(getViewLifecycleOwner(), n -> tvName.setText(n));
        viewModel.getRegion().observe(getViewLifecycleOwner(), r -> tvRegion.setText(r));
        viewModel.getPhone().observe(getViewLifecycleOwner(),
                p -> tvPhoneValue.setText(p == null || p.isEmpty() ? "Not set" : p));
        viewModel.getLanguage().observe(getViewLifecycleOwner(), l -> {
            tvLanguageValue.setText(l);
            if (tvLanguageSetting != null) tvLanguageSetting.setText(l);
        });
        viewModel.getLmpDisplay().observe(getViewLifecycleOwner(), d -> tvLmp.setText(d));
        viewModel.getWeeks().observe(getViewLifecycleOwner(), w -> tvWeeks.setText("Week " + w));
        viewModel.getTrimester().observe(getViewLifecycleOwner(), t -> tvTrimester.setText(t));
        viewModel.getDueDate().observe(getViewLifecycleOwner(), d -> tvDueDate.setText(d));
        viewModel.getRemaining().observe(getViewLifecycleOwner(), r -> tvRemaining.setText(r + " weeks"));
        viewModel.getPinSet().observe(getViewLifecycleOwner(), pinSet -> {
            btnSetPin.setText(Boolean.TRUE.equals(pinSet) ? "Change PIN" : "Set PIN");
            btnRemovePin.setVisibility(Boolean.TRUE.equals(pinSet) ? View.VISIBLE : View.GONE);
        });
        viewModel.getBiometric().observe(getViewLifecycleOwner(),
                e -> switchBiometric.setChecked(Boolean.TRUE.equals(e)));
    }

    private void setupButtons() {
        btnChangeAvatar.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_PICK);
            intent.setType("image/*");
            photoPickerLauncher.launch(intent);
        });

        View btnEdit = requireView().findViewById(R.id.btn_edit_profile);
        if (btnEdit != null) btnEdit.setOnClickListener(v -> showEditProfileDialog());

        if (btnLanguage  != null) btnLanguage.setOnClickListener(v -> showLanguageDialog());
        if (btnLogout    != null) btnLogout.setOnClickListener(v -> showLogoutDialog());

        btnSetPin.setOnClickListener(v -> showSetPinDialog());
        btnRemovePin.setOnClickListener(v -> showRemovePinDialog());
        switchBiometric.setOnCheckedChangeListener((btn, checked) ->
                viewModel.setBiometric(checked));
    }

    private void loadAvatar(String path) {
        if (path != null && !path.isEmpty()) {
            try {
                ivAvatar.setImageURI(Uri.parse(path));
                ivAvatar.setVisibility(View.VISIBLE);
                tvInitials.setVisibility(View.GONE);
            } catch (Exception e) {
                ivAvatar.setVisibility(View.GONE);
                tvInitials.setVisibility(View.VISIBLE);
            }
        } else {
            ivAvatar.setVisibility(View.GONE);
            tvInitials.setVisibility(View.VISIBLE);
        }
    }

    // ── Logout ────────────────────────────────────────────────────────────

    private void showLogoutDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Log Out")
                .setMessage("You will be returned to the sign-in screen. Your data and health records will be preserved.")
                .setPositiveButton("Log Out", (d, w) -> logout())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void logout() {
        Intent intent = new Intent(requireContext(), LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }

    // ── Dialogs ───────────────────────────────────────────────────────────

    private void showLanguageDialog() {
        String[] languages = {"English", "Kiswahili", "Somali", "Borana", "Turkana"};
        String current = prefs.getPatientLanguage();
        int idx = 0;
        for (int i = 0; i < languages.length; i++) {
            if (languages[i].equals(current)) { idx = i; break; }
        }
        new AlertDialog.Builder(requireContext())
                .setTitle("Choose language")
                .setSingleChoiceItems(languages, idx, (d, which) -> {
                    prefs.savePatientLanguage(languages[which]);
                    viewModel.load();
                    d.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditProfileDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Edit profile")
                .setMessage("To update your details or LMP date, re-register. Your analysis history will be preserved.")
                .setPositiveButton("Re-register", (d, w) -> startActivity(
                        new Intent(requireContext(),
                                com.example.healthmother.activities.OnboardingActivity.class)))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSetPinDialog() {
        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_set_pin, null);
        TextInputEditText editPin     = dialogView.findViewById(R.id.edit_new_pin);
        TextInputEditText editConfirm = dialogView.findViewById(R.id.edit_confirm_pin);
        new AlertDialog.Builder(requireContext())
                .setTitle("Set PIN")
                .setView(dialogView)
                .setPositiveButton("Save", (d, w) -> {
                    String p1 = editPin.getText()     != null ? editPin.getText().toString()     : "";
                    String p2 = editConfirm.getText() != null ? editConfirm.getText().toString() : "";
                    if (p1.length() != 4) { showMsg("PIN must be 4 digits"); return; }
                    if (!p1.equals(p2))   { showMsg("PINs do not match");    return; }
                    if (viewModel.savePin(p1)) showMsg("PIN saved");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showRemovePinDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Remove PIN?")
                .setMessage("You can set a new one any time from Security settings.")
                .setPositiveButton("Remove", (d, w) -> viewModel.removePin())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showMsg(String msg) {
        new AlertDialog.Builder(requireContext())
                .setMessage(msg).setPositiveButton("OK", null).show();
    }
}