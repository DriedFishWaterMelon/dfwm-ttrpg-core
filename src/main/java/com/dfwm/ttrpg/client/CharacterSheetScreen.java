package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Choice;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.data.Feature;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.network.ClassActionC2SPacket;
import com.dfwm.ttrpg.network.ClassActionC2SPacket.Action;
import com.dfwm.ttrpg.network.LevelUpC2SPacket;
import com.dfwm.ttrpg.item.AttunedItem;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.network.SetPicksC2SPacket;
import com.dfwm.ttrpg.network.ScribeC2SPacket;
import com.dfwm.ttrpg.rules.Ability;
import com.dfwm.ttrpg.rules.ProficiencyLevel;
import com.dfwm.ttrpg.rules.Rules5e;
import com.dfwm.ttrpg.rules.Skill;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.Scrolls;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.ArmorClass;
import com.dfwm.ttrpg.systems.Cooldowns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** The character sheet: overview, skills, spells and traits as tabs, with resting and level-up always at hand. */
public final class CharacterSheetScreen extends PanelScreen {
    private enum Page { Overview, Skills, Spells, Traits }

    private Page page = Page.Overview;
    private SpellList spells;
    /** The spell that is about to become a scroll, or null. */
    private String writing;
    private int shown; // row picked on the Spells or Traits tab
    private int levelBeforePaying; // set while waiting for the server to confirm a level-up

    public CharacterSheetScreen() {
        super(null, "Character sheet", ModUiPalette.accent(sheet().getCharacterClass()));
    }

    /** Everything written down, whether prepared or not. */
    private static List<SpellDef> allSpells() {
        CharacterSheet s = sheet();
        if (!s.build().usesSpellbook()) return s.getCastableSpells();
        Set<String> ids = new LinkedHashSet<>(s.build().cantrips());
        ids.addAll(s.build().readySpells());
        ids.addAll(s.build().spellbook());
        return ids.stream().map(SpellRegistry::get).filter(Objects::nonNull).sorted(Comparator.comparingInt(SpellDef::level).thenComparing(SpellDef::name)).toList();
    }

    @Override
    protected SpellList spells() {
        return page == Page.Spells ? spells : null;
    }

    private void findSpells() {
        spells = SpellList.of(this, allSpells().stream().map(SpellDef::id).toList(), sheet().build().usesSpellbook() ? "Prepared" : null, sheet()::knowsSpell);
    }

    private static CharacterSheet sheet() {
        return ClientSheetState.getSheet();
    }

    @Override
    protected void init() {
        accent = ModUiPalette.accent(sheet().getCharacterClass()); // may have been changed in the settings
        super.init();
    }

    /** The server sent new numbers. */
    public void refresh() {
        if (!sheet().isCreated()) {
            onClose();
            return;
        }
        SpellList before = spells;
        findSpells();
        if (spells != null) spells.like(before);
        rebuildWidgets();
        if (levelBeforePaying > 0 && sheet().getLevel() > levelBeforePaying) {
            levelBeforePaying = 0;
            openMissing();
        }
    }

    // --- Window ---

    @Override
    public Component getTitle() {
        CharacterBuild b = sheet().build();
        return Component.literal("Level " + b.level + " " + b.species.name() + " " + b.clazz.getDisplayName());
    }

    @Override
    protected List<Tab> tabs() {
        List<Tab> out = new ArrayList<>();
        for (Page p : Page.values()) {
            if (p == Page.Spells && allSpells().isEmpty()) continue;
            out.add(new Tab(p.name(), p == page, false, () -> {
                page = p;
                findSpells();
                rustle();
                shown = 0;
                resetScroll(0);
                resetScroll(1);
                rebuildWidgets();
            }));
        }
        return out;
    }

    @Override
    protected String help() {
        String cast = ClientInput.USE_SPELL.getTranslatedKeyMessage().getString();
        String wheel = ClientInput.SPELL_WHEEL.getTranslatedKeyMessage().getString();
        return switch (page) {
            case Overview -> sheet().build().background.name() + " background";
            case Skills -> "Training bonus +" + sheet().getProficiencyBonus() + ". Trained skills are bold. Click one to roll it.";
            case Spells -> "In play, hold " + wheel + " to choose the active spell and press " + cast + " to cast it.";
            case Traits -> "Everything your species, background and class give you.";
        };
    }

