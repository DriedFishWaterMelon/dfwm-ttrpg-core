package com.dfwm.ttrpg.rules;

import java.util.Locale;

public enum DamageType {
    ACID("Acid"),
    BLUDGEONING("Bludgeoning"),
    COLD("Cold"),
    FIRE("Fire"),
    FORCE("Force"),
    LIGHTNING("Lightning"),
    NECROTIC("Necrotic"),
    PIERCING("Piercing"),
    POISON("Poison"),
    PSYCHIC("Psychic"),
    RADIANT("Radiant"),
    SLASHING("Slashing"),
    THUNDER("Thunder");

    private final String displayName;

    DamageType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getId() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static DamageType fromId(String id) {
        if (id == null) return BLUDGEONING;
        return DamageType.valueOf(id.trim().toUpperCase(Locale.ROOT));
    }
}
