package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.client.fx.Shapes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Which animal a player looks like now, or an empty name for none. */
public record ShapeS2CPacket(int player, String shape) {
    public static void encode(ShapeS2CPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.player);
        buf.writeUtf(m.shape, 32);
    }

    public static ShapeS2CPacket decode(FriendlyByteBuf buf) {
        return new ShapeS2CPacket(buf.readVarInt(), buf.readUtf(32));
    }

    public static void handle(ShapeS2CPacket m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Shapes.set(m.player, m.shape)));
        ctx.get().setPacketHandled(true);
    }
}
