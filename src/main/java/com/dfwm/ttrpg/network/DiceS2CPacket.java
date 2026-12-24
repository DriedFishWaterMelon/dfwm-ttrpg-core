package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.sheet.DiceTray.Die;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** What a player just rolled, and what came of it. @param important also said when the player switched off everything about dice */
public record DiceS2CPacket(String text, List<Die> dice, boolean important) {
    public static final int MOST = 60;

    public static void encode(DiceS2CPacket p, FriendlyByteBuf buf) {
        buf.writeUtf(p.text, 1000);
        buf.writeCollection(p.dice, (b, d) -> {
            b.writeByte(d.sides());
            b.writeByte(d.value());
            b.writeBoolean(d.counts());
        });
        buf.writeBoolean(p.important);
    }

    public static DiceS2CPacket decode(FriendlyByteBuf buf) {
        return new DiceS2CPacket(buf.readUtf(1000), buf.readList(b -> new Die(b.readUnsignedByte(), b.readUnsignedByte(), b.readBoolean())), buf.readBoolean());
    }

    public static void handle(DiceS2CPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.dfwm.ttrpg.client.DicePictures.add(p)));
        ctx.get().setPacketHandled(true);
    }
}
