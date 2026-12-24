package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.TtrpgMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Draws the pixel art of the windows, one pixel per GUI pixel. The positions here must match the pictures. */
final class Art {
    /** A piece of widgets.png. Its middle repeats when it is drawn larger, so pixels are never stretched. */
    enum Piece {
        BUTTON(0, 0, 200, 20), BUTTON_HOVER(0, 20, 200, 20), BUTTON_OFF(0, 40, 200, 20), MAIN(0, 60, 200, 20), MAIN_HOVER(0, 80, 200, 20),
        TAB(0, 100, 200, 17), TAB_NOW(0, 206, 200, 20), PLAQUE(0, 120, 200, 32), LIGHT(104, 156, 20, 20),
        STEP(128, 156, 16, 16), STEP_HOVER(146, 156, 16, 16), STEP_OFF(164, 156, 16, 16), HANDLE(184, 156, 4, 16),
        CHECK(104, 180, 9, 9), CHECK_ON(114, 180, 9, 9), TICK(124, 180, 9, 9), GEM(134, 180, 7, 7), GEM_EMPTY(142, 180, 7, 7),
        /** Two rings: this needs concentration. */
        MIND(150, 180, 7, 7), FLAME(158, 180, 7, 7), FLAME_EMPTY(166, 180, 7, 7);

        final int u, v, w, h;

        Piece(int u, int v, int w, int h) {
            this.u = u;
            this.v = v;
            this.w = w;
            this.h = h;
        }
    }

    /** What is made of the same paper as the pages. */
    private static final Set<Piece> OF_PAPER = EnumSet.of(Piece.BUTTON, Piece.BUTTON_HOVER, Piece.BUTTON_OFF, Piece.TAB, Piece.PLAQUE, Piece.STEP, Piece.STEP_HOVER, Piece.STEP_OFF, Piece.HANDLE, Piece.CHECK);

    static final int WHITE = 0xFFFFFFFF;
    /** Wheel sizes that have their own picture, largest first. */
    static final int[] WHEELS = {104, 88};
    private static final int CORNER = 2;
    private static final int[] LEAVES = {0xFFD3CCBC, 0xFFE4DECF, 0xFFC4BCAB, 0xFFD9D2C2};
    private static final Map<String, ResourceLocation> IMAGES = new HashMap<>();

    private static final Map<String, ResourceLocation> ICONS = new HashMap<>();

    private Art() {}

    private static ResourceLocation at(String name) {
        return IMAGES.computeIfAbsent(name, n -> new ResourceLocation(TtrpgMod.MOD_ID, "textures/gui/" + n + ".png"));
    }

    /** Ours by its short name, an addon's as "example:witch". What has no picture gets a d20. */
    private static ResourceLocation findIcon(String name) {
        SpellDef spell = name.contains(":") ? SpellRegistry.get(name) : null;
        String picture = spell != null ? spell.picture() : name;
        int colon = picture.indexOf(':');
        ResourceLocation found = ResourceLocation.tryBuild(colon < 0 ? TtrpgMod.MOD_ID : picture.substring(0, colon), "textures/gui/icon/" + picture.substring(colon + 1) + ".png");
        return found != null && Minecraft.getInstance().getResourceManager().getResource(found).isPresent() ? found : at("d20");
    }

    /** Looks for the pictures again after resources or addons changed. */
    static void forgetIcons() {
        ICONS.clear();
    }

    /** @param size a multiple of 16 real pixels, so every pixel stays square */
    static void icon(GuiGraphics g, String name, int x, int y, int size) {
        g.blit(ICONS.computeIfAbsent(name, Art::findIcon), x, y, size, size, 0, 0, 16, 16, 16, 16);
    }

    static void d20(GuiGraphics g, int x, int y) {
        g.blit(at("d20"), x, y, 0, 0, 16, 16, 16, 16);
    }

    /** @param look which one in dice.png, from d4 to d20 */
    static void die(GuiGraphics g, int look, int x, int y, int tint) {
        color(g, tint);
        RenderSystem.enableBlend();
        g.blit(at("dice"), x, y, look * 22, 0, 22, 22, 132, 22);
        g.setColor(1, 1, 1, 1);
    }

    /** An open book with a faint landscape on top of the left page. */
    static void book(GuiGraphics g, String scene, int x, int y, int w, int h) {
        // The pages underneath, each a little further out and lower
        paper(g);
        for (int i = LEAVES.length - 1; i >= 0; i--) g.fill(x - i - 1, y + 3 + i, x + w + i + 1, y + h + i + 1, LEAVES[i]);
        RenderSystem.enableBlend(); // plain fills and text leave it off, which would make faded art solid
        g.blit(at("book"), x, y, (480 - w) / 2, 0, w, h - 40, 480, 270);
        g.blit(at("book"), x, y + h - 40, (480 - w) / 2, 230, w, 40, 480, 270);
        if (scene != null && Mine.PAGE_PICTURES.get()) g.blit(at("scene_" + scene), x, y, 0, 0, w / 2, 64, 240, 64);
        g.setColor(1, 1, 1, 1);
    }

    private static void paper(GuiGraphics g) {
        color(g, 0xFF000000 | Mine.PAPER.get().tint);
    }

    private static void color(GuiGraphics g, int tint) {
        g.setColor((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, (tint >>> 24) / 255f);
    }

    private static int times(int a, int b) {
        int out = a & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) out |= (a >> shift & 255) * (b >> shift & 255) / 255 << shift;
        return out;
    }

    /** Dark and see-through, because fights go on behind it. */
    static void wheel(GuiGraphics g, int cx, int cy, int radius) {
        int size = radius * 2;
        g.setColor(0.13f, 0.13f, 0.17f, Mine.WHEEL_DARKNESS.get() / 100f);
        RenderSystem.enableBlend();
        g.blit(at("wheel_" + radius), cx - radius, cy - radius, 0, 0, size, size, size, size);
        g.setColor(1, 1, 1, 1);
    }

    /** @param tint multiplied with the picture; its alpha fades it */
    static void piece(GuiGraphics g, Piece p, int x, int y, int w, int h, int tint) {
        color(g, OF_PAPER.contains(p) ? times(tint, Mine.PAPER.get().tint) : tint);
        RenderSystem.enableBlend();
        if (w == p.w && h == p.h) g.blit(at("widgets"), x, y, p.u, p.v, w, h);
        else g.blitNineSliced(at("widgets"), x, y, w, h, CORNER, p.w, p.h, p.u, p.v);
        g.setColor(1, 1, 1, 1);
    }

    static int fade(int color, int alpha) {
        return color & 0xFFFFFF | alpha << 24;
    }
}
