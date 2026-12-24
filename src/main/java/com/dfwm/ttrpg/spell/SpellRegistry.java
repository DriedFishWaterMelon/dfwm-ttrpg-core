package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.spell.SpellDef.Shape;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.dfwm.ttrpg.rules.Ability.CHA;
import static com.dfwm.ttrpg.rules.Ability.CON;
import static com.dfwm.ttrpg.rules.Ability.DEX;
import static com.dfwm.ttrpg.rules.Ability.INT;
import static com.dfwm.ttrpg.rules.Ability.STR;
import static com.dfwm.ttrpg.rules.Ability.WIS;
import static com.dfwm.ttrpg.rules.Condition.ASLEEP;
import static com.dfwm.ttrpg.rules.Condition.BANED;
import static com.dfwm.ttrpg.rules.Condition.BANISHED;
import static com.dfwm.ttrpg.rules.Condition.BLINDED;
import static com.dfwm.ttrpg.rules.Condition.CHARMED;
import static com.dfwm.ttrpg.rules.Condition.FRIGHTENED;
import static com.dfwm.ttrpg.rules.Condition.HELD;
import static com.dfwm.ttrpg.rules.Condition.PRONE;
import static com.dfwm.ttrpg.rules.Condition.RESTRAINED;
import static com.dfwm.ttrpg.rules.Condition.REVEALED;
import static com.dfwm.ttrpg.rules.DamageType.ACID;
import static com.dfwm.ttrpg.rules.DamageType.BLUDGEONING;
import static com.dfwm.ttrpg.rules.DamageType.COLD;
import static com.dfwm.ttrpg.rules.DamageType.FIRE;
import static com.dfwm.ttrpg.rules.DamageType.FORCE;
import static com.dfwm.ttrpg.rules.DamageType.LIGHTNING;
import static com.dfwm.ttrpg.rules.DamageType.NECROTIC;
import static com.dfwm.ttrpg.rules.DamageType.PIERCING;
import static com.dfwm.ttrpg.rules.DamageType.POISON;
import static com.dfwm.ttrpg.rules.DamageType.PSYCHIC;
import static com.dfwm.ttrpg.rules.DamageType.RADIANT;
import static com.dfwm.ttrpg.rules.DamageType.THUNDER;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.ALLIES;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.ALLY;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.AURA;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.BOLT;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.BURST;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.CONE;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.HEAL;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.HEAL_AREA;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.LINE;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.NOVA;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.SELF;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.SMITE;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.SUMMON;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.TELEPORT;
import static com.dfwm.ttrpg.spell.SpellDef.Shape.ZONE;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.APPEARS;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.ENDS_ON_RECAST;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.EXPLODES;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.MOVABLE;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.RAY;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.SLOWS;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.SPARES_BYSTANDERS;
import static com.dfwm.ttrpg.spell.SpellDef.Trait.TRAP;

/**
 * The spells, from the free 5E rules (SRD 5.2), adapted to real time. Spells about talking, disguises or planes are left out.
 * Class letters: Bard, Cleric, Druid, Paladin, Ranger, Sorcerer, warlocK, Wizard.
 * What SELF, ALLY, ALLIES, SMITE and SUMMON spells do is in SpellEffects.
 */
public final class SpellRegistry {
    private static final Map<String, SpellDef> OURS = new LinkedHashMap<>();
    /** Ours and those from files. */
    private static volatile Map<String, SpellDef> spells;

    static {
        cantrips();
        level1();
        level2();
        level3();
        level4();
        level5();
        level6();
        level7();
        level8();
        level9();
        spells = Collections.unmodifiableMap(OURS);
    }

    private SpellRegistry() {}

    private static SpellDef put(int level, Shape shape, String id, String name, String classes, String description) {
        SpellDef s = new SpellDef(shape, id, name, level, classes, description);
        if (OURS.put(s.id(), s) != null) throw new IllegalStateException("Two spells named " + id);
        return s;
    }

    private static void cantrips() {
        put(0, BURST, "acid_splash", "Acid Splash", "SW", "A bubble of acid bursts for 1d6 damage. Enemies can dodge it.").range(20).area(2).roll(1, 6, 0, ACID, 0).save(DEX).model("orb");
        put(0, BOLT, "chill_touch", "Chill Touch", "SKW", "A deathly touch at arm's length for 1d10 damage.").range(4).roll(1, 10, 0, NECROTIC, 0);
        put(0, SELF, "dancing_lights", "Dancing Lights", "BSW", "Four lights circle you: see in the dark for a minute.").conc(60);
        put(0, SELF, "druidcraft", "Druidcraft", "D", "Make the plant you look at grow, like bone meal.").range(6);
        put(0, BOLT, "eldritch_blast", "Eldritch Blast", "K", "A crackling beam for 1d10 damage. More beams at levels 5, 11 and 17.").range(32).roll(1, 10, 0, FORCE, 0).is(RAY);
        put(0, SELF, "elementalism", "Elementalism", "DSW", "Light or put out the campfire, candle or fire you look at.").range(9);
        put(0, BOLT, "fire_bolt", "Fire Bolt", "SW", "Throw fire at one target for 1d10 damage.").range(28).roll(1, 10, 0, FIRE, 0).model("fireball");
        put(0, ALLY, "guidance", "Guidance", "CD", "Add 1d4 to ability and skill checks for a minute.").range(6).conc(60);
        put(0, ALLY, "light", "Light", "BCSW", "See clearly in the dark for 5 minutes.").range(4).lasts(300);
        put(0, SELF, "mage_hand", "Mage Hand", "BSKW", "Pull dropped items to you from up to 12 blocks away.").range(12);
        put(0, SELF, "mending", "Mending", "BCDSW", "Repair the item in your hand a little.");
        put(0, BURST, "minor_illusion", "Minor Illusion", "BSKW", "A false sound: enemies who fall for it lose sight of their target.").range(16).area(6).save(INT).cond(BLINDED, 2);
        put(0, BOLT, "poison_spray", "Poison Spray", "DSKW", "Poison mist at close range for 1d12 damage.").range(9).roll(1, 12, 0, POISON, 0).model("orb");
        put(0, SELF, "prestidigitation", "Prestidigitation", "BSKW", "Small tricks: light or put out the campfire, candle or fire you look at.").range(4);
        put(0, BOLT, "produce_flame", "Produce Flame", "D", "Hurl a flame from your palm for 1d8 damage.").range(20).roll(1, 8, 0, FIRE, 0).model("fireball");
        put(0, BOLT, "ray_of_frost", "Ray of Frost", "SW", "An icy beam for 1d8 damage that also slows the target.").range(20).roll(1, 8, 0, COLD, 0).is(RAY);
        put(0, ALLY, "resistance", "Resistance", "CD", "Every hit is 1d4 weaker for a minute.").range(6).conc(60);
        put(0, BOLT, "sacred_flame", "Sacred Flame", "C", "Holy fire for 1d8 damage. The target can dodge it.").range(20).roll(1, 8, 0, RADIANT, 0).save(DEX).is(APPEARS);
        put(0, SELF, "shillelagh", "Shillelagh", "D", "For a minute your weapon hits use your casting ability and deal 1d4 more.").lasts(60).asQuick();
        put(0, BOLT, "shocking_grasp", "Shocking Grasp", "SW", "Lightning at arm's length for 1d8 damage. The target can't strike back for a moment.").range(4).roll(1, 8, 0, LIGHTNING, 0);
        put(0, BOLT, "sorcerous_burst", "Sorcerous Burst", "S", "Wild magic for 1d8 damage. Every 8 rolls another die.").range(28).roll(1, 8, 0, FORCE, 0).model("dart");
        put(0, ALLY, "spare_the_dying", "Spare the Dying", "CD", "Get a fallen ally back on their feet with a little health.").range(6);
        put(0, BOLT, "starry_wisp", "Starry Wisp", "BD", "A mote of starlight for 1d8 damage. The target glows.").range(20).roll(1, 8, 0, RADIANT, 0).model("dart");
        put(0, SELF, "thaumaturgy", "Thaumaturgy", "C", "Your will throws every unlocked wooden door nearby open or shut.").area(9);
        put(0, SMITE, "true_strike", "True Strike", "BSKW", "Your next weapon hit adds your casting ability and 1d6 radiant damage.").lasts(10);
        put(0, BOLT, "vicious_mockery", "Vicious Mockery", "B", "An insult so sharp it deals 1d6 damage and weakens the target.").range(20).roll(1, 6, 0, PSYCHIC, 0).save(WIS).cond(BANED, 4).is(APPEARS);
    }

