package com.dfwm.ttrpg.fx;

import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.spell.SpellDef;

import java.util.Locale;

/** The kinds of magic: each has its own rendered pictures and sounds. */
public enum Look {
    FIRE, FROST, LIGHTNING, ACID, POISON, HOLY, NECROTIC, FORCE, PSYCHIC, NATURE, THUNDER, STONE, SHADOW, HEAL, WIND;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** By the name files use, such as "holy". Force when there is none by that name. */
    public static Look byId(String id) {
        for (Look l : values()) if (l.id().equals(id)) return l;
        return FORCE;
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
        return switch (spell.icon()) {
            case "wind_wall", "gust_of_wind", "feather_fall", "jump", "longstrider", "expeditious_retreat", "haste", "fly", "levitate", "telekinesis", "reverse_gravity" -> WIND;
            case "entangle", "web", "barkskin", "goodberry", "druidcraft", "plant_growth", "pass_without_trace", "animal_friendship", "conjure_animals", "giant_insect",
                    "polymorph", "speak_with_animals", "shillelagh", "protection_from_poison" -> NATURE;
            case "darkness", "invisibility", "greater_invisibility", "blindness", "fear", "ray_of_enfeeblement", "bestow_curse", "hex", "bane", "animate_dead", "eyebite",
                    "fog_cloud", "sleet_storm", "maze" -> spell.icon().equals("sleet_storm") ? FROST : SHADOW;
            case "bless", "aid", "sanctuary", "shield_of_faith", "protection_from_evil", "beacon_of_hope", "death_ward", "divine_favor", "holy_aura", "light", "daylight", "faerie_fire",
                    "heroism", "guidance", "resistance", "conjure_celestial", "aura_of_life", "remove_curse", "warding_bond", "word_of_recall", "divine_word", "true_seeing", "banishment",
                    "command", "calm_emotions", "find_steed", "heroes_feast", "create_food" -> HOLY;
            case "lesser_restoration", "greater_restoration", "revivify", "regenerate", "spare_the_dying", "false_life", "wish" -> HEAL;
            case "stoneskin", "flesh_to_stone", "wall_of_stone", "grease", "earthquake", "mending" -> STONE;
            case "conjure_elemental", "fire_shield", "protection_from_energy", "heat_metal" -> FIRE;
            case "sleep", "charm_person", "charm_monster", "suggestion", "hold_person", "hold_monster", "hypnotic_pattern", "color_spray", "confusion", "slow", "dominate_person",
                    "dominate_monster", "irresistible_dance", "hideous_laughter", "minor_illusion", "blur", "mirror_image", "power_word_stun", "mind_blank", "foresight" -> PSYCHIC;
            case "stinking_cloud" -> POISON;
            case "disintegrate" -> ACID;
            case "control_weather" -> LIGHTNING;
            default -> spell.shape() == SpellDef.Shape.HEAL || spell.shape() == SpellDef.Shape.HEAL_AREA ? HEAL : spell.type() == null ? FORCE : of(spell.type());
        };
    }
}
