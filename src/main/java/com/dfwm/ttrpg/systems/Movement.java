package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

/** Climbing walls and walking on water. Players move themselves on their own computer, so this runs on both sides. */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Movement {
    private Movement() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player p = event.player;
        if (event.phase != TickEvent.Phase.END || p.isSpectator() || p.getAbilities().flying) return;
        PlayerSheetCapability.get(p).filter(s -> s.isCreated() && !s.isDowned()).ifPresent(sheet -> {
            long now = p.level().getGameTime();
            if (p.horizontalCollision && !p.isInWater() && climbs(sheet, now)) climb(p);
            if (sheet.hasBuff("water_walk", now) && !p.isCrouching()) walkOnWater(p);
        });
    }

    private static boolean climbs(CharacterSheet sheet, long now) {
        CharacterBuild b = sheet.build();
        return b.has("acrobatic_movement") || b.has("roving") || b.has("second_story_work") || sheet.hasBuff("spider_climb", now);
    }

    private static void climb(Player p) {
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, p.isCrouching() ? 0.0 : Math.max(v.y, 0.18), v.z);
        p.fallDistance = 0.0f;
    }

    private static void walkOnWater(Player p) {
        BlockPos pos = BlockPos.containing(p.getX(), p.getY() + 0.1, p.getZ());
        FluidState fluid = p.level().getFluidState(pos);
        if (!fluid.is(FluidTags.WATER) || !p.level().getFluidState(pos.above()).isEmpty()) return;
        double surface = pos.getY() + fluid.getHeight(p.level(), pos);
        Vec3 v = p.getDeltaMovement();
        if (p.getY() > surface || v.y > 0.1) return;
        p.setDeltaMovement(v.x, surface - p.getY() > 0.3 ? 0.2 : 0.0, v.z);
        if (surface - p.getY() <= 0.3) p.setPos(p.getX(), surface, p.getZ());
        p.setOnGround(true);
        p.fallDistance = 0.0f;
    }
}
