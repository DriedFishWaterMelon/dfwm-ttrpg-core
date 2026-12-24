package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.TtrpgConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.food.FoodData;
import net.minecraftforge.event.entity.living.LivingHealEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Knows who is in a fight, and keeps food from healing where the rules don't want it. */
public final class Fights {
    private static final StackWalker CALLERS = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final double LEAST = 10;
    private static final Map<UUID, Long> LAST = new HashMap<>();

    private Fights() {}

    /** Someone was hit, or is being hunted. */
    static void goOn(ServerPlayer p) {
        LAST.put(p.getUUID(), p.level().getGameTime());
    }

    public static boolean isFighting(ServerPlayer p) {
        Long last = LAST.get(p.getUUID());
        long ago = last == null ? Long.MAX_VALUE : p.level().getGameTime() - last;
        return ago >= 0 && ago < 20L * TtrpgConfig.FIGHT_SECONDS.get();
    }

    public static void forget(ServerPlayer p) {
        LAST.remove(p.getUUID());
    }

    /** Whether the heal comes from a full stomach. Minecraft doesn't say, so this looks at who is calling. */
    static boolean isFromFood() {
        return CALLERS.walk(frames -> frames.limit(24).anyMatch(f -> FoodData.class.isAssignableFrom(f.getDeclaringClass())));
    }

    /**
     * Whether this is a body mending by itself, as mods do that replace healing by food. They heal a little at a time and outside of any effect.
     * Potions and our own spells and features count as help, even when they heal only 1.
     */
    static boolean isByItself(float amount) {
        return amount <= 1 && CALLERS.walk(frames -> frames.limit(24).map(StackWalker.StackFrame::getDeclaringClass).noneMatch(c ->
                MobEffect.class.isAssignableFrom(c) || c == PowerEngine.class || c.getPackageName().equals("com.dfwm.ttrpg.spell") || c.getPackageName().equals("com.dfwm.ttrpg.data")));
    }

    /** How far food may heal. */
    static double limit(ServerPlayer p) {
        double share = TtrpgConfig.FOOD_HEALING_LIMIT.get() / 100.0;
        return share == 0 ? 0 : Math.min(p.getMaxHealth(), Math.max(LEAST, p.getMaxHealth() * share));
    }

    static void healByFood(LivingHealEvent event, ServerPlayer p) {
        double room = limit(p) - p.getHealth();
        if (room <= 0 || isFighting(p) && !TtrpgConfig.FOOD_HEALS_IN_FIGHTS.get()) {
            p.getFoodData().addExhaustion(-6 * event.getAmount()); // Minecraft is about to charge exactly this much
            event.setCanceled(true);
            return;
        }
        double share = Math.max(1, p.getMaxHealth() / 20.0) * TtrpgConfig.FOOD_HEALING_SPEED.get();
        event.setAmount((float) Math.min(room, event.getAmount() * share));
    }
}
