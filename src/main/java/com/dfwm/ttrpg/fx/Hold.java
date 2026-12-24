package com.dfwm.ttrpg.fx;

import com.dfwm.ttrpg.rules.Condition;

/** Magic that has hold of a creature and is shown on it for as long as that lasts. systems/Holds knows when it is over, client/fx/Bonds draws it. */
public enum Hold {
    HELD(Look.PSYCHIC),
    ASLEEP(Look.PSYCHIC),
    FRIGHTENED(Look.ELDRITCH),
    CHARMED(Look.PSYCHIC),
    RESTRAINED(Look.NATURE),
    PRONE(Look.STONE),
    BLINDED(Look.SHADOW),
    REVEALED(Look.HOLY),
    BANED(Look.NECROTIC),
    BANISHED(Look.HOLY),
    /** Fights for someone else. */
    DOMINATED(Look.PSYCHIC),
    /** Someone's hits hurt it more. */
    MARKED(Look.ELDRITCH),
    LIFTED(Look.WIND),
    /** In another shape. */
    CHANGED(Look.NATURE);

    /** When nothing else says which magic it was. */
    public final Look look;

    Hold(Look look) {
        this.look = look;
    }

    public static Hold of(Condition c) {
        return valueOf(c.name());
    }
}
