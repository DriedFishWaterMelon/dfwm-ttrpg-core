package com.dfwm.ttrpg.systems;

import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.Snowball;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.data.OriginFeat;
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
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.dfwm.ttrpg.script.Moments;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.script.Weapon;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/** Everything a character adds to a weapon hit. There is no roll to hit: a swing that connects connects. */
final class WeaponHits {
    private static final Random RNG = new Random();
    static final float FULL_SWING = 0.9f;
    static final Map<Entity, ItemStack> SHOT_WITH = new WeakHashMap<>();

    private WeaponHits() {}

    /** @param ranged bow, crossbow or anything else that flies; thrown tridents count as melee
     *  @param bare   no weapon at all: fists, or an animal's claws */
    private record Hit(ServerPlayer attacker, CharacterSheet sheet, LivingEntity victim, long now, boolean ranged, boolean bare, WeaponProfile weapon, Weapon held, RollMode mode, boolean crit, int attackMod, double weight, List<String> notes) {
        CharacterBuild build() {
            return sheet.build();
        }

        boolean melee() {
            return !ranged;
        }

        boolean onceATurn(String what) {
            return sheet.tryUse(what, now, Turns.once());
        }

        /** Dice, doubled on a critical hit. */
        int roll(int count, int sides) {
            return sheet.dice().add(DiceEngine.rollDice(count * (crit ? 2 : 1), sides, 0, RNG)).total();
        }

        /** Dice of one feature, whose strength files can change. */
        int roll(String feature, int count, int sides) {
            return Tuning.scale(feature, roll(count, sides));
        }

        boolean has(String buff) {
            return sheet.hasBuff(buff, now);
        }
    }

    /** How hard a weapon hit landed (0..1), or -1 if this damage isn't a direct weapon hit. */
    private static float strength(DamageSource source, ServerPlayer attacker, LivingEntity victim, CharacterSheet sheet, long now) {
        Entity direct = source.getDirectEntity();
        if (direct == attacker) return sheet.consumeSwing(victim.getId(), now);
        if (!source.is(DamageTypeTags.IS_PROJECTILE) || direct instanceof Snowball || direct instanceof ThrownEgg || direct instanceof ThrownEnderpearl) return -1.0f;
        // Bows fire faster arrows the further they are drawn; ~2.5 blocks/tick is a full draw after some drag.
        if (direct instanceof AbstractArrow arrow && !(arrow instanceof ThrownTrident)) {
            return (float) Math.min(1.0, arrow.getDeltaMovement().length() / 2.5);
        }
        return 1.0f;
    }

