package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Rules5e;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;

/** Everything with a limited number of uses. A Long Rest refills all of them. */
public final class Pool {
    /** Everything comes back on a Short Rest. */
    public static final int ALL = 1000;
    /** Everything too, but only with Font of Inspiration. */
    private static final int FONT = -1;

    private static final Map<String, Pool> BUILT_IN = new LinkedHashMap<>();
    private static volatile Map<String, Pool> added = Map.of();

    public static final Pool SECOND_WIND = builtIn("SECOND_WIND", 1, b -> b.has("second_wind") ? b.level >= 10 ? 4 : b.level >= 4 ? 3 : 2 : 0);
    public static final Pool ACTION_SURGE = builtIn("ACTION_SURGE", ALL, b -> b.has("action_surge") ? b.level >= 17 ? 2 : 1 : 0);
    public static final Pool INDOMITABLE = builtIn("INDOMITABLE", 0, b -> b.has("indomitable") ? b.level >= 17 ? 3 : b.level >= 13 ? 2 : 1 : 0);
    public static final Pool CHANNEL_DIVINITY = builtIn("CHANNEL_DIVINITY", 1, b -> b.has("channel_divinity") ? b.level >= 18 ? 4 : b.level >= 6 ? 3 : 2 : b.has("divine_sense") ? b.level >= 11 ? 3 : 2 : 0);
    public static final Pool DIVINE_INTERVENTION = builtIn("DIVINE_INTERVENTION", 0, b -> b.has("divine_intervention") ? 1 : 0);
    public static final Pool ARCANE_RECOVERY = builtIn("ARCANE_RECOVERY", 0, b -> b.has("arcane_recovery") ? 1 : 0);
    public static final Pool OVERCHANNEL = builtIn("OVERCHANNEL", 0, b -> b.has("overchannel") ? 1 : 0);
    public static final Pool RAGE = builtIn("RAGE", 1, b -> b.has("rage") ? b.level >= 17 ? 6 : b.level >= 12 ? 5 : b.level >= 6 ? 4 : b.level >= 3 ? 3 : 2 : 0);
    public static final Pool RELENTLESS_RAGE = builtIn("RELENTLESS_RAGE", ALL, b -> b.has("relentless_rage") ? 3 : 0);
    /** Refills all rages once. */
    public static final Pool PERSISTENT_RAGE = builtIn("PERSISTENT_RAGE", 0, b -> b.has("persistent_rage") ? 1 : 0);
    public static final Pool INTIMIDATING_PRESENCE = builtIn("INTIMIDATING_PRESENCE", 0, b -> b.has("intimidating_presence") ? 1 : 0);
    public static final Pool BARDIC_INSPIRATION = builtIn("BARDIC_INSPIRATION", FONT, b -> b.has("bardic_inspiration") ? Math.max(1, b.mod(Ability.CHA)) : 0);
    public static final Pool WILD_SHAPE = builtIn("WILD_SHAPE", 1, b -> b.has("wild_shape") ? b.level >= 17 ? 4 : b.level >= 6 ? 3 : 2 : 0);
    public static final Pool NATURAL_RECOVERY = builtIn("NATURAL_RECOVERY", 0, b -> b.has("natural_recovery") ? 1 : 0);
    public static final Pool FOCUS = builtIn("FOCUS", ALL, b -> b.has("monks_focus") ? b.level : 0);
    public static final Pool UNCANNY_METABOLISM = builtIn("UNCANNY_METABOLISM", 0, b -> b.has("uncanny_metabolism") ? 1 : 0);
    public static final Pool WHOLENESS_OF_BODY = builtIn("WHOLENESS_OF_BODY", 0, b -> b.has("wholeness_of_body") ? Math.max(1, b.mod(Ability.WIS)) : 0);
    public static final Pool LAY_ON_HANDS = builtIn("LAY_ON_HANDS", 0, b -> b.has("lay_on_hands") ? b.level * 5 : 0);
    public static final Pool HOLY_NIMBUS = builtIn("HOLY_NIMBUS", 0, b -> b.has("holy_nimbus") ? 1 : 0);
    /** Free castings of Hunter's Mark. */
    public static final Pool FAVORED_ENEMY = builtIn("FAVORED_ENEMY", 0, b -> b.has("favored_enemy") ? 2 + (b.level >= 17 ? 4 : b.level >= 13 ? 3 : b.level >= 9 ? 2 : b.level >= 5 ? 1 : 0) : 0);
    public static final Pool TIRELESS = builtIn("TIRELESS", 0, b -> b.has("tireless") ? Math.max(1, b.mod(Ability.WIS)) : 0);
    public static final Pool NATURES_VEIL = builtIn("NATURES_VEIL", 0, b -> b.has("natures_veil") ? Math.max(1, b.mod(Ability.WIS)) : 0);
    public static final Pool STROKE_OF_LUCK = builtIn("STROKE_OF_LUCK", ALL, b -> b.has("stroke_of_luck") ? 1 : 0);
    public static final Pool SORCERY_POINTS = builtIn("SORCERY_POINTS", 0, b -> b.has("font_of_magic") ? b.level : 0);
    public static final Pool SORCEROUS_RESTORATION = builtIn("SORCEROUS_RESTORATION", 0, b -> b.has("sorcerous_restoration") ? 1 : 0);
    public static final Pool INNATE_SORCERY = builtIn("INNATE_SORCERY", 0, b -> b.has("innate_sorcery") ? 2 : 0);
    public static final Pool DRAGON_WINGS = builtIn("DRAGON_WINGS", 0, b -> b.has("dragon_wings") ? 1 : 0);
    public static final Pool MAGICAL_CUNNING = builtIn("MAGICAL_CUNNING", 0, b -> b.has("magical_cunning") ? 1 : 0);
    public static final Pool DARK_ONES_LUCK = builtIn("DARK_ONES_LUCK", 0, b -> b.has("dark_ones_luck") ? Math.max(1, b.mod(Ability.CHA)) : 0);
    public static final Pool HURL_THROUGH_HELL = builtIn("HURL_THROUGH_HELL", 0, b -> b.has("hurl_through_hell") ? 1 : 0);
    public static final Pool BREATH_WEAPON = ofSpecies("BREATH_WEAPON", 0, b -> b.ancestry() != null ? Rules5e.proficiencyBonus(b.level) : 0);
    public static final Pool DRACONIC_FLIGHT = ofSpecies("DRACONIC_FLIGHT", 0, b -> b.ancestry() != null && b.level >= 5 ? 1 : 0);
    public static final Pool STONECUNNING = ofSpecies("STONECUNNING", 0, b -> b.species.has("stonecunning") ? Rules5e.proficiencyBonus(b.level) : 0);
    public static final Pool ADRENALINE_RUSH = ofSpecies("ADRENALINE_RUSH", ALL, b -> b.species.has("adrenaline_rush") ? Rules5e.proficiencyBonus(b.level) : 0);
    public static final Pool RELENTLESS_ENDURANCE = ofSpecies("RELENTLESS_ENDURANCE", 0, b -> b.species.has("relentless_endurance") ? 1 : 0);
    public static final Pool LARGE_FORM = ofSpecies("LARGE_FORM", 0, b -> b.species.has("large_form") && b.level >= 5 ? 1 : 0);
    public static final Pool GIANT_GIFT = ofSpecies("GIANT_GIFT", 0, b -> b.picks("species.giant").isEmpty() ? 0 : Rules5e.proficiencyBonus(b.level));
    /** The Boon of Fate. */
    public static final Pool FATE = ofFeat("FATE", 1, b -> b.chose("class.boon", "FATE") ? 1 : 0);

