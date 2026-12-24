package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.config.Setting;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.ChangeRulesC2SPacket;
import com.dfwm.ttrpg.network.MagicLookC2SPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Every setting of the mod, explained, inside the game. What a player likes counts at once.
 * The rules of a world are collected and saved together, because they change the game for everyone.
 */
public final class SettingsScreen extends PanelScreen {
    private static final String GAME_MODE = "game mode";
    private static final int LINE_ROW = 14;
    /** Such as fightSeconds. */
    private static final Pattern FILE_NAME = Pattern.compile("\\b[a-z]+(?:[A-Z][a-z]+)+\\b");
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("dice", "d20"), Map.entry("wheels", "metamagic"), Map.entry("windows", "spellbook"), Map.entry("magic", "elementalism"), Map.entry("darkvision", "darkvision"),
            Map.entry(GAME_MODE, "scholar"), Map.entry("systems", "proficiency"), Map.entry("recovery", "time_stop"), Map.entry("combat", "fighting_style"), Map.entry("armor", "defense"),
            Map.entry("materials", "scribe"), Map.entry("magicItems", "magic_weapon"), Map.entry("world", "land_temperate"), Map.entry("time", "haste"), Map.entry("health", "goodberry"),
            Map.entry("rests", "short_rest"), Map.entry("monsters", "fear"), Map.entry("balance", "max_hp"), Map.entry("progression", "ascendant_step"));

    /** Changed rules that were not saved yet. They stay when the window is closed by mistake. */
    private static final Map<String, Object> DRAFT = new LinkedHashMap<>();
    /** The world the draft belongs to. */
    private static Object draftFor;

    private boolean world;
    private String open = "dice";
    /** What the right page explains: a setting, or null for the open section. */
    private Setting<?> shown;
    private final Field search = new Field();
    private final Field number = new Field();
    private String buttons = "";

    public SettingsScreen(Screen parent) {
        super(parent, "Settings", accentNow());
        Object now = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().getConnection();
        if (draftFor != now) DRAFT.clear();
        draftFor = now;
    }

    @Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {}

        /** The Config button in the list of mods. */
        @SubscribeEvent
        public static void onSetup(FMLClientSetupEvent event) {
            ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class, () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new SettingsScreen(parent)));
        }
    }

    /** Kept with the character on the server, because everyone sees it. */
    private static final Setting<Object> MAGIC_LOOK = new Setting<>() {
        private static final String NATURAL = "As it is";

        @Override
        public String name() {
            return "myMagicLooksLike";
        }

        @Override
        public String section() {
            return "magic";
        }

        @Override
        public String about() {
            return "Gives all of your magic one look, such as green flames or shadows. Everyone near sees and hears it. Damage and everything else stay the same. It belongs to this character.";
        }

        @Override
        public Object get() {
            Look look = ClientSheetState.getSheet().getMagicLook();
            return look == null ? NATURAL : look;
        }

        @Override
        public Object usual() {
            return NATURAL;
        }

        @Override
        public Range range() {
            return null;
        }

        @Override
        public List<Object> options() {
            List<Object> out = new ArrayList<>(List.of(NATURAL));
            out.addAll(Arrays.asList(Look.values()));
            return out;
        }
    };

    // --- What there is ---

    private static int accentNow() {
        return ModUiPalette.accent(ClientSheetState.getSheet().getCharacterClass());
    }

    private List<Setting<?>> all() {
        if (world) return new ArrayList<>(TtrpgConfig.rules());
        List<Setting<?>> out = new ArrayList<>(Mine.all());
        out.add(MAGIC_LOOK);
        return out;
    }

    private List<Setting<?>> in(String section) {
        return all().stream().filter(s -> s.section().equals(section)).toList();
    }

    private Object value(Setting<?> s) {
        return world ? DRAFT.getOrDefault(s.name(), s.get()) : s.get();
    }

    private static boolean isInWorld() {
        return Minecraft.getInstance().level != null;
    }

    /** The server checks this again. */
    private static boolean mayChangeRules() {
        Minecraft mc = Minecraft.getInstance();
        boolean guest = !mc.hasSingleplayerServer() && mc.getCurrentServer() != null && mc.getCurrentServer().isLan();
        return mc.player != null && mc.player.hasPermissions(ChangeRulesC2SPacket.OWNER) && !guest;
    }

    private static String whyNoRules() {
        return Minecraft.getInstance().hasSingleplayerServer() ? "Turn on cheats to change these: Esc, Open to LAN, Allow Cheats." : "Only the owner can change these.";
    }

    private String whyNot(Setting<?> s) {
        if (world) return mayChangeRules() ? null : whyNoRules();
        if (s != MAGIC_LOOK) return null;
        if (!ClientSheetState.getSheet().isCreated()) return "Create a character first.";
        return TtrpgConfig.PLAYERS_CHOOSE_MAGIC_LOOK.get() ? null : "This world doesn't allow it.";
    }

    private void change(Setting<?> s, Object to) {
        if (whyNot(s) != null || to.equals(value(s))) return;
        if (world) {
            if (to.equals(s.get())) DRAFT.remove(s.name());
            else DRAFT.put(s.name(), to);
        } else if (s instanceof Mine.Option<?> mine) {
            mine.set(to);
            accent = accentNow();
            if (s == Mine.PAGE_VOLUME) rustle();
            if (s.section().equals("dice")) DicePictures.trySample();
        } else {
            ModNetwork.sendToServer(new MagicLookC2SPacket(to instanceof Look look ? look : null));
        }
        rebuildWidgets();
    }

    // --- Window ---

    @Override
    protected List<Tab> tabs() {
        return List.of(tab("For me", false), tab("This world", true));
    }

    private Tab tab(String label, boolean ofWorld) {
        return new Tab(label, world == ofWorld, false, () -> {
            world = ofWorld;
            search.text = "";
            open = world ? GAME_MODE : "dice";
            show(null);
            rustle();
            resetScroll(0);
            rebuildWidgets();
        });
    }

    private void show(Setting<?> s) {
        shown = s;
        number.typing = false;
        resetScroll(1);
    }

    @Override
    protected String scene() {
        return null; // too many words on top of it
    }

    @Override
    protected String help() {
        if (!world) return "Only you see these. They count in every world.";
        return !isInWorld() ? "" : mayChangeRules() ? "The rules for everyone in this world." : whyNoRules();
    }

    @Override
    protected String progress() {
        return world && !DRAFT.isEmpty() ? DRAFT.size() + " changed" : "";
    }

    private String mainLabel() {
        return !world || DRAFT.isEmpty() ? "Done" : DRAFT.size() == 1 ? "Save 1 change" : "Save " + DRAFT.size() + " changes";
    }

    @Override
    protected void addButtons(int x, int y, int w) {
        buttons = mainLabel();
        boolean save = !buttons.equals("Done");
        int bw = Math.min(half - 20, w - 70);
        addRenderableWidget(new PanelButton(x + w - bw, y, bw, buttons, accent, save ? this::save : this::onClose));
        if (save) addRenderableWidget(new PanelButton(x, y, 60, "Undo", 0, () -> {
            DRAFT.clear();
            rebuildWidgets();
        }).tip("Forgets the changes that are not saved yet"));
    }

    private void save() {
        Map<String, String> out = new HashMap<>();
        DRAFT.forEach((name, value) -> out.put(name, value.toString()));
        ModNetwork.sendToServer(new ChangeRulesC2SPacket(out));
    }

    /** What the server has accepted is no longer a change. */
    @Override
    public void tick() {
        DRAFT.entrySet().removeIf(e -> TtrpgConfig.rule(e.getKey()).get().equals(e.getValue()));
        if (!buttons.equals(mainLabel())) rebuildWidgets();
    }

    @Override
    public void removed() {
        Mine.save();
    }

    @Override
    protected void drawBody(GuiGraphics g) {
        if (world && !isInWorld()) {
            leftPage(g, (x, y, w) -> text(g, "Every world has its own rules. Open a world first, then come back here.", x + 6, y + 4, w - 8, ModUiPalette.TEXT_MUTED));
            rightPage(g, (x, y, w) -> text(g, "In a world you also find this window with the Settings button on your character sheet.", x, y, w, ModUiPalette.TEXT));
            return;
        }
        search.draw(g, this, "Search", "Search settings", px + PAD, bodyY, half - PAD - 14, () -> {});
        pane(g, 0, px + 4, bodyY + 19, half - 12, bodyH - 19, (x, y, w) -> search.text.isBlank() ? sections(g, x, y, w) : found(g, x, y, w));
        rightPage(g, (x, y, w) -> shown != null ? explain(g, shown, x, y, w) : open.equals(GAME_MODE) ? modes(g, x, y, w) : section(g, x, y, w));
    }

    private int sections(GuiGraphics g, int x, int y, int w) {
        Set<String> names = new LinkedHashSet<>();
        if (world) names.add(GAME_MODE);
        all().forEach(s -> names.add(s.section()));
        for (String name : names) {
            boolean isOpen = name.equals(open);
            y = row(g, ICONS.getOrDefault(name, "d20"), Setting.words(name), name.equals(GAME_MODE) ? modeNow() : "", isOpen && shown == null, null, x, y, w, () -> {
                open = isOpen && shown == null ? "" : name;
                show(null);
            });
            if (!isOpen) continue;
            for (Setting<?> s : in(name)) y = setting(g, s, x, y, w);
            y += 3;
        }
        return y;
    }

    private int found(GuiGraphics g, int x, int y, int w) {
        String wanted = search.text.toLowerCase(Locale.ROOT).trim();
        List<Setting<?>> found = new ArrayList<>(all().stream().filter(s -> Setting.words(s.name()).toLowerCase(Locale.ROOT).contains(wanted)).toList());
        for (Setting<?> s : all()) if (!found.contains(s) && s.about().toLowerCase(Locale.ROOT).contains(wanted)) found.add(s);
        if (found.isEmpty()) return text(g, "No setting fits.", x + 6, y + 4, w - 8, ModUiPalette.TEXT_MUTED);
        for (Setting<?> s : found) y = setting(g, s, x, y, w);
        return y;
    }

    private int setting(GuiGraphics g, Setting<?> s, int x, int y, int w) {
        String name = Setting.words(s.name());
        Object value = value(s);
        boolean over = over(x, y, w, LINE_ROW);
        if (s == shown) Art.piece(g, Art.Piece.LIGHT, x + 1, y - 1, w - 1, LINE_ROW, Art.fade(accent, 0x34));
        if (over) Art.piece(g, Art.Piece.LIGHT, x + 1, y - 1, w - 1, LINE_ROW, 0x14000000);
        String told = ModUiPalette.fit(font, Setting.shown(value), w / 2);
        int right = x + w - 5;
        // Changed ones stand out
        int color = world && DRAFT.containsKey(s.name()) ? accent : value.equals(s.usual()) ? ModUiPalette.TEXT_MUTED : ModUiPalette.TEXT;
        g.drawString(font, told, right - font.width(told), y + 2, color, false);
        String fitted = ModUiPalette.fit(font, name, w - font.width(told) - 18);
        if (over && !fitted.equals(name)) setTooltipForNextRenderPass(Component.literal(name));
        g.drawString(font, fitted, x + 7, y + 2, ModUiPalette.TEXT, false);
        hit(name, x, y, w, LINE_ROW, () -> {
            open = s.section();
            show(s);
        });
        return y + LINE_ROW;
    }

    // --- Right page ---

    private int heading(GuiGraphics g, String text, int x, int y, int w) {
        for (var line : font.split(bold(text), w)) {
            g.drawString(font, line, x, y, accent, false);
            y += LINE;
        }
        return y + 4;
    }

    private int explain(GuiGraphics g, Setting<?> s, int x, int y, int w) {
        y = heading(g, Setting.words(s.name()), x, y, w);
        String whyNot = whyNot(s);
        if (whyNot != null) y = text(g, whyNot, x, y, w, ModUiPalette.BAD) + 4;
        Object value = value(s);
        if (whyNot != null) y = line(g, "Now", Setting.shown(value), ModUiPalette.TEXT, x, y, w) + 2;
        else if (s.range() == null) y = chips(g, null, s.options().stream().map(o -> new Chip(Setting.shown(o), o.equals(value), () -> change(s, o))).toList(), x, y, w);
        else y = number(g, s, value, x, y, w);
        y = text(g, about(s.about(), s), x, y, w, ModUiPalette.TEXT) + 6;
        if (s.section().equals("dice")) y = DicePictures.sample(g, font, x, y);
        if (whyNot == null && !value.equals(s.usual())) y = chips(g, null, List.of(new Chip("Back to " + Setting.shown(s.usual()), false, () -> change(s, s.usual()))), x, y, w);
        if (s instanceof TtrpgConfig.Rule<?> r && r.hasModes()) y = chips(g, "In each game mode", Arrays.stream(TtrpgConfig.GameMode.values()).map(m -> new Chip(Setting.shown(m) + ": " + Setting.shown(r.in(m)), value.equals(r.in(m)), () -> change(r, r.in(m)))).toList(), x, y, w);
        return y;
    }

    /** A field to type in, and buttons for small and large steps. */
    private int number(GuiGraphics g, Setting<?> s, Object value, int x, int y, int w) {
        if (!number.typing) number.text = String.valueOf(value);
        int fw = 62;
        number.draw(g, this, "Number", "", x, y, fw, () -> number.text = "");
        boolean wrong = number.typing && !number.text.isEmpty() && s.read(number.text) == null;
        g.drawString(font, ModUiPalette.fit(font, plain(s.range().min()) + " to " + plain(s.range().max()), w - fw - 6), x + fw + 6, y + 4, wrong ? ModUiPalette.BAD : ModUiPalette.TEXT_MUTED, false);
        double span = s.range().max() - s.range().min();
        double step = s.usual() instanceof Double ? 0.1 : span <= 400 ? 1 : 10;
        List<Chip> steps = new ArrayList<>();
        for (double by : span <= 10 && step == 1 ? new double[]{-1, 1} : new double[]{-10 * step, -step, step, 10 * step}) {
            steps.add(new Chip((by > 0 ? "+" : "") + plain(by), false, () -> {
                number.typing = false;
                double to = Math.max(s.range().min(), Math.min(s.range().max(), ((Number) value(s)).doubleValue() + by));
                change(s, s.read(plain(Math.round(to * 100) / 100.0)));
            }));
        }
        return chips(g, null, steps, x, y + 19, w);
    }

    private static String plain(double number) {
        return number == Math.rint(number) ? String.valueOf((long) number) : String.valueOf(number);
    }

    private int section(GuiGraphics g, int x, int y, int w) {
        List<Setting<?>> here = in(open);
        if (here.isEmpty()) return text(g, world ? "Pick a section to see its rules." : "Pick a section to see what you can change.", x, y, w, ModUiPalette.TEXT_MUTED);
        y = heading(g, Setting.words(open), x, y, w);
        if (world && mayChangeRules() && here.stream().anyMatch(s -> s instanceof TtrpgConfig.Rule<?> r && r.hasModes())) y = modeBar(g, here, x, y, w);
        ForgeConfigSpec spec = world ? TtrpgConfig.SERVER_SPEC : Mine.SPEC;
        String about = spec.getLevelComment(List.of(open));
        y = text(g, about == null ? "" : about(about.trim(), null), x, y, w, ModUiPalette.TEXT) + 6;
        List<Chip> buttons = new ArrayList<>();
        if (here.stream().anyMatch(s -> !value(s).equals(s.usual()) && whyNot(s) == null)) buttons.add(new Chip("Reset this section", false, () -> here.forEach(s -> change(s, s.usual()))));
        if (!buttons.isEmpty()) y = chips(g, null, buttons, x, y, w);
        return open.equals("dice") ? DicePictures.sample(g, font, x, y) : y;
    }

    private int modes(GuiGraphics g, int x, int y, int w) {
        y = heading(g, "Game mode", x, y, w);
        y = mayChangeRules() ? modeBar(g, TtrpgConfig.rules(), x, y, w) : text(g, whyNoRules(), x, y, w, ModUiPalette.BAD) + 4;
        y = traits(g, List.of(
                new Details.Trait("Balanced", "Made for modpacks. Spell slots and features return by themselves on cooldowns, so every class keeps up all day and nobody needs a bed."),
                new Details.Trait("Adapted", "The usual way to play. Magic returns when you rest, with waits that fit Minecraft's many fights."),
                new Details.Trait("Original", "As close to the tabletop game as Minecraft allows. Swings can miss, one spell every 6 seconds, long rests. Slow and dangerous.")), x, y, w);
        y = text(g, "A mode changes many rules at once. Each section and each rule can still use another one.", x, y, w, ModUiPalette.TEXT_MUTED) + 6;
        if (!minecraft.hasSingleplayerServer() || !mayChangeRules()) return y;
        return chips(g, "Saved rules", List.of(new Chip("Use for new worlds", false, this::keepForNewWorlds)), x, y, w);
    }

    private boolean isIn(TtrpgConfig.GameMode mode, List<? extends Setting<?>> rules) {
        return rules.stream().allMatch(s -> !(s instanceof TtrpgConfig.Rule<?> r) || !r.hasModes() || value(r).equals(r.in(mode)));
    }

    /** The three modes side by side, the most balanced on the left. They change only these rules. */
    private int modeBar(GuiGraphics g, List<? extends Setting<?>> rules, int x, int y, int w) {
        TtrpgConfig.GameMode[] modes = TtrpgConfig.GameMode.values();
        int spare = w;
        for (TtrpgConfig.GameMode mode : modes) spare -= font.width(Setting.shown(mode));
        int at = x;
        for (TtrpgConfig.GameMode mode : modes) {
            String label = Setting.shown(mode);
            int mw = mode.ordinal() == modes.length - 1 ? x + w - at : font.width(label) + spare / modes.length;
            boolean on = isIn(mode, rules);
            Art.piece(g, on ? Art.Piece.MAIN : over(at, y, mw, 16) ? Art.Piece.BUTTON_HOVER : Art.Piece.BUTTON, at, y, mw - 1, 16, on ? accent : Art.WHITE);
            g.drawString(font, label, at + (mw - font.width(label)) / 2, y + 4, on ? ModUiPalette.PAPER : ModUiPalette.TEXT, false);
            hit(label, at, y, mw - 1, 16, () -> {
                for (Setting<?> s : rules) if (s instanceof TtrpgConfig.Rule<?> r && r.hasModes()) change(r, r.in(mode));
            });
            at += mw;
        }
        String right = "Tabletop";
        g.drawString(font, "More balanced", x, y + 19, ModUiPalette.TEXT_MUTED, false);
        g.drawString(font, right, x + w - font.width(right), y + 19, ModUiPalette.TEXT_MUTED, false);
        return y + 34;
    }

    private String modeNow() {
        for (TtrpgConfig.GameMode mode : TtrpgConfig.GameMode.values()) if (isIn(mode, TtrpgConfig.rules())) return Setting.shown(mode);
        return "Mixed";
    }

    /** Forge gives every new world a copy of the files in this folder. */
    private void keepForNewWorlds() {
        String name = TtrpgMod.MOD_ID + "-server.toml";
        Path to = FMLPaths.GAMEDIR.get().resolve("defaultconfigs").resolve(name);
        try {
            Files.createDirectories(to.getParent());
            Files.writeString(to, TtrpgConfig.fileText());
            say(Component.literal("New worlds start with the saved rules of this one."));
        } catch (IOException e) {
            TtrpgMod.LOGGER.error("Could not write {}", to, e);
            say(Component.literal("The file could not be written. The log says why."));
        }
    }

    /** The explanation with the names players see here, not those in the file. */
    private static String about(String text, Setting<?> of) {
        if (of != null) for (Object o : of.options()) if (o instanceof Enum<?> e) text = text.replaceAll("\\b" + e.name() + "\\b", '"' + Setting.shown(e) + '"');
        return FILE_NAME.matcher(text).replaceAll(m -> TtrpgConfig.rule(m.group()) == null ? m.group() : '"' + Setting.words(m.group()) + '"')
                .replaceAll("\\bCOOLDOWNS\\b", "\"Cooldowns\"").replaceAll("\\bALL_AT_ONCE\\b", "\"All at once\"").replaceAll("\\bEACH_DAY\\b", "\"Each day\"").replaceAll("\\bFIXED\\b", "\"Fixed\"");
    }

    // --- Input ---

    @Override
    public boolean charTyped(char c, int mods) {
        if (search.charTyped(c)) {
            resetScroll(0);
            return true;
        }
        if (!number.charTyped(c)) return super.charTyped(c, mods);
        typed();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (search.keyPressed(key)) return true;
        if (!number.keyPressed(key)) return super.keyPressed(key, scan, mods);
        typed();
        return true;
    }

    /** Counts as soon as it is a number that fits. */
    private void typed() {
        Object to = shown == null || shown.range() == null ? null : shown.read(number.text);
        if (to != null) change(shown, to);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        search.typing = false;
        number.typing = false;
        return super.mouseClicked(mx, my, button);
    }
}
