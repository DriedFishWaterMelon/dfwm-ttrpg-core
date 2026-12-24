package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Feature;
import com.dfwm.ttrpg.data.PackRules;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.item.AttunedItem;
import com.dfwm.ttrpg.item.WornItem;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Armor Class: what a character's reflexes, class and magic take off every attack. Each point is a fixed amount of damage.
 * Worn armor and shields add nothing here. They protect as in Minecraft, so armor of every mod works by itself.
 */
public final class ArmorClass {
    public enum Weight {
        LIGHT("Light"), MEDIUM("Medium"), HEAVY("Heavy");

        public final String label;

        Weight(String label) {
            this.label = label;
        }
    }

    public record Line(String label, int value) {}

    public record Result(List<Line> lines, boolean untrained) {
        public int total() {
            return Math.max(0, lines.stream().mapToInt(Line::value).sum());
        }

        /** What is left of the damage of an attack. */
        public float reduce(float damage) {
            return TtrpgConfig.ARMOR_CLASS.get() ? (float) Rules5e.afterArmorClass(damage, total(), TtrpgConfig.DAMAGE_PER_ARMOR_CLASS.get(), TtrpgConfig.ARMOR_CLASS_MOST_PERCENT.get()) : damage;
        }

        /** What this does with the current settings, for the player. */
        public String explain() {
            if (!TtrpgConfig.ARMOR_CLASS.get()) return "Does nothing on this server";
            return "Takes " + new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(total() * TtrpgConfig.DAMAGE_PER_ARMOR_CLASS.get()) + " damage off every attack";
        }
    }

    /** At least this much. */
    private static final int BARKSKIN = 7;

    private ArmorClass() {}

    /** Null for what needs no training. */
    public static Weight weight(ItemStack stack) {
        PackRules.Found<PackRules.Weight> written = stack.isEmpty() ? null : WeaponProfile.file(stack, PackRules.Item::armor);
        if (written != null) return written.value() == PackRules.Weight.NONE ? null : Weight.valueOf(written.value().name());
        return stack.getItem() instanceof ArmorItem armor && !(armor instanceof WornItem) ? weight(armor) : null;
    }

    private static Weight weight(ArmorItem armor) {
        if (armor.getMaterial() instanceof ArmorMaterials vanilla) {
            return switch (vanilla) {
                case LEATHER, TURTLE -> Weight.LIGHT;
                case CHAIN, GOLD -> Weight.MEDIUM;
                case IRON, DIAMOND, NETHERITE -> Weight.HEAVY;
            };
        }
        // Modded armor: judge the whole set by its chestplate, so a light set's boots aren't misread
        int chest = armor.getMaterial().getDefenseForType(ArmorItem.Type.CHESTPLATE);
        return chest <= 3 ? Weight.LIGHT : chest <= 5 ? Weight.MEDIUM : Weight.HEAVY;
    }

    public static boolean isTrained(CharacterSheet sheet, Weight weight) {
        return sheet.build().armor().ordinal() > weight.ordinal(); // the same order, with NONE in front
    }

    public static boolean canUseShields(CharacterSheet sheet) {
        return sheet.build().usesShields();
    }

    /** The heaviest armor on the chest or legs, or null. Boots or a helmet alone don't slow anyone down. */
    public static Weight worn(Player player) {
        Weight worn = null;
        for (EquipmentSlot slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS)) {
            Weight w = weight(player.getItemBySlot(slot));
            if (w != null && (worn == null || w.ordinal() > worn.ordinal())) worn = w;
        }
        return worn;
    }

    public static Result of(Player player, CharacterSheet sheet, long now) {
        List<Line> lines = new ArrayList<>();
        boolean armored = false;
        boolean untrained = false;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            Weight w = slot.isArmor() ? weight(player.getItemBySlot(slot)) : null;
            armored |= w != null;
            untrained |= w != null && !isTrained(sheet, w);
        }
        lines.add(new Line("Dexterity", sheet.getAbilityMod(Ability.DEX)));
        boolean shield = isShield(player.getMainHandItem()) || isShield(player.getOffhandItem());
        untrained |= shield && !canUseShields(sheet);
        Line natural = worn(player) != null ? null : natural(sheet, shield, now); // a helmet or boots alone don't end it
        if (natural != null) lines.add(natural);
        if (armored && sheet.build().hasStyle("DEFENSE")) lines.add(new Line("Defense style", 1));
        spell(lines, sheet, now, "shield", "Shield spell", 5);
        spell(lines, sheet, now, "shield_of_faith", "Shield of Faith", 2);
        spell(lines, sheet, now, "haste", "Haste", 2);
        spell(lines, sheet, now, "natures_sanctuary", "Nature's Sanctuary", 2);
        spell(lines, sheet, now, "smite_of_protection", "Smite of Protection", 2);
        spell(lines, sheet, now, "warding_bond", "Warding Bond", 1);
        if (AttunedItem.protection(player, sheet) > 0) lines.add(new Line("Cloak of Protection", 1));
        for (Feature f : sheet.build().sources()) {
            int more = 0;
            for (Perk p : sheet.build().perksOf(f)) if (p.works(player, sheet)) more += p.armorClass(player, sheet);
            if (more != 0) lines.add(new Line(f.name(), more));
        }
        for (String buff : sheet.activeBuffs(now)) {
            if (buff.startsWith(CharacterSheet.ARMOR_BONUS)) lines.add(new Line(buff.substring(CharacterSheet.ARMOR_BONUS.length()), sheet.buffPower(buff)));
        }
        int total = lines.stream().mapToInt(Line::value).sum();
        if (total < BARKSKIN && sheet.hasBuff("barkskin", now)) lines.add(new Line("Barkskin", BARKSKIN - total));
        return new Result(List.copyOf(lines), untrained);
    }

    private static void spell(List<Line> lines, CharacterSheet sheet, long now, String buff, String label, int bonus) {
        if (sheet.hasBuff(buff, now)) lines.add(new Line(label, bonus));
    }

    /** The best protection a character has without armor, or null. */
    private static Line natural(CharacterSheet sheet, boolean shield, long now) {
        Line best = sheet.hasBuff("mage_armor", now) ? new Line("Mage Armor", 3) : null;
        CharacterBuild b = sheet.build();
        if (b.has("unarmored_defense")) best = better(best, new Line("Constitution (unarmored)", b.mod(Ability.CON)));
        if (b.has("mindful_defense") && !shield) best = better(best, new Line("Wisdom (unarmored)", b.mod(Ability.WIS)));
        if (b.has("draconic_resilience")) best = better(best, new Line("Charisma (dragon scales)", b.mod(Ability.CHA)));
        return best;
    }

    private static Line better(Line a, Line b) {
        return b.value() > (a == null ? 0 : a.value()) ? b : a;
    }

    public static boolean isShield(ItemStack stack) {
        return stack.getItem() instanceof ShieldItem;
    }
}
