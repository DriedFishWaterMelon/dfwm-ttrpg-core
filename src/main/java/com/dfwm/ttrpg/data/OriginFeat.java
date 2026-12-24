package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.rules.Ability;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Feats. Origin feats are granted by backgrounds, some species and a warlock's invocation; five are ours, files can add more.
 * The other kinds only come from files.
 */
public final class OriginFeat {
    private static final Map<String, OriginFeat> OURS = new LinkedHashMap<>();

    public static final OriginFeat ALERT = ours("ALERT", "Alert", "Your first strike on an unhurt creature deals extra damage equal to your Proficiency Bonus plus half your level.");
    public static final OriginFeat MAGIC_INITIATE_CLERIC = ours("MAGIC_INITIATE_CLERIC", "Magic Initiate (Cleric)", "Learn two cleric cantrips and one level 1 cleric spell you choose, with one free cast per long rest.");
    public static final OriginFeat MAGIC_INITIATE_WIZARD = ours("MAGIC_INITIATE_WIZARD", "Magic Initiate (Wizard)", "Learn two wizard cantrips and one level 1 wizard spell you choose, with one free cast per long rest.");
    public static final OriginFeat SAVAGE_ATTACKER = ours("SAVAGE_ATTACKER", "Savage Attacker", "Once every {once} a weapon hit deals 1d6 more.");
    public static final OriginFeat SKILLED = ours("SKILLED", "Skilled", "Gain proficiency in 3 additional skills of your choice.");

    public enum Kind {
        ORIGIN,
        /** In place of an ability bonus. */
        GENERAL,
        FIGHTING_STYLE,
        EPIC_BOON
    }

    /**
     * Who can take it.
     *
     * @param scores one of these abilities must be 13 or more; empty for no such rule
     * @param armor  training in at least this
     */
    record Needs(List<Ability> scores, boolean magic, CharacterClass.Armor armor, boolean shields) {
        static final Needs NOTHING = new Needs(List.of(), false, CharacterClass.Armor.NONE, false);

        boolean met(CharacterBuild b) {
            return (scores.isEmpty() || scores.stream().anyMatch(a -> b.score(a) >= 13)) && (!magic || b.castsSpells())
                    && b.armor().ordinal() >= armor.ordinal() && (!shields || b.usesShields());
        }
    }

    private final String name;
    private final Feature feature;
    private final Kind kind;
    private final List<Ability> abilities;
    private final Needs needs;

    /** @param name what a character's picks are saved as: ALERT for ours, example:night_eyes for others */
    private OriginFeat(String name, Feature feature) {
        this(name, feature, Kind.ORIGIN, List.of(), Needs.NOTHING);
    }

    /** @param abilities which of them a general feat or epic boon can raise by 1 */
    OriginFeat(String name, Feature feature, Kind kind, List<Ability> abilities, Needs needs) {
        this.name = name;
        this.feature = feature;
        this.kind = kind;
        this.abilities = abilities;
        this.needs = needs;
    }

    private static OriginFeat ours(String name, String displayName, String description) {
        String id = name.toLowerCase(Locale.ROOT);
        OriginFeat f = new OriginFeat(name, new Feature(1, displayName, Recovers.FEATS.mark(description), id));
        OURS.put(name, f);
        return f;
    }

    static boolean isOurs(String shortId) {
        return OURS.containsKey(shortId.toUpperCase(Locale.ROOT));
    }

    /** Origin feats: ours first, then those from files. */
    public static List<OriginFeat> values() {
        List<OriginFeat> out = new ArrayList<>(OURS.values());
        out.addAll(ofKind(Kind.ORIGIN));
        return out;
    }

    /** Those from files. */
    static List<OriginFeat> ofKind(Kind kind) {
        return Content.feats().values().stream().filter(f -> f.kind == kind).toList();
    }

    List<Ability> abilities() {
        return abilities;
    }

    boolean fits(CharacterBuild b) {
        return needs.met(b);
    }

    Choice.Option option() {
        return new Choice.Option(name, getDisplayName(), getDescription(), getIcon());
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