    @Override
    protected void addButtons(int x, int y, int w) {
        CharacterSheet s = sheet();
        addRenderableWidget(new PanelButton(x, y, 40, "Rest", 0, this::openRest));
        List<Choice> change = changeable();
        int used = 106;
        if (!change.isEmpty()) {
            addRenderableWidget(new PanelButton(x + 46, y, half - 68, page == Page.Spells ? "Change spells" : "Change picks", 0, () -> openChanges(change)));
            used = half - 16;
        } else addRenderableWidget(new PanelButton(x + 46, y, 54, "Settings", 0, () -> minecraft.setScreen(new SettingsScreen(this))));
        int bw = Math.min(half - 20, w - used);
        int missing = Choices.missing(s.build()).size();
        int cost = s.levelUpCost();
        if (missing > 0) {
            addRenderableWidget(new PanelButton(x + w - bw, y, bw, missing == 1 ? "Make 1 choice" : "Make " + missing + " choices", accent, this::openMissing));
        } else if (s.getLevel() >= TtrpgConfig.MAX_LEVEL.get()) {
            addRenderableWidget(new PanelButton(x + w - bw, y, bw, "Highest level", accent, () -> {}).enabled(false));
        } else {
            addRenderableWidget(new PanelButton(x + w - bw, y, bw, cost == 0 ? "Level up (free)" : "Level up (" + cost + " XP levels)", accent, () -> minecraft.setScreen(new LevelUp())));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (sheet().isCreated()) super.render(g, mouseX, mouseY, partialTick);
        else onClose();
    }

    @Override
    protected void drawBody(GuiGraphics g) {
        switch (page) {
            case Overview -> drawOverview(g);
            case Skills -> drawSkills(g);
            case Spells -> {
                List<SpellDef> all = allSpells();
                List<SpellDef> visible = spells == null ? all : spells.visible();
                leftPage(g, (x, y, w) -> {
                    for (SpellDef s : visible) y = row(g, s.picture(), s.name(), s.isCantrip() ? "" : "Lv " + s.level(), s.concentration(), !sheet().knowsSpell(s.id()), all.indexOf(s) == shown, null, x, y, w, () -> {
                        shown = all.indexOf(s);
                        if (spells != null) spells.stopFiltering();
                        resetScroll(1);
                    });
                    return visible.isEmpty() ? spells.drawEmpty(g, x, y, w) : y;
                });
                if (spells != null && spells.isFiltering()) {
                    spells.drawFilters(g);
                    return;
                }
                SpellDef s = all.get(Math.min(shown, all.size() - 1));
                if (s.id().equals(writing)) {
                    drawWriting(g, s);
                    return;
                }
                boolean ready = sheet().knowsSpell(s.id());
                Actives.Active active = Actives.spell(sheet());
                boolean isActive = active != null && active.id().equals(s.id());
                List<Details.Trait> traits = new ArrayList<>(Details.spell(s));
                String ends = Actives.endsOnCast(sheet(), s);
                if (ends != null) traits.add(0, new Details.Trait("Right now", "Casting it ends " + ends + "."));
                String tag = (s.isCantrip() ? "Cantrip" : "Level " + s.level() + " spell") + (ready ? "" : ", not prepared");
                List<Press> buttons = new ArrayList<>();
                if (ready) buttons.add(isActive ? new Press("Your active spell", null) : new Press("Make active", () -> Actives.chooseSpell(s.id())));
                if (ready && !TtrpgConfig.SCROLLS_NEED_TABLE.get()) buttons.add(new Press("Write scroll", () -> writing = s.id()));
                else if (ready) traits.add(new Details.Trait("Scroll", "You can write it down at a Scribe's Table."));
                detail(g, s.picture(), s.name(), tag, s.description(), traits, buttons);
            }
            case Traits -> {
                List<Feature> traits = Feature.of(sheet().build());
                leftPage(g, (x, y, w) -> {
                    for (int i = 0; i < traits.size(); i++) y = listRow(g, i, traits.get(i).icon(), new Choice.Option("", traits.get(i).name(), "", "").shortName(), "", x, y, w);
                    return y;
                });
                Feature f = traits.get(Math.min(shown, traits.size() - 1));
                detail(g, f.icon(), f.name(), f.level() > 0 ? "Class, level " + f.level() : "", f.description(), List.of());
            }
        }
    }

    /** What writing it takes, before anything is used up. */
    private void drawWriting(GuiGraphics g, SpellDef s) {
        String whyNot = Scrolls.whyNotWrite(minecraft.player, sheet(), s);
        List<Details.Trait> traits = new ArrayList<>(List.of(new Details.Trait("Uses up", Scrolls.price(s) + ".")));
        if (whyNot != null) traits.add(new Details.Trait("Not yet", whyNot));
        List<Press> buttons = new ArrayList<>();
        if (whyNot == null) buttons.add(new Press("Write it", () -> {
            ModNetwork.sendToServer(new ScribeC2SPacket(s.id(), false));
            writing = null;
        }));
        buttons.add(new Press("Back to the spell", () -> writing = null));
        detail(g, "scribe", "Scroll", s.name(), "Whoever can learn this spell can cast it once from the scroll, without a slot." + (TtrpgConfig.WIZARDS_LEARN_SPELLS.get() ? " Wizards can copy it into their spellbook." : ""), traits, buttons);
    }

    private int listRow(GuiGraphics g, int i, String icon, String name, String tag, int x, int y, int w) {
        return row(g, icon, name, tag, i == shown, null, x, y, w, () -> {
            shown = i;
            resetScroll(1);
        });
    }

    /** The player, with what they are wearing, looking at the mouse. */
    static void drawPlayer(GuiGraphics g, int x, int y, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        int scale = Math.min(h * 9 / 20, w / 2);
        int cx = x + w / 2;
        int feet = y + (h + scale * 2) / 2 - 2;
        double mx = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
        double my = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx, feet, scale, (float) (cx - mx), (float) (feet - scale * 1.6 - my), mc.player);
    }

