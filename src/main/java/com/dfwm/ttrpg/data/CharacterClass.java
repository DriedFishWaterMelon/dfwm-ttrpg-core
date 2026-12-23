package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static com.dfwm.ttrpg.rules.Ability.CHA;
import static com.dfwm.ttrpg.rules.Ability.CON;
import static com.dfwm.ttrpg.rules.Ability.DEX;
import static com.dfwm.ttrpg.rules.Ability.INT;
import static com.dfwm.ttrpg.rules.Ability.STR;
import static com.dfwm.ttrpg.rules.Ability.WIS;

/**
 * A class with its numbers: ours are the 12 of the free 5E rules (SRD 5.2), and files can change them or add more.
 * What a class can do at each level is in {@link Feature}. There is only ever one object per class, so compare with ==.
 */
public final class CharacterClass {
    public enum Caster { NONE, HALF, FULL, PACT }

    /** The heaviest armor a class is trained in. */
    public enum Armor { NONE, LIGHT, MEDIUM, HEAVY }

    /**
     * @param skills     names with spaces between them, or empty for all
     * @param masteries  how many at each level, as are cantrips, prepared and expertise
     * @param spellLists other classes whose spells it can learn
     */
    record Numbers(String displayName, String icon, int hitDie, int[] suggestedScores, Ability primaryAbility, Ability magicAbility, Caster caster, Armor armor, boolean shields, int skillChoiceCount,
                   String skills, List<Ability> saves, int[] masteries, int[] cantrips, int[] prepared, int[] expertise, int[] abilityBonusLevels, int subclassLevel, Set<String> spellLists, String difficulty,
                   String description) {}

    private static final Map<String, CharacterClass> BUILT_IN = new LinkedHashMap<>();
    /** Every class anyone ever added since the game started, so that a class that comes back is the same object. */
    private static final Map<String, CharacterClass> SEEN = new ConcurrentHashMap<>();
    private static volatile Map<String, CharacterClass> added = Map.of();

