package com.example.healthmother.fragments.onboarding;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.healthmother.R;
import com.example.healthmother.activities.OnboardingActivity;
import com.example.healthmother.utils.PrefsManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import at.favre.lib.crypto.bcrypt.BCrypt;

/**
 * SetPinFragment — Onboarding Step 3 (now a password screen).
 *
 * Password rules (matches the layout checklist exactly):
 *   - Minimum 8 characters, maximum 32
 *   - At least 1 uppercase letter
 *   - At least 1 lowercase letter
 *   - At least 1 digit
 *   - At least 1 symbol  (! @ # $ % ^ & * - _ = + [ ] { } | ; : ' " , . < > ? / ~)
 *
 * Strength meter:
 *   Weak  (1 bar, red)    — only length met
 *   Fair  (2 bars, amber) — length + 1–2 more rules
 *   Good  (3 bars, amber) — length + 3 rules
 *   Strong(4 bars, green) — all 5 rules met
 */
public class SetPinFragment extends Fragment {

    // Allowed symbol characters
    private static final String SYMBOLS = "!@#$%^&*-_=+[]{}|;:'\",.<>?/~";

    private TextInputLayout   layoutNewPin, layoutConfirmPin;
    private TextInputEditText editNewPin, editConfirmPin;

    // Strength bar views
    private View strengthBar1, strengthBar2, strengthBar3, strengthBar4;
    private TextView tvStrengthLabel;

    // Requirement check TextViews
    private TextView reqLength, reqUpper, reqLower, reqDigit, reqSymbol;

    // Colours
    private static final int COLOR_MET     = 0xFF2E7D32; // dark green
    private static final int COLOR_UNMET   = 0xFF999999; // grey
    private static final int COLOR_WEAK    = 0xFFE53935; // red
    private static final int COLOR_FAIR    = 0xFFF9A825; // amber
    private static final int COLOR_STRONG  = 0xFF2E7D32; // green
    private static final int COLOR_EMPTY   = 0xFFE0E0E0; // light grey

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_set_pin, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        layoutNewPin     = view.findViewById(R.id.layout_new_pin);
        layoutConfirmPin = view.findViewById(R.id.layout_confirm_pin);
        editNewPin       = view.findViewById(R.id.edit_new_pin);
        editConfirmPin   = view.findViewById(R.id.edit_confirm_pin);

        strengthBar1     = view.findViewById(R.id.strength_bar_1);
        strengthBar2     = view.findViewById(R.id.strength_bar_2);
        strengthBar3     = view.findViewById(R.id.strength_bar_3);
        strengthBar4     = view.findViewById(R.id.strength_bar_4);
        tvStrengthLabel  = view.findViewById(R.id.tv_strength_label);

        reqLength = view.findViewById(R.id.req_length);
        reqUpper  = view.findViewById(R.id.req_upper);
        reqLower  = view.findViewById(R.id.req_lower);
        reqDigit  = view.findViewById(R.id.req_digit);
        reqSymbol = view.findViewById(R.id.req_symbol);

