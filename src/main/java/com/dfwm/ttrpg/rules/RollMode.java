package com.dfwm.ttrpg.rules;

public enum RollMode {
    NORMAL,
    ADVANTAGE,
    DISADVANTAGE;

    /**
     * Strict 5E rule: any number of Advantage sources and any number of Disadvantage sources
     * cancel each other out into a NORMAL roll.
     */
    public static RollMode resolve(boolean hasAdvantage, boolean hasDisadvantage) {
        if (hasAdvantage && hasDisadvantage) {
            return NORMAL;
        }
        if (hasAdvantage) {
            return ADVANTAGE;
        }
        if (hasDisadvantage) {
            return DISADVANTAGE;
        }
        return NORMAL;
    }
}
