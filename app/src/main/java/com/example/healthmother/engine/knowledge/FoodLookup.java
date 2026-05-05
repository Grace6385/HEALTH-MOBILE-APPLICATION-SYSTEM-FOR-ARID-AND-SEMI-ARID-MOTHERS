package com.example.healthmother.engine.knowledge;

/** FoodLookup — type definitions only. Data from MlNutritionData. */
public final class FoodLookup {
    public static final class FoodItem {
        public final String name;
        public final String reason;
        public final String howTo;
        public FoodItem(String name, String reason, String howTo) {
            this.name = name; this.reason = reason; this.howTo = howTo;
        }
    }
    private FoodLookup() {}
}
