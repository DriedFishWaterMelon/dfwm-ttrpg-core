package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Everything on the feature wheel: whether it can be used, what it costs, and what several powers share.
 * What each one does is in MartialPowers, DivinePowers, MagicPowers and SpeciesPowers. Fights knows by this class that a heal is help.
 */
public final class PowerEngine {
    static final Random RNG = new Random();
    static final int MINUTE = 1200;
    /** Using these again before they end would only waste them. */
    private static final Set<Power> RUN_ONCE = Set.of(Power.ACTION_SURGE, Power.NATURES_SANCTUARY, Power.FLURRY_OF_BLOWS, Power.PATIENT_DEFENSE, Power.STEP_OF_THE_WIND, Power.SUPERIOR_DEFENSE,
            Power.DIVINE_SENSE, Power.SACRED_WEAPON, Power.HOLY_NIMBUS, Power.NATURES_VEIL, Power.DRAGON_WINGS, Power.DRACONIC_FLIGHT, Power.LARGE_FORM, Power.STONECUNNING);

    /** What one of our powers does. Returns what to tell the player; throws {@link Power.Refused} to call it off for free. */
    interface Deed {
        String use(ServerPlayer p, CharacterSheet s, Power power, long now);
    }

    static final Map<String, Deed> OURS = new HashMap<>();

    static {
        MartialPowers.addTo(OURS);
        DivinePowers.addTo(OURS);
        MagicPowers.addTo(OURS);
        SpeciesPowers.addTo(OURS);
    }

    private PowerEngine() {}

    public static boolean use(ServerPlayer p, CharacterSheet sheet, Power power) {
        long now = p.level().getGameTime();
        if (!power.isKnownTo(sheet.build())) return refuse(p, "You don't have " + power.displayName + ".");
        if (Conditions.isHelpless(p)) return refuse(p, "You can't act.");
        if (RUN_ONCE.contains(power) && sheet.hasBuff(power.icon(), now)) return refuse(p, power.displayName + " is already active.");
        if (power.isMetamagic() && sheet.hasBuff(power.icon(), now)) { // changed their mind
            sheet.endBuff(power.icon());
            if (!sheet.isFree(power, now)) sheet.regain(power.pool, power.cost);
            Buffs.apply(p, sheet);
            return refuse(p, power.displayName + " called off.");
        }
        if (power == Power.RAGE && sheet.hasBuff("rage", now)) {
            sheet.endBuff("rage");
            Buffs.apply(p, sheet);
            return refuse(p, "You calm down.");
        }
        boolean turnsBack = isShape(power) && sheet.hasBuff(power.icon(), now);
        boolean free = turnsBack || sheet.isFree(power, now);
        if (!free && !sheet.canPayFor(power)) {
            return refuse(p, Turns.words("No " + power.pool.displayName().toLowerCase() + " left. Rest to regain it.", power.pool.kind()));
        }
        String result;
        sheet.dice().open();
        acting = power.icon();
        try {
            result = Fx.by(sheet, () -> turnsBack ? turnBack(sheet) : power.act != null ? power.act.use(p, sheet) : OURS.get(power.name()).use(p, sheet, power, now));
        } catch (Power.Refused r) {
            sheet.dice().close();
            return refuse(p, r.getMessage());
        }
        if (!free && power != Power.LAY_ON_HANDS) sheet.payFor(power);
        if (power.pool == Pool.FOCUS && power != Power.STEP_OF_THE_WIND && sheet.build().has("fleet_step")) sheet.setBuff("step_of_the_wind", Math.max(sheet.buffUntil("step_of_the_wind"), now + Turns.burst())); // Fleet Step
        ModNetwork.sendDiceFeed(p, sheet, power.displayName + (result.isEmpty() ? "" : ": " + result));
        Buffs.apply(p, sheet);
        return true;
    }

    private static boolean refuse(ServerPlayer p, String why) {
        p.displayClientMessage(Component.literal(why), true);
        return false;
    }

    private static boolean isShape(Power p) {
        return p == Power.WOLF_SHAPE || p == Power.BEAR_SHAPE || p == Power.HAWK_SHAPE;
    }

    /** The power being used right now. The server uses them one at a time. */
    private static String acting = "";

    static int roll(CharacterSheet s, int count, int sides) {
        return Tuning.scale(acting, s.dice().add(DiceEngine.rollDice(count, sides, 0, RNG)).total());
    }

    static void ready(CharacterSheet sheet, Power power, long now, int ticks) {
        if (sheet.hasBuff(power.icon(), now)) throw new Power.Refused(power.displayName + " is already waiting.");
        sheet.setBuff(power.icon(), now + ticks);
    }

    static LivingEntity foe(ServerPlayer p, double range) {
        LivingEntity t = SpellCastingEngine.findTarget(p, range, e -> Harm.canHarm(p, e));
        if (t == null) throw new Power.Refused("No target in sight.");
        return t;
    }

    /** The hurt ally you look at, or you. Sneaking always means you. */
    static LivingEntity patient(ServerPlayer p, double range) {
        return patient(p, range, e -> false);
    }

    /** @param ill who also needs help without being hurt */
    static LivingEntity patient(ServerPlayer p, double range, Predicate<LivingEntity> ill) {
        LivingEntity t = p.isShiftKeyDown() ? null : SpellCastingEngine.findTarget(p, range, e -> e instanceof Player && (e.getHealth() < e.getMaxHealth() || ill.test(e)));
        if (t != null) return t;
        if (p.getHealth() >= p.getMaxHealth() && !ill.test(p)) throw new Power.Refused("You are already at full health.");
        return p;
    }

    static List<LivingEntity> near(ServerPlayer p, double radius, Predicate<LivingEntity> which) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), e -> Harm.canHarm(p, e) && which.test(e));
    }

    static String heal(ServerPlayer p, LivingEntity t, float amount) {
        float before = t.getHealth();
        t.heal(amount);
        Fx.on(t, Look.HEAL);
        Fx.sound(t, "hit_heal");
        return "+" + Math.round(t.getHealth() - before) + " hit points" + (t == p ? "" : " for " + t.getName().getString());
    }

    private static String turnBack(CharacterSheet s) {
        Buffs.SHAPES.forEach(s::endBuff);
        return "back to yourself";
    }
}