    private static void level1() {
        put(1, SELF, "alarm", "Alarm", "RW", "For 10 minutes a bell warns you when a monster comes near this spot.").area(8).lasts(600).asRitual();
        put(1, BOLT, "animal_friendship", "Animal Friendship", "BDR", "Tame the animal you look at. One that can't be tamed gets ready to breed.").range(12).save(WIS);
        put(1, BURST, "bane", "Bane", "BCK", "Enemies in the area hit weaker and resist worse.").range(16).area(5).save(CHA).cond(BANED, 60).conc(60).is(SPARES_BYSTANDERS);
        put(1, ALLIES, "bless", "Bless", "CP", "You and allies nearby add 1d4 to saves and, once every {once}, to a weapon hit.").area(8).conc(60);
        put(1, CONE, "burning_hands", "Burning Hands", "SW", "A cone of fire for 3d6 damage.").area(5).roll(3, 6, 0, FIRE, 1).half(DEX);
        put(1, BOLT, "charm_person", "Charm Person", "BDSKW", "The target stops fighting for a minute, until you hurt it.").range(12).save(WIS).cond(CHARMED, 60);
        put(1, BOLT, "chromatic_orb", "Chromatic Orb", "SW", "An orb of raw energy for 3d8 damage.").range(26).roll(3, 8, 0, FORCE, 1).model("orb");
        put(1, CONE, "color_spray", "Color Spray", "BSW", "Dazzling colours blind enemies in front of you.").area(5).save(CON).cond(BLINDED, 6);
        put(1, BOLT, "command", "Command", "BCP", "One word: the target drops to the ground and does nothing for a moment.").range(20).save(WIS).cond(HELD, 4);
        put(1, HEAL, "cure_wounds", "Cure Wounds", "BCDPR", "A touch that heals 2d8 + your casting ability.").range(4).roll(2, 8, 0, RADIANT, 2).mod();
        put(1, SELF, "detect_evil_and_good", "Detect Evil and Good", "CP", "For 10 minutes, undead and fiends nearby glow through walls.").conc(600);
        put(1, SELF, "detect_magic", "Detect Magic", "BCDPRSKW", "Sense magic for 10 minutes: monsters close to you glow through walls.").area(12).conc(600).asRitual();
        put(1, BOLT, "dissonant_whispers", "Dissonant Whispers", "B", "A melody only the target hears: 3d6 damage, and it runs from you.").range(20).roll(3, 6, 0, PSYCHIC, 1).half(WIS).cond(FRIGHTENED, 4).is(APPEARS);
        put(1, SELF, "divine_favor", "Divine Favor", "P", "For a minute, once every {once} a weapon hit deals 1d4 more.").lasts(60).asQuick();
        put(1, SMITE, "divine_smite", "Divine Smite", "P", "Your next weapon hit bursts with light for 2d8 more damage, 3d8 against undead.").roll(2, 8, 0, RADIANT, 1).lasts(10).asQuick();
        put(1, SMITE, "ensnaring_strike", "Ensnaring Strike", "R", "Your next weapon hit wraps the target in vines that hold and hurt it until it breaks free.").roll(1, 6, 0, PIERCING, 1).save(STR).cond(RESTRAINED, 60).conc(60).lingering().asQuick().model("vine");
        put(1, ZONE, "entangle", "Entangle", "DR", "Roots hold enemies in the area.").range(18).area(5).save(STR).cond(RESTRAINED, 4).conc(60).model("vine");
        put(1, SELF, "expeditious_retreat", "Expeditious Retreat", "SKW", "Run much faster for a minute.").conc(60).asQuick();
        put(1, BURST, "faerie_fire", "Faerie Fire", "BD", "Outlines enemies in light: hits on them have advantage.").range(18).area(5).save(DEX).cond(REVEALED, 60).conc(60);
        put(1, SELF, "false_life", "False Life", "SW", "Gain 2d4 + 4 temporary hit points.").roll(2, 4, 4, null, 0);
        put(1, ALLIES, "feather_fall", "Feather Fall", "BSW", "You and allies nearby fall slowly for a minute.").area(10).lasts(60).asQuick();
        put(1, SUMMON, "find_familiar", "Find Familiar", "W", "A spirit cat follows you for an hour. In a fight it helps you: every {again} your next hit has advantage.").lasts(3600).asRitual();
        put(1, ZONE, "fog_cloud", "Fog Cloud", "DRSW", "Thick fog: enemies inside can't see you.").range(24).area(5).cond(BLINDED, 3).conc(60);
        put(1, SELF, "goodberry", "Goodberry", "DR", "Magic berries fill your hunger and heal a little.");
        put(1, ZONE, "grease", "Grease", "SW", "Slippery ground: enemies fall over.").range(14).area(3).save(DEX).cond(PRONE, 3).lasts(30);
        put(1, BOLT, "guiding_bolt", "Guiding Bolt", "C", "A bolt of light for 4d6 damage. The next hits on the target have advantage.").range(28).roll(4, 6, 0, RADIANT, 1).cond(REVEALED, 6);
        put(1, HEAL, "healing_word", "Healing Word", "BCD", "Heal 2d4 + your casting ability from a distance.").range(18).roll(2, 4, 0, RADIANT, 2).mod().asQuick();
        put(1, BOLT, "hellish_rebuke", "Hellish Rebuke", "K", "Flames answer whoever hurt you last, for 2d10 damage.").range(20).roll(2, 10, 0, FIRE, 1).half(DEX).asQuick().model("fireball").is(APPEARS);
        put(1, ALLY, "heroism", "Heroism", "BP", "Gain temporary hit points every 2 seconds, equal to your casting ability.").range(6).conc(60);
        put(1, BOLT, "hex", "Hex", "K", "Your hits and spells deal 1d6 more to the cursed target.").range(26).conc(3600).asQuick();
        put(1, BOLT, "hideous_laughter", "Hideous Laughter", "BKW", "The target falls down laughing and can't act.").range(12).save(WIS).cond(HELD, 8).conc(8);
        put(1, BOLT, "hunters_mark", "Hunter's Mark", "R", "Your weapon hits deal 1d6 more to the marked target.").range(26).conc(3600).asQuick();
        put(1, BURST, "ice_knife", "Ice Knife", "DSW", "A shard of ice bursts for 1d10 + 2d6 damage.").range(20).area(2).roll(3, 7, 0, COLD, 1).half(DEX).model("ice_shard");
        put(1, BOLT, "inflict_wounds", "Inflict Wounds", "C", "A withering touch for 2d10 damage.").range(4).roll(2, 10, 0, NECROTIC, 1).half(CON);
        put(1, ALLY, "jump", "Jump", "DRSW", "Jump three times as high for a minute.").range(4).lasts(60).asQuick();
        put(1, ALLY, "longstrider", "Longstrider", "BDRW", "Walk faster for an hour.").range(4).lasts(3600);
        put(1, ALLY, "mage_armor", "Mage Armor", "SW", "+3 AC for an hour, while you wear no armor.").range(4).lasts(3600);
        put(1, BOLT, "magic_missile", "Magic Missile", "SW", "Three darts that never miss, 3d4 + 3 damage in all. A higher slot adds a dart.").range(28).roll(3, 4, 3, FORCE, 1).model("dart");
        put(1, ALLY, "protection_from_evil", "Protection from Evil", "CDPKW", "For 10 minutes undead, fiends and other unnatural creatures have disadvantage on attacks on you.").range(4).conc(600);
        put(1, BOLT, "ray_of_sickness", "Ray of Sickness", "SW", "A sickly ray for 2d8 damage that also poisons.").range(20).roll(2, 8, 0, POISON, 1).is(RAY);
        put(1, ALLY, "sanctuary", "Sanctuary", "C", "Enemies stop attacking you, until you attack.").range(8).lasts(60).asQuick();
        put(1, SMITE, "searing_smite", "Searing Smite", "P", "Your next weapon hit sets the target on fire: 1d6 more damage, and again every 2 seconds until it resists.").roll(1, 6, 0, FIRE, 1).save(CON).lasts(60).lingering().asQuick();
        put(1, SELF, "shield", "Shield", "SW", "+5 AC for {turn}.").lasts(6).asQuick();
        put(1, ALLY, "shield_of_faith", "Shield of Faith", "CP", "+2 AC while you concentrate.").range(18).conc(600).asQuick();
        put(1, BURST, "sleep", "Sleep", "BSW", "Creatures in the area fall asleep. Damage wakes them.").range(20).area(4).save(WIS).cond(ASLEEP, 20).conc(20);
        put(1, SELF, "speak_with_animals", "Speak with Animals", "BDRK", "For 10 minutes, wild animals won't attack you.").lasts(600).asRitual();
        put(1, NOVA, "thunderwave", "Thunderwave", "BDSW", "A wave of force around you: 2d8 damage, and enemies are thrown back.").area(5).roll(2, 8, 0, THUNDER, 1).half(CON);
        put(1, SELF, "unseen_servant", "Unseen Servant", "BKW", "For an hour, an invisible servant brings you the items lying around.").area(9).lasts(3600).asRitual();
    }

