package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.data.Choice.Option;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.rules.WeaponMastery;
import com.dfwm.ttrpg.spell.SpellRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Lists every decision a character still has or has had to make. The windows are built from this list and the
 * server validates against it, so the two can't disagree.
 */
public final class Choices {
    private static final List<Ability> MENTAL = List.of(Ability.INT, Ability.WIS, Ability.CHA);
    private static final Set<Skill> SCHOLAR = Set.of(Skill.ARCANA, Skill.HISTORY, Skill.INVESTIGATION, Skill.MEDICINE, Skill.NATURE, Skill.RELIGION);

    private Choices() {}

    // --- The three starting picks ---

    public static Choice species() {
        return new Choice("species.", "Choose your species", "Your ancestry and its natural gifts.", 1, 1, false,
                Content.species().values().stream().map(s -> new Option(s.id(), s.name(), s.description(), s.icon())).toList());
    }

    public static Choice background() {
        return new Choice("background.", "Choose your background", "Your life before adventuring: two skills, ability bonuses and a feat.", 1, 1, false,
                Content.backgrounds().values().stream().map(b -> new Option(b.id(), b.name(), b.summary(), b.icon())).toList());
    }

    public static Choice clazz() {
        return new Choice("class.", "Choose your class", "How you fight.", 1, 1, false,
                CharacterClass.values().stream().map(c -> new Option(c.name(), c.getDisplayName(), c.getDescription(), c.getIcon())).toList());
    }

    // --- Follow-up decisions ---

    public static List<Choice> forBuild(CharacterBuild b) {
        List<Choice> out = new ArrayList<>();
        if (b.species != null) addSpecies(b, out);
        if (b.background != null) addBackground(b, out);
        if (b.clazz != null) addClass(b, out);
        for (Perks.ChoicePerk p : b.questions()) out.add(p.choice(b.level));
        return out;
    }

