package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


/** Everything on the feature wheel: who has it, from which level, and what it costs. PowerEngine uses it. */
public final class Power {
    /** In the order they appear on the wheel. Addon powers come after ours. */
    private static final Map<String, Power> BUILT_IN = new LinkedHashMap<>();
    private static volatile Map<String, Power> added = Map.of();


    public static final Power SECOND_WIND = builtIn("SECOND_WIND", "second_wind", 1, Pool.SECOND_WIND, 1, "Second Wind", "Heal 1d10 + your level.");
    public static final Power ACTION_SURGE = builtIn("ACTION_SURGE", "action_surge", 2, Pool.ACTION_SURGE, 1, "Action Surge", "Attack 50% faster for {turn}.");
    public static final Power DASH = builtIn("DASH", "cunning_action", 2, null, 0, "Dash", "A burst of speed for {burst}. Ready every {again}, together with Hide.");
    public static final Power HIDE = builtIn("HIDE", "cunning_action", 2, null, 0, "Hide", "Slip out of sight. Enemies lose you if your Stealth roll succeeds. Ready every {again}, together with Dash.");
    public static final Power STEADY_AIM = builtIn("STEADY_AIM", "steady_aim", 3, null, 0, "Steady Aim", "Slow down a moment: your weapon hits have advantage for {burst}. Ready every {again}.");
    public static final Power STROKE_OF_LUCK = builtIn("STROKE_OF_LUCK", "stroke_of_luck", 20, Pool.STROKE_OF_LUCK, 1, "Stroke of Luck", "Your next weapon hit is a critical hit.");
    public static final Power DIVINE_SPARK_HEAL = builtIn("DIVINE_SPARK_HEAL", "channel_divinity", 2, Pool.CHANNEL_DIVINITY, 1, "Spark: Heal", "Heal the ally you look at, or yourself. Sneak to pick yourself.");
    public static final Power DIVINE_SPARK_HARM = builtIn("DIVINE_SPARK_HARM", "channel_divinity", 2, Pool.CHANNEL_DIVINITY, 1, "Spark: Harm", "Radiant damage to the foe you look at.");
    public static final Power TURN_UNDEAD = builtIn("TURN_UNDEAD", "channel_divinity", 2, Pool.CHANNEL_DIVINITY, 1, "Turn Undead", "Nearby undead flee from you for 10 seconds.");
    public static final Power PRESERVE_LIFE = builtIn("PRESERVE_LIFE", "preserve_life", 3, Pool.CHANNEL_DIVINITY, 1, "Preserve Life", "Share 5 healing per level among badly hurt allies nearby and yourself.");
    public static final Power DIVINE_INTERVENTION = builtIn("DIVINE_INTERVENTION", "divine_intervention", 10, Pool.DIVINE_INTERVENTION, 1, "Divine Intervention", "Your next spell of level 5 or lower costs no slot. Any level from level 20.");
    public static final Power ARCANE_RECOVERY = builtIn("ARCANE_RECOVERY", "arcane_recovery", 1, Pool.ARCANE_RECOVERY, 1, "Arcane Recovery", "Regain some spell slots, out of combat.");
    public static final Power OVERCHANNEL = builtIn("OVERCHANNEL", "overchannel", 14, Pool.OVERCHANNEL, 1, "Overchannel", "Your next damaging spell of level 5 or lower deals its highest damage.");
    public static final Power RAGE = builtIn("RAGE", "rage", 1, Pool.RAGE, 1, "Rage", "For a minute: take half damage from attacks and hit harder. You can't cast spells.");
    public static final Power RECKLESS_ATTACK = builtIn("RECKLESS_ATTACK", "reckless_attack", 2, null, 0, "Reckless Attack", "For {turn} your melee hits have advantage, but so do attacks on you.");
    public static final Power INTIMIDATING_PRESENCE = builtIn("INTIMIDATING_PRESENCE", "intimidating_presence", 14, Pool.INTIMIDATING_PRESENCE, 1, "Intimidating Presence", "Enemies nearby run from you for 10 seconds, unless they resist.");
    public static final Power BARDIC_INSPIRATION = builtIn("BARDIC_INSPIRATION", "bardic_inspiration", 1, Pool.BARDIC_INSPIRATION, 1, "Bardic Inspiration", "The ally you look at, or you, adds a die to the next weapon hit or failed save. Sneak to pick yourself.");
    public static final Power CUTTING_WORDS = builtIn("CUTTING_WORDS", "cutting_words", 3, Pool.BARDIC_INSPIRATION, 1, "Cutting Words", "The foe you look at takes psychic damage and hits weaker for 6 seconds.");
    public static final Power WOLF_SHAPE = builtIn("WOLF_SHAPE", "wild_shape", 2, Pool.WILD_SHAPE, 1, "Wild Shape: Wolf", "Become a wolf for 5 minutes: fast, with a biting attack. Use it again to turn back.");
    public static final Power BEAR_SHAPE = builtIn("BEAR_SHAPE", "wild_shape", 2, Pool.WILD_SHAPE, 1, "Wild Shape: Bear", "Become a bear for 5 minutes: extra hit points and heavy claws. Use it again to turn back.");
    public static final Power HAWK_SHAPE = builtIn("HAWK_SHAPE", "wild_shape", 8, Pool.WILD_SHAPE, 1, "Wild Shape: Bird", "Become a bird for 5 minutes and fly. Use it again to turn back.");
    public static final Power LANDS_AID = builtIn("LANDS_AID", "lands_aid", 3, Pool.WILD_SHAPE, 1, "Land's Aid", "Flowers and thorns where you look: enemies take necrotic damage, and you and allies there heal.");
    public static final Power NATURAL_RECOVERY = builtIn("NATURAL_RECOVERY", "natural_recovery", 6, Pool.NATURAL_RECOVERY, 1, "Natural Recovery", "Regain some spell slots, out of combat.");
    public static final Power NATURES_SANCTUARY = builtIn("NATURES_SANCTUARY", "natures_sanctuary", 14, Pool.WILD_SHAPE, 1, "Nature's Sanctuary", "Spirit trees shield you and allies nearby for a minute: +2 AC.");
    public static final Power FLURRY_OF_BLOWS = builtIn("FLURRY_OF_BLOWS", "monks_focus", 2, Pool.FOCUS, 1, "Flurry of Blows", "For {turn} each blow of your bare hands deals your martial arts die once more.");
    public static final Power PATIENT_DEFENSE = builtIn("PATIENT_DEFENSE", "monks_focus", 2, Pool.FOCUS, 1, "Patient Defense", "For {turn} you dodge: attacks on you have disadvantage.");
    public static final Power STEP_OF_THE_WIND = builtIn("STEP_OF_THE_WIND", "monks_focus", 2, Pool.FOCUS, 1, "Step of the Wind", "For {turn} you run and jump much farther.");
    public static final Power STUNNING_STRIKE = builtIn("STUNNING_STRIKE", "stunning_strike", 5, Pool.FOCUS, 1, "Stunning Strike", "Your next melee hit stuns the target. Bosses and targets that resist are slowed.");
    public static final Power WHOLENESS_OF_BODY = builtIn("WHOLENESS_OF_BODY", "wholeness_of_body", 6, Pool.WHOLENESS_OF_BODY, 1, "Wholeness of Body", "Heal your martial arts die + Wisdom.");
    public static final Power QUIVERING_PALM = builtIn("QUIVERING_PALM", "quivering_palm", 17, Pool.FOCUS, 4, "Quivering Palm", "Your next bare-handed hit deals 10d12 force damage, or half if resisted. Ready every {turn}.");
    public static final Power SUPERIOR_DEFENSE = builtIn("SUPERIOR_DEFENSE", "superior_defense", 18, Pool.FOCUS, 3, "Superior Defense", "For a minute you take half damage from everything.");
    public static final Power LAY_ON_HANDS = builtIn("LAY_ON_HANDS", "lay_on_hands", 1, Pool.LAY_ON_HANDS, 1, "Lay On Hands", "Heal the ally you look at, or yourself, as far as your pool of healing goes. Also cures poison. Sneak to pick yourself.");
    public static final Power DIVINE_SENSE = builtIn("DIVINE_SENSE", "divine_sense", 3, Pool.CHANNEL_DIVINITY, 1, "Divine Sense", "For 10 minutes, undead and fiends nearby glow through walls.");
    public static final Power SACRED_WEAPON = builtIn("SACRED_WEAPON", "sacred_weapon", 3, Pool.CHANNEL_DIVINITY, 1, "Sacred Weapon", "For 10 minutes, once every {once} a weapon hit adds your Charisma + Proficiency Bonus as radiant damage.");
    public static final Power ABJURE_FOES = builtIn("ABJURE_FOES", "abjure_foes", 9, Pool.CHANNEL_DIVINITY, 1, "Abjure Foes", "Enemies nearby run in fear for 10 seconds, unless they resist.");
    public static final Power HOLY_NIMBUS = builtIn("HOLY_NIMBUS", "holy_nimbus", 20, Pool.HOLY_NIMBUS, 1, "Holy Nimbus", "For 10 minutes enemies near you burn in holy light.");
    public static final Power TIRELESS = builtIn("TIRELESS", "tireless", 10, Pool.TIRELESS, 1, "Tireless", "Gain 1d8 + Wisdom temporary hit points.");
    public static final Power NATURES_VEIL = builtIn("NATURES_VEIL", "natures_veil", 14, Pool.NATURES_VEIL, 1, "Nature's Veil", "Turn invisible for {turn}.");
    public static final Power INNATE_SORCERY = builtIn("INNATE_SORCERY", "innate_sorcery", 1, Pool.INNATE_SORCERY, 1, "Innate Sorcery", "For a minute your spells are harder to resist and your spell damage rolls are better.");
    /** What a spell slot of level 1 to 5 costs in sorcery points, and from which sorcerer level on. */
    private static final int[][] SLOTS = {{2, 2}, {3, 3}, {5, 5}, {6, 7}, {7, 9}};

