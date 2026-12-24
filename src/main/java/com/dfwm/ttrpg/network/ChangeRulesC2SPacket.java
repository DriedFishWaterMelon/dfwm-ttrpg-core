package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.PlayerAttributeSync;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** World rules changed in the settings window. Only the owner may do that, see {@link #isAllowed}. */
public record ChangeRulesC2SPacket(Map<String, String> changes) {
    private static final int NAME = 64;

    public static void encode(ChangeRulesC2SPacket m, FriendlyByteBuf buf) {
        write(m.changes, buf);
    }

    public static ChangeRulesC2SPacket decode(FriendlyByteBuf buf) {
        return new ChangeRulesC2SPacket(read(buf));
    }

    static void write(Map<String, String> rules, FriendlyByteBuf buf) {
        buf.writeMap(rules, (b, s) -> b.writeUtf(s, NAME), (b, s) -> b.writeUtf(s, NAME));
    }

    static Map<String, String> read(FriendlyByteBuf buf) {
        return buf.readMap(FriendlyByteBuf.limitValue(LinkedHashMap::new, 500), b -> b.readUtf(NAME), b -> b.readUtf(NAME));
    }

    /** What Minecraft calls the owner level. In a singleplayer world its owner only has it while cheats are on. */
    public static final int OWNER = 4;

    /** The owner of a singleplayer or LAN world with cheats on, or an operator of the highest level on a separate server. */
    public static boolean isAllowed(ServerPlayer p) {
        return p.hasPermissions(OWNER) && (p.server.isDedicatedServer() || p.server.isSingleplayerOwner(p.getGameProfile()));
    }

    /** For the command: also the server console, but no command blocks. */
    public static boolean isAllowed(CommandSourceStack from) {
        return from.hasPermission(OWNER) && (!(from.getEntity() instanceof ServerPlayer p) || isAllowed(p));
    }

    public static void handle(ChangeRulesC2SPacket m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            if (!isAllowed(player)) {
                player.displayClientMessage(Component.literal("Only the owner can change the rules of this world, with cheats on."), true);
                return;
            }
            Map<TtrpgConfig.Rule<?>, Object> valid = new LinkedHashMap<>();
            m.changes.forEach((name, text) -> {
                TtrpgConfig.Rule<?> rule = TtrpgConfig.rule(name);
                Object value = rule == null ? null : rule.read(text);
                if (value != null && !value.equals(rule.get())) valid.put(rule, value);
            });
            if (valid.isEmpty()) return;
            TtrpgConfig.change(valid);
            spread(player.server);
            player.createCommandSourceStack().sendSuccess(() -> Component.literal(valid.size() == 1 ? "Saved 1 rule." : "Saved " + valid.size() + " rules."), true);
        });
        ctx.get().setPacketHandled(true);
    }

    /** After rules changed: everyone online plays by them and sees them at once. */
    public static void spread(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            PlayerSheetCapability.get(p).ifPresent(s -> {
                PlayerAttributeSync.applyAll(p, s);
                if (!p.connection.connection.isMemoryConnection()) ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new RulesS2CPacket(TtrpgConfig.written()));
                ModNetwork.syncToPlayer(p, s);
            });
        }
    }
}
