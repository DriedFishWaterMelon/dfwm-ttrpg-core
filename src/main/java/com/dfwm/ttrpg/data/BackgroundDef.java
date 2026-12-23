package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Skill;

import java.util.List;
import java.util.stream.Collectors;

public record BackgroundDef(String id, String name, String icon, List<Ability> abilityChoices, List<Skill> skills, OriginFeat originFeat) {
    public String summary() {
        return "Skills: " + skills.stream().map(Skill::getDisplayName).collect(Collectors.joining(", "))
                + ". Raises " + abilityChoices.stream().map(Ability::getShortName).collect(Collectors.joining(", "))
                + ". Feat: " + originFeat.getDisplayName() + ".";
    }
}
