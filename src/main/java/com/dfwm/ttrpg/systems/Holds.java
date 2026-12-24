package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Hold;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shows everyone near which creatures are under a spell. It only watches: whatever ends the spell, be it time, damage, milk or
 * lost concentration, the picture ends with it.
 */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Holds {
    /** Shorter than this nobody could see it. */
    private static final int SHORTEST = 20;
    private static final int LONGEST = 72_000;
    private static final Map<LivingEntity, EnumMap<Hold, Kept>> SHOWN = new HashMap<>();

    private record Kept(Look look, long until) {}

    private Holds() {}

    /** Call it when the magic has already taken hold. */
    public static void begin(LivingEntity e, Hold hold, Look look, int ticks) {
        if (e.level().isClientSide() || ticks < SHORTEST) return;
        show(e, hold, Fx.chosen(look), ticks);
    }

    /** The target of Hex and its kind. */
    public static void mark(ServerPlayer owner, CharacterSheet sheet, LivingEntity t) {
        var spell = SpellRegistry.get(sheet.getConcentratingSpellId());
        if (spell != null) begin(t, Hold.MARKED, spell.shortId().equals("hunters_mark") ? Look.NATURE : Look.ELDRITCH, (int) Math.min(LONGEST, sheet.getConcentrationExpiryTick() - owner.level().getGameTime()));
    }

    /** What is shown on this creature now. */
    public static Set<Hold> on(LivingEntity e) {
        var kept = SHOWN.get(e);
        return kept == null ? Set.of() : Set.copyOf(kept.keySet());
    }

    private static void show(LivingEntity e, Hold hold, Look look, int ticks) {
        SHOWN.computeIfAbsent(e, k -> new EnumMap<>(Hold.class)).put(hold, new Kept(look, e.level().getGameTime() + ticks));
        Fx.hold(e, hold, look, ticks, null);
    }

    private static boolean lasts(LivingEntity e, Hold hold) {
        if (!e.isAlive() || e.isRemoved()) return false;
        return switch (hold) {
            case DOMINATED -> e.getPersistentData().hasUUID("dfwm_ttrpg_owner") && !Minions.isSummoned(e);
            case CHANGED -> e.getPersistentData().contains("dfwm_ttrpg_true_form");
            case LIFTED -> e.hasEffect(MobEffects.LEVITATION);
            case MARKED -> e.getServer().getPlayerList().getPlayers().stream().anyMatch(p -> PlayerSheetCapability.get(p).filter(s -> e.getUUID().equals(s.getMarkedTargetUuid())).isPresent());
            default -> Conditions.has(e, Condition.valueOf(hold.name()));
        };
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SHOWN.isEmpty() || event.getServer().getTickCount() % 4 != 0) return;
        for (Iterator<Map.Entry<LivingEntity, EnumMap<Hold, Kept>>> all = SHOWN.entrySet().iterator(); all.hasNext(); ) {
            var one = all.next();
            LivingEntity e = one.getKey();
            for (Hold hold : List.copyOf(one.getValue().keySet())) {
                if (lasts(e, hold)) continue;
                Kept was = one.getValue().remove(hold);
                Fx.hold(e, hold, was.look, 0, null);
            }
            if (one.getValue().isEmpty()) all.remove();
        }
    }

    /** For those who come near later. Conditions are saved with the world, so after a restart they are picked up here too. */
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof LivingEntity e) || !(event.getEntity() instanceof ServerPlayer viewer)) return;
        for (Condition c : Condition.values()) {
            Hold hold = Hold.of(c);
            if (Conditions.has(e, c) && !on(e).contains(hold)) SHOWN.computeIfAbsent(e, k -> new EnumMap<>(Hold.class)).put(hold, new Kept(hold.look, e.level().getGameTime() + Conditions.left(e, c)));
        }
        var kept = SHOWN.get(e);
        if (kept != null) kept.forEach((hold, k) -> Fx.hold(e, hold, k.look, (int) Math.max(1, k.until - e.level().getGameTime()), viewer));
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SHOWN.clear();
    }
}
