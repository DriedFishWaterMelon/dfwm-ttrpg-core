package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import com.dfwm.ttrpg.spell.SpellEffects;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/** Everything on the feature wheel. */
public final class PowerEngine {
    private static final Random RNG = new Random();
    private static final int HIDE_DC = 15; // 2024 Hide action
    private static final int MINUTE = 1200;
    /** Using these again before they end would only waste them. */
    private static final Set<Power> RUN_ONCE = Set.of(Power.ACTION_SURGE, Power.NATURES_SANCTUARY, Power.FLURRY_OF_BLOWS, Power.PATIENT_DEFENSE, Power.STEP_OF_THE_WIND, Power.SUPERIOR_DEFENSE,
            Power.DIVINE_SENSE, Power.SACRED_WEAPON, Power.HOLY_NIMBUS, Power.NATURES_VEIL, Power.DRAGON_WINGS, Power.DRACONIC_FLIGHT, Power.LARGE_FORM, Power.STONECUNNING);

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
            return refuse(p, Turns.words("No " + power.pool.displayName().toLowerCase() + " left. Rest to regain it."));
        }
        String result;
        sheet.dice().open();
        acting = power.icon();
        try {
            result = turnsBack ? turnBack(sheet) : power.act != null ? power.act.use(p, sheet) : act(p, sheet, power, now);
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

    private static int roll(CharacterSheet s, int count, int sides) {
        return Tuning.scale(acting, s.dice().add(DiceEngine.rollDice(count, sides, 0, RNG)).total());
    }

    private static void ready(CharacterSheet sheet, Power power, long now, int ticks) {
        if (sheet.hasBuff(power.icon(), now)) throw new Power.Refused(power.displayName + " is already waiting.");
        sheet.setBuff(power.icon(), now + ticks);
    }

    private static LivingEntity foe(ServerPlayer p, double range) {
        LivingEntity t = SpellCastingEngine.findTarget(p, range, e -> Harm.canHarm(p, e));
        if (t == null) throw new Power.Refused("No target in sight.");
        return t;
    }

    /** The hurt ally you look at, or you. Sneaking always means you. */
    private static LivingEntity patient(ServerPlayer p, double range) {
        return patient(p, range, e -> false);
    }

    /** @param ill who also needs help without being hurt */
    private static LivingEntity patient(ServerPlayer p, double range, Predicate<LivingEntity> ill) {
        LivingEntity t = p.isShiftKeyDown() ? null : SpellCastingEngine.findTarget(p, range, e -> e instanceof Player && (e.getHealth() < e.getMaxHealth() || ill.test(e)));
        if (t != null) return t;
        if (p.getHealth() >= p.getMaxHealth() && !ill.test(p)) throw new Power.Refused("You are already at full health.");
        return p;
    }

    private static List<LivingEntity> near(ServerPlayer p, double radius, Predicate<LivingEntity> which) {
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), e -> Harm.canHarm(p, e) && which.test(e));
    }

    private static String heal(ServerPlayer p, LivingEntity t, float amount) {
        float before = t.getHealth();
        t.heal(amount);
        Fx.on(t, Look.HEAL);
        Fx.sound(t, "hit_heal");
        return "+" + Math.round(t.getHealth() - before) + " hit points" + (t == p ? "" : " for " + t.getName().getString());
    }

    private static String act(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        String id = power.icon();
        switch (power.name()) {
            // Fighter
            case "SECOND_WIND" -> {
                if (p.getHealth() >= p.getMaxHealth()) throw new Power.Refused("You are already at full health.");
                if (s.build().has("tactical_shift")) s.start("tactical_shift", now, Turns.burst());
                return heal(p, p, roll(s, 1, 10) + level);
            }
            case "ACTION_SURGE" -> {
                s.start(id, now, Turns.effect());
                Fx.on(p, Look.FIRE);
                Fx.sound(p, "surge");
            }
            // Rogue
            case "DASH", "HIDE" -> {
                if (!s.tryUse("cunning_action", now, Turns.again())) throw new Power.Refused("Cunning Action is not ready yet.");
                Fx.sound(p, "sneak");
                if (power == Power.DASH) {
                    s.start(id, now, Turns.burst());
                    Fx.on(p, Look.WIND);
                    return "";
                }
                DiceEngine.D20Result stealth = PlayerRolls.skill(s, Skill.STEALTH, now, RNG);
                if (stealth.total() < HIDE_DC) return stealth.format("Stealth", HIDE_DC);
                s.start(id, now, (level >= 9 ? 320 : 160));
                SpellEffects.loseTargets(p);
                Fx.on(p, Look.SHADOW);
                return stealth.format("Stealth", HIDE_DC);
            }
            case "STEADY_AIM" -> {
                if (!s.tryUse(id, now, Turns.again())) throw new Power.Refused("Steady Aim is not ready yet.");
                s.start(id, now, Turns.burst());
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, true, false));
                Fx.on(p, Look.WIND);
            }
            case "STROKE_OF_LUCK" -> {
                ready(s, power, now, MINUTE);
                Fx.on(p, Look.HOLY);
            }
            // Cleric
            case "DIVINE_SPARK_HEAL" -> {
                Fx.sound(p, "cast_holy");
                return heal(p, patient(p, 10), sparkDice(s, level) + s.getAbilityMod(Ability.WIS));
            }
            case "DIVINE_SPARK_HARM" -> {
                LivingEntity t = foe(p, 10);
                int dmg = sparkDice(s, level) + s.getAbilityMod(Ability.WIS);
                boolean resisted = Saves.resists(t, Ability.CON, s.getFeatureDc(Ability.WIS), false);
                Fx.bolt(p.level(), p.getEyePosition(), t.getBoundingBox().getCenter(), Look.HOLY, "");
                Fx.sound(t, "hit_holy");
                Harm.deal(p, t, resisted ? dmg / 2f : dmg, DamageType.RADIANT);
                return (resisted ? dmg / 2 : dmg) + " radiant" + (resisted ? ", resisted" : "");
            }
            case "TURN_UNDEAD" -> {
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
            case "PRESERVE_LIFE" -> {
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
            case "DIVINE_INTERVENTION" -> {
                ready(s, power, now, MINUTE);
                Fx.column(p.level(), p.position(), 1.2, Look.HOLY);
                Fx.sound(p, "cast_holy");
            }
            // Recovery of slots
            case "ARCANE_RECOVERY", "NATURAL_RECOVERY", "MAGICAL_CUNNING" -> {
                if (RestEngine.inCombat(p)) throw new Power.Refused("Not possible while an enemy is hunting you.");
                int slots;
                if (power == Power.MAGICAL_CUNNING) {
                    int pact = 0;
                    for (int n : s.getMaxSpellSlots()) pact = Math.max(pact, n);
                    int slotLevel = CharacterClass.WARLOCK.maxSpellLevel(level);
                    slots = s.recoverSlots((s.build().has("eldritch_master") ? pact : (pact + 1) / 2) * slotLevel);
                } else slots = s.recoverSlots((level + 1) / 2);
                if (slots == 0) throw new Power.Refused("Your spell slots are already full.");
                Fx.on(p, Look.FORCE);
                Fx.sound(p, "cast_force");
                return slots + (slots == 1 ? " slot" : " slots") + " back";
            }
            case "OVERCHANNEL", "CAREFUL_SPELL", "DISTANT_SPELL", "EMPOWERED_SPELL", "EXTENDED_SPELL", "HEIGHTENED_SPELL", "QUICKENED_SPELL", "SUBTLE_SPELL", "TRANSMUTED_SPELL", "TWINNED_SPELL" -> {
                if (power.isMetamagic() && power != Power.EMPOWERED_SPELL) {
                    long waiting = Power.values().stream().filter(o -> o.isMetamagic() && o != power && o != Power.EMPOWERED_SPELL && s.hasBuff(o.icon(), now)).count();
                    if (waiting >= (s.build().has("sorcery_incarnate") && s.hasBuff("innate_sorcery", now) ? 2 : 1)) throw new Power.Refused("Your next spell can't be bent any further.");
                }
                if (power == Power.QUICKENED_SPELL && !s.hasBuff(id, now) && !s.tryUse(id, now, Turns.effect())) throw new Power.Refused("Quickened Spell is not ready yet.");
                ready(s, power, now, MINUTE);
                Fx.on(p, Look.FORCE);
                Fx.sound(p, "surge");
                return "ready for your next spell";
            }
            // Barbarian
            case "RAGE" -> {
                if (s.hasBuff(id, now)) throw new Power.Refused("You are already raging.");
                if (ArmorClass.worn(p) == ArmorClass.Weight.HEAVY) throw new Power.Refused("You can't rage in heavy armor.");
                Concentration.end(p, s);
                s.start(id, now, s.build().has("persistent_rage") ? 10 * MINUTE : MINUTE);
                if (s.build().has("instinctive_pounce")) s.start("instinctive_pounce", now, Turns.burst());
                Fx.on(p, Look.FIRE);
                Fx.ring(p.level(), p.position(), 2.5, Look.FIRE);
                Fx.sound(p, "rage");
            }
            case "RECKLESS_ATTACK" -> {
                s.start(id, now, Turns.effect());
                Fx.on(p, Look.FIRE);
                Fx.sound(p, "surge");
            }
            case "INTIMIDATING_PRESENCE", "ABJURE_FOES" -> {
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
            // Bard
            case "BARDIC_INSPIRATION" -> {
                LivingEntity ally = p.isShiftKeyDown() ? null : SpellCastingEngine.findTarget(p, 18, SpellEffects::hasCharacter);
                ServerPlayer to = ally instanceof ServerPlayer other ? other : p;
                CharacterSheet theirs = PlayerSheetCapability.get(to).filter(CharacterSheet::isCreated).orElse(s);
                if (theirs.hasBuff(id, now)) throw new Power.Refused((to == p ? "You already have" : to.getGameProfile().getName() + " already has") + " an inspiration die.");
                theirs.setBuff(id, now + Tuning.ticks(id, 10 * MINUTE), PlayerRolls.inspirationDie(level), null);
                Fx.on(to, Look.PSYCHIC);
                if (to != p) ModNetwork.syncToPlayer(to, theirs);
                Fx.sound(to, "inspire");
                return "d" + PlayerRolls.inspirationDie(level) + " for " + (to == p ? "you" : to.getGameProfile().getName());
            }
            case "CUTTING_WORDS" -> {
                LivingEntity t = foe(p, 18);
                int dmg = roll(s, 1, PlayerRolls.inspirationDie(level)) + s.getAbilityMod(Ability.CHA);
                Harm.deal(p, t, dmg, DamageType.PSYCHIC);
                Conditions.apply(t, Condition.BANED, 120, p);
                Fx.burst(p.level(), t.getBoundingBox().getCenter(), 1, Look.PSYCHIC);
                Fx.sound(t, "hit_psychic");
                return dmg + " psychic";
            }
            // Druid
            case "WOLF_SHAPE", "BEAR_SHAPE", "HAWK_SHAPE" -> {
                Buffs.SHAPES.forEach(s::endBuff);
                s.start(id, now, 5 * MINUTE);
                TempHp.give(p, level);
                Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1.6, Look.NATURE);
                Fx.sound(p, power == Power.HAWK_SHAPE ? "cast_wind" : "roar");
            }
            case "LANDS_AID" -> {
                LivingEntity aimed = SpellCastingEngine.findTarget(p, 18, e -> Harm.canHarm(p, e));
                Vec3 at = aimed != null ? aimed.position() : p.position();
                int dice = level >= 14 ? 4 : level >= 10 ? 3 : 2;
                Fx.rise(p.level(), at, 3, Look.NATURE, "vine", 12);
                Fx.burst(p.level(), at.add(0, 0.5, 0), 3, Look.NATURE);
                Fx.sound(p.level(), at, "hit_nature");
                int hit = 0;
                for (LivingEntity t : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(3), LivingEntity::isAlive)) {
                    if (t instanceof Player other && !Harm.isRival(p, other)) heal(p, t, roll(s, dice, 6));
                    else if (Harm.canHarm(p, t)) {
                        boolean resisted = Saves.resists(t, Ability.CON, s.getFeatureDc(Ability.WIS), false);
                        Harm.deal(p, t, roll(s, dice, 6) * (resisted ? 0.5f : 1), DamageType.NECROTIC);
                        hit++;
                    }
                }
                return hit + " hit";
            }
            case "WILD_COMPANION" -> {
                return SpellCastingEngine.castFree(p, s, SpellRegistry.get("dfwm_ttrpg:find_familiar"), 1);
            }
            case "NATURES_SANCTUARY" -> {
                for (Player a : p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(8))) PlayerSheetCapability.get(a).filter(CharacterSheet::isCreated).ifPresent(o -> {
                    o.start(id, now, MINUTE);
                    if (a != p && a instanceof ServerPlayer other) ModNetwork.syncToPlayer(other, o);
                });
                Fx.rise(p.level(), p.position(), 5, Look.NATURE, "vine", 14);
                Fx.sound(p, "cast_nature");
            }
            // Monk
            case "FLURRY_OF_BLOWS", "PATIENT_DEFENSE", "STEP_OF_THE_WIND", "SUPERIOR_DEFENSE" -> {
                if (power == Power.FLURRY_OF_BLOWS && !WeaponProfile.isBare(p.getMainHandItem())) throw new Power.Refused("Only for your bare hands.");
                if (power == Power.PATIENT_DEFENSE && s.build().has("heightened_focus")) TempHp.give(p, roll(s, 2, WeaponHits.martialDie(level)));
                s.start(id, now, (power == Power.SUPERIOR_DEFENSE ? MINUTE : Turns.effect()));
                Fx.on(p, Look.WIND);
                Fx.sound(p, "surge");
            }
            case "STUNNING_STRIKE", "QUIVERING_PALM" -> {
                if (power == Power.QUIVERING_PALM && !WeaponProfile.isBare(p.getMainHandItem())) throw new Power.Refused("Only for your bare hands.");
                if (power == Power.QUIVERING_PALM && !s.hasBuff(id, now) && !s.tryUse(id, now, Turns.effect())) throw new Power.Refused("Quivering Palm is not ready yet.");
                ready(s, power, now, 200);
                Fx.on(p, Look.FORCE);
                Fx.sound(p, "surge");
                return "ready for your next hit";
            }
            case "WHOLENESS_OF_BODY" -> {
                if (p.getHealth() >= p.getMaxHealth()) throw new Power.Refused("You are already at full health.");
                return heal(p, p, roll(s, 1, WeaponHits.martialDie(level)) + Math.max(1, s.getAbilityMod(Ability.WIS)));
            }
            // Paladin
            case "LAY_ON_HANDS" -> {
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
            case "DIVINE_SENSE" -> {
                s.start(id, now, 10 * MINUTE);
                int found = near(p, 18, Passives::isUnholy).size();
                Fx.ring(p.level(), p.position(), 12, Look.HOLY);
                Fx.sound(p, "cast_holy");
                return found + " found";
            }
            case "SACRED_WEAPON" -> {
                s.start(id, now, 10 * MINUTE);
                Fx.on(p, Look.HOLY);
                Fx.sound(p, "smite");
            }
            case "HOLY_NIMBUS" -> {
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
            }
            // Ranger
            case "TIRELESS" -> {
                if (p.getAbsorptionAmount() >= 8 + Math.max(1, s.getAbilityMod(Ability.WIS))) throw new Power.Refused("You already have more temporary hit points.");
                int hp = roll(s, 1, 8) + Math.max(1, s.getAbilityMod(Ability.WIS));
                TempHp.give(p, hp);
                Fx.on(p, Look.NATURE);
                Fx.sound(p, "cast_heal");
                return "+" + hp + " temporary hit points";
            }
            case "NATURES_VEIL" -> {
                s.start(id, now, Turns.effect());
                SpellEffects.loseTargets(p);
                Fx.on(p, Look.NATURE);
                Fx.sound(p, "sneak");
            }
            // Sorcerer
            case "INNATE_SORCERY" -> {
                if (s.hasBuff(id, now)) throw new Power.Refused("Innate Sorcery is already active.");
                s.start(id, now, MINUTE);
                Fx.on(p, Look.FORCE);
                Fx.sound(p, "surge");
            }
            case "CREATE_SLOT_1", "CREATE_SLOT_2", "CREATE_SLOT_3", "CREATE_SLOT_4", "CREATE_SLOT_5" -> {
                int l = power.name().charAt(power.name().length() - 1) - '0';
                if (s.getCurrentSpellSlots()[l - 1] >= s.getMaxSpellSlots()[l - 1]) throw new Power.Refused("None of your level " + l + " slots is spent.");
                s.getCurrentSpellSlots()[l - 1]++;
                Fx.on(p, Look.FORCE);
                Fx.sound(p, "cast_force");
                return "you have " + s.getCurrentSpellSlots()[l - 1] + " again";
            }
            case "GIFT_SWITCH", "TRICK_SWITCH", "DARKVISION" -> {
                return s.flip(power.switches()) ? "on" : "off";
            }
            case "CREATE_POINTS" -> {
                int slot = s.lowestSlot(1);
                int gone = s.max(Pool.SORCERY_POINTS) - s.left(Pool.SORCERY_POINTS);
                if (slot == 0) throw new Power.Refused("You have no spell slot left.");
                if (gone == 0) throw new Power.Refused("You have all your sorcery points.");
                s.consumeSpellSlot(slot);
                s.regain(Pool.SORCERY_POINTS, slot);
                Fx.on(p, Look.FORCE);
                Fx.sound(p, "cast_force");
                return "+" + Math.min(slot, gone) + " for a level " + slot + " slot";
            }
            case "DRAGON_WINGS", "DRACONIC_FLIGHT" -> {
                s.start(id, now, (power == Power.DRAGON_WINGS ? 60 : 10) * MINUTE);
                Fx.on(p, Look.WIND);
                Fx.sound(p, "roar");
            }
            // Warlock
            case "HURL_THROUGH_HELL" -> {
                LivingEntity t = foe(p, 18);
                Fx.burst(p.level(), t.getBoundingBox().getCenter(), 1.8, Look.SHADOW);
                Fx.sound(t, "hit_shadow");
                int dmg = roll(s, 8, 10);
                boolean resisted = Saves.resists(t, Ability.CHA, s.getFeatureDc(Ability.CHA), false);
                if (resisted) return "resisted";
                Harm.deal(p, t, dmg, DamageType.PSYCHIC);
                if (t.isAlive()) Conditions.apply(t, Condition.BANISHED, 60, p);
                return dmg + " psychic";
            }
            // Species and boons
            case "STONECUNNING" -> {
                if (!p.level().getBlockState(p.getOnPos()).is(BlockTags.BASE_STONE_OVERWORLD) && p.level().getBlockState(p.getOnPos()).getSoundType() != SoundType.STONE) throw new Power.Refused("You must stand on stone.");
                s.start(id, now, 10 * MINUTE);
                Fx.ring(p.level(), p.position(), 6, Look.STONE);
                Fx.sound(p, "surge");
            }
            case "ADRENALINE_RUSH" -> {
                s.start(id, now, Turns.burst());
                TempHp.give(p, s.getProficiencyBonus());
                Fx.on(p, Look.WIND);
                Fx.sound(p, "surge");
            }
            case "LARGE_FORM" -> {
                s.start(id, now, 10 * MINUTE);
                Fx.ring(p.level(), p.position(), 2.5, Look.NATURE);
                Fx.sound(p, "roar");
            }
            case "CLOUDS_JAUNT", "BLINK_STEPS" -> {
                Vec3 to = SpellCastingEngine.findStepDestination(p, 9);
                if (to == null) throw new Power.Refused("No room to step there.");
                if (power == Power.BLINK_STEPS && !s.tryUse(id, now, Turns.again())) throw new Power.Refused("Blink Steps is not ready yet.");
                Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1.2, Look.FORCE);
                p.stopRiding();
                p.teleportTo(to.x, to.y, to.z);
                p.fallDistance = 0;
                Fx.burst(p.level(), to.add(0, 1, 0), 1.2, Look.FORCE);
                Fx.sound(p, "teleport");
            }
            case "BREATH_WEAPON" -> {
                return breathe(p, s);
            }
        }
        return "";
    }

    private static int sparkDice(CharacterSheet s, int level) {
        return roll(s, level >= 18 ? 4 : level >= 13 ? 3 : level >= 7 ? 2 : 1, 8);
    }

    private static String turnBack(CharacterSheet s) {
        Buffs.SHAPES.forEach(s::endBuff);
        return "back to yourself";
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
        Fx.sound(p, "hit_" + Look.of(element).id());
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
