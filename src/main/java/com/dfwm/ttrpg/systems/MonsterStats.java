package com.dfwm.ttrpg.systems;

import net.minecraft.world.entity.player.Player;
import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.PackRules;
import com.dfwm.ttrpg.data.PackRules.Found;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.rules.Rules5e;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Function;

/** The 5E side of any monster: what files say about it, or else what its Minecraft attributes suggest. */
public final class MonsterStats {
    /** Where a value comes from when no file has it. */
    public static final String AUTOMATIC = "automatic";
    /** Bosses and their like: control magic doesn't take hold of them. */
    private static final TagKey<EntityType<?>> UNCONTROLLABLE = tag("uncontrollable");
    /** Creatures whose attacks are spells: Silence and Counterspell stop them. */
    private static final TagKey<EntityType<?>> SPELLCASTERS = tag("spellcasters");

    private MonsterStats() {}

    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(TtrpgMod.MOD_ID, name));
    }

    private static <T> Found<T> file(LivingEntity e, Function<PackRules.Monster, T> field) {
        return PackRules.monster(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()).toString(),
                (id, tag) -> e.getType().is(TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(tag))), field);
    }

    /** What is added to its saving throws, without the setting for the whole pack. */
    public static Found<Integer> save(LivingEntity e, Ability a) {
        if (TtrpgConfig.MONSTER_SAVES.get() == TtrpgConfig.MonsterSaves.FIXED) return new Found<>(TtrpgConfig.MONSTER_FIXED_SAVE.get(), "the same for all");
        Found<Integer> written = file(e, m -> m.saves().get(a));
        return written != null ? written : new Found<>(Rules5e.automaticSave(a, e.getMaxHealth(), value(e, Attributes.ATTACK_DAMAGE), value(e, Attributes.KNOCKBACK_RESISTANCE), value(e, Attributes.MOVEMENT_SPEED)), AUTOMATIC);
    }

    private static double value(LivingEntity e, Attribute a) {
        return e.getAttribute(a) == null ? 0 : e.getAttributeValue(a);
    }

    /** Only matters when players roll to hit. */
    public static Found<Integer> armorClass(LivingEntity e) {
        Found<Integer> written = file(e, PackRules.Monster::armorClass);
        return written != null ? written : new Found<>(Mth.clamp(10 + Rules5e.automaticSave(Ability.DEX, 0, 0, 0, value(e, Attributes.MOVEMENT_SPEED)) + e.getArmorValue() / 3, 8, 20), AUTOMATIC);
    }

    public static Found<List<DamageType>> resistances(LivingEntity e) {
        Found<List<DamageType>> written = file(e, PackRules.Monster::resistances);
        return written != null ? written : new Found<>(e.getMobType() == MobType.UNDEAD ? List.of(DamageType.POISON, DamageType.NECROTIC) : List.of(), AUTOMATIC);
    }

    public static Found<List<DamageType>> weaknesses(LivingEntity e) {
        Found<List<DamageType>> written = file(e, PackRules.Monster::weaknesses);
        return written != null ? written : new Found<>(List.of(), AUTOMATIC);
    }

    public static Found<List<DamageType>> immunities(LivingEntity e) {
        Found<List<DamageType>> written = file(e, PackRules.Monster::immunities);
        return written != null ? written : new Found<>(e.fireImmune() ? List.of(DamageType.FIRE) : List.of(), AUTOMATIC);
    }

    /** How much of this kind of magic damage gets through: 0, half, all or double. */
    public static float share(LivingEntity e, DamageType type) {
        if (immunities(e).value().contains(type)) return 0;
        return (resistances(e).value().contains(type) ? 0.5f : 1) * (weaknesses(e).value().contains(type) ? 2 : 1);
    }

    public static Found<Boolean> uncontrollable(LivingEntity e) {
        if (e.getTags().contains("dfwm_ttrpg.uncontrollable")) return new Found<>(true, "a tag on this one creature");
        Found<Boolean> written = file(e, PackRules.Monster::uncontrollable);
        if (written != null) return written;
        if (e.getType().is(UNCONTROLLABLE)) return new Found<>(true, "tag dfwm_ttrpg:uncontrollable");
        // Bosses of other mods often come without the tag
        int boss = TtrpgConfig.BOSS_HEALTH.get();
        boolean huge = boss > 0 && !(e instanceof Player) && e.getMaxHealth() >= boss;
        return new Found<>(huge, huge ? "setting bossHealth, " + boss : "tag dfwm_ttrpg:uncontrollable");
    }

    public static Found<Boolean> spellcaster(LivingEntity e) {
        Found<Boolean> written = file(e, PackRules.Monster::spellcaster);
        return written != null ? written : new Found<>(e.getType().is(SPELLCASTERS), "tag dfwm_ttrpg:spellcasters");
    }
}
