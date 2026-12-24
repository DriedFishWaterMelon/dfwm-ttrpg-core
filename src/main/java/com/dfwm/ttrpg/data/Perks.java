package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Amount;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.dfwm.ttrpg.systems.Conditions;
import com.dfwm.ttrpg.systems.Harm;
import com.dfwm.ttrpg.systems.RestEngine;
import com.dfwm.ttrpg.systems.Saves;
import com.dfwm.ttrpg.systems.TempHp;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

/** The kinds of effect a file can give to a feature. Each is described with an example in docs/addons.md. */
public final class Perks {
    /** Where an effect is written, so that it can add powers, choices and spells under the right name. */
    public record Source(String parent, String feature, String name, String description, String icon, int number, Content.Draft draft) {
        String key() {
            return number == 0 ? feature : feature + "_" + number;
        }
    }

    /** Makes an effect from the fields next to its "type". Throw an exception with a clear message when they make no sense. */
    public interface Kind {
        Perk read(JsonObject fields, Source source);
    }

    private static final Map<String, Kind> KINDS = new ConcurrentHashMap<>();

    private Perks() {}

    static {
        KINDS.put("resistance", (o, s) -> {
            Set<DamageType> types = EnumSet.copyOf(needed(Json.list(DamageType.class, o, "damage"), "damage"));
            return new Perk() {
                @Override
                public Set<DamageType> resistances() {
                    return types;
                }
            };
        });
        KINDS.put("skills", (o, s) -> {
            Set<Skill> skills = EnumSet.copyOf(needed(Json.list(Skill.class, o, "skills"), "skills"));
            return new Perk() {
                @Override
                public Set<Skill> skills() {
                    return skills;
                }
            };
        });
        KINDS.put("expertise", (o, s) -> {
            Set<Skill> skills = EnumSet.copyOf(needed(Json.list(Skill.class, o, "skills"), "skills"));
            return new Perk() {
                @Override
                public Set<Skill> expertise() {
                    return skills;
                }
            };
        });
        KINDS.put("saves", (o, s) -> {
            Set<Ability> saves = EnumSet.copyOf(needed(Json.list(Ability.class, o, "saves"), "saves"));
            return new Perk() {
                @Override
                public Set<Ability> saves() {
                    return saves;
                }
            };
        });
        KINDS.put("armor_training", (o, s) -> {
            CharacterClass.Armor armor = Json.oneOf(CharacterClass.Armor.class, GsonHelper.getAsString(o, "armor", "none"), "armor");
            boolean shields = GsonHelper.getAsBoolean(o, "shields", false);
            return new Perk() {
                @Override
                public CharacterClass.Armor armor() {
                    return armor;
                }

                @Override
                public boolean shields() {
                    return shields;
                }
            };
        });
        KINDS.put("steady_concentration", (o, s) -> new Perk() {
            @Override
            public boolean steady() {
                return true;
            }
        });
        KINDS.put("spell_range", (o, s) -> {
            int blocks = Json.number(o, "blocks", 9, 1, 60);
            return new Perk() {
                @Override
                public int spellRange() {
                    return blocks;
                }
            };
        });
        KINDS.put("masteries", (o, s) -> {
            int count = Json.number(o, "count", 1, 1, 5);
            return new Perk() {
                @Override
                public int masteries() {
                    return count;
                }
            };
        });
        KINDS.put("speed", (o, s) -> {
            int feet = Json.number(o, "feet", 10, -30, 120);
            return new Perk() {
                @Override
                public int speedFeet() {
                    return feet;
                }
            };
        });
        KINDS.put("hit_points", (o, s) -> {
            int per = Json.number(o, "per_level", 1, -5, 20);
            return new Perk() {
                @Override
                public int hitPointsPerLevel() {
                    return per;
                }
            };
        });
        KINDS.put("critical_range", (o, s) -> {
            int from = Json.number(o, "from", 19, 2, 20);
            return new Perk() {
                @Override
                public int criticalFrom() {
                    return from;
                }
            };
        });
        KINDS.put("attack_speed", (o, s) -> {
            double more = Json.number(o, "percent", 35, -90, 500) / 100.0;
            return new Perk() {
                @Override
                public double attackSpeed() {
                    return more;
                }
            };
        });
        KINDS.put("armor_class", (o, s) -> {
            Amount bonus = amount(o, "bonus", "1");
            return new Perk() {
                @Override
                public int armorClass(Player p, CharacterSheet sheet) {
                    return bonus.steady(sheet::value);
                }
            };
        });
        KINDS.put("spells", (o, s) -> {
            Map<Integer, List<String>> byLevel = new TreeMap<>();
            JsonObject list = GsonHelper.getAsJsonObject(o, "spells");
            for (String level : list.keySet()) byLevel.put(Integer.parseInt(level), Json.strings(list, level).stream().map(Json::id).toList());
            boolean free = GsonHelper.getAsBoolean(o, "free", false);
            s.draft.spellsUsed(byLevel.values(), s.feature);
            return new Perk() {
                @Override
                public Map<Integer, List<String>> spells() {
                    return byLevel;
                }

                @Override
                public boolean spellsAreFree() {
                    return free;
                }
            };
        });
        KINDS.put("extra_damage", Perks::extraDamage);
        KINDS.put("less_damage", Perks::lessDamage);
        KINDS.put("spell_damage", (o, s) -> {
            Amount bonus = amount(o, "bonus", "1");
            List<DamageType> only = Json.list(DamageType.class, o, "damage");
            return new Perk() {
                @Override
                public int onSpellDamage(ServerPlayer p, CharacterSheet sheet, SpellDef spell) {
                    return only.isEmpty() || only.contains(spell.type()) ? Math.max(0, bonus.roll(sheet::value)) : 0;
                }
            };
        });
        KINDS.put("on_kill", (o, s) -> {
            Amount heal = amount(o, "heal", "0");
            Amount temporary = amount(o, "temporary_hit_points", "0");
            List<Potion> potions = potions(o);
            return new Perk() {
                @Override
                public void onKill(ServerPlayer p, CharacterSheet sheet, LivingEntity victim) {
                    p.heal(heal.roll(sheet::value));
                    int more = temporary.roll(sheet::value);
                    if (more > 0) TempHp.give(p, more);
                    for (Potion potion : potions) potion.give(p, p);
                }
            };
        });
        KINDS.put("regain", (o, s) -> {
            Amount heal = amount(o, "heal", "1");
            int every = Json.number(o, "every_seconds", 2, 1, 3600) * 20;
            return new Perk() {
                @Override
                public void everySecond(ServerPlayer p, CharacterSheet sheet) {
                    if (p.getHealth() < p.getMaxHealth() && !sheet.isDowned() && sheet.tryUse("file:" + s.key(), p.level().getGameTime(), every)) p.heal(heal.roll(sheet::value));
                }
            };
        });
        KINDS.put("potion", (o, s) -> {
            Potion potion = Potion.read(o, 12);
            return new Perk() {
                @Override
                public void everySecond(ServerPlayer p, CharacterSheet sheet) {
                    MobEffect effect = potion.effect();
                    if (effect != null) p.addEffect(new MobEffectInstance(effect, Math.max(260, potion.ticks), potion.level - 1, true, false, false));
                }
            };
        });
        KINDS.put("power", Perks::power);
        KINDS.put("choice", Perks::choice);
        KINDS.put("points", (o, s) -> {
            points(o, s, GsonHelper.getAsString(o, "id"));
            return new Perk() {};
        });
    }

