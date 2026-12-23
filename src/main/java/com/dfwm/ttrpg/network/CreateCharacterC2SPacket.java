package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.Materials;
import com.dfwm.ttrpg.systems.PlayerAttributeSync;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A finished new character. The server re-checks every decision through {@link Choices}. */
public record CreateCharacterC2SPacket(CompoundTag build) {
    public static void encode(CreateCharacterC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeNbt(msg.build);
    }

    public static CreateCharacterC2SPacket decode(FriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        return new CreateCharacterC2SPacket(tag != null ? tag : new CompoundTag());
    }

    public static void handle(CreateCharacterC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            PlayerSheetCapability.get(player).filter(sheet -> !sheet.isCreated() && sheet.missingContent().isEmpty()).ifPresent(sheet -> {
                CharacterBuild build = CharacterBuild.load(msg.build);
                if (!Choices.isLegalNewCharacter(build)) {
                    player.displayClientMessage(Component.literal("The server does not allow this character. Check your choices and try again.").withStyle(ChatFormatting.RED), false);
                    return;
                }
                sheet.create(build);
                PlayerAttributeSync.applyAll(player, sheet);
                player.setHealth(player.getMaxHealth());
                Materials.giveFocus(player, sheet);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
