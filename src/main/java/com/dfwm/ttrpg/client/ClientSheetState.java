package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.Cooldowns;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/** The local player's character sheet as last sent by the server. */
public final class ClientSheetState {
    private static final CharacterSheet CLIENT_SHEET = new CharacterSheet();

    private ClientSheetState() {}

    public static CharacterSheet getSheet() {
        return CLIENT_SHEET;
    }

    private static int ticks;

    /** Counts along with the server, so that the time shown is right without asking it every second. */
    static void tick(Minecraft mc) {
        if (!mc.isPaused() && ++ticks % 20 == 0) Cooldowns.pass(CLIENT_SHEET, false);
    }

    /** What the character had run out of and has again. */
    private static List<String> returned(int[] slots, Map<Pool, Integer> uses, List<String> free) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (slots[i] == 0 && CLIENT_SHEET.getCurrentSpellSlots()[i] > 0) out.add("a level " + (i + 1) + " slot");
        uses.forEach((pool, left) -> {
            if (left == 0 && CLIENT_SHEET.left(pool) > 0) out.add(pool.displayName());
        });
        for (String id : free) if (!CLIENT_SHEET.freeCastsUsed().contains(id) && SpellRegistry.get(id) != null) out.add("a free " + SpellRegistry.get(id).name());
        return out;
    }

    public static void handleSyncSheet(CompoundTag tag) {
        boolean tells = CLIENT_SHEET.isCreated() && Cooldowns.areOn() && Mine.SAY_WHAT_RETURNED.get();
        int[] slots = CLIENT_SHEET.getCurrentSpellSlots().clone();
        int[] most = tells ? CLIENT_SHEET.getMaxSpellSlots() : slots;
        for (int i = 0; i < 9; i++) if (most[i] == 0) slots[i] = 1; // had none to run out of
        Map<Pool, Integer> uses = new LinkedHashMap<>();
        if (tells) for (Pool p : Pool.values()) if (CLIENT_SHEET.max(p) > 0) uses.put(p, CLIENT_SHEET.left(p));
        List<String> free = List.copyOf(CLIENT_SHEET.freeCastsUsed());
        CLIENT_SHEET.loadNbt(tag);
        Minecraft mc = Minecraft.getInstance();
        if (tells && CLIENT_SHEET.isCreated() && mc.player != null) {
            List<String> back = returned(slots, uses, free);
            if (!back.isEmpty()) ClientInput.hint(mc, "You have " + String.join(" and ", back) + " again.");
        }
        if (mc.screen instanceof CharacterSheetScreen open) open.refresh();
        if (mc.screen instanceof ChoiceScreen open) open.synced();
        if (CLIENT_SHEET.isCreated()) CharacterCreation.reset(); // kept until the server has accepted it
        if (mc.player != null) {
            PlayerSheetCapability.get(mc.player).ifPresent(s -> s.loadNbt(tag));
        }
    }
}
