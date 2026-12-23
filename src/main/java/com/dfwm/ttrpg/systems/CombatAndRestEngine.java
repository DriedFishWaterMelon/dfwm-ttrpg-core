package com.dfwm.ttrpg.systems;

import net.minecraft.world.entity.projectile.Projectile;
import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.sheet.PlayerSheetProvider;
import com.dfwm.ttrpg.spell.Materials;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellEffects;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;
import java.util.Set;

/**
 * Forge event integration for the 5E engine:
 * - No roll-to-hit (real-time hits connect)
 * - Modpack-safe weapon base damage (or optional AUTO_DICE_AVG)
 * - d20 Critical Hit checks, Saving Throws, Concentration, Death Saves, Weapon Masteries, Rests & XP.
 */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class CombatAndRestEngine {
    private static final Random RNG = new Random();

    private CombatAndRestEngine() {}

    /** Attacking faster also means drawing a bow and loading a crossbow faster. Runs on both sides, or the bow would look wrong. */
    @SubscribeEvent
    public static void onDraw(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof Player p) || !(event.getItem().getItem() instanceof ProjectileWeaponItem)) return;
        double haste = PlayerAttributeSync.haste(p);
        int ticks = event.getItem().getUseDuration() - event.getDuration();
        int skip = (int) (Math.floor(haste * (ticks + 1)) - Math.floor(haste * ticks));
        if (haste > 0 && skip > 0 && event.getDuration() > skip) event.setDuration(event.getDuration() - skip);
    }

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(CharacterSheet.class);
    }

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            PlayerSheetProvider provider = new PlayerSheetProvider();
            event.addCapability(PlayerSheetProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        PlayerSheetCapability.get(event.getOriginal()).ifPresent(oldSheet ->
                PlayerSheetCapability.get(event.getEntity()).ifPresent(newSheet -> {
                    newSheet.copyFrom(oldSheet);
                    newSheet.clearDownedState();
                    if (event.isWasDeath()) newSheet.forgetBuffs();
                }));
        event.getOriginal().invalidateCaps();
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (sheet.isCreated()) {
                    sheet.endBuffsFrom(caster -> {
                        ServerPlayer other = sp.server.getPlayerList().getPlayer(caster);
                        return other == null || PlayerSheetCapability.get(other).filter(s -> !s.getConcentratingSpellId().isEmpty()).isEmpty();
                    });
                    PlayerAttributeSync.applyAll(sp, sheet);
                    Materials.giveFocus(sp, sheet);
                } else if (!sheet.missingContent().isEmpty()) {
                    ContentLoader.tellMissing(sp, sheet);
                } else {
                    sp.sendSystemMessage(Component.literal("Open your inventory and press the d20 button to create your character."));
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerShapes.forget(sp);
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (sheet.isCreated()) {
                    Concentration.end(sp, sheet); // also after leaving the End, which makes a new player too
                    PlayerAttributeSync.applyAll(sp, sheet);
                    if (!event.isEndConquered()) sp.setHealth(sp.getMaxHealth());
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
        }
    }

    /** Spells of these kinds belong to a place. What circles or follows the caster comes along. */
    private static final Set<SpellDef.Shape> STAYS_BEHIND = Set.of(SpellDef.Shape.ZONE, SpellDef.Shape.BURST, SpellDef.Shape.NOVA);

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (sheet.isCreated()) {
                    PlayerAttributeSync.applyAll(sp, sheet);
                    SpellDef spell = SpellRegistry.get(sheet.getConcentratingSpellId());
                    if (spell != null && STAYS_BEHIND.contains(spell.shape())) Concentration.lose(sp, sheet);
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        RestEngine.leaveBed(sp);
        if (!event.wakeImmediately() && !event.updateLevel()) { // the night has passed
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (!sheet.isCreated() || !TtrpgConfig.RESTS.get()) return;
                RestEngine.finishLongRest(sp, sheet);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        RestEngine.cancel(sp);
        RestEngine.leaveBed(sp);
        PlayerSheetCapability.get(sp).ifPresent(sheet -> Concentration.end(sp, sheet));
        Buffs.forget(sp);
        Defenses.forget(sp);
        Downed.forget(sp);
        Fights.forget(sp);
        Weariness.forget(sp);
        PlayerShapes.forget(sp);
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
                    hurtWhileDowned(event, defender, sheet);
                } else {
                    Defenses.apply(event, defender, sheet, now);
                }
            });
        }
    }

    /** 5E: damage at 0 HP is a failed death save, and damage of at least your HP maximum kills outright. */
    private static void hurtWhileDowned(LivingHurtEvent event, ServerPlayer player, CharacterSheet sheet) {
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        boolean massive = event.getAmount() >= player.getMaxHealth();
        long now = player.level().getGameTime();
        if (!massive && !Downed.mayFail(sheet, now)) {
            event.setCanceled(true);
            return;
        }
        sheet.setLastDeathFailure(now);
        sheet.setDeathFailures(massive ? 3 : sheet.getDeathFailures() + 1);
        if (sheet.getDeathFailures() >= 3) {
            event.setAmount(player.getHealth() + player.getAbsorptionAmount() + 1000.0f);
            return;
        }
        event.setCanceled(true);
        ModNetwork.sendDiceFeed(player, sheet, "Hit while downed! Failures " + sheet.getDeathFailures() + "/3");
        ModNetwork.syncToPlayer(player, sheet);
    }

    /** Food heals only as far as the rules allow, and never ends the downed state; real healing does. */
    @SubscribeEvent
    public static void onLivingHeal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        PlayerSheetCapability.get(sp).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
            if (Fights.isFromFood()) {
                if (sheet.isDowned()) event.setCanceled(true);
                else Fights.healByFood(event, sp);
                return;
            }
            if (!sheet.isDowned()) return;
            if (Fights.isByItself(event.getAmount())) event.setCanceled(true);
            else getUp(sp, sheet, 0, "Healed while downed. Back in the fight!");
        });
    }

    /** @param hp health to have at least, or 0 to leave it */
    public static void getUp(ServerPlayer sp, CharacterSheet sheet, float hp, String message) {
        sheet.clearDownedState();
        Downed.lie(sp, false);
        if (hp > 0) sp.setHealth(Math.max(sp.getHealth(), Math.min(sp.getMaxHealth(), hp)));
        sp.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        sp.removeEffect(MobEffects.BLINDNESS);
        sp.removeEffect(MobEffects.GLOWING);
        ModNetwork.sendDiceFeed(sp, sheet, message);
        ModNetwork.syncToPlayer(sp, sheet);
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
                    || sheet.hasBuff("pass_without_trace", now) && distance > 6 && event.getEntity().getLastHurtByMob() != p;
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
                SpellEffects.rememberDeath(sp);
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
                sp.setHealth(1.0f);
                sheet.enterDownedState();
                sheet.setLastDeathFailure(sp.level().getGameTime());
                Downed.lie(sp, true);
                Concentration.end(sp, sheet);
                sheet.endBuff("rage");
                Buffs.SHAPES.forEach(sheet::endBuff);
                Buffs.apply(sp, sheet);
                sp.clearFire();
                SpellEffects.loseTargets(sp);
                sp.displayClientMessage(Component.literal("You are DOWNED! Making death saving throws... " + (TtrpgConfig.HELP_UP_SECONDS.get() > 0 ? "A friend can hold use on you to help you up, and any" : "Any") + " healing works too: a potion, a golden apple or magic."), false);
                for (ServerPlayer near : sp.serverLevel().players()) {
                    if (near != sp && near.distanceToSqr(sp) < 64 * 64) near.displayClientMessage(Component.literal(sp.getGameProfile().getName() + " is down! " + (TtrpgConfig.HELP_UP_SECONDS.get() > 0 ? "Hold use on them to help them up, or heal them." : "Any healing gets them up.")).withStyle(ChatFormatting.RED), false);
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
            if (!event.isCanceled()) SpellEffects.rememberDeath(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer sp) || !sp.isAlive()) return;
        long now = sp.level().getGameTime();
        if (now % 20L != 0L) return;

        PlayerSheetCapability.get(sp).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
            if (!sheet.getConcentratingSpellId().isEmpty() && !CharacterSheet.isTimerActive(sheet.getConcentrationExpiryTick(), now, 144_000)) {
                Concentration.end(sp, sheet);
                ModNetwork.syncToPlayer(sp, sheet);
            }
            if (sheet.isDowned() && sp.getHealth() > 2) getUp(sp, sheet, 0, "Healed while downed. Back in the fight!"); // by a mod that sets health directly
            if (sheet.hasBuff("rage", now) && ArmorClass.worn(sp) == ArmorClass.Weight.HEAVY) {
                sheet.endBuff("rage");
                sp.displayClientMessage(Component.literal("Your rage ends: the armor is too heavy."), true);
            }
            if (RestEngine.inCombat(sp)) Fights.goOn(sp);
            Passives.tick(sp, sheet, now);
            Buffs.apply(sp, sheet); // also drops timed bonuses that ran out
            RestEngine.tick(sp, sheet);
            Weariness.tick(sp, sheet);
            if (sheet.isDowned()) {
                Downed.lie(sp, true);
                sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 6, true, false));
                sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, true, false));
                sp.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false)); // so friends find them
                if (now % 60L == 0L && (sheet.getDeathFailures() >= 3 || Downed.mayFail(sheet, now))) rollDeathSave(sp, sheet, now);
            }
        });
    }

    private static void rollDeathSave(ServerPlayer sp, CharacterSheet sheet, long now) {
        if (sheet.getDeathFailures() < 3) {
            sheet.dice().open();
            PlayerRolls.Save save = PlayerRolls.save(sheet, 0, 10, sheet.build().has("survivor") ? RollMode.ADVANTAGE : RollMode.NORMAL, now, RNG);
            int die = save.roll().chosenDie();
            if (save.roll().isNat20() || die >= 18 && sheet.build().has("survivor")) {
                getUp(sp, sheet, 4, "Death save: NATURAL 20! You are back on your feet.");
                return;
            }
            if (save.success()) {
                sheet.setDeathSuccesses(sheet.getDeathSuccesses() + 1);
            } else {
                sheet.setLastDeathFailure(now);
                sheet.setDeathFailures(sheet.getDeathFailures() + (save.roll().isNat1() ? 2 : 1));
            }
            ModNetwork.sendDiceFeed(sp, sheet, "Death save " + (save.success() ? "PASS" : "FAIL") + " (" + die + ")" + save.note()
                    + ": " + sheet.getDeathSuccesses() + " passed, " + sheet.getDeathFailures() + " failed");
        }
        if (sheet.getDeathSuccesses() >= 3) {
            getUp(sp, sheet, 2, "Stabilized! You get up at 2 HP.");
            return;
        }
        if (sheet.getDeathFailures() >= 3) {
            // Stay downed here: the death handler only lets a downed player die.
            sp.hurt(Harm.failedDeathSaves(sp), Float.MAX_VALUE);
        }
        ModNetwork.syncToPlayer(sp, sheet);
    }
}
