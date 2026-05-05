package com.example.healthmother.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.healthmother.utils.DateUtils;
import com.example.healthmother.utils.PrefsManager;
import com.example.healthmother.utils.PregnancyCalculator;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * HomeViewModel — extended with due-date alert and countdown support.
 *
 * New fields:
 *   isNearDue   — true when weeksPregnant >= 39  (show countdown + yellow banner)
 *   isOverdue   — true when today > due date      (show overdue message)
 *   dueDateMs   — due date as milliseconds since epoch (drives CountDownTimer in Fragment)
 *   alertMessage — the broadcast message shown when app opens at week 40+
 */
public class HomeViewModel extends AndroidViewModel {

    private final PrefsManager prefs;

    // Existing LiveData
    private final MutableLiveData<String>  patientName     = new MutableLiveData<>();
    private final MutableLiveData<Integer> weeksPregnant   = new MutableLiveData<>();
    private final MutableLiveData<Integer> trimester       = new MutableLiveData<>();
    private final MutableLiveData<String>  dueDate         = new MutableLiveData<>();
    private final MutableLiveData<Integer> weeksRemaining  = new MutableLiveData<>();
    private final MutableLiveData<Integer> progressPercent = new MutableLiveData<>();
    private final MutableLiveData<String>  lastCondition   = new MutableLiveData<>("");
    private final MutableLiveData<String>  lastSeverity    = new MutableLiveData<>("");
    private final MutableLiveData<String>  lastAnalysisTime= new MutableLiveData<>("");
    private final MutableLiveData<String>  dailyTip        = new MutableLiveData<>();

    // ── New LiveData for due-date countdown ───────────────────────────────
    /** True when weeks >= 39 — triggers visible countdown + yellow banner. */
    private final MutableLiveData<Boolean> isNearDue    = new MutableLiveData<>(false);
    /** True when today's date is past the estimated due date. */
    private final MutableLiveData<Boolean> isOverdue    = new MutableLiveData<>(false);
    /** Due date as milliseconds — drives CountDownTimer in HomeFragment. */
    private final MutableLiveData<Long>    dueDateMs    = new MutableLiveData<>(0L);
    /** Non-null when a broadcast alert should be shown on app open. */
    private final MutableLiveData<String>  alertMessage = new MutableLiveData<>(null);

    private static final String[] TIPS = {
            "Add moringa to morning porridge — 28mg iron per 100g, more than spinach.",
            "Camel milk contains lactoferrin which supports immunity during pregnancy.",
            "Drink at least 8 glasses of water today. Dehydration comes faster in ASAL heat.",
            "Baobab fruit has 6x more Vitamin C than an orange. Mix the powder into water.",
            "Dried termites (ng'umbi) are 38g protein per 100g — roast with a little salt.",
            "Omena (dagaa) fish provides haem iron your body absorbs more easily.",
            "Sorghum ugali releases energy more slowly than maize — better for strength.",
            "Rest when you feel dizzy on standing — normal in the 2nd trimester.",
            "Black-eyed beans (njahi) are high in folate. Eat 3 times a week if available.",
            "Mursik fermented milk contains natural probiotics for digestion.",
            "Wild spinach (terere) has more iron than cultivated spinach.",
            "Groundnuts provide healthy fats essential for your baby's brain development.",
            "Sleep on your left side when possible — improves blood flow to your baby.",
            "Your baby's bones are hardening. Milk, sardines and leafy greens support this.",
    };

    public HomeViewModel(@NonNull Application application) {
        super(application);
        prefs = new PrefsManager(application);
        loadFromPrefs();
    }

    public void refresh() { loadFromPrefs(); }

    private void loadFromPrefs() {
        String name = prefs.getPatientName();
        patientName.setValue(name.isEmpty() ? "there" : name.split(" ")[0]);

        int    weeks     = prefs.getWeeksPregnant();
        int    trim      = prefs.getTrimester();
        int    remaining = prefs.getWeeksRemaining();
        String dueDateStr = PregnancyCalculator.formatForDisplay(prefs.getDueDate());

        weeksPregnant.setValue(weeks);
        trimester.setValue(trim);
        dueDate.setValue(dueDateStr);
        weeksRemaining.setValue(remaining);
        progressPercent.setValue(Math.min(100, Math.max(0, (int)((weeks / 40f) * 100))));

        // ── Due-date logic ────────────────────────────────────────────────
        long dueMs = parseDueDateMs(prefs.getDueDate());
        dueDateMs.setValue(dueMs);

        long nowMs = System.currentTimeMillis();
        boolean nearDue  = weeks >= 39;
        boolean overdue  = dueMs > 0 && nowMs > dueMs;

        isNearDue.setValue(nearDue);
        isOverdue.setValue(overdue);

        // Build broadcast alert message
        if (overdue) {
            alertMessage.setValue(
                    "⚠ You are past your estimated due date. Please contact your Community Health Worker or go to the nearest health facility today.");
        } else if (weeks >= 41) {
            alertMessage.setValue(
                    "⚠ You are at " + weeks + " weeks. Your baby could arrive any day now — "
                            + "make sure your ANC card and transport are ready. Contact your CHW today.");
        } else if (weeks == 40) {
            alertMessage.setValue(
                    "Your baby is due this week (Week 40). Watch for contractions, "
                            + "waters breaking, or any of the warning signs. Your bag should be ready.");
        } else if (weeks == 39) {
            alertMessage.setValue(
                    "You are at Week 39 — one week from your due date. "
                            + "Rest, eat well, and keep your CHW's number nearby.");
        } else {
            alertMessage.setValue(null); // no alert needed
        }

        if (prefs.hasAnalysisResult()) {
            lastCondition.setValue(prefs.getLastCondition());
            lastSeverity.setValue(prefs.getLastSeverity());
            long ts = prefs.getLastAnalysisTs();
            lastAnalysisTime.setValue(DateUtils.timeSinceTimestamp(ts));
        }

        dailyTip.setValue(TIPS[DateUtils.dayOfWeekIndex() % TIPS.length]);
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /**
     * Parses a yyyy-MM-dd ISO due date string and returns midnight of that
     * day as milliseconds. Returns 0 if the string is null or unparseable.
     */
    private long parseDueDateMs(String isoDate) {
        if (isoDate == null || isoDate.isEmpty()) return 0L;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date d = sdf.parse(isoDate);
            return d != null ? d.getTime() : 0L;
        } catch (Exception e) {
            return 0L;
        }
    }

    // ── LiveData getters ──────────────────────────────────────────────────

    public LiveData<String>  getPatientName()      { return patientName; }
    public LiveData<Integer> getWeeksPregnant()    { return weeksPregnant; }
    public LiveData<Integer> getTrimester()        { return trimester; }
    public LiveData<String>  getDueDate()          { return dueDate; }
    public LiveData<Integer> getWeeksRemaining()   { return weeksRemaining; }
    public LiveData<Integer> getProgressPercent()  { return progressPercent; }
    public LiveData<String>  getLastCondition()    { return lastCondition; }
    public LiveData<String>  getLastSeverity()     { return lastSeverity; }
    public LiveData<String>  getLastAnalysisTime() { return lastAnalysisTime; }
    public LiveData<String>  getDailyTip()         { return dailyTip; }
    public LiveData<Boolean> getIsNearDue()        { return isNearDue; }
    public LiveData<Boolean> getIsOverdue()        { return isOverdue; }
    public LiveData<Long>    getDueDateMs()        { return dueDateMs; }
    public LiveData<String>  getAlertMessage()     { return alertMessage; }
    public boolean           hasLastAnalysis()     { return prefs.hasAnalysisResult(); }
}