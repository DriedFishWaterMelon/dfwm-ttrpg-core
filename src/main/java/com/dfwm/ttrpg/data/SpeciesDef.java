package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.DamageType;

import java.util.List;
import java.util.Set;

/**
 * A playable species, read from a file.
 *
 * @param traits   what our code does for it, by name; the engine asks for them with {@link #has}
 * @param details  explanations for the creation window
 * @param features what it does through files, with levels like those of a class
 */
public record SpeciesDef(
        String id,
        String name,
        String icon,
        int speedFt,
        int hpPerLevelBonus,
        Set<DamageType> resistances,
        Set<String> traits,
        String description,
        List<Details.Trait> details,
        List<Feature> features
) {
    public boolean has(String trait) {
        return traits.contains(trait);
    }
}
