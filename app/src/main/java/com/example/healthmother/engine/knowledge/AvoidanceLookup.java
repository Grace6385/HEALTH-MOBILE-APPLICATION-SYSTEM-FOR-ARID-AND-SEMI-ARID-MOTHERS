package com.example.healthmother.engine.knowledge;

/** AvoidanceLookup — type definitions only. Data from MlNutritionData. */
public final class AvoidanceLookup {
    public static final class AvoidItem {
        public final String name;
        public final String reason;
        public AvoidItem(String name, String reason) {
            this.name = name; this.reason = reason;
        }
    }
    private AvoidanceLookup() {}
}
