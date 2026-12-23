package com.dfwm.ttrpg.rules;

import java.util.Locale;

/**
 * All 8 5E Weapon Mastery properties.
 */
public enum WeaponMastery {
    CLEAVE("cleave", "Cleave", "diamond, netherite axes", "Also strike a second foe beside the target for 1d8, once every {once}."),
    GRAZE("graze", "Graze", "heavy swords", "Weak or hindered swings still deal your full ability modifier."),
    NICK("nick", "Nick", "light swords, hoes", "Hitting makes your attacks 25% faster for 3 seconds."),
    PUSH("push", "Push", "shovels", "Shove the struck creature away from you."),
    SAP("sap", "Sap", "iron swords, pickaxes", "The struck creature is weakened and hits softer for 4 seconds."),
    SLOW("slow", "Slow", "crossbows", "Slow the target for 4 seconds."),
    TOPPLE("topple", "Topple", "axes, tridents", "CON save or the target is knocked prone for 4 seconds."),
    VEX("vex", "Vex", "bows, diamond swords", "Your next hit on the same target has advantage.");

    private final String icon;
    private final String displayName;
    private final String weapons;
    private final String description;

    WeaponMastery(String icon, String displayName, String weapons, String description) {
        this.icon = icon;
        this.displayName = displayName;
        this.weapons = weapons;
        this.description = description;
    }

    /** Picture shown beside the name in menus. */
    public String getIcon() {
        return icon;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** Which vanilla weapons carry this property, for menus. */
    public String getWeapons() {
        return weapons;
    }

    public String getDescription() {
        return description;
    }

    public String getTagPath() {
        return "weapon_mastery/" + name().toLowerCase(Locale.ROOT);
    }
}
