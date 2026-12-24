package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Json;
import com.dfwm.ttrpg.data.PackRules;
import com.dfwm.ttrpg.item.ModItems;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.systems.WeaponProfile;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What spells need besides a slot: a focus or a pouch at hand, and for some of them something precious. */
public final class Materials {
    /** The kinds of focus. Items belong to a kind through the tags dfwm_ttrpg:focus/..., so packs can add wands of other mods. */
    public enum Focus {
        ARCANE("an arcane crystal"), DRUIDIC("a druidic sprig"), HOLY("a holy symbol"), MUSICAL("a lute");

        final String example;
        final TagKey<Item> tag = tag("focus/" + name().toLowerCase(java.util.Locale.ROOT));

        Focus(String example) {
            this.example = example;
        }
    }

    /** @param item an item, or a tag when it starts with # */
    public record Cost(String item, int count, boolean usedUp) {
        boolean is(ItemStack stack) {
            if (stack.isEmpty()) return false;
            if (item.startsWith("#")) return stack.is(TagKey.create(Registries.ITEM, new ResourceLocation(item.substring(1))));
            return new ResourceLocation(item).equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        }

        public String name() {
            return item.startsWith("#") ? new ResourceLocation(item.substring(1)).getPath().replace('_', ' ').replace('/', ' ')
                    : new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(item))).getHoverName().getString();
        }

        public String text() {
            return count == 1 ? name() : count + " " + name();
        }
    }

    private static final TagKey<Item> POUCH = tag("focus/any");

    /** Our spells with a material component in the free rules. */
    private static final Set<String> WITH_MATERIAL = Set.of(("dancing_lights light mending minor_illusion shillelagh true_strike alarm animal_friendship bane bless chromatic_orb color_spray false_life feather_fall "
            + "find_familiar goodberry grease hex hideous_laughter ice_knife jump longstrider mage_armor protection_from_evil sanctuary shield_of_faith sleep unseen_servant acid_arrow aid barkskin continual_flame darkness darkvision "
            + "detect_thoughts dragons_breath enhance_ability enlarge flame_blade flaming_sphere gust_of_wind heat_metal hold_person invisibility levitate locate_object moonbeam pass_without_trace phantasmal_force see_invisibility "
            + "shatter spider_climb spike_growth suggestion warding_bond web animate_dead clairvoyance fear fireball fly gaseous_form glyph_of_warding haste hypnotic_pattern lightning_bolt magic_circle revivify sleet_storm slow "
            + "spirit_guardians stinking_cloud tiny_hut water_breathing water_walk wind_wall banishment black_tentacles confusion faithful_hound fire_shield freedom_of_movement ice_storm polymorph resilient_sphere secret_chest "
            + "stoneskin vitriolic_sphere wall_of_fire arcane_hand cone_of_cold dispel_evil_and_good flame_strike greater_restoration hold_monster insect_plague passwall raise_dead summon_dragon wall_of_force wall_of_stone "
            + "chain_lightning circle_of_death create_undead disintegrate find_the_path flesh_to_stone forbiddance freezing_sphere globe_of_invulnerability heroes_feast mass_suggestion sunbeam true_seeing wall_of_ice "
            + "wall_of_thorns wind_walk arcane_sword delayed_blast_fireball regenerate resurrection reverse_gravity symbol antimagic_field antipathy befuddlement clone control_weather earthquake holy_aura sunburst foresight "
            + "imprisonment true_polymorph").split(" "));

    /** Our spells whose material has a price. About 300 gold pieces are a diamond. */
    private static final Map<String, List<Cost>> PRICED = Map.ofEntries(
            keep("chromatic_orb", "minecraft:amethyst_shard", 1), use("find_familiar", "#minecraft:candles", 1), use("protection_from_evil", "minecraft:glowstone_dust", 1),
            use("continual_flame", "minecraft:redstone", 4), keep("warding_bond", "minecraft:gold_ingot", 2),
            keep("clairvoyance", "minecraft:spyglass", 1), use("glyph_of_warding", "dfwm_ttrpg:diamond_dust", 2), use("magic_circle", "minecraft:quartz", 4), use("revivify", "minecraft:diamond", 1),
            keep("secret_chest", "minecraft:ender_chest", 1), use("stoneskin", "dfwm_ttrpg:diamond_dust", 1),
            use("greater_restoration", "dfwm_ttrpg:diamond_dust", 1), use("raise_dead", "minecraft:diamond", 2), keep("summon_dragon", "minecraft:gold_block", 1),
            keep("circle_of_death", "minecraft:ender_pearl", 1), keep("create_undead", "minecraft:obsidian", 1), keep("find_the_path", "minecraft:compass", 1), keep("forbiddance", "minecraft:redstone_block", 1),
            use("heroes_feast", "minecraft:golden_apple", 1), use("true_seeing", "minecraft:brown_mushroom", 1),
            keep("arcane_sword", "minecraft:golden_sword", 1), use("resurrection", "minecraft:diamond", 4), use("symbol", "dfwm_ttrpg:diamond_dust", 8),
            use("clone", "minecraft:diamond", 4), keep("holy_aura", "minecraft:gold_block", 1), keep("imprisonment", "minecraft:netherite_ingot", 1));

    private Materials() {}

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, new ResourceLocation(TtrpgMod.MOD_ID, path));
    }

    private static Map.Entry<String, List<Cost>> use(String spell, String item, int count) {
        return Map.entry(spell, List.of(new Cost(item, count, true)));
    }

    private static Map.Entry<String, List<Cost>> keep(String spell, String item, int count) {
        return Map.entry(spell, List.of(new Cost(item, count, false)));
    }

    static boolean usualFocus(String ourSpell) {
        return WITH_MATERIAL.contains(ourSpell);
    }

    static List<Cost> usualCosts(String ourSpell) {
        return PRICED.getOrDefault(ourSpell, List.of());
    }

    static List<Cost> read(JsonArray list) {
        List<Cost> out = new ArrayList<>();
        for (JsonElement e : list) {
            JsonObject o = GsonHelper.convertToJsonObject(e, "materials");
            String item = GsonHelper.getAsString(o, "item");
            if (!ResourceLocation.isValidResourceLocation(item.startsWith("#") ? item.substring(1) : item)) throw new JsonParseException("\"" + item + "\" is not an item or tag");
            out.add(new Cost(item, Json.number(o, "count", 1, 1, 64), GsonHelper.getAsBoolean(o, "used_up", true)));
        }
        return List.copyOf(out);
    }

    // --- Focus ---

    /** What this class uses. Classes of addons follow the lists they learn from; everyone else may use any kind. */
    public static Set<Focus> kinds(Set<CharacterClass> lists) {
        Set<Focus> out = EnumSet.noneOf(Focus.class);
        for (CharacterClass list : lists) {
            switch (list.name()) {
                case "BARD" -> out.add(Focus.MUSICAL);
                case "CLERIC", "PALADIN" -> out.add(Focus.HOLY);
                case "DRUID", "RANGER" -> out.add(Focus.DRUIDIC);
                case "SORCERER", "WARLOCK", "WIZARD" -> out.add(Focus.ARCANE);
                default -> {}
            }
        }
        return out.isEmpty() ? EnumSet.allOf(Focus.class) : out;
    }

    private static boolean isFocus(ItemStack stack, Set<Focus> kinds) {
        if (stack.isEmpty()) return false;
        PackRules.Found<Boolean> written = WeaponProfile.file(stack, PackRules.Item::focus);
        if (written != null) return written.value();
        return (stack.is(POUCH) || kinds.stream().anyMatch(k -> stack.is(k.tag)));
    }

    /** In the hotbar or the off hand. */
    private static boolean hasFocus(Player p, CharacterSheet sheet) {
        Set<Focus> kinds = kinds(sheet.build().spellLists());
        for (int i = 0; i < Inventory.getSelectionSize(); i++) if (isFocus(p.getInventory().getItem(i), kinds)) return true;
        return isFocus(p.getOffhandItem(), kinds);
    }

    /** One focus to start with, once per character. */
    public static void giveFocus(Player p, CharacterSheet sheet) {
        if (sheet.hasStarterFocus() || !TtrpgConfig.SPELLS_NEED_FOCUS.get()) return;
        sheet.setStarterFocus(true);
        if (!sheet.build().castsSpells() || hasFocus(p, sheet)) return;
        ItemStack stack = new ItemStack(switch (kinds(sheet.build().spellLists()).iterator().next()) {
            case ARCANE -> ModItems.ARCANE_CRYSTAL.get();
            case DRUIDIC -> ModItems.DRUIDIC_SPRIG.get();
            case HOLY -> ModItems.HOLY_SYMBOL.get();
            case MUSICAL -> ModItems.LUTE.get();
        });
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    // --- Asking and paying ---

    /** What keeps this player from casting the spell, or null. Works on both sides. */
    public static String missing(Player p, CharacterSheet sheet, SpellDef spell) {
        if (p.getAbilities().instabuild) return null;
        boolean subtle = sheet.hasBuff("subtle_spell", p.level().getGameTime());
        if (TtrpgConfig.SPELLS_NEED_FOCUS.get() && spell.needsFocus() && !subtle && !hasFocus(p, sheet)) {
            Set<Focus> kinds = kinds(sheet.build().spellLists());
            return "Needs " + (kinds.size() == 1 ? kinds.iterator().next().example : "a focus") + " or a component pouch in your hotbar or off hand.";
        }
        if (TtrpgConfig.SPELLS_COST_MATERIALS.get()) {
            for (Cost c : spell.materials()) if (count(p, c) < c.count) return "Needs " + c.text() + " in your inventory.";
        }
        return null;
    }

    public static int count(Player p, Cost c) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (c.is(p.getInventory().getItem(i))) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    static void pay(Player p, SpellDef spell) {
        if (!TtrpgConfig.SPELLS_COST_MATERIALS.get()) return;
        for (Cost c : spell.materials()) if (c.usedUp) take(p, c);
    }

    static void take(Player p, Cost c) {
        if (p.getAbilities().instabuild) return;
        int left = c.count;
        for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!c.is(stack)) continue;
            int n = Math.min(left, stack.getCount());
            stack.shrink(n);
            left -= n;
        }
        p.getInventory().setChanged();
    }

    /** One line for the explanation of a spell, or null. */
    public static String text(SpellDef s) {
        List<String> out = new ArrayList<>();
        if (TtrpgConfig.SPELLS_NEED_FOCUS.get() && s.needsFocus()) out.add("A focus or component pouch in your hotbar or off hand.");
        if (TtrpgConfig.SPELLS_COST_MATERIALS.get()) for (Cost c : s.materials()) out.add(c.text() + (c.usedUp ? ", used up." : ", which you keep."));
        return out.isEmpty() ? null : String.join(" ", out);
    }
}
