package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.Scrolls;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Writes a prepared spell on paper, or learns one from a scroll the player carries. */
public record ScribeC2SPacket(String spellId, boolean learn) {
    public static void encode(ScribeC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.spellId, ModNetwork.NAME);
        buf.writeBoolean(msg.learn);
    }

    public static ScribeC2SPacket decode(FriendlyByteBuf buf) {
        return new ScribeC2SPacket(buf.readUtf(ModNetwork.NAME), buf.readBoolean());
    }

    public static void handle(ScribeC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ModNetwork.actor(ctx.get());
            SpellDef spell = SpellRegistry.get(msg.spellId);
            if (player == null || spell == null) return;
            PlayerSheetCapability.get(player).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet -> {
                if (msg.learn) Scrolls.learn(player, sheet, spell);
                else Scrolls.write(player, sheet, spell);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
