package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.systems.Harm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Random;
import java.util.Set;

/**
 * One spell being cast: who, with what slot, at what, and bent in which ways.
 *
 * @param bends  the metamagic and other one-time powers that apply, by icon name
 * @param target the creature aimed at, or null
 * @param at     the spot aimed at, or null
 */
public record Cast(ServerPlayer caster, CharacterSheet sheet, SpellDef spell, int slot, long now, Set<String> bends, LivingEntity target, Vec3 at) {
    private static final Random RNG = new Random();

    public int upcast() {
        return spell.isCantrip() ? 0 : Math.max(0, slot - spell.level());
    }

    public int mod() {
        return sheet.getAbilityMod(sheet.build().castingAbility(spell.id()));
    }

    public int dc() {
        if (bent("scroll")) return Rules5e.scrollDc(spell.level());
        return sheet.getSpellSaveDc(spell.id()) + (sheet.hasBuff("innate_sorcery", now) ? 1 : 0);
    }

    public boolean bent(String how) {
        return bends.contains(how);
    }

    public int duration() {
        int ticks = spell.durationTicks() == 120 ? Turns.effect() : spell.durationTicks(); // 6 seconds are one turn
        return ticks * (bent("extended_spell") ? 2 : 1);
    }

    int conditionTicks() {
        return spell.conditionTicks() * (bent("extended_spell") ? 2 : 1);
    }

    double range() {
        boolean spear = spell.shortId().equals("eldritch_blast") && sheet.build().has(Invocation.ELDRITCH_SPEAR);
        boolean potent = spell.isCantrip() && sheet.build().has("improved_elemental_fury") && sheet.build().chose("class.strikes", "POTENT");
        int more = spell.range() < 3 ? 0 : sheet.build().perks().stream().mapToInt(Perk::spellRange).sum();
        return (spell.range() + more) * (bent("distant_spell") ? 2 : 1) * (spear || potent ? 2 : 1);
    }

    /** What Transmuted Spell can change. */
    static final Set<DamageType> CHANGEABLE = Set.of(DamageType.ACID, DamageType.COLD, DamageType.FIRE, DamageType.LIGHTNING, DamageType.POISON, DamageType.THUNDER);

    /** The element that reaches this target. */
    DamageType type(LivingEntity t) {
        if (!bent("transmuted_spell") || !CHANGEABLE.contains(spell.type())) return spell.type();
        if (!Harm.isImmune(t, DamageType.FIRE)) return DamageType.FIRE;
        return spell.type() == DamageType.FIRE || spell.type() == DamageType.POISON ? DamageType.COLD : spell.type();
    }

    Look look() {
        return Fx.lookOf(sheet, Look.of(spell));
    }

    /** The slot's worth of dice plus everything the caster adds. */
    int damage() {
        int total = dice();
        if (bent("empowered_spell") || sheet.hasBuff("innate_sorcery", now)) total = Math.max(total, dice());
        if (bent("empowered_spell") && sheet.hasBuff("innate_sorcery", now)) total = Math.max(total, dice()); // both: one more try
        DamageType type = spell.type();
        if (sheet.build().has("empowered_evocation")) total += Math.max(0, mod());
        if (sheet.build().has("elemental_affinity") && sheet.build().chose("class.resistance", type.name())) total += Math.max(0, mod());
        if (spell.isCantrip() && sheet.build().chose("class.strikes", "POTENT")) total += Math.max(0, mod());
        for (Perk p : sheet.build().perks()) if (p.works(caster, sheet)) total += p.onSpellDamage(caster, sheet, spell);
        return total;
    }

    private int dice() {
        int count = spell.isCantrip() ? spell.dice() * Rules5e.cantripDiceCount(sheet.getLevel()) : spell.dice() + upcast() * spell.upDice();
        int flat = spell.flat() + (spell.addMod() ? mod() : 0);
        switch (spell.shortId()) {
            case "eldritch_blast" -> flat += sheet.build().has(Invocation.AGONIZING_BLAST) ? count * Math.max(0, mod()) : 0;
            case "magic_missile" -> flat += upcast();
            default -> {}
        }
        if (bent("overchannel")) return count * spell.sides() + flat;
        DiceEngine.DiceResult roll = sheet.dice().add(DiceEngine.rollDice(count, spell.sides(), flat, RNG));
        int total = roll.total();
        if (spell.shortId().equals("sorcerous_burst")) for (int r : roll.rolls()) if (r == 8) total += 1 + RNG.nextInt(8);
        return total;
    }

    int healing() {
        int count = spell.dice() + upcast() * spell.upDice();
        int flat = spell.flat() + (spell.addMod() ? mod() : 0);
        if (sheet.build().has("disciple_of_life")) flat += 2 + slot;
        boolean most = sheet.build().has("supreme_healing") || sheet.hasBuff("beacon_of_hope", now);
        int total = most ? count * spell.sides() + flat : sheet.dice().add(DiceEngine.rollDice(count, spell.sides(), flat, RNG)).total();
        return (int) Math.round(total * TtrpgConfig.HEALING.get());
    }

    public static int roll(int count, int sides) {
        return DiceEngine.rollDice(count, sides, 0, RNG).total();
    }
}
