package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Everything the player decided about a character. All proficiencies, feats and spells are worked out from it,
 * so changing a decision can't leave stale leftovers behind. Species, background and class are null until chosen.
 */
public final class CharacterBuild {
    public SpeciesDef species;
    public BackgroundDef background;
    public CharacterClass clazz;
    public int level = 1;
    /** Whether Goggles of Night are on. Follows what the player wears. */
    public boolean goggles;
    public int[] scores = {8, 8, 8, 8, 8, 8};
    /** The ability point that comes with an epic boon. */
    private static final String EPIC = "level19.asi";

    private final Map<String, List<String>> picks = new LinkedHashMap<>();

    /** The choices that teach skills. When two offer the same skill, the earlier one keeps it. */
    static final List<String> SKILL_CHOICES = List.of("species.skill", "species.feat_skills", "class.skills", "class.extra_skills", "class.lesson_skills");

    // --- Picks ---

    public List<String> picks(String choiceId) {
        return picks.getOrDefault(choiceId, List.of());
    }

    public void setPicks(String choiceId, List<String> chosen) {
        known = null;
        if (chosen.isEmpty()) picks.remove(choiceId);
        else picks.put(choiceId, List.copyOf(chosen));
    }

    private String pick(String choiceId) {
        List<String> p = picks(choiceId);
        return p.isEmpty() ? "" : p.get(0);
    }

    private boolean picked(String choiceId, String option) {
        return picks(choiceId).contains(option);
    }

    public Set<String> choiceIdsWithPicks() {
        return Set.copyOf(picks.keySet());
    }

    // --- Spellbook ---

    /** Spells written into the spellbook from scrolls, on top of what each level teaches. */
    private final Set<String> learned = new LinkedHashSet<>();

    public boolean usesSpellbook() {
        return has("spellbook") && TtrpgConfig.WIZARDS_LEARN_SPELLS.get();
    }

    public Set<String> learned() {
        return learned;
    }

    /** Everything a character with a spellbook may prepare. */
    public Set<String> spellbook() {
        Set<String> out = new LinkedHashSet<>(picks("class.spellbook"));
        out.addAll(learned);
        return out;
    }

    // --- Features ---

    /** Everything worked out from class, subclass, species and level, until one of them changes. */
    private record Known(CharacterClass clazz, SpeciesDef species, BackgroundDef background, List<String> feat, int level, int content, List<Feature> features, List<Feature> feats, Set<String> ids, List<Perks.ChoicePerk> questions, List<Perk> perks) {}

    private Known known;

    private Known known() {
        Known k = known;
        if (k != null && k.clazz == clazz && k.species == species && k.background == background && k.level == level && k.content == Content.version()
                && k.feat.equals(featPicks())) return k;
        List<Feature> features = new ArrayList<>();
        if (clazz != null) for (Feature f : Feature.ofClass(clazz, subclass())) if (f.level() <= level && !Tuning.isOff(f.id())) features.add(f);
        if (species != null) for (Feature f : species.features()) if (f.level() <= level && !Tuning.isOff(f.id())) features.add(f);
        Set<String> ids = new HashSet<>();
        List<Perks.ChoicePerk> questions = new ArrayList<>();
        List<Perk> perks = new ArrayList<>();
        List<Feature> feats = feats().stream().map(OriginFeat::feature).toList();
        for (Feature f : Stream.concat(features.stream(), feats.stream()).toList()) {
            ids.add(f.id());
            for (Perk p : f.perks()) if (p instanceof Perks.ChoicePerk question) questions.add(question);
            perks.addAll(perksOf(f));
        }
        k = new Known(clazz, species, background, featPicks(), level, Content.version(), List.copyOf(features), feats, ids, questions, List.copyOf(perks));
        known = k;
        return k;
    }

    /** The class, subclass and species features this character has by now. */
    public List<Feature> features() {
        return known().features;
    }

    /** Features and feats: everything that can do something through files. */
    public List<Feature> sources() {
        return Stream.concat(known().features.stream(), known().feats.stream()).toList();
    }

