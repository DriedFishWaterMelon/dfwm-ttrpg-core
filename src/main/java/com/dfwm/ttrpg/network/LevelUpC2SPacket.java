package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.PlayerAttributeSync;
import com.dfwm.ttrpg.systems.RestEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Buys the next character level with Minecraft experience levels. */
public record LevelUpC2SPacket() {
    public static void encode(LevelUpC2SPacket msg, FriendlyByteBuf buf) {}

    public static LevelUpC2SPacket decode(FriendlyByteBuf buf) {
        return new LevelUpC2SPacket();
    }

    public static void handle(LevelUpC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ModNetwork.actor(ctx.get());
            if (player == null) return;
            PlayerSheetCapability.get(player).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet -> {
                int cost = sheet.levelUpCost();
                boolean free = player.getAbilities().instabuild;
                if (sheet.getLevel() >= TtrpgConfig.MAX_LEVEL.get() || !free && player.experienceLevel < cost) return;
                if (RestEngine.inCombat(player)) {
                    player.displayClientMessage(Component.literal("You can't level up while an enemy is hunting you."), true);
                    return;
                }
                if (!Choices.missing(sheet.build()).isEmpty()) return;
                if (!free) player.giveExperienceLevels(-cost);
                sheet.levelUp();
                PlayerAttributeSync.applyAll(player, sheet);
                Fx.sound(player, "level_up");
                Fx.on(player, Look.HOLY);
                ModNetwork.syncToPlayer(player, sheet);
            });
        });
        ctx.get().setPacketHandled(true);
    }
}
