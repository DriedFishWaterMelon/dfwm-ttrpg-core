package com.dfwm.ttrpg.rules;

/** What a failed save can do to a creature. systems/Conditions makes them work. */
public enum Condition {
    /** Can't move or act; hits on it have advantage. Paralyzed and stunned. */
    HELD("held"),
    /** Like held, but any damage wakes it. */
    ASLEEP("asleep"),
    /** Runs away and can't attack. */
    FRIGHTENED("frightened"),
    /** Won't attack anyone. */
    CHARMED("charmed"),
    /** Can't move, but can still fight. */
    RESTRAINED("restrained"),
    /** On the ground: nearly still, and hits on it have advantage. */
    PRONE("knocked down"),
    /** Loses sight of its target and attacks weakly. */
    BLINDED("blinded"),
    /** Outlined in light: hits on it have advantage. */
    REVEALED("revealed"),
    /** Deals less damage and resists worse. */
    BANED("weakened"),
    /** Gone for a while: can't act and can't be touched. */
    BANISHED("banished");

    /** Fits in "3 enemies ...". */
    public final String done;

    Condition(String done) {
        this.done = done;
    }

    public boolean isHelpless() {
        return this == HELD || this == ASLEEP || this == BANISHED;
    }
}
