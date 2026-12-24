package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

import static com.dfwm.ttrpg.systems.PowerEngine.MINUTE;
import static com.dfwm.ttrpg.systems.PowerEngine.RNG;
import static com.dfwm.ttrpg.systems.PowerEngine.heal;
import static com.dfwm.ttrpg.systems.PowerEngine.near;
import static com.dfwm.ttrpg.systems.PowerEngine.ready;
import static com.dfwm.ttrpg.systems.PowerEngine.roll;

/** The powers of fighters, rogues, barbarians, monks and rangers. */
final class MartialPowers {
    private static final int HIDE_DC = 15; // 2024 Hide action

    private MartialPowers() {}

    static void addTo(Map<String, PowerEngine.Deed> to) {
        to.put("SECOND_WIND", MartialPowers::secondWind);
        to.put("ACTION_SURGE", MartialPowers::actionSurge);
        to.put("DASH", MartialPowers::cunningAction);
        to.put("HIDE", MartialPowers::cunningAction);
        to.put("STEADY_AIM", MartialPowers::steadyAim);
        to.put("STROKE_OF_LUCK", MartialPowers::strokeOfLuck);
        to.put("RAGE", MartialPowers::rage);
        to.put("RECKLESS_ATTACK", MartialPowers::recklessAttack);
        to.put("INTIMIDATING_PRESENCE", MartialPowers::frighten);
        to.put("FLURRY_OF_BLOWS", MartialPowers::spendFocus);
        to.put("PATIENT_DEFENSE", MartialPowers::spendFocus);
        to.put("STEP_OF_THE_WIND", MartialPowers::spendFocus);
        to.put("SUPERIOR_DEFENSE", MartialPowers::spendFocus);
        to.put("STUNNING_STRIKE", MartialPowers::readyStrike);
        to.put("QUIVERING_PALM", MartialPowers::readyStrike);
        to.put("WHOLENESS_OF_BODY", MartialPowers::wholenessOfBody);
        to.put("TIRELESS", MartialPowers::tireless);
        to.put("NATURES_VEIL", MartialPowers::naturesVeil);
    }

    private static String secondWind(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        if (p.getHealth() >= p.getMaxHealth()) throw new Power.Refused("You are already at full health.");
        if (s.build().has("tactical_shift")) s.start("tactical_shift", now, Turns.burst());
        return heal(p, p, roll(s, 1, 10) + level);
    }

    private static String actionSurge(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, Turns.effect());
        Fx.on(p, Look.FIRE);
        Fx.sound(p, "surge");
        return "";
    }

    private static String cunningAction(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        String id = power.icon();
        if (!s.tryUse("cunning_action", now, Turns.again())) throw new Power.Refused("Cunning Action is not ready yet.");
        Fx.sound(p, "sneak");
        if (power == Power.DASH) {
            s.start(id, now, Turns.burst());
            Fx.on(p, Look.WIND);
            return "";
        }
        DiceEngine.D20Result stealth = PlayerRolls.skill(p, s, Skill.STEALTH, QuietSteps.isWearing(p), now, RNG);
        if (stealth.total() < HIDE_DC) return stealth.format("Stealth", HIDE_DC);
        s.start(id, now, (level >= 9 ? 320 : 160));
        SpellEffects.loseTargets(p);
        Fx.on(p, Look.SHADOW);
        return stealth.format("Stealth", HIDE_DC);
    }

    private static String steadyAim(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        if (!s.tryUse(id, now, Turns.again())) throw new Power.Refused("Steady Aim is not ready yet.");
        s.start(id, now, Turns.burst());
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, true, false));
        Fx.on(p, Look.WIND);
        return "";
    }

    private static String strokeOfLuck(ServerPlayer p, CharacterSheet s, Power power, long now) {
        ready(s, power, now, MINUTE);
        Fx.on(p, Look.HOLY);
        return "";
    }

    private static String rage(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        if (s.hasBuff(id, now)) throw new Power.Refused("You are already raging.");
        if (ArmorClass.worn(p) == ArmorClass.Weight.HEAVY) throw new Power.Refused("You can't rage in heavy armor.");
        Concentration.end(p, s);
        s.start(id, now, s.build().has("persistent_rage") ? 10 * MINUTE : MINUTE);
        if (s.build().has("instinctive_pounce")) s.start("instinctive_pounce", now, Turns.burst());
        Fx.on(p, Look.FIRE);
        Fx.ring(p.level(), p.position(), 2.5, Look.FIRE);
        Fx.sound(p, "rage");
        return "";
    }

    private static String recklessAttack(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, Turns.effect());
        Fx.on(p, Look.FIRE);
        Fx.sound(p, "surge");
        return "";
    }

    static String frighten(ServerPlayer p, CharacterSheet s, Power power, long now) {
        if (near(p, 9, e -> Harm.isFoe(p, e)).isEmpty()) throw new Power.Refused("No enemies nearby.");
        boolean paladin = power == Power.ABJURE_FOES;
        Look look = paladin ? Look.HOLY : Look.SHADOW;
        int dc = s.getFeatureDc(paladin ? Ability.CHA : Ability.STR);
        Fx.ring(p.level(), p.position(), 9, look);
        Fx.sound(p, paladin ? "cast_holy" : "roar");
        int scared = 0;
        for (LivingEntity t : near(p, 9, e -> Harm.isFoe(p, e))) {
            if (!Saves.resists(t, Ability.WIS, dc, false) && Conditions.apply(t, Condition.FRIGHTENED, 200, p)) scared++;
        }
        return scared + " run in fear";
    }

    private static String spendFocus(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        String id = power.icon();
        if (power == Power.FLURRY_OF_BLOWS && !WeaponProfile.isBare(p.getMainHandItem())) throw new Power.Refused("Only for your bare hands.");
        if (power == Power.PATIENT_DEFENSE && s.build().has("heightened_focus")) TempHp.give(p, roll(s, 2, WeaponHits.martialDie(level)));
        s.start(id, now, (power == Power.SUPERIOR_DEFENSE ? MINUTE : Turns.effect()));
        Fx.on(p, Look.WIND);
        Fx.sound(p, "surge");
        return "";
    }

    private static String readyStrike(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        if (power == Power.QUIVERING_PALM && !WeaponProfile.isBare(p.getMainHandItem())) throw new Power.Refused("Only for your bare hands.");
        if (power == Power.QUIVERING_PALM && !s.hasBuff(id, now) && !s.tryUse(id, now, Turns.effect())) throw new Power.Refused("Quivering Palm is not ready yet.");
        ready(s, power, now, 200);
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "surge");
        return "ready for your next hit";
    }

    private static String wholenessOfBody(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        if (p.getHealth() >= p.getMaxHealth()) throw new Power.Refused("You are already at full health.");
        return heal(p, p, roll(s, 1, WeaponHits.martialDie(level)) + Math.max(1, s.getAbilityMod(Ability.WIS)));
    }

    private static String tireless(ServerPlayer p, CharacterSheet s, Power power, long now) {
        if (p.getAbsorptionAmount() >= 8 + Math.max(1, s.getAbilityMod(Ability.WIS))) throw new Power.Refused("You already have more temporary hit points.");
        int hp = roll(s, 1, 8) + Math.max(1, s.getAbilityMod(Ability.WIS));
        TempHp.give(p, hp);
        Fx.on(p, Look.NATURE);
        Fx.sound(p, "cast_heal");
        return "+" + hp + " temporary hit points";
    }

    private static String naturesVeil(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, Turns.effect());
        SpellEffects.loseTargets(p);
        Fx.on(p, Look.NATURE);
        Fx.sound(p, "sneak");
        return "";
    }
}
