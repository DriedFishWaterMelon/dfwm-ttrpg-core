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
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import com.dfwm.ttrpg.spell.SpellEffects;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.dfwm.ttrpg.systems.PowerEngine.MINUTE;
import static com.dfwm.ttrpg.systems.PowerEngine.foe;
import static com.dfwm.ttrpg.systems.PowerEngine.heal;
import static com.dfwm.ttrpg.systems.PowerEngine.ready;
import static com.dfwm.ttrpg.systems.PowerEngine.roll;

/** The powers of bards, druids, sorcerers, warlocks and wizards. */
final class MagicPowers {
    private MagicPowers() {}

    static void addTo(Map<String, PowerEngine.Deed> to) {
        to.put("ARCANE_RECOVERY", MagicPowers::recoverSlots);
        to.put("NATURAL_RECOVERY", MagicPowers::recoverSlots);
        to.put("MAGICAL_CUNNING", MagicPowers::recoverSlots);
        to.put("OVERCHANNEL", MagicPowers::bendNextSpell);
        to.put("CAREFUL_SPELL", MagicPowers::bendNextSpell);
        to.put("DISTANT_SPELL", MagicPowers::bendNextSpell);
        to.put("EMPOWERED_SPELL", MagicPowers::bendNextSpell);
        to.put("EXTENDED_SPELL", MagicPowers::bendNextSpell);
        to.put("HEIGHTENED_SPELL", MagicPowers::bendNextSpell);
        to.put("QUICKENED_SPELL", MagicPowers::bendNextSpell);
        to.put("SUBTLE_SPELL", MagicPowers::bendNextSpell);
        to.put("TRANSMUTED_SPELL", MagicPowers::bendNextSpell);
        to.put("TWINNED_SPELL", MagicPowers::bendNextSpell);
        to.put("BARDIC_INSPIRATION", MagicPowers::bardicInspiration);
        to.put("CUTTING_WORDS", MagicPowers::cuttingWords);
        to.put("WOLF_SHAPE", MagicPowers::changeShape);
        to.put("BEAR_SHAPE", MagicPowers::changeShape);
        to.put("HAWK_SHAPE", MagicPowers::changeShape);
        to.put("LANDS_AID", MagicPowers::landsAid);
        to.put("WILD_COMPANION", MagicPowers::wildCompanion);
        to.put("NATURES_SANCTUARY", MagicPowers::naturesSanctuary);
        to.put("INNATE_SORCERY", MagicPowers::innateSorcery);
        to.put("CREATE_SLOT_1", MagicPowers::createSlot);
        to.put("CREATE_SLOT_2", MagicPowers::createSlot);
        to.put("CREATE_SLOT_3", MagicPowers::createSlot);
        to.put("CREATE_SLOT_4", MagicPowers::createSlot);
        to.put("CREATE_SLOT_5", MagicPowers::createSlot);
        to.put("CREATE_POINTS", MagicPowers::createPoints);
        to.put("DRAGON_WINGS", MagicPowers::fly);
        to.put("DRACONIC_FLIGHT", MagicPowers::fly);
        to.put("HURL_THROUGH_HELL", MagicPowers::hurlThroughHell);
    }

