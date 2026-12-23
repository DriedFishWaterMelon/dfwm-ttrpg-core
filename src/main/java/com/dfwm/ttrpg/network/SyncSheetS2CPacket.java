package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.client.ClientSheetState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record SyncSheetS2CPacket(CompoundTag sheetNbt) {
    public static void encode(SyncSheetS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeNbt(msg.sheetNbt);
    }

    public static SyncSheetS2CPacket decode(FriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        return new SyncSheetS2CPacket(tag != null ? tag : new CompoundTag());
    }

    public static void handle(SyncSheetS2CPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientSheetState.handleSyncSheet(msg.sheetNbt)));
        ctx.setPacketHandled(true);
    }
}
