package com.example.healthmother.utils;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * PregnancyCalculator
 * ─────────────────────────────────────────────────────────────
 * All LMP-based pregnancy calculations. Pure static methods with
 * no Android dependencies — fully unit testable.
 *
 * Formula: standard Naegele's rule
 *   Due date  = LMP + 280 days (40 weeks)
 *   Week      = floor(daysSinceLMP / 7) + 1
 *   Trimester = week ≤ 13 → 1 | week ≤ 26 → 2 | else → 3
 */
public final class PregnancyCalculator {

    public static final String DATE_FORMAT = "yyyy-MM-dd";
    public static final String DISPLAY_FORMAT = "d MMM yyyy";
    private static final int GESTATION_DAYS = 280;

    private PregnancyCalculator() {}

    // ── Result container ──────────────────────────────────────

    public static class Result {
        public final int    weeksPregnant;
        public final int    trimester;
        public final String dueDateIso;       // "yyyy-MM-dd"
        public final String dueDateDisplay;   // "15 Sep 2026"
        public final int    weeksRemaining;
        public final String errorKey;         // null if valid

        Result(int w, int t, String dueIso, String dueDsp, int rem) {
            this.weeksPregnant  = w;
            this.trimester      = t;
            this.dueDateIso     = dueIso;
            this.dueDateDisplay = dueDsp;
            this.weeksRemaining = rem;
            this.errorKey       = null;
        }

        Result(String errorKey) {
            this.weeksPregnant  = 0;
            this.trimester      = 1;
            this.dueDateIso     = "";
            this.dueDateDisplay = "";
            this.weeksRemaining = 0;
            this.errorKey       = errorKey;
        }

        public boolean isValid() { return errorKey == null; }
    }

    // ── Main calculation ──────────────────────────────────────

    /**
     * Calculate all pregnancy data from an LMP date string.
     * @param lmpDateStr ISO date string "yyyy-MM-dd"
     * @return Result with all fields populated, or Result with errorKey set.
     */
    public static Result calculate(String lmpDateStr) {
        if (lmpDateStr == null || lmpDateStr.trim().isEmpty()) {
            return new Result("error_lmp_required");
        }

        Date lmpDate;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.US);
            sdf.setLenient(false);
            lmpDate = sdf.parse(lmpDateStr.trim());
        } catch (ParseException e) {
            return new Result("error_lmp_invalid");
        }

        Date today = stripTime(new Date());
        lmpDate     = stripTime(lmpDate);

        // Reject future LMP dates
        if (lmpDate.after(today)) {
            return new Result("error_lmp_future");
        }

        long daysSinceLmp = TimeUnit.MILLISECONDS.toDays(today.getTime() - lmpDate.getTime());

        // Reject dates too far in the past
        int maxDays = Constants.MAX_LMP_WEEKS_BACK * 7;
        if (daysSinceLmp > maxDays) {
            return new Result("error_lmp_too_old");
        }

        // Calculate week (1-based)
        int weeksPregnant = (int) (daysSinceLmp / 7) + 1;
        weeksPregnant = Math.min(weeksPregnant, Constants.MAX_SAFE_WEEKS);

        // Trimester
        int trimester;
        if (weeksPregnant <= 13)      trimester = 1;
        else if (weeksPregnant <= 26) trimester = 2;
        else                          trimester = 3;

        // Due date = LMP + 280 days
        Calendar cal = Calendar.getInstance();
        cal.setTime(lmpDate);
        cal.add(Calendar.DAY_OF_YEAR, GESTATION_DAYS);
        Date dueDate = cal.getTime();

        SimpleDateFormat isoFmt  = new SimpleDateFormat(DATE_FORMAT,    Locale.US);
        SimpleDateFormat dispFmt = new SimpleDateFormat(DISPLAY_FORMAT, Locale.US);

        String dueDateIso     = isoFmt.format(dueDate);
        String dueDateDisplay = dispFmt.format(dueDate);

        // Weeks remaining (can be negative if past due)
        long daysUntilDue = TimeUnit.MILLISECONDS.toDays(dueDate.getTime() - today.getTime());
        int  weeksRemaining = Math.max(0, (int) (daysUntilDue / 7));

        return new Result(weeksPregnant, trimester, dueDateIso, dueDateDisplay, weeksRemaining);
    }

    /** Format a trimester number as an ordinal string: 1→"1st", 2→"2nd", 3→"3rd". */
    public static String trimesterOrdinal(int trimester) {
        switch (trimester) {
            case 1: return "1st";
            case 2: return "2nd";
            case 3: return "3rd";
            default: return trimester + "th";
        }
    }

    /** Format a yyyy-MM-dd string to display format "d MMM yyyy". */
    public static String formatForDisplay(String isoDate) {
        if (isoDate == null || isoDate.isEmpty()) return "";
        try {
            SimpleDateFormat in  = new SimpleDateFormat(DATE_FORMAT,    Locale.US);
            SimpleDateFormat out = new SimpleDateFormat(DISPLAY_FORMAT, Locale.US);
            return out.format(in.parse(isoDate));
        } catch (ParseException e) {
            return isoDate;
        }
    }

    // ── Helpers ───────────────────────────────────────────────

    private static Date stripTime(Date date) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(date);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE,      0);
        cal.set(Calendar.SECOND,      0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTime();
    }
}