    public static final CharacterClass BARBARIAN = builtIn("BARBARIAN", new Numbers("Barbarian", "barbarian", 12, s(15, 13, 14, 8, 12, 10), STR, null, Caster.NONE, Armor.MEDIUM, true, 2,
            "ANIMAL_HANDLING ATHLETICS INTIMIDATION NATURE PERCEPTION SURVIVAL", List.of(STR, CON), table("1 2 4 3 10 4"), table(""), table(""), table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Easy to play",
            "A furious warrior. Rage halves the blows you take and makes yours hit harder."));
    public static final CharacterClass BARD = builtIn("BARD", new Numbers("Bard", "bard", 8, s(8, 14, 12, 13, 10, 15), CHA, CHA, Caster.FULL, Armor.LIGHT, false, 3,
            "", List.of(DEX, CHA), table(""), table("1 2 4 3 10 4"), Rules5e.PREPARED_FULL, table("2 2 9 4"),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Medium difficulty",
            "A magical performer. Inspires allies, charms enemies and knows a little of everything."));
    public static final CharacterClass CLERIC = builtIn("CLERIC", new Numbers("Cleric", "cleric", 8, s(14, 8, 13, 10, 15, 12), WIS, WIS, Caster.FULL, Armor.MEDIUM, true, 2,
            "HISTORY INSIGHT MEDICINE PERSUASION RELIGION", List.of(WIS, CHA), table(""), table("1 3 4 4 10 5"), Rules5e.PREPARED_FULL, table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Medium difficulty",
            "A divine spellcaster. Heals and protects allies, burns foes with holy light, and turns undead."));
    public static final CharacterClass DRUID = builtIn("DRUID", new Numbers("Druid", "druid", 8, s(8, 12, 14, 13, 15, 10), WIS, WIS, Caster.FULL, Armor.LIGHT, true, 2,
            "ARCANA ANIMAL_HANDLING INSIGHT MEDICINE NATURE PERCEPTION RELIGION SURVIVAL", List.of(INT, WIS), table(""), table("1 2 4 3 10 4"), Rules5e.PREPARED_FULL, table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Hard to play",
            "A keeper of nature. Calls storms and roots, heals, and turns into animals."));
    public static final CharacterClass FIGHTER = builtIn("FIGHTER", new Numbers("Fighter", "fighter", 10, s(15, 14, 13, 8, 10, 12), STR, null, Caster.NONE, Armor.HEAVY, true, 2,
            "ACROBATICS ANIMAL_HANDLING ATHLETICS HISTORY INSIGHT INTIMIDATION PERSUASION PERCEPTION SURVIVAL", List.of(STR, CON), table("1 3 4 4 10 5 16 6"), table(""), table(""), table(""),
            new int[]{4, 6, 8, 12, 14, 16, 19}, 3, Set.of(), "Easy to play",
            "A master of weapons and armor. Tough, with the most attacks, a self-heal and bursts of speed."));
    public static final CharacterClass MONK = builtIn("MONK", new Numbers("Monk", "monk", 8, s(12, 15, 13, 10, 14, 8), DEX, WIS, Caster.NONE, Armor.NONE, false, 2,
            "ACROBATICS ATHLETICS HISTORY INSIGHT RELIGION STEALTH", List.of(STR, DEX), table(""), table(""), table(""), table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Medium difficulty",
            "A martial artist. Fights best with bare hands and no armor, very fast, and can stun."));
    public static final CharacterClass PALADIN = builtIn("PALADIN", new Numbers("Paladin", "paladin", 10, s(15, 10, 13, 8, 12, 14), STR, CHA, Caster.HALF, Armor.HEAVY, true, 2,
            "ATHLETICS INSIGHT INTIMIDATION MEDICINE PERSUASION RELIGION", List.of(WIS, CHA), table("1 2"), table(""), Rules5e.PREPARED_HALF, table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Medium difficulty",
            "A holy knight. Heavy armor, healing hands, and smites that burst with light."));
    public static final CharacterClass RANGER = builtIn("RANGER", new Numbers("Ranger", "ranger", 10, s(12, 15, 13, 8, 14, 10), DEX, WIS, Caster.HALF, Armor.MEDIUM, true, 3,
            "ANIMAL_HANDLING ATHLETICS INSIGHT INVESTIGATION NATURE PERCEPTION STEALTH SURVIVAL", List.of(STR, DEX), table("1 2"), table(""), Rules5e.PREPARED_HALF, table("2 1 9 3"),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Medium difficulty",
            "A hunter of the wild. Marks one prey and brings it down with bow or blade."));
    public static final CharacterClass ROGUE = builtIn("ROGUE", new Numbers("Rogue", "rogue", 8, s(12, 15, 13, 14, 10, 8), DEX, null, Caster.NONE, Armor.LIGHT, false, 4,
            "ACROBATICS ATHLETICS DECEPTION INSIGHT INTIMIDATION INVESTIGATION PERCEPTION PERSUASION SLEIGHT_OF_HAND STEALTH", List.of(DEX, INT), table("1 2"), table(""), table(""), table("1 2 6 4"),
            new int[]{4, 8, 10, 12, 16, 19}, 3, Set.of(), "Medium difficulty",
            "Quick and precise. Strikes hard from hiding or beside an ally, and slips away again."));
    public static final CharacterClass SORCERER = builtIn("SORCERER", new Numbers("Sorcerer", "sorcerer", 6, s(10, 13, 14, 8, 12, 15), CHA, CHA, Caster.FULL, Armor.NONE, false, 2,
            "ARCANA DECEPTION INSIGHT INTIMIDATION PERSUASION RELIGION", List.of(CON, CHA), table(""), table("1 4 4 5 10 6"), sorcerer(), table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Hard to play",
            "Born with magic. Few spells, but bends them: faster, farther, stronger, or two at once."));
    public static final CharacterClass WARLOCK = builtIn("WARLOCK", new Numbers("Warlock", "warlock", 8, s(8, 14, 13, 12, 10, 15), CHA, CHA, Caster.PACT, Armor.LIGHT, false, 2,
            "ARCANA DECEPTION HISTORY INTIMIDATION INVESTIGATION NATURE RELIGION", List.of(WIS, CHA), table(""), table("1 2 4 3 10 4"), Rules5e.PREPARED_PACT, table(""),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Medium difficulty",
            "Has a pact with a dark power. Few spell slots, but all strong, and a Short Rest brings them back."));
    public static final CharacterClass WIZARD = builtIn("WIZARD", new Numbers("Wizard", "wizard", 6, s(8, 12, 13, 15, 14, 10), INT, INT, Caster.FULL, Armor.NONE, false, 2,
            "ARCANA HISTORY INSIGHT INVESTIGATION MEDICINE NATURE RELIGION", List.of(INT, WIS), table(""), table("1 3 4 4 10 5"), Rules5e.PREPARED_WIZARD, table("2 1"),
            Rules5e.ASI_LEVELS, 3, Set.of(), "Hard to play",
            "Studies magic. Fragile, but has the most spells: fire, force, frost and control."));

    private final String name;
    private final Numbers original;
    private volatile Numbers now;
    private volatile Set<Skill> skillChoices;

    private CharacterClass(String name, Numbers numbers) {
        this.name = name;
        this.original = numbers;
        set(numbers);
    }

    private static CharacterClass builtIn(String name, Numbers numbers) {
        CharacterClass c = new CharacterClass(name, numbers);
        BUILT_IN.put(name, c);
        return c;
    }

    private static int[] s(int... scores) {
        return scores;
    }

    /** @param plan "level number level number ...", rising */
    static int[] table(String plan) {
        int[] out = new int[20];
        String[] words = plan.isEmpty() ? new String[0] : plan.split(" ");
        for (int i = 0; i < words.length; i += 2) Arrays.fill(out, Integer.parseInt(words[i]) - 1, 20, Integer.parseInt(words[i + 1]));
        return out;
    }

