package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Lying on the ground at 0 hit points, and being helped up by hand. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Downed {
    /** Holding use repeats every 4 ticks. After a longer break the help starts over. */
    private static final int BREAK_TICKS = 12;
    private static final Map<UUID, Help> HELPERS = new HashMap<>();

    private record Help(UUID whom, long since, long last) {}

    private Downed() {}

    /** Before the first death save there is a moment without failures, and after each one too. */
    static boolean mayFail(CharacterSheet sheet, long now) {
        return CharacterSheet.isCooldownReady(sheet.getLastDeathFailure(), now, TtrpgConfig.SECONDS_BETWEEN_DEATH_FAILURES.get() * 20L);
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Player other) || TtrpgConfig.HELP_UP_SECONDS.get() <= 0) return;
        boolean down = event.getLevel().isClientSide() ? other.getPose() == Pose.SWIMMING && other.isCurrentlyGlowing() && !other.isInWater()
                : PlayerSheetCapability.get(other).filter(CharacterSheet::isDowned).isPresent();
        if (!down) return;
        event.setCanceled(true); // or the food in the hand would be eaten
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer p && other instanceof ServerPlayer friend) help(p, friend);
    }

    /** Called again and again while the helper holds use. */
    public static void help(ServerPlayer p, ServerPlayer friend) {
        if (!p.isAlive() || p.isSpectator() || PlayerSheetCapability.get(p).filter(CharacterSheet::isDowned).isPresent()) return;
        CharacterSheet sheet = PlayerSheetCapability.get(friend).filter(CharacterSheet::isDowned).orElse(null);
        if (sheet == null) return;
        long now = p.level().getGameTime();
        Help before = HELPERS.get(p.getUUID());
        boolean goesOn = before != null && before.whom.equals(friend.getUUID()) && now >= before.last && now - before.last <= BREAK_TICKS;
        long since = goesOn ? before.since : now;
        long left = TtrpgConfig.HELP_UP_SECONDS.get() * 20L - (now - since);
        if (left > 0) {
            HELPERS.put(p.getUUID(), new Help(friend.getUUID(), since, now));
            String seconds = (left + 19) / 20 + " s";
            p.displayClientMessage(Component.literal("Helping " + friend.getGameProfile().getName() + " up: " + seconds), true);
            friend.displayClientMessage(Component.literal(p.getGameProfile().getName() + " is helping you up: " + seconds), true);
            return;
        }
        HELPERS.remove(p.getUUID());
        Fx.on(friend, Look.HEAL);
        CombatAndRestEngine.getUp(friend, sheet, 1, p.getGameProfile().getName() + " helped you up.");
    }

    /** Downed players lie on the ground, for everyone to see. */
    static void lie(ServerPlayer p, boolean down) {
        if (down) p.setForcedPose(Pose.SWIMMING);
        else if (p.getForcedPose() == Pose.SWIMMING) p.setForcedPose(null);
    }

    static void forget(ServerPlayer p) {
        HELPERS.remove(p.getUUID());
    }
}