    /** @param type with a namespace, such as example:lifesteal */
    public static void register(String type, Kind kind) {
        if (!type.contains(":")) throw new IllegalArgumentException("Give " + type + " a namespace, such as example:" + type);
        KINDS.put(type, kind);
    }

    public static void registerAction(String name, Power.Act act) {
        if (!name.contains(":")) throw new IllegalArgumentException("Give " + name + " a namespace, such as example:" + name);
        ACTIONS.put(name, act);
    }

    static Perk read(JsonObject o, Source source) {
        String type = GsonHelper.getAsString(o, "type");
        Kind kind = KINDS.get(type.startsWith("dfwm_ttrpg:") ? type.substring(11) : type);
        if (kind == null) throw new JsonParseException("There is no effect type \"" + type + "\". Known: " + KINDS.keySet().stream().sorted().toList());
        Perk perk = kind.read(o, source);
        if (o.has("when")) perk.onlyWhen(when(GsonHelper.getAsString(o, "when")));
        return perk;
    }

    private static <T> List<T> needed(List<T> list, String field) {
        if (list.isEmpty()) throw new JsonParseException("\"" + field + "\" is missing");
        return list;
    }

    private static Amount amount(JsonObject o, String field, String missing) {
        return Amount.parse(o.has(field) ? o.get(field).getAsString() : missing);
    }

    // --- When ---

