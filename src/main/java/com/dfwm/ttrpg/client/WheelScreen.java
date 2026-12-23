package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.client.Actives.Active;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.spell.Materials;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Chooses which spell or feature is active. Hold the key, point and let go; or tap the key and click. Never uses anything.
 * A group opens a wheel of its own: push past its edge, let go on it, or click it. */
public final class WheelScreen extends Screen {
    private static final int DEAD_ZONE = 14;
    private static final int MAX_PER_PAGE = 18;
    private static final long TAP_MS = 250;

    /** @param level the spell level, or -1 */
    private record Page(int level, List<Active> slices) {}

    private final KeyMapping key;
    private final boolean spells;
    private final List<Active> all;
    /** The group whose wheel is shown, or null for the first wheel. */
    private Active open;
    private boolean inside = true;
    /** One page for every spell level. Features only get more pages when they don't fit on one. */
    private final List<Page> pages = new ArrayList<>();
    private final String activeId;
    private final int accent;
    private final long openedAt = System.currentTimeMillis();
    private boolean held = true; // until the opening key press is let go
    private int page;
    /** The slot level being chosen, and for which spell. */
    private int slot = Actives.slot();
    private String slotFor;
    private List<List<int[]>> wedges = List.of();
    private int wedgeRadius;

    public WheelScreen(boolean spells, KeyMapping key) {
        super(Component.literal(spells ? "Spells" : "Features"));
        this.key = key;
        this.spells = spells;
        var sheet = ClientSheetState.getSheet();
        this.accent = ModUiPalette.accent(sheet.getCharacterClass());
        this.all = spells ? Actives.spells(sheet) : Actives.grouped(sheet);
        this.activeId = (spells ? Actives.spell(sheet) : Actives.feature(sheet)).id();
        this.slotFor = activeId;
        show(null);
    }

    /** The slot level this spell would become active with, or 0 when there is no choice. */
    private int slotOf(Active a) {
        if (a.slots().isEmpty()) return 0;
        return a.id().equals(slotFor) && a.slots().contains(slot) ? slot : a.slots().get(0);
    }

    /** Shows a group's own wheel, or the first one. */
    private void show(Active group) {
        open = group;
        pages.clear();
        page = 0;
        List<Active> all = group == null ? this.all : group.inside();
        for (int level = spells ? 0 : -1; level <= (spells ? 9 : -1); level++) {
            int l = level;
            List<Active> here = all.stream().filter(a -> a.level() == l).toList();
            if (here.isEmpty()) continue;
            int parts = (here.size() + MAX_PER_PAGE - 1) / MAX_PER_PAGE;
            int each = (here.size() + parts - 1) / parts; // evenly, so there is never a last page with one lonely slice
            for (int i = 0; i < here.size(); i += each) pages.add(new Page(level, here.subList(i, Math.min(here.size(), i + each))));
        }
        for (int i = 0; i < pages.size(); i++) if (pages.get(i).slices.stream().anyMatch(a -> a.holds(activeId))) page = i;
    }

    // --- Layout ---

    private List<Active> slices() {
        return pages.get(page).slices;
    }

    private String label(int i) {
        int level = pages.get(i).level;
        return level < 0 ? String.valueOf(i + 1) : level == 0 ? "Cantrips" : String.valueOf(level);
    }

    /** The page whose tab is there, or -1. */
    private int tabAt(double mx, double my) {
        if (pages.size() < 2 || my < tabsY() || my >= tabsY() + 15) return -1;
        int x = tabsX();
        for (int i = 0; i < pages.size(); i++) {
            int w = tabWidth(i);
            if (mx >= x && mx < x + w) return i;
            x += w + 2;
        }
        return -1;
    }

    private int tabWidth(int i) {
        return Math.max(17, font.width(label(i)) + 10);
    }

    private int tabsX() {
        int all = -2;
        for (int i = 0; i < pages.size(); i++) all += tabWidth(i) + 2;
        return (width - all) / 2;
    }

    private int tabsY() {
        return Math.max(2, centerY() - outer() - 19);
    }

    private int centerY() {
        return height / 2 - 4;
    }

