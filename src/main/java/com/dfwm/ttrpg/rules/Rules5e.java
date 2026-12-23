package com.dfwm.ttrpg.rules;

/**
 * Core 5E (SRD 5.2) mathematical tables and formulas.
 */
public final class Rules5e {
    /**
     * Full caster spell slots per level (index = level - 1; columns = slot levels 1..9).
     */
    private static final int[][] FULL_CASTER_SLOTS = {
            {2, 0, 0, 0, 0, 0, 0, 0, 0}, // L1
            {3, 0, 0, 0, 0, 0, 0, 0, 0}, // L2
            {4, 2, 0, 0, 0, 0, 0, 0, 0}, // L3
            {4, 3, 0, 0, 0, 0, 0, 0, 0}, // L4
            {4, 3, 2, 0, 0, 0, 0, 0, 0}, // L5
            {4, 3, 3, 0, 0, 0, 0, 0, 0}, // L6
            {4, 3, 3, 1, 0, 0, 0, 0, 0}, // L7
            {4, 3, 3, 2, 0, 0, 0, 0, 0}, // L8
            {4, 3, 3, 3, 1, 0, 0, 0, 0}, // L9
            {4, 3, 3, 3, 2, 0, 0, 0, 0}, // L10
            {4, 3, 3, 3, 2, 1, 0, 0, 0}, // L11
            {4, 3, 3, 3, 2, 1, 0, 0, 0}, // L12
            {4, 3, 3, 3, 2, 1, 1, 0, 0}, // L13
            {4, 3, 3, 3, 2, 1, 1, 0, 0}, // L14
            {4, 3, 3, 3, 2, 1, 1, 1, 0}, // L15
            {4, 3, 3, 3, 2, 1, 1, 1, 0}, // L16
            {4, 3, 3, 3, 2, 1, 1, 1, 1}, // L17
            {4, 3, 3, 3, 3, 1, 1, 1, 1}, // L18
            {4, 3, 3, 3, 3, 2, 1, 1, 1}, // L19
            {4, 3, 3, 3, 3, 2, 2, 1, 1}  // L20
    };

    /** Prepared spells by level: Bard, Cleric, Druid and (from level 3) Sorcerer. */
    public static final int[] PREPARED_FULL = {4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 16, 17, 17, 18, 18, 19, 20, 21, 22};
    public static final int[] PREPARED_WIZARD = {4, 5, 6, 7, 9, 10, 11, 12, 14, 15, 16, 16, 17, 18, 19, 21, 22, 23, 24, 25};
    public static final int[] PREPARED_HALF = {2, 3, 4, 5, 6, 6, 7, 7, 9, 9, 10, 10, 11, 11, 12, 12, 14, 14, 15, 15};
    public static final int[] PREPARED_PACT = {2, 3, 4, 5, 6, 7, 8, 9, 10, 10, 11, 11, 12, 12, 13, 13, 14, 14, 15, 15};

    /** Levels that grant an Ability Score Improvement. */
    public static final int[] ASI_LEVELS = {4, 8, 12, 16, 19};

    private Rules5e() {}

    public static int proficiencyBonus(int level) {
        int clamped = Math.max(1, Math.min(20, level));
        return 2 + (clamped - 1) / 4;
    }

    public static int[] fullCasterSlots(int casterLevel) {
        if (casterLevel <= 0) {
            return new int[9];
        }
        int idx = Math.max(0, Math.min(19, casterLevel - 1));
        return FULL_CASTER_SLOTS[idx].clone();
    }

    /** Warlock slots: few, all of the highest level, and back after a Short Rest. */
    public static int[] pactSlots(int level) {
        int[] slots = new int[9];
        slots[Math.min(5, (level + 1) / 2) - 1] = level >= 17 ? 4 : level >= 11 ? 3 : level >= 2 ? 2 : 1;
        return slots;
    }

    /**
     * 5E Cantrip damage dice multiplier by total character level: 1 (L1-4), 2 (L5-10), 3 (L11-16), 4 (L17-20).
     */
    public static int cantripDiceCount(int characterLevel) {
        if (characterLevel >= 17) return 4;
        if (characterLevel >= 11) return 3;
        if (characterLevel >= 5) return 2;
        return 1;
    }

    /**
     * 5E Rogue Sneak Attack d6 count: ceil(rogueLevel / 2).
     */
    public static int sneakAttackDice(int rogueLevel) {
        if (rogueLevel <= 0) return 0;
        return (rogueLevel + 1) / 2;
    }

    /**
     * 5E Fixed HP progression: L1 = hitDie + CON + bonusPerLevel;
     * each additional level = (hitDie / 2 + 1) + CON + bonusPerLevel (minimum +1 HP per level).
     */
    public static int calculateMaxHp(int hitDie, int level, int conMod, int bonusHpPerLevel) {
        int lvl = Math.max(1, level);
        int l1 = Math.max(1, hitDie + conMod + bonusHpPerLevel);
        if (lvl == 1) return l1;
        int perLevel = Math.max(1, (hitDie / 2 + 1) + conMod + bonusHpPerLevel);
        return l1 + (lvl - 1) * perLevel;
    }

    /** What is left of an attack after each point of Armor Class took off a fixed amount, at most this share of the hit. */
    public static double afterArmorClass(double damage, int armorClass, double perPoint, double mostPercent) {
        return damage - Math.min(Math.max(0, armorClass) * perPoint, damage * mostPercent / 100);
    }

    /** What others roll against a spell read from a scroll. */
    public static int scrollDc(int spellLevel) {
        return spellLevel <= 2 ? 13 : spellLevel <= 4 ? 15 : spellLevel <= 6 ? 17 : spellLevel <= 8 ? 18 : 19;
    }

    /**
     * 5E Spell Save DC: 8 + Proficiency Bonus + Spellcasting Ability Modifier.
     */
    public static int spellSaveDc(int level, int spellcastingMod) {
        return 8 + proficiencyBonus(level) + spellcastingMod;
    }

    /**
     * 5E Concentration Saving Throw DC: max(10, floor(damage / 2)).
     */
    public static int concentrationDc(float damageTaken) {
        return Math.max(10, (int) Math.floor(damageTaken / 2.0));
    }

    /**
     * 2024 Exhaustion speed penalty: -5 ft per level (default speed 30 ft).
     */
    public static double exhaustionSpeedMultiplier(int baseSpeedFt, int exhaustionLevel) {
        int clamped = Math.max(0, Math.min(6, exhaustionLevel));
        if (clamped >= 6) return 0.0;
        int effectiveFt = Math.max(5, baseSpeedFt - (clamped * 5));
        return (double) effectiveFt / Math.max(5, baseSpeedFt);
    }

    /** However many hit points a monster has, a save stays a gamble. */
    private static final int BEST_AUTOMATIC = 7;

    /** A guess at the saving throw bonus of a monster nobody described. Doubling health or damage is worth one point. Minds can't be read from attributes. */
    public static int automaticSave(Ability a, double health, double damage, double steadiness, double speed) {
        return switch (a) {
            case CON -> clamp((int) Math.round(log2(health / 10)), -1, BEST_AUTOMATIC);
            case STR -> clamp((int) Math.round(log2(damage / 2) + steadiness * 3), -2, BEST_AUTOMATIC);
            case DEX -> clamp((int) Math.round((speed - 0.25) * 20), -2, 4);
            case INT, WIS, CHA -> 0;
        };
    }

    private static double log2(double x) {
        return Math.log(Math.max(0.25, x)) / Math.log(2);
    }

    private static int clamp(int n, int least, int most) {
        return Math.max(least, Math.min(most, n));
    }
}
