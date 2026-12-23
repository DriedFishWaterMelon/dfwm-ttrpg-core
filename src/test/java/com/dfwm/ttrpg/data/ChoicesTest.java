package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class ChoicesTest {
    public static CharacterBuild start(String species, String background, CharacterClass clazz) {
        CharacterBuild b = new CharacterBuild();
        b.species = Content.species().get("dfwm_ttrpg:" + species);
        b.background = Content.backgrounds().get("dfwm_ttrpg:" + background);
        b.clazz = clazz;
        b.scores = clazz.getSuggestedScores().clone();
        return b;
    }

    /** Answers every open decision with the first options that fit. */
    public static CharacterBuild finish(CharacterBuild b) {
        for (int guard = 0; !Choices.missing(b).isEmpty(); guard++) {
            Choice c = Choices.missing(b).get(0);
            assertTrue(guard < 60, "never finishes: " + c.id());
            List<String> picks = new ArrayList<>(b.picks(c.id()));
            for (Choice.Option o : c.options()) {
                picks.add(o.id());
                if (!c.allows(picks)) picks.remove(picks.size() - 1);
            }
            assertTrue(c.isComplete(picks), b.clazz + " level " + b.level + ": not enough options for " + c.id() + ", got " + picks.size() + " of " + c.count());
            b.setPicks(c.id(), picks);
            Choices.prune(b);
        }
        return b;
    }

    @Test
    void everyCombinationAndFeatCanBeFinishedAndLevelledToTwenty() {
        for (SpeciesDef species : Content.species().values()) {
            for (BackgroundDef background : Content.backgrounds().values()) {
                for (CharacterClass clazz : CharacterClass.values()) {
                    CharacterBuild first = start(species.id().split(":")[1], background.id().split(":")[1], clazz);
                    Choice feat = Choices.find(first, "species.feat");
                    List<String> feats = feat == null ? List.of("") : feat.options().stream().map(Choice.Option::id).toList();
                    for (String f : feats) {
                        CharacterBuild b = first.copy();
                        if (!f.isEmpty()) b.setPicks("species.feat", List.of(f));
                        finish(b);
                        assertTrue(Choices.isLegalNewCharacter(b));
                        assertTrue(Choices.isLegalNewCharacter(b.copy()), "saving changed the character");
                        for (b.level = 2; b.level <= 20; b.level++) {
                            Choices.prune(b); // what CharacterSheet.levelUp does
                            List<String> cantrips = b.picks("class.cantrips");
                            if (b.level < 20) Feature.gainedAt(b, b.level + 1);
                            finish(b);
                            assertTrue(b.picks("class.cantrips").containsAll(cantrips), "a level-up lost a cantrip");
                        }
                    }
                }
            }
        }
    }

    @Test
    void everyClassSuggestionIsAFullPointBuyWithItsMainAbilityHighest() {
        for (CharacterClass c : CharacterClass.values()) {
            assertEquals(0, Choices.pointsLeft(c.getSuggestedScores()), c.name());
            int best = 0;
            for (int score : c.getSuggestedScores()) best = Math.max(best, score);
            assertEquals(best, c.getSuggestedScores()[c.getPrimaryAbility().ordinal()], c.name());
        }
    }

    @Test
    void backgroundBonusGoesWhereThePlayerPutsIt() {
        CharacterBuild b = start("dwarf", "soldier", CharacterClass.FIGHTER);
        Choice asi = Choices.find(b, "background.asi");
        assertTrue(asi.isComplete(List.of("STR", "DEX", "CON")));
        assertTrue(asi.isComplete(List.of("CON", "CON", "STR")));
        assertFalse(asi.allows(List.of("CON", "CON", "CON")), "at most +2 in one");
        assertFalse(asi.allows(List.of("INT")), "soldiers can't raise INT");
        int con = b.score(Ability.CON);
        b.setPicks("background.asi", List.of("CON", "CON", "STR"));
        assertEquals(con + 2, b.score(Ability.CON));
    }

    @Test
    void humanFeatMagicInitiateAsksForCantripsSpellAndAbility() {
        CharacterBuild b = start("human", "soldier", CharacterClass.FIGHTER);
        assertNull(Choices.find(b, "species.feat_cantrips"));
        b.setPicks("species.feat", List.of("MAGIC_INITIATE_CLERIC"));
        assertEquals(2, Choices.find(b, "species.feat_cantrips").count());
        assertEquals(1, Choices.find(b, "species.feat_spell").count());
        b.setPicks("species.feat_spell", List.of("dfwm_ttrpg:bless"));
        b.setPicks("species.feat_ability", List.of("CHA"));
        assertTrue(b.readySpells().contains("dfwm_ttrpg:bless"));
        assertEquals(Ability.CHA, b.castingAbility("dfwm_ttrpg:bless"));
        b.setPicks("species.feat", List.of("SKILLED"));
        Choices.prune(b);
        assertFalse(b.readySpells().contains("dfwm_ttrpg:bless"), "changing the feat takes its spells away");
    }

    @Test
    void changingBackgroundDropsSkillsItNowGrants() {
        CharacterBuild b = start("elf", "sage", CharacterClass.FIGHTER);
        b.setPicks("class.skills", List.of("ATHLETICS", "INSIGHT"));
        b.background = Content.backgrounds().get("dfwm_ttrpg:soldier"); // grants Athletics
        Choices.prune(b);
        assertEquals(List.of("INSIGHT"), b.picks("class.skills"));
        assertEquals(ProficiencyLevel.PROFICIENT, b.skill(Skill.ATHLETICS));
    }

    @Test
    void serverRefusesTamperedCharacters() {
        CharacterBuild good = finish(start("elf", "soldier", CharacterClass.FIGHTER));
        CharacterBuild b = good.copy();
        b.scores = new int[]{15, 15, 15, 15, 15, 15};
        assertFalse(Choices.isLegalNewCharacter(b), "too many points");
        b = good.copy();
        b.level = 5;
        assertFalse(Choices.isLegalNewCharacter(b), "must start at level 1");
        b = good.copy();
        b.setPicks("class.spells", List.of("dfwm_ttrpg:fireball"));
        assertFalse(Choices.isLegalNewCharacter(b), "fighters have no spells");
        b = good.copy();
        b.setPicks("level4.asi", List.of("STR", "STR"));
        assertFalse(Choices.isLegalNewCharacter(b), "early level 4 bonus");
        b = good.copy();
        b.setPicks("class.skills", List.of("ARCANA", "HISTORY"));
        assertFalse(Choices.isLegalNewCharacter(b), "not a fighter skill");
        b = good.copy();
        b.species = null;
        assertFalse(Choices.isLegalNewCharacter(b));
    }

    @Test
    void ancestrySetsResistance() {
        CharacterBuild b = start("dragonborn", "soldier", CharacterClass.FIGHTER);
        b.setPicks("species.ancestry", List.of("COLD"));
        assertTrue(b.resistances().contains(DamageType.COLD));
        assertFalse(b.resistances().contains(DamageType.FIRE));
    }

    @Test
    void wizardsPrepareOnlyFromTheirSpellbook() {
        CharacterBuild b = finish(start("elf", "soldier", CharacterClass.WIZARD));
        assertEquals(6, b.picks("class.spellbook").size());
        assertTrue(b.spellbook().containsAll(b.picks("class.spells")));
        String unknown = SpellRegistry.forClasses(Set.of(CharacterClass.WIZARD), 1, 1).stream().map(SpellDef::id).filter(id -> !b.spellbook().contains(id)).findFirst().orElseThrow();
        assertNull(Choices.find(b, "class.spells").option(unknown));
        b.learned().add(unknown);
        assertTrue(Choices.find(b, "class.spells").option(unknown) != null, "a spell from a scroll can be prepared");
        assertTrue(b.copy().learned().contains(unknown), "and is saved");
        assertFalse(Choices.isLegalNewCharacter(b), "nobody starts with extra spells");
        b.level = 5;
        assertEquals(14, Choices.find(b, "class.spellbook").count());
    }
}
