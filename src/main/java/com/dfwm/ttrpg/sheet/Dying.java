package com.dfwm.ttrpg.sheet;

import net.minecraft.nbt.CompoundTag;

/** Being downed, and how the death saves went. */
final class Dying {
    boolean downed;
    int successes;
    int failures;
    /** Not saved. */
    long lastFailure = CharacterSheet.NEVER;

    /** Starts over, down or back on your feet. */
    void start(boolean down) {
        downed = down;
        successes = 0;
        failures = 0;
    }

    void save(CompoundTag tag) {
        tag.putBoolean("Downed", downed);
        tag.putInt("DeathSuccesses", successes);
        tag.putInt("DeathFailures", failures);
    }

    void load(CompoundTag tag) {
        downed = tag.getBoolean("Downed");
        successes = tag.getInt("DeathSuccesses");
        failures = tag.getInt("DeathFailures");
    }
}
