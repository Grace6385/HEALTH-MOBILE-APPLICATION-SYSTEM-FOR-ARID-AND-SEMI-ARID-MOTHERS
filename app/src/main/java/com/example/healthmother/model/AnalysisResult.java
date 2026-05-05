package com.example.healthmother.model;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * AnalysisResult.java
 * ═══════════════════════════════════════════════════════════════════════
 * Immutable value object produced by RecommendationEngine and consumed by:
 *  - SymptomResultFragment (Phase 4) — displays severity banner + actions
 *  - NutritionFragment     (Phase 5) — reads conditionId for food lookup
 *  - ReportFragment        (Phase 5) — assembles the health report
 *
 * Changes from the original stub:
 *  - Added conditionId field (nullable — null when no match or on error)
 *  - Kept all original fields and constructor signatures intact
 *  - Added a full constructor that includes conditionId
 * ═══════════════════════════════════════════════════════════════════════
 */
public class AnalysisResult {

    /**
     * The database condition ID (e.g. "cond_001").
     * Null when analysis produced no match or a validation/error result.
     * Used by NutritionFragment to call FoodLookup with the right condition.
     */
    @Nullable
    public final String conditionId;

    /** Human-readable condition name shown in the result banner. */
    public final String conditionName;

    /** Severity tier — drives banner colour and urgency messaging. */
    public final Severity severity;

    /**
     * Match confidence in [0.0, 1.0].
     * Displayed as a percentage. Never claims 100% (capped at 0.95).
     * 0.0 for validation errors and no-match results.
     */
    public final float confidence;

    /**
     * Clinical description + educational note + differential diagnoses.
     * Displayed in the explanation card on the result screen.
     */
    public final String explanation;

    /**
     * Ordered list of CHW actions from the database.
     * Displayed as a numbered action list on the result screen.
     */
    public final List<String> actions;

    /**
     * Warning signs and facility referral triggers.
     * Displayed in the red alert section on the result screen.
     */
    public final List<String> alerts;

    /**
     * Short prognosis statement based on severity tier.
     * Shown below the explanation card.
     */
    public final String prognosis;

    /**
     * Engine version string (e.g. "mamasheria_v1.0").
     * Shown in the generated report for traceability.
     */
    public final String modelVersion;

    // ── Constructors ──────────────────────────────────────────────────────

    /**
     * Full constructor including conditionId.
     * Used by RecommendationEngine.
     */
    public AnalysisResult(@Nullable String conditionId,
                          String conditionName,
                          Severity severity,
                          float confidence,
                          String explanation,
                          List<String> actions,
                          List<String> alerts,
                          String prognosis,
                          String modelVersion) {
        this.conditionId   = conditionId;
        this.conditionName = conditionName;
        this.severity      = severity;
        this.confidence    = confidence;
        this.explanation   = explanation;
        this.actions       = actions;
        this.alerts        = alerts;
        this.prognosis     = prognosis;
        this.modelVersion  = modelVersion;
    }

    /**
     * Legacy constructor without conditionId — kept for backward
     * compatibility with any existing call sites in the codebase.
     * conditionId is set to null.
     */
    public AnalysisResult(String conditionName,
                          Severity severity,
                          float confidence,
                          String explanation,
                          List<String> actions,
                          List<String> alerts,
                          String prognosis,
                          String modelVersion) {
        this(null, conditionName, severity, confidence,
                explanation, actions, alerts, prognosis, modelVersion);
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /** Confidence as integer percentage [0–100]. */
    public int confidencePercent() { return Math.round(confidence * 100); }

    /** True when this result represents a real matched condition. */
    public boolean hasMatch() {
        return conditionId != null && !conditionId.isEmpty();
    }

    /** True when this is an emergency/critical result. */
    public boolean isEmergency() {
        return severity == Severity.CRITICAL;
    }
}