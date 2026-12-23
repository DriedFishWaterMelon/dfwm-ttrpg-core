package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;


/** The local player's character sheet as last sent by the server. */
public final class ClientSheetState {
    private static final CharacterSheet CLIENT_SHEET = new CharacterSheet();

    private ClientSheetState() {}

    public static CharacterSheet getSheet() {
        return CLIENT_SHEET;
    }

    public static void handleSyncSheet(CompoundTag tag) {
        CLIENT_SHEET.loadNbt(tag);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CharacterSheetScreen open) open.refresh();
        if (mc.screen instanceof ChoiceScreen open) open.synced();
        if (CLIENT_SHEET.isCreated()) CharacterCreation.reset(); // kept until the server has accepted it
        if (mc.player != null) {
            PlayerSheetCapability.get(mc.player).ifPresent(s -> s.loadNbt(tag));
        }
    }
}
