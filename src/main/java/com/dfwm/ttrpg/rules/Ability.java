package com.dfwm.ttrpg.rules;

import java.util.Locale;

public enum Ability {
    STR("Strength", "STR", "Melee damage"),
    DEX("Dexterity", "DEX", "Bows and AC"),
    CON("Constitution", "CON", "Hit points"),
    INT("Intelligence", "INT", "Book magic"),
    WIS("Wisdom", "WIS", "Holy magic"),
    CHA("Charisma", "CHA", "Inborn magic");

    public static final int[] STANDARD_ARRAY = {15, 14, 13, 12, 10, 8};
    public static final int POINT_BUY_BUDGET = 27;
    public static final int POINT_BUY_MIN = 8;
    public static final int POINT_BUY_MAX = 15;

    private final String displayName;
    private final String shortName;
    private final String summary;

    Ability(String displayName, String shortName, String summary) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.summary = summary;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getSummary() {
        return summary;
    }

    public String getShortName() {
        return shortName;
    }

    /**
     * Exact 5E ability modifier formula: floor((score - 10) / 2).
     */
    public static int modifier(int score) {
        return Math.floorDiv(score - 10, 2);
    }

    /**
     * 5E Point Buy cost for a base score in [8, 15]. Returns -1 if out of range.
     */
    public static int pointBuyCost(int score) {
        return switch (score) {
            case 8 -> 0;
            case 9 -> 1;
            case 10 -> 2;
            case 11 -> 3;
            case 12 -> 4;
            case 13 -> 5;
            case 14 -> 7;
            case 15 -> 9;
            default -> -1;
        };
    }

    public static Ability fromId(String id) {
        if (id == null) return STR;
        String norm = id.trim().toUpperCase(Locale.ROOT);
        for (Ability a : values()) {
            if (a.name().equals(norm) || a.displayName.toUpperCase(Locale.ROOT).equals(norm)) {
                return a;
            }
        }
        throw new IllegalArgumentException("Unknown ability: " + id);
    }
}