    private static int[] sorcerer() {
        int[] out = Rules5e.PREPARED_FULL.clone();
        out[0] = 2;
        out[1] = 4;
        return out;
    }

    // --- The list ---

    public static Collection<CharacterClass> values() {
        List<CharacterClass> out = new ArrayList<>(BUILT_IN.values());
        out.addAll(added.values());
        return out;
    }

    /** By name, or null. Ours are written like FIGHTER, those of addons like example:witch. */
    public static CharacterClass get(String name) {
        CharacterClass c = BUILT_IN.get(name);
        return c != null ? c : added.get(name);
    }

    /** What a file calls a class: "fighter", "dfwm_ttrpg:fighter" or "example:witch". Null when there is none. */
    public static CharacterClass byId(String id) {
        String ours = id.startsWith("dfwm_ttrpg:") ? id.substring(11) : id;
        CharacterClass c = ours.contains(":") ? null : BUILT_IN.get(ours.toUpperCase(Locale.ROOT));
        return c != null ? c : added.get(id);
    }

    /** Takes over what the files say. Classes without a file go back to normal. */
    static void setFromFiles(Map<String, Numbers> files) {
        Map<String, CharacterClass> more = new LinkedHashMap<>();
        for (CharacterClass c : BUILT_IN.values()) c.set(files.getOrDefault(c.id(), c.original));
        files.forEach((id, numbers) -> {
            if (id.startsWith("dfwm_ttrpg:")) return;
            CharacterClass c = SEEN.computeIfAbsent(id, i -> new CharacterClass(i, numbers));
            c.set(numbers);
            more.put(id, c);
        });
        added = Collections.unmodifiableMap(more);
    }

    static Numbers originalOf(String id) {
        for (CharacterClass c : BUILT_IN.values()) if (c.id().equals(id)) return c.original;
        return null;
    }

    private void set(Numbers n) {
        skillChoices = n.skills.isEmpty() ? EnumSet.allOf(Skill.class) : Arrays.stream(n.skills.split(" ")).map(Skill::valueOf).collect(Collectors.toCollection(() -> EnumSet.noneOf(Skill.class)));
        now = n;
    }

    // --- Reading ---

    /** How characters remember it. */
    public String name() {
        return name;
    }

    /** With its namespace, the way files write it. */
    public String id() {
        return name.contains(":") ? name : "dfwm_ttrpg:" + name.toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return name;
    }

    public String getIcon() {
        return now.icon;
    }

    public String getDisplayName() {
        return now.displayName;
    }

    public int getHitDie() {
        return now.hitDie;
    }

    /** The suggested Standard Array for this class, in STR..CHA order. */
    public int[] getSuggestedScores() {
        return now.suggestedScores.clone();
    }

    public Ability getPrimaryAbility() {
        return now.primaryAbility;
    }

    /** What spells and features that ask for a save are based on, or null. */
    public Ability getMagicAbility() {
        return now.magicAbility;
    }

    public Caster getCaster() {
        return now.caster;
    }

    public boolean castsSpells() {
        return now.caster != Caster.NONE;
    }

    /** This class and the others whose spells it can learn. */
    public Set<CharacterClass> spellLists() {
        Set<CharacterClass> out = new LinkedHashSet<>(Set.of(this));
        for (String id : now.spellLists) if (byId(id) != null) out.add(byId(id));
        return out;
    }

    public Armor getArmor() {
        return now.armor;
    }

    public boolean usesShields() {
        return now.shields;
    }

    public Set<Ability> getSavingThrowProficiencies() {
        return new LinkedHashSet<>(now.saves);
    }

    public int getSkillChoiceCount() {
        return now.skillChoiceCount;
    }

    public Set<Skill> getSkillChoices() {
        return skillChoices;
    }

    public int getSubclassLevel() {
        return now.subclassLevel;
    }

    public String getDifficulty() {
        return now.difficulty;
    }

    public String getDescription() {
        return now.description;
    }

    public int weaponMasteryCount(int level) {
        return now.masteries[level - 1];
    }

    public int cantripCount(int level) {
        return now.cantrips[level - 1];
    }

    public int preparedCount(int level) {
        return now.prepared[level - 1];
    }

    /** How many skills get double the training bonus. */
    public int expertiseCount(int level) {
        return now.expertise[level - 1];
    }

    public int[] slots(int level) {
        return switch (now.caster) {
            case NONE -> new int[9];
            case FULL -> Rules5e.fullCasterSlots(level);
            case HALF -> Rules5e.fullCasterSlots((level + 1) / 2);
            case PACT -> Rules5e.pactSlots(level);
        };
    }

    /** The highest spell level this class can prepare. */
    public int maxSpellLevel(int level) {
        int[] slots = slots(level);
        for (int i = 9; i > 0; i--) if (slots[i - 1] > 0) return i;
        return 0;
    }

    public int[] abilityBonusLevels() {
        return now.abilityBonusLevels;
    }
}