    private static void addSpecies(CharacterBuild b, List<Choice> out) {
        SpeciesDef s = b.species;
        String name = s.name();
        if (s.has("extra_skill")) out.add(skills(b, "species.skill", name + ": extra skill", 1, k -> true));
        if (s.has("extra_feat")) {
            out.add(one("species.feat", name + ": origin feat", "You start with a second origin feat.",
                    OriginFeat.values().stream().filter(f -> b.background == null || b.background.originFeat() != f)
                            .map(f -> new Option(f.name(), f.getDisplayName(), f.getDescription(), f.getIcon())).toList()));
            for (String id : b.picks("species.feat")) {
                OriginFeat feat = OriginFeat.of(id);
                if (feat == OriginFeat.SKILLED) out.add(skills(b, "species.feat_skills", "Skilled: three skills", 3, k -> true));
                addMagicInitiate(b, out, feat, "species.feat_cantrips", "species.feat_spell", "species.feat_ability");
            }
        }
        if (s.has("elven_lineage")) {
            out.add(one("species.lineage", name + ": lineage", "Which elves raised you?", List.of(
                    new Option("HIGH", "High Elf", "Learn one wizard cantrip of your choice. Detect Magic from level 3 and Misty Step from level 5, each free once per Long Rest.", "high_elf"),
                    new Option("WOOD", "Wood Elf", "Move faster and know Druidcraft. Longstrider from level 3 and Pass without Trace from level 5, each free once per Long Rest.", "wood_elf"),
                    new Option("DROW", "Drow", "Know Dancing Lights. Faerie Fire from level 3 and Darkness from level 5, each free once per Long Rest.", "drow"))));
            if (b.picks("species.lineage").contains("HIGH")) {
                out.add(spells(b, "species.elf_cantrip", "High Elf: cantrip", 1, false, Set.of(CharacterClass.WIZARD), 0, 0));
            }
        }
        if (s.has("keen_senses")) out.add(skills(b, "species.skill", name + ": keen senses", 1, k -> k == Skill.INSIGHT || k == Skill.PERCEPTION || k == Skill.SURVIVAL));
        if (s.has("dragon_ancestry")) {
            out.add(one("species.ancestry", name + ": ancestry", "Sets your resistance and your breath.", List.of(
                    new Option("FIRE", "Red, Gold or Brass", "Resist fire and breathe fire.", "dragon_fire"),
                    new Option("COLD", "White or Silver", "Resist cold and breathe frost.", "dragon_cold"),
                    new Option("LIGHTNING", "Blue or Bronze", "Resist lightning and breathe lightning.", "dragon_lightning"),
                    new Option("ACID", "Black or Copper", "Resist acid and breathe acid.", "dragon_acid"),
                    new Option("POISON", "Green", "Resist poison and breathe poison.", "dragon_poison"))));
        }
        if (s.has("fiendish_legacy")) {
            out.add(one("species.legacy", name + ": legacy", "The plane that touched your blood.", List.of(
                    new Option("INFERNAL", "Infernal", "Resist fire. Know Fire Bolt. Hellish Rebuke from level 3 and Darkness from level 5, each free once per Long Rest.", "infernal"),
                    new Option("ABYSSAL", "Abyssal", "Resist poison. Know Poison Spray. Ray of Sickness from level 3 and Hold Person from level 5, each free once per Long Rest.", "abyssal"),
                    new Option("CHTHONIC", "Chthonic", "Resist necrotic (wither). Know Chill Touch. False Life from level 3 and Ray of Enfeeblement from level 5, each free once per Long Rest.", "chthonic"))));
        }
        if (s.has("gnomish_lineage")) {
            out.add(one("species.gnome", name + ": lineage", "Which gnomes raised you?", List.of(
                    new Option("FOREST", "Forest Gnome", "Know Minor Illusion, and Speak with Animals, free once per Long Rest.", "forest_gnome"),
                    new Option("ROCK", "Rock Gnome", "Know Mending and Prestidigitation.", "rock_gnome"))));
        }
        if (s.has("giant_ancestry")) {
            out.add(one("species.giant", name + ": giant ancestry", Recovers.SPECIES_TRAITS.mark("The gift of your ancestor. It works a few times per Long Rest. The feature wheel can switch it off and on."), List.of(
                    new Option("CLOUD", "Cloud's Jaunt", "Teleport up to 9 blocks.", "clouds_jaunt"),
                    new Option("FIRE", "Fire's Burn", "Full weapon hits deal 1d10 more fire damage.", "fires_burn"),
                    new Option("FROST", "Frost's Chill", "Full weapon hits deal 1d6 more cold damage and slow.", "frosts_chill"),
                    new Option("HILL", "Hill's Tumble", "Full weapon hits knock the target down.", "hills_tumble"),
                    new Option("STONE", "Stone's Endurance", "Heavy blows deal 1d12 + Constitution less damage.", "stones_endurance"),
                    new Option("STORM", "Storm's Thunder", "Whoever hurts you takes 1d8 thunder damage.", "storms_thunder"))));
        }
    }

    private static void addBackground(CharacterBuild b, List<Choice> out) {
        out.add(new Choice("background.asi", b.background.name() + ": ability bonuses",
                "Place 3 points, at most 2 in one ability.", 3, 2, false,
                b.background.abilityChoices().stream().map(Choices::ability).toList()));
        addMagicInitiate(b, out, b.background.originFeat(), "background.cantrips", "background.spell", "background.ability");
    }

    private static void addMagicInitiate(CharacterBuild b, List<Choice> out, OriginFeat feat, String cantrips, String spell, String ability) {
        CharacterClass from = feat == OriginFeat.MAGIC_INITIATE_CLERIC ? CharacterClass.CLERIC : feat == OriginFeat.MAGIC_INITIATE_WIZARD ? CharacterClass.WIZARD : null;
        if (from == null) return;
        Set<CharacterClass> list = Set.of(from);
        out.add(spells(b, cantrips, feat.getDisplayName() + ": cantrips", 2, false, list, 0, 0));
        out.add(spells(b, spell, feat.getDisplayName() + ": level 1 spell", 1, false, list, 1, 1));
        out.add(one(ability, feat.getDisplayName() + ": casting ability", "These spells use this ability.", MENTAL.stream().map(Choices::ability).toList()));
    }

