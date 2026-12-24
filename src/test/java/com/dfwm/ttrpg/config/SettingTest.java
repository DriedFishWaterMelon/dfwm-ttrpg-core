package com.dfwm.ttrpg.config;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingTest {
    @Test
    void onlyValuesTheSettingCanHaveAreAccepted() {
        assertEquals(TtrpgConfig.Recovery.COOLDOWNS, TtrpgConfig.RECOVERY.read("cooldowns"));
        assertNull(TtrpgConfig.RECOVERY.read("never"));
        assertEquals(90, TtrpgConfig.SLOT_SECONDS.read("90"));
        for (String wrong : new String[]{"", "ten", "1.5", "NaN", "Infinity", "-1", "1e12"}) assertNull(TtrpgConfig.SLOT_SECONDS.read(wrong), wrong);
        assertEquals(false, TtrpgConfig.SHORT_RESTS_TOO.read("FALSE"));
        assertNull(TtrpgConfig.SHORT_RESTS_TOO.read("1"));
    }

    @Test
    void everySettingCanReadItsOwnUsualValueAndSaysWhatItDoes() {
        Set<String> names = new HashSet<>();
        for (TtrpgConfig.Rule<?> r : TtrpgConfig.rules()) check(r, names);
        names.clear();
        for (Mine.Option<?> o : Mine.all()) check(o, names);
    }

    private static void check(Setting<?> s, Set<String> names) {
        assertEquals(s.usual(), s.read(s.usual().toString()), s.name());
        assertFalse(s.about().isBlank(), s.name());
        assertTrue(names.add(s.name()), s.name() + " is there twice");
    }

    @Test
    void namesAreShownAsWords() {
        assertEquals("Fight seconds", Setting.words("fightSeconds"));
        assertEquals("Middle right", Setting.words("MIDDLE_RIGHT"));
    }
}
