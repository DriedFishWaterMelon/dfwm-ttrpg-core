package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentTest {
    private static final String MOONBLADE = """
            {"class": "fighter", "name": "Moonblade", "features": [
              {"level": 3, "id": "moonlight", "name": "Moonlight", "effects": [
                {"type": "critical_range", "from": 18},
                {"type": "resistance", "damage": "cold"},
                {"type": "spells", "spells": {"3": ["test:moon_dart"], "9": ["fireball"]}, "free": true},
                {"type": "power", "name": "Moon Step", "uses": "wis", "returns": "short_rest", "seconds": 6}]},
              {"level": 3, "id": "sneak_attack"},
              {"level": 7, "id": "phase", "name": "Phase", "effects": [
                {"type": "choice", "title": "your phase", "options": [
                  {"id": "full", "name": "Full moon", "effects": [{"type": "hit_points", "per_level": 2}]},
                  {"id": "new", "name": "New moon", "effects": [{"type": "skills", "skills": "stealth"}]}]}]}]}""";
    private static final String DART = """
            {"name": "Moon Dart", "level": 1, "shape": "bolt", "classes": ["wizard", "test:witch"], "dice": "3d6+2", "damage": "radiant", "save": "dex", "half_on_save": true}""";
    private static final String WITCH = """
            {"name": "Witch", "main_ability": "wis", "magic_ability": "wis", "spell_slots": "full", "saves": ["wis", "cha"], "skills": ["arcana", "nature", "insight"],
             "suggested_scores": [8, 14, 13, 12, 15, 10], "cantrips": {"1": 2, "10": 3}, "spell_lists": ["druid"],
             "features": [{"level": 1, "id": "brew", "name": "Brew", "effects": [{"type": "power", "uses": "2", "heal": "1d4+wis"}]}]}""";

    @AfterEach
    void backToNormal() {
        Content.reset();
    }

    private static CharacterBuild character(String clazz, String species, int level) {
        CharacterBuild b = new CharacterBuild();
        b.species = Content.species().get(species);
        b.background = Content.backgrounds().get("dfwm_ttrpg:sage");
        b.clazz = CharacterClass.byId(clazz);
        b.level = level;
        return b;
    }

    /** What the wheel says about a spell is what it rolls. */
    @Test
    void aStrongerSlotShowsItsDice() {
        assertEquals("5d6", dice("burning_hands", 3, 1));
        assertEquals("3d6", dice("burning_hands", 1, 20));
        assertEquals("8d6", dice("scorching_ray", 3, 1));
        assertEquals("4d10", dice("fire_bolt", 0, 17));
        assertEquals("1d10", dice("fire_bolt", 0, 4));
        assertEquals("5d4", dice("magic_missile", 3, 1));
        assertTrue(text("magic_missile", 3, 1).startsWith("5 darts that never miss, 5d4 + 5 damage"));
        assertTrue(text("ice_storm", 6, 1).contains("2d10 + 6d6"));
        assertTrue(text("heal", 7, 1).contains("80 hit points"));
        assertEquals(text("shield", 1, 1), text("shield", 9, 20));
    }

    private static String text(String spell, int slot, int level) {
        return com.dfwm.ttrpg.spell.SpellRegistry.get("dfwm_ttrpg:" + spell).description(slot, level);
    }

    private static String dice(String spell, int slot, int level) {
        var m = java.util.regex.Pattern.compile("\\d+d\\d+").matcher(text(spell, slot, level));
        return m.find() ? m.group() : "";
    }

    private static final String RIDER = """
            {"name": "Rider", "kind": "general", "abilities": ["str", "dex"], "needs": {"score": ["str"], "armor": "light"}, "effects": [
              {"type": "saves", "saves": "int"}, {"type": "armor_training", "armor": "heavy", "shields": true}, {"type": "expertise", "skills": ["arcana", "stealth"]}]}""";

    @Test
    void aFeatCanStandInForAbilityBonuses() {
        Content.loadWith(Map.of("feats", Map.of("test:rider", RIDER, "test:duel", "{\"name\": \"Duel\", \"kind\": \"fighting_style\"}")));
        assertEquals(List.of(), Content.problems());
        CharacterBuild weak = character("fighter", "dfwm_ttrpg:elf", 4);
        weak.scores = new int[] {8, 14, 14, 10, 10, 10};
        assertNull(Choices.find(weak, "level4.feat"), "strength 8 is not enough");
        CharacterBuild b = character("rogue", "dfwm_ttrpg:elf", 4);
        b.scores = new int[] {14, 14, 14, 10, 10, 10};
        assertEquals(2, Choices.find(b, "level4.asi").count());
        assertEquals(CharacterClass.Armor.LIGHT, b.armor());
        b.setPicks("level4.feat", List.of("test:rider"));
        Choice point = Choices.find(b, "level4.asi");
        assertEquals(1, point.count());
        assertEquals(2, point.options().size());
        b.setPicks("level4.asi", List.of("STR"));
        assertEquals(15, b.score(com.dfwm.ttrpg.rules.Ability.STR));
        assertEquals(CharacterClass.Armor.HEAVY, b.armor());
        assertTrue(b.usesShields());
        assertTrue(b.has("test:rider"));
        assertEquals(com.dfwm.ttrpg.rules.ProficiencyLevel.EXPERTISE, b.skill(Skill.ARCANA), "trained as a sage, so doubled");
        assertEquals(com.dfwm.ttrpg.rules.ProficiencyLevel.PROFICIENT, b.skill(Skill.STEALTH));
        assertNotNull(Choices.find(character("fighter", "dfwm_ttrpg:elf", 1), "class.style").option("test:duel"));
        assertTrue(OriginFeat.values().stream().noneMatch(f -> f.name().startsWith("test:")), "only origin feats are offered at the start");
    }

    @Test
    void ourOwnFilesHaveNoMistakes() {
        assertEquals(List.of(), Content.problems());
        assertEquals(9, Content.species().size());
        assertEquals(4, Content.backgrounds().size());
        for (CharacterClass c : CharacterClass.values()) assertEquals(1, Content.subclasses(c).size(), c.name());
    }

    @Test
    void aSubclassFromAnAddonIsAChoiceAndItsEffectsWork() {
        Content.loadWith(Map.of("subclasses", Map.of("test:moonblade", MOONBLADE), "spells", Map.of("test:moon_dart", DART)));
        assertEquals(List.of(), Content.problems());
        CharacterBuild b = character("fighter", "dfwm_ttrpg:elf", 2);
        assertTrue(Choices.forBuild(b).stream().noneMatch(c -> c.id().equals("class.subclass")));
        b.level = 7;
        assertTrue(Choices.forBuild(b).stream().anyMatch(c -> c.id().equals("class.subclass")));
        assertTrue(b.has("improved_critical"), "ours until something is picked");
        b.setPicks("class.subclass", List.of("test:moonblade"));
        assertFalse(b.has("improved_critical"));
        assertTrue(b.has("sneak_attack"));
        assertTrue(b.resistances().contains(DamageType.COLD));
        assertTrue(b.granted().contains("test:moon_dart"));
        assertFalse(b.granted().contains("dfwm_ttrpg:fireball"));
        assertTrue(b.freeSpells().contains("test:moon_dart"));
        assertTrue(Power.of(b).stream().anyMatch(p -> p.displayName.equals("Moon Step")));
        int before = b.maxHp();
        b.setPicks("class.file_phase", List.of("full"));
        assertEquals(before + 14, b.maxHp());
        b.setPicks("class.file_phase", List.of("new"));
        assertEquals(before, b.maxHp());
        assertTrue(b.skill(Skill.STEALTH) != com.dfwm.ttrpg.rules.ProficiencyLevel.NONE);
        CharacterSheet s = new CharacterSheet();
        s.create(b);
        assertEquals(18, s.getCritThreshold());
    }

    @Test
    void theOnlySubclassIsStillAskedAndBeforeItsOwnQuestions() {
        for (CharacterClass c : CharacterClass.values()) {
            CharacterBuild b = character(c.id(), "dfwm_ttrpg:human", c.getSubclassLevel() - 1);
            assertTrue(Choices.missing(b).stream().noneMatch(m -> m.id().equals("class.subclass")), c.name());
            b.level++;
            assertTrue(Choices.missing(b).stream().anyMatch(m -> m.id().equals("class.subclass")), c.name());
        }
        List<String> bard = Choices.missing(character("bard", "dfwm_ttrpg:human", 3)).stream().map(Choice::id).toList();
        assertTrue(bard.contains("class.extra_skills") && bard.indexOf("class.subclass") < bard.indexOf("class.extra_skills"), bard.toString());
    }

    /** From before the only subclass was asked. */
    @Test
    void anOlderCharacterKeepsItsPicksUntilTheSubclassIsAnswered() {
        CharacterBuild b = character("druid", "dfwm_ttrpg:human", 5);
        b.setPicks("class.land", List.of("POLAR"));
        CharacterSheet old = new CharacterSheet();
        old.create(b);
        CharacterSheet loaded = new CharacterSheet();
        loaded.loadNbt(old.saveNbt());
        assertEquals(List.of("POLAR"), loaded.build().picks("class.land"));
        assertTrue(loaded.build().has("circle_spells"));
        assertTrue(Choices.missing(loaded.build()).stream().anyMatch(m -> m.id().equals("class.subclass")));
    }

    @Test
    void aClassFromAnAddonCanBePlayed() {
        Content.loadWith(Map.of("classes", Map.of("test:witch", WITCH), "spells", Map.of("test:moon_dart", DART)));
        assertEquals(List.of(), Content.problems());
        CharacterClass witch = CharacterClass.byId("test:witch");
        assertNotNull(witch);
        assertTrue(CharacterClass.values().contains(witch));
        assertEquals(2, witch.cantripCount(9));
        assertEquals(3, witch.cantripCount(10));
        assertTrue(SpellRegistry.forClasses(witch.spellLists(), 1, 1).contains(SpellRegistry.get("test:moon_dart")));
        assertTrue(SpellRegistry.forClasses(witch.spellLists(), 1, 1).contains(SpellRegistry.get("dfwm_ttrpg:entangle")));
        CharacterBuild b = character("test:witch", "dfwm_ttrpg:elf", 20);
        assertFalse(Choices.forBuild(b).isEmpty());
        assertFalse(Feature.of(b).isEmpty());
        assertFalse(Details.clazz(witch).isEmpty());
        for (int l = 2; l <= 20; l++) {
            CharacterBuild at = character("test:witch", "dfwm_ttrpg:elf", l - 1);
            Feature.gainedAt(at, l);
        }
    }

    @Test
    void aBrokenFileIsSkippedAndTheRestStays() {
        Content.loadWith(Map.of("spells", Map.of("test:broken", "{\"name\": \"x\", \"shape\": \"blob\"}", "test:not_json", "{{{", "test:moon_dart", DART),
                "subclasses", Map.of("test:lonely", "{\"class\": \"test:nothing\", \"name\": \"x\"}")));
        assertEquals(3, Content.problems().size(), Content.problems().toString());
        assertTrue(Content.problems().stream().anyMatch(p -> p.contains("test/ttrpg/spells/broken.json") && p.contains("shape")));
        assertNotNull(SpellRegistry.get("test:moon_dart"));
        assertNull(SpellRegistry.get("test:broken"));
    }

    @Test
    void aFileSaysHowASpellBehaves() {
        String zone = "{\"name\": \"x\", \"shape\": \"zone\", \"concentration\": %s, \"model\": \"orb\", \"traits\": [\"movable\", \"slows\"]}";
        Content.loadWith(Map.of("spells", Map.of("test:good", zone.formatted("true"), "test:bad", zone.formatted("false"), "dfwm_ttrpg:moonbeam", "{\"dice\": \"1d4\"}")));
        assertEquals(1, Content.problems().size(), Content.problems().toString());
        assertTrue(Content.problems().get(0).contains("movable"));
        SpellDef good = SpellRegistry.get("test:good");
        assertTrue(good.has(SpellDef.Trait.MOVABLE) && good.has(SpellDef.Trait.SLOWS) && !good.has(SpellDef.Trait.TRAP));
        assertEquals("orb", good.model());
        assertTrue(SpellRegistry.get("dfwm_ttrpg:moonbeam").has(SpellDef.Trait.MOVABLE), "a file that doesn't mention it leaves it alone");
    }

    @Test
    void aFileChangesOnlyWhatItMentions() {
        SpellDef before = SpellRegistry.get("dfwm_ttrpg:fireball");
        Content.loadWith(Map.of("spells", Map.of("dfwm_ttrpg:fireball", "{\"dice\": \"2d6\"}", "dfwm_ttrpg:wish", "{\"remove\": true}"),
                "classes", Map.of("dfwm_ttrpg:wizard", "{\"hit_die\": 8, \"remove_features\": [\"scholar\"]}"),
                "species", Map.of("dfwm_ttrpg:orc", "{\"disabled\": true}")));
        assertEquals(List.of(), Content.problems());
        SpellDef after = SpellRegistry.get("dfwm_ttrpg:fireball");
        assertEquals(2, after.dice());
        assertEquals(before.radius(), after.radius());
        assertEquals(8, before.dice());
        assertNull(SpellRegistry.get("dfwm_ttrpg:wish"));
        assertEquals(8, CharacterClass.WIZARD.getHitDie());
        assertFalse(character("wizard", "dfwm_ttrpg:elf", 5).has("scholar"));
        assertTrue(character("wizard", "dfwm_ttrpg:elf", 5).has("arcane_recovery"));
        assertNull(Content.species().get("dfwm_ttrpg:orc"));
        Content.reset();
        assertEquals(6, CharacterClass.WIZARD.getHitDie());
        assertNotNull(SpellRegistry.get("dfwm_ttrpg:wish"));
    }

    @Test
    void aCharacterOutlivesARemovedAddon() {
        Map<String, Map<String, String>> addon = Map.of("classes", Map.of("test:witch", WITCH));
        Content.loadWith(addon);
        CharacterSheet s = new CharacterSheet();
        s.create(character("test:witch", "dfwm_ttrpg:elf", 4));
        CompoundTag saved = s.saveNbt();
        Content.reset();
        CharacterSheet loaded = new CharacterSheet();
        loaded.loadNbt(saved);
        assertFalse(loaded.isCreated());
        assertEquals("test:witch", loaded.missingContent());
        assertEquals(saved, loaded.saveNbt());
        Content.loadWith(addon);
        CharacterSheet back = new CharacterSheet();
        back.loadNbt(loaded.saveNbt());
        assertTrue(back.isCreated());
        assertEquals(4, back.getLevel());
        assertEquals("", back.missingContent());
    }

    /** Reads whole addons from folders on this computer: ADDONS=path/one;path/two */
    @Test
    void addonsOnThisComputerHaveNoMistakes() throws java.io.IOException {
        String folders = System.getenv("ADDONS");
        org.junit.jupiter.api.Assumptions.assumeTrue(folders != null);
        Map<String, Map<String, String>> files = new java.util.TreeMap<>();
        for (String folder : folders.split(";")) {
            java.nio.file.Path data = java.nio.file.Path.of(folder, "data");
            try (var all = java.nio.file.Files.walk(data)) {
                for (java.nio.file.Path f : all.filter(f -> f.toString().endsWith(".json")).toList()) {
                    java.nio.file.Path in = data.relativize(f); // namespace/ttrpg/kind/name.json
                    if (in.getNameCount() != 4 || !in.getName(1).toString().equals("ttrpg")) continue;
                    files.computeIfAbsent(in.getName(2).toString(), k -> new java.util.TreeMap<>()).put(in.getName(0) + ":" + in.getName(3).toString().replace(".json", ""), java.nio.file.Files.readString(f));
                }
            }
        }
        Content.loadWith(files);
        assertEquals(List.of(), Content.problems());
        for (String clazz : CharacterClass.values().stream().map(CharacterClass::id).toList()) {
            for (String species : Content.species().keySet()) Choices.forBuild(character(clazz, species, 20));
        }
    }

    @Test
    void aFeatFromAnAddonCanBePickedAndWorks() {
        String feat = """
                {"name": "Night Walker", "effects": [
                  {"type": "skills", "skills": "stealth"}, {"type": "speed", "feet": 5}, {"type": "power", "name": "Gather", "uses": "1"},
                  {"type": "choice", "title": "your night", "options": [{"id": "cold", "name": "Cold", "effects": [{"type": "resistance", "damage": "cold"}]}, {"id": "still", "name": "Still"}]}]}""";
        String lamp = """
                {"name": "Lamp", "abilities": ["dex", "con", "wis"], "skills": ["perception"], "feat": "test:night_walker"}""";
        Content.loadWith(Map.of("feats", Map.of("test:night_walker", feat, "dfwm_ttrpg:alert", feat), "backgrounds", Map.of("test:lamp", lamp, "test:broken", lamp.replace("night_walker", "nothing"))));
        assertEquals(2, Content.problems().size(), Content.problems().toString());

        CharacterBuild human = character("fighter", "dfwm_ttrpg:human", 1);
        int speed = human.speedFt();
        assertTrue(Choices.forBuild(human).stream().anyMatch(c -> c.id().equals("species.feat") && c.option("test:night_walker") != null));
        human.setPicks("species.feat", List.of("test:night_walker"));
        assertEquals(speed + 5, human.speedFt());
        assertTrue(human.resistances().isEmpty());
        Choice night = Choices.forBuild(human).stream().filter(c -> c.id().contains(".file_test:night_walker")).findFirst().orElseThrow();
        human.setPicks(night.id(), List.of("cold"));
        assertTrue(human.resistances().contains(DamageType.COLD));

        CharacterBuild lamplighter = character("fighter", "dfwm_ttrpg:elf", 1);
        lamplighter.background = Content.backgrounds().get("test:lamp");
        assertTrue(lamplighter.has("test:night_walker"));
        assertTrue(Power.values().stream().anyMatch(p -> p.displayName.equals("Gather") && p.isKnownTo(lamplighter)));

        Pool uses = Pool.values().stream().filter(o -> o.name().contains("night_walker")).findFirst().orElseThrow();
        assertEquals(1, uses.max(lamplighter));

        Content.reset();
        assertEquals(speed, human.speedFt(), "the addon is gone, the character still works");
        Choices.prune(human);
        assertTrue(human.picks("species.feat").isEmpty());
    }

    @Test
    void powersThatBelongTogetherShareASliceOfTheWheel() {
        assertEquals("Metamagic", Power.TWINNED_SPELL.group().name());
        assertEquals("Wild Shape", Power.BEAR_SHAPE.group().name());
        assertEquals("Channel Divinity", Power.TURN_UNDEAD.group().name());
        assertNull(Power.SECOND_WIND.group());
        Content.loadWith(Map.of("subclasses", Map.of("test:stars", """
                {"class": "cleric", "name": "Stars", "features": [{"level": 3, "id": "stars", "name": "Stars", "effects": [
                  {"type": "power", "id": "star_light", "name": "Star Light", "shares": "channel_divinity", "heal": "1d4"},
                  {"type": "power", "id": "star_fall", "name": "Star Fall", "group": "Star Magic", "wait_seconds": 5, "heal": "1d4"},
                  {"type": "power", "id": "star_bend", "name": "Star Bend", "group": "metamagic", "wait_seconds": 5, "heal": "1d4"}]}]}""")));
        assertEquals(List.of(), Content.problems());
        assertEquals("Channel Divinity", Power.get("star_light").group().name());
        assertEquals("Star Magic", Power.get("star_fall").group().name());
        assertEquals("Metamagic", Power.get("star_bend").group().name());
    }
}
