package com.example.healthmother.utils;

import android.text.TextUtils;

/**
 * ValidationUtils
 * ─────────────────────────────────────────────────────────────
 * Pure static helpers for validating registration form fields.
 * Returns null on success, an error string key on failure.
 * The fragment resolves the key against strings.xml for display.
 */
public final class ValidationUtils {

    private ValidationUtils() {}

    /**
     * Validates the patient full name.
     * @return null if valid, else resource string key for the error.
     */
    public static String validateName(String name) {
        if (TextUtils.isEmpty(name) || name.trim().isEmpty()) {
            return "error_name_required";
        }
        if (name.trim().length() < 2) {
            return "error_name_too_short";
        }
        return null;
    }

    /**
     * Validates a Kenyan phone number.
     * Accepts: 07XXXXXXXX, 01XXXXXXXX, +2547XXXXXXXX, 2547XXXXXXXX
     * Phone is optional — blank is allowed.
     */
    public static String validatePhone(String phone) {
        if (TextUtils.isEmpty(phone) || phone.trim().isEmpty()) {
            return null; // phone is optional
        }
        String cleaned = phone.trim().replaceAll("\\s+", "");
        // Strip leading + or country code
        if (cleaned.startsWith("+254")) cleaned = "0" + cleaned.substring(4);
        else if (cleaned.startsWith("254")) cleaned = "0" + cleaned.substring(3);

        if (!cleaned.matches("^0[17][0-9]{8}$")) {
            return "error_phone_invalid";
        }
        return null;
    }

    /**
     * Validates that a region has been selected.
     */
    public static String validateRegion(String region) {
        if (TextUtils.isEmpty(region) || region.trim().isEmpty()) {
            return "error_region_required";
        }
        return null;
    }

    /**
     * Validates the LMP date string (non-empty check only;
     * date range validation is done in PregnancyCalculator).
     */
    public static String validateLmpDate(String lmpDate) {
        if (TextUtils.isEmpty(lmpDate) || lmpDate.trim().isEmpty()) {
            return "error_lmp_required";
        }
        return null;
    }
}