    static {
        for (int l = 1; l <= SLOTS.length; l++) {
            String name = "CREATE_SLOT_" + l;
            BUILT_IN.put(name, new Power(name, "create_slot", "font_of_magic", SLOTS[l - 1][1], Pool.SORCERY_POINTS, SLOTS[l - 1][0], "Level " + l + " Slot", "Turn " + SLOTS[l - 1][0] + " sorcery points into a spent spell slot of level " + l + ".", "font_of_magic", null));
        }
    }

    public static final Power CREATE_POINTS = builtIn("CREATE_POINTS", "font_of_magic", 2, null, 0, "Slot to Points", "Turn your lowest spell slot into as many sorcery points as its level.");
    public static final Power CAREFUL_SPELL = builtIn("CAREFUL_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Careful Spell", "Your next area spell doesn't touch other players, pets, villagers or golems.");
    public static final Power DISTANT_SPELL = builtIn("DISTANT_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Distant Spell", "Your next spell reaches twice as far.");
    public static final Power EMPOWERED_SPELL = builtIn("EMPOWERED_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Empowered Spell", "Your next spell rolls its damage twice and uses the better roll.");
    public static final Power EXTENDED_SPELL = builtIn("EXTENDED_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Extended Spell", "Your next spell lasts twice as long.");
    public static final Power HEIGHTENED_SPELL = builtIn("HEIGHTENED_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 2, "Heightened Spell", "Enemies resist your next spell with disadvantage.");
    public static final Power QUICKENED_SPELL = builtIn("QUICKENED_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 2, "Quickened Spell", "Your next spell needs no waiting time before or after it. Ready every {turn}.");
    public static final Power SUBTLE_SPELL = builtIn("SUBTLE_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Subtle Spell", "Your next spell needs no focus, and doesn't give you away when you are hidden.");
    public static final Power TRANSMUTED_SPELL = builtIn("TRANSMUTED_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Transmuted Spell", "Your next acid, cold, fire, lightning, poison or thunder spell takes whichever of these forms the target can't shrug off.");
    public static final Power TWINNED_SPELL = builtIn("TWINNED_SPELL", "metamagic", 2, Pool.SORCERY_POINTS, 1, "Twinned Spell", "Your next single-target spell also hits a second target nearby.");
    public static final Power DRAGON_WINGS = builtIn("DRAGON_WINGS", "dragon_wings", 14, Pool.DRAGON_WINGS, 1, "Dragon Wings", "Fly for an hour.");
    public static final Power MAGICAL_CUNNING = builtIn("MAGICAL_CUNNING", "magical_cunning", 2, Pool.MAGICAL_CUNNING, 1, "Magical Cunning", "Regain half your spell slots, out of combat. All of them from level 20.");
    public static final Power HURL_THROUGH_HELL = builtIn("HURL_THROUGH_HELL", "hurl_through_hell", 14, Pool.HURL_THROUGH_HELL, 1, "Hurl Through Hell", "The foe you look at vanishes for 3 seconds and takes 8d10 psychic damage, unless it resists.");
    public static final Power BREATH_WEAPON = builtIn("BREATH_WEAPON", null, 1, Pool.BREATH_WEAPON, 1, "Breath Weapon", "Breathe a cone of your dragon's element.");
    public static final Power DRACONIC_FLIGHT = builtIn("DRACONIC_FLIGHT", null, 5, Pool.DRACONIC_FLIGHT, 1, "Draconic Flight", "Grow wings and fly for 10 minutes.");
    public static final Power STONECUNNING = builtIn("STONECUNNING", null, 1, Pool.STONECUNNING, 1, "Stonecunning", "Stand on stone: for 10 minutes you feel every creature nearby, even through walls.");
    public static final Power ADRENALINE_RUSH = builtIn("ADRENALINE_RUSH", null, 1, Pool.ADRENALINE_RUSH, 1, "Adrenaline Rush", "A burst of speed, and temporary hit points equal to your proficiency bonus.");
    public static final Power CLOUDS_JAUNT = builtIn("CLOUDS_JAUNT", null, 1, Pool.GIANT_GIFT, 1, "Cloud's Jaunt", "Teleport up to 9 blocks to where you look.");
    public static final Power LARGE_FORM = builtIn("LARGE_FORM", null, 5, Pool.LARGE_FORM, 1, "Large Form", "For 10 minutes you are larger: faster, steadier and stronger.");
    public static final Power BLINK_STEPS = builtIn("BLINK_STEPS", null, 19, null, 0, "Blink Steps", "Teleport up to 9 blocks to where you look. Ready every {again}.");

    /** Features that share one slice of the wheel, which opens a wheel of its own. */
    public record Group(String id, String name, String icon, String description) {}

    private static final List<Group> GROUPS = List.of(
            new Group("font_of_magic", "Font of Magic", "font_of_magic", "Trade sorcery points and spell slots."),
            new Group("metamagic", "Metamagic", "metamagic", "Bend your next spell."),
            new Group("channel_divinity", "Channel Divinity", "channel_divinity", "Call on holy power."),
            new Group("wild_shape", "Wild Shape", "wild_shape", "Call on wild magic."));

    private final String name;
    private final String icon;
    /** The group an addon wrote down, or empty. */
    private final String group;
    /** The feature that brings it, or null when something else decides. */
    public final String feature;
    public final int level;
    /** What pays for it, or null when it only has a cooldown. */
    public final Pool pool;
    public final int cost;
    public final String displayName;
    public final String description;
    /** What an addon's power turns on and off, or null. */
    private final String switchOf;
    /** What an addon's power does, or null for ours. */
    public final Act act;

    /** What using a power does. Returns what to tell the player; throw {@link Refused} to call it off for free. */
    public interface Act {
        String use(ServerPlayer player, CharacterSheet sheet);
    }

    /** Thrown when a power can't be used right now. Nothing is spent. */
    public static final class Refused extends RuntimeException {
        public Refused(String why) {
            super(why, null, false, false);
        }
    }

    public Power(String name, String icon, String feature, int level, Pool pool, int cost, String displayName, String description, String group, Act act) {
        this(name, icon, feature, level, pool, cost, displayName, description, group, null, act);
    }

    Power(String name, String icon, String feature, int level, Pool pool, int cost, String displayName, String description, String group, String switchOf, Act act) {
        this.switchOf = switchOf;
        this.name = name;
        this.icon = icon;
        this.group = group;
        this.feature = feature;
        this.level = level;
        this.pool = pool;
        this.cost = cost;
        this.displayName = displayName;
        this.description = description;
        this.act = act;
    }

    static {
        BUILT_IN.put("WILD_COMPANION", new Power("WILD_COMPANION", "find_familiar", "wild_shape", 2, Pool.WILD_SHAPE, 1, "Wild Companion", "Call a spirit cat, as with Find Familiar, for one use of Wild Shape.", "", null));
        BUILT_IN.put("GIFT_SWITCH", new Power("GIFT_SWITCH", "goliath", null, 1, null, 0, "Giant's Gift", "Keep the gift of your giant ancestor for later, or let it work by itself again.", "", null));
        BUILT_IN.put("DARKVISION", new Power("DARKVISION", "darkvision", null, 1, null, 0, "Darkvision", "See in the dark, in black and white. Use it again to stop.", "", null));
        BUILT_IN.put("TRICK_SWITCH", new Power("TRICK_SWITCH", "cunning_strike", "cunning_strike", 5, null, 0, "Cunning Strike", "Stop paying for tricks with Sneak Attack dice, or start again.", "", null));
    }

    private static Power builtIn(String name, String feature, int level, Pool pool, int cost, String displayName, String description) {
        Power p = new Power(name, name.toLowerCase(Locale.ROOT), feature, level, pool, cost, displayName, description, "", null);
        BUILT_IN.put(name, p);
        return p;
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }

    static boolean builtIn(String name) {
        return BUILT_IN.containsKey(name);
    }

    /** Replaces everything addons added. */
    static void setAdded(Map<String, Power> powers) {
        added = Map.copyOf(powers);
    }

    public static Collection<Power> values() {
        List<Power> out = new ArrayList<>(BUILT_IN.values());
        out.addAll(added.values());
        return out;
    }

    /** Null when there is no such power. */
    public static Power get(String name) {
        Power p = BUILT_IN.get(name);
        return p != null ? p : added.get(name);
    }

    public String icon() {
        return icon;
    }

    /** Null when it stands on the wheel by itself. What spends Channel Divinity or Wild Shape belongs together, also from addons. */
    public Group group() {
        String id = !group.isEmpty() ? group : isMetamagic() ? "metamagic" : "font_of_magic".equals(feature) ? "font_of_magic" : pool == Pool.CHANNEL_DIVINITY ? "channel_divinity" : pool == Pool.WILD_SHAPE ? "wild_shape" : "";
        if (id.isEmpty()) return null;
        for (Group g : GROUPS) if (g.id.equals(id)) return g;
        return new Group(id, id, icon, "");
    }

    /** What this turns on and off, or null when it isn't a switch. */
    public String switches() {
        return switch (name) {
            case "GIFT_SWITCH" -> "giant_gift";
            case "TRICK_SWITCH" -> "cunning_strike";
            case "DARKVISION" -> "darkvision";
            default -> switchOf;
        };
    }

    /** Sorcerers choose which of these they know. */
    public boolean isMetamagic() {
        return "metamagic".equals(feature);
    }

    public boolean isKnownTo(CharacterBuild b) {
        if (!BUILT_IN.containsKey(name)) return b.perks().stream().anyMatch(p -> p.powers().contains(this));
        if (b.level < level || Tuning.isOff(icon())) return false;
        switch (name) {
            case "BREATH_WEAPON", "DRACONIC_FLIGHT" -> {
                return b.ancestry() != null;
            }
            case "STONECUNNING", "ADRENALINE_RUSH", "LARGE_FORM" -> {
                return b.species.has(icon());
            }
            case "CLOUDS_JAUNT" -> {
                return b.chose("species.giant", "CLOUD");
            }
            case "GIFT_SWITCH" -> {
                return !b.picks("species.giant").isEmpty() && !b.chose("species.giant", "CLOUD");
            }
            case "DARKVISION" -> {
                return b.seesInDark();
            }
            case "BLINK_STEPS" -> {
                return b.chose("class.boon", "TRAVEL");
            }
            default -> {}
        }
        return b.has(feature) && (!isMetamagic() || b.picks("class.metamagic").contains(name()));
    }

    /** What pays when the power's own uses are gone. @param slot the lowest spell slot that works, or 0 */
    public record Instead(Pool pool, int cost, int slot) {}

    /** Null when nothing can. */
    public Instead instead(CharacterBuild b) {
        return switch (name) {
            case "RAGE" -> b.has("persistent_rage") ? new Instead(Pool.PERSISTENT_RAGE, 1, 0) : null;
            case "INTIMIDATING_PRESENCE" -> new Instead(Pool.RAGE, 1, 0);
            case "INNATE_SORCERY" -> b.has("sorcery_incarnate") ? new Instead(Pool.SORCERY_POINTS, 2, 0) : null;
            case "DRAGON_WINGS" -> new Instead(Pool.SORCERY_POINTS, 3, 0);
            case "HURL_THROUGH_HELL" -> new Instead(null, 0, 1);
            case "HOLY_NIMBUS" -> new Instead(null, 0, 5);
            case "BARDIC_INSPIRATION", "CUTTING_WORDS" -> b.has("font_of_inspiration") ? new Instead(null, 0, 1) : null;
            case "WOLF_SHAPE", "BEAR_SHAPE", "HAWK_SHAPE" -> b.has("wild_resurgence") ? new Instead(null, 0, 1) : null;
            default -> null;
        };
    }

    public static List<Power> of(CharacterBuild b) {
        List<Power> out = new ArrayList<>(BUILT_IN.values().stream().filter(p -> p.isKnownTo(b)).toList());
        for (Perk perk : b.perks()) out.addAll(perk.powers());
        return out;
    }
}
