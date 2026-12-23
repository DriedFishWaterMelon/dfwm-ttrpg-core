package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Comparator;

/** What a caster carries. */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, TtrpgMod.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TtrpgMod.MOD_ID);

    public static final RegistryObject<Item> COMPONENT_POUCH = one("component_pouch");
    public static final RegistryObject<Item> ARCANE_CRYSTAL = one("arcane_crystal");
    public static final RegistryObject<Item> DRUIDIC_SPRIG = one("druidic_sprig");
    public static final RegistryObject<Item> HOLY_SYMBOL = one("holy_symbol");
    public static final RegistryObject<Item> LUTE = one("lute");
    public static final RegistryObject<Item> DIAMOND_DUST = ITEMS.register("diamond_dust", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> HOURGLASS = ITEMS.register("hourglass", () -> new Hourglass(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SPELL_SCROLL = ITEMS.register("spell_scroll", () -> new SpellScroll(new Item.Properties().stacksTo(16)));

    static {
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.dfwm_ttrpg")).icon(() -> new ItemStack(ARCANE_CRYSTAL.get())).displayItems((where, out) -> {
            for (RegistryObject<Item> i : ITEMS.getEntries().stream().toList()) if (i != SPELL_SCROLL) out.accept((ItemLike) i.get());
            SpellRegistry.all().stream().sorted(Comparator.comparingInt(SpellDef::level).thenComparing(SpellDef::name)).forEach(s -> out.accept(SpellScroll.of(s.id())));
        }).build());
    }

    private ModItems() {}

    private static RegistryObject<Item> one(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(1)));
    }
}