    private static final Map<String, BiPredicate<Player, CharacterSheet>> TIMES = Map.ofEntries(
            Map.entry("below_half", (p, s) -> p.getHealth() < p.getMaxHealth() / 2),
            Map.entry("unhurt", (p, s) -> p.getHealth() >= p.getMaxHealth()),
            Map.entry("in_combat", (p, s) -> p instanceof ServerPlayer sp && RestEngine.inCombat(sp)),
            Map.entry("out_of_combat", (p, s) -> p instanceof ServerPlayer sp && !RestEngine.inCombat(sp)),
            Map.entry("in_darkness", (p, s) -> p.level().getMaxLocalRawBrightness(p.blockPosition()) <= 7),
            Map.entry("in_light", (p, s) -> p.level().getMaxLocalRawBrightness(p.blockPosition()) > 7),
            Map.entry("in_water", (p, s) -> p.isInWaterOrRain()),
            Map.entry("sneaking", (p, s) -> p.isCrouching()),
            Map.entry("no_armor", (p, s) -> ArmorClass.worn(p) == null),
            Map.entry("concentrating", (p, s) -> !s.getConcentratingSpellId().isEmpty()));

    /** One of the times above, or the name of a power or spell that must be running. */
    private static BiPredicate<Player, CharacterSheet> when(String word) {
        BiPredicate<Player, CharacterSheet> known = TIMES.get(word);
        return known != null ? known : (p, s) -> s.hasBuff(word, p.level().getGameTime());
    }

    // --- Potions and conditions ---

    /** A Minecraft or modded potion effect. A name nobody knows does nothing, so files may use mods that aren't there. */
    public record Potion(ResourceLocation id, int level, int ticks) {
        static Potion read(JsonObject o, int seconds) {
            return new Potion(new ResourceLocation(GsonHelper.getAsString(o, "potion")), Json.number(o, "level", 1, 1, 255), Json.number(o, "seconds", seconds, 1, 7200) * 20);
        }

        MobEffect effect() {
            return ForgeRegistries.MOB_EFFECTS.containsKey(id) ? ForgeRegistries.MOB_EFFECTS.getValue(id) : null;
        }

        public void give(LivingEntity to, LivingEntity from) {
            if (effect() != null) to.addEffect(new MobEffectInstance(effect(), ticks, level - 1), from);
        }
    }

    public static List<Potion> potions(JsonObject o) {
        return Json.objects(o, "potions").stream().map(p -> Potion.read(p, 10)).toList();
    }

    // --- Damage ---

    private static Perk extraDamage(JsonObject o, Source source) {
        Amount damage = amount(o, "damage", "0");
        DamageType element = Json.oneOf(DamageType.class, o, "element");
        String with = GsonHelper.getAsString(o, "with", "any");
        if (!Set.of("any", "melee", "ranged").contains(with)) throw new JsonParseException("\"with\" must be any, melee or ranged");
        int wait = Json.number(o, "every_seconds", 2, 0, 3600) * 20;
        boolean onlyCritical = GsonHelper.getAsBoolean(o, "only_critical", false);
        Condition condition = Json.oneOf(Condition.class, o, "condition");
        int seconds = Json.number(o, "condition_seconds", 3, 1, 600);
        Ability save = Json.oneOf(Ability.class, o, "save");
        List<Potion> potions = potions(o);
        return new Perk() {
            @Override
            public float onWeaponHit(WeaponHit hit) {
                if (with.equals("melee") && !hit.melee() || with.equals("ranged") && hit.melee() || onlyCritical && !hit.critical()) return 0;
                if (wait > 0 && !hit.sheet().tryUse("file:" + source.key(), hit.now(), wait)) return 0;
                int more = damage.roll(hit.sheet()::value) + (hit.critical() ? damage.roll(w -> 0) : 0);
                if (save == null || !Saves.resists(hit.victim(), save, hit.sheet().getFeatureDc(hit.sheet().getCharacterClass().getPrimaryAbility()), false)) {
                    if (condition != null) Conditions.apply(hit.victim(), condition, seconds * 20, hit.attacker());
                    for (Potion p : potions) p.give(hit.victim(), hit.attacker());
                }
                if (more > 0 && element != null) Fx.burst(hit.victim().level(), hit.victim().getBoundingBox().getCenter(), 0.8, Look.of(element));
                return element != null && Harm.isImmune(hit.victim(), element) ? 0 : more;
            }
        };
    }