        // Live strength meter as user types
        editNewPin.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateStrengthMeter(s.toString());
                layoutNewPin.setError(null);
            }
        });

        editConfirmPin.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                layoutConfirmPin.setError(null);
            }
        });

        MaterialButton btnFinish = view.findViewById(R.id.btn_finish_registration);
        btnFinish.setOnClickListener(v -> onFinish());
    }

    // ═══════════════════════════════════════════════════════════════════════
    // STRENGTH METER
    // ═══════════════════════════════════════════════════════════════════════

    private void updateStrengthMeter(String pw) {
        boolean okLength = pw.length() >= 8;
        boolean okUpper  = hasUppercase(pw);
        boolean okLower  = hasLowercase(pw);
        boolean okDigit  = hasDigit(pw);
        boolean okSymbol = hasSymbol(pw);

        // Update requirement icons
        setReq(reqLength, okLength, "At least 8 characters (max 32)");
        setReq(reqUpper,  okUpper,  "One uppercase letter (A–Z)");
        setReq(reqLower,  okLower,  "One lowercase letter (a–z)");
        setReq(reqDigit,  okDigit,  "One number (0–9)");
        setReq(reqSymbol, okSymbol, "One symbol  (! @ # $ % ^ & *)");

        // Count how many rules pass
        int score = 0;
        if (okLength) score++;
        if (okUpper)  score++;
        if (okLower)  score++;
        if (okDigit)  score++;
        if (okSymbol) score++;

        if (pw.isEmpty()) {
            setBarColors(0, COLOR_EMPTY);
            tvStrengthLabel.setText("");
            return;
        }

        // Determine strength level
        int filledBars;
        int barColor;
        String label;

        if (score <= 1) {
            filledBars = 1; barColor = COLOR_WEAK;   label = "Weak";
        } else if (score == 2) {
            filledBars = 2; barColor = COLOR_FAIR;   label = "Fair";
        } else if (score == 3 || score == 4) {
            filledBars = 3; barColor = COLOR_FAIR;   label = "Good";
        } else {
            filledBars = 4; barColor = COLOR_STRONG; label = "Strong";
        }

        setBarColors(filledBars, barColor);
        tvStrengthLabel.setText(label);
        tvStrengthLabel.setTextColor(barColor);
    }

    private void setBarColors(int filledCount, int color) {
        View[] bars = {strengthBar1, strengthBar2, strengthBar3, strengthBar4};
        for (int i = 0; i < bars.length; i++) {
            bars[i].setBackgroundColor(i < filledCount ? color : COLOR_EMPTY);
        }
    }

    private void setReq(TextView tv, boolean met, String text) {
        tv.setText((met ? "✓  " : "✗  ") + text);
        tv.setTextColor(met ? COLOR_MET : COLOR_UNMET);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // VALIDATION
    // ═══════════════════════════════════════════════════════════════════════

    private void onFinish() {
        String pw1 = editNewPin.getText()     != null ? editNewPin.getText().toString()     : "";
        String pw2 = editConfirmPin.getText() != null ? editConfirmPin.getText().toString() : "";

        // Length
        if (pw1.length() < 8) {
            layoutNewPin.setError("Password must be at least 8 characters");
            return;
        }
        if (pw1.length() > 32) {
            layoutNewPin.setError("Password must be at most 32 characters");
            return;
        }

        // Uppercase
        if (!hasUppercase(pw1)) {
            layoutNewPin.setError("Add at least one uppercase letter (A–Z)");
            return;
        }

        // Lowercase
        if (!hasLowercase(pw1)) {
            layoutNewPin.setError("Add at least one lowercase letter (a–z)");
            return;
        }

        // Digit
        if (!hasDigit(pw1)) {
            layoutNewPin.setError("Add at least one number (0–9)");
            return;
        }

        // Symbol
        if (!hasSymbol(pw1)) {
            layoutNewPin.setError("Add at least one symbol (e.g. ! @ # $ %)");
            return;
        }

        layoutNewPin.setError(null);

        // Confirm match
        if (!pw1.equals(pw2)) {
            layoutConfirmPin.setError("Passwords do not match");
            return;
        }
        layoutConfirmPin.setError(null);

        // BCrypt hash on background thread
        final String toSave = pw1;
        new Thread(() -> {
            String hash = BCrypt.withDefaults().hashToString(10, toSave.toCharArray());
            requireActivity().runOnUiThread(() -> {
                new PrefsManager(requireContext()).savePinHash(hash);
                if (getActivity() instanceof OnboardingActivity) {
                    ((OnboardingActivity) getActivity()).finishOnboarding();
                }
            });
        }).start();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CHARACTER CLASS HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    private boolean hasUppercase(String s) {
        for (char c : s.toCharArray()) if (Character.isUpperCase(c)) return true;
        return false;
    }

    private boolean hasLowercase(String s) {
        for (char c : s.toCharArray()) if (Character.isLowerCase(c)) return true;
        return false;
    }

    private boolean hasDigit(String s) {
        for (char c : s.toCharArray()) if (Character.isDigit(c)) return true;
        return false;
    }

    private boolean hasSymbol(String s) {
        for (char c : s.toCharArray()) if (SYMBOLS.indexOf(c) >= 0) return true;
        return false;
    }
}