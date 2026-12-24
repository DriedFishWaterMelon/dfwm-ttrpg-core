package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.dfwm.ttrpg.spell.SpellRegistry;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IconsTest {
    /** Every option a player can see has its own picture. */
    @Test
    void everyOptionHasAPicture() {
        Set<String> icons = new TreeSet<>(Set.of("hit_die", "short_rest", "long_rest", "abilities"));
        for (Ability a : Ability.values()) icons.add(a.getDisplayName().toLowerCase(Locale.ROOT));
        for (Skill s : Skill.values()) icons.add(s.getIcon());
        for (WeaponMastery m : WeaponMastery.values()) icons.add(m.getIcon());
        for (OriginFeat f : OriginFeat.values()) icons.add(f.getIcon());
        for (Power p : Power.values()) icons.add(p.icon());
        for (Invocation i : Invocation.values()) icons.add(i.icon());
        SpellRegistry.all().forEach(s -> icons.add(s.shortId()));
        for (SpeciesDef species : Content.species().values()) {
            icons.add(species.icon());
            for (BackgroundDef background : Content.backgrounds().values()) {
                icons.add(background.icon());
                for (CharacterClass clazz : CharacterClass.values()) {
                    icons.add(clazz.getIcon());
                    CharacterBuild b = new CharacterBuild();
                    b.species = species;
                    b.background = background;
                    b.clazz = clazz;
                    for (b.level = 1; b.level <= 20; b.level++) {
                        if (b.level < 20) Feature.gainedAt(b, b.level + 1).forEach(f -> icons.add(f.icon()));
                        Feature.of(b).forEach(f -> icons.add(f.icon()));
                        Choices.forBuild(b).forEach(c -> c.options().forEach(o -> icons.add(o.icon())));
                    }
                }
            }
        }
        icons.removeIf(i -> getClass().getResource("/assets/dfwm_ttrpg/textures/gui/icon/" + i + ".png") != null);
        assertEquals(Set.of(), icons, "options without a picture");
    }
}