    static void apply(LivingHurtEvent event, ServerPlayer attacker, CharacterSheet sheet, long now) {
        LivingEntity victim = event.getEntity();
        DamageSource source = event.getSource();
        float strength = strength(source, attacker, victim, sheet, now);
        if (strength < 0.0f) return;
        CharacterBuild b = sheet.build();
        sheet.dice().open();
        float weaponDamage = event.getAmount();
        if (strength < FULL_SWING && b.chose("class.boon", "PROWESS") && sheet.tryUse("peerless_aim", now, Turns.once())) {
            weaponDamage /= 0.2f + strength * strength * 0.8f; // what vanilla took off for the weak swing
            strength = 1.0f;
        }
        boolean full = strength >= FULL_SWING;
        if (TtrpgConfig.WEAPON_DAMAGE_MODE.get() == TtrpgConfig.WeaponDamageMode.AUTO_DICE_AVG) {
            weaponDamage = (float) DiceEngine.rollAverageMatched(weaponDamage, RNG);
        }

        boolean thrown = source.getDirectEntity() instanceof ThrownTrident;
        boolean ranged = source.getDirectEntity() != attacker && !thrown;
        ItemStack weapon = thrown ? new ItemStack(Items.TRIDENT) : ranged ? SHOT_WITH.getOrDefault(source.getDirectEntity(), attacker.getMainHandItem()) : attacker.getMainHandItem();
        WeaponProfile profile = WeaponProfile.of(weapon);
        WeaponMastery mastery = sheet.hasMastery(profile.mastery()) ? profile.mastery() : null;
        List<String> tactic = b.picks("class.tactical_master");
        if (mastery == null && profile.mastery() != null && !tactic.isEmpty()) mastery = WeaponMastery.valueOf(tactic.get(0));
        boolean shaped = Buffs.isShaped(sheet, now);
        boolean bare = !ranged && !thrown && (WeaponProfile.isBare(weapon) || shaped);
        if (shaped && bare) weaponDamage = Math.min(weaponDamage, 1); // an animal bites, whatever it held before

        Weapon held = Weapon.of(weapon, bare, thrown);
        int attackMod = attackMod(sheet, profile, ranged, bare, shaped, now);
        double weight = WeaponProfile.weight(weapon, ranged, bare);
        double modScale = TtrpgConfig.ABILITY_MOD_DAMAGE_SCALE.get() * weight;
        double swingScale = mastery == WeaponMastery.GRAZE ? 1.0 : strength;
        float damage = Math.max(Math.min(1.0f, weaponDamage), weaponDamage + (float) (attackMod * modScale * swingScale));

        boolean vexed = victim.getUUID().equals(sheet.getVexTargetUuid()) && sheet.hasBuff("vex", now);
        boolean marked = victim.getUUID().equals(sheet.getMarkedTargetUuid());
        boolean unaware = attacker.isCrouching() && victim instanceof Mob mob && mob.getTarget() != attacker;
        boolean reckless = !ranged && sheet.hasBuff("reckless_attack", now);
        boolean ready = b.has("feral_instinct") && victim.getHealth() >= victim.getMaxHealth();
        for (String buff : List.of("steady_aim", "studied_attacks", "foresight")) ready |= sheet.hasBuff(buff, now);
        Moments.Attack scripted = Scripts.fireAttack(attacker, sheet, victim, !ranged && !thrown, held);
        RollMode mode = RollMode.resolve(
                scripted != null && scripted.easier || vexed || unaware || reckless || ready || Buffs.isUnseen(sheet, now) || Conditions.isExposed(victim) || marked && b.has("precise_hunter"),
                scripted != null && scripted.harder || attacker.hasEffect(MobEffects.BLINDNESS) || attacker.hasEffect(MobEffects.POISON) || ArmorClass.of(attacker, sheet, now).untrained()
        );
        if (vexed) sheet.setVexTarget(null);
        Buffs.revealBy(attacker, sheet);

        List<String> notes = new ArrayList<>();
        boolean crit = false;
        boolean rollsToHit = TtrpgConfig.PLAYERS_ROLL_TO_HIT.get();
        DiceEngine.D20Result d20 = full || rollsToHit ? sheet.dice().add(DiceEngine.rollD20(mode, 0, 0, sheet.getSpecies().has("luck"), RNG)) : null;
        int added = 0;
        if (rollsToHit) {
            int bonus = attackMod + sheet.getProficiencyBonus() + (ranged && b.hasStyle("ARCHERY") ? 2 : 0) + (sheet.hasBuff("bless", now) ? 1 + RNG.nextInt(4) : 0) + (sheet.hasBuff("magic_weapon", now) ? sheet.buffPower("magic_weapon") : 0);
            int need = MonsterStats.armorClass(victim).value();
            boolean hits = sheet.hasBuff("stroke_of_luck", now) || !d20.isNat1() && (d20.isCritical(sheet.getCritThreshold()) || d20.chosenDie() + bonus >= need);
            if (!hits && !d20.isNat1()) {
                added = Scripts.fireRoll("attack", attacker, sheet, victim, !ranged && !thrown, d20.chosenDie(), need - d20.chosenDie() - bonus, "attack");
                hits = d20.chosenDie() + bonus + added >= need;
            }
            if (!hits) {
                ModNetwork.sendDiceFeed(attacker, sheet, "Miss (" + (d20.chosenDie() + bonus + added) + " against " + need + ")");
                if (mastery == WeaponMastery.GRAZE && attackMod > 0) event.setAmount(attackMod);
                else event.setCanceled(true);
                return;
            }
        }
        if (full) {
            sheet.endBuff("studied_attacks");
            crit = sheet.endBuff("stroke_of_luck") || d20.isCritical(sheet.getCritThreshold());
            if (!crit && !rollsToHit) { // every blow lands, so a better roll can only make it a critical one
                int missing = sheet.getCritThreshold() - d20.chosenDie();
                crit = Scripts.fireRoll("attack", attacker, sheet, victim, !ranged && !thrown, d20.chosenDie(), missing, "attack") >= missing;
            }
            if (crit) {
                // Rolling the weapon's dice again keeps crits meaningful for any modded weapon.
                damage += (float) DiceEngine.rollAverageMatched(weaponDamage, RNG);
                if (b.chose("class.boon", "OFFENSE")) damage += Math.max(b.score(Ability.STR), b.score(Ability.DEX));
                notes.add("CRITICAL HIT");
                Fx.sound(victim, "critical");
                if (b.has("remarkable_athlete")) sheet.start("remarkable_athlete", now, Turns.burst());
            }
        } else if (b.has("studied_attacks")) {
            sheet.start("studied_attacks", now, Turns.effect());
        }
        if (!crit && mode == RollMode.DISADVANTAGE && mastery != WeaponMastery.GRAZE) damage *= 0.8f;

        Hit hit = new Hit(attacker, sheet, victim, now, ranged, bare, profile, held, mode, crit, attackMod, weight, notes);
        if (bare) damage += bareHands(hit, shaped, strength);
        if (full) {
            damage += styleBonus(hit);
            damage += classBonus(hit);
            damage += spellBonus(hit);
            if (mastery != null && !shaped) applyMastery(hit, mastery);
        }
        if (b.chose("class.boon", "OFFENSE") && !(bare && b.has("empowered_strikes"))) damage *= throughArmor(victim, damage);
        event.setAmount(damage);
        if (notes.isEmpty()) sheet.dice().close();
        else ModNetwork.sendDiceFeed(attacker, sheet, String.join(", ", notes) + ": " + Math.round(damage) + " damage");
    }

