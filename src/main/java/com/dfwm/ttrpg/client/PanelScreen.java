package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.fx.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Every character window is an open book: bookmarks on top for tabs or steps, what is being decided and the list on the
 * left page, the explanation on the right page, and the main button always at its bottom right.
 */
public abstract class PanelScreen extends Screen {
    protected static final int PAD = 10;
    protected static final int LINE = 10;
    protected static final int ROW = 20;
    private static final int TABS_H = 19;
    private static final int FOOTER_H = 30;

    /** @param run null when it can't be opened yet */
    public record Tab(String label, boolean current, boolean done, Runnable run) {}

    protected interface Content {
        /** Draws from y down and returns the y below it. */
        int draw(int x, int y, int w);
    }

    private static final class Pane {
        int x, y, w, h, content;
        double scroll;

        int max() {
            return Math.max(0, content - h);
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private record Hit(String label, int x, int y, int w, int h, Pane pane, Runnable run) {}

    protected final Screen parent;
    protected int accent;
    /** The book's corner and size, half of it (a page), and where the left and right pages have room. */
    protected int px, py, pw, ph, half, bodyY, bodyH, rightY, rightH;
    private int top;
    private List<FormattedCharSequence> helpLines = List.of();
    private final Pane[] panes = {new Pane(), new Pane()};
    private final List<Hit> hits = new ArrayList<>();
    private Pane drawing;
    private Pane dragging;
    private int mouseX, mouseY;

    protected PanelScreen(Screen parent, String title, int accent) {
        super(Component.literal(title));
        this.parent = parent;
        this.accent = accent;
    }

    final Font font() {
        return font;
    }

    /** Search and filters, when this window lists many spells. */
    protected SpellList spells() {
        return null;
    }

    // --- Messages ---

    private static Component message;
    private static long messageUntil;

    /** Messages of the game are hidden behind an open window, so it shows them itself for a moment. */
    public static void say(Component text) {
        message = text;
        messageUntil = Util.getMillis() + 2500 + Math.min(2500, text.getString().length() * 40L);
    }

    private void drawMessage(GuiGraphics g) {
        if (message == null || Util.getMillis() > messageUntil) return;
        List<FormattedCharSequence> lines = font.split(Component.literal(message.getString()), pw - 80);
        int w = lines.stream().mapToInt(font::width).max().orElse(0) + 14;
        int h = lines.size() * LINE + 9;
        int x = (width - w) / 2;
        int y = py + ph - FOOTER_H - h - 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Art.piece(g, Art.Piece.MAIN, x, y, w, h, accent);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), x + 7, y + 5 + i * LINE, ModUiPalette.PAPER, false);
        g.pose().popPose();
    }

    // --- What each window fills in ---

    protected List<Tab> tabs() {
        return List.of();
    }

    /** The landscape behind the title, or null for plain paper. */
    protected String scene() {
        for (Tab t : tabs()) {
            if (t.current()) return switch (t.label()) {
                case "Species", "Traits" -> "forest";
                case "Background" -> "village";
                case "Class", "Spells", "Write", "Learn" -> "castle";
                case "Abilities", "Skills" -> "stones";
                default -> "camp";
            };
        }
        return "camp";
    }

    /** One line under the title. */
    protected abstract String help();

    /** Short text at the right of the title. */
    protected String progress() {
        return "";
    }

    protected abstract void drawBody(GuiGraphics g);

    protected abstract void addButtons(int x, int y, int w);

    // --- Layout ---

    @Override
    protected void init() {
        pw = Math.min(width - 12, 480);
        ph = Math.min(height - 12, 270);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        half = pw / 2;
        top = tabs().isEmpty() ? py : py + TABS_H - 4;
        measure();
        rightY = top + 10;
        rightH = py + ph - FOOTER_H - rightY;
        addButtons(px + PAD, py + ph - 25, pw - 2 * PAD);
    }

    /** The help text may need more than one line, and the list starts below it. */
    private void measure() {
        List<FormattedCharSequence> all = font.split(Component.literal(Turns.words(help())), half - PAD - 12);
        helpLines = all.subList(0, Math.min(3, all.size()));
        bodyY = top + 22 + helpLines.size() * LINE + 3;
        bodyH = py + ph - FOOTER_H - bodyY;
    }

    @Override
    public void added() {
        rustle();
    }

