package com.example.healthmother.engine.knowledge;

/**
 * FoodLookup — type definitions only.
 * Data is now supplied by MlNutritionData (ML model).
 * This file is retained so existing fragment imports compile unchanged.
 */
public final class FoodLookup {

    /** A food item recommended for a condition. */
    public static final class FoodItem {
        public final String name;
        public final String reason;
        public final String howTo;

        public FoodItem(String name, String reason, String howTo) {
            this.name   = name;
            this.reason = reason;
            this.howTo  = howTo;
        }
    }

    private FoodLookup() {}
}
