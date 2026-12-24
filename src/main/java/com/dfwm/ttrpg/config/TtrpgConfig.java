package com.dfwm.ttrpg.config;

import com.dfwm.ttrpg.TtrpgMod;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.io.WritingException;
import com.electronwill.nightconfig.toml.TomlFormat;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

/**
 * Every rule that Minecraft made us change is a setting here, with a value for each of the three game modes.
 * {@code /ttrpg gamemode <mode>} writes all values of a mode into the file; afterwards each line can still be changed on its own.
 */
public final class TtrpgConfig {
    public enum WeaponDamageMode {
        /** Weapons keep the damage Minecraft or their mod gives them. */
        MODPACK_NATIVE,
        /** The damage is rolled with dice whose average is the weapon's own damage. */
        AUTO_DICE_AVG
    }

    public enum MonsterSaves {
        /** From the files of packs, and worked out from the monster where no file says anything. */
        FILES,
        /** The same bonus for every monster. */
        FIXED,
        /** Monsters never resist. */
        OFF
    }

    public enum Recovery {
        /** Short Rests by standing still, Long Rests by sleeping. */
        RESTS,
        /** Every slot and use returns by itself, one at a time. */
        COOLDOWNS,
        /** Everything returns at once after some minutes. */
        ALL_AT_ONCE
    }

    /** For one kind of thing. SAME: as the main setting says. */
    public enum OwnRecovery { SAME, RESTS, COOLDOWNS, ALL_AT_ONCE }

    public enum Charges { EACH_DAY, COOLDOWNS }

    /** From the most balanced to the closest to the tabletop rules. */
    public enum GameMode { BALANCED, ADAPTED, ORIGINAL }

    /**
     * One setting. {@link #get} works before the file is loaded too, with the adapted value.
     * It keeps its own copy: Forge reads the file again on another thread and empties the settings while it does.
     */
    public static final class Rule<T> implements Setting<T> {
        private final ForgeConfigSpec.ConfigValue<T> value;
        private final T balanced;
        private final T adapted;
        private final T original;
        private final String about;
        private final Range range;
        private volatile T now;

        private Rule(ForgeConfigSpec.ConfigValue<T> value, T balanced, T adapted, T original, String about, Range range) {
            this.value = value;
            this.about = about;
            this.range = range;
            this.balanced = balanced;
            this.adapted = adapted;
            this.original = original;
            this.now = adapted;
            RULES.add(this);
        }

        @Override
        public T get() {
            return SERVER_SPEC.isLoaded() ? now : adapted;
        }

        public void set(T to) {
            write(Map.of(this, to));
        }

        private void read() {
            now = value.get();
        }

        private boolean holds(Object to) {
            return value.get().equals(to);
        }

        @SuppressWarnings("unchecked")
        private void keep(Object to) {
            now = (T) to;
        }

        @Override
        public String about() {
            return about;
        }

        @Override
        public T usual() {
            return adapted;
        }

        @Override
        public Range range() {
            return range;
        }

        @Override
        public String name() {
            return value.getPath().get(value.getPath().size() - 1);
        }

        @Override
        public String section() {
            return value.getPath().get(0);
        }

        public T in(GameMode mode) {
            return switch (mode) {
                case BALANCED -> balanced;
                case ADAPTED -> adapted;
                case ORIGINAL -> original;
            };
        }

        /** Whether the game modes disagree about it. */
        public boolean hasModes() {
            return !balanced.equals(adapted) || !adapted.equals(original);
        }
    }

    private static final List<Rule<?>> RULES = new ArrayList<>();
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    // --- Whole systems ---

    public static final Rule<Boolean> ARMOR_CLASS;
    public static final Rule<Recovery> RECOVERY;
    public static final Rule<OwnRecovery> SPELL_SLOTS_RETURN;
    public static final Rule<OwnRecovery> CLASS_FEATURES_RETURN;
    public static final Rule<OwnRecovery> FEATS_RETURN;
    public static final Rule<OwnRecovery> SPECIES_TRAITS_RETURN;
    public static final Rule<OwnRecovery> HIT_DICE_RETURN;
    public static final Rule<Charges> CHARGES_RETURN;
    public static final Rule<Integer> ALL_AT_ONCE_MINUTES;
    public static final Rule<Boolean> EXHAUSTION;
    public static final Rule<Boolean> CLASSES_CHANGE_HEALTH;

