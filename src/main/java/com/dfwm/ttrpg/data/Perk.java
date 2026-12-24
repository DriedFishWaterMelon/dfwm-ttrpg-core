package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellDef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * One thing a feature does. Files build these from the kinds in {@link Perks}; an addon with code can add kinds of its own
 * through {@link com.dfwm.ttrpg.TtrpgApi}. Override only what you need: everything here does nothing.
 */
public abstract class Perk {
    /** When it works. Only asked for what happens in play, not for what is written on the sheet. */
    private BiPredicate<Player, CharacterSheet> when = (p, s) -> true;

    final void onlyWhen(BiPredicate<Player, CharacterSheet> condition) {
        when = condition;
    }

    public final boolean works(Player p, CharacterSheet s) {
        return when.test(p, s);
    }

    // --- On the sheet ---

    public Set<DamageType> resistances() {
        return Set.of();
    }

    public Set<Skill> skills() {
        return Set.of();
    }

    /** Skills that go one step up: trained, or twice the bonus for those trained already. */
    public Set<Skill> expertise() {
        return Set.of();
    }

    public Set<Ability> saves() {
        return Set.of();
    }

    /** The heaviest armor it trains for. */
    public CharacterClass.Armor armor() {
        return CharacterClass.Armor.NONE;
    }

    public boolean shields() {
        return false;
    }

    /** More range for spells that reach further than an arm, in blocks. */
    public int spellRange() {
        return 0;
    }

    /** Whether damage breaks concentration less easily. */
    public boolean steady() {
        return false;
    }

    /** How many more weapon masteries. */
    public int masteries() {
        return 0;
    }

    public int speedFeet() {
        return 0;
    }

    public int hitPointsPerLevel() {
        return 0;
    }

    /** The lowest d20 roll that is a critical hit. */
    public int criticalFrom() {
        return 20;
    }

    /** Spells that are always ready, by the level that brings them. */
    public Map<Integer, List<String>> spells() {
        return Map.of();
    }

    /** Whether those spells can also be cast once per Long Rest without a slot. */
    public boolean spellsAreFree() {
        return false;
    }

    public List<Power> powers() {
        return List.of();
    }

    // --- In play, on the server ---

    /** Added to Armor Class. Also asked on the player's own computer, for the sheet. */
    public int armorClass(Player p, CharacterSheet s) {
        return 0;
    }

    /** Added to attack speed: 0.35 is 35% faster. */
    public double attackSpeed() {
        return 0;
    }

    /** A weapon hit that was not too weak to count. */
    public record WeaponHit(ServerPlayer attacker, CharacterSheet sheet, LivingEntity victim, boolean melee, boolean critical, long now) {}

    /** @return extra damage */
    public float onWeaponHit(WeaponHit hit) {
        return 0;
    }

    /** @return the damage that is left */
    public float onHurt(ServerPlayer p, CharacterSheet s, DamageSource source, float damage) {
        return damage;
    }

    /** @return extra damage for one creature the spell hits */
    public int onSpellDamage(ServerPlayer p, CharacterSheet s, SpellDef spell) {
        return 0;
    }

    public void onKill(ServerPlayer p, CharacterSheet s, LivingEntity victim) {}

    public void everySecond(ServerPlayer p, CharacterSheet s) {}
}
