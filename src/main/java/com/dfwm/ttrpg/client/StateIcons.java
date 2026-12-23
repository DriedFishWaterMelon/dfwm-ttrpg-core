package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.States;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

import java.util.function.Consumer;

/** The mod's own pictures on status effects. Concentration shows the spell it is about. */
public final class StateIcons implements IClientMobEffectExtensions {
    private final States.State state;

    private StateIcons(States.State state) {
        this.state = state;
    }

    public static void init(States.State state, Consumer<IClientMobEffectExtensions> consumer) {
        consumer.accept(new StateIcons(state));
    }

    private boolean concentration() {
        return state.id.equals(States.CONCENTRATION);
    }

    private static SpellDef spell() {
        return SpellRegistry.get(ClientSheetState.getSheet().getConcentratingSpellId());
    }

    private void draw(GuiGraphics g, int x, int y) {
        SpellDef spell = concentration() ? spell() : null;
        String icon = spell != null ? spell.id() : state.id;
        if (state.id.equals(States.SMITE)) {
            long now = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
            icon = ClientSheetState.getSheet().activeBuffs(now).stream().filter(b -> b.startsWith("smite:")).findFirst().map(b -> b.substring(6)).orElse("divine_smite");
        }
        Art.icon(g, icon, x, y, 16);
        if (!concentration()) return;
        Art.piece(g, Art.Piece.LIGHT, x + 8, y + 8, 9, 9, 0xD0101018);
        Art.piece(g, Art.Piece.MIND, x + 9, y + 9, 7, 7, Art.WHITE);
    }

    @Override
    public boolean renderInventoryIcon(MobEffectInstance instance, EffectRenderingInventoryScreen<?> screen, GuiGraphics g, int x, int y, int blitOffset) {
        draw(g, x + 1, y + 8);
        return true;
    }

    @Override
    public boolean renderGuiIcon(MobEffectInstance instance, Gui gui, GuiGraphics g, int x, int y, float z, float alpha) {
        g.setColor(1, 1, 1, alpha);
        draw(g, x + 4, y + 4);
        g.setColor(1, 1, 1, 1);
        return true;
    }

    @Override
    public boolean renderInventoryText(MobEffectInstance instance, EffectRenderingInventoryScreen<?> screen, GuiGraphics g, int x, int y, int blitOffset) {
        SpellDef spell = concentration() ? spell() : null;
        if (spell == null) return false;
        Font font = Minecraft.getInstance().font;
        g.drawString(font, "Concentrating", x + 28, y + 6, 0x7F7F7F);
        String time = MobEffectUtil.formatDuration(instance, 1.0f).getString();
        g.drawString(font, ModUiPalette.fit(font, spell.name(), 82 - font.width(time)), x + 28, y + 16, 0xFFFFFF);
        g.drawString(font, time, x + 113 - font.width(time), y + 16, 0x7F7F7F);
        return true;
    }
}