    private static int attackMod(CharacterSheet sheet, WeaponProfile profile, boolean ranged, boolean bare, boolean shaped, long now) {
        int str = sheet.getAbilityMod(Ability.STR);
        int dex = sheet.getAbilityMod(Ability.DEX);
        if (ranged) return dex;
        boolean monk = sheet.build().has("martial_arts");
        int best = profile.finesse() || monk && (bare || profile.mastery() == WeaponMastery.NICK) ? Math.max(str, dex) : str;
        Ability magic = sheet.build().magicAbility();
        boolean magical = magic != null && (shaped || sheet.hasBuff("shillelagh", now) || sheet.build().has(Invocation.PACT_OF_THE_BLADE));
        return magical ? Math.max(best, sheet.getAbilityMod(magic)) : best;
    }

    static int martialDie(int level) {
        return level >= 17 ? 12 : level >= 11 ? 10 : level >= 5 ? 8 : 6;
    }

    /** Monks' fists and animal claws hit like weapons. */
    private static float bareHands(Hit h, boolean shaped, float strength) {
        float dmg = 0;
        if (shaped) {
            dmg += h.has("bear_shape") ? h.roll("bear_shape", 2, 8) : h.has("wolf_shape") ? h.roll("wolf_shape", 1, 10) : h.roll("hawk_shape", 1, 4);
            if (h.build().has("elemental_fury") && h.build().level >= 8) dmg += h.roll(1, 6);
        } else if (h.build().has("martial_arts")) {
            int die = martialDie(h.build().level);
            dmg += h.roll("martial_arts", 1, die);
            if (h.build().has("extra_attack")) dmg *= 1.35f;
            if (h.has("flurry_of_blows")) {
                dmg += h.roll("flurry_of_blows", h.build().has("heightened_focus") ? 2 : 1, die);
                if (h.build().has("open_hand_technique") && h.onceATurn("open_hand") && !Saves.resists(h.victim, Ability.DEX, h.sheet.getFeatureDc(Ability.WIS), false)) {
                    Conditions.apply(h.victim, Condition.PRONE, 60, h.attacker);
                    h.notes.add("knocked down");
                }
            }
            if (h.build().has("empowered_strikes")) dmg *= throughArmor(h.victim, dmg);
        }
        return dmg * strength;
    }

