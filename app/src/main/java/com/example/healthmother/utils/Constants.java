package com.example.healthmother.utils;

/**
 * Constants — all SharedPreferences keys and app-wide magic values.
 * Never hardcode these strings anywhere else.
 */
public final class Constants {

    private Constants() {}

    // SharedPreferences file name
    public static final String PREFS_NAME = "mamasheria_prefs";

    // Onboarding
    public static final String KEY_ONBOARDING_COMPLETE = "onboarding_complete";

    // Patient personal details
    public static final String KEY_PATIENT_NAME     = "patient_name";
    public static final String KEY_PATIENT_PHONE    = "patient_phone";
    public static final String KEY_PATIENT_REGION   = "patient_region";
    public static final String KEY_PATIENT_LANGUAGE = "patient_language";

    // Pregnancy data (LMP and calculated values)
    public static final String KEY_LMP_DATE         = "lmp_date";        // "yyyy-MM-dd"
    public static final String KEY_WEEKS_PREGNANT   = "weeks_pregnant";
    public static final String KEY_TRIMESTER        = "trimester";        // 1, 2, or 3
    public static final String KEY_DUE_DATE         = "due_date";         // "yyyy-MM-dd"
    public static final String KEY_WEEKS_REMAINING  = "weeks_remaining";

    // Last symptom analysis
    public static final String KEY_LAST_CONDITION   = "last_condition";
    public static final String KEY_LAST_SEVERITY    = "last_severity";
    public static final String KEY_LAST_ANALYSIS_TS = "last_analysis_ts";

    // Pregnancy calculator
    public static final int FULL_TERM_WEEKS    = 40;
    public static final int MAX_SAFE_WEEKS     = 42;
    public static final int MAX_LMP_WEEKS_BACK = 45;

    // Linda Mama helpline
    public static final String LINDA_MAMA_NUMBER = "0800720022";

    // Default language
    public static final String DEFAULT_LANGUAGE = "English";
}