    private static void level2() {
        put(2, BOLT, "acid_arrow", "Acid Arrow", "W", "An arrow of acid for 4d4 damage that keeps burning.").range(26).roll(5, 5, 0, ACID, 1).model("orb");
        put(2, ALLIES, "aid", "Aid", "BCDPR", "You and allies nearby have 5 more hit points, 5 more again for each level above 2, for an hour.").area(8).lasts(3600);
        put(2, SELF, "alter_self", "Alter Self", "SW", "For an hour you breathe and swim in water, and your bare hands are claws that deal 1d6 more.").conc(3600);
        put(2, ALLY, "barkskin", "Barkskin", "DR", "Your AC is at least 7 for an hour.").range(4).lasts(3600).asQuick();
        put(2, BOLT, "blindness", "Blindness", "BCSW", "The target loses its sight for a minute.").range(26).save(CON).cond(BLINDED, 60);
        put(2, SELF, "blur", "Blur", "SW", "You are hard to see: attacks on you have disadvantage.").conc(60);
        put(2, BURST, "calm_emotions", "Calm Emotions", "BC", "Creatures in the area stop fighting.").range(18).area(5).save(CHA).cond(CHARMED, 15).conc(15);
        put(2, SELF, "continual_flame", "Continual Flame", "CDW", "Place a torch that never burns out where you look.").range(5);
        put(2, ZONE, "darkness", "Darkness", "SKW", "Magical darkness: enemies inside can't see you.").range(18).area(4).cond(BLINDED, 3).conc(600);
        put(2, ALLY, "darkvision", "Darkvision", "DRSW", "See in the dark for 20 minutes, in black and white and up to 45 blocks away.").range(4).lasts(1200);
        put(2, SELF, "detect_thoughts", "Detect Thoughts", "BSW", "For a minute you sense every enemy mind nearby, even through walls.").conc(60);
        put(2, CONE, "dragons_breath", "Dragon's Breath", "SW", "Breathe fire in a cone for 3d6 damage. For a minute, breathe again without a slot.").area(5).roll(3, 6, 0, FIRE, 1).half(DEX).conc(60).repeatable().asQuick();
        put(2, ALLY, "enhance_ability", "Enhance Ability", "BCDRSW", "All ability and skill checks have advantage for an hour.").range(6).conc(3600);
        put(2, ALLY, "enlarge", "Enlarge", "BDSW", "Grow in strength: weapon hits deal 1d4 more, and you are harder to push.").range(4).conc(60);
        put(2, SUMMON, "find_steed", "Find Steed", "P", "Call a loyal, saddled horse.").lasts(1200);
        put(2, SELF, "flame_blade", "Flame Blade", "DS", "Fire wraps your weapon: hits deal 2d6 fire damage more, once every 2 seconds.").roll(2, 6, 0, FIRE, 1).conc(600).asQuick();
        put(2, ZONE, "flaming_sphere", "Flaming Sphere", "DSW", "A ball of fire that burns enemies near it for 2d6 damage every 2 seconds. Cast it again to roll it elsewhere.").range(20).area(2.5).roll(2, 6, 0, FIRE, 1).half(DEX).conc(60).model("fireball").is(MOVABLE);
        put(2, LINE, "gust_of_wind", "Gust of Wind", "DRSW", "A strong wind throws back everything in a line. For a minute, blow again without a slot.").range(20).save(STR).cond(PRONE, 2).conc(60).repeatable();
        put(2, BOLT, "heat_metal", "Heat Metal", "BD", "Make the target's gear red hot: 2d8 damage, and it hits weaker for a moment. For a minute, heat it again without a slot.").range(20).roll(2, 8, 0, FIRE, 1).cond(BANED, 4).conc(60).repeatable().is(APPEARS);
        put(2, BOLT, "hold_person", "Hold Person", "BCDSKW", "The target can't move or act.").range(20).save(WIS).cond(HELD, 12).conc(12);
        put(2, ALLY, "invisibility", "Invisibility", "BSKW", "Nobody can see you, until you attack or cast.").range(4).conc(600);
        put(2, SELF, "knock", "Knock", "BSW", "Open the door, trapdoor or gate you look at, even iron.").range(16);
        put(2, ALLY, "lesser_restoration", "Lesser Restoration", "BCDPR", "Cure poison, blindness, slowness and weakness.").range(4).asQuick();
        put(2, BOLT, "levitate", "Levitate", "SW", "Lift a creature helplessly into the air.").range(18).save(CON).conc(10);
        put(2, SELF, "locate_object", "Locate Object", "BCDPRW", "Learn where the nearest block like the one in your hand is, or the nearest chest with an empty hand.").range(32);
        put(2, ALLY, "magic_weapon", "Magic Weapon", "PRSW", "Your weapon hits deal 1 more damage, 2 from a level 3 slot, 3 from level 6.").range(4).lasts(3600).asQuick();
        put(2, BOLT, "mind_spike", "Mind Spike", "SKW", "Strike the mind for 3d8 damage. The target can't hide from you.").range(26).roll(3, 8, 0, PSYCHIC, 1).half(WIS).cond(REVEALED, 3600).conc(3600).is(APPEARS);
        put(2, SELF, "mirror_image", "Mirror Image", "BSKW", "Three copies of you: each makes one attack miss completely.").lasts(60);
        put(2, TELEPORT, "misty_step", "Misty Step", "SKW", "Teleport up to 10 blocks to a spot you can see.").range(10).asQuick();
        put(2, ZONE, "moonbeam", "Moonbeam", "D", "A beam of pale light burns enemies in it for 2d10 damage every 2 seconds. Cast it again to move it.").range(26).area(2).roll(2, 10, 0, RADIANT, 1).half(CON).conc(60).is(MOVABLE);
        put(2, ALLIES, "pass_without_trace", "Pass without Trace", "DR", "Enemies notice you and allies nearby only from very close.").area(8).conc(3600);
        put(2, BOLT, "phantasmal_force", "Phantasmal Force", "BSW", "The target fights a terror only it can see: 2d8 damage every 2 seconds, until it sees through it.").range(20).roll(2, 8, 0, PSYCHIC, 0).save(INT).cond(BLINDED, 60).conc(60).lingering().is(APPEARS);
        put(2, HEAL_AREA, "prayer_of_healing", "Prayer of Healing", "CP", "Heal you and allies nearby for 2d8. Not possible in combat.").area(8).roll(2, 8, 0, RADIANT, 1);
        put(2, ALLY, "protection_from_poison", "Protection from Poison", "CDPR", "Cure poison and take half damage from it for an hour.").range(4).lasts(3600);
        put(2, BOLT, "ray_of_enfeeblement", "Ray of Enfeeblement", "KW", "A black ray: the target hits much weaker for a minute.").range(20).save(CON).cond(BANED, 60).conc(60).is(RAY);
        put(2, BOLT, "scorching_ray", "Scorching Ray", "SW", "Three rays of fire for 6d6 damage in all.").range(28).roll(6, 6, 0, FIRE, 2).is(RAY);
        put(2, SELF, "see_invisibility", "See Invisibility", "BSW", "Monsters close to you glow for an hour, even invisible ones.").area(16).lasts(3600);
        put(2, BURST, "shatter", "Shatter", "BSW", "A painful ringing bursts for 3d8 damage.").range(20).area(3).roll(3, 8, 0, THUNDER, 1).half(CON);
        put(2, SMITE, "shining_smite", "Shining Smite", "P", "Your next weapon hit deals 2d6 more and the target glows: hits on it have advantage.").roll(2, 6, 0, RADIANT, 1).cond(REVEALED, 60).conc(60).asQuick();
        put(2, ZONE, "silence", "Silence", "BCR", "No sound for 10 minutes: spellcasters inside can do nothing.").range(36).area(6).conc(600).asRitual();
        put(2, ALLY, "spider_climb", "Spider Climb", "SKW", "Climb walls for an hour.").range(4).conc(3600);
        put(2, ZONE, "spike_growth", "Spike Growth", "DR", "Thorny ground: enemies in it take 2d4 damage every 2 seconds and are slowed.").range(26).area(5).roll(2, 4, 0, PIERCING, 0).conc(600).model("thorn").is(SLOWS);
        put(2, SELF, "spiritual_weapon", "Spiritual Weapon", "C", "A ghostly weapon hits the nearest enemy for 1d8 + your casting ability every 2 seconds.").roll(1, 8, 0, FORCE, 1).mod().conc(60).asQuick();
        put(2, BOLT, "suggestion", "Suggestion", "BSKW", "The target is convinced to leave you alone for 2 minutes.").range(12).save(WIS).cond(CHARMED, 120).conc(120);
        put(2, ALLY, "warding_bond", "Warding Bond", "CP", "+1 AC and all damage is a quarter lower for an hour.").range(4).lasts(3600);
        put(2, ZONE, "web", "Web", "SW", "Sticky webs hold enemies in the area.").range(20).area(4).save(DEX).cond(RESTRAINED, 4).conc(120).model("web");
    }

