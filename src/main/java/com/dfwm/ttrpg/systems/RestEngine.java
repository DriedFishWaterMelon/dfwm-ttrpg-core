package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.script.Scripts;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;

/** Short Rests: stand still for a while with no enemy hunting you. Long Rests: sleep in a bed. */
public final class RestEngine {
    private static final Random RNG = new Random();
    private static final double MAX_DRIFT_SQR = 1.0;

    private record Rest(int secondsLeft, Vec3 at, float health) {}

    private static final Map<UUID, Rest> RESTING = new HashMap<>();

    /** Seconds each player has been lying in a bed. */
    private static final Map<UUID, Integer> IN_BED = new HashMap<>();

    private RestEngine() {}

    public static boolean inCombat(ServerPlayer player) {
        return !player.level().getEntitiesOfClass(
                Mob.class, player.getBoundingBox().inflate(16.0),
                m -> m.isAlive() && m.getTarget() == player
        ).isEmpty();
    }

    public static void begin(ServerPlayer player, CharacterSheet sheet) {
        if (!TtrpgConfig.hasShortRests()) {
            tell(player, "There are no rests here. What you use returns by itself.");
            return;
        }
        long now = player.level().getGameTime();
        if (RESTING.containsKey(player.getUUID())) {
            tell(player, "You are already resting.");
            return;
        }
        if (inCombat(player)) {
            tell(player, "You can't rest while an enemy is hunting you.");
            return;
        }
        int cooldown = TtrpgConfig.SHORT_REST_COOLDOWN_SECONDS.get();
        long last = sheet.getLastShortRestTick();
        if (!CharacterSheet.isCooldownReady(last, now, cooldown * 20L)) {
            long wait = cooldown - (now - last) / 20L;
            tell(player, "Short Rest available in " + wait / 60 + "m " + wait % 60 + "s.");
            return;
        }
        int seconds = TtrpgConfig.SHORT_REST_SECONDS.get();
        RESTING.put(player.getUUID(), new Rest(seconds, player.position(), player.getHealth()));
        Fx.sound(player, "rest");
        tell(player, "Resting... stand still (" + seconds + "s)");
    }

    /** Called once per second. */
    public static void tick(ServerPlayer player, CharacterSheet sheet) {
        allAtOnce(player, sheet);
        if (Cooldowns.areOn()) Cooldowns.tick(player, sheet);
        if (player.isSleeping() && TtrpgConfig.hasLongRests()) lieInBed(player, sheet);
        Rest rest = RESTING.get(player.getUUID());
        if (rest == null) return;
        boolean disturbed = player.position().distanceToSqr(rest.at()) > MAX_DRIFT_SQR
                || player.getHealth() < rest.health() - 0.01f
                || sheet.isDowned() || inCombat(player);
        if (disturbed) {
            cancel(player);
            tell(player, "Your rest was interrupted.");
            return;
        }
        int left = rest.secondsLeft() - 1;
        if (left > 0) {
            RESTING.put(player.getUUID(), new Rest(left, rest.at(), player.getHealth()));
            tell(player, "Resting... " + left + "s");
            return;
        }
        cancel(player);
        sheet.completeShortRest();
        int slots = TtrpgConfig.SHORT_REST_SLOTS.get();
        if (slots > 0 && Recovers.SPELL_SLOTS.onShortRest() && sheet.getCharacterClass().getCaster() != CharacterClass.Caster.PACT) sheet.recoverSlots((sheet.getLevel() * slots + 99) / 100);
        sheet.setLastShortRestTick(player.level().getGameTime());
        ModNetwork.sendDiceFeed(player, sheet, "Short Rest complete. Spend Hit Dice to heal.", true);
        Scripts.fireRest(player, sheet, false);
        ModNetwork.syncToPlayer(player, sheet);
    }

    /** For the kinds that return together every few minutes. */
    private static void allAtOnce(ServerPlayer player, CharacterSheet sheet) {
        if (Arrays.stream(Recovers.values()).noneMatch(Recovers::allAtOnce)) return;
        long now = player.level().getGameTime();
        if (sheet.isDowned() || Fights.isFighting(player) || !CharacterSheet.isCooldownReady(sheet.getLastAllAtOnceTick(), now, TtrpgConfig.ALL_AT_ONCE_MINUTES.get() * 1200L)) return;
        sheet.setLastAllAtOnceTick(now);
        int tired = sheet.getExhaustionLevel();
        sheet.recover(Recovers::allAtOnce);
        if (sheet.getExhaustionLevel() != tired) PlayerAttributeSync.applyAll(player, sheet);
        ModNetwork.syncToPlayer(player, sheet);
    }

    /** On a server the night only passes when enough players sleep. Whoever does lie down long enough rests anyway. */
    private static void lieInBed(ServerPlayer player, CharacterSheet sheet) {
        long now = player.level().getGameTime();
        int needed = TtrpgConfig.LONG_REST_BED_SECONDS.get();
        if (sheet.getSpecies().has("trance")) needed /= 2;
        int slept = IN_BED.merge(player.getUUID(), 1, Integer::sum);
        if (slept < 0) return; // rested already
        if (slept < needed) tell(player, "Resting... " + (needed - slept) + "s");
        if (slept < needed || !CharacterSheet.isCooldownReady(sheet.getLastLongRestTick(), now, TtrpgConfig.LONG_REST_COOLDOWN_SECONDS.get() * 20L)) return;
        IN_BED.put(player.getUUID(), Integer.MIN_VALUE);
        finishLongRest(player, sheet, Recovers::onLongRest);
    }

    public static void leaveBed(ServerPlayer player) {
        IN_BED.remove(player.getUUID());
    }

    /** @param which what it brings back, on top of hit points */
    public static void finishLongRest(ServerPlayer player, CharacterSheet sheet, Predicate<Recovers> which) {
        Concentration.end(player, sheet);
        sheet.recover(which);
        sheet.clearDownedState();
        sheet.setLastLongRestTick(player.level().getGameTime());
        TempHp.clear(player);
        PlayerAttributeSync.applyAll(player, sheet);
        player.setHealth(player.getMaxHealth());
        Scripts.fireRest(player, sheet, true);
        ModNetwork.sendDiceFeed(player, sheet, "Long Rest complete. You are at full health" + (Arrays.stream(Recovers.values()).allMatch(which) ? " and have everything back." : "."), true);
        ModNetwork.syncToPlayer(player, sheet);
    }

    public static void spendHitDie(ServerPlayer player, CharacterSheet sheet) {
        if (inCombat(player)) {
            tell(player, "You can't bandage yourself while an enemy is hunting you.");
            return;
        }
        if (player.getHealth() >= player.getMaxHealth()) {
            tell(player, "You are already at full health.");
            return;
        }
        if (!sheet.spendHitDie()) {
            tell(player, Recovers.HIT_DICE.onLongRest() ? "No Hit Dice left. A Long Rest restores all of them." : "No Hit Dice left. They return by themselves.");
            return;
        }
        int die = sheet.getCharacterClass().getHitDie();
        sheet.dice().open();
        int healed = Math.max(1, (int) Math.round(sheet.dice().add(DiceEngine.rollDice(1, die, sheet.getAbilityMod(Ability.CON), RNG)).total() * TtrpgConfig.HEALING.get()));
        player.heal(healed);
        Fx.on(player, Look.HEAL);
        ModNetwork.sendDiceFeed(player, sheet, "Hit Die (d" + die + "): +" + healed + " hit points, " + sheet.getHitDiceRemaining() + " left", true);
    }

    public static void cancel(ServerPlayer player) {
        RESTING.remove(player.getUUID());
    }

    private static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
