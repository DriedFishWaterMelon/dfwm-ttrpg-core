package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.block.ScribeTable;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.item.SpellScroll;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.network.ScribeC2SPacket;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.Materials;
import com.dfwm.ttrpg.spell.Scrolls;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The window of the Scribe's Table: prepared spells to write down, and scrolls to learn from. */
public final class ScribeScreen extends PanelScreen {
    private enum Page { Write, Learn }

    private Page page;
    private SpellList search;
    /** The ID of the spell on the right page, or empty for the first. */
    private String shown = "";
    /** What the main button says and whether it works: it is made anew when this changes. */
    private String button = "";

    private ScribeScreen(Page page, String shown) {
        super(null, "Scribe's Table", ModUiPalette.accent(sheet().getCharacterClass()));
        this.page = page;
        this.shown = shown;
        findSpells();
    }

    /** @param held a scroll in the hand is the one the player wants to learn from */
    public static void open(ItemStack held) {
        Minecraft mc = Minecraft.getInstance();
        if (!sheet().isCreated()) {
            ClientInput.hint(mc, "Open your inventory and press the d20 button to create a character first.");
            return;
        }
        SpellDef spell = SpellRegistry.get(SpellScroll.spellId(held));
        boolean learn = spell != null && held.getItem() instanceof SpellScroll && sheet().build().usesSpellbook();
        mc.setScreen(new ScribeScreen(learn ? Page.Learn : Page.Write, learn ? spell.id() : ""));
    }

    private static CharacterSheet sheet() {
        return ClientSheetState.getSheet();
    }

    private static Player player() {
        return Minecraft.getInstance().player;
    }

    /** Spells on the scrolls the player carries, and how many of each. */
    private static Map<SpellDef, Integer> scrolls() {
        Map<SpellDef, Integer> out = new LinkedHashMap<>();
        Inventory all = player().getInventory();
        for (int i = 0; i < all.getContainerSize(); i++) {
            ItemStack stack = all.getItem(i);
            SpellDef spell = stack.getItem() instanceof SpellScroll ? SpellRegistry.get(SpellScroll.spellId(stack)) : null;
            if (spell != null) out.merge(spell, stack.getCount(), Integer::sum);
        }
        return out;
    }

    private List<SpellDef> all() {
        return (page == Page.Learn ? scrolls().keySet().stream() : sheet().getCastableSpells().stream().filter(s -> sheet().knowsSpell(s.id())))
                .sorted(Comparator.comparingInt(SpellDef::level).thenComparing(SpellDef::name)).toList();
    }

    private String whyNot(SpellDef s) {
        return page == Page.Learn ? Scrolls.whyNotCopy(player(), sheet(), s) : Scrolls.whyNotWrite(player(), sheet(), s);
    }

    private SpellDef current() {
        List<SpellDef> all = all();
        return all.stream().filter(s -> s.id().equals(shown)).findFirst().orElse(all.isEmpty() ? null : all.get(0));
    }

    @Override
    protected SpellList spells() {
        return search;
    }

    private void findSpells() {
        SpellList before = search;
        search = SpellList.of(this, all().stream().map(SpellDef::id).toList(), null, id -> true);
        if (search != null) search.like(before);
    }

    // --- Window ---

    @Override
    protected List<Tab> tabs() {
        List<Tab> out = new ArrayList<>();
        for (Page p : Page.values()) {
            out.add(new Tab(p.name(), p == page, false, () -> {
                page = p;
                shown = "";
                search = null;
                findSpells();
                rustle();
                resetScroll(0);
                resetScroll(1);
                rebuildWidgets();
            }));
        }
        return out;
    }

    @Override
    protected String help() {
        return page == Page.Write ? "Write down a prepared spell, to cast it once later." : "Copy a scroll into your spellbook. It is used up.";
    }

    private String label() {
        SpellDef s = current();
        if (s == null) return page == Page.Write ? "No spell to write" : "No scroll to learn from";
        String whyNot = whyNot(s);
        return whyNot != null ? whyNot : page == Page.Write ? "Write scroll" : "Learn spell";
    }

    private boolean works() {
        SpellDef s = current();
        return s != null && whyNot(s) == null;
    }

    @Override
    protected void addButtons(int x, int y, int w) {
        button = label();
        int bw = Math.min(half - 20, w);
        PanelButton main = new PanelButton(x + w - bw, y, bw, button, accent, () -> {
            SpellDef s = current();
            if (s != null) ModNetwork.sendToServer(new ScribeC2SPacket(s.id(), page == Page.Learn));
        }).enabled(works());
        addRenderableWidget(works() ? main : main.tip(button));
    }

