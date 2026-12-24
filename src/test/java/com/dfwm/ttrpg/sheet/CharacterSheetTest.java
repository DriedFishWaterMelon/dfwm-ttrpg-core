package com.dfwm.ttrpg.sheet;

import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.data.ChoicesTest;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CharacterSheetTest {
    private static CharacterSheet make(CharacterClass clazz, String species, String background) {
        CharacterSheet s = new CharacterSheet();
        s.create(ChoicesTest.finish(ChoicesTest.start(species, background, clazz)));
        return s;
    }

    @Test
    void levelUpAddsOnlyTheNewSlotsAndKeepsPreparedSpells() {
        CharacterSheet s = make(CharacterClass.WIZARD, "elf", "soldier");
        List<String> prepared = s.build().picks("class.spells");
        s.consumeSpellSlot(1);
        s.consumeSpellSlot(1);
        s.levelUp();
        s.levelUp(); // level 3: 4 first-level slots, two of them already spent
        assertEquals(3, s.getLevel());
        assertEquals(2, s.getCurrentSpellSlots()[0]);
        assertEquals(2, s.getCurrentSpellSlots()[1]);
        assertEquals(3, s.getHitDiceRemaining());
        assertEquals(prepared, s.build().picks("class.spells"));
        assertFalse(Choices.missing(s.build()).isEmpty(), "new spells to prepare");
    }

    @Test
    void aFourthAttunementEndsTheOldest() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "elf", "soldier");
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertEquals(List.of(), s.attune(first, "Cloak", 3));
        assertEquals(List.of(), s.attune(second, "Wand", 3));
        s.attune(UUID.randomUUID(), "Staff", 3);
        assertEquals(List.of("Cloak"), s.attune(UUID.randomUUID(), "Ring", 3));
        CharacterSheet loaded = new CharacterSheet();
        loaded.loadNbt(s.saveNbt());
        assertFalse(loaded.isAttuned(first));
        assertEquals(List.of("Wand", "Staff"), loaded.attune(UUID.randomUUID(), "Rod", 2), "a lower limit also applies to older ones, and the order is saved");
        assertFalse(loaded.isAttuned(second));
    }

    /** The names in the save file must never change, or players lose what they had. */
    @Test
    void everyPartOfTheSheetIsSavedUnderItsOldName() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "elf", "soldier");
        UUID friend = UUID.randomUUID();
        s.setBuff("bless", 500, 3, friend);
        s.enterDownedState();
        s.setDeathSuccesses(1);
        s.setDeathFailures(2);
        s.attune(friend, "Ring", 3);
        CompoundTag tag = s.saveNbt();
        CompoundTag bless = tag.getCompound("Buffs").getCompound("bless");
        assertEquals(500, bless.getLong("Until"));
        assertEquals(3, bless.getInt("Power"));
        assertEquals(friend, bless.getUUID("From"));
        assertTrue(tag.getBoolean("Downed"));
        assertEquals(1, tag.getInt("DeathSuccesses"));
        assertEquals(2, tag.getInt("DeathFailures"));
        CompoundTag ring = tag.getList("Attuned", 10).getCompound(0);
        assertEquals(friend, ring.getUUID("Id"));
        assertEquals("Ring", ring.getString("Name"));
        CharacterSheet loaded = new CharacterSheet();
        loaded.loadNbt(tag);
        assertEquals(tag, loaded.saveNbt());
    }

    @Test
    void magicInitiateSpellHasOneFreeCastPerLongRest() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "elf", "sage");
        String spell = s.build().picks("background.spell").get(0);
        assertTrue(s.canPayFor(SpellRegistry.get(spell)));
        s.useFreeCast(spell);
        assertFalse(s.canPayFor(SpellRegistry.get(spell)));
        s.completeLongRest();
        assertTrue(s.canPayFor(SpellRegistry.get(spell)));
    }

    @Test
    void charactersFromBeforeTheChoiceSystemMustBeRemade() {
        CompoundTag old = new CompoundTag();
        old.putBoolean("Created", true);
        old.putString("Species", "dfwm_ttrpg:elf");
        CharacterSheet s = new CharacterSheet();
        s.loadNbt(old);
        assertFalse(s.isCreated());
    }

    @Test
    void shortRestReturnsOneSecondWindButLongRestReturnsAll() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "elf", "soldier");
        s.spend(Pool.SECOND_WIND, 2);
        s.completeShortRest();
        assertEquals(1, s.left(Pool.SECOND_WIND));
        s.completeLongRest();
        assertEquals(2, s.left(Pool.SECOND_WIND));
    }

    @Test
    void losingConcentrationEndsItsBuffAndLeavesOthers() {
        CharacterSheet s = make(CharacterClass.CLERIC, "elf", "soldier");
        UUID me = new UUID(1, 1);
        s.setBuff("shield_of_faith", 500, 0, me);
        s.setBuff("mage_armor", 500);
        s.endBuffsFrom(me);
        assertFalse(s.hasBuff("shield_of_faith", 1));
        assertTrue(s.hasBuff("mage_armor", 1));
    }

    @Test
    void spellTimersSurviveSaveAndLoad() {
        CharacterSheet s = make(CharacterClass.WIZARD, "elf", "soldier");
        s.setBuff("mage_armor", 1234);
        s.setLastLongRestTick(77);
        CharacterSheet copy = new CharacterSheet();
        copy.copyFrom(s);
        assertTrue(copy.hasBuff("mage_armor", 1233));
        assertEquals(77, copy.getLastLongRestTick());
    }

    @Test
    void aFailedSaveUsesUpOneSecondChanceAtATime() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "human", "criminal");
        while (s.getLevel() < 9) s.levelUp();
        assertTrue(s.hasHeroicInspiration());
        assertEquals(1, s.left(Pool.INDOMITABLE));
        Random rng = new Random(1);
        PlayerRolls.save(s, 0, 99, RollMode.NORMAL, 0, rng);
        assertFalse(s.hasHeroicInspiration());
        assertEquals(1, s.left(Pool.INDOMITABLE));
        PlayerRolls.save(s, 0, -99, RollMode.NORMAL, 0, rng);
        assertEquals(1, s.left(Pool.INDOMITABLE), "a success must not cost anything");
        PlayerRolls.save(s, 0, 99, RollMode.NORMAL, 0, rng);
        assertEquals(0, s.left(Pool.INDOMITABLE));
    }

    @Test
    void aDieThatCannotHelpIsKept() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "elf", "soldier");
        s.setBuff("bardic_inspiration", 100, 6, null);
        PlayerRolls.save(s, 0, 99, RollMode.NORMAL, 0, new Random(1));
        assertTrue(s.hasBuff("bardic_inspiration", 1));
    }

    @Test
    void startingOverKeepsWhatLevelsWerePaidFor() {
        CharacterSheet s = make(CharacterClass.FIGHTER, "elf", "soldier");
        while (s.getLevel() < 4) s.levelUp();
        s.startOver(true);
        assertFalse(s.isCreated());
        CharacterSheet copy = new CharacterSheet();
        copy.copyFrom(s);
        copy.create(make(CharacterClass.MONK, "elf", "soldier").build());
        assertEquals(0, copy.levelUpCost());
        copy.startOver(false);
        copy.create(make(CharacterClass.MONK, "elf", "soldier").build());
        copy.levelUp();
        assertEquals(1, new CharacterSheet().getLevel());
    }

    @Test
    void blessAddsOneToFourToSaves() {
        CharacterSheet s = make(CharacterClass.CLERIC, "elf", "soldier");
        s.setBuff("bless", 100);
        for (int i = 0; i < 50; i++) {
            var roll = PlayerRolls.save(s, 0, 0, RollMode.NORMAL, 10, new Random(i)).roll();
            int bonus = roll.total() - roll.chosenDie();
            assertTrue(bonus >= 1 && bonus <= 4);
        }
        var expired = PlayerRolls.save(s, 0, 0, RollMode.NORMAL, 100, new Random(1)).roll();
        assertEquals(expired.chosenDie(), expired.total());
    }

    @Test
    void darkvisionWaitsToBeTurnedOnAndReachesAsFarAsTheSpeciesSees() {
        CharacterSheet elf = make(CharacterClass.FIGHTER, "elf", "soldier");
        assertEquals(0, elf.darkvision(0));
        assertTrue(elf.flip("darkvision"));
        assertEquals(18, elf.darkvision(0));
        CharacterSheet loaded = new CharacterSheet();
        loaded.loadNbt(elf.saveNbt());
        assertEquals(18, loaded.darkvision(0));
        assertFalse(elf.flip("darkvision"));
        assertEquals(0, elf.darkvision(0));

        CharacterSheet dwarf = make(CharacterClass.FIGHTER, "dwarf", "soldier");
        dwarf.flip("darkvision");
        assertEquals(36, dwarf.darkvision(0));

        CharacterSheet human = make(CharacterClass.FIGHTER, "human", "soldier");
        human.flip("darkvision");
        assertEquals(0, human.darkvision(0));
        human.setBuff("darkvision", 100);
        assertEquals(45, human.darkvision(0));
    }
}
