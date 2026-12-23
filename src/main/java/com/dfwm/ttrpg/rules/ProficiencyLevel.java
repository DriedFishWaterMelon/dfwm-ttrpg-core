package com.dfwm.ttrpg.rules;

public enum ProficiencyLevel {
    NONE(0.0),
    HALF(0.5),
    PROFICIENT(1.0),
    EXPERTISE(2.0);

    private final double multiplier;

    ProficiencyLevel(double multiplier) {
        this.multiplier = multiplier;
    }

    public int apply(int proficiencyBonus) {
        return (int) Math.floor(proficiencyBonus * multiplier);
    }

    public ProficiencyLevel max(ProficiencyLevel other) {
        return this.ordinal() >= other.ordinal() ? this : other;
    }
}
