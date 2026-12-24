package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.util.GsonHelper;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * Species, backgrounds, classes, subclasses and spells from files: data/(anything)/ttrpg/(kind)/(name).json.
 * Ours are read from the jar when the game starts, so there is always something. A server reads every data pack and
 * sends the result to its players. A broken file is skipped with a message in the log.
 */
public final class Content {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** In the order they are read: later kinds may use earlier ones. */
    public static final List<String> KINDS = List.of("spells", "classes", "subclasses", "species", "feats", "backgrounds");

    /** The files in our own jar, in the order players see them. */
    private static final Map<String, String> OURS = Map.of(
            "species", "human elf dwarf halfling dragonborn tiefling gnome goliath orc",
            "backgrounds", "acolyte criminal sage soldier",
            "subclasses", "berserker college_of_lore life_domain circle_of_the_land champion open_hand oath_of_devotion hunter thief draconic_sorcery fiend_patron evoker");

    private record State(int version, Map<String, SpeciesDef> species, Map<String, OriginFeat> feats, Map<String, BackgroundDef> backgrounds, Map<String, Subclass> subclasses, Map<CharacterClass, List<Feature>> classFeatures,
                         List<String> problems) {}

    private static volatile State state = new State(0, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of());

    private Content() {}

    static {
        reset();
    }

    // --- Reading the result ---

    /** Goes up whenever the content changes. */
    public static int version() {
        return state.version;
    }

    public static Map<String, SpeciesDef> species() {
        return state.species;
    }

    public static Map<String, BackgroundDef> backgrounds() {
        return state.backgrounds;
    }

    /** Origin feats from files, without our own. */
    static Map<String, OriginFeat> feats() {
        return state.feats;
    }

    public static List<Subclass> subclasses(CharacterClass c) {
        return state.subclasses.values().stream().filter(s -> s.clazz().equals(c.id())).toList();
    }

    /** What every member of a class gets, without the subclass. */
    static List<Feature> features(CharacterClass c) {
        List<Feature> changed = state.classFeatures.get(c);
        return changed != null ? changed : Feature.ourClass(c);
    }

    /** What went wrong the last time files were read, one line each. */
    public static List<String> problems() {
        return state.problems;
    }

    /** Mistakes in files that others read. */
    public static void addProblems(List<String> more) {
        if (more.isEmpty()) return;
        State s = state;
        List<String> all = new ArrayList<>(s.problems);
        all.addAll(more);
        state = new State(s.version, s.species, s.feats, s.backgrounds, s.subclasses, s.classFeatures, List.copyOf(all));
        more.forEach(p -> LOGGER.error("[ttrpg] {}", p));
    }

    /** A name inside an addon: "example" and "witch" make "example:witch", ours stay short. */
    static String within(String namespace, String name) {
        return name.contains(":") ? name : namespace + ":" + name;
    }

    // --- Loading ---

    /** Back to what our own jar brings. */
    public static void reset() {
        load(builtInFiles());
    }

    /** Our own files with these laid over them: the same name replaces ours. */
    public static void loadWith(Map<String, Map<String, String>> files) {
        Map<String, Map<String, String>> all = builtInFiles();
        files.forEach((kind, some) -> all.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putAll(some));
        load(all);
    }