    private void drawOverview(GuiGraphics g) {
        CharacterSheet s = sheet();
        LocalPlayer player = minecraft.player;
        ArmorClass.Result ac = ArmorClass.of(player, s, player.level().getGameTime());
        List<Component> acTip = new ArrayList<>();
        acTip.add(Component.literal(ac.explain()));
        for (ArmorClass.Line l : ac.lines()) acTip.add(Component.literal(ModUiPalette.signed(l.value()) + " " + l.label()));
        acTip.add(Component.literal("Worn armor protects on top, as in Minecraft"));
        if (ac.untrained()) acTip.add(Component.literal("Untrained armor: weaker attacks, no spells"));

        // Left page: the body
        int x0 = px + PAD;
        int w0 = half - PAD - 12;
        int boxes = bodyY + bodyH - 62;
        drawPlayer(g, x0, bodyY, w0, boxes - bodyY - 2);
        String[] names = w0 < 180 ? new String[]{"HP", "AC", "Speed"} : new String[]{"Hit points", "AC", "Speed"};
        box(g, 0, 3, 28, names[0], (int) Math.ceil(player.getHealth()) + "/" + (int) player.getMaxHealth(), "", ModUiPalette.TEXT, x0, boxes, w0, List.of(Component.literal("Hit points now and at most")));
        box(g, 1, 3, 28, names[1], String.valueOf(ac.total()), "", ac.untrained() ? ModUiPalette.BAD : ModUiPalette.TEXT, x0, boxes, w0, acTip);
        box(g, 2, 3, 28, names[2], Math.round(player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 300) + " ft", "", ModUiPalette.TEXT, x0, boxes, w0, List.of(Component.literal("How fast you walk right now"), Component.literal("30 ft is normal walking speed")));
        int y0 = uses(g, timed("Hit Dice", Cooldowns.HIT_DIE), s.getHitDiceRemaining(), s.getLevel(), false, x0, boxes + 31, w0);
        line(g, "Your XP levels", String.valueOf(player.experienceLevel), ModUiPalette.TEXT, x0, y0, w0);

        // Right page: what it can do
        rightPage(g, (x, y, w) -> {
            int perRow = w < 180 ? 3 : 6;
            for (Ability a : Ability.values()) {
                box(g, a.ordinal() % perRow, perRow, 38, a.getShortName(), ModUiPalette.signed(s.getAbilityMod(a)), String.valueOf(s.getAbilityScore(a)), accent, x, y + a.ordinal() / perRow * 41, w,
                        List.of(Component.literal(a.getDisplayName()), Component.literal(a.getSummary()),
                                Component.literal("Saving throw " + ModUiPalette.signed(s.getSaveMod(a) + AttunedItem.protection(player, s)) + (s.isSaveProficient(a) ? " (trained)" : ""))));
            }
            y += 6 / perRow * 41 + 1;
            int tired = s.getExhaustionLevel();
            if (tired > 0) y = line(g, timed("Exhaustion " + tired + " of 6", Cooldowns.EXHAUSTION), "-" + 2 * tired + " to d20s, slower", ModUiPalette.BAD, x, y, w);
            SpellDef lasting = SpellRegistry.get(s.getConcentratingSpellId());
            if (lasting != null) y = action(g, "Stop " + lasting.name(), "Concentrating", Action.STOP_CONCENTRATING, x, y, w);
            if (s.hasBuff("gaseous_form", player.level().getGameTime())) y = action(g, "Stop being mist", "Gaseous Form", Action.END_GASEOUS_FORM, x, y, w);
            Actives.Active spell = Actives.spell(s);
            if (spell != null) {
                y = line(g, "Active spell [" + ClientInput.USE_SPELL.getTranslatedKeyMessage().getString() + "]", spell.name(), ModUiPalette.TEXT, x, y, w);
                for (int i = 0; i < 9; i++) {
                    if (s.getMaxSpellSlots()[i] > 0) y = uses(g, timed("Level " + (i + 1) + " slots", Cooldowns.slot(i + 1)), s.getCurrentSpellSlots()[i], s.getMaxSpellSlots()[i], true, x, y, w);
                }
                y = line(g, "Spell save DC", String.valueOf(s.getSpellSaveDc(spell.id())), ModUiPalette.TEXT, x, y, w);
            }
            Set<String> counted = new HashSet<>();
            for (Actives.Active f : Actives.features(s)) {
                Power p = Power.get(f.id());
                if (p == null || p.pool == null) continue;
                if (counted.add(p.pool.name())) y = uses(g, timed(p.pool.displayName(), Cooldowns.uses(p.pool)), s.left(p.pool), s.max(p.pool), false, x, y, w);
            }
            for (Pool p : Pool.values()) { // what works by itself, such as the Boon of Fate
                if (s.max(p) > 0 && counted.add(p.name())) y = uses(g, timed(nameOf(p), Cooldowns.uses(p)), s.left(p), s.max(p), false, x, y, w);
            }
            for (String id : s.build().freeSpells()) {
                if (SpellRegistry.get(id) != null) y = uses(g, timed("Free " + SpellRegistry.get(id).name(), Cooldowns.free(id)), s.freeCastsUsed().contains(id) ? 0 : 1, 1, false, x, y, w);
            }
            if (s.getSpecies().has("resourceful")) y = uses(g, timed("Heroic Inspiration", Cooldowns.INSPIRATION), s.hasHeroicInspiration() ? 1 : 0, 1, false, x, y, w);
            return y;
        });
    }

