package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.network.DiceS2CPacket;
import com.dfwm.ttrpg.sheet.DiceTray.Die;
import net.minecraft.ChatFormatting;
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
    /** At normal size. Larger dice need more rows. */
    private static final int PER_ROW = 6;
    private static final int MOST = 12;
    private static final int ROLLING = 250; // milliseconds in which the numbers still change
    private static final int FADE = 400;
    private static final List<Integer> SHEET = List.of(4, 6, 8, 10, 12, 20);

    private record Roll(DiceS2CPacket what, long since) {
        /** Longer texts stay a little longer. */
        int lasts() {
            return (int) (Mine.DICE_SECONDS.get() * 1000) + Math.min(1500, what.text().length() * 25);
        }
    }

    private static final List<Roll> SHOWN = new ArrayList<>();

    private DicePictures() {}

    public static void add(DiceS2CPacket roll) {
        Minecraft mc = Minecraft.getInstance();
        boolean chat = Mine.DICE_IN_CHAT.get();
        if (chat) mc.gui.getChat().addMessage(Component.literal(roll.text()).withStyle(ChatFormatting.GRAY));
        if (Mine.DICE_PICTURES.get()) show(roll);
        else if (!chat && roll.important() && mc.player != null) mc.player.displayClientMessage(Component.literal(roll.text()), true);
        if (Minecraft.getInstance().screen instanceof PanelScreen) PanelScreen.say(Component.literal(roll.text()));
    }

    private static void show(DiceS2CPacket roll) {
        SHOWN.add(new Roll(roll, Util.getMillis()));
        while (SHOWN.size() > Mine.DICE_AT_ONCE.get()) SHOWN.remove(0);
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
        List<Roll> fit = new ArrayList<>(); // the newest ones, when there is no room for all
        int all = 0;
        for (int i = SHOWN.size() - 1; i >= 0; i--) {
            int h = height(font, SHOWN.get(i), room, height);
            if (!fit.isEmpty() && all + h > height - 80) break;
            fit.add(0, SHOWN.get(i));
            all += h;
        }
        Mine.Place place = Mine.DICE_PLACE.get();
        int y = switch (place.down) {
            case 0 -> place.across == 1 ? 32 : 6; // below the health of bosses
            case 1 -> Math.max(4, height / 2 - all / 2);
            default -> Math.max(4, height - all - 48); // above the hotbar and the chat field
        };
        for (Roll r : fit) {
            long left = r.lasts() - (now - r.since);
            int alpha = (int) Math.min(255, left * 255 / FADE);
            draw(g, font, r, width, y, room, size(r, height), alpha, now);
            y += height(font, r, room, height);
        }
    }

    private static List<FormattedCharSequence> lines(Font font, Roll r, int room) {
        if (!Mine.DICE_TEXT.get()) return List.of();
        int hidden = r.what.dice().size() - MOST;
        return font.split(Component.literal((hidden > 0 ? "+" + hidden + " dice. " : "") + r.what.text()), room);
    }

    private static int perRow(int size) {
        return PER_ROW / size;
    }

    private static int rows(Roll r, int size) {
        return (Math.min(MOST, r.what.dice().size()) + perRow(size) - 1) / perRow(size);
    }

    /** What the player chose, or smaller when many dice would fill the screen. */
    private static int size(Roll r, int screenHeight) {
        int size = Mine.DICE_SIZE.get();
        while (size > 1 && rows(r, size) * (SIZE + 1) * size > screenHeight * 3 / 5) size--;
        return size;
    }

    /** Where something this wide starts. */
    private static int left(int screen, int w) {
        return switch (Mine.DICE_PLACE.get().across) {
            case 0 -> 6;
            case 1 -> (screen - w) / 2;
            default -> screen - 6 - w;
        };
    }

    private static int tint() {
        Mine.DiceColor color = Mine.DICE_COLOR.get();
        return color == Mine.DiceColor.MY_CLASS ? ModUiPalette.lighter(ModUiPalette.ofClass(ClientSheetState.getSheet().getCharacterClass())) & 0xFFFFFF : color.tint;
    }

    private static int height(Font font, Roll r, int room, int screenHeight) {
        int size = size(r, screenHeight);
        return rows(r, size) * (SIZE + 1) * size + lines(font, r, room).size() * 10 + 6;
    }

    /** @param i which one of the roll, so that they don't all spin alike */
    private static void die(GuiGraphics g, Font font, Die d, int i, int x, int y, int size, boolean rolling, int alpha, long now) {
        int look = SHEET.indexOf(d.sides());
        if (look < 0) look = 1;
        int faded = d.counts() ? alpha : alpha * 2 / 5;
        int plain = tint();
        int tint = d.sides() != 20 || rolling || !d.counts() ? plain : d.value() == 20 ? 0xA8E890 : d.value() == 1 ? 0xF09A90 : plain;
        int shown = rolling ? 1 + (int) ((now / 50 * 7 + i * 5L) % d.sides()) : d.value();
        String number = String.valueOf(shown);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size, size, 1);
        Art.die(g, look, 0, 0, Art.fade(tint, faded));
        if (faded > 8) g.drawString(font, number, (SIZE - font.width(number) + 1) / 2, d.sides() == 4 ? 10 : d.sides() == 6 ? 6 : d.sides() == 10 ? 9 : 8, Art.fade(ModUiPalette.TEXT, faded), false);
        g.pose().popPose();
    }

    private static final List<Die> SAMPLE = List.of(new Die(20, 14, true), new Die(8, 5, true));
    private static long sampleSince;

    /** Spins the sample again. */
    static void trySample() {
        sampleSince = Util.getMillis();
    }

    /** Two dice as the player's settings have them. @return the y below them */
    static int sample(GuiGraphics g, Font font, int x, int y) {
        long now = Util.getMillis();
        int size = Mine.DICE_SIZE.get();
        int step = (SIZE + 1) * size;
        for (int i = 0; i < SAMPLE.size(); i++) die(g, font, SAMPLE.get(i), i, x + i * step, y, size, Mine.DICE_SPIN.get() && now - sampleSince < ROLLING * 2, 255, now);
        return y + step + 4;
    }

    private static void draw(GuiGraphics g, Font font, Roll r, int width, int y, int room, int size, int alpha, long now) {
        List<Die> dice = r.what.dice();
        int n = Math.min(MOST, dice.size());
        boolean rolling = Mine.DICE_SPIN.get() && now - r.since < ROLLING;
        int perRow = perRow(size);
        for (int i = 0; i < n; i++) {
            int inRow = Math.min(perRow, n - i / perRow * perRow);
            int x = left(width, inRow * (SIZE + 1) * size - size) + i % perRow * (SIZE + 1) * size;
            die(g, font, dice.get(i), i, x, y + i / perRow * (SIZE + 1) * size, size, rolling, alpha, now);
        }
        y += rows(r, size) * (SIZE + 1) * size + 1;
        if (alpha <= 8) return; // the font draws nearly invisible text solid
        for (FormattedCharSequence line : lines(font, r, room)) {
            g.drawString(font, line, left(width, font.width(line)), y, Art.fade(0xFFFFFF, alpha), true);
            y += 10;
        }
    }
}
