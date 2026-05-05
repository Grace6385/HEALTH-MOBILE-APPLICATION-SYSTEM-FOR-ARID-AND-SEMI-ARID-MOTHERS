package com.example.healthmother.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.healthmother.utils.PregnancyCalculator;

/**
 * OnboardingViewModel
 * ─────────────────────────────────────────────────────────────
 * Shared ViewModel scoped to OnboardingActivity.
 * Holds form state across the 3 onboarding steps so data
 * survives fragment transitions and screen rotations.
 *
 * Step 1 (PersonalDetails) writes: name, phone, region, language
 * Step 2 (PregnancyDetails) writes: lmpDate, pregnancyResult
 * SplashActivity reads: isOnboardingComplete (from PrefsManager, not here)
 */
public class OnboardingViewModel extends ViewModel {

    // ── Step 1 fields ─────────────────────────────────────────
    private final MutableLiveData<String> name     = new MutableLiveData<>("");
    private final MutableLiveData<String> phone    = new MutableLiveData<>("");
    private final MutableLiveData<String> region   = new MutableLiveData<>("");
    private final MutableLiveData<String> language = new MutableLiveData<>("English");

    // ── Step 2 fields ─────────────────────────────────────────
    private final MutableLiveData<String> lmpDate           = new MutableLiveData<>("");
    private final MutableLiveData<PregnancyCalculator.Result> pregnancyResult
            = new MutableLiveData<>(null);

    // ── Step 1 accessors ──────────────────────────────────────
    public LiveData<String> getName()     { return name; }
    public LiveData<String> getPhone()    { return phone; }
    public LiveData<String> getRegion()   { return region; }
    public LiveData<String> getLanguage() { return language; }

    public void setName(String v)     { name.setValue(v); }
    public void setPhone(String v)    { phone.setValue(v); }
    public void setRegion(String v)   { region.setValue(v); }
    public void setLanguage(String v) { language.setValue(v); }

    // ── Step 2 accessors ──────────────────────────────────────
    public LiveData<String> getLmpDate()                          { return lmpDate; }
    public LiveData<PregnancyCalculator.Result> getPregnancyResult() { return pregnancyResult; }

    public void setLmpDate(String v) {
        lmpDate.setValue(v);
        // Recalculate immediately on every LMP change so the preview card stays live
        if (v != null && !v.isEmpty()) {
            pregnancyResult.setValue(PregnancyCalculator.calculate(v));
        } else {
            pregnancyResult.setValue(null);
        }
    }

    // ── Convenience getters (for saving to PrefsManager) ──────
    public String getNameValue()     { return name.getValue()     != null ? name.getValue()     : ""; }
    public String getPhoneValue()    { return phone.getValue()    != null ? phone.getValue()    : ""; }
    public String getRegionValue()   { return region.getValue()   != null ? region.getValue()   : ""; }
    public String getLanguageValue() { return language.getValue() != null ? language.getValue() : "English"; }
    public String getLmpDateValue()  { return lmpDate.getValue()  != null ? lmpDate.getValue()  : ""; }
}