package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.Rules5e;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A passive or active trait a character has. Only lists what the mod really does. Level 0 means it isn't from the class.
 *
 * @param id    what our code asks for with {@link CharacterBuild#has}; a file that uses one of our ids gets our behaviour
 * @param perks what it does through files
 */
public record Feature(int level, String id, String name, String description, String icon, List<Perk> perks) {
    private static final Map<String, List<Feature>> OURS = new HashMap<>();
    private static final Map<String, Feature> BY_ID = new HashMap<>();

    static {
        for (CharacterClass c : CharacterClass.values()) {
            List<Feature> all = write(c);
            OURS.put(c.name(), all);
            for (Feature f : all) BY_ID.putIfAbsent(f.id, f);
        }
    }

    Feature(int level, String name, String description, String icon) {
        this(level, icon, name, description, icon, List.of());
    }

    /** What our own classes do, before files change it. Empty for a class from an addon. */
    static List<Feature> ourClass(CharacterClass c) {
        return OURS.getOrDefault(c.name(), List.of());
    }

    /** One of our class features by id, or null. */
    static Feature ours(String id) {
        return BY_ID.get(id);
    }

    /** The choices whose answers are traits of their own. */
    private static final Set<String> TRAITS = Set.of("species.lineage", "species.ancestry", "species.legacy", "class.style", "class.style2", "class.order", "class.land", "class.hunter",
            "class.defense_tactic", "class.strikes", "class.resistance", "class.metamagic", "class.invocations", "class.masteries", "species.gnome", "species.giant", "class.tactical_master", "class.cunning", "class.boon");

    public static List<Feature> of(CharacterBuild b) {
        List<Feature> out = new ArrayList<>();
        for (Feature f : b.features()) out.add(new Feature(f.level, f.id, f.name, f.description + Tuning.note(f.id), f.icon, f.perks));
        out.add(new Feature(0, b.species.name(), b.species.description(), b.species.icon()));
        for (OriginFeat f : b.feats()) out.add(new Feature(0, f.getDisplayName(), f.getDescription(), f.getIcon()));
        for (Choice c : Choices.forBuild(b)) {
            if (TRAITS.contains(c.id()) || c.id().contains(".file_")) {
                for (String id : b.picks(c.id())) {
                    Choice.Option o = c.option(id);
                    if (o != null && OriginFeat.of(id) == null) out.add(new Feature(0, o.name(), o.description(), o.icon()));
                }
            }
        }
        return out;
    }

    /** Everything a class and one of its subclasses bring over 20 levels. @param subclass or null */
    public static List<Feature> ofClass(CharacterClass clazz, Subclass subclass) {
        List<Feature> out = new ArrayList<>(Content.features(clazz));
        if (subclass != null) out.addAll(subclass.features());
        out.sort(Comparator.comparingInt(Feature::level));
        return out;
    }

    private static List<Feature> write(CharacterClass clazz) {
        return switch (clazz.name()) {
            case "BARBARIAN" -> List.of(
                    new Feature(1, "Rage", "For a minute take half damage from attacks and hit harder. You can't cast spells.", "rage"),
                    new Feature(1, "Unarmored Defense", "Without armor you add Constitution to your AC. A shield is fine.", "unarmored_defense"),
                    new Feature(2, "Reckless Attack", "For {turn} your melee hits have advantage, but so do attacks on you.", "reckless_attack"),
                    new Feature(2, "Danger Sense", "Explosions deal half damage if you dodge, and your Dexterity saves have advantage.", "danger_sense"),
                    new Feature(3, "Primal Knowledge", "One more skill.", "primal_knowledge"),
                    new Feature(5, "Extra Attack", "+35% attack speed.", "extra_attack"),
                    new Feature(5, "Fast Movement", "Move a third faster, unless you wear heavy armor.", "fast_movement"),
                    new Feature(7, "Instinctive Pounce", "A burst of speed when you start to rage.", "instinctive_pounce"),
                    new Feature(7, "Feral Instinct", "Your first hit on an unhurt creature has advantage.", "feral_instinct"),
                    new Feature(9, "Brutal Strike", "Reckless hits deal 1d10 more and slow the target, once every {once}.", "brutal_strike"),
                    new Feature(11, "Relentless Rage", "If you would fall while raging, you may stay up with twice your level in hit points.", "relentless_rage"),
                    new Feature(13, "Improved Brutal Strike", "Brutal Strike also weakens the target.", "improved_brutal_strike"),
                    new Feature(15, "Persistent Rage", "Your rage lasts 10 minutes. Once per Long Rest, running out of rages refills them.", "persistent_rage"),
                    new Feature(17, "greater_brutal_strike", "Greater Brutal Strike", "Brutal Strike deals 2d10 and throws the target back.", "improved_brutal_strike", List.of()),
                    new Feature(18, "Indomitable Might", "Your Strength saves never come out lower than your Strength.", "indomitable_might"),
                    new Feature(20, "Primal Champion", "+4 Strength and Constitution, beyond the limit of 20.", "primal_champion"));
            case "BARD" -> List.of(
                    new Feature(1, "Bardic Inspiration", "Give an ally or yourself a die for the next weapon hit or failed save.", "bardic_inspiration"),
                    new Feature(1, "Bard Spellcasting", "Cast bard spells with Charisma.", "bard_spellcasting"),
                    new Feature(2, "Bard Expertise", "Double skill bonus in two skills, four from level 9.", "bard_expertise"),
                    new Feature(2, "Jack of All Trades", "Half your training bonus on every skill you don't know.", "jack_of_all_trades"),
                    new Feature(5, "Font of Inspiration", "Your inspirations also return on a Short Rest, and a spell slot pays for one when they are gone.", "font_of_inspiration"),
                    new Feature(7, "Countercharm", "Every 6 seconds, fear, charm and nausea leave you and allies nearby.", "countercharm"),
                    new Feature(10, "Magical Secrets", "Prepare spells of clerics, druids and wizards too.", "magical_secrets"),
                    new Feature(18, "Superior Inspiration", "In a fight you always have two inspirations, at least once a minute.", "superior_inspiration"),
                    new Feature(20, "Words of Creation", "Power Word Heal and Power Word Kill are always ready.", "words_of_creation"));
            case "CLERIC" -> List.of(
                    new Feature(1, "Cleric Spellcasting", "Cast cleric spells with Wisdom.", "cleric_spellcasting"),
                    new Feature(1, "divine_order", "Divine Order", "Trained in heavy armor, or in more magic.", "thaumaturge", List.of()),
                    new Feature(2, "Channel Divinity", "Divine Spark heals or harms. Turn Undead makes undead flee.", "channel_divinity"),
                    new Feature(5, "Sear Undead", "Turned undead also take radiant damage.", "sear_undead"),
                    new Feature(7, "Blessed Strikes", "Stronger weapon hits or cantrips, your choice.", "blessed_strikes"),
                    new Feature(10, "Divine Intervention", "Once per Long Rest, cast a spell without a slot.", "divine_intervention"),
                    new Feature(14, "Improved Blessed Strikes", "Divine Strike deals 2d8. Potent cantrips also give you temporary hit points.", "improved_blessed_strikes"),
                    new Feature(20, "Greater Intervention", "Divine Intervention works for spells of any level.", "greater_intervention"));
            case "DRUID" -> List.of(
                    new Feature(1, "Druid Spellcasting", "Cast druid spells with Wisdom.", "druid_spellcasting"),
                    new Feature(1, "Primal Order", "Trained in armor, or in more magic.", "primal_order"),
                    new Feature(2, "Wild Shape", "Turn into a wolf or a bear. A bird from level 8.", "wild_shape"),
                    new Feature(5, "Wild Resurgence", "A spell slot pays for a Wild Shape when they are gone.", "wild_resurgence"),
                    new Feature(7, "Elemental Fury", "Stronger weapon hits or cantrips, your choice.", "elemental_fury"),
                    new Feature(15, "Improved Elemental Fury", "Primal Strike deals 2d8. Potent cantrips reach twice as far.", "improved_elemental_fury"),
                    new Feature(18, "Beast Spells", "Cast spells in animal shape.", "beast_spells"),
                    new Feature(20, "Archdruid", "When you have no Wild Shape left, one returns every minute.", "archdruid"));
            case "FIGHTER" -> List.of(
                    new Feature(1, "Second Wind", "Heal 1d10 + your level.", "second_wind"),
                    new Feature(1, "Fighting Style", "A trained way of fighting. A second one at level 7.", "fighting_style"),
                    new Feature(2, "Action Surge", "Attack 50% faster for {turn}.", "action_surge"),
                    new Feature(5, "Extra Attack", "+35% attack speed.", "extra_attack"),
                    new Feature(5, "Tactical Shift", "Second Wind also makes you faster for a moment.", "tactical_shift"),
                    new Feature(9, "Indomitable", "A failed save is rolled again with your level added. Limited uses per Long Rest.", "indomitable"),
                    new Feature(9, "Tactical Master", "Weapons whose trait you haven't learned push, sap or slow.", "tactical_master"),
                    new Feature(11, "Two Extra Attacks", "+75% attack speed in all.", "two_extra_attacks"),
                    new Feature(13, "Studied Attacks", "After a weak swing, your next full hit has advantage.", "studied_attacks"),
                    new Feature(20, "Three Extra Attacks", "+120% attack speed in all.", "three_extra_attacks"));
            case "MONK" -> List.of(
                    new Feature(1, "Martial Arts", "Bare hands deal 1d6 + Dexterity and strike faster. The die grows to 1d12.", "martial_arts"),
                    new Feature(1, "Mindful Defense", "Without armor or shield you add Wisdom to your AC.", "mindful_defense"),
                    new Feature(2, "Monk's Focus", "Points for Flurry of Blows, Patient Defense and Step of the Wind. A Short Rest restores them.", "monks_focus"),
                    new Feature(2, "Unarmored Movement", "Move faster without armor. It grows with your level.", "unarmored_movement"),
                    new Feature(2, "Uncanny Metabolism", "Once per Long Rest, running out of focus refills it and heals you.", "uncanny_metabolism"),
                    new Feature(3, "Deflect Attacks", "One weapon or arrow hit every {once} deals 1d10 + Dexterity + your level less.", "deflect_attacks"),
                    new Feature(4, "Slow Fall", "Falls hurt far less.", "slow_fall"),
                    new Feature(5, "Extra Attack", "+35% attack speed, and bare hands hit 35% harder.", "extra_attack"),
                    new Feature(5, "Stunning Strike", "Spend focus so your next hit stuns. Bosses and targets that resist are slowed instead, and your next hit on them has advantage.", "stunning_strike"),
                    new Feature(6, "Empowered Strikes", "Bare-handed hits ignore half of the target's armor.", "empowered_strikes"),
                    new Feature(7, "Evasion", "Dodge explosions completely, or take half when you fail.", "evasion"),
                    new Feature(9, "Acrobatic Movement", "Climb walls.", "acrobatic_movement"),
                    new Feature(10, "Heightened Focus", "Flurry of Blows adds your martial arts die twice, and Patient Defense gives temporary hit points.", "heightened_focus"),
                    new Feature(10, "Self-Restoration", "Poison, blindness and nausea leave you within seconds.", "self_restoration"),
                    new Feature(13, "Deflect Energy", "Deflect Attacks also works against magic.", "deflect_energy"),
                    new Feature(14, "Disciplined Survivor", "Trained in every saving throw. A failed one costs a focus point to roll again.", "disciplined_survivor"),
                    new Feature(15, "Perfect Focus", "In combat, focus returns to 4 points every 30 seconds.", "perfect_focus"),
                    new Feature(18, "Superior Defense", "Spend 3 focus to take half damage for a minute.", "superior_defense"),
                    new Feature(20, "Body and Mind", "+4 Dexterity and Wisdom, beyond the limit of 20.", "body_and_mind"));
            case "PALADIN" -> List.of(
                    new Feature(1, "Lay On Hands", "A pool of 5 healing per level for you and allies.", "lay_on_hands"),
                    new Feature(1, "Paladin Spellcasting", "Cast paladin spells with Charisma.", "paladin_spellcasting"),
                    new Feature(2, "Paladin's Smite", "Divine Smite is always ready, once per Long Rest for free.", "paladins_smite"),
                    new Feature(2, "Fighting Style", "A trained way of fighting.", "fighting_style"),
                    new Feature(3, "Divine Sense", "Undead and fiends nearby glow through walls.", "divine_sense"),
                    new Feature(5, "Extra Attack", "+35% attack speed.", "extra_attack"),
                    new Feature(5, "Faithful Steed", "Find Steed is always ready, once per Long Rest for free.", "faithful_steed"),
                    new Feature(6, "Aura of Protection", "You and allies within 4 blocks add your Charisma to saves.", "aura_of_protection"),
                    new Feature(9, "Abjure Foes", "Make enemies nearby run in fear.", "abjure_foes"),
                    new Feature(10, "Aura of Courage", "Nothing frightens you: blindness and darkness don't stay on you and allies nearby.", "aura_of_courage"),
                    new Feature(11, "Radiant Strikes", "Every melee hit deals 1d8 more radiant damage.", "radiant_strikes"),
                    new Feature(14, "Restoring Touch", "Lay On Hands ends every harmful effect.", "restoring_touch"),
                    new Feature(18, "Aura Expansion", "Your auras reach 10 blocks.", "aura_expansion"));
            case "RANGER" -> List.of(
                    new Feature(1, "Ranger Spellcasting", "Cast ranger spells with Wisdom.", "ranger_spellcasting"),
                    new Feature(1, "Favored Enemy", "Hunter's Mark is always ready, with free castings each Long Rest.", "favored_enemy"),
                    new Feature(2, "Deft Explorer", "Double skill bonus in one skill, three from level 9.", "deft_explorer"),
                    new Feature(2, "Fighting Style", "A trained way of fighting.", "fighting_style"),
                    new Feature(5, "Extra Attack", "+35% attack speed.", "extra_attack"),
                    new Feature(6, "Roving", "Move a third faster, climb walls and swim faster.", "roving"),
                    new Feature(10, "Tireless", "Temporary hit points a few times per Long Rest. Short Rests cure exhaustion.", "tireless"),
                    new Feature(13, "Relentless Hunter", "Damage can't end your Hunter's Mark.", "relentless_hunter"),
                    new Feature(14, "Nature's Veil", "Turn invisible for a moment.", "natures_veil"),
                    new Feature(17, "Precise Hunter", "Hits on your marked target have advantage.", "precise_hunter"),
                    new Feature(18, "Feral Senses", "Enemies nearby glow, even hidden ones.", "feral_senses"),
                    new Feature(20, "Foe Slayer", "Hunter's Mark deals 1d10 instead of 1d6.", "foe_slayer"));
            case "ROGUE" -> List.of(
                    new Feature(1, "Sneak Attack", "With bows, crossbows and swords that aren't heavy: extra d6s with advantage, from behind, or when the target has someone else to deal with. One more d6 every 2 levels. All dice once every {once}, half of them in between.", "sneak_attack"),
                    new Feature(1, "Rogue Expertise", "Double skill bonus in two skills, four from level 6.", "rogue_expertise"),
                    new Feature(2, "Cunning Action", "Dash, or hide from enemies. Both share one wait of {again}.", "cunning_action"),
                    new Feature(3, "Steady Aim", "Slow down a moment, and your weapon hits have advantage for {burst}. That is what Sneak Attack needs.", "steady_aim"),
                    new Feature(5, "Cunning Strike", "Sneak Attack can also poison, trip, or speed you away, for one of its dice.", "cunning_strike"),
                    new Feature(5, "Uncanny Dodge", "Halve one hit every {again}.", "uncanny_dodge"),
                    new Feature(7, "Evasion", "Dodge explosions completely, or take half when you fail.", "evasion"),
                    new Feature(7, "Reliable Talent", "Rolls of 9 or lower count as 10 on skills you know.", "reliable_talent"),
                    new Feature(11, "Improved Cunning Strike", "Two tricks at once.", "improved_cunning_strike"),
                    new Feature(14, "Devious Strikes", "Three stronger tricks: daze, knock out and blind.", "devious_strikes"),
                    new Feature(15, "Slippery Mind", "Trained in Wisdom and Charisma saves.", "slippery_mind"),
                    new Feature(18, "Elusive", "You are hard to pin down: attacks on you never have advantage.", "elusive"),
                    new Feature(20, "Stroke of Luck", "Turn your next hit into a critical hit.", "stroke_of_luck"));
            case "SORCERER" -> List.of(
                    new Feature(1, "Sorcerer Spellcasting", "Cast sorcerer spells with Charisma.", "sorcerer_spellcasting"),
                    new Feature(1, "Innate Sorcery", "For a minute your spells hit harder and are harder to resist.", "innate_sorcery"),
                    new Feature(2, "Font of Magic", "Sorcery points. Turn them into spell slots, or slots into points.", "font_of_magic"),
                    new Feature(2, "Metamagic", "Spend points to bend your spells.", "metamagic"),
                    new Feature(5, "Sorcerous Restoration", "Once per Long Rest, a Short Rest returns half your level in sorcery points.", "sorcerous_restoration"),
                    new Feature(7, "Sorcery Incarnate", "When Innate Sorcery is used up, 2 sorcery points start it again. While it lasts, two metamagics work on one spell.", "sorcery_incarnate"),
                    new Feature(20, "Arcane Apotheosis", "Metamagic is free during Innate Sorcery.", "arcane_apotheosis"));
            case "WARLOCK" -> List.of(
                    new Feature(1, "Eldritch Invocations", "Small powers of your choice. You learn more as you level.", "eldritch_invocations"),
                    new Feature(1, "Pact Magic", "Few spell slots, always of your highest level. A Short Rest brings them back.", "pact_magic"),
                    new Feature(2, "Magical Cunning", "Regain half your spell slots once per Long Rest.", "magical_cunning"),
                    new Feature(11, "Mystic Arcanum", "One level 6 spell per Long Rest without a slot. Level 7, 8 and 9 follow.", "mystic_arcanum"),
                    new Feature(20, "Eldritch Master", "Magical Cunning restores all spell slots.", "eldritch_master"));
            case "WIZARD" -> List.of(
                    new Feature(1, "Wizard Spellcasting", "Cast wizard spells with Intelligence.", "wizard_spellcasting"),
                    new Feature(1, "Spellbook", "{spellbook}", "spellbook"),
                    new Feature(1, "Arcane Recovery", "Regain some spell slots once per Long Rest.", "arcane_recovery"),
                    new Feature(2, "Scholar", "Double skill bonus in one field of study.", "scholar"),
                    new Feature(18, "Spell Mastery", "Cast one level 1 and one level 2 spell as often as you like.", "spell_mastery"),
                    new Feature(20, "Signature Spells", "Two level 3 spells for free, once per rest each.", "signature_spells"));
            default -> List.of();
        };
    }

    /** What reaching this level brings, for the level-up window. */
    public static List<Feature> gainedAt(CharacterBuild now, int newLevel) {
        CharacterBuild next = now.copy();
        next.level = newLevel;
        List<Feature> out = new ArrayList<>();
        out.add(new Feature(newLevel, "+" + (next.maxHp() - now.maxHp()) + " maximum HP", now.maxHp() + " becomes " + next.maxHp() + ".", "max_hp"));
        if (Rules5e.proficiencyBonus(newLevel) > Rules5e.proficiencyBonus(now.level)) {
            out.add(new Feature(newLevel, "Proficiency bonus +" + Rules5e.proficiencyBonus(newLevel), "Better skills, saves and spell difficulty.", "proficiency"));
        }
        for (Feature f : ofClass(now.clazz, now.subclass())) if (f.level() == newLevel) out.add(f);
        for (Feature f : now.species.features()) if (f.level() == newLevel) out.add(f);
        int top = now.clazz.maxSpellLevel(newLevel);
        if (top > now.clazz.maxSpellLevel(now.level)) {
            out.add(new Feature(newLevel, "Level " + top + " spells", "You can now prepare stronger spells.", Feature.ours(now.clazz.getIcon() + "_spellcasting") == null ? "wizard_spellcasting" : now.clazz.getIcon() + "_spellcasting"));
        }
        Choices.prune(next);
        for (Choice c : Choices.forBuild(next)) {
            int more = c.count() - next.picks(c.id()).size();
            if (more > 0) out.add(new Feature(newLevel, "Pick " + more + ": " + c.title().substring(c.title().indexOf(':') + 2), "You choose right after levelling up.", "pick"));
        }
        return out;
    }
}