    private static void level3() {
        put(3, SUMMON, "animate_dead", "Animate Dead", "CW", "A skeleton rises and fights for you for 5 minutes.").lasts(300);
        put(3, ALLIES, "beacon_of_hope", "Beacon of Hope", "C", "You and allies nearby get the most out of every healing spell.").area(10).conc(60);
        put(3, BOLT, "bestow_curse", "Bestow Curse", "BCW", "The cursed target hits weaker, and your hits deal 1d8 more to it.").range(4).save(WIS).cond(BANED, 60).conc(60);
        put(3, SELF, "blink", "Blink", "SW", "You flicker: every other hit goes right through you.").lasts(60);
        put(3, ZONE, "call_lightning", "Call Lightning", "D", "A storm cloud strikes enemies in the area for 3d10 damage every 2 seconds. Cast it again to strike elsewhere.").range(26).area(4).roll(3, 10, 0, LIGHTNING, 1).half(DEX).conc(60).is(MOVABLE);
        put(3, BURST, "clairvoyance", "Clairvoyance", "BCSW", "See through walls far away: every creature around that spot glows for 10 seconds.").range(64).area(14).cond(REVEALED, 10);
        put(3, SUMMON, "conjure_animals", "Conjure Animals", "DR", "Two spirit wolves fight for you.").conc(300);
        put(3, BOLT, "counterspell", "Counterspell", "SKW", "Break a spellcaster's magic: it can't act for 3 seconds. Players also lose their concentration.").range(18).save(CON).asQuick();
        put(3, ALLIES, "create_food", "Create Food and Water", "CP", "Fill the hunger of you and allies nearby.").area(8);
        put(3, SELF, "daylight", "Daylight", "CDPRS", "Bright light: undead nearby catch fire, and you see in the dark for 10 minutes.").area(12).lasts(600);
        put(3, BOLT, "dispel_magic", "Dispel Magic", "BCDPRSKW", "End every effect on the target, good and bad. Summoned creatures vanish.").range(26);
        put(3, CONE, "fear", "Fear", "BSKW", "Enemies in front of you run in terror.").area(9).save(WIS).cond(FRIGHTENED, 12).conc(12);
        put(3, BURST, "fireball", "Fireball", "SW", "A huge explosion for 8d6 damage.").range(32).area(6).roll(8, 6, 0, FIRE, 1).half(DEX).model("fireball").is(EXPLODES);
        put(3, ALLY, "fly", "Fly", "SKW", "Fly for 10 minutes.").range(4).conc(600);
        put(3, ALLY, "gaseous_form", "Gaseous Form", "SKW", "Become mist for up to an hour: fly, and take half damage from blows. Mist can't attack or cast spells. Cast it again to end it.").range(4).conc(3600).is(ENDS_ON_RECAST);
        put(3, ZONE, "glyph_of_warding", "Glyph of Warding", "BCW", "A hidden glyph waits for up to an hour. The first enemy to step on it sets off 5d8 fire damage.").range(5).area(3).roll(5, 8, 0, FIRE, 1).half(DEX).lasts(3600).is(TRAP);
        put(3, ALLY, "haste", "Haste", "SW", "Move and attack much faster, with +2 AC.").range(8).conc(60);
        put(3, BURST, "hypnotic_pattern", "Hypnotic Pattern", "BSKW", "Twisting colours: creatures in the area stand and stare. Damage wakes them.").range(26).area(5).save(WIS).cond(ASLEEP, 20).conc(20);
        put(3, LINE, "lightning_bolt", "Lightning Bolt", "SW", "A line of lightning for 8d6 damage.").range(26).roll(8, 6, 0, LIGHTNING, 1).half(DEX);
        put(3, ZONE, "magic_circle", "Magic Circle", "CPKW", "For 10 minutes this circle pushes undead and fiends out again and again.").range(5).area(4).lasts(600);
        put(3, HEAL_AREA, "mass_healing_word", "Mass Healing Word", "BC", "Heal you and allies nearby for 2d4 + your casting ability.").area(14).roll(2, 4, 0, RADIANT, 1).mod().asQuick();
        put(3, SUMMON, "phantom_steed", "Phantom Steed", "W", "A ghostly horse carries you for an hour. It is very fast.").lasts(3600).asRitual();
        put(3, SELF, "plant_growth", "Plant Growth", "BDR", "Every plant and crop around you grows.").area(6);
        put(3, ALLY, "protection_from_energy", "Protection from Energy", "CDRSW", "Take half damage from fire, cold, acid, lightning and thunder for an hour.").range(4).conc(3600);
        put(3, ALLY, "remove_curse", "Remove Curse", "CPKW", "End every harmful effect.").range(4);
        put(3, ALLY, "revivify", "Revivify", "CDPR", "Bring a fallen ally back with 1 hit point.").range(6);
        put(3, ZONE, "sleet_storm", "Sleet Storm", "DSW", "Freezing sleet: enemies in it slip and fall again and again.").range(30).area(6).save(DEX).cond(PRONE, 3).conc(60);
        put(3, BURST, "slow", "Slow", "BSW", "Enemies in the area move much slower and are easy to hit for 20 seconds.").range(26).area(6).save(WIS).cond(PRONE, 20).conc(20).is(SPARES_BYSTANDERS);
        put(3, AURA, "spirit_guardians", "Spirit Guardians", "C", "Spirits circle you: enemies close by are slowed and take 3d8 damage every 2 seconds.").area(5).roll(3, 8, 0, RADIANT, 1).half(WIS).conc(60).model("spirit");
        put(3, ZONE, "stinking_cloud", "Stinking Cloud", "BSW", "Foul gas: enemies in it can't act.").range(26).area(5).save(CON).cond(HELD, 3).conc(60);
        put(3, ZONE, "tiny_hut", "Tiny Hut", "BW", "For 10 minutes a dome pushes monsters out again and again.").range(2).area(4).lasts(600).asRitual();
        put(3, BOLT, "vampiric_touch", "Vampiric Touch", "SKW", "Drain 3d6 hit points and heal half of them. For a minute, drain again without a slot.").range(5).roll(3, 6, 0, NECROTIC, 1).conc(60).repeatable();
        put(3, ALLIES, "water_breathing", "Water Breathing", "DRSW", "You and allies nearby breathe under water for an hour.").area(10).lasts(3600).asRitual();
        put(3, ALLIES, "water_walk", "Water Walk", "CDRS", "You and allies nearby walk on water for an hour. Sneak to sink.").area(10).lasts(3600).asRitual();
        put(3, NOVA, "wind_wall", "Wind Wall", "DR", "A wall of wind throws enemies back for 4d8 damage. For a minute it stops arrows.").area(5).roll(4, 8, 0, BLUDGEONING, 0).half(STR).conc(60);
    }