    private static void addClass(CharacterBuild b, List<Choice> out) {
        CharacterClass c = b.clazz;
        String name = c.getDisplayName();
        out.add(skills(b, "class.skills", name + ": skills", c.getSkillChoiceCount(), c.getSkillChoices()::contains));
        // First, because its features bring questions of their own. Asked even when there is only one
        List<Subclass> ways = Content.subclasses(c);
        if (!ways.isEmpty() && b.level >= c.getSubclassLevel()) {
            out.add(one("class.subclass", name + ": subclass", "The way you follow your class. It brings features of its own.", ways.stream().map(w -> new Option(w.id(), w.name(), w.description(), w.icon())).toList()));
        }
        if (b.has("bonus_proficiencies")) out.add(skills(b, "class.extra_skills", "Lore: three more skills", 3, s -> true));
        if (b.has("primal_knowledge")) out.add(skills(b, "class.extra_skills", "Primal Knowledge: a skill", 1, c.getSkillChoices()::contains));
        if (b.has("fighting_style")) out.add(style(c, "class.style", name + ": fighting style", List.of()));
        if (b.hasStyle("BLESSED") || b.hasStyle("DRUIDIC")) {
            boolean blessed = b.hasStyle("BLESSED");
            out.add(spells(b, "class.style_cantrips", (blessed ? "Blessed" : "Druidic") + " Warrior: cantrips", 2, true, Set.of(blessed ? CharacterClass.CLERIC : CharacterClass.DRUID), 0, 0));
        }
        if (b.has("additional_fighting_style")) out.add(style(c, "class.style2", name + ": second style", b.picks("class.style")));

        int experts = c.expertiseCount(b.level);
        if (experts > 0) {
            boolean scholar = b.has("scholar");
            List<Option> known = Arrays.stream(Skill.values())
                    .filter(s -> b.skill(s) != ProficiencyLevel.NONE && (!scholar || SCHOLAR.contains(s))).map(Choices::skill).toList();
            out.add(new Choice("class.expertise", (scholar ? "Scholar" : name) + ": expertise",
                    "Double your proficiency in skills you already have.", Math.min(experts, known.size()), 1, false, known));
        }
        int masteries = b.masteryCount();
        if (masteries > 0) {
            out.add(new Choice("class.masteries", name + ": weapon masteries", "Full swings with matching weapons gain these effects.", masteries, 1, true,
                    Arrays.stream(WeaponMastery.values()).map(m -> new Option(m.name(), m.getDisplayName() + " (" + m.getWeapons() + ")", m.getDescription(), m.getIcon())).toList()));
        }
        if (b.has("tactical_master")) {
            out.add(new Choice("class.tactical_master", name + ": tactical master", "Weapons whose own trait you haven't learned use this one.", 1, 1, true,
                    Stream.of(WeaponMastery.PUSH, WeaponMastery.SAP, WeaponMastery.SLOW).map(m -> new Option(m.name(), m.getDisplayName(), m.getDescription(), m.getIcon())).toList()));
        }
        if (b.has("cunning_strike")) {
            List<Option> tricks = new ArrayList<>(List.of(
                    new Option("POISON", "Poison", "Costs 1d6. The target is poisoned, unless it resists.", "strike_poison"),
                    new Option("TRIP", "Trip", "Costs 1d6. The target falls, unless it resists.", "strike_trip"),
                    new Option("WITHDRAW", "Withdraw", "Costs 1d6. A burst of speed after the hit.", "strike_withdraw")));
            if (b.has("devious_strikes")) {
                tricks.add(new Option("DAZE", "Daze", "Costs 2d6. The target is weakened, unless it resists.", "strike_daze"));
                tricks.add(new Option("KNOCK_OUT", "Knock Out", "Costs 6d6. The target falls asleep, unless it resists.", "strike_knock_out"));
                tricks.add(new Option("OBSCURE", "Obscure", "Costs 3d6. The target is blinded, unless it resists.", "strike_obscure"));
            }
            out.add(new Choice("class.cunning", name + ": cunning strike", "What your Sneak Attack also does, paid with some of its dice.", b.has("improved_cunning_strike") ? 2 : 1, 1, true, tricks));
        }
        if (b.has("divine_order")) {
            out.add(one("class.order", name + ": divine order", "Your role in the faith.", List.of(
                    new Option("PROTECTOR", "Protector", "Trained in heavy armor.", "protector"),
                    new Option("THAUMATURGE", "Thaumaturge", "One extra cantrip, and add Wisdom to Arcana and Religion.", "thaumaturge"))));
        }
        if (b.has("primal_order")) {
            out.add(one("class.order", name + ": primal order", "Your role in nature.", List.of(
                    new Option("WARDEN", "Warden", "Trained in medium armor.", "warden"),
                    new Option("MAGICIAN", "Magician", "One extra cantrip, and add Wisdom to Arcana and Nature.", "magician"))));
        }
        if (b.has("circle_spells")) {
            out.add(free("class.land", "Circle of the Land: your land", "Your land teaches you spells that are always ready.", List.of(
                    new Option("ARID", "Arid land", "Fire Bolt, Burning Hands and Blur. Later Fireball, Blight and Wall of Stone.", "land_arid"),
                    new Option("POLAR", "Polar land", "Ray of Frost, Fog Cloud and Hold Person. Later Sleet Storm, Ice Storm and Cone of Cold.", "land_polar"),
                    new Option("TEMPERATE", "Temperate land", "Shocking Grasp, Sleep and Misty Step. Later Lightning Bolt and Freedom of Movement.", "land_temperate"),
                    new Option("TROPICAL", "Tropical land", "Acid Splash, Ray of Sickness and Web. Later Stinking Cloud, Polymorph and Insect Plague.", "land_tropical"))));
        }
        if (b.has("hunters_prey")) {
            out.add(free("class.hunter", "Hunter: prey", "How you bring down your prey.", List.of(
                    new Option("COLOSSUS_SLAYER", "Colossus Slayer", "Weapon hits deal 1d8 more to wounded targets, once every {once}.", "colossus_slayer"),
                    new Option("HORDE_BREAKER", "Horde Breaker", "Weapon hits also strike a second enemy beside the target for 1d8, once every {once}.", "horde_breaker"))));
        }
        if (b.has("defensive_tactics")) {
            out.add(free("class.defense_tactic", "Hunter: defense", "How you stay alive.", List.of(
                    new Option("ESCAPE_THE_HORDE", "Escape the Horde", "Take 20% less damage while two or more enemies are close.", "escape_the_horde"),
                    new Option("MULTIATTACK_DEFENSE", "Multiattack Defense", "After a hit, more attacks within {once} have disadvantage.", "multiattack_defense"))));
        }
        if (b.has("blessed_strikes") || b.has("elemental_fury")) {
            boolean cleric = b.has("blessed_strikes");
            out.add(one("class.strikes", cleric ? "Cleric: blessed strikes" : "Druid: elemental fury", "Power up your weapon or your cantrips.", List.of(
                    new Option("STRIKE", cleric ? "Divine Strike" : "Primal Strike", "Weapon hits deal 1d8 more, once every {once}.", cleric ? "divine_strike" : "primal_strike"),
                    new Option("POTENT", "Potent Spellcasting", "Damage cantrips add your Wisdom.", cleric ? "potent_spellcasting" : "primal_spellcasting"))));
        }
        if (b.has("elemental_affinity")) out.add(resistance("Draconic: elemental affinity", "Resist this element, and your spells of it add Charisma to their damage.",
                DamageType.FIRE, DamageType.COLD, DamageType.LIGHTNING, DamageType.ACID, DamageType.POISON));
        if (b.has("fiendish_resilience")) out.add(resistance("Fiend: resilience", "You take half damage from this.",
                DamageType.FIRE, DamageType.COLD, DamageType.LIGHTNING, DamageType.POISON, DamageType.NECROTIC, DamageType.BLUDGEONING));

        if (b.has("metamagic")) {
            out.add(new Choice("class.metamagic", "Sorcerer: metamagic", "Ways to bend your spells. They appear on the feature wheel.", b.level >= 17 ? 6 : b.level >= 10 ? 4 : 2, 1, true,
                    Power.values().stream().filter(Power::isMetamagic).map(p -> new Option(p.name(), p.displayName, p.description, p.icon())).toList()));
        }
        if (b.has("eldritch_invocations")) {
            boolean blade = b.has(Invocation.PACT_OF_THE_BLADE);
            boolean blast = b.cantrips().contains("dfwm_ttrpg:eldritch_blast");
            out.add(new Choice("class.invocations", "Warlock: invocations", "Small powers from your patron.", invocationCount(b.level), 1, true,
                    Arrays.stream(Invocation.values()).filter(i -> i.level <= b.level && (blade || !i.needsBlade()) && (blast || !i.needsBlast())
                                    && (i != Invocation.DEVOURING_BLADE || b.has(Invocation.THIRSTING_BLADE)))
                            .map(i -> new Option(i.name(), i.displayName, i.description, i.icon())).toList()));
        }
        if (b.has(Invocation.LESSONS_OF_THE_FIRST_ONES)) {
            Set<OriginFeat> had = b.feats();
            out.add(one("class.lesson", "Lessons of the First Ones: feat", "One more origin feat.", OriginFeat.values().stream()
                    .filter(f -> f != OriginFeat.MAGIC_INITIATE_CLERIC && f != OriginFeat.MAGIC_INITIATE_WIZARD)
                    .filter(f -> !had.contains(f) || b.chose("class.lesson", f.name())).map(f -> new Option(f.name(), f.getDisplayName(), f.getDescription(), f.getIcon())).toList()));
            if (b.chose("class.lesson", "SKILLED")) out.add(skills(b, "class.lesson_skills", "Skilled: three skills", 3, s -> true));
        }
        if (b.castsSpells()) addSpells(b, out);
        for (int l : c.abilityBonusLevels()) {
            if (b.level < l) break;
            if (l == 19) {
                boolean recall = b.castsSpells() && b.clazz.getCaster() != CharacterClass.Caster.PACT;
                out.add(withFiles(b, "class.boon", "Level 19: epic boon", "A gift beyond mortal power.", Stream.of(
                        new Option("PROWESS", "Boon of Combat Prowess", "Once every {once}, a weak swing hits as hard as a full one.", "boon_prowess"),
                        new Option("TRAVEL", "Boon of Dimensional Travel", "Teleport up to 9 blocks, every {again}.", "blink_steps"),
                        new Option("FATE", "Boon of Fate", Recovers.FEATS.mark("Once per rest, add 2d4 to a failed save."), "boon_fate"),
                        new Option("OFFENSE", "Boon of Irresistible Offense", "Weapon hits ignore half of the target's armor. Critical hits deal much more.", "boon_offense"),
                        new Option("RECALL", "Boon of Spell Recall", "One in four spells of level 1 to 4 costs no slot.", "boon_recall"),
                        new Option("NIGHT", "Boon of the Night Spirit", "In the dark, sneak to turn invisible, and take half damage.", "boon_night"),
                        new Option("SIGHT", "Boon of Truesight", "Monsters nearby glow, even invisible ones, and you see in the dark.", "boon_sight")).filter(o -> recall || !o.id().equals("RECALL")).toList(), OriginFeat.Kind.EPIC_BOON));
                out.add(raise(b, "class.boon", new Choice("level19.asi", "Level 19: ability bonus", "Place 1 point. It may go beyond 20.", 1, 1, false, Arrays.stream(Ability.values()).map(Choices::ability).toList())));
                break;
            }
            String featId = "level" + l + ".feat";
            List<Option> feats = OriginFeat.ofKind(OriginFeat.Kind.GENERAL).stream().filter(f -> b.chose(featId, f.name()) || f.fits(b) && !b.feats().contains(f)).map(OriginFeat::option).toList();
            if (!feats.isEmpty()) {
                List<Option> all = new ArrayList<>(List.of(new Option("ABILITIES", "Ability bonuses", "Place 2 points on your abilities.", "strength")));
                all.addAll(feats);
                out.add(one(featId, "Level " + l + ": feat", "Two ability points, or a feat that brings one.", all));
            }
            out.add(raise(b, featId, new Choice("level" + l + ".asi", "Level " + l + ": ability bonuses", "Place 2 points. Abilities stop at 20.", 2, 2, false,
                    Arrays.stream(Ability.values()).map(Choices::ability).toList())));
        }
    }

