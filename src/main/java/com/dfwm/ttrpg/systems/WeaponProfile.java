package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.PackRules;
import com.dfwm.ttrpg.rules.WeaponMastery;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The 5E traits of a held item. Files of a pack decide first, then item tags; untagged weapons from other mods fall back
 * to their item type and attack speed, so they work without any setup.
 *
 * @param mastery the weapon's mastery property, or null if it isn't a weapon
 */
public record WeaponProfile(WeaponMastery mastery, boolean finesse) {
    private static final double VANILLA_SWORD_SPEED = 1.6;
    private static final TagKey<Item> FINESSE = tag("finesse_weapons");
    private static final Map<WeaponMastery, TagKey<Item>> MASTERIES = new EnumMap<>(WeaponMastery.class);

    static {
        for (WeaponMastery m : WeaponMastery.values()) MASTERIES.put(m, tag(m.getTagPath()));
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, new ResourceLocation(TtrpgMod.MOD_ID, path));
    }

    public static WeaponProfile of(ItemStack stack) {
        boolean lightSword = stack.getItem() instanceof SwordItem && attackSpeed(stack) >= VANILLA_SWORD_SPEED - 0.01;
        PackRules.Found<Boolean> none = file(stack, PackRules.Item::noMastery);
        WeaponMastery mastery = none == null ? masteryOf(stack) : none.value() ? null : file(stack, PackRules.Item::mastery).value();
        PackRules.Found<Boolean> finesse = file(stack, PackRules.Item::finesse);
        return new WeaponProfile(mastery, finesse != null ? finesse.value() : stack.is(FINESSE) || lightSword);
    }

    /** What a pack's file says about an item, or null. */
    public static <T> PackRules.Found<T> file(ItemStack stack, Function<PackRules.Item, T> field) {
        return PackRules.item(ForgeRegistries.ITEMS.getKey(stack.getItem()).toString(), (id, tag) -> stack.is(TagKey.create(Registries.ITEM, new ResourceLocation(tag))), field);
    }

    private static WeaponMastery masteryOf(ItemStack stack) {
        for (var entry : MASTERIES.entrySet()) {
            if (stack.is(entry.getValue())) return entry.getKey();
        }
        Item item = stack.getItem();
        if (item instanceof SwordItem) {
            double speed = attackSpeed(stack);
            if (speed > VANILLA_SWORD_SPEED + 0.15) return WeaponMastery.NICK;
            return speed < VANILLA_SWORD_SPEED - 0.15 ? WeaponMastery.GRAZE : WeaponMastery.SAP;
        }
        if (item instanceof AxeItem || item instanceof TridentItem) return WeaponMastery.TOPPLE;
        if (item instanceof BowItem) return WeaponMastery.VEX;
        if (item instanceof CrossbowItem) return WeaponMastery.SLOW;
        if (item instanceof ShovelItem) return WeaponMastery.PUSH;
        if (item instanceof PickaxeItem) return WeaponMastery.SAP;
        if (item instanceof HoeItem) return WeaponMastery.NICK;
        return null;
    }

    /** Nothing that was made for hitting: an empty hand, but also bread or a torch. */
    public static boolean isBare(ItemStack stack) {
        return stack.isEmpty() || !(stack.getItem() instanceof ProjectileWeaponItem) && of(stack).mastery() == null
                && !stack.getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE);
    }

    /** How much of a bonus per hit this weapon should carry: 1 for a sword, more for slower weapons. */
    static double weight(ItemStack stack, boolean ranged, boolean bare) {
        if (bare || !TtrpgConfig.SLOW_WEAPONS_HIT_HARDER.get()) return 1;
        double speed = ranged && stack.getItem() instanceof ProjectileWeaponItem ? 1 : attackSpeed(stack); // a full draw takes a second
        return Math.max(0.6, Math.min(2, VANILLA_SWORD_SPEED / Math.max(0.1, speed)));
    }

    public static double attackSpeed(ItemStack stack) {
        double speed = 4.0;
        for (AttributeModifier mod : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED)) {
            if (mod.getOperation() == AttributeModifier.Operation.ADDITION) speed += mod.getAmount();
        }
        return speed;
    }
}
