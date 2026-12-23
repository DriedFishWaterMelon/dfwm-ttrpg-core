package com.dfwm.ttrpg.data;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.WeaponMastery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackRulesTest {
    @AfterEach
    void forget() {
        PackRules.load(Map.of());
    }

    private static Integer save(String monster, Ability a, String... tags) {
        PackRules.Found<Integer> f = PackRules.monster(monster, (id, tag) -> List.of(tags).contains(tag), m -> m.saves().get(a));
        return f == null ? null : f.value();
    }

    @Test
    void theClosestFileWinsForEachValueOnItsOwn() {
        Map<String, String> monsters = new LinkedHashMap<>();
        monsters.put("pack:zombie", "{\"for\": \"minecraft:zombie\", \"saves\": {\"str\": 9}}");
        monsters.put("pack:undead", "{\"for\": \"#pack:undead\", \"saves\": {\"str\": 4, \"wis\": 5}}");
        monsters.put("dfwm_ttrpg:zombie", "{\"for\": \"minecraft:zombie\", \"saves\": {\"str\": 1, \"con\": 3}}");
        assertEquals(List.of(), PackRules.load(Map.of("monsters", monsters)));
        assertEquals(9, save("minecraft:zombie", Ability.STR, "pack:undead"), "a pack wins over us, whatever the order");
        assertEquals(3, save("minecraft:zombie", Ability.CON, "pack:undead"), "what the pack leaves out still comes from us");
        assertEquals(5, save("minecraft:zombie", Ability.WIS, "pack:undead"));
        assertEquals(4, save("other:ghoul", Ability.STR, "pack:undead"));
        assertNull(save("other:ghoul", Ability.STR));
        assertNull(save("minecraft:zombie", Ability.CHA, "pack:undead"));
    }

    @Test
    void mistakesAreNamedAndSkipped() {
        List<String> problems = PackRules.load(Map.of("monsters", Map.of("pack:a", "{\"saves\": {}}", "pack:b", "{\"for\": \"x:y\", \"saves\": {\"luck\": 1}}"),
                "items", Map.of("pack:c", "{\"for\": \"x:sword\", \"mastery\": \"nick\", \"armor\": \"none\"}")));
        assertEquals(2, problems.size());
        assertTrue(problems.stream().anyMatch(p -> p.contains("pack/ttrpg/monsters/a.json") && p.contains("for")));
        assertEquals(WeaponMastery.NICK, PackRules.item("x:sword", (i, t) -> false, PackRules.Item::mastery).value());
        assertEquals(PackRules.Weight.NONE, PackRules.item("x:sword", (i, t) -> false, PackRules.Item::armor).value());
    }

    @Test
    void withoutChangesTheAdaptedRulesAreInUse() {
        assertEquals(TtrpgConfig.Closeness.ADAPTED, TtrpgConfig.current());
        for (TtrpgConfig.Rule<?> r : TtrpgConfig.rules()) assertEquals(r.in(TtrpgConfig.Closeness.ADAPTED), r.get(), r.name());
    }
}
