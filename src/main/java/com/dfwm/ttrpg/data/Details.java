package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.dfwm.ttrpg.spell.Materials;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** The long explanation of an option: every trait it brings, by name. Only lists what the mod really does. */
public final class Details {
    public record Trait(String name, String text) {}

    private Details() {}

    public static List<Trait> of(CharacterBuild b, Choice choice, Choice.Option option) {
        String id = option.id();
        if (choice.id().equals("species.")) return species(Content.species().get(id));
        if (choice.id().equals("background.")) return background(Content.backgrounds().get(id));
        if (choice.id().equals("class.")) return clazz(CharacterClass.get(id));
        if (choice.id().equals("class.subclass")) {
            for (Subclass s : Content.subclasses(b.clazz)) if (s.id().equals(id)) return subclass(s);
        }
        SpellDef spell = SpellRegistry.get(id);
        if (spell != null) return spell(spell);
        if (choice.id().equals("class.masteries")) return List.of(new Trait("Works with", WeaponMastery.valueOf(id).getWeapons() + ", and similar weapons from other mods."));
        for (Skill s : Skill.values()) if (s.name().equals(id)) return skill(b, s, choice.id().equals("class.expertise"));
        for (Ability a : Ability.values()) if (a.name().equals(id) && b.clazz != null) return List.of(new Trait("Your score", b.score(a) + " (" + signed(b.mod(a)) + ")"));
        return List.of();
    }

    private static List<Trait> species(SpeciesDef s) {
        List<Trait> out = new ArrayList<>(s.details());
        for (Feature f : s.features()) out.add(new Trait(f.level() > 1 ? "Level " + f.level() + ": " + f.name() : f.name(), f.description()));
        if (s.has("darkvision")) out.add(new Trait("Darkvision", "See in the dark, in black and white, up to " + (s.has("far_darkvision") ? 36 : 18) + " blocks away. Turn it on and off on the feature wheel."));
        out.add(new Trait("Speed", s.speedFt() + " feet, the normal walking speed."));
        return out;
    }

    private static List<Trait> background(BackgroundDef b) {
        return List.of(
                new Trait("Skills", b.skills().stream().map(Skill::getDisplayName).collect(Collectors.joining(" and ")) + "."),
                new Trait("Ability bonuses", "You place 3 points between " + b.abilityChoices().stream().map(Ability::getDisplayName).collect(Collectors.joining(", ")) + "."),
                new Trait("Origin feat: " + b.originFeat().getDisplayName(), b.originFeat().getDescription()));
    }

    public static List<Trait> subclass(Subclass s) {
        return s.features().stream().map(f -> new Trait("Level " + f.level() + ": " + f.name(), f.description())).toList();
    }

    public static List<Trait> clazz(CharacterClass c) {
        List<Trait> out = new ArrayList<>();
        out.add(new Trait("Hit points", "Start with " + c.getHitDie() + " + Constitution, then " + (c.getHitDie() / 2 + 1) + " + Constitution each level."));
        out.add(new Trait("Main ability", c.getPrimaryAbility().getDisplayName() + ". Trained saves: "
                + c.getSavingThrowProficiencies().stream().map(Ability::getDisplayName).collect(Collectors.joining(" and ")) + "."));
        out.add(new Trait("Armor", switch (c.getArmor()) {
            case NONE -> "None. Armor blocks your " + (c.castsSpells() ? "spells." : "martial arts.");
            case LIGHT -> "Light armor, such as leather" + (c.usesShields() ? ", and shields." : ".");
            case MEDIUM -> "Light and medium armor" + (c.usesShields() ? ", and shields." : ".");
            case HEAVY -> "All armor and shields.";
        }));
        List<String> start = new ArrayList<>(List.of(c.getSkillChoiceCount() + " skills"));
        if (c.weaponMasteryCount(1) > 0) start.add(c.weaponMasteryCount(1) + " weapon masteries");
        if (c.cantripCount(1) > 0) start.add(c.cantripCount(1) + " cantrips");
        if (c.preparedCount(1) > 0) start.add(c.preparedCount(1) + " spells");
        switch (c.name()) {
            case "FIGHTER" -> start.add("a fighting style");
            case "ROGUE" -> start.add("2 skills with double bonus");
            case "CLERIC", "DRUID" -> start.add("an order");
            case "WARLOCK" -> start.add("an invocation");
            default -> {}
        }
        out.add(new Trait("You choose", String.join(", ", start) + "."));
        List<Subclass> ways = Content.subclasses(c);
        if (!ways.isEmpty()) out.add(new Trait(ways.size() == 1 ? "Subclass" : "Subclasses", ways.stream().map(Subclass::name).collect(Collectors.joining(", ")) + ", from level " + c.getSubclassLevel() + "."));
        for (Feature f : Feature.ofClass(c, ways.size() == 1 ? ways.get(0) : null)) out.add(new Trait("Level " + f.level() + ": " + f.name(), f.description()));
        return out;
    }

