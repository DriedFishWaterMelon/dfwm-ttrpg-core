package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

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
        if (!TtrpgConfig.RESTS.get()) {
            tell(player, "There are no rests here. Slots and uses return every " + TtrpgConfig.MINUTES_WITHOUT_RESTS.get() + " minutes.");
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
        if (!TtrpgConfig.RESTS.get()) {
            withoutRests(player, sheet);
            return;
        }
        if (player.isSleeping()) lieInBed(player, sheet);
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
        if (slots > 0 && sheet.getCharacterClass().getCaster() != CharacterClass.Caster.PACT) sheet.recoverSlots((sheet.getLevel() * slots + 99) / 100);
        sheet.setLastShortRestTick(player.level().getGameTime());
        result(player, sheet, "Short Rest complete. Spend Hit Dice to heal.");
        ModNetwork.syncToPlayer(player, sheet);
    }

    private static void withoutRests(ServerPlayer player, CharacterSheet sheet) {
        long now = player.level().getGameTime();
        if (sheet.isDowned() || Fights.isFighting(player) || !CharacterSheet.isCooldownReady(sheet.getLastLongRestTick(), now, TtrpgConfig.MINUTES_WITHOUT_RESTS.get() * 1200L)) return;
        sheet.setLastLongRestTick(now);
        sheet.completeLongRest();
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
        finishLongRest(player, sheet);
    }

    public static void leaveBed(ServerPlayer player) {
        IN_BED.remove(player.getUUID());
    }

    public static void finishLongRest(ServerPlayer player, CharacterSheet sheet) {
        Concentration.end(player, sheet);
        sheet.completeLongRest();
        sheet.setLastLongRestTick(player.level().getGameTime());
        TempHp.clear(player);
        PlayerAttributeSync.applyAll(player, sheet);
        player.setHealth(player.getMaxHealth());
        result(player, sheet, "Long Rest complete. HP, spell slots and Hit Dice restored.");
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
            tell(player, "No Hit Dice left. A Long Rest restores all of them.");
            return;
        }
        int die = sheet.getCharacterClass().getHitDie();
        sheet.dice().open();
        int healed = Math.max(1, (int) Math.round(sheet.dice().add(DiceEngine.rollDice(1, die, sheet.getAbilityMod(Ability.CON), RNG)).total() * TtrpgConfig.HEALING.get()));
        player.heal(healed);
        Fx.on(player, Look.HEAL);
        result(player, sheet, "Hit Die (d" + die + "): +" + healed + " hit points, " + sheet.getHitDiceRemaining() + " left");
    }

    public static void cancel(ServerPlayer player) {
        RESTING.remove(player.getUUID());
    }

    /** Also seen by players who switched both kinds of dice messages off. */
    private static void result(ServerPlayer player, CharacterSheet sheet, String text) {
        ModNetwork.sendDiceFeed(player, sheet, text);
        if (!sheet.hasDicePictures() && !sheet.isDiceInChat()) tell(player, text);
    }

    private static void tell(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