    /** The sound of a turning page. */
    protected static void rustle() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.get("page"), 0.95f + (float) Math.random() * 0.1f, Mine.PAGE_VOLUME.get() / 100f));
    }

    protected final void resetScroll(int pane) {
        panes[pane].scroll = 0;
    }

    // --- Drawing ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        mouseX = mx;
        mouseY = my;
        hits.clear();
        if (minecraft.level == null) renderDirtBackground(g);
        else g.fill(0, 0, width, height, Mine.DIM_BEHIND.get() * 255 / 100 << 24);
        measure();
        drawTabs(g, false);
        Art.book(g, scene(), px, top, pw, py + ph - top);
        drawTabs(g, true);
        String progress = progress();
        int room = half - PAD - 12 - (progress.isEmpty() ? 0 : font.width(progress) + 8);
        g.drawString(font, bold(titleFor(room), room), px + PAD, top + 10, ModUiPalette.TEXT, false);
        g.drawString(font, progress, px + half - 12 - font.width(progress), top + 10, accent, false);
        for (int i = 0; i < helpLines.size(); i++) g.drawString(font, helpLines.get(i), px + PAD, top + 22 + i * LINE, ModUiPalette.TEXT_MUTED, false);
        drawBody(g);
        super.render(g, mx, my, partialTick);
        drawMessage(g);
    }

    /** The bookmarks: the open one lies on the page, the others stick out from behind it. */
    private void drawTabs(GuiGraphics g, boolean open) {
        List<Tab> tabs = tabs();
        // Spare width is shared evenly, so a long label gets the room it needs
        int spare = pw - 16;
        for (Tab t : tabs) spare -= font.width(t.label()) + 10;
        int next = px + 8;
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            int x = next;
            int w = i == tabs.size() - 1 ? px + pw - 8 - x : font.width(t.label()) + 10 + spare / tabs.size();
            next += w;
            if (t.current() != open) continue;
            boolean over = t.run() != null && !t.current() && over(x, py, w, TABS_H - 4);
            int up = t.current() || over ? 0 : 2;
            if (t.current()) Art.piece(g, Art.Piece.TAB_NOW, x + 2, py, w - 4, 20, accent);
            else Art.piece(g, Art.Piece.TAB, x + 2, py + up, w - 4, 17, over ? Art.WHITE : 0xFFE6E6E6);
            int mark = t.done() && !t.current() ? 10 : 0;
            String label = ModUiPalette.fit(font, t.label(), w - 4 - mark);
            int tx = x + (w - font.width(label) - mark) / 2;
            if (mark > 0) Art.piece(g, Art.Piece.TICK, tx - 1, py + 3 + up, 9, 9, accent);
            g.drawString(font, label, tx + mark, py + 4 + up, t.current() ? ModUiPalette.PAPER : t.run() == null ? ModUiPalette.TEXT_MUTED : ModUiPalette.TEXT, false);
            if (t.run() != null && !t.current()) hit(t.label(), x, py, w, TABS_H - 4, t.run());
        }
    }

    /** A scrolling area. Everything drawn and made clickable inside is clipped to it. */
    protected final void pane(GuiGraphics g, int id, int x, int y, int w, int h, Content content) {
        Pane p = panes[id];
        p.x = x;
        p.y = y;
        p.w = w;
        p.h = h;
        drawing = p;
        g.enableScissor(x, y, x + w, y + h);
        int from = y - (int) p.scroll;
        p.content = content.draw(x, from, w - 6) - from;
        g.disableScissor();
        drawing = null;
        p.scroll = Mth.clamp(p.scroll, 0, p.max());
        if (p.max() > 0) {
            int handle = Math.max(12, h * h / p.content);
            int top = y + (int) ((h - handle) * p.scroll / p.max());
            Art.piece(g, Art.Piece.HANDLE, x + w - 4, top, 4, handle, Art.WHITE);
        }
    }

    protected final boolean over(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && (drawing == null || drawing.contains(mouseX, mouseY));
    }

    protected final void hit(String label, int x, int y, int w, int h, Runnable run) {
        hits.add(new Hit(label, x, y, w, h, drawing, run));
    }

    /** Leaves out "Wizard: " in front when there is no room; the bookmarks say it already. */
    private String titleFor(int room) {
        String full = getTitle().getString();
        int colon = full.indexOf(": ");
        return colon < 0 || font.width(bold(full)) <= room ? full : Character.toUpperCase(full.charAt(colon + 2)) + full.substring(colon + 3);
    }

    /** Bold text, shortened to fit. */
    protected final Component bold(String text, int w) {
        if (font.width(bold(text)) > w && font.width(text) <= w) return Component.literal(text);
        String s = text;
        while (font.width(bold(s)) > w && !s.isEmpty()) s = ModUiPalette.fit(font, text, font.width(s) - 1);
        return bold(s);
    }

    protected static Component bold(String text) {
        return Component.literal(text).withStyle(ChatFormatting.BOLD);
    }

    protected final int text(GuiGraphics g, String text, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(Component.literal(Turns.words(text)), w)) {
            g.drawString(font, line, x, y, color, false);
            y += LINE;
        }
        return y;
    }

    /**
     * One option of a list.
     *
     * @param checked null when it has no checkbox
     */
    protected final int row(GuiGraphics g, String icon, String name, String tag, boolean selected, Boolean checked, int x, int y, int w, Runnable run) {
        return row(g, icon, name, tag, false, false, selected, checked, x, y, w, run);
    }

    /**
     * @param mind marks what needs concentration
     * @param dim  not usable right now
     */
    protected final int row(GuiGraphics g, String icon, String name, String tag, boolean mind, boolean dim, boolean selected, Boolean checked, int x, int y, int w, Runnable run) {
        boolean over = over(x, y, w, ROW);
        if (selected) Art.piece(g, Art.Piece.LIGHT, x + 1, y - 1, w - 1, ROW + 1, Art.fade(accent, 0x34));
        if (over) Art.piece(g, Art.Piece.LIGHT, x + 1, y - 1, w - 1, ROW + 1, 0x14000000);
        if (dim) g.setColor(1, 1, 1, 0.45f);
        Art.icon(g, icon, x + 5, y + 1, 16);
        g.setColor(1, 1, 1, 1);
        int right = x + w - 5;
        if (checked != null) {
            right -= 9;
            Art.piece(g, checked ? Art.Piece.CHECK_ON : Art.Piece.CHECK, right, y + 5, 9, 9, checked ? accent : Art.WHITE);
            if (checked) Art.piece(g, Art.Piece.TICK, right, y + 5, 9, 9, ModUiPalette.PAPER);
            right -= 5;
        }
        g.drawString(font, tag, right - font.width(tag), y + 6, ModUiPalette.TEXT_MUTED, false);
        right -= font.width(tag);
        if (mind) {
            right -= 10;
            Art.piece(g, Art.Piece.MIND, right, y + 7, 7, 7, accent);
        }
        String fitted = ModUiPalette.fit(font, name, right - x - 29);
        if (over && !fitted.equals(name)) setTooltipForNextRenderPass(Component.literal(name));
        g.drawString(font, fitted, x + 25, y + 6, dim ? ModUiPalette.TEXT_MUTED : ModUiPalette.TEXT, false);
        hit(name, x, y, w, ROW, run);
        return y + ROW;
    }

    /** The right page: a large icon and name, then everything the option does. */
    protected final void detail(GuiGraphics g, String icon, String name, String tag, String description, List<Details.Trait> traits) {
        detail(g, icon, name, tag, description, traits, List.of());
    }

    /** One of several small buttons in a row. @param on filled, because it is in use */
    protected record Chip(String label, boolean on, Runnable run) {}

    /** Rows of small buttons, with a title above unless it is null. */
    protected final int chips(GuiGraphics g, String title, List<Chip> chips, int x, int y, int w) {
        if (title != null) {
            g.drawString(font, title, x, y, ModUiPalette.TEXT_MUTED, false);
            y += 11;
        }
        int at = x;
        for (Chip c : chips) {
            int cw = Math.max(16, font.width(c.label) + 8);
            if (at + cw > x + w && at > x) {
                at = x;
                y += 17;
            }
            boolean over = over(at, y, cw, 14);
            Art.piece(g, c.on ? Art.Piece.MAIN : over ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON, at, y, cw, 14, c.on ? accent : Art.WHITE);
            g.drawString(font, c.label, at + (cw - font.width(c.label) + 1) / 2, y + 3, c.on ? ModUiPalette.PAPER : ModUiPalette.TEXT, false);
            hit(c.label, at, y, cw, 14, c.run);
            at += cw + 3;
        }
        return y + 20;
    }

    /** A small button under the name. Without something to run it is only a remark. */
    protected record Press(String label, Runnable run) {}

    protected final void detail(GuiGraphics g, String icon, String name, String tag, String description, List<Details.Trait> traits, List<Press> buttons) {
        rightPage(g, (tx, y, w) -> {
            if (icon != null) {
                Art.icon(g, icon, tx, y, 32);
                g.drawString(font, bold(name, w - 40), tx + 40, y + (tag.isEmpty() ? 12 : 6), accent, false);
                g.drawString(font, tag, tx + 40, y + 18, ModUiPalette.TEXT_MUTED, false);
                y += 38;
            }
            int bx = tx;
            for (Press b : buttons) {
                int bw = font.width(b.label) + 12;
                if (bx > tx && bx + bw > tx + w) {
                    bx = tx;
                    y += 17;
                }
                boolean over = b.run != null && over(bx, y, bw, 14);
                if (b.run != null) {
                    Art.piece(g, over ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON, bx, y, bw, 14, Art.WHITE);
                    hit(b.label, bx, y, bw, 14, b.run);
                }
                g.drawString(font, b.label, bx + (b.run == null ? 0 : 6), y + 3, b.run == null ? accent : ModUiPalette.TEXT, false);
                bx += bw + 4;
            }
            if (!buttons.isEmpty()) y += 19;
            y = text(g, description, tx, y, w, ModUiPalette.TEXT) + 5;
            return traits(g, traits, tx, y, w);
        });
    }

    protected final void rightPage(GuiGraphics g, Content content) {
        pane(g, 1, px + half + 14, rightY, half - 20, rightH, content);
    }

    /** The list on the left page. */
    protected final void leftPage(GuiGraphics g, Content content) {
        SpellList spells = spells();
        int bar = spells == null ? 0 : SpellList.BAR;
        if (spells != null) spells.drawBar(g, px + PAD, bodyY, half - PAD - 14);
        pane(g, 0, px + 4, bodyY + bar, half - 12, bodyH - bar, content);
    }

    protected final int traits(GuiGraphics g, List<Details.Trait> traits, int x, int y, int w) {
        for (Details.Trait t : traits) {
            y = text(g, t.name(), x, y, w, accent);
            y = text(g, t.text(), x, y + 1, w, ModUiPalette.TEXT) + 5;
        }
        return y;
    }

    /** Uses or slots left as small pictures, or as a bar with a number when there are too many to count at a glance. */
    protected final int uses(GuiGraphics g, String name, int left, int most, boolean slots, int x, int y, int w) {
        String shown = ModUiPalette.fit(font, name, w - Math.min(most, 8) * 9 - 6);
        if (!shown.equals(name) && over(x, y, w, 14)) setTooltipForNextRenderPass(Component.literal(name));
        g.drawString(font, shown, x, y + 3, ModUiPalette.TEXT_MUTED, false);
        if (most <= 8) Uses.pictures(g, left, most, slots, accent, x + w - most * 9 + 2, y + 3);
        else Uses.bar(g, font, left, most, accent, x + w - Uses.BAR, y + 1);
        return y + 14;
    }

    /** A name on the left and a value on the right. */
    protected final int line(GuiGraphics g, String name, String value, int color, int x, int y, int w) {
        String fitted = ModUiPalette.fit(font, value, w - font.width(name) - 8);
        if (!fitted.equals(value) && over(x, y, w, 14)) setTooltipForNextRenderPass(Component.literal(value));
        g.drawString(font, name, x, y + 3, ModUiPalette.TEXT_MUTED, false);
        g.drawString(font, fitted, x + w - font.width(fitted), y + 3, color, false);
        return y + 14;
    }

    // --- Input ---

    /** Where something clickable is, scrolled into view. For automated checks. */
    public int[] reveal(String label) {
        List<Hit> best = new ArrayList<>(hits);
        best.sort(Comparator.comparing(h -> !h.label().equals(label))); // the exact name first
        for (Hit h : best) {
            if (!h.label().startsWith(label)) continue;
            int moved = 0;
            Pane p = h.pane();
            if (p != null) {
                int before = (int) p.scroll;
                if (h.y() < p.y) p.scroll -= p.y - h.y();
                if (h.y() + h.h() > p.y + p.h) p.scroll += h.y() + h.h() - p.y - p.h;
                p.scroll = Mth.clamp(p.scroll, 0, p.max());
                moved = (int) p.scroll - before;
                int by = moved;
                hits.replaceAll(o -> o.pane() == p ? new Hit(o.label(), o.x(), o.y() - by, o.w(), o.h(), p, o.run()) : o);
            }
            return new int[]{h.x() + h.w() / 2, h.y() - moved + h.h() / 2};
        }
        return null;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return spells() != null && spells().charTyped(c) || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (spells() != null && spells().keyPressed(key)) return true;
        boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
        if (enter && getFocused() == null) return press(PanelButton::isMain);
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!press(b -> b.getMessage().getString().equals("Back"))) onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private boolean press(Predicate<PanelButton> which) {
        for (var child : children()) {
            if (!(child instanceof PanelButton b) || !b.active || !which.test(b)) continue;
            b.playDownSound(Minecraft.getInstance().getSoundManager());
            b.onPress();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (spells() != null) spells().clicked();
        if (super.mouseClicked(mx, my, button)) {
            setFocused(null);
            return true;
        }
        if (button != 0) return false;
        for (Pane p : panes) {
            if (p.max() > 0 && p.contains(mx, my) && mx >= p.x + p.w - 5) {
                dragging = p;
                return true;
            }
        }
        for (Hit h : List.copyOf(hits)) {
            if (mx >= h.x() && mx < h.x() + h.w() && my >= h.y() && my < h.y() + h.h() && (h.pane() == null || h.pane().contains(mx, my))) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                h.run().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(mx, my, button, dx, dy);
        dragging.scroll = Mth.clamp(dragging.scroll + dy * dragging.content / dragging.h, 0, dragging.max());
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = null;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        for (Pane p : panes) if (mx < px + half == (p == panes[0])) p.scroll = Mth.clamp(p.scroll - delta * ROW, 0, p.max());
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
