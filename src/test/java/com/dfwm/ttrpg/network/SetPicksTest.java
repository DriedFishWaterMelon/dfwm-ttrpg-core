package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.data.BackgroundDef;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Choice;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.data.Content;
import com.dfwm.ttrpg.data.SpeciesDef;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetPicksTest {
    /** A Wizard's spellbook holds 44 spells at level 20. */
    @Test
    void everyChoiceOfEveryClassFitsInAMessage() {
        for (CharacterClass clazz : CharacterClass.values()) {
            CharacterBuild b = new CharacterBuild();
            b.species = Content.species().get("dfwm_ttrpg:human");
            b.background = Content.backgrounds().get("dfwm_ttrpg:sage");
            b.clazz = clazz;
            for (b.level = 1; b.level <= 20; b.level++) {
                for (Choice c : Choices.forBuild(b)) {
                    List<String> picks = c.options().stream().limit(c.count()).map(Choice.Option::id).toList();
                    assertArrives(new SetPicksC2SPacket(c.id(), picks));
                }
            }
        }
    }

    /** Plays every class from level 1 to 20 many times with random picks, the way the windows and messages do. */
    @Test
    void randomCharactersGrowToTwentyAndKeepWhatTheyChose() {
        Random random = new Random(20);
        List<SpeciesDef> species = List.copyOf(Content.species().values());
        List<BackgroundDef> backgrounds = List.copyOf(Content.backgrounds().values());
        for (CharacterClass clazz : CharacterClass.values()) {
            for (int run = 0; run < 25; run++) {
                CharacterBuild first = new CharacterBuild();
                first.species = species.get(random.nextInt(species.size()));
                first.background = backgrounds.get(random.nextInt(backgrounds.size()));
                first.clazz = clazz;
                first.scores = clazz.getSuggestedScores().clone();
                answerAll(first, random);
                assertTrue(Choices.isLegalNewCharacter(CharacterBuild.load(first.save())), clazz + " can't be made");
                CharacterSheet sheet = new CharacterSheet();
                sheet.create(first);
                while (sheet.getLevel() < 20) {
                    Map<String, List<String>> kept = new HashMap<>();
                    for (Choice c : Choices.forBuild(sheet.build())) if (!c.redoable()) kept.put(c.id(), sheet.build().picks(c.id()));
                    sheet.levelUp();
                    answerAll(sheet.build(), random);
                    CharacterSheet loaded = new CharacterSheet();
                    loaded.loadNbt(sheet.saveNbt());
                    assertEquals(sheet.build().save(), loaded.build().save(), clazz + " changes when saved at level " + sheet.getLevel());
                    // A spell that the new level brings for free makes room for another one
                    kept.forEach((id, picks) -> assertTrue(picks.stream().allMatch(o -> loaded.build().picks(id).contains(o) || loaded.build().granted().contains(o)),
                            clazz + " level " + loaded.getLevel() + " lost some of " + id + ": had " + picks + ", has " + loaded.build().picks(id)));
                    sheet = loaded;
                }
            }
        }
    }

    private static void answerAll(CharacterBuild b, Random random) {
        for (int guard = 0; !Choices.missing(b).isEmpty(); guard++) {
            assertTrue(guard < 80, "never finishes: " + Choices.missing(b).get(0).id());
            Choice c = Choices.missing(b).get(0);
            List<String> picks = new ArrayList<>(b.picks(c.id()));
            List<Choice.Option> options = new ArrayList<>(c.options());
            Collections.shuffle(options, random);
            for (int round = 0; round < c.maxEach(); round++) {
                for (Choice.Option o : options) {
                    picks.add(o.id());
                    if (!c.allows(picks)) picks.remove(picks.size() - 1);
                }
            }
            assertTrue(c.isComplete(picks), b.clazz + " level " + b.level + " has too few options for " + c.id());
            assertArrives(new SetPicksC2SPacket(c.id(), picks));
            b.setPicks(c.id(), picks);
            Choices.prune(b);
        }
    }

    @Test
    void longAddonNamesFitInAMessage() {
        String name = "a_long_addon_name:" + "a_very_long_spell_name_".repeat(5);
        assertArrives(new SetPicksC2SPacket("species.file_" + name, List.of(name)));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        CastSpellC2SPacket cast = new CastSpellC2SPacket(name, 3, false);
        CastSpellC2SPacket.encode(cast, buf);
        assertEquals(cast, CastSpellC2SPacket.decode(buf));
    }

    private static void assertArrives(SetPicksC2SPacket sent) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        SetPicksC2SPacket.encode(sent, buf);
        assertEquals(sent, SetPicksC2SPacket.decode(buf));
    }
}