    private int outer() {
        return Art.WHEELS[height / 2 - 30 >= Art.WHEELS[0] ? 0 : 1];
    }

    private int inner() {
        return outer() / 2;
    }

    private Active sliceAt(double mx, double my) {
        List<Active> slices = slices();
        double dx = mx - width / 2.0;
        double dy = my - centerY();
        if (dx * dx + dy * dy < DEAD_ZONE * DEAD_ZONE) return null;
        return slices.get(sliceOf(dx, dy, slices.size()));
    }

    private static int sliceOf(double dx, double dy, int count) {
        double turn = Math.atan2(dx, -dy) / (Math.PI * 2); // 0 is up, clockwise
        return Math.floorMod((int) Math.floor(turn * count + 0.5), count);
    }

    /** The name of the open group, or empty. For automated checks. */
    public String openGroup() {
        return open == null ? "" : open.name();
    }

    /** Where a slice's icon is. For automated checks. */
    public int[] reveal(String name) {
        int[] at = find(name);
        if (at != null) return at;
        for (Active a : all) {
            if (a.inside().stream().noneMatch(m -> m.name().equals(name))) continue;
            show(a);
            return find(name);
        }
        return null;
    }

    private int[] find(String name) {
        for (int p = 0; p < pages.size(); p++) {
            List<Active> slices = pages.get(p).slices;
            for (int i = 0; i < slices.size(); i++) {
                if (!slices.get(i).name().equals(name)) continue;
                page = p;
                return iconCenter(i, slices.size());
            }
        }
        return null;
    }

    private int[] iconCenter(int i, int n) {
        double a = Math.PI * 2 * i / n;
        int r = (inner() + outer()) / 2 + (n > 12 ? 6 : 0);
        return new int[]{width / 2 + (int) Math.round(Math.sin(a) * r), centerY() - (int) Math.round(Math.cos(a) * r)};
    }

    // --- Input ---

    private void choose(Active slice, boolean strongest) {
        if (slice != null && slice.isGroup()) {
            show(slice);
            return;
        }
        onClose();
        if (slice == null) return;
        if (spells) Actives.chooseSpell(slice, strongest && !slice.slots().isEmpty() ? slice.slots().get(slice.slots().size() - 1) : slotOf(slice));
        else Actives.chooseFeature(slice);
        ClientInput.announce(slice, spells, spells ? Actives.slot() : 0);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int tab = tabAt(mx, my);
        Active slice = sliceAt(mx, my);
        if (tab >= 0) page = tab;
        else if (open != null && (slice == null || button == 1)) show(null);
        else choose(slice, button == 1);
        return true;
    }

