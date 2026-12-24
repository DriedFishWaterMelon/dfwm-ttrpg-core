package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.data.Subclass;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The Adventurer's Handbook: every class, subclass and spell there is, those of addons too, to read at any time. */
public final class HandbookScreen extends PanelScreen {
    private enum Page { Classes, Subclasses, Spells }

    /** The book falls open where it was closed. */
    private static Page page = Page.Classes;
    private static final Map<Page, String> SHOWN = new EnumMap<>(Page.class);
    /** Only spells of this class, by name, or empty for all. */
    private static String spellsOf = "";

    private SpellList search;
    /** The name the list still has to scroll to. */
    private String wanted = "";

    private HandbookScreen() {
        super(null, "Adventurer's Handbook", ModUiPalette.accent(ClientSheetState.getSheet().getCharacterClass()));
        findSpells();
    }

    public static void open() {
        CharacterSheet sheet = ClientSheetState.getSheet();
        if (sheet.isCreated()) SHOWN.putIfAbsent(Page.Classes, sheet.getCharacterClass().name());
        Minecraft.getInstance().setScreen(new HandbookScreen());
    }

    // --- What is in it ---

    private static List<Subclass> subclasses() {
        return CharacterClass.values().stream().flatMap(c -> subclasses(c).stream()).toList();
    }

    /** Every window has a Content of its own, so the data one goes by its full name. */
    private static List<Subclass> subclasses(CharacterClass c) {
        return com.dfwm.ttrpg.data.Content.subclasses(c);
    }

    private static CharacterClass reader() {
        return spellsOf.isEmpty() ? null : CharacterClass.get(spellsOf);
    }

    /** Without the spells behind a feature's button, which no class can learn. */
    private static List<SpellDef> spellsFor(CharacterClass c) {
        return SpellRegistry.all().stream().filter(s -> c == null ? !s.classes().isEmpty() : learns(c.spellLists(), s)).sorted(Comparator.comparingInt(SpellDef::level).thenComparing(SpellDef::name)).toList();
    }

    private static boolean learns(Collection<CharacterClass> lists, SpellDef s) {
        return lists.stream().anyMatch(s.classes()::contains);
    }

    private void findSpells() {
        search = null;
        if (page != Page.Spells) return;
        CharacterSheet sheet = ClientSheetState.getSheet();
        CharacterBuild mine = sheet.isCreated() ? sheet.build() : null;
        boolean casts = mine != null && mine.castsSpells();
        Set<CharacterClass> lists = casts ? mine.spellLists() : Set.of();
        search = SpellList.of(this, spellsFor(reader()).stream().map(SpellDef::id).toList(), casts ? "For you" : null, id -> learns(lists, SpellRegistry.get(id)));
    }

    private void turnTo(Page to) {
        page = to;
        findSpells();
        rustle();
        resetScroll(0);
        resetScroll(1);
        rebuildWidgets();
    }

    /** Opens another page at one of its names. */
    private void turnTo(Page to, String id, String name) {
        SHOWN.put(to, id);
        wanted = name;
        turnTo(to);
    }

    private void show(String id) {
        SHOWN.put(page, id);
        if (search != null) search.stopFiltering();
        resetScroll(1);
    }

    // --- Window ---

    @Override
    protected SpellList spells() {
        return search;
    }

    @Override
    protected List<Tab> tabs() {
        List<Tab> out = new ArrayList<>();
        for (Page p : Page.values()) {
            out.add(new Tab(p.name(), p == page, false, () -> {
                spellsOf = "";
                turnTo(p);
            }));
        }
        return out;
    }

    @Override
    protected String scene() {
        return switch (page) {
            case Classes -> "camp";
            case Subclasses -> "stones";
            case Spells -> "castle";
        };
    }

    @Override
    protected String help() {
        return switch (page) {
            case Classes -> "What each class can do, level by level.";
            case Subclasses -> "The ways to follow a class. You choose one as you grow.";
            case Spells -> reader() == null ? "Every spell there is." : "Spells for the " + reader().getDisplayName() + ".";
        };
    }