    public static final Rule<Boolean> PLAYERS_CHOOSE_MAGIC_LOOK;

    // --- Cooldowns ---

    public static final Rule<Integer> SLOT_SECONDS;
    public static final Rule<Integer> SLOT_SECONDS_PER_LEVEL;
    public static final Rule<Integer> USES_SECONDS;
    public static final Rule<Integer> FEAT_SECONDS;
    public static final Rule<Integer> SPECIES_TRAIT_SECONDS;
    public static final Rule<Integer> QUICK_USES_SECONDS;
    public static final Rule<Integer> CHARGE_SECONDS;
    public static final Rule<Integer> HIT_DICE_SECONDS;
    public static final Rule<Integer> EXHAUSTION_SECONDS;
    public static final Rule<Boolean> COOLDOWNS_IN_FIGHTS;
    public static final Rule<Boolean> SHORT_RESTS_TOO;
    public static final Rule<Boolean> SLEEP_RESTORES_TOO;

    // --- Fighting ---

    public static final Rule<WeaponDamageMode> WEAPON_DAMAGE_MODE;
    public static final Rule<Double> ABILITY_MOD_DAMAGE_SCALE;
    public static final Rule<Boolean> SLOW_WEAPONS_HIT_HARDER;
    public static final Rule<Boolean> RESISTED_CANTRIPS_HURT;
    public static final Rule<Boolean> SNEAK_ATTACK_BETWEEN;
    public static final Rule<Integer> CAST_COOLDOWN_TICKS;
    public static final Rule<Boolean> DAMAGE_BREAKS_CONCENTRATION;
    public static final Rule<Boolean> PLAYERS_ARE_ALLIES;

    // --- Armor ---

    public static final Rule<Double> DAMAGE_PER_ARMOR_CLASS;
    public static final Rule<Integer> ARMOR_CLASS_MOST_PERCENT;
    public static final Rule<Integer> DISADVANTAGE_PERCENT;
    public static final Rule<Boolean> PLAYERS_ROLL_TO_HIT;

    // --- Materials, scrolls and the world ---

    public static final Rule<Boolean> SPELLS_NEED_FOCUS;
    public static final Rule<Boolean> SPELLS_COST_MATERIALS;
    public static final Rule<Boolean> SCROLLS_NEED_TABLE;
    public static final Rule<Boolean> SCROLLS_CAN_FAIL;
    public static final Rule<Integer> SCROLL_COST_PERCENT;
    public static final Rule<Integer> SCROLL_LOOT_CHANCE;
    public static final Rule<Integer> MAGIC_ITEM_LOOT_CHANCE;
    public static final Rule<Integer> ATTUNEMENT_LIMIT;
    public static final Rule<Integer> CHARGES_RETURN_PERCENT;
    public static final Rule<Integer> NIGHTS_WITHOUT_SLEEP;
    public static final Rule<Boolean> EXHAUSTION_FROM_HUNGER_AND_COLD;

    // --- Time ---

    public static final Rule<Integer> TURN_EFFECT_SECONDS;
    public static final Rule<Integer> ONCE_PER_TURN_SECONDS;
    public static final Rule<Integer> READY_AGAIN_SECONDS;

    // --- Healing by itself ---

    public static final Rule<Integer> FOOD_HEALING_LIMIT;
    public static final Rule<Boolean> FOOD_HEALS_IN_FIGHTS;
    public static final Rule<Double> FOOD_HEALING_SPEED;
    public static final Rule<Integer> FIGHT_SECONDS;
    public static final Rule<Integer> SHORT_REST_SLOTS;

    // --- Health and rests ---

    public static final Rule<Boolean> WIZARDS_LEARN_SPELLS;
    public static final Rule<Boolean> ENABLE_DEATH_SAVES;
    public static final Rule<Integer> SECONDS_BETWEEN_DEATH_FAILURES;
    public static final Rule<Integer> HELP_UP_SECONDS;
    public static final Rule<Integer> GIVE_UP_SECONDS;
    public static final Rule<Boolean> PLAYERS_ARE_ASKED;
    public static final Rule<Integer> SHORT_REST_SECONDS;
    public static final Rule<Integer> SHORT_REST_COOLDOWN_SECONDS;
    public static final Rule<Integer> LONG_REST_BED_SECONDS;
    public static final Rule<Integer> LONG_REST_COOLDOWN_SECONDS;

