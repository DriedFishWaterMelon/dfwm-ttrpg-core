package com.dfwm.ttrpg.config;

import java.util.regex.Pattern;

/** The turn of 6 seconds, translated to a game that never stops. All in ticks. */
public final class Turns {
    private Turns() {}

    /** How long something lasts that lasts one turn. */
    public static int effect() {
        return 20 * TtrpgConfig.TURN_EFFECT_SECONDS.get();
    }

    /** How long a burst of speed lasts. */
    public static int burst() {
        return effect() / 2;
    }

    /** Between two uses of what works once per turn. */
    public static int once() {
        return 20 * TtrpgConfig.ONCE_PER_TURN_SECONDS.get();
    }

    /** Between two uses of what costs a whole action each time, such as repeating a spell. */
    public static int action() {
        return Math.max(once(), Math.min(40, 2 * once()));
    }

    /** Before a power without limited uses is ready again. */
    public static int again() {
        return 20 * TtrpgConfig.READY_AGAIN_SECONDS.get();
    }

    /** Fills in {turn}, {burst}, {once} and {again} in a description, and says how things return. Unless the text is marked, it is about a class feature. */
    public static String words(String text) {
        return words(text, Recovers.CLASS_FEATURES);
    }

    public static String words(String text, Recovers kind) {
        if (text.indexOf('{') >= 0) for (Recovers other : Recovers.values()) {
            if (!text.contains(other.marker())) continue;
            text = text.replace(other.marker(), "");
            kind = other;
        }
        if (REST.matcher(text).find()) text = returning(text, kind);
        if (text.indexOf('{') < 0) return text;
        text = text.replace("{spellbook}", TtrpgConfig.WIZARDS_LEARN_SPELLS.get() ? "It starts with 6 spells and gains 2 with every level. Scrolls can add more. You prepare your spells from it." : "You prepare your spells from all wizard spells there are.");
        return text.replace("{turn}", seconds(effect())).replace("{burst}", seconds(burst())).replace("{once}", seconds(once())).replace("{again}", seconds(again()));
    }

    private static final Pattern REST = Pattern.compile("\\brest", Pattern.CASE_INSENSITIVE);

    private static String returning(String text, Recovers kind) {
        if (kind.onLongRest()) return text;
        String gone = kind.onShortRest() ? "Long" : "(?:Short|Long)";
        String how = kind.allAtOnce() ? "every " + TtrpgConfig.ALL_AT_ONCE_MINUTES.get() + " minutes" : "one by one";
        String single = kind.allAtOnce() ? how : "by itself";
        text = text.replaceAll("A " + gone + " Rest (restores|brings) them( back)?", "They return " + how)
                .replaceAll("a " + gone + " Rest (restores|brings) them( back)?", "they return " + how)
                .replaceAll("Take a " + gone + " Rest", "They return " + how)
                .replaceAll("After each " + gone + " Rest", kind.allAtOnce() ? "Every " + TtrpgConfig.ALL_AT_ONCE_MINUTES.get() + " minutes" : "After each cooldown")
                .replaceAll("Rest to regain (it|them)", "It returns " + single);
        String rest = " (?i:" + gone + " Rest|rest)\\b";
        if (!kind.allAtOnce()) return text.replaceAll("(per|[Ee]ach|on a|with a)" + rest, "$1 cooldown");
        return text.replaceAll("Each" + rest, "E" + how.substring(1)).replaceAll("(per|each|on a|with a)" + rest, how);
    }

    private static String seconds(int ticks) {
        return ticks == 20 ? "second" : ticks % 20 == 0 ? ticks / 20 + " seconds" : ticks / 20.0 + " seconds";
    }
}
