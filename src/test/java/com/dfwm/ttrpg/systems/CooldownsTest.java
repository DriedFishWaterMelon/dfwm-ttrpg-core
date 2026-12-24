package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.ChoicesTest;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.electronwill.nightconfig.core.CommentedConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CooldownsTest {
    private final CharacterSheet wizard = new CharacterSheet();

    @BeforeEach
    void cooldownsOn() {
        TtrpgConfig.SERVER_SPEC.setConfig(CommentedConfig.inMemory());
        rules("COOLDOWNS");
        wizard.create(ChoicesTest.finish(ChoicesTest.start("elf", "sage", CharacterClass.WIZARD)));
    }

    @AfterEach
    void usualRules() {
        TtrpgConfig.SERVER_SPEC.setConfig(null);
    }

    private static void rules(String recovery) {
        Map<String, String> all = new HashMap<>();
        for (TtrpgConfig.Rule<?> r : TtrpgConfig.rules()) all.put(r.name(), r.usual().toString());
        all.put("recoveryMode", recovery);
        all.put("slotSeconds", "100");
        TtrpgConfig.accept(all);
    }

    private void wait(int seconds, boolean give) {
        for (int i = 0; i < seconds; i++) Cooldowns.pass(wizard, give);
    }

    private int slots() {
        return wizard.getCurrentSpellSlots()[0];
    }

    @Test
    void slotsReturnOneAfterTheOther() {
        int all = slots();
        wizard.consumeSpellSlot(1);
        wizard.consumeSpellSlot(1);
        assertEquals("1:40", Cooldowns.left(wizard, Cooldowns.slot(1)));
        wait(99, true);
        assertEquals(all - 2, slots());
        assertEquals("0:01", Cooldowns.left(wizard, Cooldowns.slot(1)));
        wait(1, true);
        assertEquals(all - 1, slots());
        assertEquals("1:40", Cooldowns.left(wizard, Cooldowns.slot(1)));
        wait(100, true);
        assertEquals(all, slots());
        assertEquals("", Cooldowns.left(wizard, Cooldowns.slot(1)));
        wait(500, true);
        wizard.consumeSpellSlot(1);
        assertEquals("1:40", Cooldowns.left(wizard, Cooldowns.slot(1)), "time without anything missing isn't saved up");
    }

    @Test
    void theClientOnlyCounts() {
        int all = slots();
        wizard.consumeSpellSlot(1);
        wait(300, false);
        assertEquals(all - 1, slots());
        assertEquals("0:01", Cooldowns.left(wizard, Cooldowns.slot(1)));
    }

    @Test
    void theTimeIsSavedAndStopsWhileWaiting() {
        int all = slots();
        wizard.consumeSpellSlot(1);
        wait(60, true);
        CharacterSheet loaded = new CharacterSheet();
        loaded.loadNbt(wizard.saveNbt());
        assertEquals("0:40", Cooldowns.left(loaded, Cooldowns.slot(1)));
        wizard.setCooldownsWaiting(true);
        wait(200, true);
        assertEquals(all - 1, slots());
        assertEquals("paused", Cooldowns.left(wizard, Cooldowns.slot(1)));
    }

    @Test
    void nothingReturnsByItselfWhenRestsAreUsed() {
        rules("RESTS");
        wizard.consumeSpellSlot(1);
        assertFalse(Cooldowns.pass(wizard, true));
        assertEquals("", Cooldowns.left(wizard, Cooldowns.slot(1)));
    }

    @Test
    void featsCanHaveACooldownWhileTheRestNeedsSleep() {
        Map<String, String> all = new HashMap<>();
        for (TtrpgConfig.Rule<?> r : TtrpgConfig.rules()) all.put(r.name(), r.usual().toString());
        all.put("featsReturn", "COOLDOWNS");
        all.put("featSeconds", "50");
        TtrpgConfig.accept(all);
        int slots = slots();
        String spell = wizard.build().picks("background.spell").get(0);
        wizard.consumeSpellSlot(1);
        wizard.useFreeCast(spell);
        wait(50, true);
        assertTrue(wizard.hasFreeCast(spell));
        assertEquals(slots - 1, slots());
        wizard.useFreeCast(spell);
        wizard.recover(Recovers::onLongRest);
        assertFalse(wizard.hasFreeCast(spell));
        assertEquals(slots, slots());
        assertEquals("one free cast per cooldown.", Turns.words(Recovers.FEATS.mark("one free cast per long rest.")));
        assertEquals("Once per Long Rest.", Turns.words("Once per Long Rest."));
        assertEquals("Each Long Rest you can.", Turns.words(Recovers.SPECIES_TRAITS.mark("Each Long Rest you can.")));
    }
}
