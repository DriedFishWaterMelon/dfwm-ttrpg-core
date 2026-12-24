package com.dfwm.ttrpg.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.GsonHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The numbers of single features, from data/(anything)/ttrpg/numbers. One file can hold many features, each by the name
 * that addons use for it. A field that no file sets stays as the rules and the settings have it.
 */
public final class Tuning {
    public static final String KIND = "numbers";

    /** Null where no file says anything. */
    private record Entry(Boolean off, Double seconds, Double waiting, Integer moreUses, Integer shortRest, Double strength, Integer returnSeconds) {
        static final Entry NONE = new Entry(null, null, null, null, null, null, null);

        Entry over(Entry old) {
            return new Entry(off != null ? off : old.off, seconds != null ? seconds : old.seconds, waiting != null ? waiting : old.waiting, moreUses != null ? moreUses : old.moreUses,
                    shortRest != null ? shortRest : old.shortRest, strength != null ? strength : old.strength, returnSeconds != null ? returnSeconds : old.returnSeconds);
        }
    }

    private static volatile Map<String, Entry> entries = Map.of();

    private Tuning() {}

    /** @return what is wrong with the files */
    public static List<String> load(Map<String, Map<String, String>> files) {
        List<String> problems = new ArrayList<>();
        Map<String, Entry> out = new HashMap<>();
        files.getOrDefault(KIND, Map.of()).forEach((id, text) -> {
            try {
                JsonObject o = GsonHelper.convertToJsonObject(JsonParser.parseString(text), "the file");
                Map<String, Entry> read = new HashMap<>();
                for (String feature : o.keySet()) read.put(feature, entry(GsonHelper.getAsJsonObject(o, feature)));
                read.forEach((feature, e) -> out.merge(feature, e, (old, now) -> now.over(old)));
            } catch (RuntimeException e) {
                problems.add("Skipped data/" + id.substring(0, id.indexOf(':')) + "/ttrpg/" + KIND + "/" + id.substring(id.indexOf(':') + 1) + ".json: " + e.getMessage());
            }
        });
        entries = Map.copyOf(out);
        return problems;
    }

    private static Entry entry(JsonObject o) {
        return new Entry(o.has("off") ? (Boolean) GsonHelper.getAsBoolean(o, "off") : null, decimal(o, "seconds", 72000), decimal(o, "wait_seconds", 72000), o.has("more_uses") ? (Integer) Json.number(o, "more_uses", 0, -100, 100) : null,
                o.has("uses_per_short_rest") ? (Integer) Json.number(o, "uses_per_short_rest", 0, 0, 1000) : null, decimal(o, "strength", 100),
                o.has("return_seconds") ? (Integer) Json.number(o, "return_seconds", 0, 1, 72000) : null);
    }

    private static Double decimal(JsonObject o, String field, double max) {
        return o.has(field) ? (Double) Math.max(0, Math.min(max, GsonHelper.getAsDouble(o, field))) : null;
    }

    private static Entry of(String feature) {
        return entries.getOrDefault(feature, Entry.NONE);
    }

    /** For trying numbers out: puts them on top of what the files say. @return puts everything back */
    public static Runnable tryOut(String json) {
        Map<String, Entry> before = entries;
        Map<String, Entry> out = new HashMap<>(before);
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        for (String feature : o.keySet()) out.merge(feature, entry(GsonHelper.getAsJsonObject(o, feature)), (old, now) -> now.over(old));
        entries = Map.copyOf(out);
        return () -> entries = before;
    }

    /** What a player should know when files changed a feature, to put after its description. Empty when none did. */
    public static String note(String feature) {
        Entry e = of(feature);
        List<String> out = new ArrayList<>();
        if (e.seconds != null) out.add("lasts " + plain(e.seconds) + " seconds");
        if (e.waiting != null) out.add("ready again after " + plain(e.waiting) + " seconds");
        if (e.moreUses != null && e.moreUses != 0) out.add((e.moreUses > 0 ? "+" : "") + e.moreUses + (Math.abs(e.moreUses) == 1 ? " use" : " uses"));
        if (e.strength != null) out.add(Math.round(e.strength * 100) + "% as strong");
        return out.isEmpty() ? "" : " Here: " + String.join(", ", out) + ".";
    }

    private static String plain(double number) {
        return number == Math.rint(number) ? String.valueOf((long) number) : String.valueOf(number);
    }

    /** Nobody has it, whatever their class and level. */
    public static boolean isOff(String feature) {
        return Boolean.TRUE.equals(of(feature).off);
    }

    /** How long it lasts. */
    public static int ticks(String feature, int usual) {
        Double s = of(feature).seconds;
        return s == null ? usual : (int) Math.round(s * 20);
    }

    /** The wait before it works again. */
    public static int wait(String feature, int usual) {
        Double s = of(feature).waiting;
        return s == null ? usual : (int) Math.round(s * 20);
    }

    /** Uses, for those who have any. */
    public static int uses(String feature, int usual) {
        Integer more = of(feature).moreUses;
        return usual <= 0 || more == null ? usual : Math.max(0, usual + more);
    }

    public static int shortRest(String feature, int usual) {
        Integer n = of(feature).shortRest;
        return n == null ? usual : n;
    }

    /** Until one use is back where cooldowns replace rests, or null when the settings decide. */
    public static Integer returnSeconds(String feature) {
        return of(feature).returnSeconds;
    }

    /** What 1.0 of its dice and bonuses is worth. */
    public static double strength(String feature) {
        Double s = of(feature).strength;
        return s == null ? 1 : s;
    }

    public static int scale(String feature, int amount) {
        return (int) Math.round(amount * strength(feature));
    }
}