    private static void level4() {
        put(4, ALLIES, "aura_of_life", "Aura of Life", "CP", "You and allies nearby take half damage from wither, and the fallen get up again.").area(8).conc(600);
        put(4, BOLT, "banishment", "Banishment", "CPSKW", "The target is gone for 20 seconds.").range(16).save(CHA).cond(BANISHED, 20).conc(20);
        put(4, ZONE, "black_tentacles", "Black Tentacles", "W", "Tentacles hold enemies and deal 3d6 damage every 2 seconds.").range(20).area(4).roll(3, 6, 0, BLUDGEONING, 0).save(STR).cond(RESTRAINED, 4).conc(60).model("tentacle");
        put(4, BOLT, "blight", "Blight", "DSKW", "Drain the life from one target for 8d8 damage.").range(14).roll(8, 8, 0, NECROTIC, 1).half(CON).model("skull").is(APPEARS);
        put(4, BOLT, "charm_monster", "Charm Monster", "BDSKW", "The creature stops fighting for 5 minutes, until you hurt it.").range(14).save(WIS).cond(CHARMED, 300);
        put(4, BURST, "compulsion", "Compulsion", "B", "Enemies stop fighting for a minute, or until they are hurt.").range(9).area(7).save(WIS).cond(CHARMED, 60).conc(60);
        put(4, BURST, "confusion", "Confusion", "BDSW", "Enemies in the area forget who they are fighting.").range(26).area(4).save(WIS).cond(BLINDED, 20).conc(20);
        put(4, SELF, "conjure_minor_elementals", "Conjure Minor Elementals", "DW", "Elementals circle you for 10 minutes: your melee hits deal 2d8 more.").roll(2, 8, 0, FIRE, 1).conc(600);
        put(4, AURA, "conjure_woodland_beings", "Conjure Woodland Beings", "DR", "Nature spirits around you deal 5d8 force damage every 2 seconds.").area(3.5).roll(5, 8, 0, FORCE, 1).half(WIS).conc(600);
        put(4, ALLY, "death_ward", "Death Ward", "CP", "The next time you would fall, you stay up with 1 hit point.").range(4).lasts(3600);
        put(4, TELEPORT, "dimension_door", "Dimension Door", "BSKW", "Teleport up to 60 blocks to a spot you can see.").range(60);
        put(4, BOLT, "dominate_beast", "Dominate Beast", "DRS", "The animal you look at fights for you for a minute.").range(18).save(WIS).conc(60);
        put(4, ZONE, "faithful_hound", "Faithful Hound", "W", "An invisible hound guards this spot for 10 minutes and bites for 4d8 every 2 seconds.").range(9).area(2.5).roll(4, 8, 0, FORCE, 0).half(DEX).lasts(600);
        put(4, SELF, "fire_shield", "Fire Shield", "DSW", "Flames protect you from fire and cold, and burn whoever hits you for 2d8.").roll(2, 8, 0, FIRE, 0).lasts(600);
        put(4, ALLY, "freedom_of_movement", "Freedom of Movement", "BCDR", "For an hour slowness wears off at once, and you swim faster.").range(4).lasts(3600);
        put(4, SUMMON, "giant_insect", "Giant Insect", "D", "A giant spider fights for you.").conc(300);
        put(4, ALLY, "greater_invisibility", "Greater Invisibility", "BSW", "Nobody can see you for a minute, even while you attack.").range(4).conc(60);
        put(4, ZONE, "guardian_of_faith", "Guardian of Faith", "C", "A spectral guardian deals 20 damage to enemies that come near, until it has dealt 60.").range(8).area(3.5).roll(1, 1, 19, RADIANT, 0).half(DEX).lasts(120).model("guardian");
        put(4, BURST, "ice_storm", "Ice Storm", "DSW", "Hail pounds the area for 2d10 + 4d6 damage.").range(36).area(6).roll(6, 7, 0, COLD, 1).half(DEX).model("hail");
        put(4, BOLT, "phantasmal_killer", "Phantasmal Killer", "BW", "The target's worst fear attacks it: 4d10 damage and weaker hits, again every 2 seconds until it resists.").range(36).roll(4, 10, 0, PSYCHIC, 1).half(WIS).cond(BANED, 60).conc(60).lingering().model("skull").is(APPEARS);
        put(4, BOLT, "polymorph", "Polymorph", "BDSW", "Turn the target into a harmless sheep for a minute.").range(18).save(WIS).conc(60);
        put(4, BOLT, "resilient_sphere", "Resilient Sphere", "W", "Lock the target in a sphere of force: it can't act or be hurt.").range(12).save(DEX).cond(BANISHED, 15).conc(15);
        put(4, SELF, "secret_chest", "Secret Chest", "W", "Open your ender chest from anywhere.");
        put(4, ALLY, "stoneskin", "Stoneskin", "DRSW", "Take half damage from weapons and claws for an hour.").range(4).conc(3600);
        put(4, BURST, "vitriolic_sphere", "Vitriolic Sphere", "SW", "A ball of acid bursts for 12d4 damage.").range(32).area(5).roll(12, 4, 0, ACID, 2).half(DEX).model("orb");
        put(4, ZONE, "wall_of_fire", "Wall of Fire", "DSW", "Roaring flames burn enemies in them for 5d8 damage every 2 seconds.").range(26).area(4).roll(5, 8, 0, FIRE, 1).half(DEX).conc(60);
    }

