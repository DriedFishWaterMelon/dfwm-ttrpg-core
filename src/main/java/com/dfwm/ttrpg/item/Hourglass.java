package com.dfwm.ttrpg.item;

import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.RestEngine;
import com.dfwm.ttrpg.systems.StartOver;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** Lets a player make their character anew. Has no recipe: packs decide how players get one. */
public final class Hourglass extends Item {
    private static final int TICKS = 60;

    Hourglass(Properties properties) {
        super(properties);
    }

    private static String whyNot(ServerPlayer p) {
        CharacterSheet sheet = PlayerSheetCapability.get(p).orElse(null);
        if (sheet == null || !sheet.isCreated()) return "You have no character yet.";
        if (sheet.isDowned()) return "Not while you are down.";
        return RestEngine.inCombat(p) ? "Not while an enemy is hunting you." : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> out, TooltipFlag flag) {
        out.add(Component.literal("Hold use: your character is gone for good,").withStyle(ChatFormatting.GRAY));
        out.add(Component.literal("and you make a new one from the start").withStyle(ChatFormatting.GRAY));
        out.add(Component.literal("Levels you already had cost nothing again").withStyle(ChatFormatting.BLUE));
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return TICKS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        String whyNot = player instanceof ServerPlayer p ? whyNot(p) : null;
        if (whyNot != null) {
            player.displayClientMessage(Component.literal(whyNot), true);
            return InteractionResultHolder.fail(held);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(held);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof ServerPlayer p) || whyNot(p) != null) return stack;
        PlayerSheetCapability.get(p).ifPresent(sheet -> StartOver.run(p, sheet, true));
        level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, p.getSoundSource(), 1.0f, 0.7f);
        if (!p.getAbilities().instabuild) stack.shrink(1);
        return stack;
    }
}
