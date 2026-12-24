package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Creatures that fight for a player: summoned ones that vanish later, and enchanted ones that come to their senses. Also Polymorph. */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Minions {
    private static final String OWNER = "dfwm_ttrpg_owner";
    private static final String UNTIL = "dfwm_ttrpg_until";
    private static final String SUMMONED = "dfwm_ttrpg_summoned";
    private static final String TRUE_FORM = "dfwm_ttrpg_true_form";
    private static final double SIGHT = 16.0;

    private Minions() {}

    /** @param power raises its health and damage; 0 for none */
    public static Mob summon(ServerPlayer owner, EntityType<? extends Mob> type, int ticks, int power) {
        ServerLevel level = owner.serverLevel();
        Mob mob = type.create(level);
        if (mob == null) return null;
        Vec3 at = owner.position().add(owner.getLookAngle().multiply(1, 0, 1).normalize().scale(2)).add(level.random.nextDouble() - 0.5, 0, level.random.nextDouble() - 0.5);
        if (!level.noCollision(mob, mob.getType().getAABB(at.x, at.y, at.z))) at = owner.position();
        mob.moveTo(at.x, at.y, at.z, owner.getYRot(), 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        CompoundTag data = mob.getPersistentData();
        data.putBoolean(SUMMONED, true);
        control(mob, owner, ticks);
        mob.setPersistenceRequired();
        if (mob instanceof TamableAnimal pet) pet.tame(owner);
        if (mob instanceof IronGolem golem) golem.setPlayerCreated(true);
        if (mob instanceof AbstractHorse horse) {
            horse.tameWithName(owner);
            horse.equipSaddle(null);
        }
        if (type == EntityType.SKELETON) mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET)); // or the sun burns it
        raise(mob, Attributes.MAX_HEALTH, power * 5.0);
        raise(mob, Attributes.ATTACK_DAMAGE, power);
        mob.setHealth(mob.getMaxHealth());
        level.addFreshEntity(mob);
        Fx.on(mob, Look.ARCANE);
        return mob;
    }

    /** Sends away what this player called before with the same spell. */
    public static void replace(ServerPlayer owner, EntityType<?> type) {
        for (Entity e : List.copyOf(owner.serverLevel().getEntities(type, e -> isSummoned((LivingEntity) e) && e.getPersistentData().hasUUID(OWNER) && owner.getUUID().equals(e.getPersistentData().getUUID(OWNER))))) release((Mob) e);
    }

    /** Any creature by name, from any mod. Null when nobody knows it or it isn't a mob. */
    public static Mob summon(ServerPlayer owner, ResourceLocation name, int ticks, int power) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.containsKey(name) ? ForgeRegistries.ENTITY_TYPES.getValue(name) : null;
        if (type == null || !(type.create(owner.serverLevel()) instanceof Mob)) return null;
        @SuppressWarnings("unchecked") EntityType<? extends Mob> mob = (EntityType<? extends Mob>) type;
        return summon(owner, mob, ticks, power);
    }

    private static void raise(Mob mob, Attribute attribute, double by) {
        var a = mob.getAttribute(attribute);
        if (a != null) a.setBaseValue(a.getBaseValue() + by);
    }

    /** Makes an existing creature fight for the player for a while. */
    public static void control(Mob mob, ServerPlayer owner, int ticks) {
        mob.getPersistentData().putUUID(OWNER, owner.getUUID());
        mob.getPersistentData().putLong(UNTIL, mob.level().getGameTime() + ticks);
        mob.setTarget(null);
    }

    public static boolean isSummoned(Entity e) {
        return e.getPersistentData().getBoolean(SUMMONED);
    }

    public static boolean isAllyOf(Entity e, Player player) {
        return e.getPersistentData().hasUUID(OWNER) && e.getPersistentData().getUUID(OWNER).equals(player.getUUID());
    }

    /** Sends a summoned creature away, or gives an enchanted one its will back. */
    public static void release(Mob mob) {
        if (isSummoned(mob)) {
            if (mob.isAlive()) Fx.burst(mob.level(), mob.getBoundingBox().getCenter(), 1, Look.ARCANE);
            mob.discard();
            return;
        }
        mob.getPersistentData().remove(OWNER);
        mob.getPersistentData().remove(UNTIL);
        mob.setTarget(null);
    }

    /** The creature under this ID, in whatever world it is now. Null when it is gone. */
    public static Mob find(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) if (level.getEntity(id) instanceof Mob mob && mob.isAlive()) return mob;
        return null;
    }

    /** Lets a creature go later. Going through a portal makes a new one, so it is looked up then. */
    public static Runnable releaseLater(Mob mob) {
        MinecraftServer server = mob.getServer();
        UUID id = mob.getUUID();
        return () -> {
            Mob now = find(server, id);
            if (now != null) release(now);
        };
    }

    /** Summoned creatures nearby come along through portals and with teleporting magic. */
    @SubscribeEvent
    public static void onChangeWorld(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        ServerLevel from = p.server.getLevel(event.getFrom());
        if (from == null) return;
        List<Mob> own = new ArrayList<>();
        for (Entity e : from.getAllEntities()) if (e instanceof Mob mob && mob.isAlive() && isSummoned(mob) && isAllyOf(mob, p)) own.add(mob);
        for (Mob mob : own) {
            mob.ejectPassengers();
            mob.changeDimension(p.serverLevel(), new ITeleporter() {
                @Override
                public PortalInfo getPortalInfo(Entity e, ServerLevel to, Function<ServerLevel, PortalInfo> vanilla) {
                    return new PortalInfo(p.position(), Vec3.ZERO, p.getYRot(), 0);
                }

                @Override
                public Entity placeEntity(Entity e, ServerLevel here, ServerLevel to, float yaw, Function<Boolean, Entity> place) {
                    return place.apply(false); // no portal is built
                }
            });
        }
    }

    // --- Polymorph ---

    public static Mob polymorph(Mob victim, int ticks) {
        ServerLevel level = (ServerLevel) victim.level();
        Sheep sheep = EntityType.SHEEP.create(level);
        CompoundTag self = new CompoundTag();
        if (sheep == null || !victim.save(self)) return null; // save() also refuses riders and creatures that can't be stored
        sheep.moveTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0);
        sheep.getPersistentData().put(TRUE_FORM, self);
        sheep.getPersistentData().putLong(UNTIL, level.getGameTime() + ticks);
        victim.discard();
        level.addFreshEntity(sheep);
        return sheep;
    }

    /** Forgets what the sheep once was. */
    public static void makePermanent(Mob sheep) {
        sheep.getPersistentData().remove(TRUE_FORM);
        sheep.getPersistentData().remove(UNTIL);
    }

    public static void unpolymorph(Mob sheep) {
        CompoundTag self = sheep.getPersistentData().getCompound(TRUE_FORM);
        if (self.isEmpty() || sheep.isRemoved()) return;
        sheep.getPersistentData().remove(TRUE_FORM);
        Entity back = EntityType.loadEntityRecursive(self, sheep.level(), e -> {
            e.moveTo(sheep.getX(), sheep.getY(), sheep.getZ(), sheep.getYRot(), 0);
            return e;
        });
        sheep.discard();
        if (back == null) return;
        ((ServerLevel) back.level()).tryAddFreshEntityWithPassengers(back);
        Fx.burst(back.level(), back.getBoundingBox().getCenter(), 1.5, Look.NATURE);
    }

    // --- Behaviour ---

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.tickCount % 10 != 0 || !(mob.level() instanceof ServerLevel level)) return;
        CompoundTag data = mob.getPersistentData();
        if (!data.contains(UNTIL)) return;
        boolean over = level.getGameTime() >= data.getLong(UNTIL);
        if (data.contains(TRUE_FORM)) {
            if (over) unpolymorph(mob);
            return;
        }
        Player owner = data.hasUUID(OWNER) ? level.getPlayerByUUID(data.getUUID(OWNER)) : null;
        if (over || owner == null || !owner.isAlive()) {
            release(mob);
            return;
        }
        if (mob instanceof AbstractHorse || !(owner instanceof ServerPlayer player)) return;
        if (mob.distanceToSqr(owner) > 30 * 30) mob.teleportTo(owner.getX(), owner.getY(), owner.getZ());
        LivingEntity target = mob.getTarget();
        if (target != null && target.isAlive() && target.distanceToSqr(owner) < 4 * SIGHT * SIGHT) return;
        LivingEntity next = foeNear(mob, player);
        mob.setTarget(next);
        if (next == null && mob.distanceToSqr(owner) > 36) mob.getNavigation().moveTo(owner, 1.2);
    }

    private static LivingEntity foeNear(Mob mob, ServerPlayer owner) {
        LivingEntity attacked = owner.getLastHurtMob();
        if (attacked != null && attacked != mob && attacked.isAlive() && Harm.canHarm(owner, attacked) && attacked.distanceToSqr(mob) < SIGHT * SIGHT) return attacked;
        return mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(SIGHT, 6, SIGHT), e -> e != mob && Harm.isFoe(owner, e) && mob.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
    }

    /** A minion never turns on its owner or on another minion of the same owner. */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        CompoundTag data = event.getEntity().getPersistentData();
        LivingEntity target = event.getNewTarget();
        if (target == null || !data.hasUUID(OWNER)) return;
        UUID owner = data.getUUID(OWNER);
        if (peaceful(target) && event.getEntity().level().getPlayerByUUID(owner) instanceof ServerPlayer p && !isFighting(p, target)) event.setCanceled(true);
        CompoundTag other = target.getPersistentData();
        if (target.getUUID().equals(owner) || other.hasUUID(OWNER) && other.getUUID(OWNER).equals(owner)) event.setCanceled(true);
    }

    /** Whom a summoned monster would attack by nature, but its owner has no quarrel with. */
    private static boolean peaceful(LivingEntity e) {
        return e instanceof Player || e instanceof AbstractVillager || e instanceof IronGolem || belongsToSomeone(e);
    }

    private static boolean isFighting(ServerPlayer owner, LivingEntity e) {
        if (e instanceof Player other) return Harm.isRival(owner, other);
        return owner.getLastHurtMob() == e || owner.getLastHurtByMob() == e || e instanceof Mob mob && mob.getTarget() == owner;
    }

    /** Sneaking and an empty hand send your own summoned creature away. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isShiftKeyDown() || !p.getMainHandItem().isEmpty() || !(event.getTarget() instanceof Mob mob)) return;
        if (!isSummoned(mob) || !isAllyOf(mob, p)) return;
        release(mob);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** Pets, and creatures any player's magic controls. */
    static boolean belongsToSomeone(LivingEntity e) {
        return ownerOf(e) != null;
    }

    static UUID ownerOf(LivingEntity e) {
        if (e.getPersistentData().hasUUID(OWNER)) return e.getPersistentData().getUUID(OWNER);
        return e instanceof OwnableEntity pet ? pet.getOwnerUUID() : null;
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide() && mob.getPersistentData().contains(TRUE_FORM)) {
            event.setCanceled(true); // killing the sheep only breaks the spell
            mob.setHealth(1);
            unpolymorph(mob);
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (isSummoned(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExperience(LivingExperienceDropEvent event) {
        if (isSummoned(event.getEntity())) event.setCanceled(true);
    }

    /** Summoned creatures don't outlive the visit: one that comes back from disk is let go. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide() && isSummoned(event.getEntity())) event.setCanceled(true);
    }
}
