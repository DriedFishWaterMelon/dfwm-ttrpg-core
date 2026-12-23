package com.dfwm.ttrpg.data;

import java.util.Collections;
import java.util.List;

/**
 * One decision a player makes about their character, such as "pick 2 skills".
 *
 * @param id      stable key; the part before the first dot names its parent (species, background, class, level)
 * @param count   how many picks it takes
 * @param maxEach how often one option may be picked (2 lets +2 go into one ability)
 * @param redoable whether it may be changed later, out of combat
 */
public record Choice(String id, String title, String help, int count, int maxEach, boolean redoable, List<Option> options) {
    /** @param icon a picture in textures/gui/icon */
    public record Option(String id, String name, String description, String icon) {
        /** Without the note in brackets, such as a spell's level or a mastery's weapons. */
        public String shortName() {
            return name.endsWith("(Cleric)") || name.endsWith("(Wizard)") ? name : name.replaceAll(" \\(.*", "");
        }
    }

    public String parent() {
        return id.substring(0, id.indexOf('.'));
    }

    public Option option(String optionId) {
        for (Option o : options) if (o.id().equals(optionId)) return o;
        return null;
    }

    /** Whether these picks obey the rules, complete or not. */
    public boolean allows(List<String> picks) {
        if (picks.size() > count) return false;
        for (String p : picks) {
            if (option(p) == null || Collections.frequency(picks, p) > maxEach) return false;
        }
        return true;
    }

    public boolean isComplete(List<String> picks) {
        return picks.size() == count && allows(picks);
    }
}
