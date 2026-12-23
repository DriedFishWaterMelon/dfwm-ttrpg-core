package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.TtrpgMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** Draws players in Wild Shape as the animal they turned into. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT)
public final class Shapes {
    private static final Map<Integer, LivingEntity> ANIMALS = new HashMap<>();

    private Shapes() {}

    /** @param shape the power's name, or empty to look like a player again */
    public static void set(int player, String shape) {
        ClientLevel level = Minecraft.getInstance().level;
        EntityType<? extends LivingEntity> type = switch (shape) {
            case "wolf_shape" -> EntityType.WOLF;
            case "bear_shape" -> EntityType.POLAR_BEAR;
            case "hawk_shape" -> EntityType.PARROT;
            default -> null;
        };
        LivingEntity animal = type == null || level == null ? null : type.create(level);
        if (animal == null) {
            ANIMALS.remove(player);
            return;
        }
        if (animal instanceof Parrot bird) bird.setVariant(Parrot.Variant.GRAY); // the closest thing to a hawk
        ANIMALS.put(player, animal);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ANIMALS.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        ANIMALS.entrySet().removeIf(e -> {
            if (level == null || e.getValue().level() != level) return true;
            if (level.getEntity(e.getKey()) instanceof Player p) follow(e.getValue(), p);
            return false;
        });
    }

    private static void follow(LivingEntity animal, Player p) {
        animal.tickCount = p.tickCount;
        animal.walkAnimation.update(Math.min(1, p.walkAnimation.speed()), 1);
        animal.setOnGround(p.onGround());
        animal.hurtTime = p.hurtTime;
        animal.setInvisible(p.isInvisible());
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        LivingEntity a = ANIMALS.get(p.getId());
        if (a == null) return;
        event.setCanceled(true);
        a.setPos(p.position());
        a.yBodyRot = p.yBodyRot;
        a.yBodyRotO = p.yBodyRotO;
        a.yHeadRot = p.yHeadRot;
        a.yHeadRotO = p.yHeadRotO;
        a.setXRot(p.getXRot());
        a.xRotO = p.xRotO;
        Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(a).render(a, p.getViewYRot(event.getPartialTick()), event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
    }

    /** Animals have no hands to show. */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Player me = Minecraft.getInstance().player;
        if (me != null && ANIMALS.containsKey(me.getId())) event.setCanceled(true);
    }
}
