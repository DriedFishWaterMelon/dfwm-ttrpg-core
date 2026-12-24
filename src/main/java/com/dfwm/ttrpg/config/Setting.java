package com.dfwm.ttrpg.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One line of the settings window: a rule of the world, or something a player likes. */
public interface Setting<T> {
    /** As in the file, such as fightSeconds. */
    String name();

    String section();

    /** What it does, for players. */
    String about();

    T get();

    /** What it is when nobody changed it. */
    T usual();

    /** The lowest and highest number, or null for everything else. */
    Range range();

    record Range(double min, double max) {}

    /** Everything it can be, or empty for a number. */
    default List<Object> options() {
        if (usual() instanceof Boolean) return List.of(true, false);
        return usual() instanceof Enum<?> e ? new ArrayList<>(List.of(e.getDeclaringClass().getEnumConstants())) : List.of();
    }

    /** Reads what was typed or sent. Null when this can't be its value. */
    default Object read(String text) {
        for (Object o : options()) if (o.toString().equalsIgnoreCase(text)) return o;
        if (range() == null) return null;
        try {
            double number = Double.parseDouble(text);
            if (!(number >= range().min && number <= range().max)) return null; // not a number fails this too
            if (usual() instanceof Double) return number;
            return number == Math.rint(number) ? (Object) (int) number : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "Fight seconds" for fightSeconds, "Middle right" for MIDDLE_RIGHT. */
    static String words(String name) {
        String s = name.equals(name.toUpperCase(Locale.ROOT)) ? name.toLowerCase(Locale.ROOT).replace('_', ' ') : name.replaceAll("([A-Z])", " $1").toLowerCase(Locale.ROOT);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static String shown(Object value) {
        return value instanceof Boolean on ? on ? "On" : "Off" : value instanceof Enum<?> e ? words(e.name()) : String.valueOf(value);
    }
}
