package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One lasting spell at a time. Ending it undoes everything it kept up, on the caster, on allies and on enemies. */
public final class Concentration {
    /** What to undo. Not saved: logging out ends concentration. */
    private static final Map<UUID, List<Runnable>> UNDO = new HashMap<>();

    private Concentration() {}

    public static void begin(ServerPlayer player, CharacterSheet sheet, String spellId, long until) {
        end(player, sheet);
        sheet.setConcentration(spellId, until);
    }

    /** Remembers something to undo when the player's present concentration ends. */
    public static void onEnd(ServerPlayer player, Runnable undo) {
        UNDO.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(undo);
    }

    /** Ends it against the player's will, and tells them. */
    public static void lose(ServerPlayer player, CharacterSheet sheet) {
        SpellDef spell = SpellRegistry.get(sheet.getConcentratingSpellId());
        end(player, sheet);
        if (spell == null) return;
        Fx.sound(player, "concentration_lost");
        player.displayClientMessage(Component.literal("You lose concentration: " + spell.name() + " ends.").withStyle(ChatFormatting.RED), true);
    }

    public static void end(ServerPlayer player, CharacterSheet sheet) {
        List<Runnable> undo = UNDO.remove(player.getUUID());
        if (undo != null) undo.forEach(Runnable::run);
        if (sheet.getConcentratingSpellId().isEmpty()) return;
        sheet.setConcentration("", 0L);
        sheet.setMarkedTarget(null);
        for (ServerPlayer p : player.server.getPlayerList().getPlayers()) {
            PlayerSheetCapability.get(p).ifPresent(s -> {
                if (s.endBuffsFrom(player.getUUID()) && p != player) ModNetwork.syncToPlayer(p, s);
            });
        }
        sheet.endBuffsFrom(player.getUUID());
        PlayerAttributeSync.applyAll(player, sheet);
        States.follow(player, sheet);
    }
}
