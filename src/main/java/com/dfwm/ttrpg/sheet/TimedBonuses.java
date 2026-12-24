package com.dfwm.ttrpg.sheet;

import net.minecraft.nbt.CompoundTag;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Spells and powers at work on a player, by icon name. */
final class TimedBonuses {
    /** The longest any may run: an hour, doubled by Extended Spell. Anything longer means the clock went backwards. */
    private static final int MAX_TICKS = 144_000;

    /**
     * @param power a number its effect uses, such as the slot level it was cast with
     * @param from  the player whose concentration keeps it up, or null
     */
    private record Bonus(long until, int power, UUID from) {}

    private final Map<String, Bonus> all = new HashMap<>();

    void set(String id, long until, int power, UUID from) {
        all.put(id, new Bonus(until, power, from));
    }

    /** Whether it is still running. */
    boolean has(String id, long now) {
        Bonus b = all.get(id);
        return b != null && isRunning(b, now);
    }

    /** Whether it is there, even if its time is up. */
    boolean isSet(String id) {
        return all.containsKey(id);
    }

    long until(String id) {
        Bonus b = all.get(id);
        return b == null ? 0 : b.until;
    }

    int power(String id) {
        Bonus b = all.get(id);
        return b == null ? 0 : b.power;
    }

    UUID from(String id) {
        Bonus b = all.get(id);
        return b == null ? null : b.from;
    }

    boolean end(String id) {
        return all.remove(id) != null;
    }

    boolean endFrom(Predicate<UUID> player) {
        return all.values().removeIf(b -> b.from != null && player.test(b.from));
    }

    /** Every one still running. Forgets the rest. */
    Set<String> active(long now) {
        all.values().removeIf(b -> !isRunning(b, now));
        return Set.copyOf(all.keySet());
    }

    void clear() {
        all.clear();
    }

    private static boolean isRunning(Bonus b, long now) {
        return CharacterSheet.isTimerActive(b.until, now, MAX_TICKS);
    }

    void save(CompoundTag tag) {
        CompoundTag buffs = new CompoundTag();
        all.forEach((id, b) -> {
            CompoundTag one = new CompoundTag();
            one.putLong("Until", b.until);
            one.putInt("Power", b.power);
            if (b.from != null) one.putUUID("From", b.from);
            buffs.put(id, one);
        });
        tag.put("Buffs", buffs);
    }

    void load(CompoundTag tag) {
        all.clear();
        CompoundTag buffs = tag.getCompound("Buffs");
        for (String id : buffs.getAllKeys()) {
            CompoundTag one = buffs.getCompound(id);
            all.put(id, new Bonus(one.getLong("Until"), one.getInt("Power"), one.hasUUID("From") ? one.getUUID("From") : null));
        }
    }
}
