package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

/** Search, filters and sorting for a window that lists spells: a search field above the list, the filters on the right page. */
final class SpellList {
    static final int BAR = 19;

    private enum Kind {
        DAMAGE("Damage", SpellDef::dealsDamage),
        HEALING("Healing", s -> s.shape() == SpellDef.Shape.HEAL || s.shape() == SpellDef.Shape.HEAL_AREA),
        CONCENTRATION("Concentration", SpellDef::concentration),
        NO_CONCENTRATION("No concentration", s -> !s.concentration()),
        RITUAL("Ritual", SpellDef::ritual),
        QUICK("Quick", SpellDef::quick);

        final String label;
        final Predicate<SpellDef> test;

        Kind(String label, Predicate<SpellDef> test) {
            this.label = label;
            this.test = test;
        }
    }

    private enum Sort {
        LEVEL("Level", Comparator.comparingInt(SpellDef::level).thenComparing(SpellDef::name)),
        NAME("Name", Comparator.comparing(SpellDef::name)),
        ELEMENT("Element", Comparator.<SpellDef>comparingInt(s -> s.dealsDamage() ? s.type().ordinal() : 99).thenComparingInt(SpellDef::level));

        final String label;
        final Comparator<SpellDef> order;

        Sort(String label, Comparator<SpellDef> order) {
            this.label = label;
            this.order = order;
        }
    }

    private final PanelScreen screen;
    private final List<SpellDef> all;
    /** What the ones already picked or prepared are called, or null when that says nothing. */
    private final String heldName;
    private final Predicate<String> held;

    private String query = "";
    private boolean typing;
    private boolean filtering;
    private Boolean wantHeld;
    private Sort sort = Sort.LEVEL;
    private final Set<Integer> levels = new TreeSet<>();
    private final Set<DamageType> elements = new TreeSet<>();
    private final Set<Kind> kinds = new TreeSet<>();

    SpellList(PanelScreen screen, List<SpellDef> all, String heldName, Predicate<String> held) {
        this.screen = screen;
        this.all = all;
        this.heldName = heldName;
        this.held = held;
    }

    /** For a list of options, or null when they aren't spells or too few to search. */
    static SpellList of(PanelScreen screen, List<String> ids, String heldName, Predicate<String> held) {
        if (ids.size() < 9 || SpellRegistry.get(ids.get(0)) == null) return null;
        return new SpellList(screen, ids.stream().map(SpellRegistry::get).toList(), heldName, held);
    }

    /** Goes on with the search and filters of the list this one replaces. */
    SpellList like(SpellList old) {
        if (old == null) return this;
        query = old.query;
        typing = old.typing;
        filtering = old.filtering;
        wantHeld = old.wantHeld;
        sort = old.sort;
        levels.addAll(old.levels);
        elements.addAll(old.elements);
        kinds.addAll(old.kinds);
        return this;
    }

    List<SpellDef> visible() {
        String wanted = query.toLowerCase(Locale.ROOT).trim();
        return all.stream()
                .filter(s -> wanted.isEmpty() || s.name().toLowerCase(Locale.ROOT).contains(wanted) || s.description().toLowerCase(Locale.ROOT).contains(wanted))
                .filter(s -> levels.isEmpty() || levels.contains(s.level()))
                .filter(s -> elements.isEmpty() || s.dealsDamage() && elements.contains(s.type()))
                .filter(s -> kinds.stream().allMatch(k -> k.test.test(s)))
                .filter(s -> wantHeld == null || held.test(s.id()) == wantHeld)
                // A name that matches comes before a description that does
                .sorted(Comparator.<SpellDef>comparingInt(s -> wanted.isEmpty() || s.name().toLowerCase(Locale.ROOT).contains(wanted) ? 0 : 1).thenComparing(sort.order)).toList();
    }

    private int active() {
        return levels.size() + elements.size() + kinds.size() + (wantHeld != null ? 1 : 0);
    }

    private void clear() {
        levels.clear();
        elements.clear();
        kinds.clear();
        wantHeld = null;
        query = "";
    }

    boolean isFiltering() {
        return filtering;
    }

    /** Back to the explanation of a spell. */
    void stopFiltering() {
        filtering = false;
    }

    // --- Drawing ---

    void drawBar(GuiGraphics g, int x, int y, int w) {
        int fw = 48;
        int sw = w - fw - 4;
        Art.piece(g, Art.Piece.PLAQUE, x, y, sw, 15, typing ? Art.WHITE : 0xFFF2F2F2);
        String shown = query;
        while (screen.font().width(shown) > sw - 12) shown = shown.substring(1);
        boolean cursor = typing && Util.getMillis() / 400 % 2 == 0;
        if (query.isEmpty() && !typing) g.drawString(screen.font(), ModUiPalette.fit(screen.font(), "Search spells", sw - 8), x + 4, y + 4, ModUiPalette.TEXT_MUTED, false);
        else g.drawString(screen.font(), shown + (cursor ? "_" : ""), x + 4, y + 4, ModUiPalette.TEXT, false);
        screen.hit("Search", x, y, sw, 15, () -> typing = true);

        int fx = x + sw + 4;
        int n = active();
        boolean over = screen.over(fx, y, fw, 15);
        Art.piece(g, filtering ? Art.Piece.MAIN : over ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON, fx, y, fw, 15, filtering ? screen.accent : Art.WHITE);
        String label = n == 0 ? "Filter" : "Filter " + n;
        g.drawString(screen.font(), label, fx + (fw - screen.font().width(label)) / 2, y + 4, filtering ? ModUiPalette.PAPER : n > 0 ? screen.accent : ModUiPalette.TEXT, false);
        screen.hit("Filter", fx, y, fw, 15, () -> {
            filtering = !filtering;
            screen.resetScroll(1);
        });
    }

