package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.item.AttunedItem;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;
import java.util.Random;

/** Saving throws of any creature. Players use their sheet and everything on it; mobs use their stat block. */
public final class Saves {
    private static final Random RNG = new Random();

    private Saves() {}

    /** Whether the target shakes it off. */
    public static boolean resists(LivingEntity target, Ability ability, int dc, boolean disadvantage) {
        CharacterSheet sheet = target instanceof ServerPlayer p ? PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).orElse(null) : null;
        if (sheet != null) return roll((ServerPlayer) target, sheet, ability, dc, false, disadvantage).success();
        if (Conditions.isHelpless(target) && (ability == Ability.STR || ability == Ability.DEX)) return false;
        int bane = Conditions.has(target, Condition.BANED) ? 1 + RNG.nextInt(4) : 0;
        RollMode mode = RollMode.resolve(false, disadvantage);
        if (TtrpgConfig.MONSTER_SAVES.get() == TtrpgConfig.MonsterSaves.OFF) return false;
        int bonus = MonsterStats.save(target, ability).value() + TtrpgConfig.MONSTER_SAVE_BONUS.get();
        return DiceEngine.rollD20(mode, bonus, 0, false, RNG).total() - bane >= dc;
    }

    public static PlayerRolls.Save roll(ServerPlayer player, CharacterSheet sheet, Ability ability, int dc, boolean advantage, boolean disadvantage) {
        long now = player.level().getGameTime();
        int modifier = sheet.getSaveMod(ability) + auraBonus(player) + AttunedItem.protection(player, sheet);
        if (Conditions.has(player, Condition.BANED)) modifier -= 1 + RNG.nextInt(4);
        if (sheet.hasBuff("holy_aura", now)) advantage = true;
        if (ability == Ability.DEX && (sheet.build().has("danger_sense") || sheet.hasBuff("haste", now))) advantage = true;
        if (ability == Ability.STR && (sheet.hasBuff("rage", now) || sheet.hasBuff("large_form", now))) advantage = true;
        if (ability.ordinal() >= Ability.INT.ordinal() && sheet.getSpecies().has("gnomish_cunning")) advantage = true;
        if (ability == Ability.STR && sheet.build().has("indomitable_might") && sheet.getAbilityScore(Ability.STR) >= dc) dc = 0; // Indomitable Might
        PlayerRolls.Save save = PlayerRolls.save(sheet, modifier, dc, RollMode.resolve(advantage, disadvantage), now, RNG);
        if (save.success()) return save;
        int missing = dc - save.roll().total();
        int added = Scripts.fireRoll("save", player, sheet, null, false, save.roll().chosenDie(), missing, ability.name().toLowerCase(Locale.ROOT));
        return added == 0 ? save : new PlayerRolls.Save(save.roll().plus(added), added >= missing, save.note());
    }

    /** Aura of Protection: the best Charisma of a paladin nearby, yourself included. */
    private static int auraBonus(ServerPlayer player) {
        int best = 0;
        for (Player other : player.level().getEntitiesOfClass(Player.class, player.getBoundingBox().inflate(10))) {
            CharacterSheet s = PlayerSheetCapability.get(other).filter(CharacterSheet::isCreated).orElse(null);
            if (s == null || s.isDowned() || !s.build().has("aura_of_protection")) continue;
            if (other.distanceTo(player) <= auraRadius(s)) best = Math.max(best, Math.max(1, s.getAbilityMod(Ability.CHA)));
        }
        return best;
    }

    public static double auraRadius(CharacterSheet paladin) {
        return paladin.build().has("aura_expansion") ? 10 : 4;
    }

    /** Damage taken while concentrating may break it. */
    public static void concentration(ServerPlayer player, CharacterSheet sheet, int dc) {
        if (!TtrpgConfig.DAMAGE_BREAKS_CONCENTRATION.get()) return;
        String spell = sheet.getConcentratingSpellId();
        if (spell.equals("dfwm_ttrpg:hunters_mark") && sheet.build().has("relentless_hunter")) return;
        boolean steady = sheet.build().has(Invocation.ELDRITCH_MIND) || sheet.build().perks().stream().anyMatch(Perk::steady);
        sheet.dice().open();
        PlayerRolls.Save save = roll(player, sheet, Ability.CON, dc, steady, false);
        DiceEngine.D20Result roll = save.roll();
        if (!save.success()) Concentration.lose(player, sheet);
        ModNetwork.sendDiceFeed(player, sheet, (save.success() ? "Concentration held: " : "Concentration BROKEN! ") + roll.format("CON", dc) + save.note());
        ModNetwork.syncToPlayer(player, sheet);
    }
}
