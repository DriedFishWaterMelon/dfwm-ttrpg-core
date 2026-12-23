package com.dfwm.ttrpg.data;

import java.util.Locale;

/** Eldritch Invocations: the small powers a warlock picks. */
public enum Invocation {
    ARMOR_OF_SHADOWS(1, "Armor of Shadows", "Cast Mage Armor as often as you like.", "mage_armor"),
    ELDRITCH_MIND(1, "Eldritch Mind", "Damage breaks your Concentration less often: the save has advantage.", null),
    PACT_OF_THE_BLADE(1, "Pact of the Blade", "Your melee weapon hits use Charisma.", null),
    PACT_OF_THE_CHAIN(1, "Pact of the Chain", "Cast Find Familiar as often as you like.", "find_familiar"),
    PACT_OF_THE_TOME(1, "Pact of the Tome", "Three more cantrips from any class.", null),
    AGONIZING_BLAST(2, "Agonizing Blast", "Each Eldritch Blast beam adds your Charisma to its damage.", null),
    DEVILS_SIGHT(2, "Devil's Sight", "You see in the dark, and darkness and blindness don't stay on you.", null),
    ELDRITCH_SPEAR(2, "Eldritch Spear", "Eldritch Blast reaches twice as far.", null),
    FIENDISH_VIGOR(2, "Fiendish Vigor", "Cast False Life as often as you like.", "false_life"),
    LESSONS_OF_THE_FIRST_ONES(2, "Lessons of the First Ones", "One more origin feat.", null),
    OTHERWORLDLY_LEAP(2, "Otherworldly Leap", "Cast Jump as often as you like.", "jump"),
    REPELLING_BLAST(2, "Repelling Blast", "Eldritch Blast throws the target back.", null),
    ASCENDANT_STEP(5, "Ascendant Step", "Cast Levitate as often as you like.", "levitate"),
    ELDRITCH_SMITE(5, "Eldritch Smite", "Sneak while you strike to spend a spell slot: 1d8 force damage more, plus 1d8 per slot level, and the target falls. Needs Pact of the Blade.", null),
    GIFT_OF_THE_DEPTHS(5, "Gift of the Depths", "Breathe under water and swim faster.", null),
    ONE_WITH_SHADOWS(5, "One with Shadows", "Sneak in the dark to turn invisible.", null),
    THIRSTING_BLADE(5, "Thirsting Blade", "Attack 35% faster with a melee weapon. Needs Pact of the Blade.", null),
    LIFEDRINKER(9, "Lifedrinker", "Melee hits deal 1d6 more, once every {once}, and heal you a little. Needs Pact of the Blade.", null),
    DEVOURING_BLADE(12, "Devouring Blade", "Attack 75% faster instead of 35%. Needs Thirsting Blade.", null),
    WITCH_SIGHT(15, "Witch Sight", "Monsters nearby glow, even invisible ones.", null);

    public final int level;
    public final String displayName;
    public final String description;
    /** The spell it lets you cast freely, or null. */
    public final String spell;

    Invocation(int level, String displayName, String description, String spell) {
        this.level = level;
        this.displayName = displayName;
        this.description = description;
        this.spell = spell == null ? null : "dfwm_ttrpg:" + spell;
    }

    public boolean needsBlade() {
        return this == THIRSTING_BLADE || this == LIFEDRINKER || this == ELDRITCH_SMITE || this == DEVOURING_BLADE;
    }

    public boolean needsBlast() {
        return this == AGONIZING_BLAST || this == ELDRITCH_SPEAR || this == REPELLING_BLAST;
    }

    public String icon() {
        return this == PACT_OF_THE_CHAIN ? "find_familiar" : name().toLowerCase(Locale.ROOT);
    }
}