    private static String nameOf(Pool pool) {
        return sheet().build().sources().stream().filter(f -> f.id().equals(pool.feature())).map(Feature::name).findFirst().orElse(pool.displayName());
    }

    private static final String ALL_KINDS = "everything else";

    /** What returns by sleeping, by itself or every few minutes. */
    private static String howThingsReturn() {
        List<String> parts = new ArrayList<>();
        String slept = kinds(Recovers::onLongRest);
        String alone = kinds(k -> k.onCooldown() && !k.onLongRest());
        String together = kinds(Recovers::allAtOnce);
        if (!slept.isEmpty()) parts.add("Sleep in a bed for a Long Rest. It restores hit points, " + slept + ".");
        if (!alone.isEmpty()) parts.add(alone.equals(ALL_KINDS) ? "Everything returns by itself. The sheet shows when." : "On a cooldown: " + alone + ". The sheet shows when.");
        if (!together.isEmpty()) parts.add("Every " + TtrpgConfig.ALL_AT_ONCE_MINUTES.get() + " minutes, outside of fights: " + together.replace(ALL_KINDS, "everything") + ".");
        return String.join(" ", parts);
    }

    private static String kinds(Predicate<Recovers> which) {
        List<String> names = Arrays.stream(Recovers.values()).filter(which).map(k -> k.words).toList();
        return names.size() < 2 ? String.join("", names) : names.size() == Recovers.values().length ? ALL_KINDS : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }

