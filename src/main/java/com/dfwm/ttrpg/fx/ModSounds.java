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
        register("cast_fire");
        register("cast_frost");
        register("cast_lightning");
        register("cast_acid");
        register("cast_poison");
        register("cast_holy");
        register("cast_necrotic");
        register("cast_force");
        register("cast_psychic");
        register("cast_nature");
        register("cast_thunder");
        register("cast_stone");
        register("cast_shadow");
        register("cast_heal");
        register("cast_wind");
        register("hit_fire");
        register("hit_frost");
        register("hit_lightning");
        register("hit_acid");
        register("hit_poison");
        register("hit_holy");
        register("hit_necrotic");
        register("hit_force");
        register("hit_psychic");
        register("hit_nature");
        register("hit_thunder");
        register("hit_stone");
        register("hit_shadow");
        register("hit_heal");
        register("hit_wind");
        register("shield");
        register("smite");
        register("teleport");
        register("summon");
        register("rage");
        register("roar");
        register("inspire");
        register("surge");
        register("sneak");
        register("critical");
        register("rest");
        register("level_up");
        register("page");
        register("concentration_lost");
    }

    private ModSounds() {}

    private static void register(String name) {
        BY_NAME.put(name, SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(TtrpgMod.MOD_ID, name))));
    }

    public static SoundEvent get(String name) {
        return BY_NAME.get(name).get();
    }
}
