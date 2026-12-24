package com.dfwm.ttrpg.fx;

import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.spell.SpellDef;

import java.util.Arrays;
import java.util.Locale;

/**
 * The kinds of magic. The colour tells which one it is, from the darkest shadow to the hottest light.
 * fx_art.py reads the colours from here, so run it after changing them.
 */
public enum Look {
    FIRE("5A1E1E A8321E E8601E FF9A2E FFD45C FFF6C8", 1),
    FROST("2C6CB8 4CA4EC 7CCCFF B0E6FF E0F6FF FFFFFF", 0.5f),
    LIGHTNING("123C9C 1E6CF0 4CA4FF 94D0FF D8F0FF FFFFFF", 1),
    ACID("3A4A0C 6E8A10 A8C41C D4E83C F0F87C FFFFD0", 0.8f),
    POISON("12380E 1E6A18 34A024 5CD034 9CF05C E0FFB0", 1),
    HOLY("8C5A10 D89A20 FFC62E FFE066 FFF4B0 FFFFFF", 0.4f),
    /** Death: a cold, sick green. */
    NECROTIC("08140E 10301E 1E5A3C 3C9468 84D4A0 DCFFE4", 1.7f),
    FORCE("4A0C14 94121C DC2630 FF5A50 FFA494 FFF0E8", 1),
    /** Charms and whatever else works on the mind. */
    PSYCHIC("6C1C50 AC2C74 E0509C F884BC FFBCD8 FFECF4", 0.8f),
    NATURE("1E4426 2E6C34 4C9A3E 7CC452 B0E07C E4F8BC", 0.5f),
    THUNDER("2E1450 55249A 8040D0 AC70F0 D8B4FF FFFFFF", 1),
    STONE("3A3634 5C5652 827A74 A69E96 C8C2BA E8E4DE", 1),
    SHADOW("03050E 08102A 10204E 1E3C86 3C6CC4 9CC4F4", 2),
    HEAL("1E6448 2C9464 48C484 80E4A8 BCF8CC F0FFF4", 0),
    WIND("6C8CA0 90B0C0 B0CCD8 CCE2EA E4F2F6 FFFFFF", 0.3f),
    /** Magic from beyond the stars. */
    ELDRITCH("06030C 140A26 2A1248 4A1F78 7A3CB4 B890E8", 2),
    /** Magic that is none of the others: tricks, knowledge, travel. */
    ARCANE("0E3C48 146C7C 1CA4B0 4CD4D4 A0F4EC F0FFFF", 0.7f);

    private final int[] tones;
    /** How much black smoke it leaves behind, 1 is usual. */
    public final float smoke;

    Look(String tones, float smoke) {
        this.tones = Arrays.stream(tones.split(" ")).mapToInt(t -> Integer.parseInt(t, 16)).toArray();
        this.smoke = smoke;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @param tone from 0, the darkest, to 5 */
    public int tone(double tone) {
        return tones[Math.max(0, Math.min(5, (int) Math.round(tone)))];
    }

    public String castSound() {
        return "cast_" + id();
    }

    public String hitSound() {
        return "hit_" + id();
    }

    /** By the name files use, such as "holy". Arcane when there is none by that name. */
    public static Look byId(String id) {
        for (Look l : values()) if (l.id().equals(id)) return l;
        return ARCANE;
    }

    public static Look of(DamageType type) {
        return switch (type) {
            case FIRE -> FIRE;
            case COLD -> FROST;
            case LIGHTNING -> LIGHTNING;
            case ACID -> ACID;
            case POISON -> POISON;
            case RADIANT -> HOLY;
            case NECROTIC -> NECROTIC;
            case FORCE -> FORCE;
            case PSYCHIC -> PSYCHIC;
            case THUNDER -> THUNDER;
            case BLUDGEONING -> STONE;
            case PIERCING, SLASHING -> NATURE;
        };
    }

    public static Look of(SpellDef spell) {
        if (spell.look() != null) return spell.look();
        return switch (spell.shortId()) {
            case "wind_wall", "gust_of_wind", "feather_fall", "fog_cloud", "tsunami", "jump", "longstrider", "expeditious_retreat", "haste", "fly", "levitate", "telekinesis", "reverse_gravity" -> WIND;
            case "entangle", "web", "barkskin", "goodberry", "druidcraft", "plant_growth", "animal_friendship", "conjure_animals", "giant_insect",
                    "polymorph", "speak_with_animals", "shillelagh" -> NATURE;
            case "darkness", "invisibility", "greater_invisibility", "blindness", "pass_without_trace", "mislead" -> SHADOW;
            case "eldritch_blast", "hex", "black_tentacles", "fear", "eyebite", "bestow_curse", "bane", "maze", "phantasmal_killer", "weird", "antipathy", "imprisonment" -> ELDRITCH;
            case "ray_of_enfeeblement", "animate_dead", "create_undead", "false_life", "clone" -> NECROTIC;
            case "sleet_storm" -> FROST;
            // What protects is as golden as what is holy
            case "shield", "mage_armor", "globe_of_invulnerability", "antimagic_field", "resilient_sphere", "tiny_hut", "magic_circle", "alarm", "dispel_evil_and_good", "counterspell", "dispel_magic",
                    "protection_from_energy", "protection_from_poison", "antilife_shell", "freedom_of_movement" -> HOLY;
            case "bless", "aid", "sanctuary", "shield_of_faith", "protection_from_evil", "beacon_of_hope", "death_ward", "divine_favor", "holy_aura", "light", "daylight", "faerie_fire",
                    "heroism", "guidance", "resistance", "conjure_celestial", "aura_of_life", "remove_curse", "warding_bond", "word_of_recall", "divine_word", "true_seeing", "banishment",
                    "command", "calm_emotions", "find_steed", "heroes_feast", "create_food" -> HOLY;
            case "lesser_restoration", "greater_restoration", "revivify", "regenerate", "spare_the_dying" -> HEAL;
            case "stoneskin", "flesh_to_stone", "wall_of_stone", "grease", "earthquake", "mending" -> STONE;
            case "conjure_elemental", "fire_shield", "heat_metal", "flame_strike" -> FIRE;
            case "sleep", "charm_person", "charm_monster", "suggestion", "hold_person", "hold_monster", "hypnotic_pattern", "color_spray", "confusion", "slow", "dominate_person",
                    "dominate_monster", "irresistible_dance", "hideous_laughter", "minor_illusion", "blur", "mirror_image", "power_word_stun", "mind_blank", "foresight" -> PSYCHIC;
            case "stinking_cloud" -> POISON;
            case "prismatic_spray", "prismatic_wall" -> ARCANE;
            case "control_weather" -> LIGHTNING;
            default -> spell.shape() == SpellDef.Shape.HEAL || spell.shape() == SpellDef.Shape.HEAL_AREA ? HEAL : spell.type() == null ? ARCANE : of(spell.type());
        };
    }
}