    public static List<Trait> spell(SpellDef s) {
        List<Trait> out = new ArrayList<>();
        out.add(new Trait("Cost", s.isCantrip() ? "Free. Cast it as often as you like." : "One level " + s.level() + " spell slot."
                + (s.ritual() ? " Free outside combat, as a ritual." : "")));
        String needs = Materials.text(s);
        if (needs != null) out.add(new Trait("Materials", needs));
        if (s.range() > 0) out.add(new Trait("Range", Math.round(s.range()) + " blocks"));
        if (s.range() > 0 && (s.shape() == SpellDef.Shape.HEAL || s.shape() == SpellDef.Shape.ALLY)) out.add(new Trait("Target", (s.shape() == SpellDef.Shape.HEAL ? "The hurt player" : "The player") + " you look at, or you. Sneak to pick yourself."));
        if (s.radius() > 0) out.add(new Trait("Area", Math.round(s.radius()) + " blocks " + switch (s.shape()) {
            case CONE -> "in front of you";
            case BURST, ZONE -> "around that spot";
            default -> "around you";
        }));
        if (s.save() != null) out.add(new Trait("Save", s.save().getDisplayName() + (s.half() ? ". Half damage on a success." : ". No effect on a success.")));
        if (s.durationTicks() > 0) out.add(new Trait("Lasts", time(s.durationTicks() / 20)));
        if (s.upDice() > 0 && s.level() > 0 && s.sides() > 1) out.add(new Trait("Stronger slot", "+" + s.upDice() + "d" + s.sides() + " for each level above " + s.level() + "."));
        if (s.level() > 0 && s.level() < 9 && !s.isStrongerWithSlot()) out.add(new Trait("Stronger slot", "Makes no difference."));
        if (s.shape() == SpellDef.Shape.SUMMON) out.add(new Trait("Send away", "Sneak and use an empty hand on the creature."));
        if (s.isCantrip() && s.dealsDamage()) out.add(new Trait("Grows", "One more die at levels 5, 11 and 17."));
        if (s.quick()) out.add(new Trait("Quick", "You don't have to wait after another spell."));
        if (s.concentration()) out.add(new Trait("Concentration", "Only one of these at a time. Taking damage can break it."));
        return out;
    }

    private static String time(int seconds) {
        if (seconds < 60) return seconds + " seconds";
        int minutes = seconds / 60;
        return minutes == 1 ? "1 minute" : minutes == 60 ? "1 hour" : minutes + " minutes";
    }

    private static List<Trait> skill(CharacterBuild b, Skill s, boolean expertise) {
        List<Trait> out = new ArrayList<>();
        if (b.clazz != null) {
            int prof = Rules5e.proficiencyBonus(b.level);
            int plain = b.mod(s.getAbility());
            int before = expertise ? plain + prof : plain;
            out.add(new Trait("Your bonus", b.skill(s) != ProficiencyLevel.NONE && !expertise
                    ? signed(plain + prof) : signed(before) + " becomes " + signed(before + prof)));
        }
        out.add(new Trait("In play", (s == Skill.STEALTH ? "Decides whether a rogue's Hide works. " : "") + "Roll it any time with /ttrpg roll " + s.name().toLowerCase(Locale.ROOT) + "."));
        return out;
    }

    /** A word or two for the option's row in a list. */
    public static String tag(Choice.Option option) {
        SpellDef spell = SpellRegistry.get(option.id());
        if (spell != null) return spell.isCantrip() ? "" : "Lv " + spell.level();
        for (Skill s : Skill.values()) if (s.name().equals(option.id())) return s.getAbility().getShortName();
        return "";
    }

    /** The line under the option's name in the detail view. */
    public static String longTag(Choice.Option option) {
        for (Skill s : Skill.values()) if (s.name().equals(option.id())) return "Uses " + s.getAbility().getDisplayName();
        SpellDef spell = SpellRegistry.get(option.id());
        if (spell != null) return spell.isCantrip() ? "Cantrip" : "Level " + spell.level() + " spell";
        for (CharacterClass c : CharacterClass.values()) {
            if (c.name().equals(option.id())) return c.getDifficulty();
        }
        return "";
    }

    /** What the scores add up to, for the ability windows. */
    public static List<Trait> totals(CharacterBuild b) {
        List<Trait> out = new ArrayList<>();
        out.add(new Trait("Hit points", String.valueOf(b.maxHp())));
        out.add(new Trait("Base AC", String.valueOf(Math.max(0, b.mod(Ability.DEX)))));
        Ability main = b.clazz.getPrimaryAbility();
        out.add(new Trait("Attack", signed(b.mod(main) + Rules5e.proficiencyBonus(b.level))));
        if (b.castsSpells()) out.add(new Trait("Spell DC", String.valueOf(8 + b.mod(b.magicAbility()) + Rules5e.proficiencyBonus(b.level))));
        out.add(new Trait("Speed", b.speedFt() + " ft"));
        return out;
    }

    private static String signed(int v) {
        return v >= 0 ? "+" + v : String.valueOf(v);
    }
}