    private record Chip(String label, boolean on, Runnable run) {}

    /** The filters, on the right page. */
    void drawFilters(GuiGraphics g) {
        screen.rightPage(g, (x, y, w) -> {
            String found = visible().size() + " of " + all.size();
            g.drawString(screen.font(), PanelScreen.bold("Show"), x, y, screen.accent, false);
            g.drawString(screen.font(), found, x + w - screen.font().width(found), y, ModUiPalette.TEXT_MUTED, false);
            y += 14;
            List<Chip> chips = new ArrayList<>();
            if (heldName != null) {
                chips.add(new Chip(heldName, wantHeld == Boolean.TRUE, () -> wantHeld = wantHeld == Boolean.TRUE ? null : true));
                chips.add(new Chip("Not " + heldName.toLowerCase(Locale.ROOT), wantHeld == Boolean.FALSE, () -> wantHeld = wantHeld == Boolean.FALSE ? null : false));
                y = chips(g, null, chips, x, y, w);
                chips.clear();
            }
            all.stream().map(SpellDef::level).distinct().sorted().forEach(l -> chips.add(new Chip(l == 0 ? "Cantrip" : String.valueOf(l), levels.contains(l), () -> toggle(levels, l))));
            if (chips.size() > 1) y = chips(g, "Spell level", chips, x, y, w);
            chips.clear();
            for (Kind k : Kind.values()) if (all.stream().anyMatch(k.test)) chips.add(new Chip(k.label, kinds.contains(k), () -> toggle(kinds, k)));
            y = chips(g, "Kind", chips, x, y, w);
            chips.clear();
            all.stream().filter(SpellDef::dealsDamage).map(SpellDef::type).distinct().sorted().forEach(t -> chips.add(new Chip(t.getDisplayName(), elements.contains(t), () -> toggle(elements, t))));
            if (!chips.isEmpty()) y = chips(g, "Element", chips, x, y, w);
            chips.clear();
            for (Sort s : Sort.values()) chips.add(new Chip(s.label, sort == s, () -> sort = s));
            y = chips(g, "Sort by", chips, x, y, w);
            return active() == 0 && query.isEmpty() ? y : chips(g, null, List.of(new Chip("Clear everything", false, this::clear)), x, y, w);
        });
    }

    private static <T> void toggle(Set<T> set, T value) {
        if (!set.remove(value)) set.add(value);
    }

    private int chips(GuiGraphics g, String title, List<Chip> chips, int x, int y, int w) {
        if (title != null) {
            g.drawString(screen.font(), title, x, y, ModUiPalette.TEXT_MUTED, false);
            y += 11;
        }
        int at = x;
        for (Chip c : List.copyOf(chips)) {
            int cw = Math.max(16, screen.font().width(c.label) + 8);
            if (at + cw > x + w && at > x) {
                at = x;
                y += 17;
            }
            boolean over = screen.over(at, y, cw, 14);
            Art.piece(g, c.on ? Art.Piece.MAIN : over ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON, at, y, cw, 14, c.on ? screen.accent : Art.WHITE);
            g.drawString(screen.font(), c.label, at + (cw - screen.font().width(c.label) + 1) / 2, y + 3, c.on ? ModUiPalette.PAPER : ModUiPalette.TEXT, false);
            screen.hit(c.label, at, y, cw, 14, () -> {
                c.run.run();
                screen.resetScroll(0);
            });
            at += cw + 3;
        }
        return y + 20;
    }

    int drawEmpty(GuiGraphics g, int x, int y, int w) {
        return screen.text(g, "No spell fits. Change the search or the filter.", x + 6, y + 4, w - 8, ModUiPalette.TEXT_MUTED);
    }

    // --- Input ---

    /** Any click ends typing; a click on the field starts it again. */
    void clicked() {
        typing = false;
    }

    boolean charTyped(char c) {
        if (!typing || !SharedConstants.isAllowedChatCharacter(c)) return typing;
        if (query.length() < 30) query += c;
        screen.resetScroll(0);
        return true;
    }

    /** While typing, letters must not close the window or pick something. */
    boolean keyPressed(int key) {
        if (!typing) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) query = query.substring(0, query.length() - 1);
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) typing = false;
        return key != GLFW.GLFW_KEY_UP && key != GLFW.GLFW_KEY_DOWN;
    }
}
