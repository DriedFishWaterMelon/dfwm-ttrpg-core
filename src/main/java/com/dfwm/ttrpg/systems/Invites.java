package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Magic that would carry another player away asks them first, in the chat. */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Invites {
    private static final int OPEN_TICKS = 60 * 20;
    private static final Map<UUID, Invite> OPEN = new HashMap<>();

    /** @param go gets the player as they are when they accept: dying makes a new one */
    private record Invite(int until, Consumer<ServerPlayer> go) {}

    private Invites() {}

    /** @return whether they are gone already, because nobody has to be asked here */
    public static boolean ask(ServerPlayer who, String question, String answer, Consumer<ServerPlayer> go) {
        if (!TtrpgConfig.PLAYERS_ARE_ASKED.get()) {
            go.accept(who);
            return true;
        }
        OPEN.put(who.getUUID(), new Invite(who.server.getTickCount() + OPEN_TICKS, go));
        who.sendSystemMessage(Component.literal(question + " ").append(Component.literal("[" + answer + "]")
                .withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/ttrpg accept")))));
        return false;
    }

    /** @return whether there was something to accept */
    public static boolean accept(ServerPlayer who) {
        Invite invite = OPEN.remove(who.getUUID());
        if (invite == null || who.server.getTickCount() > invite.until || !who.isAlive()) return false;
        invite.go.accept(who);
        return true;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        OPEN.clear();
    }
}
