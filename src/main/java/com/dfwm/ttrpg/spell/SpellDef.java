package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Json;
import com.dfwm.ttrpg.data.Perks;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Amount;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.Rules5e;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One spell. The shape says how it finds its targets; the numbers say what happens to them. */
public final class SpellDef implements Cloneable {
    public enum Shape {
        /** One creature under the crosshair. */
        BOLT,
        /** Everything around the point you look at. */
        BURST,
        /** Everything in front of you. */
        CONE,
        /** Everything along your line of sight. */
        LINE,
        /** Everything around you. */
        NOVA,
        /** An area that stays where you put it and acts every 2 seconds. */
        ZONE,
        /** An area that moves with you and acts every 2 seconds. */
        AURA,
        /** Heals the ally you look at, or you. */
        HEAL,
        /** Heals you and allies nearby. */
        HEAL_AREA,
        /** Changes something about you. */
        SELF,
        /** Changes something about the ally you look at, or you. */
        ALLY,
        /** You and allies nearby. */
        ALLIES,
        /** Charges your next weapon hit. */
        SMITE,
        TELEPORT,
        /** A creature that fights for you. */
        SUMMON
    }

    /** What a spell does differently from others of its shape. */
    public enum Trait {
        /** A bolt that is a straight beam. */
        RAY,
        /** A bolt that simply happens to its target. Nothing flies there. */
        APPEARS,
        /** A burst that ends in a real explosion. */
        EXPLODES,
        /** The caster picks the creatures in the area, so villagers, golems and pets are left out. */
        SPARES_BYSTANDERS,
        /** A zone that casting the spell again moves to where you look, while you concentrate. */
        MOVABLE,
        /** Casting it again while you concentrate on it only ends it. */
        ENDS_ON_RECAST,
        /** A zone that slows whoever is in it. */
        SLOWS,
        /** A zone that waits for the first enemy to step on it and then acts once. */
        TRAP
    }

    /** Creatures a spell from a file calls. */
    public record Summon(ResourceLocation entity, int count, int perSlot) {}

    private static final Pattern DICE = Pattern.compile("(\\d{1,3})d(\\d{1,3})(?:\\+(\\d{1,3}))?");

    private final String id;
    private String name;
    private int level;
    private Shape shape;
    private Set<CharacterClass> classes = new LinkedHashSet<>();
    private String description;
    // Only set by files
    private String picture;
    private Look look;
    private List<Perks.Potion> potions = List.of();
    private Amount temporary = Amount.parse("0");
    private Summon summon;
    private String action = "";
    private Ability ability;
    private boolean concentration;
    private boolean ritual;
    private boolean quick;
    private Boolean flies;
    private Boolean focus;
    private List<Materials.Cost> materials;
    private boolean again;
    private boolean lingers;
    private Set<Trait> traits = Set.of();
    private String model = "";
    private int ticks;
    private double range;
    private double radius;
    private Ability save;
    private boolean half;
    private int dice;
    private int sides;
    private int flat;
    private int upDice;
    private boolean addMod;
    private DamageType type;
    private Condition condition;
    private int conditionTicks;

    SpellDef(Shape shape, String id, String name, int level, String classLetters, String description) {
        this.shape = shape;
        this.id = "dfwm_ttrpg:" + id;
        this.name = name;
        this.level = level;
        this.description = description;
        for (char c : classLetters.toCharArray()) {
            classes.add(switch (c) {
                case 'B' -> CharacterClass.BARD;
                case 'C' -> CharacterClass.CLERIC;
                case 'D' -> CharacterClass.DRUID;
                case 'P' -> CharacterClass.PALADIN;
                case 'R' -> CharacterClass.RANGER;
                case 'S' -> CharacterClass.SORCERER;
                case 'K' -> CharacterClass.WARLOCK;
                case 'W' -> CharacterClass.WIZARD;
                default -> throw new IllegalArgumentException("No class " + c + " for " + id);
            });
        }
    }

    private SpellDef(String id) {
        this.id = id;
    }

