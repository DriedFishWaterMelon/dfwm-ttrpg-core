package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.fx.Hold;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Condition;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Makes the 5E conditions real: held creatures stop, frightened ones run, charmed ones don't fight. */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Conditions {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, TtrpgMod.MOD_ID);
    private static final String FROZEN = "dfwm_ttrpg_frozen";
    private static final Map<Condition, RegistryObject<MobEffect>> BY_CONDITION = new EnumMap<>(Condition.class);

    static {
        for (Condition c : Condition.values()) BY_CONDITION.put(c, EFFECTS.register(c.name().toLowerCase(Locale.ROOT), () -> new Effect(c)));
    }

    private Conditions() {}

    private static final class Effect extends MobEffect {
        Effect(Condition c) {
            super(MobEffectCategory.HARMFUL, c == Condition.REVEALED ? 0xFFF0A8 : 0x7B6BB0);
            double speed = switch (c) {
                case HELD, ASLEEP, BANISHED, RESTRAINED -> -1.0;
                case PRONE -> -0.8;
                default -> 0.0;
            };
            if (speed != 0) addAttributeModifier(Attributes.MOVEMENT_SPEED, "9d55e002-4a3b-4c2d-8e1f-0000000000" + (10 + c.ordinal()), speed, AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
    }

    // --- Giving and asking ---

    public static boolean isUncontrollable(LivingEntity e) {
        return MonsterStats.uncontrollable(e).value();
    }

    /** Whether this would stop a creature from fighting. */
    public static boolean isControl(Condition c) {
        return c.isHelpless() || c == Condition.CHARMED || c == Condition.FRIGHTENED;
    }

    /** How many ticks it still lasts. */
    static int left(LivingEntity e, Condition c) {
        MobEffectInstance i = e.getEffect(BY_CONDITION.get(c).get());
        return i == null ? 0 : i.isInfiniteDuration() ? 72_000 : i.getDuration();
    }

    public static boolean apply(LivingEntity target, Condition c, int ticks, Entity source) {
        return apply(target, c, ticks, source, Hold.of(c).look);
    }

    /** Returns whether it took hold. Bosses shrug off everything that would stop them from fighting. */
    public static boolean apply(LivingEntity target, Condition c, int ticks, Entity source, Look look) {
        boolean control = isControl(c);
        if (control && isUncontrollable(target)) return false;
        if (target instanceof ServerPlayer p && isHardened(p, c)) ticks /= 2;
        target.addEffect(new MobEffectInstance(BY_CONDITION.get(c).get(), ticks, 0, false, false, true), source);
        if (c == Condition.REVEALED) target.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false), source);
        if (c == Condition.BANISHED) target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, ticks, 0, false, false), source);
        if (target instanceof Mob mob) {
            if (control || c == Condition.BLINDED) mob.setTarget(null);
            if (c.isHelpless()) freeze(mob);
            if (c == Condition.FRIGHTENED && source != null) runFrom(mob, source.position());
        }
        if (!has(target, c)) return false;
        Holds.begin(target, Hold.of(c), look, left(target, c));
        return true;
    }

    /** Brave halflings and elves with fey blood shake these off sooner. */
    private static boolean isHardened(ServerPlayer p, Condition c) {
        String trait = c == Condition.FRIGHTENED ? "brave" : c == Condition.CHARMED ? "fey_ancestry" : "";
        return PlayerSheetCapability.get(p).filter(s -> s.isCreated() && s.getSpecies().has(trait)).isPresent();
    }

    public static boolean has(LivingEntity e, Condition c) {
        return e.hasEffect(BY_CONDITION.get(c).get());
    }

    public static void end(LivingEntity e, Condition c) {
        e.removeEffect(BY_CONDITION.get(c).get());
        if (c == Condition.REVEALED) e.removeEffect(MobEffects.GLOWING);
        if (c == Condition.BANISHED) e.removeEffect(MobEffects.INVISIBILITY);
        if (e instanceof Mob mob) thawIfFree(mob);
    }

    public static void endAll(LivingEntity e) {
        for (Condition c : Condition.values()) if (has(e, c)) end(e, c);
    }

    public static boolean isHelpless(LivingEntity e) {
        return has(e, Condition.HELD) || has(e, Condition.ASLEEP) || has(e, Condition.BANISHED);
    }

    /** Whether hits on this creature have advantage. */
    public static boolean isExposed(LivingEntity e) {
        return isHelpless(e) || has(e, Condition.PRONE) || has(e, Condition.REVEALED) || has(e, Condition.RESTRAINED) || has(e, Condition.BLINDED);
    }

    private static boolean wontFight(LivingEntity e) {
        return isHelpless(e) || has(e, Condition.CHARMED) || has(e, Condition.FRIGHTENED);
    }

    // --- Holding mobs still ---

    private static void freeze(Mob mob) {
        CompoundTag data = mob.getPersistentData();
        if (mob.isNoAi() || data.getBoolean(FROZEN)) return;
        data.putBoolean(FROZEN, true); // saved with the mob, so it thaws even after a restart
        mob.getNavigation().stop();
        if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
        mob.setNoAi(true);
    }

    private static void thawIfFree(Mob mob) {
        if (!mob.getPersistentData().getBoolean(FROZEN) || isHelpless(mob)) return;
        mob.getPersistentData().remove(FROZEN);
        mob.setNoAi(false);
    }

    private static void runFrom(Mob mob, Vec3 from) {
        if (!(mob instanceof PathfinderMob walker)) return;
        Vec3 to = DefaultRandomPos.getPosAway(walker, 16, 7, from);
        if (to != null) walker.getNavigation().moveTo(to.x, to.y, to.z, 1.5);
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide() || mob.tickCount % 5 != 0) return;
        thawIfFree(mob);
        if (mob.getActiveEffects().isEmpty() || mob.tickCount % 10 != 0 || !has(mob, Condition.FRIGHTENED)) return;
        mob.setTarget(null);
        var nearest = mob.level().getNearestPlayer(mob, 20);
        if (nearest != null && mob.getNavigation().isDone()) runFrom(mob, nearest.position());
    }

    // --- Rules ---

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        LivingEntity target = event.getNewTarget();
        if (target == null) return;
        if (wontFight(mob) || has(target, Condition.BANISHED) || has(mob, Condition.BLINDED) && mob.distanceToSqr(target) > 9) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getSource().getEntity() instanceof Mob attacker && event.getSource().getDirectEntity() == attacker && wontFight(attacker)) event.setCanceled(true);
        if (has(event.getEntity(), Condition.BANISHED) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerSwing(AttackEntityEvent event) {
        if (isHelpless(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker.level().isClientSide()) return;
        float scale = 1.0f;
        if (has(attacker, Condition.BANED)) scale *= 0.7f;
        if (has(attacker, Condition.BLINDED)) scale *= 0.6f;
        if (scale != 1.0f) event.setAmount(event.getAmount() * scale);
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide() || event.getAmount() <= 0) return;
        if (has(e, Condition.ASLEEP)) end(e, Condition.ASLEEP);
        if (has(e, Condition.CHARMED)) end(e, Condition.CHARMED);
    }
}