    @Override
    protected void addButtons(int x, int y, int w) {
        if (page == Page.Spells && reader() != null) addRenderableWidget(new PanelButton(x, y, 80, "All spells", 0, () -> {
            spellsOf = "";
            turnTo(Page.Spells);
        }));
        addRenderableWidget(new PanelButton(x + w - 80, y, 80, "Close", 0, this::onClose));
    }

    @Override
    protected void drawBody(GuiGraphics g) {
        switch (page) {
            case Classes -> drawClasses(g);
            case Subclasses -> drawSubclasses(g);
            case Spells -> drawSpells(g);
        }
        if (!wanted.isEmpty()) {
            reveal(wanted);
            wanted = "";
        }
    }

    private void drawClasses(GuiGraphics g) {
        CharacterClass picked = CharacterClass.get(SHOWN.getOrDefault(Page.Classes, ""));
        CharacterClass now = picked != null ? picked : CharacterClass.values().iterator().next();
        leftPage(g, (x, y, w) -> {
            for (CharacterClass c : CharacterClass.values()) y = row(g, c.getIcon(), c.getDisplayName(), "", c == now, null, x, y, w, () -> show(c.name()));
            return y;
        });
        List<Press> more = new ArrayList<>();
        List<Subclass> ways = subclasses(now);
        if (!ways.isEmpty()) more.add(new Press("Its subclasses", () -> turnTo(Page.Subclasses, ways.get(0).id(), ways.get(0).name())));
        if (now.castsSpells()) more.add(new Press("Its spells", () -> {
            spellsOf = now.name();
            turnTo(Page.Spells);
        }));
        detail(g, now.getIcon(), now.getDisplayName(), now.getDifficulty(), now.getDescription(), Details.clazz(now), more);
    }

    private void drawSubclasses(GuiGraphics g) {
        List<Subclass> all = subclasses();
        if (all.isEmpty()) return;
        String id = SHOWN.getOrDefault(Page.Subclasses, "");
        Subclass now = all.stream().filter(s -> s.id().equals(id)).findFirst().orElse(all.get(0));
        leftPage(g, (x, y, w) -> {
            for (CharacterClass c : CharacterClass.values()) {
                List<Subclass> ways = subclasses(c);
                if (ways.isEmpty()) continue;
                g.drawString(font, bold(c.getDisplayName()), x + 6, y + 5, accent, false);
                y += 16;
                for (Subclass s : ways) y = row(g, s.icon(), s.name(), "", s == now, null, x, y, w, () -> show(s.id()));
                y += 4;
            }
            return y;
        });
        CharacterClass c = CharacterClass.byId(now.clazz());
        detail(g, now.icon(), now.name(), c.getDisplayName() + " subclass", now.description(), Details.subclass(now),
                List.of(new Press("About the " + c.getDisplayName(), () -> turnTo(Page.Classes, c.name(), c.getDisplayName()))));
    }

    private void drawSpells(GuiGraphics g) {
        List<SpellDef> all = spellsFor(reader());
        List<SpellDef> visible = search == null ? all : search.visible();
        String id = SHOWN.getOrDefault(Page.Spells, "");
        SpellDef now = all.stream().filter(s -> s.id().equals(id)).findFirst().orElse(all.isEmpty() ? null : all.get(0));
        leftPage(g, (x, y, w) -> {
            for (SpellDef s : visible) y = row(g, s.picture(), s.name(), s.isCantrip() ? "" : "Lv " + s.level(), s.concentration(), false, s == now, null, x, y, w, () -> show(s.id()));
            return visible.isEmpty() && search != null ? search.drawEmpty(g, x, y, w) : y;
        });
        if (search != null && search.isFiltering()) {
            search.drawFilters(g);
            return;
        }
        if (now == null) return;
        List<Details.Trait> traits = new ArrayList<>(Details.spell(now));
        String who = CharacterClass.values().stream().filter(c -> now.classes().contains(c)).map(CharacterClass::getDisplayName).collect(Collectors.joining(", "));
        if (!who.isEmpty()) traits.add(0, new Details.Trait("For", who));
        detail(g, now.picture(), now.name(), now.isCantrip() ? "Cantrip" : "Level " + now.level() + " spell", now.description(), traits);
    }
}