    /** With a feat from a file there is one point, for the abilities the feat names. */
    private static Choice raise(CharacterBuild b, String featChoice, Choice usual) {
        OriginFeat feat = b.picks(featChoice).stream().map(OriginFeat::of).filter(Objects::nonNull).findFirst().orElse(null);
        if (feat == null) return usual;
        List<Option> options = feat.abilities().isEmpty() ? usual.options() : feat.abilities().stream().map(Choices::ability).toList();
        return new Choice(usual.id(), feat.getDisplayName() + ": ability bonus", "Place 1 point.", 1, 1, false, options);
    }

    /** Our options, then the feats of a kind that files bring. */
    private static Choice withFiles(CharacterBuild b, String id, String title, String help, List<Option> ours, OriginFeat.Kind kind) {
        List<Option> all = new ArrayList<>(ours);
        for (OriginFeat f : OriginFeat.ofKind(kind)) if (f.fits(b)) all.add(f.option());
        return one(id, title, help, all);
    }

    private static void addSpells(CharacterBuild b, List<Choice> out) {
        CharacterClass c = b.clazz;
        String name = c.getDisplayName();
        Set<CharacterClass> own = b.spellLists();
        int cantrips = b.cantripCount() + (b.hasOrder("THAUMATURGE") || b.hasOrder("MAGICIAN") ? 1 : 0);
        if (cantrips > 0) out.add(spells(b, "class.cantrips", name + ": cantrips", cantrips, true, own, 0, 0));
        Set<CharacterClass> lists = b.has("magical_secrets") ? Set.of(c, CharacterClass.CLERIC, CharacterClass.DRUID, CharacterClass.WIZARD) : own;
        int top = b.maxSpellLevel();
        if (b.usesSpellbook()) {
            Choice all = spells(b, "class.spellbook", name + ": spellbook", 6 + 2 * (b.level - 1), false, own, 1, top);
            out.add(new Choice(all.id(), all.title(), "You learn these for good, and prepare your spells from them.", all.count(), 1, false, all.options()));
        }
        out.add(fromBook(b, spells(b, "class.spells", name + ": prepared spells", b.preparedCount(), true, lists, 1, top)));
        if (b.has("magical_discoveries")) {
            out.add(spells(b, "class.secrets", "Lore: magical discoveries", 2, true, Set.of(CharacterClass.CLERIC, CharacterClass.DRUID, CharacterClass.WIZARD), 1, top));
        }
        if (b.has(Invocation.PACT_OF_THE_TOME)) {
            out.add(spells(b, "class.tome", "Book of Shadows: cantrips", 3, true, others(c), 0, 0));
        }
        for (int l = 6; l <= 9; l++) {
            if (b.has("mystic_arcanum") && b.level >= l * 2 - 1) out.add(spells(b, "class.arcanum" + l, "Mystic Arcanum: level " + l + " spell", 1, false, own, l, l));
        }
        if (b.has("spell_mastery")) {
            out.add(fromBook(b, spells(b, "class.mastery1", name + ": level 1 mastery", 1, true, own, 1, 1)));
            out.add(fromBook(b, spells(b, "class.mastery2", name + ": level 2 mastery", 1, true, own, 2, 2)));
        }
        if (b.has("signature_spells")) out.add(spells(b, "class.signature", "Signature Spells: level 3", 2, false, own, 3, 3));
    }