    /** The raw files of our jar, by kind and then by id. */
    public static Map<String, Map<String, String>> builtInFiles() {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        OURS.forEach((kind, names) -> {
            Map<String, String> files = new LinkedHashMap<>();
            for (String name : names.split(" ")) {
                try (InputStream in = Content.class.getResourceAsStream("/data/dfwm_ttrpg/ttrpg/" + kind + "/" + name + ".json")) {
                    files.put("dfwm_ttrpg:" + name, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            out.put(kind, files);
        });
        return out;
    }

    /** What one round of loading collects besides the things themselves. */
    public static final class Draft {
        final String namespace;
        final Recovers kind;
        private final Map<String, SpellDef> spells;
        private final Map<String, Power> powers;
        private final Map<String, Pool> pools;

        private Draft(Recovers kind, String namespace, Map<String, SpellDef> spells, Map<String, Power> powers, Map<String, Pool> pools) {
            this.kind = kind;
            this.namespace = namespace;
            this.spells = spells;
            this.powers = powers;
            this.pools = pools;
        }

        SpellDef add(SpellDef s) {
            spells.put(s.id(), s);
            return s;
        }

        void add(Power p) {
            if (Power.builtIn(p.name()) || powers.containsKey(p.name())) throw new JsonParseException("Another power is already called \"" + p.name() + "\". Give yours an \"id\".");
            powers.put(p.name(), p);
        }

        Pool add(Pool p) {
            pools.put(p.name(), p);
            return p;
        }

        /** By name; ours are written like focus or sorcery_points. */
        Pool pool(String name) {
            for (Pool p : Pool.values()) if (p.name().equalsIgnoreCase(name)) return p;
            if (pools.containsKey(name)) return pools.get(name);
            throw new JsonParseException("There are no uses called \"" + name + "\" to share");
        }

        void spellsUsed(Collection<List<String>> ids, String feature) {
            for (List<String> level : ids) for (String id : level) if (!spells.containsKey(id)) throw new JsonParseException("The feature \"" + feature + "\" brings the spell \"" + id + "\", which doesn't exist");
        }
    }

    /** Replaces everything with what these files say. Never throws: whatever can't be read is left out. */
    public static synchronized void load(Map<String, Map<String, String>> files) {
        List<String> problems = new ArrayList<>();
        Map<String, SpellDef> spells = new LinkedHashMap<>(SpellRegistry.ours());
        Map<String, Power> powers = new LinkedHashMap<>();
        Map<String, Pool> pools = new LinkedHashMap<>();
        Power.setAdded(Map.of());
        Pool.setAdded(Map.of());

        // Classes come first by name, because spells and classes mention each other
        Map<String, CharacterClass.Numbers> numbers = new LinkedHashMap<>();
        Map<String, JsonObject> classFiles = new LinkedHashMap<>();
        each(files, "classes", problems, (id, o) -> {
            numbers.put(id, clazz(id, o, CharacterClass.originalOf(id)));
            classFiles.put(id, o);
        });
        CharacterClass.setFromFiles(numbers);
        each(files, "spells", problems, (id, o) -> {
            if (GsonHelper.getAsBoolean(o, "remove", false)) spells.remove(id);
            else spells.put(id, SpellDef.read(id, o, spells.get(id)));
        });

        Map<CharacterClass, List<Feature>> classFeatures = new HashMap<>();
        for (Map.Entry<String, JsonObject> e : classFiles.entrySet()) {
            safely("classes", e.getKey(), problems, () -> {
                CharacterClass c = CharacterClass.byId(e.getKey());
                Draft draft = new Draft(Recovers.CLASS_FEATURES, namespace(e.getKey()), spells, powers, pools);
                List<String> without = Json.strings(e.getValue(), "remove_features");
                List<Feature> all = new ArrayList<>(Feature.ourClass(c));
                all.removeIf(f -> without.contains(f.id()));
                all.addAll(features(e.getValue(), "class", draft));
                all.sort((a, b) -> Integer.compare(a.level(), b.level()));
                classFeatures.put(c, List.copyOf(all));
            });
        }
        Map<String, Subclass> subclasses = new LinkedHashMap<>();
        each(files, "subclasses", problems, (id, o) -> {
            CharacterClass c = CharacterClass.byId(GsonHelper.getAsString(o, "class"));
            if (c == null) throw new JsonParseException("There is no class \"" + GsonHelper.getAsString(o, "class") + "\"");
            subclasses.put(id, new Subclass(id, c.id(), GsonHelper.getAsString(o, "name"), GsonHelper.getAsString(o, "icon", c.getIcon()), GsonHelper.getAsString(o, "description", ""),
                    features(o, "class", new Draft(Recovers.CLASS_FEATURES, namespace(id), spells, powers, pools)), casting(o, c)));
        });
        Map<String, SpeciesDef> species = new LinkedHashMap<>();
        each(files, "species", problems, (id, o) -> species.put(id, species(id, o, new Draft(Recovers.SPECIES_TRAITS, namespace(id), spells, powers, pools))));
        Map<String, OriginFeat> feats = new LinkedHashMap<>();
        each(files, "feats", problems, (id, o) -> {
            if (OriginFeat.isOurs(Json.shortId(id))) throw new JsonParseException("Our own feats can't be replaced. Change their numbers with a file in \"numbers\"");
            feats.put(id, feat(id, o, new Draft(Recovers.FEATS, namespace(id), spells, powers, pools)));
        });
        Map<String, BackgroundDef> backgrounds = new LinkedHashMap<>();
        each(files, "backgrounds", problems, (id, o) -> backgrounds.put(id, background(id, o, feats)));
        if (species.isEmpty() || backgrounds.isEmpty()) problems.add("No species or no backgrounds are left, so nobody can make a character.");

        SpellRegistry.replace(spells);
        Power.setAdded(powers);
        Pool.setAdded(pools);
        state = new State(state.version + 1, Collections.unmodifiableMap(species), Collections.unmodifiableMap(feats), Collections.unmodifiableMap(backgrounds), Collections.unmodifiableMap(subclasses), Map.copyOf(classFeatures), List.copyOf(problems));
        problems.forEach(p -> LOGGER.error("[ttrpg] {}", p));
    }

    private static String namespace(String id) {
        return id.substring(0, id.indexOf(':'));
    }

    private static void each(Map<String, Map<String, String>> files, String kind, List<String> problems, BiConsumer<String, JsonObject> read) {
        files.getOrDefault(kind, Map.of()).forEach((id, text) -> safely(kind, id, problems, () -> {
            JsonObject o = GsonHelper.convertToJsonObject(JsonParser.parseString(text), "the file");
            if (!GsonHelper.getAsBoolean(o, "disabled", false)) read.accept(id, o);
        }));
    }

    private static void safely(String kind, String id, List<String> problems, Runnable read) {
        try {
            read.run();
        } catch (RuntimeException e) { // whatever an addon file does wrong must not stop the game
            problems.add("Skipped data/" + namespace(id) + "/ttrpg/" + kind + "/" + id.substring(id.indexOf(':') + 1) + ".json: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
        }
    }

    // --- Features ---

    /** @param parent "class" or "species": where the player answers this feature's questions */
    private static List<Feature> features(JsonObject o, String parent, Draft draft) {
        List<Feature> out = new ArrayList<>();
        for (JsonObject f : Json.objects(o, "features")) {
            String id = GsonHelper.getAsString(f, "id");
            Feature known = Feature.ours(id);
            String name = GsonHelper.getAsString(f, "name", known == null ? null : known.name());
            if (name == null) throw new JsonParseException("The feature \"" + id + "\" needs a \"name\"");
            String description = draft.kind.mark(GsonHelper.getAsString(f, "description", known == null ? "" : known.description()));
            String icon = GsonHelper.getAsString(f, "icon", known == null ? Json.shortId(within(draft.namespace, id)) : known.icon());
            out.add(new Feature(Json.number(f, "level", 1, 1, 20), id, name, description, icon, perks(f, parent, id, name, description, icon, draft)));
        }
        return out;
    }

    private static List<Perk> perks(JsonObject o, String parent, String id, String name, String description, String icon, Draft draft) {
        List<Perk> perks = new ArrayList<>();
        int n = 0;
        Map<String, Integer> named = new HashMap<>(); // the first button and the first question of a feature have its name, wherever they stand
        for (JsonObject effect : Json.objects(o, "effects")) {
            String type = GsonHelper.getAsString(effect, "type", "");
            int number = type.equals("power") || type.equals("choice") ? named.merge(type, 1, Integer::sum) - 1 : n;
            n++;
            try {
                perks.add(Perks.read(effect, new Perks.Source(parent, id, name, description, icon, number, draft)));
            } catch (RuntimeException e) {
                throw new JsonParseException("Feature \"" + id + "\", effect " + n + ": " + e.getMessage(), e);
            }
        }
        return List.copyOf(perks);
    }

    // --- The kinds ---

    private static SpeciesDef species(String id, JsonObject o, Draft draft) {
        Set<DamageType> resistances = new LinkedHashSet<>(Json.list(DamageType.class, o, "resistances"));
        List<Details.Trait> details = Json.objects(o, "details").stream().map(d -> new Details.Trait(GsonHelper.getAsString(d, "name"), draft.kind.mark(GsonHelper.getAsString(d, "text")))).toList();
        return new SpeciesDef(id, GsonHelper.getAsString(o, "name"), GsonHelper.getAsString(o, "icon", Json.shortId(id)), Json.number(o, "speed", 30, 5, 120),
                Json.number(o, "hit_points_per_level", 0, -5, 20), Collections.unmodifiableSet(resistances), Set.copyOf(Json.strings(o, "traits")), draft.kind.mark(GsonHelper.getAsString(o, "description", "")), details,
                features(o, "species", draft));
    }

    private static OriginFeat feat(String id, JsonObject o, Draft draft) {
        String name = GsonHelper.getAsString(o, "name");
        OriginFeat.Kind kind = Json.oneOf(OriginFeat.Kind.class, GsonHelper.getAsString(o, "kind", "origin"), "kind");
        JsonObject needs = GsonHelper.getAsJsonObject(o, "needs", new JsonObject());
        List<Ability> abilities = Json.list(Ability.class, o, "abilities");
        List<Perk> perks = perks(o, kind == OriginFeat.Kind.ORIGIN ? "species" : "class", id, name, GsonHelper.getAsString(o, "description", ""), GsonHelper.getAsString(o, "icon", Json.shortId(id)), draft);
        return new OriginFeat(id, new Feature(1, id, name, draft.kind.mark(GsonHelper.getAsString(o, "description", "")), GsonHelper.getAsString(o, "icon", Json.shortId(id)), perks), kind, abilities,
                new OriginFeat.Needs(Json.list(Ability.class, needs, "score"), GsonHelper.getAsBoolean(needs, "magic", false),
                        Json.oneOf(CharacterClass.Armor.class, GsonHelper.getAsString(needs, "armor", "none"), "armor"), GsonHelper.getAsBoolean(needs, "shields", false)));
    }

    private static BackgroundDef background(String id, JsonObject o, Map<String, OriginFeat> feats) {
        List<Ability> abilities = Json.list(Ability.class, o, "abilities");
        List<Skill> skills = Json.list(Skill.class, o, "skills");
        if (new HashSet<>(abilities).size() < 2) throw new JsonParseException("\"abilities\" needs at least 2 different abilities");
        String wanted = GsonHelper.getAsString(o, "feat");
        OriginFeat feat = OriginFeat.isOurs(Json.shortId(wanted)) ? OriginFeat.of(Json.shortId(wanted).toUpperCase(Locale.ROOT)) : feats.get(Json.id(wanted));
        if (feat == null) throw new JsonParseException("There is no feat \"" + wanted + "\"");
        return new BackgroundDef(id, GsonHelper.getAsString(o, "name"), GsonHelper.getAsString(o, "icon", Json.shortId(id)), abilities, skills, feat);
    }

    /** @param old the numbers of our class with this id, which the file only has to change, or null */
    private static CharacterClass.Numbers clazz(String id, JsonObject o, CharacterClass.Numbers old) {
        boolean fresh = old == null;
        int[] scores = !o.has("suggested_scores") && !fresh ? old.suggestedScores() : ints(o, "suggested_scores");
        if (scores.length != 6 || Choices.pointsLeft(scores) < 0) throw new JsonParseException("\"suggested_scores\" must be 6 numbers a player could buy, such as 15, 14, 13, 12, 10 and 8 in any order");
        List<Ability> saves = o.has("saves") || fresh ? Json.list(Ability.class, o, "saves") : old.saves();
        String skills = o.has("skills") || fresh ? Json.list(Skill.class, o, "skills").stream().map(Enum::name).collect(Collectors.joining(" ")) : old.skills();
        CharacterClass.Caster caster = o.has("spell_slots") || fresh ? Json.oneOf(CharacterClass.Caster.class, GsonHelper.getAsString(o, "spell_slots", "none"), "spell_slots") : old.caster();
        Ability magic = o.has("magic_ability") || fresh ? Json.oneOf(Ability.class, o, "magic_ability") : old.magicAbility();
        if (caster != CharacterClass.Caster.NONE && magic == null) throw new JsonParseException("A class with spell slots needs a \"magic_ability\"");
        return new CharacterClass.Numbers(
                fresh ? GsonHelper.getAsString(o, "name") : GsonHelper.getAsString(o, "name", old.displayName()),
                GsonHelper.getAsString(o, "icon", fresh ? id : old.icon()),
                Json.number(o, "hit_die", fresh ? 8 : old.hitDie(), 4, 20),
                scores,
                o.has("main_ability") || fresh ? Json.oneOf(Ability.class, GsonHelper.getAsString(o, "main_ability"), "main_ability") : old.primaryAbility(),
                magic,
                caster,
                o.has("armor") || fresh ? Json.oneOf(CharacterClass.Armor.class, GsonHelper.getAsString(o, "armor", "none"), "armor") : old.armor(),
                GsonHelper.getAsBoolean(o, "shields", !fresh && old.shields()),
                Json.number(o, "skill_count", fresh ? 2 : old.skillChoiceCount(), 0, 18),
                skills, saves,
                byLevel(o, "weapon_masteries", fresh ? new int[20] : old.masteries()),
                byLevel(o, "cantrips", fresh ? new int[20] : old.cantrips()),
                byLevel(o, "prepared_spells", !fresh ? old.prepared() : switch (caster) {
                    case NONE -> new int[20];
                    case HALF -> Rules5e.PREPARED_HALF;
                    case FULL -> Rules5e.PREPARED_FULL;
                    case PACT -> Rules5e.PREPARED_PACT;
                }),
                byLevel(o, "expertise", fresh ? new int[20] : old.expertise()),
                o.has("ability_bonus_levels") ? ints(o, "ability_bonus_levels") : fresh ? Rules5e.ASI_LEVELS : old.abilityBonusLevels(),
                Json.number(o, "subclass_level", fresh ? 3 : old.subclassLevel(), 1, 20),
                o.has("spell_lists") ? Set.copyOf(Json.strings(o, "spell_lists")) : fresh ? Set.of() : old.spellLists(),
                GsonHelper.getAsString(o, "difficulty", fresh ? "" : old.difficulty()),
                GsonHelper.getAsString(o, "description", fresh ? "" : old.description()));
    }

    /** The "casting" of a subclass, or null. */
    private static Subclass.Casting casting(JsonObject o, CharacterClass c) {
        if (!o.has("casting")) return null;
        if (c.castsSpells()) throw new JsonParseException("\"casting\" is only for subclasses of classes without spell slots");
        JsonObject in = GsonHelper.getAsJsonObject(o, "casting");
        Ability ability = Json.oneOf(Ability.class, GsonHelper.getAsString(in, "magic_ability"), "magic_ability");
        List<String> lists = Json.strings(in, "spell_lists");
        for (String list : lists) if (CharacterClass.byId(list) == null) throw new JsonParseException("There is no class \"" + list + "\"");
        if (lists.isEmpty()) throw new JsonParseException("\"casting\" needs \"spell_lists\"");
        return new Subclass.Casting(ability, Set.copyOf(lists), byLevel(in, "cantrips", new int[20]), byLevel(in, "prepared_spells", new int[20]));
    }

    private static int[] ints(JsonObject o, String field) {
        return Json.strings(o, field).stream().mapToInt(Integer::parseInt).toArray();
    }

    /** {"1": 2, "4": 3} is 2 from level 1 and 3 from level 4. */
    private static int[] byLevel(JsonObject o, String field, int[] missing) {
        if (!o.has(field)) return missing;
        int[] out = new int[20];
        TreeMap<Integer, Integer> steps = new TreeMap<>();
        JsonObject table = GsonHelper.getAsJsonObject(o, field);
        for (String level : table.keySet()) steps.put(Integer.parseInt(level), GsonHelper.getAsInt(table, level));
        steps.forEach((level, count) -> Arrays.fill(out, level - 1, 20, count));
        return out;
    }
}