    private final String name;
    private final int shortRest;
    private final Recovers kind;
    private final ToIntFunction<CharacterBuild> max;

    /** @param shortRest how many uses a Short Rest brings back */
    public Pool(Recovers kind, String name, int shortRest, ToIntFunction<CharacterBuild> max) {
        this.kind = kind;
        this.name = name;
        this.shortRest = shortRest;
        this.max = max;
    }

    private static Pool builtIn(String name, int shortRest, ToIntFunction<CharacterBuild> max) {
        return keep(new Pool(Recovers.CLASS_FEATURES, name, shortRest, max));
    }

    private static Pool ofSpecies(String name, int shortRest, ToIntFunction<CharacterBuild> max) {
        return keep(new Pool(Recovers.SPECIES_TRAITS, name, shortRest, max));
    }

    private static Pool ofFeat(String name, int shortRest, ToIntFunction<CharacterBuild> max) {
        return keep(new Pool(Recovers.FEATS, name, shortRest, max));
    }

    private static Pool keep(Pool p) {
        BUILT_IN.put(p.name, p);
        return p;
    }

    /** Whether a class, a feat or a species brings it. */
    public Recovers kind() {
        return kind;
    }

    public String name() {
        return name;
    }

    /** What files call it. */
    public String feature() {
        return name.toLowerCase(Locale.ROOT);
    }

    /** Replaces everything addons added. */
    static void setAdded(Map<String, Pool> pools) {
        added = Map.copyOf(pools);
    }

    public static Collection<Pool> values() {
        List<Pool> out = new ArrayList<>(BUILT_IN.values());
        out.addAll(added.values());
        return out;
    }

    public int max(CharacterBuild b) {
        return b.species == null || b.clazz == null ? 0 : Tuning.uses(feature(), max.applyAsInt(b));
    }

    public String displayName() {
        if (this == FATE) return "Boon of Fate";
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Uses that come back on a Short Rest. */
    public int shortRestGain(CharacterBuild b) {
        int gain = Tuning.shortRest(feature(), shortRest);
        if (gain != FONT) return gain;
        if (!b.has("font_of_inspiration")) return 0;
        return ALL;
    }
}