    // --- Monsters ---

    public static final Rule<MonsterSaves> MONSTER_SAVES;
    public static final Rule<Integer> MONSTER_FIXED_SAVE;
    public static final Rule<Integer> MONSTER_SAVE_BONUS;
    public static final Rule<Integer> BOSS_HEALTH;

    // --- Numbers for the whole pack ---

    public static final Rule<Double> HIT_POINTS;
    public static final Rule<Double> SPELL_DAMAGE;
    public static final Rule<Double> HEALING;
    public static final Rule<Integer> SAVE_DIFFICULTY;

    // --- Levels ---

    public static final Rule<Boolean> GIVE_HANDBOOK;
    public static final Rule<Integer> MAX_LEVEL;
    public static final Rule<Integer> LEVEL_UP_COST;

    public static final ForgeConfigSpec SERVER_SPEC;

    static {
        B.comment("Switches for whole systems, for packs in which another mod does the same job. More of them are elsewhere: enableDeathSaves for falling, spellsNeedFocus and spellsCostMaterials for components, monsterSaves for the saves of monsters.").push("systems");
        ARMOR_CLASS = yes("armorClass", true, true, true, "When false Armor Class does nothing. Worn armor always protects as in plain Minecraft.");
        EXHAUSTION = yes("exhaustion", true, true, true, "When false nobody is ever exhausted.");
        CLASSES_CHANGE_HEALTH = yes("classesChangeHealth", true, true, true, "When false everyone keeps the 20 hit points of Minecraft at every level, times hitPoints below. Spells such as Aid still add some.");
        PLAYERS_CHOOSE_MAGIC_LOOK = yes("playersChooseMagicLook", true, true, true, "Players can give all of their magic another look, such as green fire, and everyone sees it. When false every spell looks like what it does.");
        B.pop();

        B.comment("How spell slots, limited uses and Hit Dice return: by resting, or by themselves. recoveryMode is for everything, and the settings below it can choose another way for one kind of thing. The times only count for what is set to COOLDOWNS. Files of packs can give single features a time of their own.").push("recovery");
        RECOVERY = choice("recoveryMode", Recovery.COOLDOWNS, Recovery.RESTS, Recovery.RESTS,
                "How everything returns that a character runs out of. The settings after this one can choose another way for spell slots, class features, feats, species traits or Hit Dice. RESTS: you sleep for a Long Rest and stand still for a Short Rest. COOLDOWNS: there are no Long Rests, and each slot and use returns by itself after the times below. ALL_AT_ONCE: there are no rests at all, and everything returns together after allAtOnceMinutes.");
        SPELL_SLOTS_RETURN = choice("spellSlotsReturn", OwnRecovery.SAME, OwnRecovery.SAME, OwnRecovery.SAME, "How spell slots return. SAME: as recoveryMode says.");
        CLASS_FEATURES_RETURN = choice("classFeaturesReturn", OwnRecovery.SAME, OwnRecovery.SAME, OwnRecovery.SAME, "How the uses of class features return, such as Rage, Second Wind and free castings from a class. SAME: as recoveryMode says.");
        FEATS_RETURN = choice("featsReturn", OwnRecovery.SAME, OwnRecovery.SAME, OwnRecovery.SAME, "How the uses of feats return, such as the free casting of Magic Initiate, the Boon of Fate and feats from addons. SAME: as recoveryMode says.");
        SPECIES_TRAITS_RETURN = choice("speciesTraitsReturn", OwnRecovery.SAME, OwnRecovery.SAME, OwnRecovery.SAME, "How the uses of species traits return, such as a Dragonborn's breath, an elf's free castings and a human's Heroic Inspiration. SAME: as recoveryMode says.");
        HIT_DICE_RETURN = choice("hitDiceReturn", OwnRecovery.SAME, OwnRecovery.SAME, OwnRecovery.SAME, "How Hit Dice return and how exhaustion goes away. SAME: as recoveryMode says.");
        CHARGES_RETURN = choice("chargesReturn", Charges.COOLDOWNS, Charges.EACH_DAY, Charges.EACH_DAY, "How the charges of wands and staffs return. EACH_DAY: some at every sunrise. COOLDOWNS: one at a time, after chargeSeconds.");
        ALL_AT_ONCE_MINUTES = number("allAtOnceMinutes", 10, 10, 10, 1, 1200, "Whatever is set to ALL_AT_ONCE returns this many minutes after the last time, outside of fights.");
        SLOT_SECONDS = number("slotSeconds", 180, 180, 300, 1, 72000, "Until a level 1 spell slot returns. Every slot level has its own timer, and slots return one at a time. Warlocks wait half as long, because they have so few.");
        SLOT_SECONDS_PER_LEVEL = number("slotSecondsPerLevel", 60, 60, 110, 0, 72000, "Added for each slot level above 1. With 180 and 60, a level 5 slot takes 420 seconds.");
        USES_SECONDS = number("usesSeconds", 600, 600, 1200, 1, 72000, "Until all uses of a class feature are back. They return one by one: with 600, a feature with 4 uses gets one every 150 seconds.");
        FEAT_SECONDS = number("featSeconds", 600, 600, 1200, 1, 72000, "The same for feats.");
        SPECIES_TRAIT_SECONDS = number("speciesTraitSeconds", 600, 600, 1200, 1, 72000, "The same for species traits.");
        QUICK_USES_SECONDS = number("quickUsesSeconds", 300, 300, 600, 1, 72000, "The same for everything that a Short Rest refills, such as Action Surge and Monk's Focus.");
        HIT_DICE_SECONDS = number("hitDiceSeconds", 900, 900, 1200, 1, 72000, "Until all Hit Dice are back. They return one by one.");
        EXHAUSTION_SECONDS = number("exhaustionSeconds", 600, 600, 1200, 1, 72000, "Until one level of exhaustion is gone.");
        CHARGE_SECONDS = number("chargeSeconds", 180, 180, 300, 1, 72000, "Until one charge of a wand or staff returns, when chargesReturn is COOLDOWNS.");
        COOLDOWNS_IN_FIGHTS = yes("cooldownsInFights", true, true, false, "Whether time also counts during a fight. When false all timers pause until it is over. Charges of wands and staffs never pause.");
        SHORT_RESTS_TOO = yes("shortRestsToo", true, true, true, "Short Rests still work and bring back what they always do, on top of the timers.");
        SLEEP_RESTORES_TOO = yes("sleepRestoresToo", false, false, false, "Sleeping through the night still is a Long Rest that brings back everything at once.");
        B.pop();

        B.comment("How weapons and spells work in a fight.").push("combat");
        WEAPON_DAMAGE_MODE = choice("weaponDamageMode", WeaponDamageMode.MODPACK_NATIVE, WeaponDamageMode.MODPACK_NATIVE, WeaponDamageMode.MODPACK_NATIVE,
                "MODPACK_NATIVE keeps the damage of weapons as Minecraft and other mods made them. AUTO_DICE_AVG rolls dice with the same average.");
        ABILITY_MOD_DAMAGE_SCALE = number("abilityModDamageScale", 1.0, 1.0, 1.0, 0.0, 5.0, "How much of Strength or Dexterity is added to weapon damage. 1.0 is the whole bonus.");
        SLOW_WEAPONS_HIT_HARDER = yes("slowWeaponsHitHarder", true, true, false, "Strength, Dexterity, Rage and similar bonuses count more on slow weapons and less on fast ones, so an axe or a bow gains as much from them as a sword does.");
        RESISTED_CANTRIPS_HURT = yes("resistedCantripsHurt", true, true, false, "A cantrip that is resisted still deals half damage. Other cantrips always hit here, so Sacred Flame and similar would fall behind.");
        SNEAK_ATTACK_BETWEEN = yes("sneakAttackBetween", true, true, false, "Sneak Attack deals half of its dice when it is used again before its wait is over. When false it does nothing until then.");
        CAST_COOLDOWN_TICKS = number("castCooldownTicks", 30, 30, 120, 0, 1200, "Wait between spells (20 = 1 second). Quick spells such as Shield, Healing Word and Misty Step ignore it. In the original rules you cast once per turn of 6 seconds.");
        DAMAGE_BREAKS_CONCENTRATION = yes("damageBreaksConcentration", true, true, true, "Taking damage can end the spell you concentrate on, unless you make a Constitution save.");
        PLAYERS_ARE_ALLIES = yes("playersAreAllies", true, true, false, "Magic leaves other players, their pets and their summoned creatures alone, unless that player and the caster hit each other in the last seconds. Turn it off for player against player, or for friendly fire.");
        PLAYERS_ARE_ASKED = yes("playersAreAsked", true, true, true, "Teleport, Raise Dead and Resurrection ask other players in the chat before they carry them away. When false they come along at once.");
        WIZARDS_LEARN_SPELLS = yes("wizardsLearnSpells", true, true, true, "Wizards write spells into a spellbook and prepare only from it. When false they can prepare any wizard spell.");
        B.pop();

        B.comment("What Armor Class does. It comes from Dexterity, classes, spells and feats. Worn armor and shields add nothing to it and protect as in plain Minecraft. Attacks are blows and shots of creatures; explosions, spells and everything in the damage tag dfwm_ttrpg:ignores_armor_class skip it.").push("armor");
        DAMAGE_PER_ARMOR_CLASS = number("damagePerArmorClass", 0.5, 0.5, 0.5, 0.0, 100.0, "Damage that each point of Armor Class takes off every attack. Raise it in packs whose monsters hit much harder.");
        ARMOR_CLASS_MOST_PERCENT = number("armorClassMostPercent", 75, 75, 75, 0, 100, "Armor Class never takes off more than this share of an attack, so weak monsters still hurt.");
        DISADVANTAGE_PERCENT = number("disadvantagePercent", 25, 25, 25, 0, 100, "Attacks on a character deal this much less damage when the attacker has disadvantage, and this much more when it has advantage.");
        PLAYERS_ROLL_TO_HIT = yes("playersRollToHit", false, false, true, "Weapon hits of characters roll a d20 against the Armor Class of the monster and can miss. When false every swing that connects hits.");
        B.pop();

        B.comment("What spells need besides slots.").push("materials");
        SPELLS_NEED_FOCUS = yes("spellsNeedFocus", true, true, true, "Many spells need a focus of the class or a component pouch in the hotbar or off hand. Items count through the item tags dfwm_ttrpg:focus/arcane, druidic, holy, musical and any.");
        SPELLS_COST_MATERIALS = yes("spellsCostMaterials", true, true, true, "Some spells need something precious, such as a diamond for Revivify. Files of spells can change what.");
        SCROLLS_NEED_TABLE = yes("scrollsNeedTable", true, true, true, "Writing a scroll, and learning a spell from one, takes a Scribe's Table. When false you can also write on the character sheet, and learn by sneaking while you read. Casting from a scroll works anywhere.");
        SCROLLS_CAN_FAIL = yes("scrollsCanFail", false, false, true, "Reading a scroll above your own spell level, or copying one into a spellbook, takes a check, and the scroll is lost when it fails.");
        SCROLL_COST_PERCENT = number("scrollCostPercent", 100, 100, 100, 0, 1000, "Experience levels to write a scroll, in percent: 2 for a level 1 spell up to 30 for level 9.");
        SCROLL_LOOT_CHANCE = number("scrollLootChance", 10, 10, 10, 0, 100, "Chance in percent that a treasure chest holds a spell scroll. Works for chests of other mods too, and not in villages.");
        B.pop();

        B.comment("Potions, wands and other magic items.").push("magicItems");
        MAGIC_ITEM_LOOT_CHANCE = number("magicItemLootChance", 8, 8, 8, 0, 100, "Chance in percent that a treasure chest holds a magic item out of the item tag dfwm_ttrpg:treasure. Works for chests of other mods too, and not in villages. 0 turns it off.");
        ATTUNEMENT_LIMIT = number("attunementLimit", 3, 3, 3, 0, 100, "How many strong magic items work for a character at once. With 0 there is no attunement, and all of them work.");
        CHARGES_RETURN_PERCENT = number("chargesReturnPercent", 100, 100, 100, 0, 1000, "How many charges wands and staffs get back each day, in percent. It only counts while chargesReturn is EACH_DAY.");
        B.pop();

        B.comment("What the world does to characters.").push("world");
        NIGHTS_WITHOUT_SLEEP = number("nightsWithoutSleep", 0, 3, 1, 0, 100, "After this many days without sleep each further day can add a level of exhaustion, unless you make a Constitution save. 0 turns it off.");
        EXHAUSTION_FROM_HUNGER_AND_COLD = yes("exhaustionFromHungerAndCold", true, true, true, "An empty stomach adds a level of exhaustion every minute, and freezing every 30 seconds, up to 5 levels.");
        B.pop();

        B.comment("How long a turn of the original rules is in Minecraft. Three numbers, because longer effects are fun and longer waits are not.").push("time");
        TURN_EFFECT_SECONDS = number("turnEffectSeconds", 12, 12, 6, 1, 120, "How long effects of one turn last, such as Action Surge, Reckless Attack or the Shield spell. Bursts of speed last half as long. Stuns and fear are not changed by it.");
        ONCE_PER_TURN_SECONDS = number("oncePerTurnSeconds", 1, 1, 6, 0, 120, "Wait between bonuses that work once per turn, such as Sneak Attack. In one second you swing about as often as in one turn of the original rules.");
        READY_AGAIN_SECONDS = number("readyAgainSeconds", 6, 6, 6, 0, 120, "Wait before a power without limited uses is ready again, such as Dash.");
        B.pop();

        B.comment("Getting healthy without magic.").push("health");
        FOOD_HEALING_LIMIT = number("foodHealingLimit", 50, 50, 0, 0, 100, "Food heals characters up to this share of their maximum hit points, but at least up to 10 unless it is 0. The rest comes from Hit Dice, magic, potions and sleep.");
        FOOD_HEALS_IN_FIGHTS = yes("foodHealsInFights", false, false, false, "Whether food also heals during a fight.");
        FOOD_HEALING_SPEED = number("foodHealingSpeed", 1.0, 1.0, 1.0, 0.0, 20.0, "Food heals a share of the maximum hit points, so large characters don't wait longer. This multiplies it.");
        FIGHT_SECONDS = number("fightSeconds", 10, 10, 10, 0, 600, "A fight is over when this many seconds passed without a hit and without an enemy hunting you.");
        SHORT_REST_SLOTS = number("shortRestSlots", 0, 25, 0, 0, 100, "Spell slots that come back with a Short Rest, for classes that only regain them with a Long Rest: slot levels in percent of the character level, up to level 5 slots.");
        B.pop();

        B.comment("Falling, resting and healing.").push("rests");
        ENABLE_DEATH_SAVES = yes("enableDeathSaves", true, true, true, "At 0 hit points you are downed and roll to stay alive. When false you die like in plain Minecraft, and another mod can do its own knock-out. Whoever is down at that moment gets up.");
        SECONDS_BETWEEN_DEATH_FAILURES = number("secondsBetweenDeathFailures", 3, 3, 0, 0, 60, "At most one failed death save in this many seconds, so a group of monsters doesn't kill a downed player at once. A single hit as large as the maximum hit points still kills.");
        HELP_UP_SECONDS = number("helpUpSeconds", 4, 4, 6, 0, 60, "Hold use on a downed player for this long to get them up with 1 hit point. 0 turns it off.");
        GIVE_UP_SECONDS = number("giveUpSeconds", 3, 3, 3, 0, 60, "A downed player who holds the use feature key (V) for this long gives up and dies. 0 turns it off.");
        SHORT_REST_SECONDS = number("shortRestSeconds", 6, 6, 60, 1, 3600, "How long to stand still for a Short Rest.");
        SHORT_REST_COOLDOWN_SECONDS = number("shortRestCooldownSeconds", 300, 300, 600, 0, 72000, "Wait between Short Rests.");
        LONG_REST_BED_SECONDS = number("longRestBedSeconds", 30, 30, 60, 5, 600, "Sleeping through the night is a Long Rest. When others keep the night from passing, this many seconds in bed count as one too. Species that don't sleep need half.");
        LONG_REST_COOLDOWN_SECONDS = number("longRestCooldownSeconds", 1200, 1200, 1200, 0, 72000, "Wait between Long Rests while the night doesn't pass (1200 = one Minecraft day). Sleeping through the night always counts.");
        B.pop();

        B.comment("Saving throws of monsters. Single monsters are set with files, see docs/modpacks.md.").push("monsters");
        MONSTER_SAVES = choice("monsterSaves", MonsterSaves.FILES, MonsterSaves.FILES, MonsterSaves.FILES,
                "FILES uses the files of packs, and works a bonus out from health, damage and speed where there is none. FIXED gives every monster the bonus below. OFF means spells always work fully; bosses still can't be controlled.");
        MONSTER_FIXED_SAVE = number("monsterFixedSave", 2, 2, 2, -10, 30, "The bonus of every monster when monsterSaves is FIXED.");
        MONSTER_SAVE_BONUS = number("monsterSaveBonus", 0, 0, 0, -20, 30, "Added to every saving throw of every monster. Raise it when spells are too reliable in your pack.");
        BOSS_HEALTH = number("bossHealth", 200, 200, 200, 0, 1000000, "Creatures with at least this much maximum health count as bosses that can't be held, charmed or turned into something else, even when no file or tag says so. Raise it in packs where ordinary monsters are this tough. 0 turns it off.");
        B.pop();

        B.comment("Numbers for the whole pack.").push("balance");
        HIT_POINTS = number("hitPoints", 1.0, 1.0, 1.0, 0.1, 20.0, "Multiplies the maximum hit points of characters.");
        SPELL_DAMAGE = number("spellDamage", 1.0, 1.0, 1.0, 0.0, 50.0, "Multiplies the damage of spells and powers.");
        HEALING = number("healing", 1.0, 1.0, 1.0, 0.0, 50.0, "Multiplies the healing of spells, powers, Hit Dice and the Potions of Healing.");
        SAVE_DIFFICULTY = number("saveDifficulty", 0, 0, 0, -20, 30, "Added to what others must roll against the spells and powers of characters.");
        B.pop();

        B.comment("Starting out and growing.").push("progression");
        GIVE_HANDBOOK = yes("giveHandbook", true, true, true, "Everyone gets the Adventurer's Handbook when they first join: a book to read about every class, subclass and spell. When false they have to craft it, out of a book and lapis lazuli.");
        MAX_LEVEL = number("levelCap", 20, 20, 20, 1, 20, "Highest character level.");
        LEVEL_UP_COST = number("levelUpCost", 5, 5, 5, 0, 100, "Minecraft experience levels per character level, up to 30 at once. With 5, reaching level 2 costs 5, level 3 costs 10, and level 7 and later cost 30.");
        B.pop();

        SERVER_SPEC = B.build();
    }