    /** With a spellbook, only what is written in it. */
    private static Choice fromBook(CharacterBuild b, Choice c) {
        if (!b.usesSpellbook()) return c;
        Set<String> book = b.spellbook();
        List<Option> options = c.options().stream().filter(o -> book.contains(o.id())).toList();
        return new Choice(c.id(), c.title(), c.id().equals("class.spells") ? "From your spellbook. Change them any time outside combat." : c.help(), Math.min(c.count(), options.size()), 1, c.redoable(), options);
    }

    private static Set<CharacterClass> others(CharacterClass c) {
        Set<CharacterClass> out = new HashSet<>(CharacterClass.values());
        out.remove(c);
        return out;
    }

    private static int invocationCount(int level) {
        return level >= 18 ? 10 : level >= 15 ? 9 : level >= 12 ? 8 : level >= 9 ? 7 : level >= 7 ? 6 : level >= 5 ? 5 : level >= 2 ? 3 : 1;
    }

    private static Choice style(CharacterClass c, String id, String title, List<String> taken) {
        List<Option> all = new ArrayList<>(List.of(
                new Option("DEFENSE", "Defense", "+1 AC while wearing armor.", "defense"),
                new Option("GREAT_WEAPON", "Great Weapon Fighting", "+2 damage with a melee weapon while your other hand is empty.", "great_weapon"),
                new Option("ARCHERY", "Archery", "+2 damage with bows and crossbows.", "archery"),
                new Option("TWO_WEAPON", "Two-Weapon Fighting", "+2 damage with a weapon in each hand.", "two_weapon")));
        for (OriginFeat f : OriginFeat.ofKind(OriginFeat.Kind.FIGHTING_STYLE)) all.add(f.option());
        if (c == CharacterClass.PALADIN) all.add(new Option("BLESSED", "Blessed Warrior", "Two cleric cantrips.", "blessed_warrior"));
        if (c == CharacterClass.RANGER) all.add(new Option("DRUIDIC", "Druidic Warrior", "Two druid cantrips.", "druidic_warrior"));
        return new Choice(id, title, "Your trained way of fighting.", 1, 1, true, all.stream().filter(o -> !taken.contains(o.id())).toList());
    }

