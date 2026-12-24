package com.dfwm.ttrpg.spell;

import com.dfwm.ttrpg.block.ScribeTable;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.item.SpellScroll;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.DiceEngine;
import com.dfwm.ttrpg.rules.RollMode;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerRolls;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Spells on paper: casting from them, copying them into a spellbook, and writing them. */
public final class Scrolls {
    private static final Random RNG = new Random();
    /** Minecraft experience levels to write a scroll, by spell level. */
    private static final int[] EXPERIENCE = {1, 2, 4, 7, 10, 14, 18, 22, 26, 30};

    private Scrolls() {}

    private static void tell(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }

    private static int highestSlot(CharacterSheet s) {
        int[] max = s.getMaxSpellSlots();
        for (int l = 9; l >= 1; l--) if (max[l - 1] > 0) return l;
        return 0;
    }

    private static boolean isOnList(CharacterSheet s, SpellDef spell) {
        for (CharacterClass c : s.build().spellLists()) if (spell.classes().contains(c)) return true;
        return s.knowsSpell(spell.id());
    }

    /** A check against 10 + the spell's level, for rules in which scrolls can fail. */
    private static boolean manages(ServerPlayer p, CharacterSheet s, SpellDef spell, boolean copying) {
        if (!TtrpgConfig.SCROLLS_CAN_FAIL.get()) return true;
        int dc = 10 + spell.level();
        s.dice().open();
        DiceEngine.D20Result roll = copying ? PlayerRolls.skill(p, s, Skill.ARCANA, p.level().getGameTime(), RNG)
                : s.dice().add(DiceEngine.rollD20(RollMode.NORMAL, s.getAbilityMod(s.build().castingAbility(spell.id())), s.getExhaustionLevel(), s.getSpecies().has("luck"), RNG));
        ModNetwork.sendDiceFeed(p, s, roll.format(copying ? "Arcana" : "Reading the scroll", dc));
        return roll.total() >= dc;
    }

    /** @return whether the scroll is used up */
    public static boolean read(ServerPlayer p, CharacterSheet s, ItemStack scroll) {
        SpellDef spell = SpellRegistry.get(SpellScroll.spellId(scroll));
        if (spell == null) {
            tell(p, "The writing makes no sense.");
            return false;
        }
        if (!isOnList(s, spell)) {
            tell(p, "Only those who can learn " + spell.name() + " can read this scroll.");
            return false;
        }
        if (spell.shortId().equals("teleport") && (p.isShiftKeyDown() || !UtilitySpells.hasHome(p))) {
            UtilitySpells.rememberPlace(p);
            tell(p, "The scroll will bring you back to this place. It isn't used up yet.");
            return false;
        }
        String whyNot = SpellCastingEngine.whyNoScroll(p, s, spell);
        if (whyNot != null) {
            tell(p, whyNot);
            return false;
        }
        if (spell.level() > highestSlot(s) && !manages(p, s, spell, false)) {
            Fx.sound(p, "concentration_lost");
            tell(p, "The words slip away and the scroll turns to dust.");
            return true;
        }
        return SpellCastingEngine.castScroll(p, s, spell, spell.level());
    }

    // --- Learning ---

    /** Why this character can't copy the spell into a spellbook, or null when they can. */
    public static String whyNotCopy(Player p, CharacterSheet s, SpellDef spell) {
        if (!s.build().usesSpellbook()) return "You have no spellbook.";
        if (spell.isCantrip() || !isOnList(s, spell)) return "This spell can't be copied into your spellbook.";
        if (s.build().spellbook().contains(spell.id())) return spell.name() + " is already in your spellbook.";
        if (spell.level() > highestSlot(s)) return "This spell is still too difficult for you.";
        if (!p.getAbilities().instabuild && Materials.count(p, ink(spell)) < ink(spell).count()) return "Copying it takes " + ink(spell).text() + ".";
        return null;
    }

    public static Materials.Cost ink(SpellDef spell) {
        return new Materials.Cost("minecraft:lapis_lazuli", 2 * Math.max(1, spell.level()), true);
    }