    private static Perk lessDamage(JsonObject o, Source source) {
        float left = 1 - Json.number(o, "percent", 0, 0, 100) / 100f;
        Amount flat = amount(o, "amount", "0");
        String from = GsonHelper.getAsString(o, "from", "attacks");
        if (!Set.of("attacks", "magic", "everything").contains(from)) throw new JsonParseException("\"from\" must be attacks, magic or everything");
        int wait = Json.number(o, "every_seconds", 0, 0, 3600) * 20;
        return new Perk() {
            @Override
            public float onHurt(ServerPlayer p, CharacterSheet s, DamageSource damage, float amount) {
                boolean magic = Harm.isMagic(damage);
                boolean attack = !magic && damage.getEntity() instanceof LivingEntity && !damage.is(DamageTypeTags.IS_EXPLOSION);
                if (from.equals("attacks") && !attack || from.equals("magic") && !magic) return amount;
                if (wait > 0 && !s.tryUse("file:" + source.key(), p.level().getGameTime(), wait)) return amount;
                return Math.max(0, amount * left - flat.roll(s::value));
            }
        };
    }

    // --- Powers ---

    /** What code of an addon does when its power is used, by name. */
    static final Map<String, Power.Act> ACTIONS = new ConcurrentHashMap<>();

    /** The action of a power that a script does. */
    private static final String SCRIPT = "script";

    /** Uses with a name of their own, that powers and scripts can spend. */
    private static Pool points(JsonObject o, Source source, String id) {
        ToIntFunction<CharacterBuild> max;
        if (o.has("uses") && o.get("uses").isJsonObject()) {
            NavigableMap<Integer, Integer> byLevel = byLevel(GsonHelper.getAsJsonObject(o, "uses"), 1000);
            max = b -> upTo(byLevel, b.level);
        } else {
            Amount uses = amount(o, "uses", "1");
            max = b -> Math.max(1, uses.steady(b::value));
        }
        String back = GsonHelper.getAsString(o, "returns", "long_rest");
        int onShort = switch (back) {
            case "long_rest" -> 0;
            case "one_per_short_rest" -> 1;
            case "short_rest" -> Pool.ALL;
            default -> throw new JsonParseException("\"returns\" must be long_rest, short_rest or one_per_short_rest");
        };
        return source.draft.add(new Pool(source.draft.kind, id, onShort, b -> b.has(source.feature) ? max.applyAsInt(b) : 0));
    }

    /** Written like {"3": 4, "7": 5}: 4 from level 3 and 5 from level 7 on. */
    private static NavigableMap<Integer, Integer> byLevel(JsonObject o, int most) {
        NavigableMap<Integer, Integer> out = new TreeMap<>();
        for (String level : o.keySet()) out.put(Integer.parseInt(level), Json.number(o, level, 0, 0, most));
        return out;
    }

    private static int upTo(NavigableMap<Integer, Integer> byLevel, int level) {
        var now = byLevel.floorEntry(level);
        return now == null ? 0 : now.getValue();
    }

    private static Perk power(JsonObject o, Source source) {
        String id = GsonHelper.getAsString(o, "id", source.key());
        String name = GsonHelper.getAsString(o, "name", source.name);
        String icon = GsonHelper.getAsString(o, "icon", source.icon);
        int cost = Json.number(o, "cost", 1, 0, 1000);
        int wait = Json.number(o, "wait_seconds", 0, 0, 72000) * 20;
        String action = GsonHelper.getAsString(o, "action", "");
        boolean flips = GsonHelper.getAsBoolean(o, "switch", false);
        Pool pool = null;
        if (o.has("shares")) { // with another power, ours included
            String shared = GsonHelper.getAsString(o, "shares");
            pool = source.draft.pool(shared);
        } else if (o.has("uses")) {
            pool = points(o, source, id);
        } else if (wait == 0 && !flips && !action.equals(SCRIPT)) throw new JsonParseException("The power \"" + id + "\" needs \"uses\", \"shares\" or \"wait_seconds\"");

        if (!action.isEmpty() && !action.equals(SCRIPT) && !ACTIONS.containsKey(action)) throw new JsonParseException("No addon brings the action \"" + action + "\"");
        SpellDef cast = o.has("cast") ? source.draft.add(SpellDef.read(Content.within(source.draft.namespace, "power_" + id), withDefaults(GsonHelper.getAsJsonObject(o, "cast"), name, icon), null)) : null;
        int slot = Json.number(o, "slot_level", cast == null ? 1 : Math.max(1, cast.level()), 1, 9);
        Amount heal = amount(o, "heal", "0");
        Amount temporary = amount(o, "temporary_hit_points", "0");
        List<Potion> potions = potions(o);
        int runs = Json.number(o, "seconds", 0, 0, 7200) * 20;
        Look look = Look.byId(GsonHelper.getAsString(o, "look", "force"));

        Power power = new Power(id, icon, source.feature, 1, pool, pool == null ? 0 : cost, name, GsonHelper.getAsString(o, "description", source.description), GsonHelper.getAsString(o, "group", ""), flips ? id : null, (p, s) -> {
            if (flips) return s.flip(id) ? "on" : "off";
            long now = p.level().getGameTime();
            if (!s.isReady("file:power:" + id, now, wait)) throw new Power.Refused(name + " is not ready yet.");
            String told = "";
            if (cast != null) told = SpellCastingEngine.castFree(p, s, cast, slot);
            if (action.equals(SCRIPT)) told = Scripts.firePower(id, p, s);
            else if (!action.isEmpty()) told = ACTIONS.get(action).use(p, s);
            int healed = heal.roll(s::value);
            if (healed > 0) {
                p.heal(healed);
                told = "+" + healed + " hit points";
            }
            int more = temporary.roll(s::value);
            if (more > 0) TempHp.give(p, more);
            for (Potion potion : potions) potion.give(p, p);
            if (runs > 0) s.setBuff(id, now + runs);
            if (cast == null && !action.equals(SCRIPT)) {
                Fx.on(p, look);
                Fx.sound(p, "surge");
            }
            s.tryUse("file:power:" + id, now, wait);
            return told;
        });
        source.draft.add(power);
        return new Perk() {
            @Override
            public List<Power> powers() {
                return List.of(power);
            }
        };
    }

