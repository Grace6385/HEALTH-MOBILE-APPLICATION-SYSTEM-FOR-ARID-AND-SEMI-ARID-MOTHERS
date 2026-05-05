package com.example.healthmother.engine.knowledge;

/**
 * MealPlanner — type definitions only.
 * Data is now supplied by MlNutritionData (ML model).
 */
public final class MealPlanner {

    /** One slot in a daily meal plan. */
    public static final class MealSlot {
        public final String label;
        public final String suggestion;
        public final String keyNutrient;

        public MealSlot(String label, String suggestion, String keyNutrient) {
            this.label       = label;
            this.suggestion  = suggestion;
            this.keyNutrient = keyNutrient;
        }
    }

    private MealPlanner() {}
}
