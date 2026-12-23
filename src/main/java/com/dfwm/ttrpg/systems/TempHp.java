package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Temporary hit points, kept as Minecraft's absorption. They never add up: the larger amount stays. That includes
 * absorption from golden apples and other mods' effects, which vanilla adds on top.
 */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class TempHp {
    /** What a character should have once a vanilla absorption effect has done its adding or taking away. */
    private static final Map<UUID, Float> SETTLE = new HashMap<>();

    private TempHp() {}

    public static void give(LivingEntity e, float amount) {
        e.setAbsorptionAmount(Math.max(e.getAbsorptionAmount(), amount));
    }

    static void clear(ServerPlayer p) {
        p.removeEffect(MobEffects.ABSORPTION);
        SETTLE.remove(p.getUUID());
        p.setAbsorptionAmount(0);
    }

    private static float worth(MobEffectInstance absorption) {
        return 4.0f * (absorption.getAmplifier() + 1);
    }

    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        MobEffectInstance added = event.getEffectInstance();
        if (added.getEffect() != MobEffects.ABSORPTION || !isCharacter(event.getEntity())) return;
        SETTLE.put(event.getEntity().getUUID(), Math.max(event.getEntity().getAbsorptionAmount(), worth(added)));
    }

    /** The effect takes its own points with it, but not larger ones that came from elsewhere. */
    @SubscribeEvent
    public static void onEffectExpired(MobEffectEvent.Expired event) {
        MobEffectInstance gone = event.getEffectInstance();
        if (gone == null || gone.getEffect() != MobEffects.ABSORPTION || !isCharacter(event.getEntity())) return;
        float had = event.getEntity().getAbsorptionAmount();
        if (had > worth(gone)) SETTLE.put(event.getEntity().getUUID(), had);
    }

    private static boolean isCharacter(LivingEntity e) {
        return e instanceof ServerPlayer p && PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).isPresent();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        Float settled = SETTLE.remove(p.getUUID());
        if (settled != null) p.setAbsorptionAmount(settled);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SETTLE.remove(event.getEntity().getUUID());
    }
}