    private TtrpgConfig() {}

    private static String modes(Object balanced, Object adapted, Object original) {
        return balanced.equals(adapted) && adapted.equals(original) ? "" : "Game modes: balanced = " + balanced + ", adapted = " + adapted + ", original = " + original;
    }

    private static ForgeConfigSpec.Builder explain(String comment, String modes) {
        return modes.isEmpty() ? B.comment(comment) : B.comment(comment, modes);
    }

    private static Rule<Boolean> yes(String name, boolean balanced, boolean adapted, boolean original, String comment) {
        return new Rule<>(explain(comment, modes(balanced, adapted, original)).define(name, adapted), balanced, adapted, original, comment, null);
    }

    private static Rule<Integer> number(String name, int balanced, int adapted, int original, int min, int max, String comment) {
        return new Rule<>(explain(comment, modes(balanced, adapted, original)).defineInRange(name, adapted, min, max), balanced, adapted, original, comment, new Setting.Range(min, max));
    }

    private static Rule<Double> number(String name, double balanced, double adapted, double original, double min, double max, String comment) {
        return new Rule<>(explain(comment, modes(balanced, adapted, original)).defineInRange(name, adapted, min, max), balanced, adapted, original, comment, new Setting.Range(min, max));
    }

    private static <E extends Enum<E>> Rule<E> choice(String name, E balanced, E adapted, E original, String comment) {
        return new Rule<>(explain(comment, modes(balanced, adapted, original)).defineEnum(name, adapted), balanced, adapted, original, comment, null);
    }

