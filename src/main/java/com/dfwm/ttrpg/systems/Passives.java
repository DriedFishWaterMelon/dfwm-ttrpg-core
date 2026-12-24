package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;

import java.util.Random;

/** Features that work on their own. Runs once a second. */
public final class Passives {
    private static final Random RNG = new Random();

    private Passives() {}

    static void tick(ServerPlayer p, CharacterSheet s, long now) {
        if (s.isDowned()) {
            if (s.hasBuff("aura_of_life", now)) Downed.getUp(p, s, 1, "The aura of life lifts you up.");
            return;
        }
        CharacterBuild b = s.build();
        boolean beat = now % 40 == 0;
        if (s.hasBuff("heroism", now) && beat) TempHp.give(p, s.buffPower("heroism"));
        double senses = s.hasBuff("true_seeing", now) ? 24 : s.hasBuff("see_invisibility", now) ? 16 : s.hasBuff("detect_magic", now) ? 12 : 0;
        if (b.chose("class.boon", "SIGHT")) senses = Math.max(senses, 18);
        if (s.hasBuff("detect_thoughts", now)) senses = Math.max(senses, 12);
        if (beat && (s.hasBuff("divine_sense", now) || s.hasBuff("detect_evil_and_good", now) || s.hasBuff("stonecunning", now))) {
            boolean stone = s.hasBuff("stonecunning", now);
            for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(18), e -> e != p && (stone ? e.onGround() : isUnholy(e)))) {
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50, 0, false, false), p);
            }
        }
        boolean dark = p.level().getMaxLocalRawBrightness(p.blockPosition()) <= 7;
        if (dark && p.isCrouching() && (b.has(Invocation.ONE_WITH_SHADOWS) || b.chose("class.boon", "NIGHT"))) s.setBuff("one_with_shadows", now + 30);
        if (senses > 0 && beat) {
            for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(senses), e -> Harm.isFoe(p, e))) {
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50, 0, false, false), p);
            }
        }
        if (b.has("survivor") && beat && p.getHealth() < p.getMaxHealth() / 2) p.heal(2 + Math.max(0, s.getAbilityMod(Ability.CON)) / 2f);
        if (b.has("heroic_warrior") && !s.hasHeroicInspiration() && RestEngine.inCombat(p) && s.tryUse("heroic_warrior", now, 600)) s.setHeroicInspiration(true);
        if (b.has("superior_inspiration") && RestEngine.inCombat(p) && s.left(Pool.BARDIC_INSPIRATION) < 2 && s.tryUse("refill", now, 1200)) {
            s.regain(Pool.BARDIC_INSPIRATION, 2 - s.left(Pool.BARDIC_INSPIRATION));
            ModNetwork.syncToPlayer(p, s);
        }
        if (b.has("countercharm") && now % 120 == 0) {
            for (Player ally : p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(9))) {
                ally.removeEffect(MobEffects.CONFUSION);
                Conditions.end(ally, Condition.CHARMED);
                Conditions.end(ally, Condition.FRIGHTENED);
            }
        }
        if (b.has("archdruid")) refill(p, s, Pool.WILD_SHAPE, now);
        if (b.has("monks_focus")) focus(p, s, now);
        if (b.has("aura_of_devotion") || b.has("aura_of_courage")) auras(p, s);
        if (beat && (b.has("feral_senses") || b.has(Invocation.WITCH_SIGHT))) reveal(p, 9);
        for (Perk perk : b.perks()) if (perk.works(p, s)) perk.everySecond(p, s);
        Scripts.fireMoment("second", p, s);
    }

    /** An empty pool gets one use back every minute. */
    private static void refill(ServerPlayer p, CharacterSheet s, Pool pool, long now) {
        if (s.left(pool) > 0 || !s.tryUse("refill", now, 1200)) return;
        s.regain(pool, 1);
        ModNetwork.syncToPlayer(p, s);
    }

    private static void focus(ServerPlayer p, CharacterSheet s, long now) {
        if (s.left(Pool.FOCUS) >= 4 || !RestEngine.inCombat(p)) return;
        if (s.left(Pool.FOCUS) == 0 && s.spend(Pool.UNCANNY_METABOLISM, 1)) {
            s.regain(Pool.FOCUS, 1000);
            p.heal(s.getLevel() + DiceEngine.rollDice(1, WeaponHits.martialDie(s.getLevel()), 0, RNG).total());
            Fx.on(p, Look.HEAL);
            ModNetwork.sendDiceFeed(p, s, "Uncanny Metabolism: your focus is back");
        } else if (s.build().has("perfect_focus") && s.tryUse("perfect_focus", now, 600)) {
            s.regain(Pool.FOCUS, 4 - s.left(Pool.FOCUS));
        } else return;
        ModNetwork.syncToPlayer(p, s);
    }

    private static void auras(ServerPlayer paladin, CharacterSheet s) {
        for (Player ally : paladin.level().getEntitiesOfClass(Player.class, paladin.getBoundingBox().inflate(Saves.auraRadius(s)))) {
            if (PlayerSheetCapability.get(ally).filter(CharacterSheet::isDowned).isPresent()) continue;
            if (s.build().has("aura_of_devotion")) {
                ally.removeEffect(MobEffects.WEAKNESS);
                ally.removeEffect(MobEffects.CONFUSION);
                Conditions.end(ally, Condition.CHARMED);
            }
            if (!s.build().has("aura_of_courage")) continue;
            ally.removeEffect(MobEffects.BLINDNESS);
            ally.removeEffect(MobEffects.DARKNESS);
            Conditions.end(ally, Condition.FRIGHTENED);
        }
    }

    /** Undead and fiends, as far as Minecraft tells them apart. */
    public static boolean isUnholy(LivingEntity e) {
        return e.getMobType() == MobType.UNDEAD || e.fireImmune();
    }

    private static void reveal(ServerPlayer p, double radius) {
        for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), e -> Harm.isFoe(p, e))) {
            Conditions.apply(e, Condition.REVEALED, 60, p);
        }
    }
}
