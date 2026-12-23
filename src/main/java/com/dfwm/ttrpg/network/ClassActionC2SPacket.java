package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.Buffs;
import com.dfwm.ttrpg.systems.Concentration;
import com.dfwm.ttrpg.systems.RestEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Resting, and how dice rolls are shown. */
public record ClassActionC2SPacket(Action action) {
    public enum Action { SHORT_REST, SPEND_HIT_DIE, TOGGLE_DICE_CHAT, TOGGLE_DICE_PICTURES, STOP_CONCENTRATING, END_GASEOUS_FORM }

    public static void encode(ClassActionC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
    }

    public static ClassActionC2SPacket decode(FriendlyByteBuf buf) {
        return new ClassActionC2SPacket(buf.readEnum(Action.class));
    }

    public static void handle(ClassActionC2SPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) return;
            PlayerSheetCapability.get(player).ifPresent(sheet -> {
                if (!sheet.isCreated()) return;
                if (msg.action == Action.TOGGLE_DICE_CHAT || msg.action == Action.TOGGLE_DICE_PICTURES) {
                    if (msg.action == Action.TOGGLE_DICE_CHAT) sheet.setDiceInChat(!sheet.isDiceInChat());
                    else sheet.setDicePictures(!sheet.hasDicePictures());
                    ModNetwork.syncToPlayer(player, sheet);
                    return;
                }
                if (sheet.isDowned() || ModNetwork.actor(ctx) == null) return;
                switch (msg.action) {
                    case SHORT_REST -> RestEngine.begin(player, sheet);
                    case SPEND_HIT_DIE -> RestEngine.spendHitDie(player, sheet);
                    case STOP_CONCENTRATING -> {
                        Concentration.end(player, sheet);
                        Buffs.apply(player, sheet);
                    }
                    case END_GASEOUS_FORM -> {
                        sheet.endBuff("gaseous_form");
                        Buffs.apply(player, sheet);
                    }
                    default -> {}
                }
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.setPacketHandled(true);
    }
}
