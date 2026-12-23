package com.dfwm.ttrpg.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.ToIntFunction;

/**
 * A number the way files write it: parts joined with +, such as "2d6+wis+3".
 * A part is a number, dice, "level", "half_level", "proficiency" or the three letters of an ability.
 */
public record Amount(List<Part> parts) {
    private static final Random RNG = new Random();

    /** @param word the ability or other value to look up, or empty for dice and plain numbers */
    public record Part(int count, int sides, String word) {}

    public static Amount parse(String text) {
        List<Part> parts = new ArrayList<>();
        for (String raw : text.toLowerCase(Locale.ROOT).replace(" ", "").split("\\+")) {
            if (raw.matches("\\d+d\\d+")) {
                String[] d = raw.split("d");
                parts.add(new Part(Integer.parseInt(d[0]), Integer.parseInt(d[1]), ""));
            } else if (raw.matches("-?\\d+")) parts.add(new Part(Integer.parseInt(raw), 1, ""));
            else if (raw.matches("level|half_level|proficiency|str|dex|con|int|wis|cha")) parts.add(new Part(1, 1, raw));
            else throw new IllegalArgumentException("'" + text + "' is not an amount. Write it like 2d6+wis+3.");
        }
        return new Amount(List.copyOf(parts));
    }

    /** @param values gives the character's own numbers, by word */
    public int roll(ToIntFunction<String> values) {
        int total = 0;
        for (Part p : parts) {
            if (!p.word.isEmpty()) total += values.applyAsInt(p.word);
            else if (p.sides == 1) total += p.count;
            else for (int i = 0; i < p.count; i++) total += 1 + RNG.nextInt(p.sides);
        }
        return total;
    }

    /** For things that must not change from one look to the next, such as uses per day. Dice count as their average. */
    public int steady(ToIntFunction<String> values) {
        double total = 0;
        for (Part p : parts) total += p.word.isEmpty() ? p.count * (p.sides + 1) / 2.0 : values.applyAsInt(p.word);
        return (int) total;
    }
}
