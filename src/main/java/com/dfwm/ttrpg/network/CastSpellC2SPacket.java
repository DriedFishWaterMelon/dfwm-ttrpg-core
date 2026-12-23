package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record CastSpellC2SPacket(String spellId, int slotLevel, boolean asRitual) {
    public static void encode(CastSpellC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.spellId != null ? msg.spellId : "", ModNetwork.NAME);
        buf.writeVarInt(msg.slotLevel);
        buf.writeBoolean(msg.asRitual);
    }

    public static CastSpellC2SPacket decode(FriendlyByteBuf buf) {
        return new CastSpellC2SPacket(buf.readUtf(ModNetwork.NAME), buf.readVarInt(), buf.readBoolean());
    }

    public static void handle(CastSpellC2SPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ModNetwork.actor(ctx);
            if (player == null) return;
            PlayerSheetCapability.get(player).ifPresent(sheet -> {
                if (!sheet.isCreated() || sheet.isDowned()) return;
                String targetSpell = (msg.spellId == null || msg.spellId.isEmpty())
                        ? sheet.getLastSpellId()
                        : msg.spellId;
                SpellCastingEngine.castSpell(player, sheet, targetSpell, msg.slotLevel, msg.asRitual);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.setPacketHandled(true);
    }
}
