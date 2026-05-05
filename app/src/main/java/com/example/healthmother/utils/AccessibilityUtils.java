package com.example.healthmother.utils;

import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;

/**
 * AccessibilityUtils.java
 * ═══════════════════════════════════════════════════════════════════════
 * Accessibility utilities used across all fragments.
 *
 * 1. TalkBack announcements — announce() / announceResult()
 * 2. Haptic feedback       — vibrateForSeverity()
 * 3. View helpers          — setDescription() / hideFromAccessibility()
 *                            / markAsLiveRegion()
 *
 * Deprecation notes
 * ─────────────────
 * • AccessibilityEvent.obtain(int) is deprecated from API 33 (Android 13).
 *   We branch on Build.VERSION.SDK_INT: API 33+ uses the constructor
 *   new AccessibilityEvent(type); older APIs keep the obtain() call inside
 *   a @SuppressWarnings("deprecation") block so javac stops warning.
 *
 * • Vibrator.vibrate(long[], int) is deprecated from API 26 (Android 8).
 *   The pre-26 path is already guarded inside an else branch that only
 *   runs on API < 26 devices. It is wrapped in @SuppressWarnings so the
 *   compiler note is suppressed at the narrowest possible scope.
 * ═══════════════════════════════════════════════════════════════════════
 */
public final class AccessibilityUtils {

    private AccessibilityUtils() {}

    // ── Vibration patterns (ms: [delay, on, off, on, off ...]) ────────────
    private static final long[] PATTERN_EMERGENCY = { 0, 120, 80, 120, 80, 120 };
    private static final long[] PATTERN_URGENT    = { 0, 120, 100, 120 };
    private static final long[] PATTERN_MODERATE  = { 0, 80 };

    // ═══════════════════════════════════════════════════════════════════════
    // ANNOUNCEMENTS
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Posts an accessibility announcement that TalkBack will read aloud.
     * Safe to call from any thread — posts onto the view's message queue.
     */
    public static void announce(View anchorView, String message) {
        if (anchorView == null || message == null || message.isEmpty()) return;
        Context context = anchorView.getContext();
        if (context == null) return;

        AccessibilityManager am = (AccessibilityManager)
                context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am == null || !am.isEnabled()) return;

        anchorView.post(() -> {
            // API 33+ deprecates AccessibilityEvent.obtain() in favour of
            // the constructor. Branch here so neither path triggers a warning.
            AccessibilityEvent event;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                event = new AccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT);
            } else {
                event = obtainEventCompat();
            }
            event.getText().add(message);
            event.setClassName(anchorView.getClass().getName());
            event.setPackageName(context.getPackageName());
            am.sendAccessibilityEvent(event);
        });
    }

    /**
     * Isolated helper so the @SuppressWarnings scope is as narrow as possible.
     * Called only on API < 33 where obtain() is still the correct API.
     */
    @SuppressWarnings("deprecation")
    private static AccessibilityEvent obtainEventCompat() {
        return AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT);
    }

    /**
     * Convenience overload — announces a result severity summary.
     * Call immediately after SymptomResultFragment populates its views.
     */
    public static void announceResult(View anchorView,
                                      String conditionName,
                                      String severityDisplay) {
        if (conditionName == null || severityDisplay == null) return;
        String message = "Analysis complete. Condition: " + conditionName
                + ". Severity: " + severityDisplay
                + ". Please review the recommended actions below.";
        announce(anchorView, message);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // HAPTIC FEEDBACK
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Triggers a vibration pattern matching the severity of the diagnosis.
     * No-op if VIBRATE permission is missing or hardware is absent.
     *
     * CRITICAL → 3 pulses  |  URGENT → 2  |  MODERATE → 1  |  LOW → silent
     */
    public static void vibrateForSeverity(Context context,
                                          com.example.healthmother.model.Severity severity) {
        if (context == null || severity == null) return;

        long[] pattern;
        switch (severity) {
            case CRITICAL: pattern = PATTERN_EMERGENCY; break;
            case URGENT:   pattern = PATTERN_URGENT;    break;
            case MODERATE: pattern = PATTERN_MODERATE;  break;
            default:       return; // LOW — no vibration
        }

        vibratePattern(context, pattern);
    }

    /**
     * Routes vibration to the correct API level.
     *
     * API 31+ (Android 12) — VibratorManager
     * API 26+ (Android 8)  — Vibrator + VibrationEffect
     * API < 26             — legacy Vibrator.vibrate(long[], int)
     *                        wrapped in @SuppressWarnings at narrowest scope
     */
    private static void vibratePattern(Context context, long[] pattern) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // API 31+
                VibratorManager vm = (VibratorManager)
                        context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    vm.getDefaultVibrator()
                            .vibrate(VibrationEffect.createWaveform(pattern, -1));
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // API 26–30
                Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null && v.hasVibrator()) {
                    v.vibrate(VibrationEffect.createWaveform(pattern, -1));
                }
            } else {
                // API < 26 — deprecated path, isolated in its own method
                vibrateLegacy(context, pattern);
            }
        } catch (Exception ignored) {
            // Vibration is non-critical — never let it crash the app
        }
    }

    /**
     * Legacy vibration for API < 26.
     * Isolated so @SuppressWarnings covers only the deprecated call,
     * not the entire vibratePattern() method.
     */
    @SuppressWarnings("deprecation")
    private static void vibrateLegacy(Context context, long[] pattern) {
        Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null) v.vibrate(pattern, -1);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CONTENT DESCRIPTION HELPERS
    // ═══════════════════════════════════════════════════════════════════════

    /** Sets a content description only if the view is non-null. */
    public static void setDescription(View view, String description) {
        if (view != null && description != null) {
            view.setContentDescription(description);
        }
    }

    /** Hides decorative views (dividers, bullets) from the accessibility tree. */
    public static void hideFromAccessibility(View view) {
        if (view != null) {
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    /**
     * Marks a view as a polite live region so TalkBack re-reads its text
     * whenever it changes — without a manual announce() call.
     */
    public static void markAsLiveRegion(View view) {
        if (view != null) {
            view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
    }
}