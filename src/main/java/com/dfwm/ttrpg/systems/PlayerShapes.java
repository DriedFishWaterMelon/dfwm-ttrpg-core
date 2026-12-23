package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.network.ShapeS2CPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Tells everyone who can see a player which animal they look like. */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class PlayerShapes {
    private static final Map<UUID, String> SHOWN = new HashMap<>();

    private PlayerShapes() {}

    static void update(ServerPlayer player, Set<String> buffs) {
        String shape = Buffs.SHAPES.stream().filter(buffs::contains).findFirst().orElse("");
        if (shape.equals(SHOWN.getOrDefault(player.getUUID(), ""))) return;
        SHOWN.put(player.getUUID(), shape);
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player), new ShapeS2CPacket(player.getId(), shape));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer seen) || !(event.getEntity() instanceof ServerPlayer viewer)) return;
        String shape = SHOWN.getOrDefault(seen.getUUID(), "");
        if (!shape.isEmpty()) ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new ShapeS2CPacket(seen.getId(), shape));
    }

    /** The player's entity changes when they log in, respawn or travel, so the shape is sent again. */
    static void forget(ServerPlayer player) {
        SHOWN.remove(player.getUUID());
    }
}
