package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Rules5e;

import java.util.List;
import java.util.Set;

/**
 * A way to follow a class. All of them come from files, ours included.
 *
 * @param clazz    the id of the class it belongs to
 * @param features with the level each one comes at
 * @param casting  for classes without magic that get some from this subclass, or null
 */
public record Subclass(String id, String clazz, String name, String icon, String description, List<Feature> features, Casting casting) {
    /**
     * Spells for a third of the level.
     *
     * @param lists    ids of the classes whose spells it can learn
     * @param cantrips how many at each level, as are prepared
     */
    public record Casting(Ability ability, Set<String> lists, int[] cantrips, int[] prepared) {
        int[] slots(int level) {
            return Rules5e.fullCasterSlots(level < 3 ? 0 : (level + 2) / 3);
        }
    }
}