    /** Whether a feature is there, whatever class or addon brought it. */
    public boolean has(String featureId) {
        return known().ids.contains(featureId);
    }

    /** What features from files do, answers to their questions included. */
    public List<Perk> perks() {
        return known().perks;
    }

    /** What one feature does, with the answers to its questions. */
    public List<Perk> perksOf(Feature f) {
        List<Perk> out = new ArrayList<>();
        for (Perk p : f.perks()) {
            if (p instanceof Perks.ChoicePerk question) out.addAll(question.chosen(picks(question.id)));
            else out.add(p);
        }
        return out;
    }

    /** Whether an option of a question from a file was picked. */
    public boolean answered(String option) {
        for (Perks.ChoicePerk q : known().questions) if (picks(q.id).contains(option)) return true;
        return false;
    }

    List<Perks.ChoicePerk> questions() {
        return known().questions;
    }

    /** Null when the class has none or the level is too low. Without an answer yet it is the first one. */
    // --- Magic, from the class or else from the subclass ---

    private Subclass.Casting casting() {
        Subclass s = clazz == null || clazz.castsSpells() || level < clazz.getSubclassLevel() ? null : subclass();
        return s == null ? null : s.casting();
    }

    public boolean castsSpells() {
        return clazz != null && clazz.castsSpells() || casting() != null;
    }

    /** Null for those without magic. */
    public Ability magicAbility() {
        Subclass.Casting c = casting();
        return c != null ? c.ability() : clazz.getMagicAbility();
    }

    /** The classes whose spells this character can learn. */
    public Set<CharacterClass> spellLists() {
        Subclass.Casting c = casting();
        if (c == null) return clazz.spellLists();
        Set<CharacterClass> out = new LinkedHashSet<>();
        for (String id : c.lists()) if (CharacterClass.byId(id) != null) out.add(CharacterClass.byId(id));
        return out;
    }

    public int[] slots() {
        Subclass.Casting c = casting();
        return c != null ? c.slots(level) : clazz.slots(level);
    }

    /** The highest spell level this character can prepare. */
    int maxSpellLevel() {
        int[] slots = slots();
        for (int i = 9; i > 0; i--) if (slots[i - 1] > 0) return i;
        return 0;
    }

    int cantripCount() {
        Subclass.Casting c = casting();
        return c != null ? c.cantrips()[level - 1] : clazz.cantripCount(level);
    }

    int preparedCount() {
        Subclass.Casting c = casting();
        return c != null ? c.prepared()[level - 1] : clazz.preparedCount(level);
    }

    public Subclass subclass() {
        if (clazz == null || level < clazz.getSubclassLevel()) return null;
        List<Subclass> all = Content.subclasses(clazz);
        for (Subclass s : all) if (s.id().equals(pick("class.subclass"))) return s;
        return all.isEmpty() ? null : all.get(0);
    }

    /** A character's own number by the name files use: level, half_level, proficiency or an ability. */
    public int value(String word) {
        return switch (word) {
            case "level" -> level;
            case "half_level" -> level / 2;
            case "proficiency" -> Rules5e.proficiencyBonus(level);
            default -> mod(Ability.valueOf(word.toUpperCase(Locale.ROOT)));
        };
    }

    // --- Derived traits ---

    public Set<OriginFeat> feats() {
        Set<OriginFeat> out = new LinkedHashSet<>();
        if (background != null) out.add(background.originFeat());
        for (String id : featPicks()) out.add(OriginFeat.of(id));
        out.removeIf(f -> f == null || Tuning.isOff(f.name().toLowerCase(Locale.ROOT))); // null when its addon is gone
        return out;
    }

    /** Picks that may be feats. Our own fighting styles and boons are among them, and are no feats. */
    private List<String> featPicks() {
        List<String> out = new ArrayList<>();
        for (String id : List.of("species.feat", "class.lesson", "class.style", "class.style2", "class.boon")) out.addAll(picks(id));
        for (int l = 1; l <= level; l++) out.addAll(picks("level" + l + ".feat"));
        return List.copyOf(out);
    }

