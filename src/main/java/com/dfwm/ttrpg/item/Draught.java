package com.dfwm.ttrpg.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** A bottle to drink from, or to pour into a friend. */
public abstract class Draught extends Item {
    private static final int DRINKING_TICKS = 20;
    /** Holding use asks again and again, and one bottle at a time is enough. */
    private static final int POURING_TICKS = 20;

    Draught(Properties properties) {
        super(properties);
    }

    /** Why it would be wasted on this player, or null. */
    abstract String whyNot(Player p);

    abstract void work(ServerPlayer p);

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return DRINKING_TICKS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack held = p.getItemInHand(hand);
        String whyNot = whyNot(p);
        if (whyNot != null) {
            Hints.tell(p, whyNot);
            return InteractionResultHolder.fail(held);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(held);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return stack;
        work(p);
        return emptied(stack, p);
    }

    /** Gives it to a friend, downed or not. */
    public void pour(ServerPlayer from, ServerPlayer to, InteractionHand hand) {
        if (from.getCooldowns().isOnCooldown(this)) return;
        String name = to.getGameProfile().getName();
        if (whyNot(to) != null) {
            Hints.tell(from, name + " doesn't need it.");
            return;
        }
        from.getCooldowns().addCooldown(this, POURING_TICKS);
        to.level().playSound(null, to.blockPosition(), SoundEvents.GENERIC_DRINK, to.getSoundSource(), 0.7f, 1.0f);
        Hints.tell(from, "You give " + name + " your " + getDescription().getString() + ".");
        Hints.tell(to, from.getGameProfile().getName() + " gives you a " + getDescription().getString() + ".");
        work(to);
        from.setItemInHand(hand, emptied(from.getItemInHand(hand), from));
    }

    private static ItemStack emptied(ItemStack stack, ServerPlayer p) {
        if (p.getAbilities().instabuild) return stack;
        stack.shrink(1);
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (stack.isEmpty()) return bottle;
        if (!p.getInventory().add(bottle)) p.drop(bottle, false);
        return stack;
    }
}
