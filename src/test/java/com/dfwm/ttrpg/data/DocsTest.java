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
}