    /** The heaviest armor this character is trained in. */
    public CharacterClass.Armor armor() {
        CharacterClass.Armor best = hasOrder("PROTECTOR") ? CharacterClass.Armor.HEAVY : hasOrder("WARDEN") ? CharacterClass.Armor.MEDIUM : clazz.getArmor();
        for (Perk p : perks()) if (p.armor().ordinal() > best.ordinal()) best = p.armor();
        return best;
    }

    public boolean usesShields() {
        return clazz.usesShields() || perks().stream().anyMatch(Perk::shields);
    }

    int masteryCount() {
        return clazz.weaponMasteryCount(level) + perks().stream().mapToInt(Perk::masteries).sum();
    }

    public ProficiencyLevel skill(Skill s) {
        String id = s.name();
        boolean proficient = background != null && background.skills().contains(s)
                || SKILL_CHOICES.stream().anyMatch(c -> picked(c, id)) || perks().stream().anyMatch(p -> p.skills().contains(s));
        boolean raised = perks().stream().anyMatch(p -> p.expertise().contains(s));
        if (!proficient) return raised ? ProficiencyLevel.PROFICIENT : ProficiencyLevel.NONE;
        return raised || picks("class.expertise").contains(id) ? ProficiencyLevel.EXPERTISE : ProficiencyLevel.PROFICIENT;
    }

    public int score(Ability a) {
        int raised = 0;
        for (var e : picks.entrySet()) {
            if (!e.getKey().endsWith(".asi") || e.getKey().equals(EPIC)) continue;
            for (String id : e.getValue()) if (id.equals(a.name())) raised++;
        }
        int score = Math.min(20, scores[a.ordinal()] + raised);
        if (picked(EPIC, a.name())) score++; // epic boons go beyond 20
        boolean beyondMortal = has("primal_champion") && (a == Ability.STR || a == Ability.CON)
                || has("body_and_mind") && (a == Ability.DEX || a == Ability.WIS);
        return beyondMortal ? Math.max(score, Math.min(25, score + 4)) : score;
    }

    public int mod(Ability a) {
        return Ability.modifier(score(a));
    }

    public int maxHp() {
        if (!TtrpgConfig.CLASSES_CHANGE_HEALTH.get()) return Math.max(1, (int) Math.round(20 * TtrpgConfig.HIT_POINTS.get()));
        int perLevel = species.hpPerLevelBonus();
        for (Perk p : perks()) perLevel += p.hitPointsPerLevel();
        return Math.max(1, (int) Math.round(Rules5e.calculateMaxHp(clazz.getHitDie(), level, mod(Ability.CON), perLevel) * TtrpgConfig.HIT_POINTS.get()));
    }

    public int speedFt() {
        int fromFiles = 0;
        for (Perk p : perks()) fromFiles += p.speedFeet();
        int classBonus = has("fast_movement") || has("roving") ? 10
                : has("unarmored_movement") ? 10 + (level >= 18 ? 20 : level >= 14 ? 15 : level >= 10 ? 10 : level >= 6 ? 5 : 0) : 0;
        return Math.max(5, species.speedFt() + (picked("species.lineage", "WOOD") ? 5 : 0) + classBonus + fromFiles);
    }

    /** The element of a Dragonborn's breath, or null. */
    public DamageType ancestry() {
        String id = pick("species.ancestry");
        return id.isEmpty() ? null : DamageType.valueOf(id);
    }

