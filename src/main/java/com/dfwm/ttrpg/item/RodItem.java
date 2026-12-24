package com.dfwm.ttrpg.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/** The Immovable Rod in the hand. Unlike other blocks it can be set into the empty air. */
public final class RodItem extends BlockItem {
    private static final double REACH = 2.5;

    RodItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        Hints.add(out, "Stays wherever you put it, even in the air", "Use to fix it in front of you, and use it again to take it back");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        BlockPos at = BlockPos.containing(p.getEyePosition().add(p.getLookAngle().scale(REACH)));
        if (!level.getBlockState(at).canBeReplaced() || !level.mayInteract(p, at)) return InteractionResultHolder.pass(held);
        InteractionResult done = held.useOn(new UseOnContext(level, p, hand, held, new BlockHitResult(at.getCenter(), Direction.UP, at, true)));
        return new InteractionResultHolder<>(done, held);
    }
}
