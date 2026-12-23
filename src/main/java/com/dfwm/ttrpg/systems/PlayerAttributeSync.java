package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Invocation;
import com.dfwm.ttrpg.data.Perk;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.ForgeMod;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Applies 5E derived stats (HP, Attack Speed, Movement Speed) to Minecraft player attributes.
 */
public final class PlayerAttributeSync {
    private static final UUID HP_MOD_UUID = UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000001");
    private static final UUID SPEED_MOD_UUID = UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000002");
    private static final UUID ATK_SPEED_MOD_UUID = UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000003");
    private static final UUID SWIM_MOD_UUID = UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000005");
    private static final UUID STEADY_MOD_UUID = UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000006");

    /** Test versions before December 23, 2026 changed armor points, and worlds remember it. */
    private static final List<UUID> OLD_ARMOR_MODS = List.of(UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000004"), UUID.fromString("9d55e001-4a3b-4c2d-8e1f-000000000007"));

    /** How much faster each buff makes you. */
    private static final Map<String, Double> SPEED = Map.of(
            "expeditious_retreat", 1.5, "longstrider", 1.33, "haste", 1.5, "dash", 1.8, "step_of_the_wind", 1.6,
            "tactical_shift", 1.3, "remarkable_athlete", 1.3, "instinctive_pounce", 1.5, "wolf_shape", 1.4);
    private static final Map<String, Double> MORE_SPEED = Map.of("adrenaline_rush", 1.8, "large_form", 1.33, "withdraw", 1.6);

    private PlayerAttributeSync() {}

    /** Brings all attribute bonuses in line with the sheet. Cheap when nothing changed, so it runs every second. */
    public static void applyAll(Player player, CharacterSheet sheet) {
        AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
        if (armor != null) OLD_ARMOR_MODS.forEach(armor::removeModifier);
        if (!sheet.isCreated()) {
            clearAll(player);
            return;
        }
        long now = player.level().getGameTime();

        // The modifier is saved with the player: a transient one would clamp health to 20 on login.
        set(player, Attributes.MAX_HEALTH, HP_MOD_UUID, "dfwm_ttrpg_max_hp", sheet.getMaxHp() - 20.0, AttributeModifier.Operation.ADDITION);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());

        CharacterBuild b = sheet.build();
        int feet = b.speedFt();
        ArmorClass.Weight worn = ArmorClass.worn(player);
        if (b.has("unarmored_movement") && worn != null || b.has("fast_movement") && worn == ArmorClass.Weight.HEAVY) feet = b.species.speedFt();
        double speed = Rules5e.exhaustionSpeedMultiplier(feet, sheet.getExhaustionLevel()) * feet / 30.0;
        if (b.has("second_story_work")) speed *= 1.10;
        for (String buff : sheet.activeBuffs(now)) speed *= 1 + (SPEED.getOrDefault(buff, MORE_SPEED.getOrDefault(buff, 1.0)) - 1) * Tuning.strength(buff);
        set(player, Attributes.MOVEMENT_SPEED, SPEED_MOD_UUID, "dfwm_ttrpg_speed", speed - 1.0, AttributeModifier.Operation.MULTIPLY_TOTAL);

        double haste = b.has("three_extra_attacks") ? 1.20 : b.has("two_extra_attacks") || b.has(Invocation.DEVOURING_BLADE) ? 0.75
                : b.has("extra_attack") || b.has(Invocation.THIRSTING_BLADE) ? 0.35 : 0;
        for (Perk p : b.perks()) if (p.works(player, sheet)) haste += p.attackSpeed();
        if (sheet.hasBuff("action_surge", now)) haste += 0.50 * Tuning.strength("action_surge");
        if (sheet.hasBuff("nick", now)) haste += 0.25;
        if (sheet.hasBuff("haste", now)) haste += 0.40;
        set(player, Attributes.ATTACK_SPEED, ATK_SPEED_MOD_UUID, "dfwm_ttrpg_attack_speed", haste, AttributeModifier.Operation.MULTIPLY_TOTAL);

        boolean swims = b.has("roving") || b.has(Invocation.GIFT_OF_THE_DEPTHS) || sheet.hasBuff("freedom_of_movement", now) || sheet.hasBuff("alter_self", now);
        set(player, ForgeMod.SWIM_SPEED.get(), SWIM_MOD_UUID, "dfwm_ttrpg_swim", swims ? 0.8 : 0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, Attributes.KNOCKBACK_RESISTANCE, STEADY_MOD_UUID, "dfwm_ttrpg_steady", sheet.hasBuff("enlarge", now) || sheet.hasBuff("large_form", now) || sheet.hasBuff("bear_shape", now) ? 0.6 : 0, AttributeModifier.Operation.ADDITION);
    }

    /** How much faster than others this player attacks: 0.35 is 35%. Known on both sides. */
    static double haste(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.ATTACK_SPEED);
        AttributeModifier ours = speed == null ? null : speed.getModifier(ATK_SPEED_MOD_UUID);
        return ours == null ? 0 : ours.getAmount();
    }

    private static void clearAll(Player player) {
        set(player, Attributes.MAX_HEALTH, HP_MOD_UUID, "", 0.0, AttributeModifier.Operation.ADDITION);
        set(player, Attributes.MOVEMENT_SPEED, SPEED_MOD_UUID, "", 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, Attributes.ATTACK_SPEED, ATK_SPEED_MOD_UUID, "", 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, ForgeMod.SWIM_SPEED.get(), SWIM_MOD_UUID, "", 0.0, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(player, Attributes.KNOCKBACK_RESISTANCE, STEADY_MOD_UUID, "", 0.0, AttributeModifier.Operation.ADDITION);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    private static void set(Player player, Attribute attribute, UUID id, String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier current = instance.getModifier(id);
        double existing = current == null ? 0.0 : current.getAmount();
        if (Math.abs(existing - amount) < 0.001) return;
        instance.removeModifier(id);
        if (Math.abs(amount) >= 0.001) instance.addPermanentModifier(new AttributeModifier(id, name, amount, op));
    }
}
