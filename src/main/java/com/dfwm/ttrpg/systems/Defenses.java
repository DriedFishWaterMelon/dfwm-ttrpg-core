package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Everything that makes a hit on a character hurt less. */
final class Defenses {
    private static final Random RNG = new Random();
    /** Damage that Armor Class doesn't help against. Packs can add to it. */
    private static final TagKey<net.minecraft.world.damagesource.DamageType> IGNORES_ARMOR_CLASS = TagKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(TtrpgMod.MOD_ID, "ignores_armor_class"));

    /** The last attack that did nothing. Slimes touch many times a second and arrows bounce: those are still the same attack. */
    private record Shrugged(Entity attacker, long until) {}

    private static final Map<UUID, Shrugged> SHRUGGED = new HashMap<>();

    private Defenses() {}

    /** Whether the hit does nothing at all. */
    static boolean isIgnored(ServerPlayer p, CharacterSheet s, DamageSource source, long now) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (s.hasBuff("etherealness", now)) return true;
        if ((s.hasBuff("globe_of_invulnerability", now) || s.hasBuff("antimagic_field", now)) && Harm.isMagic(source)) return true;
        if ((s.hasBuff("wall_of_force", now) || s.hasBuff("wind_wall", now)) && source.is(DamageTypeTags.IS_PROJECTILE)) return true;
        if (source.getEntity() == null || source.getEntity() == p) return false;
        Shrugged last = SHRUGGED.get(p.getUUID());
        if (last != null && now < last.until && last.attacker == source.getEntity()) return true;
        if (attackMisses(p, s, source, now)) {
            SHRUGGED.put(p.getUUID(), new Shrugged(source.getEntity(), now + 10));
            if (source.getEntity() instanceof LivingEntity attacker) Scripts.fireMeeting("dodge", p, s, attacker, source.getDirectEntity() == attacker);
            return true;
        }
        return false;
    }

    static void forget(ServerPlayer p) {
        SHRUGGED.remove(p.getUUID());
    }

    private static boolean attackMisses(ServerPlayer p, CharacterSheet s, DamageSource source, long now) {
        if (s.hasBuff("mirror_image", now)) {
            int left = s.buffPower("mirror_image") - 1;
            if (left <= 0) s.endBuff("mirror_image");
            else s.setBuff("mirror_image", s.buffUntil("mirror_image"), left, null);
            Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1, Look.PSYCHIC);
            return true;
        }
        if (s.hasBuff("blink", now)) {
            s.setBuff("blink", s.buffUntil("blink"), 1 - s.buffPower("blink") % 2, null);
            if (s.buffPower("blink") == 1) {
                Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1, Look.ARCANE);
                return true;
            }
        }
        return false;
    }

    /** Whether this is an attack of a creature, the kind that Armor Class is for. */
    private static boolean isBlow(DamageSource source) {
        return source.getEntity() instanceof LivingEntity && !Harm.isMagic(source) && !source.is(IGNORES_ARMOR_CLASS);
    }

    /** Whether something makes it easier or harder to hit this character. */
    private static RollMode attackMode(ServerPlayer p, CharacterSheet s, DamageSource source, long now) {
        LivingEntity attacker = (LivingEntity) source.getEntity();
        boolean harder = Buffs.isUnseen(s, now) || attacker.hasEffect(MobEffects.POISON) || Conditions.has(attacker, Condition.RESTRAINED) || Conditions.has(attacker, Condition.PRONE)
                || Harm.isUnholy(attacker) && (s.hasBuff("protection_from_evil", now) || s.hasBuff("dispel_evil_and_good", now))
                || s.build().chose("class.defense_tactic", "MULTIATTACK_DEFENSE") && !s.isReady("multiattack", now, Turns.once());
        for (String buff : List.of("blur", "holy_aura", "foresight", "patient_defense")) harder |= s.hasBuff(buff, now);
        boolean easier = !s.build().has("elusive") && (s.hasBuff("reckless_attack", now) || Conditions.isExposed(p));
        return RollMode.resolve(easier, harder);
    }

    static void apply(LivingHurtEvent event, ServerPlayer p, CharacterSheet s, long now) {
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        CharacterBuild b = s.build();
        LivingEntity attacker = source.getEntity() instanceof LivingEntity e && e != p ? e : null;
        boolean blow = attacker != null && !Harm.isMagic(source) && !source.is(DamageTypeTags.IS_EXPLOSION);
        boolean upClose = blow && source.getDirectEntity() == attacker;
        float dmg = event.getAmount();

        if (source.is(DamageTypeTags.IS_EXPLOSION)) dmg = dodgeExplosion(p, s, dmg);
        if (source.is(DamageTypeTags.IS_FALL) && b.has("slow_fall")) dmg = Math.max(0, dmg - 5 * b.level);

        DamageType type = typeOf(source);
        if (type != null && isResistant(s, type, now)) dmg *= 0.5f;
        if (isBlow(source)) {
            RollMode mode = attackMode(p, s, source, now);
            float shift = TtrpgConfig.DISADVANTAGE_PERCENT.get() / 100f;
            if (mode != RollMode.NORMAL) dmg *= mode == RollMode.DISADVANTAGE ? 1 - shift : 1 + shift;
            dmg = ArmorClass.of(p, s, now).reduce(dmg);
        }

        if (blow) {
            if (s.hasBuff("rage", now) || s.hasBuff("stoneskin", now) || s.hasBuff("gaseous_form", now)) dmg *= 0.5f;
            if (b.chose("class.defense_tactic", "ESCAPE_THE_HORDE") && foesAround(p, 5) >= 2) dmg *= 0.8f;
            s.tryUse("multiattack", now, Turns.once());
        }
        if (s.hasBuff("superior_defense", now)) dmg *= 0.5f;
        if (s.hasBuff("warding_bond", now)) dmg *= 0.75f;
        if (b.chose("class.boon", "NIGHT") && type != DamageType.PSYCHIC && type != DamageType.RADIANT && p.level().getMaxLocalRawBrightness(p.blockPosition()) <= 7) dmg *= 0.5f;
        if (attacker != null && dmg >= 6 && b.chose("species.giant", "STONE") && s.isOn("giant_gift") && s.spend(Pool.GIANT_GIFT, 1)) {
            dmg -= DiceEngine.rollDice(1, 12, Math.max(0, s.getAbilityMod(Ability.CON)), RNG).total();
            ModNetwork.sendDiceFeed(p, s, "Stone's Endurance softens the blow");
        }
        if (attacker != null && s.hasBuff("resistance", now)) dmg -= DiceEngine.rollDice(1, 4, 0, RNG).total();

        if (attacker != null && dmg > 0) {
            boolean dodges = b.has("uncanny_dodge") || b.has("superior_hunters_defense");
            if (dodges && s.tryUse("uncanny_dodge", now, Turns.again())) {
                dmg *= 0.5f;
                ModNetwork.sendDiceFeed(p, s, (b.has("uncanny_dodge") ? "Uncanny Dodge" : "Superior Defense") + ": damage halved");
            }
            if (b.has("deflect_attacks") && (blow || b.has("deflect_energy")) && s.tryUse("deflect", now, Turns.once())) {
                dmg -= Tuning.scale("deflect_attacks", DiceEngine.rollDice(1, 10, Math.max(0, s.getAbilityMod(Ability.DEX)) + b.level, RNG).total());
                Fx.sound(p, "shield");
            }
        }
        for (Perk perk : b.perks()) if (perk.works(p, s)) dmg = perk.onHurt(p, s, source, dmg);
        if (dmg > 0) dmg = Scripts.fireHurt(p, s, attacker, upClose, dmg, type);
        dmg = Math.max(0, dmg);
        event.setAmount(dmg);
        if (dmg <= 0) event.setCanceled(true);
        if (dmg <= 0 && attacker != null) Scripts.fireMeeting("dodge", p, s, attacker, upClose);

        if (attacker != null && dmg > 0 && attacker.distanceTo(p) <= 18 && b.chose("species.giant", "STORM") && s.isOn("giant_gift") && s.spend(Pool.GIANT_GIFT, 1)) {
            Fx.burst(p.level(), attacker.getBoundingBox().getCenter(), 1, Look.LIGHTNING);
            Harm.deal(p, attacker, DiceEngine.rollDice(1, 8, 0, RNG).total(), DamageType.THUNDER);
        }
        if (upClose) strikeBack(p, s, attacker, now);
        if (!s.getConcentratingSpellId().isEmpty() && dmg >= 1.0f) Saves.concentration(p, s, Rules5e.concentrationDc(dmg));
    }

    private static int foesAround(ServerPlayer p, double radius) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), e -> Harm.isFoe(p, e)).size();
    }

    /** Danger Sense and Evasion: quick characters throw themselves aside. */
    private static float dodgeExplosion(ServerPlayer p, CharacterSheet s, float dmg) {
        CharacterBuild b = s.build();
        boolean evasion = b.has("evasion");
        if (!evasion && !b.has("danger_sense")) return dmg;
        boolean success = Saves.roll(p, s, Ability.DEX, 13, false, false).success();
        ModNetwork.sendDiceFeed(p, s, success ? "You throw yourself aside" : "Too slow to dodge");
        return evasion ? success ? 0 : dmg / 2 : success ? dmg / 2 : dmg;
    }

    private static void strikeBack(ServerPlayer p, CharacterSheet s, LivingEntity attacker, long now) {
        if (s.hasBuff("fire_shield", now) && s.tryUse("fire_shield", now, 10)) {
            Fx.burst(p.level(), attacker.getBoundingBox().getCenter(), 1, Look.FIRE);
            Harm.deal(p, attacker, DiceEngine.rollDice(2, 8, 0, RNG).total(), DamageType.FIRE);
        }
        if (s.build().has("retaliation") && s.tryUse("retaliation", now, Turns.once())) {
            Harm.deal(p, attacker, Tuning.scale("retaliation", DiceEngine.rollDice(1, 8, s.getAbilityMod(Ability.STR), RNG).total()), DamageType.SLASHING);
        }
    }

    private static boolean isResistant(CharacterSheet s, DamageType type, long now) {
        if (s.hasResistance(type)) return true;
        return switch (type) {
            case FIRE, COLD, LIGHTNING, ACID, THUNDER -> s.hasBuff("protection_from_energy", now) || s.hasBuff("fire_shield", now) && (type == DamageType.FIRE || type == DamageType.COLD);
            case POISON -> s.hasBuff("protection_from_poison", now);
            case NECROTIC -> s.hasBuff("aura_of_life", now);
            case PSYCHIC -> s.hasBuff("mind_blank", now);
            default -> false;
        };
    }

    /** The 5E kind of a vanilla or modded damage source, or null for plain blows. */
    static DamageType typeOf(DamageSource source) {
        for (DamageType t : DamageType.values()) if (source.getMsgId().equals("dfwm_ttrpg." + t.getId())) return t;
        if (source.is(DamageTypeTags.IS_FIRE)) return DamageType.FIRE;
        if (source.is(DamageTypeTags.IS_FREEZING)) return DamageType.COLD;
        if (source.is(DamageTypeTags.IS_LIGHTNING)) return DamageType.LIGHTNING;
        if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FALL)) return DamageType.BLUDGEONING;
        String id = source.getMsgId();
        if (id.contains("wither")) return DamageType.NECROTIC;
        if (id.contains("poison")) return DamageType.POISON;
        return id.contains("agic") ? DamageType.FORCE : null;
    }

    /** Something keeps a dying character standing. Returns the health to go on with, or 0. */
    static float cheatDeath(ServerPlayer p, CharacterSheet s, long now) {
        if (s.spend(Pool.RELENTLESS_ENDURANCE, 1)) {
            ModNetwork.sendDiceFeed(p, s, "Relentless Endurance: you refuse to fall");
            return 1;
        }
        if (s.endBuff("clone")) {
            ModNetwork.sendDiceFeed(p, s, "You wake up in your spare body");
            SpellEffects.recall(p);
            return p.getMaxHealth();
        }
        if (s.hasBuff("death_ward", now)) {
            s.endBuff("death_ward");
            ModNetwork.sendDiceFeed(p, s, "Death Ward keeps you standing");
            return 1;
        }
        if (s.hasBuff("rage", now) && s.left(Pool.RELENTLESS_RAGE) > 0) {
            int dc = 10 + 5 * (s.max(Pool.RELENTLESS_RAGE) - s.left(Pool.RELENTLESS_RAGE));
            s.spend(Pool.RELENTLESS_RAGE, 1);
            if (Saves.roll(p, s, Ability.CON, dc, false, false).success()) {
                ModNetwork.sendDiceFeed(p, s, "Relentless Rage: you refuse to fall");
                return 2 * s.getLevel();
            }
        }
        return 0;
    }
}
