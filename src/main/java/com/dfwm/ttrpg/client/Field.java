package com.dfwm.ttrpg.client;

import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** A place to type something short on a page. */
final class Field {
    static final int HEIGHT = 15;
    private static final int LONGEST = 30;

    String text = "";
    boolean typing;

    void draw(GuiGraphics g, PanelScreen screen, String label, String hint, int x, int y, int w, Runnable onClick) {
        Art.piece(g, Art.Piece.PLAQUE, x, y, w, HEIGHT, typing ? Art.WHITE : 0xFFF2F2F2);
        String shown = text;
        while (screen.font().width(shown) > w - 12) shown = shown.substring(1);
        boolean cursor = typing && Util.getMillis() / 400 % 2 == 0;
        if (text.isEmpty() && !typing) g.drawString(screen.font(), ModUiPalette.fit(screen.font(), hint, w - 8), x + 4, y + 4, ModUiPalette.TEXT_MUTED, false);
        else g.drawString(screen.font(), shown + (cursor ? "_" : ""), x + 4, y + 4, ModUiPalette.TEXT, false);
        screen.hit(label, x, y, w, HEIGHT, () -> {
            onClick.run();
            typing = true;
        });
    }

    /** @return whether the letter was meant for this field */
    boolean charTyped(char c) {
        if (typing && SharedConstants.isAllowedChatCharacter(c) && text.length() < LONGEST) text += c;
        return typing;
    }

    /** While typing, letters must not close the window or pick something. */
    boolean keyPressed(int key) {
        if (!typing) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE && !text.isEmpty()) text = text.substring(0, text.length() - 1);
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) typing = false;
        return key != GLFW.GLFW_KEY_UP && key != GLFW.GLFW_KEY_DOWN;
    }
}
