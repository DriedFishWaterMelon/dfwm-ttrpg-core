package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.PowerEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Uses something from the feature wheel. PowerEngine checks that the character has it and can pay for it. */
public record UsePowerC2SPacket(String power) {
    public static void encode(UsePowerC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.power, ModNetwork.NAME);
    }

    public static UsePowerC2SPacket decode(FriendlyByteBuf buf) {
        return new UsePowerC2SPacket(buf.readUtf(ModNetwork.NAME));
    }

    public static void handle(UsePowerC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ModNetwork.actor(ctx.get());
            Power power = Power.get(msg.power);
            if (player == null || power == null) return;
            PlayerSheetCapability.get(player).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet -> {
                PowerEngine.use(player, sheet, power);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
