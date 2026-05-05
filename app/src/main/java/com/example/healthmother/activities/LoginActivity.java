package com.example.healthmother.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.example.healthmother.MainActivity;
import com.example.healthmother.R;
import com.example.healthmother.utils.PrefsManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.concurrent.Executor;

import at.favre.lib.crypto.bcrypt.BCrypt;

/**
 * LoginActivity — password sign-in screen.
 *
 * Replaced the 4-dot PIN UI with a standard TextInputLayout password field.
 * BCrypt verification runs on a background thread so the UI never blocks.
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputLayout   layoutPassword;
    private TextInputEditText editPassword;
    private TextView          tvLoginName, tvPinError, tvForgotPin;
    private MaterialButton    btnLogin, btnBiometric, btnGoRegister;
    private PrefsManager      prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        prefs = new PrefsManager(this);

        bindViews();
        setPatientName();
        setupPasswordInput();
        setupButtons();
        showBiometricIfAvailable();
    }

    private void bindViews() {
        tvLoginName    = findViewById(R.id.tv_login_name);
        tvPinError     = findViewById(R.id.tv_pin_error);
        tvForgotPin    = findViewById(R.id.tv_forgot_pin);
        layoutPassword = findViewById(R.id.layout_password);
        editPassword   = findViewById(R.id.edit_pin_hidden);  // same ID — no layout changes needed elsewhere
        btnLogin       = findViewById(R.id.btn_login);
        btnBiometric   = findViewById(R.id.btn_biometric);
        btnGoRegister  = findViewById(R.id.btn_go_register);
    }

    private void setPatientName() {
        String name = prefs.getPatientName();
        if (!name.isEmpty()) {
            String first = name.split(" ")[0];
            tvLoginName.setText("Welcome back, " + first);
        }
    }

    private void setupPasswordInput() {
        // Clear error as user types
        editPassword.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                tvPinError.setVisibility(View.GONE);
                if (layoutPassword != null) layoutPassword.setError(null);
            }
        });

        // Submit on keyboard Done action
        editPassword.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });

        editPassword.requestFocus();
    }

    private void setupButtons() {
        btnLogin.setOnClickListener(v -> attemptLogin());
        tvForgotPin.setOnClickListener(v -> showForgotPasswordDialog());
        btnGoRegister.setOnClickListener(v -> {
            startActivity(new Intent(this, OnboardingActivity.class));
            finish();
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // LOGIN
    // ═══════════════════════════════════════════════════════════════════════

    private void attemptLogin() {
        String password = editPassword.getText() != null
                ? editPassword.getText().toString() : "";

        if (password.isEmpty()) {
            showError("Please enter your password");
            return;
        }

        String storedHash = prefs.getPinHash();
        if (storedHash == null || storedHash.isEmpty()) {
            navigateToMain(); // no password set — let through
            return;
        }

        // BCrypt verify on background thread — it's intentionally slow
        btnLogin.setEnabled(false);
        btnLogin.setText("Checking…");

        final String pw = password;
        new Thread(() -> {
            BCrypt.Result result = BCrypt.verifyer().verify(pw.toCharArray(), storedHash);
            runOnUiThread(() -> {
                btnLogin.setEnabled(true);
                btnLogin.setText("Sign in");
                if (result.verified) {
                    navigateToMain();
                } else {
                    showError("Incorrect password — please try again");
                    editPassword.setText("");
                    editPassword.requestFocus();
                }
            });
        }).start();
    }

    private void showError(String message) {
        tvPinError.setText(message);
        tvPinError.setVisibility(View.VISIBLE);
    }

    private void showForgotPasswordDialog() {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Reset password")
                .setMessage("To reset your password, you'll need to re-register. Your symptom history will be preserved.")
                .setPositiveButton("Re-register", (d, w) -> {
                    prefs.clearAll();
                    startActivity(new Intent(this, OnboardingActivity.class));
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // BIOMETRIC
    // ═══════════════════════════════════════════════════════════════════════

    private void showBiometricIfAvailable() {
        if (!prefs.isBiometricEnabled()) return;
        BiometricManager bm = BiometricManager.from(this);
        if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                == BiometricManager.BIOMETRIC_SUCCESS) {
            btnBiometric.setVisibility(View.VISIBLE);
            btnBiometric.setOnClickListener(v -> showBiometricPrompt());
        }
    }

    private void showBiometricPrompt() {
        Executor executor = ContextCompat.getMainExecutor(this);
        BiometricPrompt prompt = new BiometricPrompt(this, executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                        navigateToMain();
                    }
                });
        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("HealthMama")
                .setSubtitle("Verify it's you")
                .setNegativeButtonText("Use password instead")
                .build();
        prompt.authenticate(info);
    }

    private void navigateToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}