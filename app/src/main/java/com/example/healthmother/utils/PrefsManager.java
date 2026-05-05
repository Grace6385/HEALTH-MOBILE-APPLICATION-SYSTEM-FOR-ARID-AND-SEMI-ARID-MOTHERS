package com.example.healthmother.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * PrefsManager — SharedPreferences wrapper.
 * Theme methods removed. Light mode is enforced by MamaSheriaApp.
 *
 * Added: clearLastAnalysis() — called at the start of every new
 * registration so the home screen never shows analysis history
 * from a previous user session on the same device.
 */
public class PrefsManager {

    private final SharedPreferences prefs;

    public PrefsManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ── Onboarding ────────────────────────────────────────────
    public void setOnboardingComplete(boolean complete) {
        prefs.edit().putBoolean(Constants.KEY_ONBOARDING_COMPLETE, complete).apply();
    }
    public boolean isOnboardingComplete() {
        return prefs.getBoolean(Constants.KEY_ONBOARDING_COMPLETE, false);
    }

    // ── Patient personal details ──────────────────────────────
    public void savePatientName(String name)     { prefs.edit().putString(Constants.KEY_PATIENT_NAME, name).apply(); }
    public String getPatientName()               { return prefs.getString(Constants.KEY_PATIENT_NAME, ""); }

    public void savePatientPhone(String phone)   { prefs.edit().putString(Constants.KEY_PATIENT_PHONE, phone).apply(); }
    public String getPatientPhone()              { return prefs.getString(Constants.KEY_PATIENT_PHONE, ""); }

    public void savePatientRegion(String region) { prefs.edit().putString(Constants.KEY_PATIENT_REGION, region).apply(); }
    public String getPatientRegion()             { return prefs.getString(Constants.KEY_PATIENT_REGION, ""); }

    public void savePatientLanguage(String lang) { prefs.edit().putString(Constants.KEY_PATIENT_LANGUAGE, lang).apply(); }
    public String getPatientLanguage()           { return prefs.getString(Constants.KEY_PATIENT_LANGUAGE, Constants.DEFAULT_LANGUAGE); }

    // ── Pregnancy data ────────────────────────────────────────
    public void saveLmpDate(String lmpDate) { prefs.edit().putString(Constants.KEY_LMP_DATE, lmpDate).apply(); }
    public String getLmpDate()              { return prefs.getString(Constants.KEY_LMP_DATE, ""); }

    public void savePregnancyData(int weeksPregnant, int trimester, String dueDate, int weeksRemaining) {
        prefs.edit()
                .putInt(Constants.KEY_WEEKS_PREGNANT, weeksPregnant)
                .putInt(Constants.KEY_TRIMESTER, trimester)
                .putString(Constants.KEY_DUE_DATE, dueDate)
                .putInt(Constants.KEY_WEEKS_REMAINING, weeksRemaining)
                .apply();
    }
    public int    getWeeksPregnant()  { return prefs.getInt(Constants.KEY_WEEKS_PREGNANT, 0); }
    public int    getTrimester()      { return prefs.getInt(Constants.KEY_TRIMESTER, 1); }
    public String getDueDate()        { return prefs.getString(Constants.KEY_DUE_DATE, ""); }
    public int    getWeeksRemaining() { return prefs.getInt(Constants.KEY_WEEKS_REMAINING, 0); }

    // ── Last analysis ─────────────────────────────────────────
    public void saveLastAnalysis(String condition, String severity, long timestamp) {
        prefs.edit()
                .putString(Constants.KEY_LAST_CONDITION, condition)
                .putString(Constants.KEY_LAST_SEVERITY, severity)
                .putLong(Constants.KEY_LAST_ANALYSIS_TS, timestamp)
                .apply();
    }
    public String  getLastCondition()  { return prefs.getString(Constants.KEY_LAST_CONDITION, ""); }
    public String  getLastSeverity()   { return prefs.getString(Constants.KEY_LAST_SEVERITY, ""); }
    public long    getLastAnalysisTs() { return prefs.getLong(Constants.KEY_LAST_ANALYSIS_TS, 0L); }
    public boolean hasAnalysisResult() { return !getLastCondition().isEmpty(); }

    /**
     * Clears only the last-analysis keys.
     *
     * Called by PregnancyDetailsFragment.onComplete() every time a new
     * registration completes, so the home screen never inherits analysis
     * history from a previous session on the same device.
     *
     * Does NOT touch patient details, pregnancy data, PIN, or any other
     * settings — only the three analysis snapshot keys are removed.
     */
    public void clearLastAnalysis() {
        prefs.edit()
                .remove(Constants.KEY_LAST_CONDITION)
                .remove(Constants.KEY_LAST_SEVERITY)
                .remove(Constants.KEY_LAST_ANALYSIS_TS)
                .apply();
    }

    // ── PIN authentication ────────────────────────────────────
    public void   savePinHash(String hash) { prefs.edit().putString("pin_hash", hash).apply(); }
    public String getPinHash()             { return prefs.getString("pin_hash", ""); }
    public boolean isPinSet()              { String h = getPinHash(); return h != null && !h.isEmpty(); }

    // ── Biometric ─────────────────────────────────────────────
    public void    setBiometricEnabled(boolean e) { prefs.edit().putBoolean("biometric_enabled", e).apply(); }
    public boolean isBiometricEnabled()           { return prefs.getBoolean("biometric_enabled", false); }

    // ── Avatar ────────────────────────────────────────────────
    public void   saveAvatarPath(String path) { prefs.edit().putString("avatar_path", path).apply(); }
    public String getAvatarPath()             { return prefs.getString("avatar_path", ""); }

    // ── Generic getter ────────────────────────────────────────
    public String getString(String key, String defaultValue) {
        return prefs.getString(key, defaultValue);
    }

    // ── Clear all ─────────────────────────────────────────────
    public void clearAll() { prefs.edit().clear().apply(); }
}