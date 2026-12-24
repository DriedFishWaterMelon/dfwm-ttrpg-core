package com.dfwm.ttrpg.fx;

import com.dfwm.ttrpg.TtrpgMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashMap;
import java.util.Map;

/** The mod's own sounds. The files and where they come from are listed in CREDITS.md. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, TtrpgMod.MOD_ID);
    private static final Map<String, RegistryObject<SoundEvent>> BY_NAME = new HashMap<>();

    static {
        register("cast_acid");
        register("cast_arcane");
        register("cast_eldritch");
        register("cast_fire");
        register("cast_force");
        register("cast_frost");
        register("cast_heal");
        register("cast_holy");
        register("cast_lightning");
        register("cast_nature");
        register("cast_necrotic");
        register("cast_poison");
        register("cast_psychic");
        register("cast_shadow");
        register("cast_stone");
        register("cast_thunder");
        register("cast_wind");
        register("concentration_lost");
        register("critical");
        register("critical.low");
        register("hit_acid");
        register("hit_acid.low");
        register("hit_arcane");
        register("hit_eldritch");
        register("hit_eldritch.low");
        register("hit_fire");
        register("hit_fire.low");
        register("hit_force");
        register("hit_force.low");
        register("hit_frost");
        register("hit_frost.low");
        register("hit_heal");
        register("hit_heal.low");
        register("hit_holy");
        register("hit_holy.low");
        register("hit_lightning");
        register("hit_lightning.low");
        register("hit_nature");
        register("hit_nature.low");
        register("hit_necrotic");
        register("hit_necrotic.low");
        register("hit_poison");
        register("hit_poison.low");
        register("hit_psychic");
        register("hit_shadow");
        register("hit_shadow.low");
        register("hit_stone");
        register("hit_stone.low");
        register("hit_thunder");
        register("hit_thunder.low");
        register("hit_wind");
        register("inspire");
        register("level_up");
        register("page");
        register("rage");
        register("rest");
        register("roar");
        register("shield");
        register("shield.low");
        register("smite");
        register("smite.low");
        register("sneak");
        register("summon");
        register("surge");
        register("teleport");
    }

    private ModSounds() {}

    private static void register(String name) {
        BY_NAME.put(name, SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(TtrpgMod.MOD_ID, name))));
    }

    /** What sounds together with this one and gives it weight, or null. */
    public static SoundEvent low(String name) {
        return BY_NAME.containsKey(name + ".low") ? get(name + ".low") : null;
    }

    public static SoundEvent get(String name) {
        return BY_NAME.get(name).get();
    }
}