    // --- Game modes ---

    public static List<Rule<?>> rules() {
        return List.copyOf(RULES);
    }

    /** Changes every rule the modes disagree about. The rest, such as the numbers for the whole pack, stays as it is. @return how many were different */
    public static int use(GameMode mode) {
        Map<Rule<?>, Object> changes = new LinkedHashMap<>();
        for (Rule<?> r : RULES) if (r.hasModes() && !r.get().equals(r.in(mode))) changes.put(r, r.in(mode));
        write(changes);
        return changes.size();
    }

    public static boolean hasLongRests() {
        return Arrays.stream(Recovers.values()).anyMatch(Recovers::onLongRest);
    }

    public static boolean hasShortRests() {
        return Arrays.stream(Recovers.values()).anyMatch(Recovers::onShortRest);
    }

    /** Null when there is none by that name. */
    public static Rule<?> rule(String name) {
        for (Rule<?> r : RULES) if (r.name().equals(name)) return r;
        return null;
    }

    /** Writes several rules at once. The values must come from {@link Setting#read}. */
    public static void change(Map<Rule<?>, Object> changes) {
        write(changes);
    }

    /** What the settings file of this world holds, comments included. */
    public static String fileText() {
        synchronized (RULES) {
            return TomlFormat.instance().createWriter().writeToString(file);
        }
    }

