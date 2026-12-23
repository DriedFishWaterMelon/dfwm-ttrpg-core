package com.dfwm.ttrpg.command;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.PackRules;
import com.dfwm.ttrpg.data.PackRules.Found;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.spell.SpellCastingEngine;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.dfwm.ttrpg.systems.MonsterStats;
import com.dfwm.ttrpg.systems.WeaponProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Tells pack makers what the mod thinks of a monster or an item, and which file says so. */
final class Inspect {
    private Inspect() {}

    static List<Component> look(ServerPlayer p) {
        LivingEntity seen = SpellCastingEngine.findTarget(p, 24, e -> !(e instanceof Player));
        if (seen != null) return monster(seen);
        if (!p.getMainHandItem().isEmpty()) return item(p.getMainHandItem());
        return List.of(Component.literal("Look at a monster, or hold an item."));
    }

    private static Component title(String name, Object id) {
        return Component.literal(name).withStyle(ChatFormatting.WHITE).append(Component.literal("  " + id).withStyle(ChatFormatting.GRAY));
    }

    private static MutableComponent line(String what, Found<?> found) {
        String value = found.value() instanceof List<?> l ? l.isEmpty() ? "none" : l.toString().replaceAll("[\\[\\]]", "") : String.valueOf(found.value());
        return Component.literal(what + ": " + value.toLowerCase(Locale.ROOT)).append(Component.literal("  (" + found.file() + ")").withStyle(ChatFormatting.GRAY));
    }

    private static List<Component> monster(LivingEntity e) {
        List<Component> out = new ArrayList<>();
        out.add(title(e.getName().getString(), EntityType.getKey(e.getType())));
        if (TtrpgConfig.MONSTER_SAVES.get() == TtrpgConfig.MonsterSaves.OFF) out.add(Component.literal("Saving throws of monsters are switched off."));
        else {
            for (Ability a : Ability.values()) out.add(line(a.name() + " save", MonsterStats.save(e, a)));
            if (TtrpgConfig.MONSTER_SAVE_BONUS.get() != 0) out.add(Component.literal("Every save also gets " + TtrpgConfig.MONSTER_SAVE_BONUS.get() + " from the settings."));
        }
        out.add(line("Armor Class", MonsterStats.armorClass(e)));
        out.add(line("Half damage from", MonsterStats.resistances(e)));
        out.add(line("Double damage from", MonsterStats.weaknesses(e)));
        out.add(line("No damage from", MonsterStats.immunities(e)));
        out.add(line("Can't be controlled", MonsterStats.uncontrollable(e)));
        out.add(line("Casts spells", MonsterStats.spellcaster(e)));
        return out;
    }

    private static <T> Found<T> found(ItemStack stack, java.util.function.Function<PackRules.Item, ?> field, T value) {
        Found<?> written = WeaponProfile.file(stack, field);
        return new Found<>(value, written == null ? MonsterStats.AUTOMATIC : written.file());
    }

    private static List<Component> item(ItemStack stack) {
        List<Component> out = new ArrayList<>();
        out.add(title(stack.getHoverName().getString(), ForgeRegistries.ITEMS.getKey(stack.getItem())));
        WeaponProfile weapon = WeaponProfile.of(stack);
        out.add(line("Weapon trait", found(stack, PackRules.Item::noMastery, weapon.mastery() == null ? "none" : weapon.mastery())));
        out.add(line("Can use Dexterity", found(stack, PackRules.Item::finesse, weapon.finesse())));
        ArmorClass.Weight weight = ArmorClass.weight(stack);
        out.add(line("Armor weight", found(stack, PackRules.Item::armor, weight == null ? "none" : weight)));
        return out;
    }
}
