package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

import static com.dfwm.ttrpg.systems.PowerEngine.MINUTE;
import static com.dfwm.ttrpg.systems.PowerEngine.near;
import static com.dfwm.ttrpg.systems.PowerEngine.roll;

/** The powers of species and epic boons, and the switches on the feature wheel. */
final class SpeciesPowers {
    private SpeciesPowers() {}

    static void addTo(Map<String, PowerEngine.Deed> to) {
        to.put("GIFT_SWITCH", SpeciesPowers::flip);
        to.put("TRICK_SWITCH", SpeciesPowers::flip);
        to.put("DARKVISION", SpeciesPowers::flip);
        to.put("STONECUNNING", SpeciesPowers::stonecunning);
        to.put("ADRENALINE_RUSH", SpeciesPowers::adrenalineRush);
        to.put("LARGE_FORM", SpeciesPowers::largeForm);
        to.put("CLOUDS_JAUNT", SpeciesPowers::step);
        to.put("BLINK_STEPS", SpeciesPowers::step);
        to.put("BREATH_WEAPON", SpeciesPowers::breathWeapon);
    }

    private static String flip(ServerPlayer p, CharacterSheet s, Power power, long now) {
        return s.flip(power.switches()) ? "on" : "off";
    }

    private static String stonecunning(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        if (!p.level().getBlockState(p.getOnPos()).is(BlockTags.BASE_STONE_OVERWORLD) && p.level().getBlockState(p.getOnPos()).getSoundType() != SoundType.STONE) throw new Power.Refused("You must stand on stone.");
        s.start(id, now, 10 * MINUTE);
        Fx.ring(p.level(), p.position(), 6, Look.STONE);
        Fx.sound(p, "surge");
        return "";
    }

    private static String adrenalineRush(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, Turns.burst());
        TempHp.give(p, s.getProficiencyBonus());
        Fx.on(p, Look.WIND);
        Fx.sound(p, "surge");
        return "";
    }

    private static String largeForm(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, 10 * MINUTE);
        Fx.ring(p.level(), p.position(), 2.5, Look.NATURE);
        Fx.sound(p, "roar");
        return "";
    }

    private static String step(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        Vec3 to = SpellCastingEngine.findStepDestination(p, 9);
        if (to == null) throw new Power.Refused("No room to step there.");
        if (power == Power.BLINK_STEPS && !s.tryUse(id, now, Turns.again())) throw new Power.Refused("Blink Steps is not ready yet.");
        Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1.2, Look.ARCANE);
        p.stopRiding();
        p.teleportTo(to.x, to.y, to.z);
        p.fallDistance = 0;
        Fx.burst(p.level(), to.add(0, 1, 0), 1.2, Look.ARCANE);
        Fx.sound(p, "teleport");
        return "";
    }

    private static String breathWeapon(ServerPlayer p, CharacterSheet s, Power power, long now) {
        return breathe(p, s);
    }

    private static List<LivingEntity> breathed(ServerPlayer p) {
        return near(p, 7, e -> p.getLookAngle().dot(e.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize()) > 0.45 && p.hasLineOfSight(e));
    }

    private static String breathe(ServerPlayer p, CharacterSheet s) {
        if (breathed(p).isEmpty()) throw new Power.Refused("Nothing in front of you.");
        DamageType element = s.build().ancestry();
        int level = s.getLevel();
        int dmg = roll(s, level >= 17 ? 4 : level >= 11 ? 3 : level >= 5 ? 2 : 1, 10);
        int dc = s.getFeatureDc(Ability.CON);
        Vec3 look = p.getLookAngle();
        Vec3 eye = p.getEyePosition();
        Fx.cone(p.level(), eye.subtract(0, 0.2, 0), look, 6, Look.of(element));
        Fx.sound(p, "roar");
        Fx.sound(p, Look.of(element).hitSound());
        int hits = 0;
        for (LivingEntity t : breathed(p)) {
            boolean resisted = Saves.resists(t, Ability.DEX, dc, false);
            Harm.deal(p, t, resisted ? dmg / 2f : dmg, element);
            if (element == DamageType.COLD) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), p);
            if (element == DamageType.POISON) t.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0), p);
            hits++;
        }
        return dmg + " " + element.getDisplayName().toLowerCase() + ", " + hits + " hit";
    }
}
