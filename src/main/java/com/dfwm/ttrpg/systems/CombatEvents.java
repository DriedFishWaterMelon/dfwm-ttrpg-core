package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Where Minecraft tells us about hits, healing and deaths. WeaponHits, Defenses and Downed do the work. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class CombatEvents {
    private CombatEvents() {}

    /** Attacking faster also means drawing a bow and loading a crossbow faster. Runs on both sides, or the bow would look wrong. */
    @SubscribeEvent
    public static void onDraw(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof Player p) || !(event.getItem().getItem() instanceof ProjectileWeaponItem)) return;
        double haste = PlayerAttributeSync.haste(p);
        int ticks = event.getItem().getUseDuration() - event.getDuration();
        int skip = (int) (Math.floor(haste * (ticks + 1)) - Math.floor(haste * ticks));
        if (haste > 0 && skip > 0 && event.getDuration() > skip) event.setDuration(event.getDuration() - skip);
    }

    /** Fires before the swing timer resets, so this is the only place the real swing strength is visible. */
    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer attacker)) return;
        PlayerSheetCapability.get(attacker).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
            if (sheet.isDowned() || sheet.hasBuff("gaseous_form", attacker.level().getGameTime())) {
                event.setCanceled(true);
                return;
            }
            float strength = attacker.getAttackStrengthScale(0.5f);
            long now = attacker.level().getGameTime();
            sheet.beginSwing(event.getTarget().getId(), now, strength);
            // Vanilla ignores hits within half a second of the last one, which would waste every faster attack
            boolean fast = !WeaponProfile.isBare(attacker.getMainHandItem());
            if (fast && strength >= WeaponHits.FULL_SWING) event.getTarget().invulnerableTime = 0;
        });
    }

    /** An arrow keeps the traits of the bow that shot it, whatever is in the hand when it lands. */
    @SubscribeEvent
    public static void onShot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof Projectile shot) || !(shot.getOwner() instanceof ServerPlayer p)) return;
        boolean offhand = !(p.getMainHandItem().getItem() instanceof ProjectileWeaponItem) && p.getOffhandItem().getItem() instanceof ProjectileWeaponItem;
        WeaponHits.SHOT_WITH.put(shot, (offhand ? p.getOffhandItem() : p.getMainHandItem()).copy());
    }

    /** Before armor, knockback and the red flash: some magic makes a hit not happen. */
    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isInvulnerableTo(event.getSource()) || p.invulnerableTime > 10) return;
        PlayerSheetCapability.get(p).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet -> {
            if (Defenses.isIgnored(p, sheet, event.getSource(), p.level().getGameTime())) event.setCanceled(true);
        });
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) return;
        long now = victim.level().getGameTime();
        if (event.getSource().getEntity() instanceof LivingEntity other && other != victim) {
            if (other instanceof ServerPlayer p) Fights.goOn(p);
            if (victim instanceof ServerPlayer p) Fights.goOn(p);
        }

        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            PlayerSheetCapability.get(attacker)
                    .filter(sheet -> sheet.isCreated() && !sheet.isDowned())
                    .ifPresent(sheet -> WeaponHits.apply(event, attacker, sheet, now));
        }
        if (victim instanceof ServerPlayer defender) {
            PlayerSheetCapability.get(defender).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
                if (sheet.isDowned()) {
                    Downed.hurt(event, defender, sheet);
                } else {
                    Defenses.apply(event, defender, sheet, now);
                }
            });
        }
        if (!event.isCanceled() && event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim) {
            float left = Scripts.fireBlow(attacker, victim, event.getSource().getDirectEntity() == attacker && !Harm.isMagic(event.getSource()), event.getAmount());
            event.setAmount(left);
            if (left <= 0) event.setCanceled(true);
        }
    }

    /** A blow that a shield stops is a miss. */
    @SubscribeEvent
    public static void onShield(ShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getDamageSource().getEntity() instanceof LivingEntity attacker) || attacker == p) return;
        PlayerSheetCapability.get(p).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet ->
                Scripts.fireMeeting("dodge", p, sheet, attacker, event.getDamageSource().getDirectEntity() == attacker));
    }

    /** Food heals only as far as the rules allow, and never ends the downed state; real healing does. */
    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        if (!event.getEntity().level().isClientSide() && Scripts.fireHealing(event.getEntity(), event.getAmount())) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        PlayerSheetCapability.get(sp).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
            if (Fights.isFromFood()) {
                if (sheet.isDowned()) event.setCanceled(true);
                else Fights.healByFood(event, sp);
                return;
            }
            if (!sheet.isDowned()) return;
            if (Fights.isByItself(event.getAmount())) event.setCanceled(true);
            else Downed.getUp(sp, sheet, 0, "Healed while downed. Back in the fight!");
        });
    }

    /** Mobs don't notice players who can't be seen, or whom magic protects. */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getNewTarget() instanceof ServerPlayer p)) return;
        PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
            long now = p.level().getGameTime();
            double distance = event.getEntity().distanceTo(p);
            boolean friend = sheet.hasBuff("speak_with_animals", now) && event.getEntity() instanceof Animal && event.getEntity().getLastHurtByMob() != p;
            boolean safe = friend || sheet.hasBuff("sanctuary", now) || sheet.hasBuff("etherealness", now)
                    || Buffs.isUnseen(sheet, now) && distance > 2.5
                    || sheet.hasBuff("pass_without_trace", now) && distance > 6 && event.getEntity().getLastHurtByMob() != p
                    || QuietSteps.isWearing(p) && !p.isSprinting() && distance > QuietSteps.NOTICED_WITHIN && event.getEntity().getLastHurtByMob() != p;
            if (safe) event.setCanceled(true);
        });
    }

    private static void darkBlessing(ServerPlayer p, CharacterSheet sheet) {
        if (sheet.build().has("dark_ones_blessing")) TempHp.give(p, Math.max(1, sheet.getAbilityMod(Ability.CHA) + sheet.getLevel()));
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) return;
        if (event.getSource().getEntity() instanceof ServerPlayer killer && killer != event.getEntity()) {
            PlayerSheetCapability.get(killer).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
                darkBlessing(killer, sheet);
                for (Perk p : sheet.build().perks()) if (p.works(killer, sheet)) p.onKill(killer, sheet, event.getEntity());
                Scripts.fireMeeting("kill", killer, sheet, event.getEntity(), event.getSource().getDirectEntity() == killer);
            });
            for (ServerPlayer near : killer.serverLevel().getEntitiesOfClass(ServerPlayer.class, event.getEntity().getBoundingBox().inflate(3), w -> w != killer && w != event.getEntity() && w.isAlive())) {
                PlayerSheetCapability.get(near).filter(CharacterSheet::isCreated).ifPresent(sheet -> darkBlessing(near, sheet));
            }
        }
        // However it died, a mark on it moves on
        for (ServerPlayer p : event.getEntity().level().getServer().getPlayerList().getPlayers()) {
            PlayerSheetCapability.get(p).filter(s -> event.getEntity().getUUID().equals(s.getMarkedTargetUuid())).ifPresent(s -> s.setMarkedTarget(null));
        }
        if (event.getEntity() instanceof ServerPlayer sp) {
            // /kill and the void are final; so is dying while already downed.
            if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                PlayerSheetCapability.get(sp).ifPresent(sheet -> Concentration.end(sp, sheet));
                return;
            }
            PlayerSheetCapability.get(sp).filter(sheet -> sheet.isCreated() && !sheet.isDowned()).ifPresent(sheet -> {
                float saved = Defenses.cheatDeath(sp, sheet, sp.level().getGameTime());
                if (saved <= 0 && !TtrpgConfig.ENABLE_DEATH_SAVES.get()) {
                    Concentration.end(sp, sheet);
                    return;
                }
                event.setCanceled(true);
                if (saved > 0) {
                    sp.setHealth(Math.min(sp.getMaxHealth(), saved));
                    Fx.on(sp, Look.HOLY);
                    return;
                }
                Downed.fall(sp, sheet);
            });
        }
    }

    /** Last of all, because a knock-out by another mod is no death either. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onReallyDead(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) SpellEffects.rememberDeath(sp);
    }
}