    private static Choice resistance(String title, String help, DamageType... types) {
        return one("class.resistance", title, help, Arrays.stream(types)
                .map(t -> new Option(t.name(), t.getDisplayName(), t == DamageType.BLUDGEONING ? "Half damage from falls and explosions." : "Half damage from " + t.getDisplayName().toLowerCase(Locale.ROOT) + ".", "resist_" + t.getId())).toList());
    }

    // --- Checking a build ---

    public static List<Choice> missing(CharacterBuild b) {
        return forBuild(b).stream().filter(c -> !c.isComplete(b.picks(c.id()))).toList();
    }

    public static Choice find(CharacterBuild b, String id) {
        for (Choice c : forBuild(b)) if (c.id().equals(id)) return c;
        return null;
    }

    /** Drops picks that no longer apply, for example skills a new background already grants. */
    public static void prune(CharacterBuild b) {
        boolean changed = true;
        while (changed) {
            changed = false;
            Set<String> live = new HashSet<>();
            for (Choice c : forBuild(b)) {
                live.add(c.id());
                List<String> before = b.picks(c.id());
                List<String> kept = new ArrayList<>();
                for (String p : before) {
                    kept.add(p);
                    if (!c.allows(kept)) kept.remove(kept.size() - 1);
                }
                if (kept.size() != before.size()) {
                    b.setPicks(c.id(), kept);
                    changed = true;
                    break; // later choices depend on earlier ones, so look again from the top
                }
            }
            if (changed) continue;
            for (String id : b.choiceIdsWithPicks()) {
                if (!live.contains(id)) {
                    b.setPicks(id, List.of());
                    changed = true;
                }
            }
        }
    }