    /** All values as text, to send to players. */
    public static Map<String, String> written() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Rule<?> r : RULES) out.put(r.name(), r.get().toString());
        return out;
    }

    /** What the server says its rules are now. This game's own files stay as they are. */
    public static void accept(Map<String, String> fromServer) {
        for (Rule<?> r : RULES) {
            Object value = r.read(fromServer.getOrDefault(r.name(), ""));
            if (value != null) r.keep(value);
        }
    }

    private static final int TRIES = 5;
    private static Config file;

    /** After Forge has read the file: at the start of a world, after a change by hand, and on joining a server. */
    public static void onFileRead(ModConfigEvent event) {
        if (event.getConfig().getSpec() != SERVER_SPEC || event instanceof ModConfigEvent.Unloading) return;
        synchronized (RULES) {
            file = event.getConfig().getConfigData();
            RULES.forEach(Rule::read);
        }
    }

    /**
     * Writes all changes at once. Saving line by line lets Forge read a half-changed file and put old values back.
     * It is tried again when an older reading got in between, or when a virus scanner holds the file for a moment.
     */
    private static void write(Map<Rule<?>, Object> changes) {
        if (changes.isEmpty() || !SERVER_SPEC.isLoaded()) return;
        synchronized (RULES) {
            changes.forEach(Rule::keep);
            for (int i = 0; i < TRIES; i++) {
                if (i > 0) LockSupport.parkNanos(50_000_000);
                if (saved(changes)) return;
            }
        }
        TtrpgMod.LOGGER.error("Could not write the settings file. The new rules count until it is read again.");
    }

    private static boolean saved(Map<Rule<?>, Object> changes) {
        for (Map.Entry<Rule<?>, Object> change : changes.entrySet()) {
            Config section = file.get(change.getKey().section());
            if (section == null) return false; // the file is being read right now
            section.set(change.getKey().name(), change.getValue()); // the file itself would save after every line
        }
        try {
            SERVER_SPEC.save();
        } catch (WritingException e) {
            return false;
        }
        SERVER_SPEC.afterReload();
        return changes.entrySet().stream().allMatch(c -> c.getKey().holds(c.getValue()));
    }

    /** The mode that is in use, or null when some lines were changed by hand. */
    public static GameMode current() {
        for (GameMode mode : GameMode.values()) if (RULES.stream().filter(Rule::hasModes).allMatch(r -> r.get().equals(r.in(mode)))) return mode;
        return null;
    }

    public static String title(GameMode mode) {
        return mode == null ? "your own mix" : mode.name().toLowerCase(Locale.ROOT);
    }

    /** Minecraft experience levels needed to advance from this character level. */
    public static int levelUpCost(int currentLevel) {
        return Math.min(30, currentLevel * LEVEL_UP_COST.get());
    }
}