    private static void level5() {
        put(5, SELF, "animate_objects", "Animate Objects", "BSW", "Blades fly at the nearest enemy for 3d6 + 9 damage every 2 seconds.").roll(3, 6, 9, FORCE, 1).conc(60);
        put(5, AURA, "antilife_shell", "Antilife Shell", "D", "For an hour, living enemies who come close to you are pushed away again and again.").area(3.5).conc(3600);
        put(5, SELF, "arcane_hand", "Arcane Hand", "SW", "A giant hand of force punches the nearest enemy for 5d8 damage every 2 seconds.").roll(5, 8, 0, FORCE, 2).conc(60);
        put(5, ZONE, "cloudkill", "Cloudkill", "SW", "Deadly fog deals 5d8 damage every 2 seconds.").range(26).area(5).roll(5, 8, 0, POISON, 1).half(CON).conc(60);
        put(5, NOVA, "commune_with_nature", "Commune with Nature", "DR", "Every creature within 40 blocks glows for 20 seconds.").area(40).cond(REVEALED, 20).asRitual();
        put(5, CONE, "cone_of_cold", "Cone of Cold", "DSW", "A blast of cold air for 8d8 damage.").area(14).roll(8, 8, 0, COLD, 1).half(CON);
        put(5, SUMMON, "conjure_elemental", "Conjure Elemental", "DW", "A fire elemental fights for you.").conc(300);
        put(5, BOLT, "contagion", "Contagion", "CD", "A foul disease for 11d8 damage that also poisons and weakens.").range(4).roll(11, 8, 0, NECROTIC, 0).half(CON).cond(BANED, 60);
        put(5, SELF, "dispel_evil_and_good", "Dispel Evil and Good", "CP", "For a minute, undead and fiends hit you half as hard, and your weapon hits deal 2d8 more to them.").conc(60);
        put(5, BOLT, "dominate_person", "Dominate Person", "BSW", "The target fights for you.").range(18).save(WIS).conc(60);
        put(5, BURST, "flame_strike", "Flame Strike", "C", "A column of holy fire for 10d6 damage.").range(18).area(3.5).roll(10, 6, 0, RADIANT, 2).half(DEX).is(EXPLODES);
        put(5, ALLY, "greater_restoration", "Greater Restoration", "BCDPR", "End every harmful effect and all exhaustion.").range(4);
        put(5, BOLT, "hold_monster", "Hold Monster", "BSKW", "The creature can't move or act.").range(26).save(WIS).cond(HELD, 15).conc(15);
        put(5, ZONE, "insect_plague", "Insect Plague", "CDS", "Biting locusts deal 4d10 damage every 2 seconds.").range(36).area(5).roll(4, 10, 0, PIERCING, 1).half(CON).conc(60);
        put(5, HEAL_AREA, "mass_cure_wounds", "Mass Cure Wounds", "BCD", "Heal you and allies nearby for 5d8 + your casting ability.").area(12).roll(5, 8, 0, RADIANT, 1).mod();
        put(5, SELF, "mislead", "Mislead", "BKW", "Turn invisible for up to an hour while enemies lose you. Attacking ends it.").conc(3600);
        put(5, SELF, "passwall", "Passwall", "W", "Step through a wall up to 7 blocks thick.").range(7);
        put(5, SELF, "raise_dead", "Raise Dead", "BCP", "Pick up a fallen ally, or call back a player who died in the last 10 minutes, if they agree.").range(5);
        put(5, SUMMON, "summon_dragon", "Summon Dragon", "W", "A dragon spirit breathes force at your enemies.").roll(3, 8, 5, FORCE, 1).conc(120);
        put(5, BOLT, "telekinesis", "Telekinesis", "SW", "Throw the target high into the air. For 10 minutes, do it again without a slot.").range(20).save(STR).cond(PRONE, 3).conc(600).repeatable();
        put(5, NOVA, "wall_of_force", "Wall of Force", "W", "Force throws everyone near you back, and then no arrow can hit you for 10 minutes.").area(5).conc(600);
        put(5, SELF, "wall_of_stone", "Wall of Stone", "DSW", "Raise a real stone wall where you look, 9 wide and 4 high. It crumbles when your concentration ends, but stays for good after 10 minutes.").range(24).conc(600).model("stone_spike");
    }

