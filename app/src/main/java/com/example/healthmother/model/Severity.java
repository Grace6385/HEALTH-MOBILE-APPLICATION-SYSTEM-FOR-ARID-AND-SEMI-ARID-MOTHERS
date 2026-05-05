package com.example.healthmother.model;

public enum Severity {
    LOW, MODERATE, URGENT, CRITICAL;

    public static Severity fromString(String s) {
        if (s == null) return LOW;
        switch (s.toUpperCase()) {
            case "MODERATE": return MODERATE;
            case "URGENT":   return URGENT;
            case "CRITICAL": return CRITICAL;
            default:         return LOW;
        }
    }

    public String display() {
        switch (this) {
            case MODERATE: return "MODERATE";
            case URGENT:   return "URGENT";
            case CRITICAL: return "CRITICAL";
            default:       return "LOW";
        }
    }
}