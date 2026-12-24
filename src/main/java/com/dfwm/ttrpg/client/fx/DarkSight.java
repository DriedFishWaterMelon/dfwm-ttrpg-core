package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.client.ClientSheetState;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

/** Darkvision: black and white as far as it reaches. What lies beyond stays as dark as the place the player is in. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT)
public final class DarkSight {
    private static ShaderInstance shader;
    private static RenderTarget before;
    private static RenderTarget world;
    /** Both glide to their goal, so that nothing snaps. */
    private static float strength;
    private static float beyond = 1;
    private static float reach;
    private static long lastFrame;
    private static boolean worldDrawn;

    private DarkSight() {}

    @Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void onShaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), new ResourceLocation(TtrpgMod.MOD_ID, "darkvision"), DefaultVertexFormat.POSITION), s -> shader = s);
        }
    }

    @SubscribeEvent
    public static void afterWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        worldDrawn = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || shader == null) return;
        CharacterSheet sheet = ClientSheetState.getSheet();
        int blocks = sheet.isCreated() ? sheet.darkvision(mc.level.getGameTime()) : 0;
        long now = System.currentTimeMillis();
        float step = Math.min(1, (now - lastFrame) / 400f);
        lastFrame = now;
        strength = glide(strength, blocks > 0 ? 1 : 0, step);
        if (strength == 0) return;
        if (blocks > 0) reach = blocks;
        beyond = glide(beyond, lightAround(mc, sheet), step);

        RenderTarget main = mc.getMainRenderTarget();
        before = copy(main, before, true);
        draw(main, new Matrix4f(event.getProjectionMatrix()).invert(), false);
        world = copy(main, world, false);
        main.bindWrite(false);
        worldDrawn = true;
    }

    /** The hand is drawn after the world, on top of it. */
    @SubscribeEvent
    public static void beforeWindows(RenderGuiEvent.Pre event) {
        if (!worldDrawn) return;
        worldDrawn = false;
        event.getGuiGraphics().flush();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        before = copy(main, before, false);
        draw(main, new Matrix4f(), true);
    }

    private static float glide(float from, float to, float step) {
        return from < to ? Math.min(to, from + step) : Math.max(to, from - step);
    }

    /** How bright everything out of reach should be: 1 by day under the open sky, little at night or in a cave. */
    private static float lightAround(Minecraft mc, CharacterSheet sheet) {
        long now = mc.level.getGameTime();
        if (sheet.hasBuff("light", now) || sheet.hasBuff("dancing_lights", now) || sheet.hasBuff("daylight", now)) return 1;
        float day = Math.min(1, Math.max(0, (mc.level.getSkyDarken(1) - 0.2f) / 0.8f)); // 0.2 at midnight, 1 at noon
        float sky = mc.level.getBrightness(LightLayer.SKY, BlockPos.containing(mc.player.getEyePosition())) / 15f;
        float darkest = Mine.DARKVISION_BEYOND.get() / 100f;
        return darkest + (1 - darkest) * day * sky;
    }

    private static RenderTarget copy(RenderTarget from, RenderTarget to, boolean depth) {
        if (to == null) to = new TextureTarget(from.width, from.height, true, Minecraft.ON_OSX);
        if (to.width != from.width || to.height != from.height) to.resize(from.width, from.height, Minecraft.ON_OSX);
        if (from.isStencilEnabled() && !to.isStencilEnabled()) to.enableStencil(); // depth can only be copied between equals
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, GL11.GL_COLOR_BUFFER_BIT | (depth ? GL11.GL_DEPTH_BUFFER_BIT : 0), GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        return to;
    }

    private static void draw(RenderTarget main, Matrix4f unproject, boolean handOnly) {
        main.bindWrite(false);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        // The same blending as Minecraft's own shaders, although nothing here is see-through: with any other,
        // the next shader would reset the blending that the dark corners of the screen are drawn with
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        shader.setSampler("Before", before.getColorTextureId());
        shader.setSampler("Depth", before.getDepthTextureId());
        shader.setSampler("World", (world == null ? before : world).getColorTextureId());
        shader.safeGetUniform("Unproject").set(unproject);
        shader.safeGetUniform("Reach").set(reach);
        shader.safeGetUniform("Strength").set(strength);
        shader.safeGetUniform("Beyond").set(beyond);
        shader.safeGetUniform("Fade").set(switch (Mine.DARKVISION_LOOK.get()) {
            case BLACK_AND_WHITE -> 1f;
            case PALE_COLORS -> 0.6f;
            case FULL_COLORS -> 0f;
        });
        shader.safeGetUniform("HandOnly").set(handOnly ? 1f : 0f);
        RenderSystem.setShader(() -> shader);
        BufferBuilder quad = Tesselator.getInstance().getBuilder();
        quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        quad.vertex(-1, -1, 0).endVertex();
        quad.vertex(1, -1, 0).endVertex();
        quad.vertex(1, 1, 0).endVertex();
        quad.vertex(-1, 1, 0).endVertex();
        BufferUploader.drawWithShader(quad.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
