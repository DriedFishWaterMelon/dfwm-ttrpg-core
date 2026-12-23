package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Function;

/**
 * What files say about monsters and items of Minecraft and other mods: data/(anything)/ttrpg/monsters and .../items.
 * Every field is optional and is looked up on its own: first files that name the thing itself, then files that name a
 * tag it is in, and among equals the file read last. What no file says is worked out from the thing itself elsewhere.
 */
public final class PackRules {
    public static final List<String> KINDS = List.of("monsters", "items");

    /** An answer and the file it comes from. */
    public record Found<T>(T value, String file) {}

    /** @param targets ids, or tags with a # in front */
    public record Monster(String file, List<String> targets, Map<Ability, Integer> saves, Integer armorClass, List<DamageType> resistances, List<DamageType> weaknesses,
                          List<DamageType> immunities, Boolean uncontrollable, Boolean spellcaster) {}

    public enum Weight { NONE, LIGHT, MEDIUM, HEAVY }

    public record Item(String file, List<String> targets, WeaponMastery mastery, Boolean noMastery, Boolean finesse, Weight armor, Boolean focus) {}

    private static volatile List<Monster> monsters = List.of();
    private static volatile List<Item> items = List.of();

    private PackRules() {}

    /** @param files by kind and then by id, ours included */
    public static List<String> load(Map<String, Map<String, String>> files) {
        List<String> problems = new ArrayList<>();
        monsters = read(files, "monsters", problems, PackRules::monster);
        items = read(files, "items", problems, PackRules::item);
        return problems;
    }

    private interface Reader<T> {
        T read(String file, List<String> targets, JsonObject o);
    }

    private static <T> List<T> read(Map<String, Map<String, String>> files, String kind, List<String> problems, Reader<T> reader) {
        List<T> first = new ArrayList<>();
        List<T> later = new ArrayList<>();
        files.getOrDefault(kind, Map.of()).forEach((id, text) -> {
            try {
                JsonObject o = GsonHelper.convertToJsonObject(JsonParser.parseString(text), "the file");
                if (GsonHelper.getAsBoolean(o, "disabled", false)) return;
                List<String> targets = Json.strings(o, "for");
                if (targets.isEmpty()) throw new JsonParseException("\"for\" is missing. Write an id such as minecraft:zombie, or a tag such as #minecraft:skeletons");
                for (String t : targets) if (ResourceLocation.tryParse(t.startsWith("#") ? t.substring(1) : t) == null) throw new JsonParseException("\"" + t + "\" is not an id");
                (id.startsWith("dfwm_ttrpg:") ? first : later).add(reader.read(id, targets, o)); // packs win over us
            } catch (RuntimeException e) {
                problems.add("Skipped data/" + id.substring(0, id.indexOf(':')) + "/ttrpg/" + kind + "/" + id.substring(id.indexOf(':') + 1) + ".json: " + e.getMessage());
            }
        });
        first.addAll(later);
        return List.copyOf(first);
    }

    private static Monster monster(String file, List<String> targets, JsonObject o) {
        Map<Ability, Integer> saves = new EnumMap<>(Ability.class);
        JsonObject written = GsonHelper.getAsJsonObject(o, "saves", new JsonObject());
        for (String a : written.keySet()) saves.put(Json.oneOf(Ability.class, a, "saves"), Json.number(written, a, 0, -20, 50));
        return new Monster(file, targets, saves, o.has("armor_class") ? (Integer) Json.number(o, "armor_class", 10, 0, 40) : null, listOrNull(o, "resistances"), listOrNull(o, "weaknesses"),
                listOrNull(o, "immunities"), flag(o, "uncontrollable"), flag(o, "spellcaster"));
    }

    private static Item item(String file, List<String> targets, JsonObject o) {
        boolean none = o.has("mastery") && GsonHelper.getAsString(o, "mastery").equals("none");
        return new Item(file, targets, none ? null : Json.oneOf(WeaponMastery.class, o, "mastery"), o.has("mastery") ? (Boolean) none : null, flag(o, "finesse"), Json.oneOf(Weight.class, o, "armor"), flag(o, "focus"));
    }

    private static Boolean flag(JsonObject o, String field) {
        return o.has(field) ? (Boolean) GsonHelper.getAsBoolean(o, field) : null;
    }

    private static List<DamageType> listOrNull(JsonObject o, String field) {
        return o.has(field) ? Json.list(DamageType.class, o, field) : null;
    }

    /**
     * @param id    of the monster
     * @param inTag whether it is in a tag, written without the #
     * @param field what to look for; null when a file doesn't say
     * @return null when no file says anything
     */
    public static <T> Found<T> monster(String id, BiPredicate<String, String> inTag, Function<Monster, T> field) {
        return find(monsters, Monster::targets, Monster::file, id, inTag, field);
    }

    public static <T> Found<T> item(String id, BiPredicate<String, String> inTag, Function<Item, T> field) {
        return find(items, Item::targets, Item::file, id, inTag, field);
    }

    private static <E, T> Found<T> find(List<E> all, Function<E, List<String>> targets, Function<E, String> file, String id, BiPredicate<String, String> inTag, Function<E, T> field) {
        Found<T> byTag = null;
        for (int i = all.size() - 1; i >= 0; i--) {
            E e = all.get(i);
            T value = field.apply(e);
            if (value == null) continue;
            if (targets.apply(e).contains(id)) return new Found<>(value, file.apply(e));
            if (byTag == null) for (String t : targets.apply(e)) if (t.startsWith("#") && inTag.test(id, t.substring(1))) byTag = new Found<>(value, file.apply(e));
        }
        return byTag;
    }
}
