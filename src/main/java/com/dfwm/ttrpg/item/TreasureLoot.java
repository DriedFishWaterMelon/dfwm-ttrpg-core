package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

/** Puts a magic item into some treasure chests. Which ones there are is an item tag, so packs can add and remove some. */
public final class TreasureLoot extends LootModifier {
    static final Supplier<Codec<TreasureLoot>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(i -> codecStart(i).apply(i, TreasureLoot::new)));
    private static final TagKey<Item> TREASURE = TagKey.create(Registries.ITEM, new ResourceLocation(TtrpgMod.MOD_ID, "treasure"));

    private TreasureLoot(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (ScrollLoot.isTreasure(context) && context.getRandom().nextInt(100) < TtrpgConfig.MAGIC_ITEM_LOOT_CHANCE.get()) {
            ItemStack found = random(context.getRandom());
            if (!found.isEmpty()) loot.add(found);
        }
        return loot;
    }

    private static int weight(ItemStack stack) {
        Rarity rarity = stack.getRarity();
        return rarity == Rarity.EPIC ? 1 : rarity == Rarity.RARE ? 2 : 4;
    }

    /** Rare ones half as often as the others, epic ones a quarter as often. */
    public static ItemStack random(RandomSource rng) {
        List<ItemStack> all = ForgeRegistries.ITEMS.tags().getTag(TREASURE).stream().map(ItemStack::new).toList();
        int at = all.isEmpty() ? 0 : rng.nextInt(all.stream().mapToInt(TreasureLoot::weight).sum());
        for (ItemStack stack : all) if ((at -= weight(stack)) < 0) return stack;
        return ItemStack.EMPTY;
    }
}