    /** With the key held, pushing outwards over a group opens it, and the pointer starts from the middle again. */
    @Override
    public void mouseMoved(double mx, double my) {
        boolean was = inside;
        inside = Math.hypot(mx - width / 2.0, my - centerY()) < outer();
        if (!held || !was || inside) return;
        Active slice = sliceAt(mx, my);
        if (!slice.isGroup()) return;
        show(slice);
        var window = minecraft.getWindow();
        GLFW.glfwSetCursorPos(window.getWindow(), window.getScreenWidth() / 2.0, (double) centerY() * window.getScreenHeight() / height);
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (key.matches(code, scan)) {
            if (!held) onClose();
            return true;
        }
        if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
            int wanted = code - GLFW.GLFW_KEY_0;
            for (int i = pages.size() - 1; i >= 0; i--) if (spells ? pages.get(i).level == wanted : i == wanted - 1) page = i;
            return true;
        }
        return super.keyPressed(code, scan, mods);
    }

    @Override
    public boolean keyReleased(int code, int scan, int mods) {
        if (!key.matches(code, scan) || !held) return super.keyReleased(code, scan, mods);
        held = false;
        if (System.currentTimeMillis() - openedAt > TAP_MS) choose(sliceAt(mouseX(), mouseY()), false);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (!key.matchesMouse(button) || !held) return super.mouseReleased(mx, my, button);
        held = false;
        if (System.currentTimeMillis() - openedAt > TAP_MS) choose(sliceAt(mx, my), false);
        return true;
    }

    /** A drawn bow or raised shield stays up: Minecraft forgets a held mouse button while a window is open. */
    @Override
    public void removed() {
        if (minecraft.player != null && minecraft.player.isUsingItem() && ClientInput.isHeld(minecraft, minecraft.options.keyUse)) minecraft.options.keyUse.setDown(true);
    }

    private double mouseX() {
        return minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth();
    }

    private double mouseY() {
        return minecraft.mouseHandler.ypos() * height / minecraft.getWindow().getScreenHeight();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        Active over = sliceAt(mx, my);
        if (over != null && over.slots().size() > 1) {
            int at = over.slots().indexOf(slotOf(over)) + (int) Math.signum(delta);
            slot = over.slots().get(Math.max(0, Math.min(over.slots().size() - 1, at)));
            slotFor = over.id();
            return true;
        }
        if (delta != 0) page = Math.floorMod(page - (int) Math.signum(delta), pages.size());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- Drawing ---

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = width / 2;
        int cy = centerY();
        int inner = inner();
        int outer = outer();
        List<Active> slices = slices();
        Active hovered = sliceAt(mouseX, mouseY);
        g.fill(0, 0, width, height, 0x50000000);
        Art.wheel(g, cx, cy, outer);
        for (int i = 0; i < slices.size(); i++) {
            // A tinted slice shows what is active and what is pointed at
            int light = slices.get(i) == hovered ? 0x58 : slices.get(i).holds(activeId) ? 0x2C : 0;
            if (light > 0 && slices.size() > 1) wedge(g, i, slices.size(), light);
        }
        int size = iconSize(slices.size());
        for (int i = 0; i < slices.size(); i++) {
            int[] at = iconCenter(i, slices.size());
            if (!slices.get(i).ready()) g.setColor(1, 1, 1, 0.3f);
            Art.icon(g, slices.get(i).icon(), at[0] - size / 2, at[1] - size / 2, size);
            if (slices.get(i).mind()) {
                Art.piece(g, Art.Piece.LIGHT, at[0] + size / 2 - 5, at[1] + size / 2 - 5, 9, 9, ModUiPalette.PAPER);
                Art.piece(g, Art.Piece.MIND, at[0] + size / 2 - 4, at[1] + size / 2 - 4, 7, 7, accent);
            }
            g.setColor(1, 1, 1, 1);
            if (slices.get(i).isGroup()) for (int dot = -1; dot <= 1; dot++) g.fill(at[0] + dot * 4 - 1, at[1] + size / 2 + 2, at[0] + dot * 4 + 1, at[1] + size / 2 + 4, 0xFF000000 | accent);
        }

        // Centre: the one pointed at, the way back, or the active one
        Active told = hovered != null ? hovered : open;
        for (Active a : all) {
            if (told == null && a.id().equals(activeId)) told = a;
            for (Active m : a.inside()) if (told == null && m.id().equals(activeId)) told = m;
        }
        List<FormattedCharSequence> lines = font.split(Component.literal(told.name()), inner * 2 - 18);
        int raised = slotOf(told) > told.level() && told.slots().size() > 1 && told.id().equals(slotFor) ? slotOf(told) : 0;
        String cost = raised > 0 ? "Level " + raised + " slot" : told.cost();
        int left = raised > 0 ? ClientSheetState.getSheet().getCurrentSpellSlots()[raised - 1] : told.left();
        int most = raised > 0 ? ClientSheetState.getSheet().getMaxSpellSlots()[raised - 1] : told.most();
        boolean both = most > 0 && !cost.isEmpty();
        int y = cy - lines.size() * 5 - (both ? 14 : 9);
        centered(g, told == open ? "Click: back" : told.isGroup() ? "Open" : told.id().equals(activeId) ? "Active" : "Choose", cx, y, ModUiPalette.TEXT_MUTED);
        y += 11;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, cx - font.width(line) / 2, y, ModUiPalette.TEXT, false);
            y += 10;
        }
        if (most > 0) {
            Uses.centered(g, font, left, most, spells, accent, cx, y + 2);
            y += 12;
        }
        centered(g, ModUiPalette.fit(font, cost, inner * 2 - 12), cx, y + 1, told.ready() ? ModUiPalette.TEXT : ModUiPalette.BAD);

        List<String> keys = new ArrayList<>();
        String ends = spells ? Actives.endsOnCast(ClientSheetState.getSheet(), SpellRegistry.get(told.id())) : null;
        String needs = spells && SpellRegistry.get(told.id()) != null ? Materials.missing(minecraft.player, ClientSheetState.getSheet(), SpellRegistry.get(told.id())) : null;
        if (needs != null) keys.add(needs);
        if (ends != null) keys.add("Casting it ends " + ends);
        if (hovered != null && hovered.slots().size() > 1) keys.add("Scroll: stronger slot   Right click: strongest");
        else if (pages.size() > 1) keys.add(spells ? "Scroll or 0 to 9: spell level" : "Scroll: more");
        if (open != null && told != open && height - cy - outer >= 45) keys.add("Right click: back");
        strip(g, Turns.words(told.description()), String.join("   ", keys), cy + outer + 4);
        tabs(g, tabAt(mouseX, mouseY));
    }

    /** The largest size that fits and still shows every pixel of the icon as a whole square. */
    private int iconSize(int count) {
        int size = count <= 8 ? 32 : count <= 16 ? 24 : 20;
        while (size > 16 && size * minecraft.getWindow().getGuiScale() % 16 != 0) size--;
        return size;
    }

    private void centered(GuiGraphics g, String text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    private void tabs(GuiGraphics g, int over) {
        if (pages.size() < 2) return;
        int x = tabsX();
        for (int i = 0; i < pages.size(); i++) {
            int w = tabWidth(i);
            boolean now = i == page;
            Art.piece(g, now ? Art.Piece.MAIN : i == over ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON, x, tabsY(), w, 15, now ? accent : Art.WHITE);
            g.drawString(font, label(i), x + (w - font.width(label(i)) + 1) / 2, tabsY() + 4, now ? ModUiPalette.PAPER : ModUiPalette.TEXT, false);
            x += w + 2;
        }
    }

    private void strip(GuiGraphics g, String text, String keys, int y) {
        int room = Math.min(330, width - 20);
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(Component.literal(text), room));
        int fits = Math.max(1, (height - y - 4) / 10 - (keys.isEmpty() ? 0 : 1));
        if (lines.size() > fits) lines = new ArrayList<>(lines.subList(0, fits));
        int own = lines.size();
        if (!keys.isEmpty()) lines.add(font.split(Component.literal(keys), room).get(0));
        int w = lines.stream().mapToInt(font::width).max().orElse(0);
        Art.piece(g, Art.Piece.BUTTON_OFF, width / 2 - w / 2 - 6, y, w + 12, 4 + lines.size() * 10, Art.WHITE);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), (width - font.width(lines.get(i))) / 2, y + 3 + i * 10, i < own ? ModUiPalette.TEXT : ModUiPalette.TEXT_MUTED, false);
    }

    /** Tints one slice pixel by pixel, so its edge has the same steps as the rest of the art. */
    private void wedge(GuiGraphics g, int index, int count, int alpha) {
        if (wedges.size() != count || wedgeRadius != outer()) {
            wedges = rows(outer(), count);
            wedgeRadius = outer();
        }
        int cx = width / 2;
        int cy = centerY();
        for (int[] run : wedges.get(index)) g.fill(cx + run[0], cy + run[2], cx + run[1], cy + run[2] + 1, alpha << 24 | accent & 0xFFFFFF);
    }

    /** For every slice its pixel rows as {from x, to x, y}, measured from the middle. */
    private static List<List<int[]>> rows(int outer, int count) {
        List<List<int[]>> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) rows.add(new ArrayList<>());
        for (int y = -outer; y < outer; y++) {
            int from = 0;
            int slice = -1;
            for (int x = -outer; x <= outer; x++) {
                double r = Math.hypot(x + 0.5, y + 0.5);
                int here = r < outer / 2.0 || r >= outer ? -1 : sliceOf(x + 0.5, y + 0.5, count);
                if (here == slice) continue;
                if (slice >= 0) rows.get(slice).add(new int[]{from, x, y});
                slice = here;
                from = x;
            }
        }
        return rows;
    }
}