    public Set<DamageType> resistances() {
        Set<DamageType> out = EnumSet.noneOf(DamageType.class);
        out.addAll(species.resistances());
        if (ancestry() != null) out.add(ancestry());
        switch (pick("species.legacy")) {
            case "INFERNAL" -> out.add(DamageType.FIRE);
            case "ABYSSAL" -> out.add(DamageType.POISON);
            case "CHTHONIC" -> out.add(DamageType.NECROTIC);
            default -> {}
        }
        for (Perk p : perks()) out.addAll(p.resistances());
        for (String id : picks("class.resistance")) out.add(DamageType.valueOf(id));
        if (has("natures_ward")) {
            out.add(DamageType.POISON);
            out.add(switch (pick("class.land")) {
                case "ARID" -> DamageType.FIRE;
                case "POLAR" -> DamageType.COLD;
                case "TEMPERATE" -> DamageType.LIGHTNING;
                default -> DamageType.POISON;
            });
        }
        return out;
    }

    /** Cantrips that come without any choice of which. */
    public Set<String> fixedCantrips() {
        Set<String> out = new LinkedHashSet<>();
        for (String id : granted()) if (SpellRegistry.get(id).isCantrip()) out.add(id);
        return out;
    }

    public Set<String> cantrips() {
        Set<String> out = new LinkedHashSet<>(picks("class.cantrips"));
        out.addAll(fixedCantrips());
        out.addAll(picks("species.elf_cantrip"));
        out.addAll(picks("background.cantrips"));
        out.addAll(picks("species.feat_cantrips"));
        out.addAll(picks("class.style_cantrips"));
        out.addAll(picks("class.tome"));
        return out;
    }

    /** Spells that species, subclass and level give without a choice, from cantrips up. */
    public List<String> granted() {
        List<String> out = new ArrayList<>(speciesSpells());
        if (clazz == null) return out;
        for (Perk p : perks()) p.spells().forEach((at, ids) -> {
            if (at <= level) out.addAll(ids);
        });
        if (has("paladins_smite")) grant(out, "2 divine_smite 5 find_steed");
        if (has("favored_enemy")) grant(out, "1 hunters_mark");
        if (has("words_of_creation")) grant(out, "20 power_word_heal power_word_kill");
        for (Invocation i : invocations()) if (i.spell != null) out.add(i.spell);
        if (has("circle_spells")) grant(out, switch (pick("class.land")) {
            case "ARID" -> "3 blur burning_hands fire_bolt 5 fireball 7 blight 9 wall_of_stone";
            case "POLAR" -> "3 fog_cloud hold_person ray_of_frost 5 sleet_storm 7 ice_storm 9 cone_of_cold";
            case "TEMPERATE" -> "3 misty_step shocking_grasp sleep 5 lightning_bolt 7 freedom_of_movement";
            case "TROPICAL" -> "3 acid_splash ray_of_sickness web 5 stinking_cloud 7 polymorph 9 insect_plague";
            default -> "";
        });
        return out;
    }

    private List<String> speciesSpells() {
        List<String> out = new ArrayList<>();
        switch (pick("species.legacy")) {
            case "INFERNAL" -> grant(out, "1 fire_bolt 3 hellish_rebuke 5 darkness");
            case "ABYSSAL" -> grant(out, "1 poison_spray 3 ray_of_sickness 5 hold_person");
            case "CHTHONIC" -> grant(out, "1 chill_touch 3 false_life 5 ray_of_enfeeblement");
            default -> {}
        }
        switch (pick("species.lineage")) {
            case "HIGH" -> grant(out, "3 detect_magic 5 misty_step");
            case "WOOD" -> grant(out, "1 druidcraft 3 longstrider 5 pass_without_trace");
            case "DROW" -> grant(out, "1 dancing_lights 3 faerie_fire 5 darkness");
            default -> {}
        }
        switch (pick("species.gnome")) {
            case "FOREST" -> grant(out, "1 minor_illusion speak_with_animals");
            case "ROCK" -> grant(out, "1 mending prestidigitation");
            default -> {}
        }
        return out;
    }

    /** @param plan "level spell spell level spell ...", in rising levels */
    private void grant(List<String> out, String plan) {
        for (String word : plan.split(" ")) {
            if (word.isEmpty()) return;
            if (!Character.isDigit(word.charAt(0))) out.add("dfwm_ttrpg:" + word);
            else if (Integer.parseInt(word) > level) return;
        }
    }