    private static void level6() {
        put(6, ZONE, "blade_barrier", "Blade Barrier", "C", "Whirling blades cut enemies for 6d10 damage every 2 seconds.").range(20).area(4).roll(6, 10, 0, FORCE, 0).half(DEX).conc(60).model("sword");
        put(6, BOLT, "chain_lightning", "Chain Lightning", "SW", "Lightning hits one target for 10d8 damage and leaps to three more.").range(36).roll(10, 8, 0, LIGHTNING, 0).half(DEX).is(RAY);
        put(6, BURST, "circle_of_death", "Circle of Death", "SKW", "A wave of death for 8d8 damage over a huge area.").range(36).area(9).roll(8, 8, 0, NECROTIC, 2).half(CON).model("skull");
        put(6, SELF, "conjure_fey", "Conjure Fey", "D", "A fey spirit strikes the nearest enemy for 3d12 + your casting ability every 2 seconds and frightens it.").roll(3, 12, 0, PSYCHIC, 1).mod().conc(600);
        put(6, SUMMON, "create_undead", "Create Undead", "CKW", "Three undead servants fight for you.").lasts(600);
        put(6, BOLT, "disintegrate", "Disintegrate", "SW", "A thin green ray turns the target to dust for 10d6 + 40 damage.").range(18).roll(10, 6, 40, FORCE, 3).save(DEX).is(RAY);
        put(6, BURST, "eyebite", "Eyebite", "BSKW", "Your gaze sends creatures to sleep.").range(18).area(3).save(WIS).cond(ASLEEP, 30).conc(30);
        put(6, SELF, "find_the_path", "Find the Path", "BCD", "Learn the way to the nearest village.");
        put(6, BOLT, "flesh_to_stone", "Flesh to Stone", "DSW", "The target turns to stone for half a minute.").range(18).save(CON).cond(HELD, 30).conc(30);
        put(6, ZONE, "forbiddance", "Forbiddance", "C", "Holy ground: enemies inside take 5d10 radiant damage every 2 seconds for a minute.").range(9).area(7).roll(5, 10, 0, RADIANT, 0).half(CON).lasts(60).asRitual();
        put(6, BURST, "freezing_sphere", "Freezing Sphere", "SW", "A globe of cold bursts for 10d6 damage over a huge area.").range(36).area(9).roll(10, 6, 0, COLD, 1).half(CON).model("ice_shard");
        put(6, SELF, "globe_of_invulnerability", "Globe of Invulnerability", "SW", "For a minute magic can't hurt you.").conc(60);
        put(6, BOLT, "harm", "Harm", "C", "A deadly disease for 14d6 damage.").range(18).roll(14, 6, 0, NECROTIC, 0).half(CON).is(APPEARS);
        put(6, HEAL, "heal", "Heal", "CD", "Heal 70 hit points and end blindness and poison.").range(18).roll(1, 1, 69, RADIANT, 10);
        put(6, ALLIES, "heroes_feast", "Heroes' Feast", "BCD", "A great meal: 2d10 more hit points, no hunger, and no poison for an hour.").area(10).lasts(3600);
        put(6, BOLT, "irresistible_dance", "Irresistible Dance", "BW", "The target can only dance.").range(10).cond(HELD, 10).conc(10);
        put(6, BURST, "mass_suggestion", "Mass Suggestion", "BSW", "Up to a dozen creatures stop fighting for a minute, or until they are hurt.").range(18).area(8).save(WIS).cond(CHARMED, 60).is(SPARES_BYSTANDERS);
        put(6, LINE, "sunbeam", "Sunbeam", "CDSW", "A beam of sunlight for 6d8 damage that blinds. For a minute, shine again without a slot.").range(20).roll(6, 8, 0, RADIANT, 0).half(CON).cond(BLINDED, 3).conc(60).repeatable();
        put(6, ALLY, "true_seeing", "True Seeing", "BCSKW", "See in the dark for an hour, and every monster close by glows.").range(4).area(24).lasts(3600);
        put(6, ZONE, "wall_of_ice", "Wall of Ice", "W", "Ice bursts out of the ground for 10d6 damage. The frozen air there deals 5d6 every 2 seconds and slows.").range(26).area(4).roll(5, 6, 0, COLD, 1).half(DEX).conc(600).model("ice_shard").is(SLOWS);
        put(6, ZONE, "wall_of_thorns", "Wall of Thorns", "D", "Thorns deal 7d8 damage to enemies in them every 2 seconds.").range(26).area(4).roll(7, 8, 0, PIERCING, 1).half(DEX).conc(60).model("thorn");
        put(6, ALLIES, "wind_walk", "Wind Walk", "D", "You and allies nearby fly like clouds for 10 minutes.").area(9).lasts(600);
        put(6, SELF, "word_of_recall", "Word of Recall", "C", "Return to your bed or the world's starting point.");
    }

    private static void level7() {
        put(7, SELF, "arcane_sword", "Arcane Sword", "BW", "A blade of force cuts the nearest enemy for 4d12 + your casting ability every 2 seconds.").roll(4, 12, 0, FORCE, 0).mod().conc(60);
        put(7, SUMMON, "conjure_celestial", "Conjure Celestial", "C", "A celestial guardian fights for you.").conc(600);
        put(7, BURST, "delayed_blast_fireball", "Delayed Blast Fireball", "SW", "A glowing bead that bursts for 12d6 damage, and 1d6 more for every 2 seconds you wait. Cast it again to set it off.").range(36).area(6).roll(12, 6, 0, FIRE, 1).half(DEX).conc(60).model("fireball").is(EXPLODES, ENDS_ON_RECAST);
        put(7, NOVA, "divine_word", "Divine Word", "C", "A holy word stuns weak enemies around you and kills those near death.").area(10).save(CHA).cond(HELD, 10).asQuick().is(SPARES_BYSTANDERS);
        put(7, SELF, "etherealness", "Etherealness", "BCSKW", "Step out of the world for 15 seconds: nothing can hurt or see you.").lasts(15);
        put(7, BOLT, "finger_of_death", "Finger of Death", "SKW", "Negative energy for 7d8 + 30 damage.").range(18).roll(7, 8, 30, NECROTIC, 0).half(CON);
        put(7, BURST, "fire_storm", "Fire Storm", "CDS", "Sheets of flame for 7d10 damage.").range(36).area(8).roll(7, 10, 0, FIRE, 0).half(DEX).model("meteor");
        put(7, CONE, "prismatic_spray", "Prismatic Spray", "BSW", "Eight colours of light for 12d6 damage. May blind.").area(14).roll(12, 6, 0, FORCE, 0).half(DEX).cond(BLINDED, 8);
        put(7, ALLY, "regenerate", "Regenerate", "BCD", "Heal 4d8 + 15 and keep healing for 10 minutes.").range(4).roll(4, 8, 15, null, 0).lasts(600);
        put(7, SELF, "resurrection", "Resurrection", "BC", "Pick up a fallen ally, or call back a player who died in the last hour, if they agree, at full health.").range(5);
        put(7, ZONE, "reverse_gravity", "Reverse Gravity", "DSW", "For a minute, enemies in the area fall upwards, and down again.").range(30).area(9).save(DEX).conc(60);
        put(7, ZONE, "symbol", "Symbol", "BCDW", "A hidden symbol waits for up to an hour. The first enemy to step on it sets off 10d10 necrotic damage.").range(5).area(9).roll(10, 10, 0, NECROTIC, 0).half(CON).lasts(3600).is(TRAP);
        put(7, SELF, "teleport", "Teleport", "BSW", "Cast it while sneaking to remember a place. Cast it again to go back there. Allies nearby are asked to come along.").area(4);
    }

