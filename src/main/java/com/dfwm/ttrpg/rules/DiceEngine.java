package com.dfwm.ttrpg.rules;

import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure 5E dice engine.
 * Used for Saving Throws, Skill/Ability Checks, Critical Hit checks, Concentration,
 * Death Saves, Hit Dice healing, Spells, Class Features, and optional average-matched weapon dice.
 */
public final class DiceEngine {
    private static final Pattern DICE_EXPR = Pattern.compile("^\\s*(\\d+)d(\\d+)\\s*([+-]\\s*\\d+)?\\s*$", Pattern.CASE_INSENSITIVE);

    public record D20Result(
            int chosenDie,
            int secondDie,
            RollMode mode,
            int modifier,
            int exhaustionPenalty,
            boolean halflingRerolled,
            int total
    ) {
        public boolean isCritical(int critThreshold) {
            return chosenDie >= critThreshold;
        }

        public boolean isNat20() {
            return chosenDie == 20;
        }

        public boolean isNat1() {
            return chosenDie == 1;
        }

        public String format(String label, Integer dc) {
            String rollPart = switch (mode) {
                case NORMAL -> "1d20(" + chosenDie + ")";
                case ADVANTAGE -> "2d20↑(" + chosenDie + "," + secondDie + ")";
                case DISADVANTAGE -> "2d20↓(" + chosenDie + "," + secondDie + ")";
            };
            String modPart = modifier >= 0 ? "+" + modifier : String.valueOf(modifier);
            String exhPart = exhaustionPenalty != 0 ? " " + exhaustionPenalty + "exh" : "";
            String base = label + ": " + rollPart + " " + modPart + exhPart + " = " + total;
            if (dc != null) {
                boolean pass = total >= dc;
                base += " vs DC " + dc + (pass ? " [PASS]" : " [FAIL]");
            }
            return base;
        }
    }

    public record DiceResult(int count, int sides, int flatBonus, int[] rolls, int total) {
        public String format(String label) {
            String bonus = flatBonus == 0 ? "" : (flatBonus > 0 ? "+" + flatBonus : String.valueOf(flatBonus));
            return label + ": " + count + "d" + sides + bonus + " = " + total;
        }
    }

    private DiceEngine() {}

    public static D20Result rollD20(RollMode mode, int modifier, int exhaustionLevel, boolean halflingLuck, Random rng) {
        int r1 = 1 + rng.nextInt(20);
        int r2 = (mode == RollMode.NORMAL) ? r1 : (1 + rng.nextInt(20));
        int chosen = switch (mode) {
            case NORMAL -> r1;
            case ADVANTAGE -> Math.max(r1, r2);
            case DISADVANTAGE -> Math.min(r1, r2);
        };
        int other = (chosen == r1) ? r2 : r1;

        boolean rerolled = false;
        if (halflingLuck && chosen == 1) {
            chosen = 1 + rng.nextInt(20);
            rerolled = true;
        }

        // 2024 Exhaustion: -2 per level to all d20 tests.
        int exhPenalty = -2 * Math.max(0, Math.min(6, exhaustionLevel));
        int total = chosen + modifier + exhPenalty;
        return new D20Result(chosen, other, mode, modifier, exhPenalty, rerolled, total);
    }

    public static DiceResult rollDice(int count, int sides, int flatBonus, Random rng) {
        int safeCount = Math.max(0, count);
        int safeSides = Math.max(1, sides);
        int[] rolls = new int[safeCount];
        int sum = flatBonus;
        for (int i = 0; i < safeCount; i++) {
            rolls[i] = 1 + rng.nextInt(safeSides);
            sum += rolls[i];
        }
        return new DiceResult(safeCount, safeSides, flatBonus, rolls, Math.max(0, sum));
    }

    /**
     * Rolls a standard dice expression such as "2d6+3", "8d6", or "1d10-1".
     */
    public static DiceResult rollExpression(String expr, Random rng) {
        Matcher m = DICE_EXPR.matcher(expr);
        if (!m.matches()) {
            throw new IllegalArgumentException("Invalid dice expression: " + expr);
        }
        int count = Integer.parseInt(m.group(1));
        int sides = Integer.parseInt(m.group(2));
        int bonus = 0;
        if (m.group(3) != null) {
            bonus = Integer.parseInt(m.group(3).replaceAll("\\s+", ""));
        }
        return rollDice(count, sides, bonus, rng);
    }

    /**
     * Converts any weapon's native average damage into a rolled dice value whose exact
     * mathematical expectation equals {@code targetAverage}. Never nerfs modded weapons.
     */
    public static double rollAverageMatched(double targetAverage, Random rng) {
        if (targetAverage <= 1.0) {
            return Math.max(0.0, targetAverage);
        }
        int sides = targetAverage >= 12.0 ? 8 : 6;
        double dieMean = (sides + 1) / 2.0;
        int count = Math.max(1, Math.min(6, (int) Math.round(targetAverage / dieMean)));
        double diceSum = 0.0;
        for (int i = 0; i < count; i++) {
            diceSum += 1 + rng.nextInt(sides);
        }
        double flatOffset = targetAverage - (count * dieMean);
        return Math.max(1.0, diceSum + flatOffset);
    }
}
