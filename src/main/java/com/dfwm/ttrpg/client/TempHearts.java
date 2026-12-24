package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Mine;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

/**
 * Paints a character's temporary hit points green, over vanilla's yellow hearts. Follows vanilla's layout exactly;
 * a mod that draws its own hearts cancels vanilla's, and then this draws nothing either.
 */
@EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT)
public final class TempHearts {
    private static final ResourceLocation HEARTS = new ResourceLocation(TtrpgMod.MOD_ID, "textures/gui/temp_hearts.png");
    private static int bottom;

    private TempHearts() {}

    @SubscribeEvent
    public static void before(RenderGuiOverlayEvent.Pre event) {
        if (event.getOverlay() == VanillaGuiOverlay.PLAYER_HEALTH.type() && Minecraft.getInstance().gui instanceof ForgeGui gui) bottom = gui.leftHeight;
    }

    @SubscribeEvent
    public static void after(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getOverlay() != VanillaGuiOverlay.PLAYER_HEALTH.type() || !(mc.gui instanceof ForgeGui gui) || !Mine.GREEN_HEARTS.get()) return;
        if (!gui.shouldDrawSurvivalElements() || !(mc.getCameraEntity() instanceof Player p) || !ClientSheetState.getSheet().isCreated()) return;
        int temp = Mth.ceil(p.getAbsorptionAmount());
        if (temp <= 0) return;

        int health = Mth.ceil(p.getHealth());
        float most = Math.max((float) p.getAttributeValue(Attributes.MAX_HEALTH), health);
        int own = Mth.ceil(most / 2.0);
        int all = own + Mth.ceil(temp / 2.0);
        int rows = Mth.ceil((most + temp) / 2.0f / 10.0f);
        int rowHeight = Math.max(10 - (rows - 2), 3);
        int left = event.getWindow().getGuiScaledWidth() / 2 - 91;
        int top = event.getWindow().getGuiScaledHeight() - bottom;
        int hopping = p.hasEffect(MobEffects.REGENERATION) ? gui.getGuiTicks() % Mth.ceil(most + 5.0f) : -1;
        RandomSource shake = RandomSource.create(gui.getGuiTicks() * 312871L); // the same shaking as vanilla's at low health
        for (int i = all - 1; i >= 0; i--) {
            int x = left + i % 10 * 8;
            int y = top - i / 10 * rowHeight;
            if (health + temp <= 4) y += shake.nextInt(2);
            if (i < own && i == hopping) y -= 2;
            if (i < own) continue;
            boolean half = (i - own) * 2 + 1 == temp;
            event.getGuiGraphics().blit(HEARTS, x, y, half ? 9 : 0, 0, 9, 9, 18, 9);
        }
    }
}
