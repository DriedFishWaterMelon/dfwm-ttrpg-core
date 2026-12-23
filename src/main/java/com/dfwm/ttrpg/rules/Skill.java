package com.dfwm.ttrpg.rules;

import java.util.Locale;

public enum Skill {
    ACROBATICS("acrobatics", "Acrobatics", Ability.DEX, "Keep your balance, tumble and land well."),
    ANIMAL_HANDLING("animal_handling", "Animal Handling", Ability.WIS, "Calm, train and read animals."),
    ARCANA("arcana", "Arcana", Ability.INT, "Know about spells, magic items and other planes."),
    ATHLETICS("athletics", "Athletics", Ability.STR, "Climb, swim, jump and grapple."),
    DECEPTION("deception", "Deception", Ability.CHA, "Lie and mislead."),
    HISTORY("history", "History", Ability.INT, "Recall past events, kingdoms and wars."),
    INSIGHT("insight", "Insight", Ability.WIS, "Tell what someone really wants."),
    INTIMIDATION("intimidation", "Intimidation", Ability.CHA, "Frighten others into doing what you want."),
    INVESTIGATION("investigation", "Investigation", Ability.INT, "Find clues and work out what they mean."),
    MEDICINE("medicine", "Medicine", Ability.WIS, "Recognise wounds and illness."),
    NATURE("nature", "Nature", Ability.INT, "Know plants, animals and weather."),
    PERCEPTION("perception", "Perception", Ability.WIS, "Notice hidden things and sneaking creatures."),
    PERFORMANCE("performance", "Performance", Ability.CHA, "Entertain a crowd."),
    PERSUASION("persuasion", "Persuasion", Ability.CHA, "Convince people honestly."),
    RELIGION("religion", "Religion", Ability.INT, "Know gods, rites and undead."),
    SLEIGHT_OF_HAND("sleight_of_hand", "Sleight of Hand", Ability.DEX, "Pick pockets and palm small things."),
    STEALTH("stealth", "Stealth", Ability.DEX, "Move without being noticed."),
    SURVIVAL("survival", "Survival", Ability.WIS, "Track, forage and find your way.");

    private final String icon;
    private final String displayName;
    private final Ability ability;
    private final String description;

    Skill(String icon, String displayName, Ability ability, String description) {
        this.icon = icon;
        this.displayName = displayName;
        this.ability = ability;
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    /** Picture shown beside the name in menus. */
    public String getIcon() {
        return icon;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Ability getAbility() {
        return ability;
    }

    public String getId() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Skill fromId(String id) {
        if (id == null) {
            throw new IllegalArgumentException("Skill id cannot be null");
        }
        String norm = id.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        return Skill.valueOf(norm);
    }
}
