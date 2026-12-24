package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.item.ModItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Boots of Elvenkind: no sound of steps, for players and for whatever listens to the ground. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class QuietSteps {
    /** Monsters farther away than this don't notice the wearer, who must not run. */
    static final double NOTICED_WITHIN = 8;

    private QuietSteps() {}

    static boolean isWearing(Player p) {
        return p.getItemBySlot(EquipmentSlot.FEET).is(ModItems.BOOTS_OF_ELVENKIND.get());
    }

    @SubscribeEvent
    public static void onStep(PlayLevelSoundEvent.AtPosition event) {
        if (isStep(event) && walksAt(event)) event.setCanceled(true);
    }

    /** Sounds name a place, not who made them. */
    private static boolean walksAt(PlayLevelSoundEvent.AtPosition event) {
        Vec3 at = event.getPosition();
        for (Player p : event.getLevel().players()) if (p.position().distanceToSqr(at) < 0.25 && isWearing(p)) return true;
        return false;
    }

    @SubscribeEvent
    public static void onStep(PlayLevelSoundEvent.AtEntity event) {
        if (isStep(event) && event.getEntity() instanceof Player p && isWearing(p)) event.setCanceled(true);
    }

    private static boolean isStep(PlayLevelSoundEvent event) {
        return event.getSound() != null && event.getSound().value().getLocation().getPath().endsWith(".step");
    }

    @SubscribeEvent
    public static void onVibration(VanillaGameEvent event) {
        boolean feet = event.getVanillaEvent() == GameEvent.STEP || event.getVanillaEvent() == GameEvent.HIT_GROUND;
        if (feet && event.getCause() instanceof Player p && isWearing(p)) event.setCanceled(true);
    }
}