    /** Says when the next one is back, where cooldowns replace rests. */
    private static String timed(String name, String back) {
        String time = Cooldowns.left(sheet(), back);
        return time.isEmpty() ? name : name.replace(" slots", "") + "  " + time;
    }

    private int action(GuiGraphics g, String name, String now, Action change, int x, int y, int w) {
        if (over(x, y, w, 14)) Art.piece(g, Art.Piece.LIGHT, x - 3, y - 1, w + 5, 16, 0x14000000);
        hit(name, x, y, w, 14, () -> ModNetwork.sendToServer(new ClassActionC2SPacket(change)));
        return line(g, name, now, ModUiPalette.TEXT, x, y, w);
    }

    private void box(GuiGraphics g, int i, int n, int h, String name, String value, String under, int color, int x, int y, int w, List<Component> tip) {
        int from = x + i * (w + 3) / n;
        int bw = x + (i + 1) * (w + 3) / n - 3 - from;
        Art.piece(g, Art.Piece.PLAQUE, from, y, bw, h, Art.WHITE);
        g.drawString(font, name, from + (bw - font.width(name)) / 2, y + 4, ModUiPalette.TEXT_MUTED, false);
        Component big = font.width(bold(value)) > bw - 4 ? Component.literal(value) : bold(value);
        g.drawString(font, big, from + (bw - font.width(big)) / 2, y + 15, color, false);
        g.drawString(font, under, from + (bw - font.width(under)) / 2, y + 27, ModUiPalette.TEXT_MUTED, false);
        if (over(from, y, bw, h)) setTooltipForNextRenderPass(tip.stream().map(Component::getVisualOrderText).toList());
    }

    private void drawSkills(GuiGraphics g) {
        Skill[] all = Skill.values();
        int half = (all.length + 1) / 2;
        leftPage(g, (x, y, w) -> skills(g, all, 0, half, Math.max(14, Math.min(20, bodyH / half)), x + PAD - 4, y, w - PAD + 4));
        rightPage(g, (x, y, w) -> skills(g, all, half, all.length, Math.max(14, Math.min(20, bodyH / half)), x, y + Math.max(0, bodyY - rightY), w));
    }

    private int skills(GuiGraphics g, Skill[] all, int from, int to, int rowH, int x, int y, int w) {
        CharacterSheet s = sheet();
        for (int i = from; i < to; i++, y += rowH) {
            Skill k = all[i];
            ProficiencyLevel p = s.build().skill(k);
            boolean trained = p != ProficiencyLevel.NONE;
            if (over(x - 3, y - 1, w + 5, rowH)) Art.piece(g, Art.Piece.LIGHT, x - 3, y - 1, w + 5, rowH, 0x14000000);
            hit(k.getDisplayName(), x, y, w, rowH, () -> minecraft.player.connection.sendCommand("ttrpg roll " + k.name().toLowerCase(Locale.ROOT)));
            String name = k.getDisplayName() + (p == ProficiencyLevel.EXPERTISE ? " x2" : "");
            g.drawString(font, trained ? bold(name) : Component.literal(name), x, y + 3, trained ? ModUiPalette.TEXT : ModUiPalette.TEXT_MUTED, false);
            String bonus = ModUiPalette.signed(s.getSkillMod(k));
            g.drawString(font, bonus, x + w - font.width(bonus), y + 3, trained ? accent : ModUiPalette.TEXT_MUTED, false);
            if (font.width(name) < w - 60) g.drawString(font, k.getAbility().getShortName(), x + w - 42, y + 3, ModUiPalette.TEXT_MUTED, false);
        }
        return y;
    }

