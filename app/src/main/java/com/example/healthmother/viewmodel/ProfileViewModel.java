package com.example.healthmother.viewmodel;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.healthmother.utils.PrefsManager;
import com.example.healthmother.utils.PregnancyCalculator;

import at.favre.lib.crypto.bcrypt.BCrypt;

public class ProfileViewModel extends AndroidViewModel {

    private final PrefsManager prefs;

    private final MutableLiveData<String>  name       = new MutableLiveData<>();
    private final MutableLiveData<String>  phone      = new MutableLiveData<>();
    private final MutableLiveData<String>  region     = new MutableLiveData<>();
    private final MutableLiveData<String>  language   = new MutableLiveData<>();
    private final MutableLiveData<String>  initials   = new MutableLiveData<>();
    private final MutableLiveData<String>  lmpDisplay = new MutableLiveData<>();
    private final MutableLiveData<Integer> weeks      = new MutableLiveData<>();
    private final MutableLiveData<String>  trimester  = new MutableLiveData<>();
    private final MutableLiveData<String>  dueDate    = new MutableLiveData<>();
    private final MutableLiveData<Integer> remaining  = new MutableLiveData<>();
    private final MutableLiveData<Boolean> pinSet     = new MutableLiveData<>();
    private final MutableLiveData<Boolean> biometric  = new MutableLiveData<>();

    public ProfileViewModel(@NonNull Application application) {
        super(application);
        prefs = new PrefsManager(application);
        load();
    }

    public void load() {
        String fullName = prefs.getPatientName();
        name.setValue(fullName);
        phone.setValue(prefs.getPatientPhone());
        region.setValue(prefs.getPatientRegion());
        language.setValue(prefs.getPatientLanguage());

        String init = "";
        String[] parts = fullName.trim().split(" ");
        if (parts.length >= 1 && !parts[0].isEmpty()) init += parts[0].charAt(0);
        if (parts.length >= 2 && !parts[1].isEmpty()) init += parts[1].charAt(0);
        initials.setValue(init.toUpperCase());

        lmpDisplay.setValue(PregnancyCalculator.formatForDisplay(prefs.getLmpDate()));
        weeks.setValue(prefs.getWeeksPregnant());
        trimester.setValue(PregnancyCalculator.trimesterOrdinal(prefs.getTrimester()) + " Trimester");
        dueDate.setValue(PregnancyCalculator.formatForDisplay(prefs.getDueDate()));
        remaining.setValue(prefs.getWeeksRemaining());
        pinSet.setValue(prefs.isPinSet());
        biometric.setValue(prefs.isBiometricEnabled());
    }

    public boolean savePin(String pin) {
        if (pin == null || pin.length() != 4) return false;
        String hash = BCrypt.withDefaults().hashToString(12, pin.toCharArray());
        prefs.savePinHash(hash);
        pinSet.setValue(true);
        return true;
    }

    public void removePin() {
        prefs.savePinHash("");
        pinSet.setValue(false);
    }

    public void setBiometric(boolean enabled) {
        prefs.setBiometricEnabled(enabled);
        biometric.setValue(enabled);
    }

    public LiveData<String>  getName()       { return name; }
    public LiveData<String>  getPhone()      { return phone; }
    public LiveData<String>  getRegion()     { return region; }
    public LiveData<String>  getLanguage()   { return language; }
    public LiveData<String>  getInitials()   { return initials; }
    public LiveData<String>  getLmpDisplay() { return lmpDisplay; }
    public LiveData<Integer> getWeeks()      { return weeks; }
    public LiveData<String>  getTrimester()  { return trimester; }
    public LiveData<String>  getDueDate()    { return dueDate; }
    public LiveData<Integer> getRemaining()  { return remaining; }
    public LiveData<Boolean> getPinSet()     { return pinSet; }
    public LiveData<Boolean> getBiometric()  { return biometric; }
}