package com.dfwm.ttrpg.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Origin feats, granted by backgrounds, some species and a warlock's invocation. Five are ours, files can add more. */
public final class OriginFeat {
    private static final Map<String, OriginFeat> OURS = new LinkedHashMap<>();

    public static final OriginFeat ALERT = ours("ALERT", "Alert", "Your first strike on an unhurt creature deals extra damage equal to your Proficiency Bonus plus half your level.");
    public static final OriginFeat MAGIC_INITIATE_CLERIC = ours("MAGIC_INITIATE_CLERIC", "Magic Initiate (Cleric)", "Learn two cleric cantrips and one level 1 cleric spell you choose, with one free cast per long rest.");
    public static final OriginFeat MAGIC_INITIATE_WIZARD = ours("MAGIC_INITIATE_WIZARD", "Magic Initiate (Wizard)", "Learn two wizard cantrips and one level 1 wizard spell you choose, with one free cast per long rest.");
    public static final OriginFeat SAVAGE_ATTACKER = ours("SAVAGE_ATTACKER", "Savage Attacker", "Once every {once} a weapon hit deals 1d6 more.");
    public static final OriginFeat SKILLED = ours("SKILLED", "Skilled", "Gain proficiency in 3 additional skills of your choice.");

    private final String name;
    private final Feature feature;

    /** @param name what a character's picks are saved as: ALERT for ours, example:night_eyes for others */
    OriginFeat(String name, Feature feature) {
        this.name = name;
        this.feature = feature;
    }

    private static OriginFeat ours(String name, String displayName, String description) {
        String id = name.toLowerCase(Locale.ROOT);
        OriginFeat f = new OriginFeat(name, new Feature(1, displayName, description, id));
        OURS.put(name, f);
        return f;
    }

    static boolean isOurs(String shortId) {
        return OURS.containsKey(shortId.toUpperCase(Locale.ROOT));
    }

    /** Ours first, then those from files. */
    public static List<OriginFeat> values() {
        List<OriginFeat> out = new ArrayList<>(OURS.values());
        out.addAll(Content.feats().values());
        return out;
    }

    /** Null when no file brings it any more. */
    public static OriginFeat of(String name) {
        OriginFeat f = OURS.get(name);
        return f != null ? f : Content.feats().get(name);
    }

    public String name() {
        return name;
    }

    /** What it does through files. Our own feats are handled in code. */
    Feature feature() {
        return feature;
    }

    /** Picture shown beside the name in menus. */
    public String getIcon() {
        return feature.icon();
    }

    public String getDisplayName() {
        return feature.name();
    }

    public String getDescription() {
        return feature.description();
    }
}