    // --- Windows opened from here ---

    private void back() {
        minecraft.setScreen(this);
    }

    private void openMissing() {
        List<Choice> missing = Choices.missing(sheet().build());
        if (missing.isEmpty()) back();
        else openChoice(missing.get(0), true);
    }

    private void openChoice(Choice c, boolean continueAfter) {
        CharacterBuild b = sheet().build();
        Consumer<List<String>> done = picks -> {
            ModNetwork.sendToServer(new SetPicksC2SPacket(c.id(), picks));
            CharacterBuild now = sheet().build(); // show it at once; the server's answer follows
            now.setPicks(c.id(), picks);
            Choices.prune(now);
            if (continueAfter) openMissing();
            else back();
        };
        minecraft.setScreen(c.maxEach() > 1
                ? new PointsScreen(this, c.title(), accent, ChoiceScreen.Guide.NONE, new BonusPoints(c, b, done), null, this::back)
                : new ChoiceScreen(this, c, b, b.picks(c.id()), ChoiceScreen.Guide.NONE, done, this::back));
    }

    /** What this tab shows that may be picked anew outside combat. */
    private List<Choice> changeable() {
        if (page != Page.Spells && page != Page.Traits) return List.of();
        List<Choice> made = Choices.forBuild(sheet().build()).stream().filter(c -> c.redoable() && !sheet().build().picks(c.id()).isEmpty()).toList();
        return made.stream().filter(c -> isSpells(c) == (page == Page.Spells)).toList();
    }

    private static boolean isSpells(Choice c) {
        return c.options().get(0).id().startsWith("dfwm_ttrpg:");
    }

    private void openChanges(List<Choice> which) {
        if (which.size() == 1) {
            openChoice(which.get(0), false);
            return;
        }
        CharacterBuild b = sheet().build();
        Choice list = new Choice("change.", "What to change?", "Not possible while an enemy is hunting you.", 1, 1, true, which.stream().map(c -> {
            List<Choice.Option> now = b.picks(c.id()).stream().map(c::option).filter(Objects::nonNull).toList();
            String title = c.title().replace(b.clazz.getDisplayName() + ": ", "");
            return new Choice.Option(c.id(), Character.toUpperCase(title.charAt(0)) + title.substring(1),
                    "Now: " + now.stream().map(Choice.Option::shortName).collect(Collectors.joining(", ")) + ".", now.isEmpty() ? c.options().get(0).icon() : now.get(0).icon());
        }).toList());
        minecraft.setScreen(new ChoiceScreen(this, list, b, List.of(), ChoiceScreen.Guide.NONE, picks -> openChoice(Choices.find(b, picks.get(0)), false), this::back));
    }