    /** Spells that can be cast once per Long Rest without a slot. Signature Spells also return on a Short Rest. */
    public Set<String> freeSpells() {
        Set<String> out = new LinkedHashSet<>(picks("background.spell"));
        out.addAll(picks("species.feat_spell"));
        for (String id : speciesSpells()) if (!SpellRegistry.get(id).isCantrip()) out.add(id);
        for (Perk p : perks()) if (p.spellsAreFree()) p.spells().forEach((at, ids) -> {
            if (at <= level) for (String id : ids) if (!SpellRegistry.get(id).isCantrip()) out.add(id);
        });
        for (int l = 6; l <= 9; l++) out.addAll(picks("class.arcanum" + l));
        out.addAll(picks("class.signature"));
        if (has("paladins_smite")) out.add("dfwm_ttrpg:divine_smite");
        if (has("faithful_steed")) out.add("dfwm_ttrpg:find_steed");
        if (has("dragon_companion")) out.add("dfwm_ttrpg:summon_dragon");
        return out;
    }

    /** Whether a feat, a species or the class lets this spell be cast for free. */
    public Recovers freeSpellKind(String id) {
        if (picked("background.spell", id) || picked("species.feat_spell", id) || bringsSpell(known().feats, id)) return Recovers.FEATS;
        return speciesSpells().contains(id) || bringsSpell(species.features(), id) ? Recovers.SPECIES_TRAITS : Recovers.CLASS_FEATURES;
    }

    private boolean bringsSpell(List<Feature> of, String id) {
        return of.stream().flatMap(f -> perksOf(f).stream()).anyMatch(p -> p.spellsAreFree() && p.spells().values().stream().anyMatch(ids -> ids.contains(id)));
    }

    /** Spells that never cost anything. */
    public Set<String> atWillSpells() {
        Set<String> out = new LinkedHashSet<>(picks("class.mastery1"));
        out.addAll(picks("class.mastery2"));
        for (Invocation i : invocations()) if (i.spell != null) out.add(i.spell);
        return out;
    }

    public Set<String> readySpells() {
        Set<String> out = new LinkedHashSet<>(picks("class.spells"));
        out.addAll(picks("class.secrets"));
        for (String id : granted()) if (!SpellRegistry.get(id).isCantrip()) out.add(id);
        out.addAll(freeSpells());
        out.addAll(atWillSpells());
        return out;
    }

    /** The ability a spell is cast with: the one chosen for a feat, the class's own, or else the best mental one. */
    public Ability castingAbility(String spellId) {
        boolean fromClass = picked("class.spells", spellId) || picked("class.cantrips", spellId);
        if (!fromClass) {
            if (picked("background.cantrips", spellId) || picked("background.spell", spellId)) return ability("background.ability");
            if (picked("species.feat_cantrips", spellId) || picked("species.feat_spell", spellId)) return ability("species.feat_ability");
        }
        SpellDef spell = SpellRegistry.get(spellId);
        if (spell != null && spell.ability() != null) return spell.ability();
        if (castsSpells()) return magicAbility();
        Ability best = Ability.INT;
        for (Ability a : List.of(Ability.WIS, Ability.CHA)) if (score(a) > score(best)) best = a;
        return best;
    }

    private Ability ability(String choiceId) {
        String id = pick(choiceId);
        return id.isEmpty() ? Ability.INT : Ability.valueOf(id);
    }

    public boolean hasStyle(String style) {
        return picked("class.style", style) || picked("class.style2", style);
    }

    public boolean hasOrder(String order) {
        return picked("class.order", order);
    }

    /** Whether one of a class's named options was picked, such as "class.hunter" and "COLOSSUS_SLAYER". */
    public boolean chose(String choiceId, String option) {
        return picked(choiceId, option);
    }

    public Set<Invocation> invocations() {
        Set<Invocation> out = EnumSet.noneOf(Invocation.class);
        for (String id : picks("class.invocations")) out.add(Invocation.valueOf(id));
        return out;
    }

    public boolean seesInDark() {
        return darkvision() > 0 || seesColoursInDark();
    }

