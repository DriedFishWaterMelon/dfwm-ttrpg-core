package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Exhaustion from the world: nights without sleep, an empty stomach and freezing. */
public final class Weariness {
    private static final int DAY = 24000;
    /** The world alone never kills this way: the sixth level would. */
    private static final int MOST = 5;
    private static final int STARVING_SECONDS = 60;
    private static final int FREEZING_SECONDS = 30;

    private static final class Seconds {
        int starving;
        int freezing;
    }

    private static final Map<UUID, Seconds> SUFFERING = new HashMap<>();

    private Weariness() {}

    /** Once per second. */
    static void tick(ServerPlayer p, CharacterSheet s) {
        if (p.isCreative() || p.isSpectator() || s.isDowned() || !TtrpgConfig.EXHAUSTION.get()) return;
        sleepless(p, s, p.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)));
        if (!TtrpgConfig.EXHAUSTION_FROM_HUNGER_AND_COLD.get()) return;
        Seconds sec = SUFFERING.computeIfAbsent(p.getUUID(), k -> new Seconds());
        sec.starving = p.getFoodData().getFoodLevel() == 0 ? sec.starving + 1 : 0;
        sec.freezing = p.isFullyFrozen() ? sec.freezing + 1 : 0;
        if (sec.starving >= STARVING_SECONDS) {
            sec.starving = 0;
            tire(p, s, "You are starving");
        }
        if (sec.freezing >= FREEZING_SECONDS) {
            sec.freezing = 0;
            tire(p, s, "The cold wears you down");
        }
    }

    /** From the first night too many on, once every day. Each one is harder to shrug off. */
    static void sleepless(ServerPlayer p, CharacterSheet s, int ticksAwake) {
        int nights = TtrpgConfig.NIGHTS_WITHOUT_SLEEP.get();
        int late = nights == 0 ? 0 : Math.max(0, ticksAwake / DAY - nights + 1);
        if (late > s.getSleeplessDays()) {
            s.dice().open();
            var save = Saves.roll(p, s, Ability.CON, Math.min(30, 5 + 5 * late), false, false);
            if (save.success()) {
                ModNetwork.sendDiceFeed(p, s, "You are tired, but you hold on");
            } else {
                ModNetwork.sendDiceFeed(p, s, "You need sleep");
                tire(p, s, "You haven't slept for " + ticksAwake / DAY + (ticksAwake / DAY == 1 ? " day" : " days"));
            }
        }
        s.setSleeplessDays(late);
    }

    private static void tire(ServerPlayer p, CharacterSheet s, String why) {
        if (s.getExhaustionLevel() >= MOST) return;
        s.setExhaustionLevel(s.getExhaustionLevel() + 1);
        p.displayClientMessage(Component.literal(why + ": exhaustion " + s.getExhaustionLevel() + ".").withStyle(ChatFormatting.RED), true);
        Buffs.apply(p, s);
        ModNetwork.syncToPlayer(p, s);
    }

    static void forget(ServerPlayer p) {
        SUFFERING.remove(p.getUUID());
    }
}
