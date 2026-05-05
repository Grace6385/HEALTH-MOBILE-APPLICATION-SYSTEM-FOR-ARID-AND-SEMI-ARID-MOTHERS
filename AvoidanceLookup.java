package com.example.healthmother.engine.knowledge;

/**
 * AvoidanceLookup — type definitions only.
 * Data is now supplied by MlNutritionData (ML model).
 */
public final class AvoidanceLookup {

    /** A food or substance to avoid. */
    public static final class AvoidItem {
        public final String name;
        public final String reason;

        public AvoidItem(String name, String reason) {
            this.name   = name;
            this.reason = reason;
        }
    }

    private AvoidanceLookup() {}
}
