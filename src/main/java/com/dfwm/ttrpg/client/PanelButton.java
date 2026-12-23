package com.dfwm.ttrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** A button on the page. The main one of a screen is filled with the accent colour. */
public class PanelButton extends AbstractButton {
    private final int accent;
    private final Runnable onPress;

    /** @param accent fill for the main button, or 0 for a quiet one */
    public PanelButton(int x, int y, int width, String label, int accent, Runnable onPress) {
        super(x, y, width, 20, Component.literal(label));
        this.accent = accent;
        this.onPress = onPress;
    }

    /** Whether this is the main button of the window. */
    boolean isMain() {
        return accent != 0;
    }

    public PanelButton enabled(boolean enabled) {
        this.active = enabled;
        return this;
    }

    public PanelButton tip(String text) {
        setTooltip(Tooltip.create(Component.literal(text)));
        return this;
    }

    @Override
    public void onPress() {
        onPress.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean main = accent != 0 && active;
        int x = getX();
        int y = getY();
        boolean lit = active && isHoveredOrFocused();
        Art.piece(g, main ? lit ? Art.Piece.MAIN_HOVER : Art.Piece.MAIN : !active ? Art.Piece.BUTTON_OFF : lit ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON,
                x, y, width, height, main ? accent : Art.WHITE);
        Font font = Minecraft.getInstance().font;
        String text = ModUiPalette.fit(font, getMessage().getString(), width - 8);
        g.drawString(font, text, x + (width - font.width(text) + 1) / 2, y + 6, main ? ModUiPalette.PAPER : active ? ModUiPalette.TEXT : ModUiPalette.TEXT_MUTED, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
