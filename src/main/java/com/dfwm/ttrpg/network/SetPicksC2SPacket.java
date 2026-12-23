package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Choice;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.systems.PlayerAttributeSync;
import com.dfwm.ttrpg.systems.RestEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** Answers one decision on an existing character: a new level's pick, or a change to prepared spells or masteries. */
public record SetPicksC2SPacket(String choiceId, List<String> picks) {
    private static final int MAX_PICKS = 128; // a level 20 spellbook has 44

    public static void encode(SetPicksC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.choiceId, ModNetwork.NAME);
        buf.writeCollection(msg.picks, (b, s) -> b.writeUtf(s, ModNetwork.NAME));
    }

    public static SetPicksC2SPacket decode(FriendlyByteBuf buf) {
        String id = buf.readUtf(ModNetwork.NAME);
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_PICKS) throw new IllegalArgumentException("Too many picks: " + count);
        String[] picks = new String[count];
        for (int i = 0; i < count; i++) picks[i] = buf.readUtf(ModNetwork.NAME);
        return new SetPicksC2SPacket(id, List.of(picks));
    }

    public static void handle(SetPicksC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            PlayerSheetCapability.get(player).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
                String why = change(player, sheet, msg);
                if (why != null && !why.isEmpty()) player.displayClientMessage(Component.literal(why), true);
                ModNetwork.syncToPlayer(player, sheet); // also when refused: the client already shows the new picks
            });
        });
        ctx.get().setPacketHandled(true);
    }

    /** Returns why not, empty for picks no window offers, or null when done. */
    private static String change(ServerPlayer player, CharacterSheet sheet, SetPicksC2SPacket msg) {
        if (sheet.isDowned()) return "You can't do that now.";
        CharacterBuild build = sheet.build();
        Choice choice = Choices.find(build, msg.choiceId);
        if (choice == null || !choice.isComplete(msg.picks)) return "";
        List<String> before = build.picks(choice.id());
        boolean unfinished = !choice.isComplete(before);
        if (!choice.redoable()) {
            // A locked decision may only be finished, never changed: earlier picks must stay.
            if (!unfinished || !msg.picks.containsAll(before)) return "";
        } else if (!unfinished && RestEngine.inCombat(player)) return "You can't change that in combat.";
        build.setPicks(choice.id(), msg.picks);
        Choices.prune(build);
        PlayerAttributeSync.applyAll(player, sheet);
        return null;
    }
}
