package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.config.TtrpgConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.Map;
import java.util.function.Supplier;

/** All rules of the server, after some were changed. Forge itself only sends them when a player joins. */
public record RulesS2CPacket(Map<String, String> rules) {
    public static void encode(RulesS2CPacket m, FriendlyByteBuf buf) {
        ChangeRulesC2SPacket.write(m.rules, buf);
    }

    public static RulesS2CPacket decode(FriendlyByteBuf buf) {
        return new RulesS2CPacket(ChangeRulesC2SPacket.read(buf));
    }

    public static void handle(RulesS2CPacket m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> TtrpgConfig.accept(m.rules));
        ctx.get().setPacketHandled(true);
    }
}
