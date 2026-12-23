package com.dfwm.ttrpg.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** What is left of something limited: gems for spell slots, flames for uses of a feature, a bar for large pools. */
final class Uses {
    static final int BAR = 62;

    private Uses() {}

    static void pictures(GuiGraphics g, int left, int most, boolean slots, int color, int x, int y) {
        Art.Piece full = slots ? Art.Piece.GEM : Art.Piece.FLAME;
        Art.Piece empty = slots ? Art.Piece.GEM_EMPTY : Art.Piece.FLAME_EMPTY;
        for (int i = 0; i < most; i++) Art.piece(g, i < left ? full : empty, x + i * 9, y, 7, 7, i < left ? color : Art.WHITE);
    }

    static void bar(GuiGraphics g, Font font, int left, int most, int color, int x, int y) {
        Art.piece(g, Art.Piece.PLAQUE, x, y, BAR, 11, 0xFFDCDCDC);
        int w = left == 0 ? 0 : Math.max(4, BAR * left / most);
        if (w > 0) Art.piece(g, Art.Piece.MAIN, x, y, w, 11, Art.fade(color, 0x70));
        String number = left + " / " + most;
        g.drawString(font, number, x + (BAR - font.width(number)) / 2, y + 2, ModUiPalette.TEXT, false);
    }

    /** Centred on x. */
    static void centered(GuiGraphics g, Font font, int left, int most, boolean slots, int color, int x, int y) {
        if (most <= 8) pictures(g, left, most, slots, color, x - (most * 9 - 2) / 2, y);
        else bar(g, font, left, most, color, x - BAR / 2, y - 2);
    }
}
