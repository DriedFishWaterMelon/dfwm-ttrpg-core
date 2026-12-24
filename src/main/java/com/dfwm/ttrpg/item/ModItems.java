package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.block.ModBlocks;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Comparator;

/** What characters carry. */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, TtrpgMod.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TtrpgMod.MOD_ID);

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, TtrpgMod.MOD_ID);
    private static final String USE_CHARGES = "Use to cast. Hold longer to spend more charges, up to ";

    public static final RegistryObject<Item> HANDBOOK = ITEMS.register("handbook", () -> new Handbook(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> COMPONENT_POUCH = one("component_pouch");
    public static final RegistryObject<Item> ARCANE_CRYSTAL = one("arcane_crystal");
    public static final RegistryObject<Item> DRUIDIC_SPRIG = one("druidic_sprig");
    public static final RegistryObject<Item> HOLY_SYMBOL = one("holy_symbol");
    public static final RegistryObject<Item> LUTE = one("lute");
    public static final RegistryObject<Item> DIAMOND_DUST = ITEMS.register("diamond_dust", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> HOURGLASS = ITEMS.register("hourglass", () -> new Hourglass(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SPELL_SCROLL = ITEMS.register("spell_scroll", () -> new SpellScroll(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<Item> POTION_OF_HEALING = potion("potion_of_healing", 2, 2, Rarity.COMMON);
    public static final RegistryObject<Item> POTION_OF_GREATER_HEALING = potion("potion_of_greater_healing", 4, 4, Rarity.UNCOMMON);
    public static final RegistryObject<Item> POTION_OF_SUPERIOR_HEALING = potion("potion_of_superior_healing", 8, 8, Rarity.RARE);
    public static final RegistryObject<Item> POTION_OF_SUPREME_HEALING = potion("potion_of_supreme_healing", 10, 20, Rarity.EPIC);
    public static final RegistryObject<Item> ANTITOXIN = ITEMS.register("antitoxin", () -> new Antitoxin(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> HEALERS_KIT = ITEMS.register("healers_kit", () -> new Hints.Plain(new Item.Properties().durability(10),
            "Gets a downed friend up at once, without magic", "Use it on them. Enough for 10 times"));
    public static final RegistryObject<Item> ALCHEMISTS_FIRE = vial("alchemists_fire", Vial.Kind.FIRE);
    public static final RegistryObject<Item> ACID = vial("acid", Vial.Kind.ACID);
    public static final RegistryObject<Item> HOLY_WATER = vial("holy_water", Vial.Kind.HOLY);

    public static final RegistryObject<Item> WAND_OF_MAGIC_MISSILES = ITEMS.register("wand_of_magic_missiles", () -> new ChargedItem(magic(Rarity.UNCOMMON), null, 7, 1, 3,
            n -> new ChargedItem.Spell("magic_missile", n), "Casts Magic Missile. 1d6 + 1 charges return each day", USE_CHARGES + "3"));
    public static final RegistryObject<Item> WAND_OF_FIREBALLS = ITEMS.register("wand_of_fireballs", () -> new ChargedItem(magic(Rarity.RARE), new AttunedItem.Need("a spellcaster", s -> s.build().castsSpells()), 7, 1, 3,
            n -> new ChargedItem.Spell("fireball", 2 + n), "Casts Fireball. 1d6 + 1 charges return each day", USE_CHARGES + "3"));
    public static final RegistryObject<Item> STAFF_OF_HEALING = ITEMS.register("staff_of_healing", () -> new ChargedItem(magic(Rarity.RARE), new AttunedItem.Need("a bard, cleric or druid", ModItems::isHealer), 10, 4, 5,
            n -> n < 5 ? new ChargedItem.Spell("cure_wounds", n) : new ChargedItem.Spell("mass_cure_wounds", 5), "Casts Cure Wounds, and Mass Cure Wounds with 5 charges. 1d6 + 4 return each day", USE_CHARGES + "5"));

    public static final RegistryObject<Item> BAG_OF_HOLDING = ITEMS.register("bag_of_holding", () -> new BagOfHolding(magic(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> IMMOVABLE_ROD = ITEMS.register("immovable_rod", () -> new RodItem(ModBlocks.IMMOVABLE_ROD.get(), magic(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> GOGGLES_OF_NIGHT = ITEMS.register("goggles_of_night", () -> new WornItem(magic(Rarity.UNCOMMON), ArmorItem.Type.HELMET, "goggles_of_night",
            "Darkvision for 18 blocks, or 18 more if you have it already", "Wear them, then switch Darkvision on in the feature wheel"));
    public static final RegistryObject<Item> BOOTS_OF_ELVENKIND = ITEMS.register("boots_of_elvenkind", () -> new WornItem(magic(Rarity.UNCOMMON), ArmorItem.Type.BOOTS, "boots_of_elvenkind",
            "Your steps make no sound, and hiding is easier", "Monsters notice you only within 8 blocks, unless you run"));
    public static final RegistryObject<Item> CLOAK_OF_PROTECTION = ITEMS.register("cloak_of_protection", () -> new AttunedItem(magic(Rarity.UNCOMMON), AttunedItem.ANYONE,
            "+1 to Armor Class and saving throws", "Works while you carry it"));
    public static final RegistryObject<Item> DECANTER_OF_ENDLESS_WATER = ITEMS.register("decanter_of_endless_water", () -> new Decanter(magic(Rarity.UNCOMMON)));

    public static final RegistryObject<EntityType<Vial.Thrown>> THROWN_VIAL = ENTITIES.register("thrown_vial", () -> EntityType.Builder.<Vial.Thrown>of(Vial.Thrown::new, MobCategory.MISC)
            .sized(0.25f, 0.25f).clientTrackingRange(4).updateInterval(10).build("thrown_vial"));

    static {
        ITEMS.register("scribe_table", () -> new BlockItem(ModBlocks.SCRIBE_TABLE.get(), new Item.Properties()));
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.dfwm_ttrpg")).icon(() -> new ItemStack(ARCANE_CRYSTAL.get())).displayItems((where, out) -> {
            for (RegistryObject<Item> i : ITEMS.getEntries().stream().toList()) if (i != SPELL_SCROLL) out.accept((ItemLike) i.get());
            SpellRegistry.all().stream().sorted(Comparator.comparingInt(SpellDef::level).thenComparing(SpellDef::name)).forEach(s -> out.accept(SpellScroll.of(s.id())));
        }).build());
    }

    private ModItems() {}

    private static RegistryObject<Item> one(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(1)));
    }

    private static Item.Properties magic(Rarity rarity) {
        return new Item.Properties().stacksTo(1).rarity(rarity);
    }

    private static RegistryObject<Item> potion(String name, int dice, int flat, Rarity rarity) {
        return ITEMS.register(name, () -> new HealingPotion(new Item.Properties().stacksTo(16).rarity(rarity), dice, flat));
    }

    private static RegistryObject<Item> vial(String name, Vial.Kind kind) {
        return ITEMS.register(name, () -> new Vial(new Item.Properties().stacksTo(16), kind));
    }

    /** Bards, clerics and druids, and classes of addons that learn what they learn. */
    private static boolean isHealer(CharacterSheet s) {
        SpellDef all = SpellRegistry.get("dfwm_ttrpg:mass_cure_wounds");
        return all != null && s.build().spellLists().stream().anyMatch(all.classes()::contains);
    }
}
