package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.item.Draught;
import com.dfwm.ttrpg.item.HealingPotion;
import com.dfwm.ttrpg.item.ModItems;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.SpellEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Falling at 0 hit points, death saves, and getting up again: by luck, by healing or by a friend's hand. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Downed {
    /** Holding use repeats every 4 ticks. After a longer break the help starts over. */
    private static final int BREAK_TICKS = 12;
    private static final Random RNG = new Random();
    private static final Map<UUID, Help> HELPERS = new HashMap<>();

    private record Help(UUID whom, long since, long last) {}

    private Downed() {}

    /** Before the first death save there is a moment without failures, and after each one too. */
    static boolean mayFail(CharacterSheet sheet, long now) {
        return CharacterSheet.isCooldownReady(sheet.getLastDeathFailure(), now, TtrpgConfig.SECONDS_BETWEEN_DEATH_FAILURES.get() * 20L);
    }

    /** Instead of dying: 0 hit points, and everything that ends with it. */
    static void fall(ServerPlayer sp, CharacterSheet sheet) {
        sp.setHealth(1.0f);
        sheet.enterDownedState();
        sheet.setLastDeathFailure(sp.level().getGameTime());
        lie(sp, true);
        Concentration.end(sp, sheet);
        Scripts.fireMoment("downed", sp, sheet);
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
    }

    /** Once a second while down. */
    static void tick(ServerPlayer sp, CharacterSheet sheet, long now) {
        lie(sp, true);
        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 6, true, false));
        sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, true, false));
        sp.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false)); // so friends find them
        if (now % 60L == 0L && (sheet.getDeathFailures() >= 3 || mayFail(sheet, now))) rollDeathSave(sp, sheet, now);
    }

    /** 5E: damage at 0 HP is a failed death save, and damage of at least your HP maximum kills outright. */
    static void hurt(LivingHurtEvent event, ServerPlayer player, CharacterSheet sheet) {
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        boolean massive = event.getAmount() >= player.getMaxHealth();
        long now = player.level().getGameTime();
        if (!massive && !mayFail(sheet, now)) {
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
            die(sp, sheet);
        }
        ModNetwork.syncToPlayer(sp, sheet);
    }

    /** @param hp health to have at least, or 0 to leave it */
    public static void getUp(ServerPlayer sp, CharacterSheet sheet, float hp, String message) {
        sheet.clearDownedState();
        lie(sp, false);
        if (hp > 0) sp.setHealth(Math.max(sp.getHealth(), Math.min(sp.getMaxHealth(), hp)));
        sp.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        sp.removeEffect(MobEffects.BLINDNESS);
        sp.removeEffect(MobEffects.GLOWING);
        ModNetwork.sendDiceFeed(sp, sheet, message);
        ModNetwork.syncToPlayer(sp, sheet);
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof Player other)) return;
        boolean down = event.getLevel().isClientSide() ? other.getPose() == Pose.SWIMMING && other.isCurrentlyGlowing() && !other.isInWater()
                : PlayerSheetCapability.get(other).filter(CharacterSheet::isDowned).isPresent();
        if (!down) {
            // Not left to the item itself: Minecraft would empty the hand after the last one, bottle and all
            if (!(event.getItemStack().getItem() instanceof Draught draught)) return;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getEntity() instanceof ServerPlayer p && other instanceof ServerPlayer friend && mayHelp(p)) draught.pour(p, friend, event.getHand());
            return;
        }
        event.setCanceled(true); // or the food in the hand would be eaten
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer p && other instanceof ServerPlayer friend && !treat(p, friend)) help(p, friend);
    }

    /** A potion or a Healer's Kit in either hand works at once. */
    private static boolean treat(ServerPlayer p, ServerPlayer friend) {
        if (!mayHelp(p)) return false;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = p.getItemInHand(hand);
            if (held.getItem() instanceof HealingPotion potion) {
                potion.pour(p, friend, hand);
                return true;
            }
            CharacterSheet sheet = held.is(ModItems.HEALERS_KIT.get()) ? PlayerSheetCapability.get(friend).orElse(null) : null;
            if (sheet == null) continue;
            held.hurtAndBreak(1, p, x -> x.broadcastBreakEvent(hand));
            HELPERS.remove(p.getUUID());
            Fx.on(friend, Look.HEAL);
            getUp(friend, sheet, 1, p.getGameProfile().getName() + " bandaged you.");
            return true;
        }
        return false;
    }

    private static boolean mayHelp(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && PlayerSheetCapability.get(p).filter(CharacterSheet::isDowned).isEmpty();
    }

    /** Called again and again while the helper holds use. */
    public static void help(ServerPlayer p, ServerPlayer friend) {
        if (!mayHelp(p) || TtrpgConfig.HELP_UP_SECONDS.get() <= 0) return;
        CharacterSheet sheet = PlayerSheetCapability.get(friend).filter(CharacterSheet::isDowned).orElse(null);
        if (sheet == null) return;
        long now = p.level().getGameTime();
        Help before = HELPERS.get(p.getUUID());
        boolean goesOn = before != null && before.whom.equals(friend.getUUID()) && now >= before.last && now - before.last <= BREAK_TICKS;
        long since = goesOn ? before.since : now;
        long left = TtrpgConfig.HELP_UP_SECONDS.get() * 20L - (now - since);
        if (left > 0) {
            HELPERS.put(p.getUUID(), new Help(friend.getUUID(), since, now));
            String seconds = (left + 19) / 20 + " s";
            p.displayClientMessage(Component.literal("Helping " + friend.getGameProfile().getName() + " up: " + seconds), true);
            friend.displayClientMessage(Component.literal(p.getGameProfile().getName() + " is helping you up: " + seconds), true);
            return;
        }
        HELPERS.remove(p.getUUID());
        Fx.on(friend, Look.HEAL);
        getUp(friend, sheet, 1, p.getGameProfile().getName() + " helped you up.");
    }

    /** The player's own choice not to wait for help or luck. */
    public static void giveUp(ServerPlayer p, CharacterSheet sheet) {
        if (!sheet.isDowned() || !p.isAlive() || TtrpgConfig.GIVE_UP_SECONDS.get() <= 0) return;
        die(p, sheet);
    }

    static void die(ServerPlayer p, CharacterSheet sheet) {
        sheet.setDeathFailures(3);
        p.hurt(Harm.failedDeathSaves(p), Float.MAX_VALUE); // still downed here: the death handler only lets a downed player die
    }

    /** Downed players lie on the ground, for everyone to see. */
    static void lie(ServerPlayer p, boolean down) {
        if (down) p.setForcedPose(Pose.SWIMMING);
        else if (p.getForcedPose() == Pose.SWIMMING) p.setForcedPose(null);
    }

    static void forget(ServerPlayer p) {
        HELPERS.remove(p.getUUID());
    }
}