    /** How much more must be dealt so that only half of the target's armor counts. */
    private static float throughArmor(LivingEntity victim, float damage) {
        if (damage <= 0) return 1;
        float armor = victim.getArmorValue();
        float tough = (float) (victim.getAttribute(Attributes.ARMOR_TOUGHNESS) == null ? 0 : victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        return CombatRules.getDamageAfterAbsorb(damage, armor / 2, tough) / Math.max(0.01f, CombatRules.getDamageAfterAbsorb(damage, armor, tough));
    }

    private static float styleBonus(Hit h) {
        boolean offhandWeapon = h.attacker.getOffhandItem().getItem() instanceof TieredItem;
        boolean armed = h.weapon.mastery() != null && h.melee();
        if (h.ranged && h.build().hasStyle("ARCHERY")) return (float) (2 * h.weight);
        if (armed && h.attacker.getOffhandItem().isEmpty() && h.build().hasStyle("GREAT_WEAPON")) return (float) (2 * h.weight);
        return armed && offhandWeapon && h.build().hasStyle("TWO_WEAPON") ? 2 : 0;
    }

    private static float classBonus(Hit h) {
        CharacterBuild b = h.build();
        CharacterSheet s = h.sheet;
        LivingEntity v = h.victim;
        int level = b.level;
        float bonus = 0;
        if (h.melee() && h.has("rage")) {
            int rage = level >= 16 ? 4 : level >= 9 ? 3 : 2;
            bonus += (float) (rage * Tuning.strength("rage") * h.weight);
            if (b.has("frenzy") && h.has("reckless_attack") && h.onceATurn("frenzy")) {
                bonus += h.roll("frenzy", rage, 6);
                h.notes.add("Frenzy");
            }
        }
        if (b.has("brutal_strike") && h.melee() && h.has("reckless_attack") && h.onceATurn("brutal_strike")) {
            bonus += h.roll("brutal_strike", b.has("greater_brutal_strike") ? 2 : 1, 10);
            v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), h.attacker);
            if (b.has("improved_brutal_strike")) Conditions.apply(v, Condition.BANED, 60, h.attacker);
            if (b.has("greater_brutal_strike")) SpellEffects.push(v, h.attacker.position(), 0.8, 0.25);
            h.notes.add("Brutal Strike");
        }
        if (b.has("sneak_attack")) bonus += sneakAttack(h);
        if (h.melee() && s.endBuff("stunning_strike")) {
            boolean resisted = Saves.resists(v, Ability.CON, s.getFeatureDc(Ability.WIS), false);
            boolean stunned = !resisted && Conditions.apply(v, Condition.HELD, 60, h.attacker);
            if (!stunned) {
                v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), h.attacker);
                s.setVexTarget(v.getUUID());
                s.start("vex", h.now, 60);
            }
            h.notes.add(stunned ? "Stunned" : "Stun resisted");
            Fx.burst(v.level(), v.getEyePosition(), 0.8, Look.FORCE);
        }
        if (h.bare && s.endBuff("quivering_palm")) {
            boolean resisted = Saves.resists(v, Ability.CON, s.getFeatureDc(Ability.WIS), false);
            bonus += h.roll("quivering_palm", 10, 12) * (resisted ? 0.5f : 1);
            h.notes.add("Quivering Palm");
            Fx.burst(v.level(), v.getBoundingBox().getCenter(), 2, Look.FORCE);
            Fx.sound(v, "hit_force");
        }
        if (h.melee() && b.has("radiant_strikes")) bonus += h.roll("radiant_strikes", 1, 8);
        if (h.has("sacred_weapon") && h.onceATurn("sacred_weapon_light")) bonus += (float) ((Math.max(1, s.getAbilityMod(Ability.CHA)) + s.getProficiencyBonus()) * Tuning.strength("sacred_weapon"));
        if (b.chose("class.strikes", "STRIKE") && h.onceATurn("strikes")) bonus += h.roll("strikes", b.has("improved_blessed_strikes") || b.has("improved_elemental_fury") ? 2 : 1, 8);
        if (b.chose("class.hunter", "COLOSSUS_SLAYER") && v.getHealth() < v.getMaxHealth() && h.onceATurn("colossus_slayer")) bonus += h.roll("colossus_slayer", 1, 8);
        if (b.chose("class.hunter", "HORDE_BREAKER") && h.onceATurn("horde_breaker")) splash(h, h.roll("horde_breaker", 1, 8), "Horde Breaker");
        if (h.melee() && b.has(Invocation.LIFEDRINKER) && h.onceATurn("lifedrinker")) {
            bonus += h.roll("lifedrinker", 1, 6);
            h.attacker.heal(3);
        }
        if (h.melee() && b.has(Invocation.ELDRITCH_SMITE) && h.attacker.isCrouching() && h.onceATurn("eldritch_smite")) {
            int slot = s.lowestSlot(1);
            if (slot > 0 && s.consumeSpellSlot(slot)) {
                bonus += h.roll("eldritch_smite", 1 + slot, 8);
                Conditions.apply(v, Condition.PRONE, 60, h.attacker);
                h.notes.add("Eldritch Smite");
                Fx.burst(v.level(), v.getBoundingBox().getCenter(), 1.2, Look.FORCE);
            }
        }
        bonus += giantGift(h);
        if (s.getOriginFeats().contains(OriginFeat.SAVAGE_ATTACKER) && h.onceATurn("savage_attacker")) bonus += h.roll("savage_attacker", 1, 6);
        if (s.getOriginFeats().contains(OriginFeat.ALERT) && v.getHealth() >= v.getMaxHealth()) bonus += Tuning.scale("alert", s.getProficiencyBonus() + level / 2);
        Perk.WeaponHit seen = new Perk.WeaponHit(h.attacker, s, v, h.melee(), h.crit, h.now);
        for (Perk p : b.perks()) if (p.works(h.attacker, s)) bonus += p.onWeaponHit(seen);
        bonus += Scripts.fireHit(h.attacker, s, v, h.melee(), h.crit, h.held, h.notes);
        return bonus;
    }

    private static float giantGift(Hit h) {
        List<String> gift = h.build().picks("species.giant");
        if (gift.isEmpty() || !h.sheet.isOn("giant_gift") || !h.onceATurn("giant_gift")) return 0;
        switch (gift.get(0)) {
            case "FIRE" -> {
                if (!h.sheet.spend(Pool.GIANT_GIFT, 1)) return 0;
                h.victim.setSecondsOnFire(3);
                h.notes.add("Fire's Burn");
                return h.roll("giant_gift", 1, 10);
            }
            case "FROST" -> {
                if (!h.sheet.spend(Pool.GIANT_GIFT, 1)) return 0;
                h.victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), h.attacker);
                h.notes.add("Frost's Chill");
                return h.roll(1, 6);
            }
            case "HILL" -> {
                if (Conditions.has(h.victim, Condition.PRONE) || !h.sheet.spend(Pool.GIANT_GIFT, 1)) return 0;
                Conditions.apply(h.victim, Condition.PRONE, 60, h.attacker);
                h.notes.add("Hill's Tumble");
            }
            default -> {}
        }
        return 0;
    }

    private static int sneakAttack(Hit h) {
        boolean suited = h.ranged || h.weapon.finesse();
        if (!suited || h.mode == RollMode.DISADVANTAGE || h.mode != RollMode.ADVANTAGE && !hasAllyBeside(h.attacker, h.victim) && !isDistracted(h.attacker, h.victim)) return 0;
        boolean whole = h.sheet.tryUse("sneak_attack", h.now, Turns.once());
        if (!whole && !TtrpgConfig.SNEAK_ATTACK_BETWEEN.get()) return 0;
        int level = h.build().level;
        int dice = Rules5e.sneakAttackDice(level);
        int dc = h.sheet.getFeatureDc(Ability.DEX);
        if (!whole) dice = (dice + 1) / 2;
        else if (h.sheet.isOn("cunning_strike")) for (String trick : h.build().picks("class.cunning")) dice -= cunningStrike(h, trick, dc, dice);
        if (whole && h.build().has("thiefs_reflexes") && h.victim.getHealth() >= h.victim.getMaxHealth()) dice *= 2;
        h.notes.add("Sneak Attack " + dice + "d6");
        return h.roll("sneak_attack", dice, 6);
    }

    /** Trades dice for trouble. Returns how many dice it cost; none when the target already has that trouble. */
    private static int cunningStrike(Hit h, String trick, int dc, int dice) {
        LivingEntity v = h.victim;
        int cost = trick.equals("KNOCK_OUT") ? 6 : trick.equals("OBSCURE") ? 3 : trick.equals("DAZE") ? 2 : 1;
        boolean pointless = switch (trick) {
            case "POISON" -> v.hasEffect(MobEffects.POISON) || !v.canBeAffected(new MobEffectInstance(MobEffects.POISON, 100));
            case "TRIP" -> Conditions.has(v, Condition.PRONE);
            case "DAZE" -> Conditions.has(v, Condition.BANED);
            case "KNOCK_OUT" -> Conditions.isHelpless(v) || Conditions.isUncontrollable(v);
            case "OBSCURE" -> Conditions.has(v, Condition.BLINDED);
            default -> false;
        };
        if (cost >= dice || pointless) return 0;
        if (trick.equals("WITHDRAW")) {
            h.sheet.start("withdraw", h.now, Turns.burst());
            return cost;
        }
        Ability save = trick.equals("TRIP") || trick.equals("OBSCURE") ? Ability.DEX : Ability.CON;
        if (Saves.resists(v, save, dc, false)) return cost;
        switch (trick) {
            case "POISON" -> v.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0), h.attacker);
            case "TRIP" -> Conditions.apply(v, Condition.PRONE, 60, h.attacker);
            case "DAZE" -> Conditions.apply(v, Condition.BANED, 80, h.attacker);
            case "KNOCK_OUT" -> h.attacker.server.tell(new TickTask(h.attacker.server.getTickCount() + 1, () -> Conditions.apply(v, Condition.ASLEEP, 200, h.attacker))); // after the damage, which would wake it
            default -> Conditions.apply(v, Condition.BLINDED, 80, h.attacker);
        }
        h.notes.add(trick.charAt(0) + trick.substring(1).toLowerCase(Locale.ROOT).replace('_', ' '));
        return cost;
    }

    /** It fights someone else, or has its back to you. */
    private static boolean isDistracted(ServerPlayer attacker, LivingEntity victim) {
        if (victim instanceof Mob mob && mob.getTarget() != null && mob.getTarget() != attacker) return true;
        Vec3 to = attacker.position().subtract(victim.position()).multiply(1, 0, 1).normalize();
        return Vec3.directionFromRotation(0, victim.getYHeadRot()).dot(to) < -0.3;
    }

    private static boolean hasAllyBeside(ServerPlayer attacker, LivingEntity victim) {
        return !victim.level().getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(2.5),
                e -> e != attacker && e != victim && e.isAlive() && !e.isSpectator() && (e instanceof Player || !Harm.canHarm(attacker, e))
        ).isEmpty();
    }

    /** What spells on the attacker add. */
    private static float spellBonus(Hit h) {
        CharacterSheet s = h.sheet;
        LivingEntity v = h.victim;
        float bonus = SpellEffects.smite(s, h.attacker, v, h.crit);
        if (bonus > 0) h.notes.add("Smite");
        if (h.has("bless") && h.onceATurn("blessed_hit")) bonus += h.roll(1, 4);
        if (h.has("divine_favor") && h.onceATurn("favored_hit")) bonus += h.roll(1, 4);
        if (h.has("enlarge") && h.melee()) bonus += h.roll(1, 4);
        if (h.has("shillelagh") && h.melee()) bonus += h.roll(1, 4);
        if (h.has("dispel_evil_and_good") && Passives.isUnholy(v)) bonus += h.roll(2, 8);
        if (h.has("conjure_minor_elementals") && h.melee() && h.sheet.tryUse("conjure_minor_elementals", h.now, Turns.action())) bonus += h.roll(2 + Math.max(0, s.buffPower("conjure_minor_elementals") - 4), 8);
        if (h.has("alter_self") && h.bare) bonus += h.roll(1, 6);
        if (h.has("magic_weapon")) bonus += (float) (s.buffPower("magic_weapon") * h.weight);
        if (h.has("flame_blade") && h.melee() && h.sheet.tryUse("flame_blade", h.now, Turns.action())) {
            bonus += h.roll(s.buffPower("flame_blade"), 6);
            Fx.burst(v.level(), v.getBoundingBox().getCenter(), 0.9, Look.FIRE);
        }
        if (h.has("bardic_inspiration")) {
            int die = s.buffPower("bardic_inspiration");
            s.endBuff("bardic_inspiration");
            bonus += h.roll(1, die);
            h.notes.add("Bardic Inspiration");
        }
        String mark = s.getConcentratingSpellId();
        int die = switch (mark) {
            case "dfwm_ttrpg:hex" -> 6;
            case "dfwm_ttrpg:hunters_mark" -> h.build().has("foe_slayer") ? 10 : 6;
            case "dfwm_ttrpg:bestow_curse" -> 8;
            default -> 0;
        };
        if (die > 0) {
            if (s.getMarkedTargetUuid() == null) { // the last one died, so the mark moves on
                s.setMarkedTarget(v.getUUID());
                Holds.mark(h.attacker, s, v);
                if (mark.equals("dfwm_ttrpg:hunters_mark")) SpellEffects.huntersLore(h.attacker, s, v);
            }
            if (v.getUUID().equals(s.getMarkedTargetUuid())) {
                int extra = (int) Math.round(h.roll(1, die) * Math.max(1, h.weight));
                bonus += extra;
                if (mark.equals("dfwm_ttrpg:hunters_mark") && h.build().has("superior_hunters_prey") && h.onceATurn("superior_prey")) splash(h, extra, "Superior Hunter's Prey");
            }
        }
        return bonus;
    }

    /** Hurts one more enemy beside the target. */
    private static boolean splash(Hit h, float damage, String name) {
        LivingEntity other = h.victim.level().getEntitiesOfClass(LivingEntity.class, h.victim.getBoundingBox().inflate(3), e -> e != h.victim && Harm.isFoe(h.attacker, e))
                .stream().min(Comparator.comparingDouble(h.victim::distanceToSqr)).orElse(null);
        if (other == null) return false;
        Harm.deal(h.attacker, other, damage, DamageType.SLASHING);
        h.notes.add(name);
        return true;
    }

    private static void applyMastery(Hit h, WeaponMastery mastery) {
        LivingEntity v = h.victim;
        switch (mastery) {
            case CLEAVE -> {
                if (h.onceATurn("cleave")) splash(h, DiceEngine.rollDice(1, 8, 0, RNG).total(), "Cleave");
            }
            case GRAZE -> {} // handled in the damage formula
            case NICK -> {
                h.sheet.start("nick", h.now, 60);
                PlayerAttributeSync.applyAll(h.attacker, h.sheet);
            }
            case PUSH -> SpellEffects.push(v, h.attacker.position(), 0.9, 0.25);
            case SAP -> v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), h.attacker);
            case SLOW -> v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1), h.attacker);
            case TOPPLE -> {
                if (Saves.resists(v, Ability.CON, 8 + h.sheet.getProficiencyBonus() + h.attackMod, false)) return;
                Conditions.apply(v, Condition.PRONE, 80, h.attacker);
                h.notes.add("Toppled");
            }
            case VEX -> {
                h.sheet.setVexTarget(v.getUUID());
                h.sheet.start("vex", h.now, Turns.effect());
            }
        }
    }
}
