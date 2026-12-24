package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

/** Puts a scroll into some treasure chests, those of other mods included: every loot table whose path starts with chests/. */
public final class ScrollLoot extends LootModifier {
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, TtrpgMod.MOD_ID);
    private static final Supplier<Codec<ScrollLoot>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(i -> codecStart(i).apply(i, ScrollLoot::new)));

    static {
        SERIALIZERS.register("scrolls", CODEC);
        SERIALIZERS.register("treasure", TreasureLoot.CODEC);
    }

    private ScrollLoot(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }

    /** The chests of dungeons, temples and the like, but not those of villages. */
    static boolean isTreasure(LootContext context) {
        String table = context.getQueriedLootTableId().getPath();
        return table.startsWith("chests/") && !table.contains("village");
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (isTreasure(context) && context.getRandom().nextInt(100) < TtrpgConfig.SCROLL_LOOT_CHANCE.get()) {
            ItemStack scroll = random(context.getRandom(), context.getLevel().dimension() == Level.OVERWORLD ? 0 : context.getLevel().dimension() == Level.END ? 4 : 2);
            if (!scroll.isEmpty()) loot.add(scroll);
        }
        return loot;
    }

    /** Each level is half as likely as the one before. @param farther makes it better by up to this many levels */
    public static ItemStack random(RandomSource rng, int farther) {
        int level = 1 + rng.nextInt(farther + 1);
        while (level < 9 && rng.nextBoolean()) level++;
        int wanted = level;
        List<SpellDef> fitting = SpellRegistry.all().stream().filter(s -> s.level() == wanted && !s.classes().isEmpty()).toList();
        return fitting.isEmpty() ? ItemStack.EMPTY : SpellScroll.of(fitting.get(rng.nextInt(fitting.size())).id());
    }
}
