package com.dfwm.ttrpg.config;

import com.dfwm.ttrpg.TtrpgMod;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.io.WritingException;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

/**
 * Every rule that Minecraft made us change is a setting here, with a value for each of the three ready-made sets.
 * {@code /ttrpg rules <set>} writes a whole set into the file; afterwards each line can still be changed on its own.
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

    /** The ready-made sets of rules. */
    public enum Closeness { ORIGINAL, ADAPTED, LIGHT }

    /**
     * One setting. {@link #get} works before the file is loaded too, with the adapted value.
     * It keeps its own copy: Forge reads the file again on another thread and empties the settings while it does.
     */
    public static final class Rule<T> {
        private final ForgeConfigSpec.ConfigValue<T> value;
        private final T original;
        private final T adapted;
        private final T light;
        private volatile T now;

        private Rule(ForgeConfigSpec.ConfigValue<T> value, T original, T adapted, T light) {
            this.value = value;
            this.original = original;
            this.adapted = adapted;
            this.light = light;
            this.now = adapted;
            RULES.add(this);
        }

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

        public String name() {
            return value.getPath().get(value.getPath().size() - 1);
        }

        public String section() {
            return value.getPath().get(0);
        }

        public T in(Closeness set) {
            return switch (set) {
                case ORIGINAL -> original;
                case ADAPTED -> adapted;
                case LIGHT -> light;
            };
        }

        /** Whether the ready-made sets disagree about it. */
        public boolean isAdapted() {
            return !original.equals(adapted) || !adapted.equals(light);
        }
    }

    private static final List<Rule<?>> RULES = new ArrayList<>();
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();

    // --- Whole systems ---

    public static final Rule<Boolean> ARMOR_CLASS;
    public static final Rule<Boolean> RESTS;
    public static final Rule<Integer> MINUTES_WITHOUT_RESTS;
    public static final Rule<Boolean> EXHAUSTION;
    public static final Rule<Boolean> CLASSES_CHANGE_HEALTH;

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
    public static final Rule<Boolean> SCROLLS_CAN_FAIL;
    public static final Rule<Integer> SCROLL_COST_PERCENT;
    public static final Rule<Integer> SCROLL_LOOT_CHANCE;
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

    public static final Rule<Integer> MAX_LEVEL;
    public static final Rule<Integer> LEVEL_UP_COST;

    public static final ForgeConfigSpec SERVER_SPEC;

    static {
        B.comment("Switches for whole systems, for packs in which another mod does the same job. More of them are elsewhere: enableDeathSaves for falling, spellsNeedFocus and spellsCostMaterials for components, monsterSaves for the saves of monsters.").push("systems");
        ARMOR_CLASS = yes("armorClass", true, true, true, "When false Armor Class does nothing. Worn armor always protects as in plain Minecraft.");
        RESTS = yes("rests", true, true, true, "When false there are no Short and Long Rests. Sleeping changes nothing, and spell slots and uses return by themselves.");
        MINUTES_WITHOUT_RESTS = number("minutesWithoutRests", 10, 10, 10, 1, 1200, "When rests is false: slots and uses all return this many minutes after the last time, outside of fights.");
        EXHAUSTION = yes("exhaustion", true, true, true, "When false nobody is ever exhausted.");
        CLASSES_CHANGE_HEALTH = yes("classesChangeHealth", true, true, true, "When false everyone keeps the 20 hit points of Minecraft at every level, times hitPoints below. Spells such as Aid still add some.");
        B.pop();

        B.comment("How weapons and spells work in a fight.").push("combat");
        WEAPON_DAMAGE_MODE = choice("weaponDamageMode", WeaponDamageMode.MODPACK_NATIVE, WeaponDamageMode.MODPACK_NATIVE, WeaponDamageMode.MODPACK_NATIVE,
                "MODPACK_NATIVE keeps the damage of weapons as Minecraft and other mods made them. AUTO_DICE_AVG rolls dice with the same average.");
        ABILITY_MOD_DAMAGE_SCALE = number("abilityModDamageScale", 1.0, 1.0, 1.0, 0.0, 5.0, "How much of Strength or Dexterity is added to weapon damage. 1.0 is the whole bonus.");
        SLOW_WEAPONS_HIT_HARDER = yes("slowWeaponsHitHarder", false, true, true, "Strength, Dexterity, Rage and similar bonuses count more on slow weapons and less on fast ones, so an axe or a bow gains as much from them as a sword does.");
        RESISTED_CANTRIPS_HURT = yes("resistedCantripsHurt", false, true, true, "A cantrip that is resisted still deals half damage. Other cantrips always hit here, so Sacred Flame and similar would fall behind.");
        SNEAK_ATTACK_BETWEEN = yes("sneakAttackBetween", false, true, true, "Sneak Attack deals half of its dice when it is used again before its wait is over. When false it does nothing until then.");
        CAST_COOLDOWN_TICKS = number("castCooldownTicks", 120, 30, 20, 0, 1200, "Wait between spells (20 = 1 second). Quick spells such as Shield, Healing Word and Misty Step ignore it. In the original rules you cast once per turn of 6 seconds.");
        DAMAGE_BREAKS_CONCENTRATION = yes("damageBreaksConcentration", true, true, false, "Taking damage can end the spell you concentrate on, unless you make a Constitution save.");
        PLAYERS_ARE_ALLIES = yes("playersAreAllies", false, true, true, "Magic leaves other players, their pets and their summoned creatures alone, unless that player and the caster hit each other in the last seconds. Turn it off for player against player, or for friendly fire.");
        PLAYERS_ARE_ASKED = yes("playersAreAsked", true, true, true, "Teleport, Raise Dead and Resurrection ask other players in the chat before they carry them away. When false they come along at once.");
        WIZARDS_LEARN_SPELLS = yes("wizardsLearnSpells", true, true, false, "Wizards write spells into a spellbook and prepare only from it. When false they can prepare any wizard spell.");
        B.pop();

        B.comment("What Armor Class does. It comes from Dexterity, classes, spells and feats. Worn armor and shields add nothing to it and protect as in plain Minecraft. Attacks are blows and shots of creatures; explosions, spells and everything in the damage tag dfwm_ttrpg:ignores_armor_class skip it.").push("armor");
        DAMAGE_PER_ARMOR_CLASS = number("damagePerArmorClass", 0.5, 0.5, 0.5, 0.0, 100.0, "Damage that each point of Armor Class takes off every attack. Raise it in packs whose monsters hit much harder.");
        ARMOR_CLASS_MOST_PERCENT = number("armorClassMostPercent", 75, 75, 75, 0, 100, "Armor Class never takes off more than this share of an attack, so weak monsters still hurt.");
        DISADVANTAGE_PERCENT = number("disadvantagePercent", 25, 25, 25, 0, 100, "Attacks on a character deal this much less damage when the attacker has disadvantage, and this much more when it has advantage.");
        PLAYERS_ROLL_TO_HIT = yes("playersRollToHit", true, false, false, "Weapon hits of characters roll a d20 against the Armor Class of the monster and can miss. When false every swing that connects hits.");
        B.pop();

        B.comment("What spells need besides slots.").push("materials");
        SPELLS_NEED_FOCUS = yes("spellsNeedFocus", true, true, false, "Many spells need a focus of the class or a component pouch in the hotbar or off hand. Items count through the item tags dfwm_ttrpg:focus/arcane, druidic, holy, musical and any.");
        SPELLS_COST_MATERIALS = yes("spellsCostMaterials", true, true, false, "Some spells need something precious, such as a diamond for Revivify. Files of spells can change what.");
        SCROLLS_CAN_FAIL = yes("scrollsCanFail", true, false, false, "Reading a scroll above your own spell level, or copying one into a spellbook, takes a check, and the scroll is lost when it fails.");
        SCROLL_COST_PERCENT = number("scrollCostPercent", 100, 100, 50, 0, 1000, "Experience levels to write a scroll, in percent: 2 for a level 1 spell up to 30 for level 9.");
        SCROLL_LOOT_CHANCE = number("scrollLootChance", 10, 10, 10, 0, 100, "Chance in percent that a treasure chest holds a spell scroll. Works for chests of other mods too, and not in villages.");
        B.pop();

        B.comment("What the world does to characters.").push("world");
        NIGHTS_WITHOUT_SLEEP = number("nightsWithoutSleep", 1, 3, 0, 0, 100, "After this many days without sleep each further day can add a level of exhaustion, unless you make a Constitution save. 0 turns it off.");
        EXHAUSTION_FROM_HUNGER_AND_COLD = yes("exhaustionFromHungerAndCold", true, true, false, "An empty stomach adds a level of exhaustion every minute, and freezing every 30 seconds, up to 5 levels.");
        B.pop();

        B.comment("How long a turn of the original rules is in Minecraft. Three numbers, because longer effects are fun and longer waits are not.").push("time");
        TURN_EFFECT_SECONDS = number("turnEffectSeconds", 6, 12, 12, 1, 120, "How long effects of one turn last, such as Action Surge, Reckless Attack or the Shield spell. Bursts of speed last half as long. Stuns and fear are not changed by it.");
        ONCE_PER_TURN_SECONDS = number("oncePerTurnSeconds", 6, 1, 1, 0, 120, "Wait between bonuses that work once per turn, such as Sneak Attack. In one second you swing about as often as in one turn of the original rules.");
        READY_AGAIN_SECONDS = number("readyAgainSeconds", 6, 6, 4, 0, 120, "Wait before a power without limited uses is ready again, such as Dash.");
        B.pop();

        B.comment("Getting healthy without magic.").push("health");
        FOOD_HEALING_LIMIT = number("foodHealingLimit", 0, 50, 100, 0, 100, "Food heals characters up to this share of their maximum hit points, but at least up to 10 unless it is 0. The rest comes from Hit Dice, magic, potions and sleep.");
        FOOD_HEALS_IN_FIGHTS = yes("foodHealsInFights", false, false, true, "Whether food also heals during a fight.");
        FOOD_HEALING_SPEED = number("foodHealingSpeed", 1.0, 1.0, 1.0, 0.0, 20.0, "Food heals a share of the maximum hit points, so large characters don't wait longer. This multiplies it.");
        FIGHT_SECONDS = number("fightSeconds", 10, 10, 10, 0, 600, "A fight is over when this many seconds passed without a hit and without an enemy hunting you.");
        SHORT_REST_SLOTS = number("shortRestSlots", 0, 25, 50, 0, 100, "Spell slots that come back with a Short Rest, for classes that only regain them with a Long Rest: slot levels in percent of the character level, up to level 5 slots.");
        B.pop();

        B.comment("Falling, resting and healing.").push("rests");
        ENABLE_DEATH_SAVES = yes("enableDeathSaves", true, true, false, "At 0 hit points you are downed and roll to stay alive. When false you die like in plain Minecraft.");
        SECONDS_BETWEEN_DEATH_FAILURES = number("secondsBetweenDeathFailures", 0, 3, 3, 0, 60, "At most one failed death save in this many seconds, so a group of monsters doesn't kill a downed player at once. A single hit as large as the maximum hit points still kills.");
        HELP_UP_SECONDS = number("helpUpSeconds", 6, 4, 2, 0, 60, "Hold use on a downed player for this long to get them up with 1 hit point. 0 turns it off.");
        SHORT_REST_SECONDS = number("shortRestSeconds", 60, 6, 3, 1, 3600, "How long to stand still for a Short Rest.");
        SHORT_REST_COOLDOWN_SECONDS = number("shortRestCooldownSeconds", 600, 300, 120, 0, 72000, "Wait between Short Rests.");
        LONG_REST_BED_SECONDS = number("longRestBedSeconds", 60, 30, 10, 5, 600, "Sleeping through the night is a Long Rest. When others keep the night from passing, this many seconds in bed count as one too. Species that don't sleep need half.");
        LONG_REST_COOLDOWN_SECONDS = number("longRestCooldownSeconds", 1200, 1200, 600, 0, 72000, "Wait between Long Rests while the night doesn't pass (1200 = one Minecraft day). Sleeping through the night always counts.");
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
        HEALING = number("healing", 1.0, 1.0, 1.0, 0.0, 50.0, "Multiplies the healing of spells, powers and Hit Dice.");
        SAVE_DIFFICULTY = number("saveDifficulty", 0, 0, 0, -20, 30, "Added to what others must roll against the spells and powers of characters.");
        B.pop();

        B.comment("Character levels.").push("progression");
        MAX_LEVEL = number("levelCap", 20, 20, 20, 1, 20, "Highest character level.");
        LEVEL_UP_COST = number("levelUpCost", 5, 5, 3, 0, 100, "Minecraft experience levels per character level, up to 30 at once. With 5, reaching level 2 costs 5, level 3 costs 10, and level 7 and later cost 30.");
        B.pop();

        SERVER_SPEC = B.build();
    }

    private TtrpgConfig() {}

    private static String sets(Object original, Object adapted, Object light) {
        return original.equals(adapted) && adapted.equals(light) ? "" : "Sets: original = " + original + ", adapted = " + adapted + ", light = " + light;
    }

    private static ForgeConfigSpec.Builder explain(String comment, String sets) {
        return sets.isEmpty() ? B.comment(comment) : B.comment(comment, sets);
    }

    private static Rule<Boolean> yes(String name, boolean original, boolean adapted, boolean light, String comment) {
        return new Rule<>(explain(comment, sets(original, adapted, light)).define(name, adapted), original, adapted, light);
    }

    private static Rule<Integer> number(String name, int original, int adapted, int light, int min, int max, String comment) {
        return new Rule<>(explain(comment, sets(original, adapted, light)).defineInRange(name, adapted, min, max), original, adapted, light);
    }

    private static Rule<Double> number(String name, double original, double adapted, double light, double min, double max, String comment) {
        return new Rule<>(explain(comment, sets(original, adapted, light)).defineInRange(name, adapted, min, max), original, adapted, light);
    }

    private static <E extends Enum<E>> Rule<E> choice(String name, E original, E adapted, E light, String comment) {
        return new Rule<>(explain(comment, sets(original, adapted, light)).defineEnum(name, adapted), original, adapted, light);
    }

    // --- Sets ---

    public static List<Rule<?>> rules() {
        return List.copyOf(RULES);
    }

    /** Changes every rule the sets disagree about. The rest, such as the numbers for the whole pack, stays as it is. @return how many were different */
    public static int use(Closeness set) {
        Map<Rule<?>, Object> changes = new LinkedHashMap<>();
        for (Rule<?> r : RULES) if (r.isAdapted() && !r.get().equals(r.in(set))) changes.put(r, r.in(set));
        write(changes);
        return changes.size();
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

    /** The set that is in use, or null when some lines were changed by hand. */
    public static Closeness current() {
        for (Closeness set : Closeness.values()) if (RULES.stream().filter(Rule::isAdapted).allMatch(r -> r.get().equals(r.in(set)))) return set;
        return null;
    }

    public static String title(Closeness set) {
        return set == null ? "your own mix" : set.name().toLowerCase(Locale.ROOT);
    }

    /** Minecraft experience levels needed to advance from this character level. */
    public static int levelUpCost(int currentLevel) {
        return Math.min(30, currentLevel * LEVEL_UP_COST.get());
    }
}