    /** Whether a client may create exactly this character. */
    public static boolean isLegalNewCharacter(CharacterBuild b) {
        if (b.species == null || b.background == null || b.clazz == null || b.level != 1 || !b.learned().isEmpty()) return false;
        if (!isPointBuyLegal(b.scores) || !missing(b).isEmpty()) return false;
        Set<String> live = new HashSet<>();
        for (Choice c : forBuild(b)) live.add(c.id());
        return live.containsAll(b.choiceIdsWithPicks());
    }

    public static int pointsLeft(int[] scores) {
        int left = Ability.POINT_BUY_BUDGET;
        for (int s : scores) left -= Ability.pointBuyCost(s);
        return left;
    }

    private static boolean isPointBuyLegal(int[] scores) {
        for (int s : scores) if (Ability.pointBuyCost(s) < 0) return false;
        return pointsLeft(scores) >= 0;
    }

    // --- Option builders ---

    /** Like {@link #one}, but may be changed later, out of combat. */
    private static Choice free(String id, String title, String help, List<Option> options) {
        return new Choice(id, title, help, 1, 1, true, options);
    }

    private static Choice one(String id, String title, String help, List<Option> options) {
        return new Choice(id, title, help, 1, 1, false, options);
    }

    private static Option ability(Ability a) {
        return new Option(a.name(), a.getDisplayName(), a.getSummary(), a.getDisplayName().toLowerCase(Locale.ROOT));
    }