    /** @return whether the scroll is used up */
    public static boolean copy(ServerPlayer p, CharacterSheet s, ItemStack scroll) {
        SpellDef spell = SpellRegistry.get(SpellScroll.spellId(scroll));
        String whyNot = spell == null ? "The writing makes no sense." : ScribeTable.isMissing(p) ? "Learn it at a Scribe's Table." : whyNotCopy(p, s, spell);
        if (whyNot != null) {
            tell(p, whyNot);
            return false;
        }
        Materials.take(p, ink(spell));
        if (!manages(p, s, spell, true)) {
            tell(p, "You can't make sense of it, and the scroll turns to dust.");
            return true;
        }
        s.build().learned().add(spell.id());
        Fx.on(p, Look.ARCANE);
        Fx.sound(p, "cast_force");
        tell(p, spell.name() + " is now in your spellbook. Prepare it on your character sheet.");
        ModNetwork.syncToPlayer(p, s);
        return true;
    }

    /** At the table: learns this spell from a scroll the player carries. */
    public static void learn(ServerPlayer p, CharacterSheet s, SpellDef spell) {
        Inventory all = p.getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) {
            ItemStack stack = all.getItem(i);
            if (!SpellScroll.spellId(stack).equals(spell.id()) || !(stack.getItem() instanceof SpellScroll)) continue;
            if (copy(p, s, stack) && !p.getAbilities().instabuild) stack.shrink(1);
            return;
        }
        tell(p, "You have no scroll of " + spell.name() + ".");
    }

    // --- Writing ---

    public static List<Materials.Cost> paper(SpellDef spell) {
        List<Materials.Cost> out = new ArrayList<>(List.of(new Materials.Cost("minecraft:paper", 1, true), new Materials.Cost("minecraft:ink_sac", 1, true)));
        if (TtrpgConfig.SPELLS_COST_MATERIALS.get()) out.addAll(spell.materials());
        return out;
    }

    public static int experience(SpellDef spell) {
        return (int) Math.round(EXPERIENCE[spell.level()] * TtrpgConfig.SCROLL_COST_PERCENT.get() / 100.0);
    }

    public static String price(SpellDef spell) {
        StringBuilder out = new StringBuilder();
        for (Materials.Cost c : paper(spell)) out.append(c.text()).append(", ");
        return out + (spell.isCantrip() ? "" : "a level " + spell.level() + " slot, ") + experience(spell) + " experience levels";
    }

    /** Why this can't be written right now, or null when it can. */
    public static String whyNotWrite(Player p, CharacterSheet s, SpellDef spell) {
        if (!s.knowsSpell(spell.id())) return "You have not prepared it.";
        if (!spell.isCantrip() && !s.hasSpellSlot(spell.level())) return "You have no level " + spell.level() + " slot left.";
        if (p.getAbilities().instabuild) return null;
        for (Materials.Cost c : paper(spell)) if (Materials.count(p, c) < c.count()) return "You need " + c.text() + ".";
        return p.experienceLevel < experience(spell) ? "You need " + experience(spell) + " experience levels." : null;
    }

    public static void write(ServerPlayer p, CharacterSheet s, SpellDef spell) {
        String whyNot = ScribeTable.isMissing(p) ? "Write it at a Scribe's Table." : whyNotWrite(p, s, spell);
        if (whyNot != null) {
            tell(p, whyNot);
            return;
        }
        if (!spell.isCantrip()) s.consumeSpellSlot(spell.level());
        for (Materials.Cost c : paper(spell)) if (c.usedUp()) Materials.take(p, c);
        if (!p.getAbilities().instabuild) p.giveExperienceLevels(-experience(spell));
        ItemStack scroll = SpellScroll.of(spell.id());
        if (!p.getInventory().add(scroll)) p.drop(scroll, false);
        Fx.sound(p, "cast_force");
        tell(p, "You write a scroll of " + spell.name() + ".");
    }
}