    private static void level8() {
        put(8, SELF, "antimagic_field", "Antimagic Field", "CW", "For up to an hour magic can't hurt you, and you can't cast spells. Cast it again to end it.").conc(3600).is(ENDS_ON_RECAST);
        put(8, ZONE, "antipathy", "Antipathy", "BDW", "For 10 minutes monsters flee from this place.").range(18).area(9).save(WIS).cond(FRIGHTENED, 6).lasts(600);
        put(8, BOLT, "befuddlement", "Befuddlement", "BDKW", "Shatter a mind for 10d12 damage. The target fights much worse for a minute.").range(36).roll(10, 12, 0, PSYCHIC, 0).half(INT).cond(BANED, 60).is(APPEARS);
        put(8, SELF, "clone", "Clone", "W", "For an hour a spare body waits at home: if you would fall, you wake up there with full health.").lasts(3600);
        put(8, SELF, "control_weather", "Control Weather", "CDW", "Start a storm, or clear the sky, for up to an hour.").conc(3600);
        put(8, BOLT, "dominate_monster", "Dominate Monster", "BSKW", "The creature fights for you.").range(18).save(WIS).conc(300);
        put(8, BURST, "earthquake", "Earthquake", "CDS", "The ground shakes: 5d6 + 20 damage, and everyone falls.").range(36).area(10).roll(5, 6, 20, BLUDGEONING, 0).half(CON).cond(PRONE, 6).model("stone_spike");
        put(8, ALLIES, "holy_aura", "Holy Aura", "C", "For a minute attacks on you and allies nearby have disadvantage, and saves are easier.").area(8).conc(60);
        put(8, ZONE, "incendiary_cloud", "Incendiary Cloud", "DSW", "A cloud of embers deals 10d8 damage every 2 seconds.").range(36).area(5).roll(10, 8, 0, FIRE, 0).half(DEX).conc(60);
        put(8, BOLT, "maze", "Maze", "W", "The target is lost in a maze for half a minute. It can't resist.").range(18).cond(BANISHED, 30).conc(30);
        put(8, ALLY, "mind_blank", "Mind Blank", "BW", "No psychic damage, blindness, nausea or darkness for an hour.").range(4).lasts(3600);
        put(8, BOLT, "power_word_stun", "Power Word Stun", "BSKW", "One word stuns a creature with 150 hit points or less.").range(18).cond(HELD, 12);
        put(8, BURST, "sunburst", "Sunburst", "CDSW", "Brilliant sunlight for 12d6 damage over a huge area. Blinds.").range(36).area(10).roll(12, 6, 0, RADIANT, 0).half(CON).cond(BLINDED, 20);
        put(8, CONE, "tsunami", "Tsunami", "D", "A wall of water sweeps everything away for 6d10 damage. For 12 seconds, call another wave without a slot.").area(16).roll(6, 10, 0, BLUDGEONING, 0).half(STR).conc(12).repeatable();
    }

    private static void level9() {
        put(9, ALLY, "foresight", "Foresight", "BDKW", "For an hour your hits have advantage and attacks on you have disadvantage.").range(4).lasts(3600);
        put(9, BOLT, "imprisonment", "Imprisonment", "KW", "The target is locked away for 5 minutes.").range(9).save(WIS).cond(BANISHED, 300);
        put(9, HEAL_AREA, "mass_heal", "Mass Heal", "C", "Restore all hit points to you and allies nearby and end every harmful effect.").area(16).roll(1, 1, 699, RADIANT, 0);
        put(9, BURST, "meteor_swarm", "Meteor Swarm", "SW", "Blazing rocks crash down for 40d6 damage.").range(48).area(11).roll(40, 6, 0, FIRE, 0).half(DEX).model("meteor");
        put(9, HEAL, "power_word_heal", "Power Word Heal", "BC", "Restore all hit points of one ally and end every harmful effect.").range(18).roll(1, 1, 999, RADIANT, 0);
        put(9, BOLT, "power_word_kill", "Power Word Kill", "BSKW", "A creature with 100 hit points or less dies. Others take 12d12 damage.").range(18).roll(12, 12, 0, PSYCHIC, 0).is(APPEARS);
        put(9, ZONE, "prismatic_wall", "Prismatic Wall", "BW", "A wall of many colours for 10 minutes: 12d6 damage every 2 seconds, and it blinds.").range(18).area(4).roll(12, 6, 0, FORCE, 0).half(DEX).cond(BLINDED, 4).lasts(600);
        put(9, ZONE, "storm_of_vengeance", "Storm of Vengeance", "D", "Thunder, acid and lightning deal 10d6 damage every 2 seconds over a huge area.").range(48).area(12).roll(10, 6, 0, LIGHTNING, 0).half(CON).conc(60);
        put(9, NOVA, "time_stop", "Time Stop", "SW", "Time stops for everyone around you for 8 seconds.").area(20).cond(HELD, 8);
        put(9, BOLT, "true_polymorph", "True Polymorph", "BKW", "Turn a creature into a sheep. If you concentrate for an hour, it stays one.").range(9).save(WIS).conc(3600);
        put(9, BURST, "weird", "Weird", "KW", "Nightmares for 10d10 damage. Creatures run in fear and take 5d10 more every 2 seconds until they resist.").range(36).area(8).roll(10, 10, 0, PSYCHIC, 0).half(WIS).cond(FRIGHTENED, 60).conc(60).lingering().model("skull");
        put(9, SELF, "wish", "Wish", "SW", "Restore all your hit points, your other spell slots and every ability.");
    }

    /** The spells of the mod itself, before files change them. */
    public static Map<String, SpellDef> ours() {
        return Collections.unmodifiableMap(OURS);
    }

    /** Takes over what the files say. Only {@code Content} calls this. */
    public static void replace(Map<String, SpellDef> all) {
        spells = Collections.unmodifiableMap(new LinkedHashMap<>(all));
    }

    public static SpellDef get(String id) {
        return spells.get(id);
    }

    public static Collection<SpellDef> all() {
        return Collections.unmodifiableCollection(spells.values());
    }

    public static List<SpellDef> forClasses(Set<CharacterClass> lists, int min, int max) {
        return spells.values().stream()
                .filter(s -> s.level() >= min && s.level() <= max && s.classes().stream().anyMatch(lists::contains))
                .toList();
    }
}
