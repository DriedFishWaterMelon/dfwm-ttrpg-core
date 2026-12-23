package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.network.DiceS2CPacket;
import com.dfwm.ttrpg.sheet.DiceTray.Die;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** The dice you just rolled, at the middle right of the screen. They fade after a moment and nothing stays. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DicePictures {
    private static final int SIZE = 22;
    private static final int PER_ROW = 6;
    private static final int MOST = 12;
    private static final int ROLLING = 250; // milliseconds in which the numbers still change
    private static final int FADE = 400;
    private static final List<Integer> SHEET = List.of(4, 6, 8, 10, 12, 20);

    private record Roll(DiceS2CPacket what, long since) {
        /** Longer texts stay a little longer. */
        int lasts() {
            return 2000 + Math.min(1500, what.text().length() * 25);
        }
    }

    private static final List<Roll> SHOWN = new ArrayList<>();

    private DicePictures() {}

    public static void add(DiceS2CPacket roll) {
        SHOWN.add(new Roll(roll, Util.getMillis()));
        while (SHOWN.size() > 3) SHOWN.remove(0);
        if (Minecraft.getInstance().screen instanceof PanelScreen) PanelScreen.say(Component.literal(roll.text()));
    }

    @SubscribeEvent
    public static void onRegister(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("dice", DicePictures::render);
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        long now = Util.getMillis();
        SHOWN.removeIf(r -> now - r.since > r.lasts());
        if (SHOWN.isEmpty() || Minecraft.getInstance().options.hideGui) return;
        Font font = Minecraft.getInstance().font;
        int room = Math.min(150, width / 3);
        int all = 0;
        for (Roll r : SHOWN) all += height(font, r, room);
        int y = Math.max(4, height / 2 - all / 2);
        for (Roll r : SHOWN) {
            long left = r.lasts() - (now - r.since);
            int alpha = (int) Math.min(255, left * 255 / FADE);
            draw(g, font, r, width - 6, y, room, alpha, now);
            y += height(font, r, room);
        }
    }

    private static List<FormattedCharSequence> lines(Font font, Roll r, int room) {
        return font.split(Component.literal(r.what.text()), room);
    }

    private static int rows(Roll r) {
        return (Math.min(MOST, r.what.dice().size()) + PER_ROW - 1) / PER_ROW;
    }

    private static int height(Font font, Roll r, int room) {
        return rows(r) * (SIZE + 1) + lines(font, r, room).size() * 10 + 6;
    }

    private static void draw(GuiGraphics g, Font font, Roll r, int right, int y, int room, int alpha, long now) {
        List<Die> dice = r.what.dice();
        int n = Math.min(MOST, dice.size());
        boolean rolling = now - r.since < ROLLING;
        for (int i = 0; i < n; i++) {
            Die d = dice.get(i);
            int inRow = Math.min(PER_ROW, n - i / PER_ROW * PER_ROW);
            int x = right - (inRow - i % PER_ROW) * (SIZE + 1) + 1;
            int top = y + i / PER_ROW * (SIZE + 1);
            int look = SHEET.indexOf(d.sides());
            if (look < 0) look = 1;
            int faded = d.counts() ? alpha : alpha * 2 / 5;
            int tint = d.sides() != 20 || rolling || !d.counts() ? 0xFFFFFF : d.value() == 20 ? 0xA8E890 : d.value() == 1 ? 0xF09A90 : 0xFFFFFF;
            Art.die(g, look, x, top, Art.fade(tint, faded));
            int shown = rolling ? 1 + (int) ((now / 50 * 7 + i * 5L) % d.sides()) : d.value();
            String number = String.valueOf(shown);
            if (faded > 8) g.drawString(font, number, x + (SIZE - font.width(number) + 1) / 2, top + (d.sides() == 4 ? 10 : d.sides() == 6 ? 6 : d.sides() == 10 ? 9 : 8), Art.fade(ModUiPalette.TEXT, faded), false);
        }
        y += rows(r) * (SIZE + 1) + 1;
        if (alpha <= 8) return; // the font draws nearly invisible text solid
        String more = dice.size() > MOST ? "+" + (dice.size() - MOST) + " dice. " : "";
        for (FormattedCharSequence line : font.split(Component.literal(more + r.what.text()), room)) {
            g.drawString(font, line, right - font.width(line), y, Art.fade(0xFFFFFF, alpha), true);
            y += 10;
        }
    }
}
