package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** The look a player gives all of their magic. @param look null for what each spell looks like by itself */
public record MagicLookC2SPacket(Look look) {
    public static void encode(MagicLookC2SPacket m, FriendlyByteBuf buf) {
        buf.writeNullable(m.look, FriendlyByteBuf::writeEnum);
    }

    public static MagicLookC2SPacket decode(FriendlyByteBuf buf) {
        return new MagicLookC2SPacket(buf.readNullable(b -> b.readEnum(Look.class)));
    }

    public static void handle(MagicLookC2SPacket m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            PlayerSheetCapability.get(player).filter(s -> s.isCreated()).ifPresent(sheet -> {
                sheet.setMagicLook(m.look);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
