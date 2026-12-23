package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Takes a character away, with everything that was still at work on the player. */
public final class StartOver {
    private StartOver() {}

    /** @param keepLevels the new character may grow to the same level for free */
    public static void run(ServerPlayer p, CharacterSheet sheet, boolean keepLevels) {
        int level = sheet.isCreated() ? sheet.getLevel() : 1;
        if (sheet.isCreated()) {
            Concentration.end(p, sheet);
            if (sheet.isDowned()) CombatAndRestEngine.getUp(p, sheet, 1, "You start over.");
            sheet.forgetBuffs();
            Buffs.apply(p, sheet); // lands you and shows your own body again
        }
        sheet.startOver(keepLevels);
        PlayerAttributeSync.applyAll(p, sheet);
        ModNetwork.syncToPlayer(p, sheet);
        String free = keepLevels && level > 1 ? " It can grow to level " + level + " without experience." : "";
        p.sendSystemMessage(Component.literal("Your character is gone. Use the d20 button in your inventory to make a new one." + free));
    }
}
