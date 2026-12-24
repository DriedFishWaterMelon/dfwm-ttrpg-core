package com.dfwm.ttrpg.sheet;

/** The creature the player swings at right now, so sweeps and Cleave don't count as full weapon hits. Never saved. */
final class Swing {
    private int target = -1;
    private long tick = CharacterSheet.NEVER;
    private float strength;

    void begin(int targetEntityId, long nowTick, float swingStrength) {
        target = targetEntityId;
        tick = nowTick;
        strength = swingStrength;
    }

    float consume(int entityId, long nowTick) {
        if (target != entityId || tick != nowTick) return -1.0f;
        target = -1;
        return strength;
    }
}
