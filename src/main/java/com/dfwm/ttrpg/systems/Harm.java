package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.rules.DamageType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** Who may be hurt, and hurting them with magic. */
public final class Harm {
    private Harm() {}

    /** Magic damage credited to the caster, so kills give XP, mobs fight back and PvP rules apply. */
    private static DamageSource source(Level level, LivingEntity caster, DamageType type) {
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(TtrpgMod.MOD_ID, type.getId()));
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), caster, caster);
    }

    static DamageSource failedDeathSaves(ServerPlayer p) {
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(TtrpgMod.MOD_ID, "death_saves"));
        return new DamageSource(p.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key));
    }

    public static boolean isMagic(DamageSource source) {
        return TtrpgMod.MOD_ID.equals(source.typeHolder().unwrapKey().map(k -> k.location().getNamespace()).orElse(""))
                || source.getMsgId().contains("agic");
    }

    public static void deal(LivingEntity caster, LivingEntity target, float amount, DamageType type) {
        if (amount <= 0) return;
        if (!(target instanceof Player)) amount *= MonsterStats.share(target, type);
        if (amount <= 0) return;
        amount *= TtrpgConfig.SPELL_DAMAGE.get().floatValue();
        target.invulnerableTime = 0; // magic lands even right after a sword blow, and the other way around
        target.hurt(source(target.level(), caster, type), amount);
        target.invulnerableTime = 0;
        if (target.fireImmune()) return;
        if (type == DamageType.FIRE) target.setSecondsOnFire(3);
    }

    /** Whether this kind of magic does nothing to a creature. */
    public static boolean isImmune(LivingEntity target, DamageType type) {
        return target instanceof Player ? type == DamageType.FIRE && target.fireImmune() : MonsterStats.share(target, type) == 0;
    }

    /** Anything the caster may damage: not themself, their pets, or armor stands. */
    public static boolean canHarm(ServerPlayer caster, LivingEntity e) {
        if (e == caster || e == caster.getVehicle() || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand) return false;
        if (e instanceof OwnableEntity pet && caster.getUUID().equals(pet.getOwnerUUID()) || Minions.isAllyOf(e, caster)) return false;
        if (e instanceof Player other) return caster.canHarmPlayer(other) && (!TtrpgConfig.PLAYERS_ARE_ALLIES.get() || areFighting(caster, other));
        return !TtrpgConfig.PLAYERS_ARE_ALLIES.get() || !isAnothersPet(caster, e);
    }

    /** A pet or summoned creature of a player the caster has no quarrel with. */
    private static boolean isAnothersPet(ServerPlayer caster, LivingEntity e) {
        UUID owner = Minions.ownerOf(e);
        if (owner == null || e instanceof Mob mob && mob.getTarget() == caster) return false;
        Player other = caster.level().getPlayerByUUID(owner);
        return other == null || !areFighting(caster, other);
    }

    private static boolean areFighting(ServerPlayer caster, Player other) {
        return caster.getLastHurtByMob() == other || caster.getLastHurtMob() == other && caster.tickCount - caster.getLastHurtMobTimestamp() < 200;
    }

    /** Creatures that lasting magic may pick on its own: monsters and whatever is hunting the caster. */
    public static boolean isFoe(ServerPlayer caster, LivingEntity e) {
        if (!canHarm(caster, e)) return false;
        if (e instanceof Mob mob && mob.getTarget() == caster) return true;
        if (Minions.belongsToSomeone(e)) return false;
        return e instanceof Enemy && !(e instanceof NeutralMob calm && !calm.isAngry());
    }

    /** Another player who is fighting the caster right now. Magic that goes along with the caster leaves everyone else alone. */
    public static boolean isRival(ServerPlayer caster, Player other) {
        return canHarm(caster, other) && areFighting(caster, other);
    }

    /** Pets, villagers and golems that have no quarrel with the caster. */
    public static boolean isBystander(ServerPlayer caster, LivingEntity e) {
        if (e instanceof Mob mob && mob.getTarget() == caster) return false;
        return !(e instanceof Player) && (Minions.belongsToSomeone(e) || e instanceof AbstractVillager || e instanceof IronGolem);
    }

    /** Undead and fiends. Minecraft has no fiends, so monsters that fire can't hurt count as them. */
    public static boolean isUnholy(LivingEntity e) {
        return e.getMobType() == MobType.UNDEAD || e instanceof Enemy && e.fireImmune();
    }

    /** Whether a spell that spares allies should leave this creature alone. */
    public static boolean isFriendly(LivingEntity e) {
        return e instanceof Player || Minions.belongsToSomeone(e);
    }
}
