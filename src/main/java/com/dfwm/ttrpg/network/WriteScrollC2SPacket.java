package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.Scrolls;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** The button on the character sheet that writes the shown spell on paper. */
public record WriteScrollC2SPacket(String spellId) {
    public static void encode(WriteScrollC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.spellId, ModNetwork.NAME);
    }

    public static WriteScrollC2SPacket decode(FriendlyByteBuf buf) {
        return new WriteScrollC2SPacket(buf.readUtf(ModNetwork.NAME));
    }

    public static void handle(WriteScrollC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ModNetwork.actor(ctx.get());
            SpellDef spell = SpellRegistry.get(msg.spellId);
            if (player == null || spell == null) return;
            PlayerSheetCapability.get(player).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet -> {
                Scrolls.write(player, sheet, spell);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
