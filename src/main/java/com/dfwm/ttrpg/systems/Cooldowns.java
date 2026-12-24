package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/**
 * In place of Long Rests, for the kinds that are set to it: every spell slot, limited use and Hit Die returns by itself, one at a time.
 * The server gives them back. The client counts along, only to show the time that is left.
 */
public final class Cooldowns {
    /**
     * Something that is on its way back.
     *
     * @param missing how many
     * @param total   seconds until as many as {@code speed} are back
     */
    private record Coming(String id, int missing, int total, int speed, IntConsumer give) {}

    public static final String HIT_DIE = "hit die";
    public static final String EXHAUSTION = "exhaustion";
    public static final String INSPIRATION = "inspiration";

    private Cooldowns() {}

    public static boolean areOn() {
        return Arrays.stream(Recovers.values()).anyMatch(Recovers::onCooldown);
    }

    public static String slot(int level) {
        return "slot " + level;
    }

    /** The free casting of a spell. */
    public static String free(String spellId) {
        return "free " + spellId;
    }

    public static String uses(Pool pool) {
        return "uses " + pool.name();
    }

    private static int seconds(Recovers kind, boolean quick) {
        return (quick ? TtrpgConfig.QUICK_USES_SECONDS : kind == Recovers.FEATS ? TtrpgConfig.FEAT_SECONDS : kind == Recovers.SPECIES_TRAITS ? TtrpgConfig.SPECIES_TRAIT_SECONDS : TtrpgConfig.USES_SECONDS).get();
    }

    private static List<Coming> of(CharacterSheet s) {
        List<Coming> out = new ArrayList<>();
        boolean pact = s.getCharacterClass().getCaster() == CharacterClass.Caster.PACT;
        int[] now = s.getCurrentSpellSlots();
        int[] most = s.getMaxSpellSlots();
        if (Recovers.SPELL_SLOTS.onCooldown()) for (int l = 1; l <= 9; l++) {
            int level = l;
            int seconds = TtrpgConfig.SLOT_SECONDS.get() + (l - 1) * TtrpgConfig.SLOT_SECONDS_PER_LEVEL.get();
            add(out, slot(l), most[l - 1] - now[l - 1], pact ? seconds / 2 : seconds, 1, n -> now[level - 1] += n);
        }
        for (Pool p : Pool.values()) {
            if (!p.kind().onCooldown()) continue;
            int max = s.max(p);
            Integer own = Tuning.returnSeconds(p.feature());
            int all = seconds(p.kind(), p.shortRestGain(s.build()) >= max);
            add(out, uses(p), max - s.left(p), own != null ? own : all, own != null ? 1 : max, n -> s.regain(p, n));
        }
        for (String id : s.freeCastsUsed()) {
            Recovers kind = s.build().freeSpellKind(id);
            if (kind.onCooldown()) add(out, free(id), 1, seconds(kind, s.build().picks("class.signature").contains(id)), 1, n -> s.freeCastsUsed().remove(id));
        }
        if (Recovers.SPECIES_TRAITS.onCooldown() && s.getSpecies().has("resourceful") && !s.hasHeroicInspiration()) add(out, INSPIRATION, 1, seconds(Recovers.SPECIES_TRAITS, false), 1, n -> s.setHeroicInspiration(true));
        if (!Recovers.HIT_DICE.onCooldown()) return out;
        add(out, HIT_DIE, s.getLevel() - s.getHitDiceRemaining(), TtrpgConfig.HIT_DICE_SECONDS.get(), s.getLevel(), s::regainHitDice);
        add(out, EXHAUSTION, s.getExhaustionLevel(), TtrpgConfig.EXHAUSTION_SECONDS.get(), 1, n -> s.setExhaustionLevel(s.getExhaustionLevel() - n));
        return out;
    }

    private static void add(List<Coming> to, String id, int missing, int total, int speed, IntConsumer give) {
        if (missing > 0) to.add(new Coming(id, missing, Math.max(1, total), speed, give));
    }

    /**
     * One second goes by.
     *
     * @param give false only counts, and stops right before something is due
     * @return whether something came back
     */
    public static boolean pass(CharacterSheet s, boolean give) {
        if (!s.isCreated() || !areOn() || s.areCooldownsWaiting()) return false;
        Map<String, Integer> done = s.cooldowns();
        List<Coming> all = of(s);
        Set<String> ids = all.stream().map(Coming::id).collect(Collectors.toSet());
        done.keySet().retainAll(ids);
        boolean any = false;
        for (Coming c : all) {
            int now = done.getOrDefault(c.id, 0) + c.speed;
            int back = Math.min(c.missing, now / c.total);
            if (back > 0 && !give) {
                now = c.total - 1;
            } else if (back > 0) {
                c.give.accept(back);
                now = back == c.missing ? 0 : now - back * c.total;
                any = true;
            }
            done.put(c.id, now);
        }
        return any;
    }

    /** Called once per second. */
    static void tick(ServerPlayer player, CharacterSheet sheet) {
        boolean waiting = sheet.isDowned() || !TtrpgConfig.COOLDOWNS_IN_FIGHTS.get() && Fights.isFighting(player);
        boolean changed = waiting != sheet.areCooldownsWaiting();
        sheet.setCooldownsWaiting(waiting);
        int tired = sheet.getExhaustionLevel();
        changed |= pass(sheet, true);
        if (sheet.getExhaustionLevel() != tired) PlayerAttributeSync.applyAll(player, sheet);
        if (changed) ModNetwork.syncToPlayer(player, sheet);
    }

    /** "1:20" until the next one is back, "paused" during a fight, or empty when nothing is missing. */
    public static String left(CharacterSheet s, String id) {
        if (!areOn()) return "";
        for (Coming c : of(s)) {
            if (!c.id.equals(id)) continue;
            if (s.areCooldownsWaiting()) return "paused";
            return clock(Math.max(1, (c.total - s.cooldowns().getOrDefault(id, 0) + c.speed - 1) / c.speed));
        }
        return "";
    }

    public static String clock(long seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }
}
