package com.dfwm.ttrpg.sheet;

import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.script.Scripts;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Random;

/**
 * d20 rolls made by a player character. Every save goes through here, so everything that can turn a failed one
 * around applies in one place.
 */
public final class PlayerRolls {
    /** @param note what turned a failed roll around, or empty */
    public record Save(DiceEngine.D20Result roll, boolean success, String note) {}

    private PlayerRolls() {}

    public static DiceEngine.D20Result skill(ServerPlayer p, CharacterSheet sheet, Skill skill, long now, Random rng) {
        return skill(p, sheet, skill, false, now, rng);
    }

    public static DiceEngine.D20Result skill(ServerPlayer p, CharacterSheet sheet, Skill skill, boolean advantage, long now, Random rng) {
        DiceEngine.D20Result roll = skill(sheet, skill, advantage, now, rng);
        return roll.plus(Scripts.fireRoll("skill", p, sheet, null, false, roll.chosenDie(), 0, skill.name().toLowerCase(Locale.ROOT)));
    }

    private static DiceEngine.D20Result skill(CharacterSheet sheet, Skill skill, boolean advantage, long now, Random rng) {
        int modifier = sheet.getSkillMod(skill);
        DiceEngine.D20Result roll = check(sheet, modifier, advantage, now, rng);
        boolean reliable = sheet.build().has("reliable_talent") && sheet.build().skill(skill) != ProficiencyLevel.NONE;
        if (!reliable || roll.chosenDie() >= 10) return roll;
        return new DiceEngine.D20Result(10, roll.secondDie(), roll.mode(), roll.modifier(), roll.exhaustionPenalty(), roll.halflingRerolled(), roll.total() - roll.chosenDie() + 10);
    }

    public static DiceEngine.D20Result check(CharacterSheet sheet, int modifier, long now, Random rng) {
        return check(sheet, modifier, false, now, rng);
    }

    private static DiceEngine.D20Result check(CharacterSheet sheet, int modifier, boolean advantage, long now, Random rng) {
        RollMode mode = RollMode.resolve(advantage || sheet.hasBuff("enhance_ability", now) || sheet.hasBuff("foresight", now), false);
        return roll(sheet, mode, modifier + (sheet.hasBuff("guidance", now) ? 1 + rng.nextInt(4) : 0), rng);
    }

    /** Rolls a saving throw. A failed one uses up the first thing that may still turn it around, cheapest first. */
    public static Save save(CharacterSheet sheet, int modifier, int dc, RollMode mode, long now, Random rng) {
        if (sheet.hasBuff("bless", now)) modifier += 1 + rng.nextInt(4);
        DiceEngine.D20Result first = roll(sheet, mode, modifier, rng);
        if (first.total() >= dc) return new Save(first, true, "");

        int missing = dc - first.total();
        // Dice that can't reach the difficulty are kept for later
        if (sheet.hasBuff("bardic_inspiration", now) && Math.max(6, sheet.buffPower("bardic_inspiration")) >= missing) {
            int die = 1 + rng.nextInt(Math.max(6, sheet.buffPower("bardic_inspiration")));
            sheet.endBuff("bardic_inspiration");
            return new Save(first, die >= missing, " (Bardic Inspiration +" + die + ")");
        }
        if (missing <= 10 && sheet.spend(Pool.DARK_ONES_LUCK, 1)) {
            int die = 1 + rng.nextInt(10);
            return new Save(first, die >= missing, " (Dark One's Luck +" + die + ")");
        }
        if (sheet.build().has("peerless_skill") && inspirationDie(sheet.getLevel()) >= missing && sheet.spend(Pool.BARDIC_INSPIRATION, 1)) {
            int die = 1 + rng.nextInt(inspirationDie(sheet.getLevel()));
            return new Save(first, die >= missing, " (Peerless Skill +" + die + ")");
        }
        if (missing <= 8 && sheet.spend(Pool.FATE, 1)) {
            int more = 2 + rng.nextInt(4) + rng.nextInt(4);
            return new Save(first, more >= missing, " (Boon of Fate +" + more + ")");
        }
        String note;
        int extra = 0;
        if (sheet.hasHeroicInspiration()) {
            sheet.setHeroicInspiration(false);
            note = " (Heroic Inspiration reroll)";
        } else if (sheet.spend(Pool.INDOMITABLE, 1)) {
            extra = sheet.getLevel();
            note = " (Indomitable reroll)";
        } else if (sheet.build().has("disciplined_survivor") && sheet.spend(Pool.FOCUS, 1)) {
            note = " (Focus reroll)";
        } else {
            return new Save(first, false, "");
        }
        DiceEngine.D20Result second = roll(sheet, mode, modifier + extra, rng);
        return new Save(second, second.total() >= dc, note);
    }

    public static int inspirationDie(int bardLevel) {
        return bardLevel >= 15 ? 12 : bardLevel >= 10 ? 10 : bardLevel >= 5 ? 8 : 6;
    }

    private static DiceEngine.D20Result roll(CharacterSheet sheet, RollMode mode, int modifier, Random rng) {
        return sheet.dice().add(DiceEngine.rollD20(mode, modifier, sheet.getExhaustionLevel(), sheet.getSpecies().has("luck"), rng));
    }
}