    /** From the species and Goggles of Night: how far it reaches in blocks, or 0. */
    public int darkvision() {
        if (Tuning.isOff("darkvision")) return 0;
        int own = species == null || !species.has("darkvision") ? 0 : species.has("far_darkvision") || chose("species.lineage", "DROW") ? 36 : 18;
        return own + (goggles ? 18 : 0);
    }

    /** From a boon or an invocation. Unlike darkvision, these show colours. */
    public boolean seesColoursInDark() {
        return !Tuning.isOff("darkvision") && (chose("class.boon", "SIGHT") || has(Invocation.DEVILS_SIGHT));
    }

    public boolean has(Invocation i) {
        return picked("class.invocations", i.name());
    }

    // --- Saving ---

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (species != null) tag.putString("Species", species.id());
        if (background != null) tag.putString("Background", background.id());
        if (clazz != null) tag.putString("Class", clazz.name());
        tag.putInt("Level", level);
        tag.putIntArray("Scores", scores.clone());
        CompoundTag picksTag = new CompoundTag();
        picks.forEach((id, chosen) -> {
            ListTag list = new ListTag();
            for (String c : chosen) list.add(StringTag.valueOf(c));
            picksTag.put(id, list);
        });
        tag.put("Picks", picksTag);
        ListTag learnedTag = new ListTag();
        for (String id : learned) learnedTag.add(StringTag.valueOf(id));
        tag.put("Learned", learnedTag);
        tag.putBoolean("Goggles", goggles);
        return tag;
    }

    /** Backgrounds that aren't in the free rules, and what their characters became. */
    private static final Map<String, String> RENAMED = Map.of("dfwm_ttrpg:guard", "dfwm_ttrpg:soldier", "dfwm_ttrpg:wayfarer", "dfwm_ttrpg:criminal");

    /** The species, background and class a saved build names that nobody brings any more, or empty. */
    public static String missingContent(CompoundTag tag) {
        CharacterBuild b = load(tag);
        List<String> out = new ArrayList<>();
        if (b.species == null && !tag.getString("Species").isEmpty()) out.add(tag.getString("Species"));
        if (b.background == null && !tag.getString("Background").isEmpty()) out.add(tag.getString("Background"));
        if (b.clazz == null && !tag.getString("Class").isEmpty()) out.add(tag.getString("Class"));
        return String.join(", ", out);
    }

    /** Reads a build. Unknown species, backgrounds and classes become null, so callers must check for that. */
    public static CharacterBuild load(CompoundTag tag) {
        CharacterBuild b = new CharacterBuild();
        b.species = Content.species().get(tag.getString("Species"));
        b.background = Content.backgrounds().get(tag.getString("Background"));
        if (b.background == null) b.background = Content.backgrounds().get(RENAMED.get(tag.getString("Background")));
        b.clazz = CharacterClass.get(tag.getString("Class"));
        b.level = Math.max(1, Math.min(20, tag.getInt("Level")));
        b.goggles = tag.getBoolean("Goggles");
        int[] scores = tag.getIntArray("Scores");
        if (scores.length == 6) b.scores = scores.clone();
        CompoundTag picksTag = tag.getCompound("Picks");
        for (String id : picksTag.getAllKeys()) {
            ListTag list = picksTag.getList(id, Tag.TAG_STRING);
            List<String> chosen = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) chosen.add(list.getString(i));
            b.setPicks(id, chosen);
        }
        ListTag learnedTag = tag.getList("Learned", Tag.TAG_STRING);
        for (int i = 0; i < learnedTag.size(); i++) if (SpellRegistry.get(learnedTag.getString(i)) != null) b.learned.add(learnedTag.getString(i));
        // Wizards from before spellbooks have written down what they had prepared
        if (b.usesSpellbook() && b.picks("class.spellbook").isEmpty()) b.setPicks("class.spellbook", b.picks("class.spells"));
        return b;
    }

    public CharacterBuild copy() {
        return load(save());
    }
}