    private static String recoverSlots(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        if (RestEngine.inCombat(p)) throw new Power.Refused("Not possible while an enemy is hunting you.");
        int slots;
        if (power == Power.MAGICAL_CUNNING) {
            int pact = 0;
            for (int n : s.getMaxSpellSlots()) pact = Math.max(pact, n);
            int slotLevel = CharacterClass.WARLOCK.maxSpellLevel(level);
            slots = s.recoverSlots((s.build().has("eldritch_master") ? pact : (pact + 1) / 2) * slotLevel);
        } else slots = s.recoverSlots((level + 1) / 2);
        if (slots == 0) throw new Power.Refused("Your spell slots are already full.");
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "cast_force");
        return slots + (slots == 1 ? " slot" : " slots") + " back";
    }

    private static String bendNextSpell(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        if (power.isMetamagic() && power != Power.EMPOWERED_SPELL) {
            long waiting = Power.values().stream().filter(o -> o.isMetamagic() && o != power && o != Power.EMPOWERED_SPELL && s.hasBuff(o.icon(), now)).count();
            if (waiting >= (s.build().has("sorcery_incarnate") && s.hasBuff("innate_sorcery", now) ? 2 : 1)) throw new Power.Refused("Your next spell can't be bent any further.");
        }
        if (power == Power.QUICKENED_SPELL && !s.hasBuff(id, now) && !s.tryUse(id, now, Turns.effect())) throw new Power.Refused("Quickened Spell is not ready yet.");
        ready(s, power, now, MINUTE);
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "surge");
        return "ready for your next spell";
    }

    private static String bardicInspiration(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        String id = power.icon();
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

    private static String cuttingWords(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        LivingEntity t = foe(p, 18);
        int dmg = roll(s, 1, PlayerRolls.inspirationDie(level)) + s.getAbilityMod(Ability.CHA);
        Harm.deal(p, t, dmg, DamageType.PSYCHIC);
        Conditions.apply(t, Condition.BANED, 120, p);
        Fx.burst(p.level(), t.getBoundingBox().getCenter(), 1, Look.PSYCHIC);
        Fx.sound(t, "hit_psychic");
        return dmg + " psychic";
    }

    private static String changeShape(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
        String id = power.icon();
        Buffs.SHAPES.forEach(s::endBuff);
        s.start(id, now, 5 * MINUTE);
        TempHp.give(p, level);
        Fx.burst(p.level(), p.getBoundingBox().getCenter(), 1.6, Look.NATURE);
        Fx.sound(p, power == Power.HAWK_SHAPE ? "cast_wind" : "roar");
        return "";
    }

    private static String landsAid(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int level = s.getLevel();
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

    private static String wildCompanion(ServerPlayer p, CharacterSheet s, Power power, long now) {
        return SpellCastingEngine.castFree(p, s, SpellRegistry.get("dfwm_ttrpg:find_familiar"), 1);
    }

    private static String naturesSanctuary(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        for (Player a : p.level().getEntitiesOfClass(Player.class, p.getBoundingBox().inflate(8))) PlayerSheetCapability.get(a).filter(CharacterSheet::isCreated).ifPresent(o -> {
            o.start(id, now, MINUTE);
            if (a != p && a instanceof ServerPlayer other) ModNetwork.syncToPlayer(other, o);
        });
        Fx.rise(p.level(), p.position(), 5, Look.NATURE, "vine", 14);
        Fx.sound(p, "cast_nature");
        return "";
    }

    private static String innateSorcery(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        if (s.hasBuff(id, now)) throw new Power.Refused("Innate Sorcery is already active.");
        s.start(id, now, MINUTE);
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "surge");
        return "";
    }

    private static String createSlot(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int l = power.name().charAt(power.name().length() - 1) - '0';
        if (s.getCurrentSpellSlots()[l - 1] >= s.getMaxSpellSlots()[l - 1]) throw new Power.Refused("None of your level " + l + " slots is spent.");
        s.getCurrentSpellSlots()[l - 1]++;
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "cast_force");
        return "you have " + s.getCurrentSpellSlots()[l - 1] + " again";
    }

    private static String createPoints(ServerPlayer p, CharacterSheet s, Power power, long now) {
        int slot = s.lowestSlot(1);
        int gone = s.max(Pool.SORCERY_POINTS) - s.left(Pool.SORCERY_POINTS);
        if (slot == 0) throw new Power.Refused("You have no spell slot left.");
        if (gone == 0) throw new Power.Refused("You have all your sorcery points.");
        s.consumeSpellSlot(slot);
        s.regain(Pool.SORCERY_POINTS, slot);
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "cast_force");
        return "+" + Math.min(slot, gone) + " for a level " + slot + " slot";
    }

    private static String fly(ServerPlayer p, CharacterSheet s, Power power, long now) {
        String id = power.icon();
        s.start(id, now, (power == Power.DRAGON_WINGS ? 60 : 10) * MINUTE);
        Fx.on(p, Look.WIND);
        Fx.sound(p, "roar");
        return "";
    }

    private static String hurlThroughHell(ServerPlayer p, CharacterSheet s, Power power, long now) {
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
}
