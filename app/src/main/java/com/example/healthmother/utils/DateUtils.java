package com.example.healthmother.utils;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public final class DateUtils {

    private DateUtils() {}

    // ── ISO date arithmetic ───────────────────────────────────────────────

    public static long daysBetween(String fromIso, String toIso) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date from = sdf.parse(fromIso);
            Date to   = sdf.parse(toIso);
            if (from == null || to == null) return 0;
            return TimeUnit.MILLISECONDS.toDays(to.getTime() - from.getTime());
        } catch (ParseException e) { return 0; }
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    public static String todayDisplay() {
        return new SimpleDateFormat("d MMM yyyy", Locale.US).format(new Date());
    }

    /**
     * Returns a human-readable "time since" string from an ISO date string.
     * e.g. "Today", "Yesterday", "3 days ago", "2 weeks ago".
     */
    public static String timeSince(String isoDate) {
        if (isoDate == null || isoDate.isEmpty()) return "";
        long days = daysBetween(isoDate, today());
        return daysToLabel(days);
    }

    /**
     * Returns a human-readable "time since" string from a Unix millisecond
     * timestamp.
     *
     * This is the method HomeViewModel should use, because
     * PrefsManager.saveLastAnalysis() stores the timestamp with putLong().
     * Calling getString() on a long-typed SharedPreferences key throws
     * ClassCastException — use this method instead.
     */
    public static String timeSinceTimestamp(long timestampMillis) {
        if (timestampMillis <= 0) return "";
        long nowMillis = System.currentTimeMillis();
        long diffMillis = nowMillis - timestampMillis;
        if (diffMillis < 0) return "Just now";
        long days = TimeUnit.MILLISECONDS.toDays(diffMillis);
        return daysToLabel(days);
    }

    // ── Shared label builder ──────────────────────────────────────────────

    private static String daysToLabel(long days) {
        if (days == 0)  return "Today";
        if (days == 1)  return "Yesterday";
        if (days < 7)   return days + " days ago";
        if (days < 14)  return "1 week ago";
        if (days < 30)  return (days / 7) + " weeks ago";
        return (days / 30) + " months ago";
    }

    // ── Misc helpers ──────────────────────────────────────────────────────

    public static int dayOfWeekIndex() {
        return Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1;
    }
}