    /** @param old the spell this file changes, or null when it is new */
    public static SpellDef read(String id, JsonObject o, SpellDef old) {
        SpellDef s;
        try {
            s = old == null ? new SpellDef(id) : (SpellDef) old.clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
        boolean fresh = old == null;
        s.name = GsonHelper.getAsString(o, "name", s.name);
        if (s.name == null) throw new JsonParseException("\"name\" is missing");
        s.description = GsonHelper.getAsString(o, "description", fresh ? "" : s.description);
        s.level = Json.number(o, "level", fresh ? 1 : s.level, 0, 9);
        if (fresh || o.has("shape")) s.shape = Json.oneOf(Shape.class, GsonHelper.getAsString(o, "shape"), "shape");
        if (fresh || o.has("classes")) {
            s.classes = new LinkedHashSet<>();
            for (String c : Json.strings(o, "classes")) if (CharacterClass.byId(c) != null) s.classes.add(CharacterClass.byId(c));
        }
        s.picture = GsonHelper.getAsString(o, "icon", s.picture);
        if (o.has("look")) s.look = Look.byId(GsonHelper.getAsString(o, "look"));
        s.range = decimal(o, "range", fresh ? 18 : s.range, 128);
        s.radius = decimal(o, "area", fresh ? 4 : s.radius, 32);
        if (o.has("damage")) s.type = Json.oneOf(DamageType.class, o, "damage");
        if (o.has("dice")) {
            Matcher m = DICE.matcher(GsonHelper.getAsString(o, "dice").replace(" ", ""));
            if (!m.matches()) throw new JsonParseException("\"dice\" must look like 8d6 or 1d4+1");
            s.dice = Integer.parseInt(m.group(1));
            s.sides = Math.max(1, Integer.parseInt(m.group(2)));
            s.flat = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        }
        s.upDice = Json.number(o, "upcast_dice", s.upDice, 0, 50);
        s.addMod = GsonHelper.getAsBoolean(o, "add_ability", s.addMod);
        if (o.has("save")) s.save = Json.oneOf(Ability.class, o, "save");
        s.half = GsonHelper.getAsBoolean(o, "half_on_save", s.half);
        if (o.has("condition")) {
            JsonObject c = GsonHelper.getAsJsonObject(o, "condition");
            s.cond(Json.oneOf(Condition.class, GsonHelper.getAsString(c, "type"), "condition"), Json.number(c, "seconds", 6, 1, 3600));
        }
        s.ticks = Json.number(o, "seconds", s.ticks / 20, 0, 72000) * 20;
        s.concentration = GsonHelper.getAsBoolean(o, "concentration", s.concentration);
        s.quick = GsonHelper.getAsBoolean(o, "quick", s.quick);
        s.ritual = GsonHelper.getAsBoolean(o, "ritual", s.ritual);
        if (o.has("needs_focus")) s.focus = GsonHelper.getAsBoolean(o, "needs_focus");
        if (o.has("materials")) s.materials = Materials.read(GsonHelper.getAsJsonArray(o, "materials"));
        if (o.has("needs_target")) s.flies = !GsonHelper.getAsBoolean(o, "needs_target");
        s.again = GsonHelper.getAsBoolean(o, "repeatable", s.again);
        s.lingers = GsonHelper.getAsBoolean(o, "lingering", s.lingers);
        s.model = GsonHelper.getAsString(o, "model", s.model);
        if (!ResourceLocation.isValidPath(s.model)) throw new JsonParseException("\"model\" must be the name of a model, such as fireball");
        if (o.has("traits")) {
            Set<Trait> traits = EnumSet.noneOf(Trait.class);
            for (String t : Json.strings(o, "traits")) traits.add(Json.oneOf(Trait.class, t, "traits"));
            if (traits.contains(Trait.MOVABLE) && !(s.shape == Shape.ZONE && s.concentration)) throw new JsonParseException("The trait movable needs the shape zone and concentration");
            if (traits.contains(Trait.ENDS_ON_RECAST) && !s.concentration) throw new JsonParseException("The trait ends_on_recast needs concentration");
            if (traits.contains(Trait.TRAP) && s.shape != Shape.ZONE) throw new JsonParseException("The trait trap needs the shape zone");
            s.traits = traits;
        }
        if (o.has("potions")) s.potions = Perks.potions(o);
        if (o.has("temporary_hit_points")) s.temporary = Amount.parse(o.get("temporary_hit_points").getAsString());
        if (o.has("summon")) {
            JsonObject c = GsonHelper.getAsJsonObject(o, "summon");
            s.summon = new Summon(new ResourceLocation(GsonHelper.getAsString(c, "entity")), Json.number(c, "count", 1, 1, 6), Json.number(c, "more_per_slot", 0, 0, 6));
        }
        if (fresh && s.shape == Shape.SUMMON && s.summon == null) throw new JsonParseException("A spell with the shape summon needs a \"summon\"");
        s.action = GsonHelper.getAsString(o, "action", s.action);
        if (o.has("ability")) s.ability = Json.oneOf(Ability.class, o, "ability");
        boolean lasts = s.concentration || s.shape == Shape.ZONE || s.shape == Shape.AURA || s.shape == Shape.SMITE || s.shape == Shape.SUMMON;
        if (lasts && s.ticks == 0) s.ticks = 1200;
        return s;
    }

    private static double decimal(JsonObject o, String field, double missing, double max) {
        double n = GsonHelper.getAsDouble(o, field, missing);
        if (!(n >= 0 && n <= max)) throw new JsonParseException("\"" + field + "\" must be from 0 to " + (int) max + " blocks");
        return n;
    }

    // --- Building, only used by SpellRegistry ---

    SpellDef range(double blocks) {
        range = blocks;
        return this;
    }

    SpellDef area(double blocks) {
        radius = blocks;
        return this;
    }

    /** @param more extra dice for each slot level above the spell's own */
    SpellDef roll(int n, int d, int plus, DamageType t, int more) {
        dice = n;
        sides = d;
        flat = plus;
        type = t;
        upDice = more;
        return this;
    }

    SpellDef mod() {
        addMod = true;
        return this;
    }

    SpellDef save(Ability a) {
        save = a;
        return this;
    }

    SpellDef half(Ability a) {
        save = a;
        half = true;
        return this;
    }

    SpellDef cond(Condition c, int seconds) {
        condition = c;
        conditionTicks = seconds * 20;
        return this;
    }

    SpellDef lasts(int seconds) {
        ticks = seconds * 20;
        return this;
    }

    SpellDef conc(int seconds) {
        concentration = true;
        return lasts(seconds);
    }

    SpellDef asQuick() {
        quick = true;
        return this;
    }

    SpellDef asRitual() {
        ritual = true;
        return this;
    }

    /** While you concentrate on it, casting it again costs no slot. */
    SpellDef repeatable() {
        again = true;
        return this;
    }

    /** Stays on its target: every 2 seconds the target is hurt again, or shakes it off with a save. */
    SpellDef lingering() {
        lingers = true;
        return this;
    }

    SpellDef is(Trait... all) {
        traits = Set.of(all);
        return this;
    }

    /** @param name a model in models/fx */
    SpellDef model(String name) {
        model = name;
        return this;
    }

    // --- Reading ---

    public String id() {
        return id;
    }

    /** The id, short for our own spells. What our code does for single spells goes by this. */
    public String shortId() {
        return Json.shortId(id);
    }

    /** The name of its picture. */
    public String picture() {
        return picture != null ? picture : shortId();
    }

    /** Colours and sound asked for by a file, or null. */
    public Look look() {
        return look;
    }

    /** Potion effects on everyone the spell helps or, for a harmful spell, hits. */
    public List<Perks.Potion> potions() {
        return potions;
    }

    public Amount temporary() {
        return temporary;
    }

    public Summon summon() {
        return summon;
    }

    /** The name of something an addon's code does when this is cast, or empty. */
    public String action() {
        return action;
    }

    /** The ability it is cast with whatever the class, or null. */
    public Ability ability() {
        return ability;
    }

    public String name() {
        return name;
    }

    public int level() {
        return level;
    }

    private static final Set<String> STRONGER = Set.of("magic_missile", "false_life", "aid", "magic_weapon", "chain_lightning");

    /** Whether a higher slot changes anything. */
    public boolean isStrongerWithSlot() {
        return !isCantrip() && (upDice > 0 || shape == Shape.SUMMON || STRONGER.contains(shortId()) || !action.isEmpty());
    }

    public boolean isCantrip() {
        return level == 0;
    }

    public Shape shape() {
        return shape;
    }

    public Set<CharacterClass> classes() {
        return classes;
    }

    public String description() {
        return description;
    }

    /** The description with the dice this slot, or for a cantrip this character level, really rolls. */
    public String description(int slot, int characterLevel) {
        int up = isCantrip() ? 0 : Math.max(0, slot - level);
        int more = isCantrip() ? dice * (Rules5e.cantripDiceCount(characterLevel) - 1) : up * upDice;
        if (more == 0) return description;
        if (sides == 1) return description.replace(String.valueOf(dice + flat), String.valueOf(dice + flat + more));
        if (shortId().equals("magic_missile")) return description.replace("Three", String.valueOf(3 + up)).replace("3d4 + 3", 3 + up + "d4 + " + (3 + up));
        String own = dice + "d" + sides;
        if (description.contains(own)) return description.replaceFirst(own, dice + more + "d" + sides);
        // Two kinds of dice are rolled as one: the last kind in the text grows
        Matcher m = DICE.matcher(description);
        int start = -1, end = -1, count = 0;
        while (m.find()) {
            start = m.start(1);
            end = m.end(1);
            count = Integer.parseInt(m.group(1));
        }
        return start < 0 ? description : description.substring(0, start) + (count + more) + description.substring(end);
    }

    public boolean concentration() {
        return concentration;
    }

    public boolean ritual() {
        return ritual;
    }

    /** Bonus-action and reaction spells: usable between other casts. */
    public boolean quick() {
        return quick;
    }

    public boolean isRepeatable() {
        return again;
    }

    public boolean lingers() {
        return lingers;
    }

    public boolean has(Trait trait) {
        return traits.contains(trait);
    }

    /** The model in models/fx that is shown with it, or empty. */
    public String model() {
        return model;
    }

    /** Whether a focus or component pouch has to be at hand. */
    public boolean needsFocus() {
        return focus != null ? focus : id.startsWith("dfwm_ttrpg:") && Materials.usualFocus(id.substring(11));
    }

    /** What it needs on top of that, precious enough to have a price. */
    public List<Materials.Cost> materials() {
        return materials != null ? materials : id.startsWith("dfwm_ttrpg:") ? Materials.usualCosts(id.substring(11)) : List.of();
    }

    /** Whether it can be shot at nothing. Otherwise it needs a creature to work on. */
    public boolean flies() {
        if (flies != null) return flies;
        return shape == Shape.BOLT && !concentration && range > 5 && (dealsDamage() && save == null && level < 9 && !shortId().equals("magic_missile") || shortId().equals("disintegrate"));
    }

    /** The buff that remembers which slot paid for a repeatable spell. */
    public String againKey() {
        return "again:" + shortId();
    }

    public int durationTicks() {
        return ticks;
    }

    public double range() {
        return range;
    }

    public double radius() {
        return radius;
    }

    public Ability save() {
        return save;
    }

    /** Whether a successful save still takes half damage. */
    public boolean half() {
        return half;
    }

    public int dice() {
        return dice;
    }

    public int sides() {
        return sides;
    }

    public int flat() {
        return flat;
    }

    public int upDice() {
        return upDice;
    }

    /** Whether the casting ability is added to the roll. */
    public boolean addMod() {
        return addMod;
    }

    public DamageType type() {
        return type;
    }

    public boolean dealsDamage() {
        return type != null && dice > 0 && shape != Shape.HEAL && shape != Shape.HEAL_AREA;
    }

    public Condition condition() {
        return condition;
    }

    public int conditionTicks() {
        return conditionTicks;
    }
}
