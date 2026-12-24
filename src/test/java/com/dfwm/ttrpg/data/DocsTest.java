package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.TtrpgApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The files shown in docs/api.md must load. */
class DocsTest {
    @AfterEach
    void backToNormal() {
        Content.reset();
    }

    @Test
    void theFilesInTheApiPageHaveNoMistakes() throws IOException {
        TtrpgApi.registerEffect("example:lifesteal", (fields, source) -> new Perk() {});
        TtrpgApi.registerPowerAction("example:douse", (player, sheet) -> "");
        List<String> files = Pattern.compile("```json\\R(.*?)```", Pattern.DOTALL).matcher(Files.readString(Path.of("docs/api.md"))).results().map(m -> m.group(1)).toList();
        assertEquals(2, files.size());
        String subclass = "{\"class\": \"fighter\", \"name\": \"Ember\", \"features\": [" + files.get(0) + "]}";
        Content.loadWith(Map.of("subclasses", Map.of("example:ember", subclass), "spells", Map.of("example:launch", files.get(1))));
        assertEquals(List.of(), Content.problems());
    }

    @Test
    void theExampleWithAScriptHasNoMistakesAndItsPointsGrow() throws IOException {
        String file = Files.readString(Path.of("docs/examples/grudge_keeper/data/example_scripts/ttrpg/subclasses/grudge_keeper.json"));
        Content.loadWith(Map.of("subclasses", Map.of("example_scripts:grudge_keeper", file)));
        assertEquals(List.of(), Content.problems());
        CharacterBuild b = new CharacterBuild();
        b.species = Content.species().get("dfwm_ttrpg:elf");
        b.background = Content.backgrounds().get("dfwm_ttrpg:sage");
        b.clazz = CharacterClass.ROGUE;
        b.scores = b.clazz.getSuggestedScores().clone();
        b.setPicks("class.subclass", List.of("example_scripts:grudge_keeper"));
        Pool grudges = Pool.values().stream().filter(p -> p.name().equalsIgnoreCase("grudges")).findFirst().orElseThrow();
        b.level = 3;
        assertEquals(2, grudges.max(b));
        b.level = 9;
        assertEquals(3, grudges.max(b));
        assertEquals(true, b.has("face_me"));
        assertEquals(true, Power.of(b).stream().anyMatch(p -> p.name().equals("hold_grudge")), "a button after points still has the name of its feature");
    }
}