    private void openRest() {
        CharacterSheet s = sheet();
        boolean on = TtrpgConfig.hasShortRests();
        Choice.Option die = new Choice.Option("SPEND_HIT_DIE", "Spend Hit Die", "Heal 1d" + sheet().getCharacterClass().getHitDie() + " + Constitution right away. Hit Dice left: "
                        + sheet().getHitDiceRemaining() + " of " + sheet().getLevel() + ".\n\n" + howThingsReturn(), "hit_die");
        long wait = s.getLastShortRestTick() + TtrpgConfig.SHORT_REST_COOLDOWN_SECONDS.get() * 20L - minecraft.level.getGameTime();
        String ready = wait <= 0 || CharacterSheet.isCooldownReady(s.getLastShortRestTick(), minecraft.level.getGameTime(), TtrpgConfig.SHORT_REST_COOLDOWN_SECONDS.get() * 20L) ? ""
                : " Possible again in " + (wait / 1200 > 0 ? wait / 1200 + " min " : "") + wait / 20 % 60 + " s.";
        Choice.Option rest = new Choice.Option("SHORT_REST", "Short Rest", "Stand still for " + TtrpgConfig.SHORT_REST_SECONDS.get() + " seconds, away from enemies. Regains some features" + (TtrpgConfig.SHORT_REST_SLOTS.get() > 0 && Recovers.SPELL_SLOTS.onShortRest() ? " and a few spell slots." : ".") + ready + "\n\n" + howThingsReturn(), "short_rest");
        Choice rests = new Choice("rest.", on ? "Take a rest" : "Recover", TtrpgConfig.hasLongRests() ? "Sleep in a bed for a Long Rest." : "Everything returns without sleep here.", 1, 1, true, on ? List.of(die, rest) : List.of(die));
        minecraft.setScreen(new ChoiceScreen(this, rests, sheet().build(), List.of(), ChoiceScreen.Guide.NONE, picks -> {
            Action action = Action.valueOf(picks.get(0));
            ModNetwork.sendToServer(new ClassActionC2SPacket(action));
            if (action != Action.SPEND_HIT_DIE) minecraft.setScreen(null); // several dice are often spent in a row
        }, this::back).onSync(this::openRest));
    }

    /** What the next level brings and what it costs. */
    private final class LevelUp extends PanelScreen {
        private final int cost = sheet().levelUpCost();

        LevelUp() {
            super(CharacterSheetScreen.this, sheet().getCharacterClass().getDisplayName() + " level " + (sheet().getLevel() + 1), CharacterSheetScreen.this.accent);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            if (sheet().isCreated()) super.render(g, mouseX, mouseY, partialTick);
            else onClose();
        }

        @Override
        protected String help() {
            return cost == 0 ? "This level costs nothing." : "Costs " + cost + " Minecraft experience levels. You have " + minecraft.player.experienceLevel + ".";
        }

        @Override
        protected void drawBody(GuiGraphics g) {
            CharacterSheet s = sheet();
            CharacterBuild next = s.build().copy();
            next.level++;
            int x0 = px + PAD;
            int w0 = half - PAD - 12;
            int lines = bodyY + bodyH - 32;
            drawPlayer(g, x0, bodyY, w0, lines - bodyY - 2);
            int y0 = line(g, "Training bonus", "+" + s.getProficiencyBonus() + (Rules5e.proficiencyBonus(next.level) > s.getProficiencyBonus() ? " to +" + Rules5e.proficiencyBonus(next.level) : ""), ModUiPalette.TEXT, x0, lines, w0);
            int top = next.clazz.maxSpellLevel(next.level);
            if (top > 0) line(g, "Spells", "up to level " + top, ModUiPalette.TEXT, x0, y0, w0);
            rightPage(g, (x, y, w) -> {
                for (Feature f : Feature.gainedAt(sheet().build(), sheet().getLevel() + 1)) {
                    Art.icon(g, f.icon(), x, y, 32);
                    y = Math.max(y + 38, traits(g, List.of(new Details.Trait(f.name(), f.description())), x + 40, y + 2, w - 40));
                }
                return y;
            });
        }

        @Override
        protected void addButtons(int x, int y, int w) {
            addRenderableWidget(new PanelButton(x, y, 60, "Back", 0, this::onClose));
            boolean free = minecraft.player.getAbilities().instabuild;
            boolean enough = free || minecraft.player.experienceLevel >= cost;
            int bw = Math.min(half - 20, w - 66);
            addRenderableWidget(new PanelButton(x + w - bw, y, bw, free ? "Level up (free in creative)" : cost == 0 ? "Level up (free)" : enough ? "Pay " + cost + " XP levels" : "Need " + cost + " XP levels", accent, () -> {
                levelBeforePaying = sheet().getLevel();
                ModNetwork.sendToServer(new LevelUpC2SPacket());
                back();
            }).enabled(enough).tip(enough ? "Not possible while an enemy is hunting you" : "Mine, fight, smelt or breed to earn experience"));
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (spells() != null && spells().keyPressed(key)) return true;
        if (minecraft.options.keyInventory.matches(key, scan) || ClientInput.SHEET.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