    private static Option skill(Skill s) {
        return new Option(s.name(), s.getDisplayName(), s.getDescription(), s.getIcon());
    }

    /** Skills the character doesn't already have from somewhere else. */
    private static Choice skills(CharacterBuild b, String id, String title, int count, Predicate<Skill> allowed) {
        List<String> own = b.picks(id);
        List<Option> options = Arrays.stream(Skill.values()).filter(allowed)
                .filter(s -> b.skill(s) == ProficiencyLevel.NONE || own.contains(s.name()) && !grantedElsewhere(b, id, s))
                .map(Choices::skill).toList();
        return new Choice(id, title, "Skills you already have are not shown.", Math.min(count, options.size()), 1, false, options);
    }

    private static boolean grantedElsewhere(CharacterBuild b, String id, Skill s) {
        if (b.background != null && b.background.skills().contains(s)) return true;
        for (String other : CharacterBuild.SKILL_CHOICES) {
            if (other.equals(id)) return false; // the earlier choice keeps it
            if (b.picks(other).contains(s.name())) return true;
        }
        return false;
    }

    private static Choice spells(CharacterBuild b, String id, String title, int count, boolean redoable, Set<CharacterClass> lists, int min, int max) {
        Set<String> taken = new HashSet<>();
        boolean upgrade = id.startsWith("class.mastery") || id.equals("class.signature"); // these improve spells that may already be known
        if (!upgrade) {
            taken.addAll(b.granted());
            if (id.equals("class.spellbook")) taken.addAll(b.learned());
            for (String other : List.of("species.elf_cantrip", "background.cantrips", "background.spell", "species.feat_cantrips", "species.feat_spell", "class.cantrips", "class.style_cantrips", "class.spells")) {
                if (other.equals(id) || other.equals("class.spells") && id.equals("class.spellbook")) break; // the earlier choice keeps a spell
                taken.addAll(b.picks(other));
            }
        }
        List<Option> options = SpellRegistry.forClasses(lists, min, max).stream().filter(s -> !taken.contains(s.id()))
                .map(s -> new Option(s.id(), min != max ? s.name() + " (level " + s.level() + ")" : s.name(), s.description(), s.shortId())).toList();
        String help = redoable ? "Change them any time outside combat." : "Spells you already know are not shown.";
        return new Choice(id, title, help, Math.min(count, options.size()), 1, redoable, options);
    }
}