    private static JsonObject withDefaults(JsonObject spell, String name, String icon) {
        if (!spell.has("name")) spell.addProperty("name", name);
        if (!spell.has("icon")) spell.addProperty("icon", icon);
        if (!spell.has("description")) spell.addProperty("description", "");
        if (!spell.has("level")) spell.addProperty("level", 1);
        return spell;
    }

    // --- Choices ---

    /** A question the player answers. The answers bring effects of their own. */
    static final class ChoicePerk extends Perk {
        final String id;
        private final Choice choice;
        private final NavigableMap<Integer, Integer> counts;
        private final Map<String, List<Perk>> answers;

        /** @param counts how many picks from which level on */
        private ChoicePerk(String id, Choice choice, NavigableMap<Integer, Integer> counts, Map<String, List<Perk>> answers) {
            this.id = id;
            this.choice = choice;
            this.counts = counts;
            this.answers = answers;
        }

        Choice choice(int level) {
            return new Choice(choice.id(), choice.title(), choice.help(), upTo(counts, level), choice.maxEach(), choice.redoable(), choice.options());
        }

        List<Perk> chosen(List<String> picks) {
            List<Perk> out = new ArrayList<>();
            for (String p : picks) out.addAll(answers.getOrDefault(p, List.of()));
            return out;
        }
    }

    private static Perk choice(JsonObject o, Source source) {
        String id = source.parent + ".file_" + source.key();
        List<Choice.Option> options = new ArrayList<>();
        Map<String, List<Perk>> answers = new TreeMap<>();
        for (JsonObject one : needed(Json.objects(o, "options"), "options")) {
            String key = GsonHelper.getAsString(one, "id");
            Choice.Option option = new Choice.Option(key, GsonHelper.getAsString(one, "name"), GsonHelper.getAsString(one, "description", ""), GsonHelper.getAsString(one, "icon", source.icon));
            options.add(option);
            List<Perk> perks = new ArrayList<>();
            int n = 0;
            for (JsonObject effect : Json.objects(one, "effects")) {
                if (GsonHelper.getAsString(effect, "type", "").equals("choice")) throw new JsonParseException("A choice can't hold another choice");
                perks.add(read(effect, new Source(source.parent, source.feature, option.name(), option.description(), option.icon(), 100 * options.size() + n++, source.draft)));
            }
            answers.put(key, perks);
        }
        NavigableMap<Integer, Integer> counts = o.has("count") && o.get("count").isJsonObject() ? byLevel(GsonHelper.getAsJsonObject(o, "count"), options.size())
                : new TreeMap<>(Map.of(1, Json.number(o, "count", 1, 1, options.size())));
        Choice asked = new Choice(id, source.name + ": " + GsonHelper.getAsString(o, "title", "your choice"), GsonHelper.getAsString(o, "help", source.description), 1, 1,
                GsonHelper.getAsBoolean(o, "can_change", false), List.copyOf(options));
        return new ChoicePerk(id, asked, counts, answers);
    }
}