    /** Slots, items and scrolls change while the window is open, and the table may be broken or left behind. */
    @Override
    public void tick() {
        if (!sheet().isCreated() || sheet().isDowned() || !player().isAlive() || ScribeTable.isMissing(player())) {
            onClose();
            return;
        }
        if (page == Page.Learn) findSpells();
        if (!button.equals(label())) rebuildWidgets();
    }

    @Override
    protected void drawBody(GuiGraphics g) {
        List<SpellDef> all = all();
        SpellDef current = current();
        Map<SpellDef, Integer> scrolls = page == Page.Learn ? scrolls() : Map.of();
        if (current == null) {
            leftPage(g, (x, y, w) -> text(g, page == Page.Write ? "You have no spells prepared." : "You carry no scrolls.", x + 6, y + 4, w - 8, ModUiPalette.TEXT_MUTED));
            rightPage(g, (x, y, w) -> text(g, page == Page.Write ? "Only characters who cast spells can write scrolls." : "Treasure chests hold spell scrolls, and other casters can write them for you. " + forWhom(), x, y, w, ModUiPalette.TEXT));
            return;
        }
        List<SpellDef> visible = search == null ? all : search.visible();
        leftPage(g, (x, y, w) -> {
            for (SpellDef s : visible) {
                int count = scrolls.getOrDefault(s, 1);
                String tag = (count > 1 ? count + "x  " : "") + (s.isCantrip() ? "" : "Lv " + s.level());
                y = row(g, s.picture(), s.name(), tag, s.concentration(), whyNot(s) != null, s == current, null, x, y, w, () -> {
                    shown = s.id();
                    if (search != null) search.stopFiltering();
                    resetScroll(1);
                    rebuildWidgets();
                });
            }
            return visible.isEmpty() ? search.drawEmpty(g, x, y, w) : y;
        });
        if (search != null && search.isFiltering()) {
            search.drawFilters(g);
            return;
        }
        rightPage(g, (x, y, w) -> {
            Art.icon(g, current.picture(), x, y, 32);
            g.drawString(font, bold(current.name(), w - 40), x + 40, y + 6, accent, false);
            g.drawString(font, current.isCantrip() ? "Cantrip" : "Level " + current.level() + " spell", x + 40, y + 18, ModUiPalette.TEXT_MUTED, false);
            y = needs(g, current, x, y + 40, w);
            if (page == Page.Learn && !sheet().build().usesSpellbook()) y = text(g, forWhom(), x, y, w, ModUiPalette.BAD) + 5;
            else if (whyNot(current) != null) y = text(g, whyNot(current), x, y, w, ModUiPalette.BAD) + 5;
            y = text(g, current.description(), x, y, w, ModUiPalette.TEXT) + 5;
            return traits(g, Details.spell(current).stream().filter(t -> !t.name().equals("Cost") && !t.name().equals("Materials")).toList(), x, y, w); // those are for casting it
        });
    }

    private static String forWhom() {
        return TtrpgConfig.WIZARDS_LEARN_SPELLS.get() ? "Only wizards can learn from scrolls, because they keep a spellbook. Everyone else can cast a scroll once, if the spell is one their class can learn."
                : "Nobody has to learn from scrolls here. Cast them once, if the spell is one your class can learn.";
    }

    /** Everything it takes, with what the player has of it. */
    private int needs(GuiGraphics g, SpellDef s, int x, int y, int w) {
        Player p = player();
        if (page == Page.Learn) {
            if (!sheet().build().usesSpellbook()) return y;
            return need(g, Scrolls.ink(s), x, y, w) + 4;
        }
        for (Materials.Cost c : Scrolls.paper(s)) y = need(g, c, x, y, w);
        if (!s.isCantrip()) {
            int left = sheet().getCurrentSpellSlots()[s.level() - 1];
            y = line(g, "Level " + s.level() + " slot", left + " / 1", left > 0 ? ModUiPalette.GOOD : ModUiPalette.BAD, x, y, w);
        }
        int levels = Scrolls.experience(s);
        if (levels > 0) y = line(g, "XP levels", p.experienceLevel + " / " + levels, p.experienceLevel >= levels || p.getAbilities().instabuild ? ModUiPalette.GOOD : ModUiPalette.BAD, x, y, w);
        return y + 4;
    }

    private int need(GuiGraphics g, Materials.Cost c, int x, int y, int w) {
        int have = Materials.count(player(), c);
        return line(g, c.name() + (c.usedUp() ? "" : " (you keep it)"), have + " / " + c.count(), have >= c.count() || player().getAbilities().instabuild ? ModUiPalette.GOOD : ModUiPalette.BAD, x, y, w);
    }
}
