package com.dfwm.ttrpg.rules;

import com.dfwm.ttrpg.sheet.CharacterSheet;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RulesTest {

    @Test
    void abilityModifierMatchesFloorFormula() {
        assertEquals(-1, Ability.modifier(8));
        assertEquals(-1, Ability.modifier(9));
        assertEquals(0, Ability.modifier(10));
        assertEquals(0, Ability.modifier(11));
        assertEquals(2, Ability.modifier(14));
        assertEquals(2, Ability.modifier(15));
        assertEquals(5, Ability.modifier(20));
    }

    @Test
    void standardArrayCostsExactly27PointBuyPoints() {
        int sum = 0;
        for (int score : Ability.STANDARD_ARRAY) {
            int cost = Ability.pointBuyCost(score);
            assertTrue(cost >= 0);
            sum += cost;
        }
        assertEquals(Ability.POINT_BUY_BUDGET, sum);
    }

    @Test
    void proficiencyBonusProgression() {
        assertEquals(2, Rules5e.proficiencyBonus(1));
        assertEquals(2, Rules5e.proficiencyBonus(4));
        assertEquals(3, Rules5e.proficiencyBonus(5));
        assertEquals(4, Rules5e.proficiencyBonus(9));
        assertEquals(5, Rules5e.proficiencyBonus(13));
        assertEquals(6, Rules5e.proficiencyBonus(17));
        assertEquals(6, Rules5e.proficiencyBonus(20));
    }

    @Test
    void advantageAndDisadvantageCancelOut() {
        assertEquals(RollMode.NORMAL, RollMode.resolve(false, false));
        assertEquals(RollMode.ADVANTAGE, RollMode.resolve(true, false));
        assertEquals(RollMode.DISADVANTAGE, RollMode.resolve(false, true));
        assertEquals(RollMode.NORMAL, RollMode.resolve(true, true));
    }

    @Test
    void exhaustion2024AppliesMinusTwoPerLevel() {
        DiceEngine.D20Result res = DiceEngine.rollD20(RollMode.NORMAL, 3, 2, false, new Random(42L));
        assertEquals(-4, res.exhaustionPenalty());
        assertEquals(res.chosenDie() + 3 - 4, res.total());
    }

    @Test
    void averageMatchedWeaponDicePreservesModdedWeaponDps() {
        Random rng = new Random(12345L);
        double target = 14.0;
        double sum = 0.0;
        int trials = 20_000;
        for (int i = 0; i < trials; i++) {
            sum += DiceEngine.rollAverageMatched(target, rng);
        }
        double mean = sum / trials;
        assertEquals(target, mean, 0.15, "AUTO_DICE_AVG must preserve modded weapon average damage");
    }

    @Test
    void armorClassTakesAFixedAmountOff() {
        assertEquals(5.5, Rules5e.afterArmorClass(8, 5, 0.5, 75), 1e-9);
        assertEquals(97.5, Rules5e.afterArmorClass(100, 5, 0.5, 75), 1e-9);
        assertEquals(0.5, Rules5e.afterArmorClass(2, 5, 0.5, 75), 1e-9);
        assertEquals(8, Rules5e.afterArmorClass(8, -1, 0.5, 75), 1e-9);
    }

    @Test
    void spellSlotsAndConcentrationDc() {
        int[] l5 = Rules5e.fullCasterSlots(5);
        assertEquals(4, l5[0]);
        assertEquals(3, l5[1]);
        assertEquals(2, l5[2]);
        assertEquals(0, l5[3]);

        assertEquals(10, Rules5e.concentrationDc(8.0f));
        assertEquals(10, Rules5e.concentrationDc(20.0f));
        assertEquals(13, Rules5e.concentrationDc(26.0f));
        assertEquals(1, Rules5e.cantripDiceCount(4));
        assertEquals(2, Rules5e.cantripDiceCount(5));
        assertEquals(3, Rules5e.sneakAttackDice(5));
    }

    @Test
    void backwardsClockGuardsTreatStaleTimersSafely() {
        // Expiry is 5000 ticks ahead on a 100-tick buff -> clock jumped backwards -> inactive
        assertFalse(CharacterSheet.isTimerActive(6000L, 100L, 100L));
        // Normal active timer
        assertTrue(CharacterSheet.isTimerActive(180L, 100L, 100L));
        // Cooldown when nowTick < lastTick (clock moved backwards) -> ready
        assertTrue(CharacterSheet.isCooldownReady(5000L, 100L, 40L));
    }

    @Test
    void automaticSavesGrowSlowlyAndStop() {
        int zombie = Rules5e.automaticSave(Ability.CON, 20, 3, 0, 0.23);
        int brute = Rules5e.automaticSave(Ability.CON, 100, 12, 0.5, 0.3);
        int boss = Rules5e.automaticSave(Ability.CON, 1000, 30, 1, 0.3);
        int absurd = Rules5e.automaticSave(Ability.CON, 1_000_000, 1000, 1, 5);
        assertEquals(1, zombie);
        assertTrue(zombie < brute && brute < boss);
        assertEquals(7, absurd);
        assertEquals(7, Rules5e.automaticSave(Ability.STR, 1, 1_000_000, 1, 0));
        assertEquals(4, Rules5e.automaticSave(Ability.DEX, 1, 1, 0, 9));
        assertEquals(0, Rules5e.automaticSave(Ability.WIS, 1000, 30, 1, 1));
    }
}
