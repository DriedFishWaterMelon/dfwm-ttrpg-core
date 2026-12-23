package com.dfwm.ttrpg.sheet;

import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.RollMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects the dice of what a player is doing right now, so they can be shown together. Closed most of the time:
 * dice of lasting areas and monsters don't belong to anything the player just did.
 */
public final class DiceTray {
    /** @param counts false for the die that advantage or disadvantage ignored */
    public record Die(int sides, int value, boolean counts) {}

    private boolean open;
    private final List<Die> dice = new ArrayList<>();

    public void open() {
        dice.clear();
        open = true;
    }

    /** Hands over what was rolled since it was opened. */
    public List<Die> close() {
        open = false;
        List<Die> out = List.copyOf(dice);
        dice.clear();
        return out;
    }

    public DiceEngine.DiceResult add(DiceEngine.DiceResult r) {
        if (open) for (int v : r.rolls()) dice.add(new Die(r.sides(), v, true));
        return r;
    }

    public DiceEngine.D20Result add(DiceEngine.D20Result r) {
        if (!open) return r;
        dice.add(new Die(20, r.chosenDie(), true));
        if (r.mode() != RollMode.NORMAL) dice.add(new Die(20, r.secondDie(), false));
        return r;
    }
}
