package com.dfwm.ttrpg.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Holds the wire ID of a deleted packet so later IDs don't shift. Does nothing. */
public final class RetiredPacket {
    public static void encode(RetiredPacket msg, FriendlyByteBuf buf) {}

    public static RetiredPacket decode(FriendlyByteBuf buf) {
        buf.skipBytes(buf.readableBytes());
        return new RetiredPacket();
    }

    public static void handle(RetiredPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().setPacketHandled(true);
    }
}
