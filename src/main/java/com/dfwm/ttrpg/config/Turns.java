package com.dfwm.ttrpg.config;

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

    /** Fills in {turn}, {burst}, {once} and {again} in a description, and says how things return where there are no rests. */
    public static String words(String text) {
        if (text.contains(" Rest") || text.contains(" rest")) text = withoutRests(text);
        if (text.indexOf('{') < 0) return text;
        text = text.replace("{spellbook}", TtrpgConfig.WIZARDS_LEARN_SPELLS.get() ? "It starts with 6 spells and gains 2 with every level. Scrolls can add more. You prepare your spells from it." : "You prepare your spells from all wizard spells there are.");
        return text.replace("{turn}", seconds(effect())).replace("{burst}", seconds(burst())).replace("{once}", seconds(once())).replace("{again}", seconds(again()));
    }

    private static String withoutRests(String text) {
        if (TtrpgConfig.RESTS.get()) return text;
        String every = "every " + TtrpgConfig.MINUTES_WITHOUT_RESTS.get() + " minutes";
        return text.replaceAll("A (Short|Long) Rest (restores|brings) them( back)?", "They return " + every)
                .replaceAll("a (Short|Long) Rest (restores|brings) them( back)?", "they return " + every)
                .replaceAll("Take a (Short|Long) Rest|Rest to regain (it|them)", "It returns " + every)
                .replaceAll("(per|each|on a|with a) ((Short|Long) Rest|rest)", every);
    }

    private static String seconds(int ticks) {
        return ticks == 20 ? "second" : ticks % 20 == 0 ? ticks / 20 + " seconds" : ticks / 20.0 + " seconds";
    }
}
