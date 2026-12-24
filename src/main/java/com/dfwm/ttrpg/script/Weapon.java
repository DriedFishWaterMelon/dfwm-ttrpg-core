package com.dfwm.ttrpg.script;

import com.dfwm.ttrpg.systems.WeaponProfile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.regex.Pattern;

/** What strikes: a held item, or bare hands. Weapons of other mods are judged by their speed and their name. */
public final class Weapon {
    private static final Pattern BLUNT = Pattern.compile("mace|hammer|club|staff|flail|maul|cudgel");
    private static final Pattern POLE = Pattern.compile("spear|trident|pike|lance|halberd|glaive|staff|partisan|polearm|javelin");
    private static final Pattern POINTED = Pattern.compile("dagger|rapier|knife|arrow");
    private static final double SLOW = 1.15;
    private static final double QUICK = 1.75;

    /** slashing, piercing or bludgeoning. */
    public final String wound;
    public final boolean unarmed;
    /** Slow and strong like an axe, or a bow. */
    public final boolean heavy;
    public final boolean finesse;
    /** Bows and crossbows, wherever they are held. */
    public final boolean ranged;
    /** It left the hand. */
    public final boolean thrown;
    /** Spears, staffs and the like. */
    public final boolean pole;

    private Weapon(ItemStack stack, boolean bare, boolean thrown) {
        String name = ForgeRegistries.ITEMS.getKey(stack.getItem()).getPath();
        double speed = WeaponProfile.attackSpeed(stack);
        unarmed = bare;
        this.thrown = thrown;
        ranged = !bare && stack.getItem() instanceof ProjectileWeaponItem;
        heavy = !bare && (ranged || speed <= SLOW);
        finesse = !bare && !ranged && WeaponProfile.of(stack).finesse();
        pole = !bare && POLE.matcher(name).find();
        if (bare || BLUNT.matcher(name).find() || stack.getItem() instanceof ShovelItem) wound = "bludgeoning";
        else if (ranged || pole || POINTED.matcher(name).find() || stack.getItem() instanceof TridentItem || stack.getItem() instanceof PickaxeItem
                || stack.getItem() instanceof SwordItem && speed >= QUICK) wound = "piercing";
        else wound = "slashing";
    }

    public static Weapon of(ItemStack stack, boolean bare, boolean thrown) {
        return new Weapon(stack, bare, thrown);
    }

    static Weapon held(ItemStack stack) {
        return new Weapon(stack, WeaponProfile.isBare(stack), false);
    }
}
