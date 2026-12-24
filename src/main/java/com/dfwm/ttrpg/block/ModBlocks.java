package com.dfwm.ttrpg.block;

import com.dfwm.ttrpg.TtrpgMod;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, TtrpgMod.MOD_ID);

    public static final RegistryObject<Block> SCRIBE_TABLE = BLOCKS.register("scribe_table", () -> new ScribeTable(BlockBehaviour.Properties.of()
            .mapColor(MapColor.SAND).strength(2.5f).sound(SoundType.WOOD).ignitedByLava().noOcclusion().pushReaction(PushReaction.DESTROY)
            .lightLevel(s -> s.getValue(ScribeTable.RIGHT) ? 0 : 7))); // the candle stands on the left

    public static final RegistryObject<Block> IMMOVABLE_ROD = BLOCKS.register("immovable_rod", () -> new ImmovableRod(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).strength(0.5f, 1200).sound(SoundType.METAL).noOcclusion().pushReaction(PushReaction.BLOCK)));

    private ModBlocks() {}
}
