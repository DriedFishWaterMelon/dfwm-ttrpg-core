package com.dfwm.ttrpg.script;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.spell.Cast;
import com.dfwm.ttrpg.spell.UtilitySpells;
import com.dfwm.ttrpg.systems.Concentration;
import com.dfwm.ttrpg.systems.Minions;
import com.dfwm.ttrpg.systems.Saves;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What scripts are given when something happens. They ask about it, and change how it goes. Described in docs/scripts.md. */
public final class Moments {
    private Moments() {}

    /** Something about one hero. */
    public static class Moment {
        private final Hero hero;

        Moment(Hero hero) {
            this.hero = hero;
        }

        public Hero getHero() {
            return hero;
        }
    }

    /** With another creature in it. */
    public static class Meeting extends Moment {
        private final LivingEntity target;
        private final boolean melee;

        Meeting(Hero hero, LivingEntity target, boolean melee) {
            super(hero);
            this.target = target;
            this.melee = melee;
        }

        /** The other creature: the one that is hit, or the one that hits. Can be null when a hero is hurt. */
        public LivingEntity getTarget() {
            return target;
        }

        public boolean isMelee() {
            return melee;
        }
    }

    /** Before the dice of a weapon hit fall. */
    public static final class Attack extends Meeting {
        public boolean easier;
        public boolean harder;
        public final Weapon weapon;

        Attack(Hero hero, LivingEntity target, boolean melee, Weapon weapon) {
            super(hero, target, melee);
            this.weapon = weapon;
        }

        public void advantage() {
            easier = true;
        }

        public void disadvantage() {
            harder = true;
        }
    }

    /** A d20 fell, and something may be added. */
    public static final class Roll extends Meeting {
        public final int die;
        /** What was missing before anything was added, or 0. */
        public final int missing;
        /** The skill or ability it is for, or "attack". */
        public final String about;
        private int added;

        Roll(Hero hero, LivingEntity target, boolean melee, int die, int missing, String about) {
            super(hero, target, melee);
            this.die = die;
            this.missing = Math.max(0, missing);
            this.about = about;
        }

        public void add(int bonus) {
            added += bonus;
        }

        public int getAdded() {
            return added;
        }

        public int getMissing() {
            return Math.max(0, missing - added);
        }
    }

    /** A full weapon hit that landed. */
    public static final class Hit extends Meeting {
        public final boolean critical;
        public final Weapon weapon;
        private float more;
        private final List<String> notes;

        Hit(Hero hero, LivingEntity target, boolean melee, boolean critical, Weapon weapon, List<String> notes) {
            super(hero, target, melee);
            this.weapon = weapon;
            this.critical = critical;
            this.notes = notes;
        }

        public void addDamage(double damage) {
            more += (float) damage;
        }

        public float getAdded() {
            return more;
        }

        /** Shown with the damage. */
        public void note(String text) {
            notes.add(text);
        }
    }

    /** A hero is hurt. */
    public static final class Hurt extends Meeting {
        /** Such as "fire", or empty for plain blows and everything without an element. */
        public final String element;
        private float damage;

        Hurt(Hero hero, LivingEntity attacker, boolean melee, float damage, String element) {
            super(hero, attacker, melee);
            this.damage = damage;
            this.element = element;
        }

        public float getDamage() {
            return damage;
        }

        public void setDamage(double left) {
            damage = (float) Math.max(0, left);
        }

        public void lessen(double amount) {
            setDamage(damage - amount);
        }
    }

    /** Any creature is hurt by another. */
    public static final class Blow {
        public final LivingEntity attacker;
        public final LivingEntity target;
        public final boolean melee;
        private float damage;

        Blow(LivingEntity attacker, LivingEntity target, boolean melee, float damage) {
            this.attacker = attacker;
            this.target = target;
            this.melee = melee;
            this.damage = damage;
        }

        public float getDamage() {
            return damage;
        }

        public void setDamage(double left) {
            damage = (float) Math.max(0, left);
        }

        public void lessen(double amount) {
            setDamage(damage - amount);
        }

        /** What disadvantage means for a monster in this world: weaker blows. */
        public void disadvantage() {
            damage *= 1 - TtrpgConfig.DISADVANTAGE_PERCENT.get() / 100f;
        }

        /** The other way around: stronger blows. */
        public void advantage() {
            damage *= 1 + TtrpgConfig.DISADVANTAGE_PERCENT.get() / 100f;
        }

