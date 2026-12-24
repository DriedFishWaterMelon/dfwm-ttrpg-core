package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.config.TtrpgConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.List;

/** A book about classes, subclasses and spells. Everyone gets one when they first join. */
public final class Handbook extends Item {
    private static final String GIVEN = "dfwm_ttrpg_handbook";

    Handbook(Properties properties) {
        super(properties);
    }

    /** Once for each player and world. Forge keeps this part of their data when they die. */
    public static void welcome(Player p) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.getBoolean(GIVEN) || !TtrpgConfig.GIVE_HANDBOOK.get()) return;
        kept.putBoolean(GIVEN, true);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        ItemStack book = new ItemStack(ModItems.HANDBOOK.get());
        if (!p.getInventory().add(book)) p.drop(book, false);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, "Every class, subclass and spell", "Use to read");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> com.dfwm.ttrpg.client.HandbookScreen::open);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }
}
