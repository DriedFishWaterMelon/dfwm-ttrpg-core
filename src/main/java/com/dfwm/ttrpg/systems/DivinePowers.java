package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static com.dfwm.ttrpg.systems.PowerEngine.MINUTE;
import static com.dfwm.ttrpg.systems.PowerEngine.foe;
import static com.dfwm.ttrpg.systems.PowerEngine.heal;
import static com.dfwm.ttrpg.systems.PowerEngine.near;
import static com.dfwm.ttrpg.systems.PowerEngine.patient;
import static com.dfwm.ttrpg.systems.PowerEngine.ready;
import static com.dfwm.ttrpg.systems.PowerEngine.roll;

/** The powers of clerics and paladins. */
final class DivinePowers {
    private DivinePowers() {}

    static void addTo(Map<String, PowerEngine.Deed> to) {
        to.put("DIVINE_SPARK_HEAL", DivinePowers::divineSparkHeal);
        to.put("DIVINE_SPARK_HARM", DivinePowers::divineSparkHarm);
        to.put("TURN_UNDEAD", DivinePowers::turnUndead);
        to.put("PRESERVE_LIFE", DivinePowers::preserveLife);
        to.put("DIVINE_INTERVENTION", DivinePowers::divineIntervention);
        to.put("LAY_ON_HANDS", DivinePowers::layOnHands);
        to.put("DIVINE_SENSE", DivinePowers::divineSense);
        to.put("SACRED_WEAPON", DivinePowers::sacredWeapon);
        to.put("HOLY_NIMBUS", DivinePowers::holyNimbus);
        to.put("ABJURE_FOES", MartialPowers::frighten);
    }

    private static String divineSparkHeal(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        Fx.sound(p, "cast_holy");
        return heal(p, patient(p, 10), sparkDice(s, level) + s.getAbilityMod(Ability.WIS));
    }

    private static String divineSparkHarm(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        LivingEntity t = foe(p, 10);
        int dmg = sparkDice(s, level) + s.getAbilityMod(Ability.WIS);
        boolean resisted = Saves.resists(t, Ability.CON, s.getFeatureDc(Ability.WIS), false);
        Fx.bolt(p.level(), p.getEyePosition(), t.getBoundingBox().getCenter(), Look.HOLY, "");
        Fx.sound(t, "hit_holy");
        Harm.deal(p, t, resisted ? dmg / 2f : dmg, DamageType.RADIANT);
        return (resisted ? dmg / 2 : dmg) + " radiant" + (resisted ? ", resisted" : "");
    }

    private static String turnUndead(ServerPlayer p, CharacterSheet s, Power power, long now) {
        if (near(p, 10, e -> e.getMobType() == MobType.UNDEAD).isEmpty()) throw new Power.Refused("No undead nearby.");
        Fx.ring(p.level(), p.position(), 10, Look.HOLY);
        Fx.sound(p, "cast_holy");
        int turned = 0;
        for (LivingEntity t : near(p, 10, e -> e.getMobType() == MobType.UNDEAD)) {
            if (Saves.resists(t, Ability.WIS, s.getFeatureDc(Ability.WIS), false)) continue;
            if (s.build().has("sear_undead")) Harm.deal(p, t, roll(s, Math.max(1, s.getAbilityMod(Ability.WIS)), 8), DamageType.RADIANT);
            if (Conditions.apply(t, Condition.FRIGHTENED, 200, p)) turned++;
        }
        return turned + " undead flee";
    }

    private static String preserveLife(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        int pool = 5 * level;
        List<Player> hurt = p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(10), a -> a.isAlive() && a.getHealth() < a.getMaxHealth() / 2);
        if (hurt.isEmpty()) throw new Power.Refused("Nobody nearby is below half health.");
        hurt.sort(Comparator.comparingDouble(LivingEntity::getHealth));
        Fx.ring(p.level(), p.position(), 10, Look.HEAL);
        int given = 0;
        for (Player a : hurt) {
            float give = Math.min(pool - given, a.getMaxHealth() / 2 - a.getHealth());
            if (give <= 0) break;
            heal(p, a, give);
            given += Math.round(give);
        }
        return "+" + given + " hit points shared";
    }

    private static String divineIntervention(ServerPlayer p, CharacterSheet s, Power power, long now) {
        ready(s, power, now, MINUTE);
        Fx.column(p.level(), p.position(), 1.2, Look.HOLY);
        Fx.sound(p, "cast_holy");
        return "";
    }

    private static String layOnHands(ServerPlayer p, CharacterSheet s, Power power, long now) {
        Predicate<LivingEntity> ill = e -> e.hasEffect(MobEffects.POISON) || s.build().has("restoring_touch") && SpellEffects.isIll(e, false);
        LivingEntity t = patient(p, 4, ill);
        int cure = ill.test(t) ? Math.min(5, s.left(Pool.LAY_ON_HANDS)) : 0;
        int give = Math.min(s.left(Pool.LAY_ON_HANDS), (int) Math.ceil(t.getMaxHealth() - t.getHealth()));
        s.spend(Pool.LAY_ON_HANDS, Math.max(give, cure));
        t.removeEffect(MobEffects.POISON);
        if (s.build().has("restoring_touch")) SpellEffects.restore(t);
        Fx.sound(p, "cast_heal");
        return heal(p, t, give) + ", " + s.left(Pool.LAY_ON_HANDS) + " left in the pool";
    }

    private static String divineSense(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, 10 * MINUTE);
        int found = near(p, 18, Passives::isUnholy).size();
        Fx.ring(p.level(), p.position(), 12, Look.HOLY);
        Fx.sound(p, "cast_holy");
        return found + " found";
    }

    private static String sacredWeapon(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, 10 * MINUTE);
        Fx.on(p, Look.HOLY);
        Fx.sound(p, "smite");
        return "";
    }

    private static String holyNimbus(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        String id = power.icon();
        s.start(id, now, 10 * MINUTE);
        int damage = Tuning.scale(id, s.getAbilityMod(Ability.CHA) + s.getProficiencyBonus() + level / 2);
        int fx = Fx.orbit(p, 6, 10 * MINUTE, Look.HOLY, "spirit", 6);
        Pulses.start(p, null, fx, 10 * MINUTE, () -> {
            for (LivingEntity t : near(p, 9, e -> Harm.isFoe(p, e))) {
                Harm.deal(p, t, damage, DamageType.RADIANT);
                Fx.on(t, Look.HOLY);
            }
            return true;
        }).follows(left -> Fx.orbit(p, 6, left, Look.HOLY, "spirit", 6));
        Fx.sound(p, "cast_holy");
        return "";
    }

    private static int sparkDice(CharacterSheet s, int level) {
        return roll(s, level >= 18 ? 4 : level >= 13 ? 3 : level >= 7 ? 2 : 1, 8);
    }
}