        /** What this much Armor Class takes off. */
        public void armor(int points) {
            lessen(points * TtrpgConfig.DAMAGE_PER_ARMOR_CLASS.get());
        }
    }

    /** Any creature is healed. */
    public static final class Healing {
        public final LivingEntity target;
        public final float amount;
        private boolean stopped;

        Healing(LivingEntity target, float amount) {
            this.target = target;
            this.amount = amount;
        }

        public void stop() {
            stopped = true;
        }

        boolean isStopped() {
            return stopped;
        }
    }

    /** A spell was cast. */
    public static final class Casting extends Moment {
        public final String spell;
        public final int slot;

        Casting(Hero hero, String spell, int slot) {
            super(hero);
            this.spell = spell;
            this.slot = slot;
        }
    }

    /** A spell that a script knows how to do. */
    public static final class Spell extends Moment {
        private final Cast cast;
        public final String spell;
        public final int slot;
        /** How many levels the slot is above the spell's own. */
        public final int above;
        /** How hard it is to resist. */
        public final int dc;
        /** The bonus of the ability it is cast with. */
        public final int mod;
        /** How long it lasts. */
        public final double seconds;
        /** The creature aimed at or hit, or null. */
        public final LivingEntity target;
        /** The damage that creature took just now. */
        public final float dealt;
        /** The spot aimed at, or where the target or the caster is. */
        public final double x;
        public final double y;
        public final double z;
        String told = "";
        String refused;

        Spell(Hero hero, Cast cast, LivingEntity target, float dealt) {
            super(hero);
            this.cast = cast;
            this.spell = cast.spell().id();
            this.slot = cast.slot();
            this.above = cast.upcast();
            this.dc = cast.dc();
            this.mod = cast.mod();
            this.seconds = cast.duration() / 20.0;
            this.target = target;
            this.dealt = dealt;
            Vec3 spot = cast.at() != null ? cast.at() : (target != null ? target : cast.caster()).position();
            this.x = spot.x;
            this.y = spot.y;
            this.z = spot.z;
        }

        /** What the player reads. */
        public void say(String text) {
            told = text;
        }

        /** Calls it off before it costs anything. Only in beforeSpell. */
        public void refuse(String why) {
            refused = why;
            throw new Power.Refused(why);
        }

        /** Whether a creature shakes the spell off. */
        public boolean resists(LivingEntity e, String ability) {
            return Saves.resists(e, Ability.fromId(ability), dc, cast.bent("heightened_spell"));
        }

        /** Does something when the spell is over: when its time is up or the caster stops concentrating. */
        public void whenOver(Runnable run) {
            if (cast.spell().concentration()) Concentration.onEnd(cast.caster(), () -> Scripts.run("whenOver", run));
            else Scripts.after(seconds, run);
        }

        /** A creature that fights for the caster until the spell is over. @return null when there is no such creature */
        public Mob summon(String entity, double health, double damage) {
            Mob mob = Minions.summon(cast.caster(), new ResourceLocation(entity), cast.duration(), 0);
            if (mob == null) return null;
            if (mob.getAttribute(Attributes.MAX_HEALTH) != null) mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
            if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
            mob.setHealth(mob.getMaxHealth());
            if (cast.spell().concentration()) Concentration.onEnd(cast.caster(), Minions.releaseLater(mob));
            return mob;
        }

        /** Puts a block where there is none, if the player may build there. @return whether it did */
        public boolean place(double x, double y, double z, String block) {
            BlockPos pos = BlockPos.containing(x, y, z);
            return cast.caster().level().getBlockState(pos).canBeReplaced() && UtilitySpells.put(cast.caster(), pos, new ResourceLocation(block));
        }
    }

    /** A rest ended. */
    public static final class Rest extends Moment {
        /** Long, not short. */
        public final boolean isLong;

        Rest(Hero hero, boolean isLong) {
            super(hero);
            this.isLong = isLong;
        }
    }

    /** A button of the feature wheel was pressed. */
    public static final class Use extends Moment {
        String told = "";
        String refused;

        Use(Hero hero) {
            super(hero);
        }

        /** What the player reads when it worked. */
        public void say(String text) {
            told = text;
        }

        /** Calls it off. Nothing is spent, and the player reads why. */
        public void refuse(String why) {
            refused = why;
            throw new Power.Refused(why);
        }
    }
}
