package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Choice;
import com.dfwm.ttrpg.data.Choices;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.data.Content;
import com.dfwm.ttrpg.network.CreateCharacterC2SPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.rules.Ability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Walks through a new character one window at a time: species, background, class, abilities, then a summary.
 * Whatever a pick needs next is asked right after it.
 */
public final class CharacterCreation {
    private static final String POINTS = "points";
    private static CharacterBuild draft = new CharacterBuild(); // kept so Esc doesn't throw work away
    private static boolean pointsSeen;
    /** The step on screen, or empty for the review. */
    private static String now = "";
    /** Whether this step was opened from the review, so that Back returns there. */
    private static boolean fromReview;

    private CharacterCreation() {}

    public static void reset() {
        draft = new CharacterBuild();
        pointsSeen = false;
        now = "";
        fromReview = false;
    }

    /** Opens the first thing that still has to be decided. */
    public static void open() {
        if (draft.species == null) show("species.");
        else if (firstMissing("species") != null) show(firstMissing("species"));
        else if (draft.background == null) show("background.");
        else if (firstMissing("background") != null) show(firstMissing("background"));
        else if (draft.clazz == null) show("class.");
        else if (firstMissing("class") != null) show(firstMissing("class"));
        else if (!pointsSeen || Choices.pointsLeft(draft.scores) != 0) show(POINTS);
        else {
            now = "";
            fromReview = false;
            setScreen(new Summary());
        }
    }

    private static String firstMissing(String parent) {
        return Choices.missing(draft).stream().map(Choice::id).filter(id -> id.startsWith(parent + ".")).findFirst().orElse(null);
    }

    private static void setScreen(Screen s) {
        Minecraft.getInstance().setScreen(s);
    }

    private static void back() {
        List<String> all = order();
        int at = now.isEmpty() ? all.size() : all.indexOf(now);
        if (fromReview && Choices.missing(draft).isEmpty() && Choices.pointsLeft(draft.scores) == 0) open();
        else if (at <= 0) setScreen(null);
        else show(all.get(at - 1));
    }

    /** Every step there is for the present draft, first to last. */
    private static List<String> order() {
        List<String> out = new ArrayList<>();
        for (String parent : List.of("species", "background", "class")) {
            out.add(parent + ".");
            boolean made = parent.equals("species") ? draft.species != null : parent.equals("background") ? draft.background != null : draft.clazz != null;
            if (made) Choices.forBuild(draft).stream().map(Choice::id).filter(id -> id.startsWith(parent + ".")).forEach(out::add);
        }
        out.add(POINTS);
        return out;
    }

    private static Choice resolve(String id) {
        return switch (id) {
            case "species." -> Choices.species();
            case "background." -> Choices.background();
            case "class." -> Choices.clazz();
            default -> Choices.find(draft, id);
        };
    }

    private static List<String> current(String id) {
        return switch (id) {
            case "species." -> draft.species == null ? List.of() : List.of(draft.species.id());
            case "background." -> draft.background == null ? List.of() : List.of(draft.background.id());
            case "class." -> draft.clazz == null ? List.of() : List.of(draft.clazz.name());
            default -> draft.picks(id);
        };
    }

    private static final String[] STEPS = {"Species", "Background", "Class", "Abilities", "Review"};

    /** The steps on top: finished ones can be reopened. */
    private static List<PanelScreen.Tab> steps(int current) {
        boolean[] done = {
                draft.species != null && firstMissing("species") == null,
                draft.background != null && firstMissing("background") == null,
                draft.clazz != null && firstMissing("class") == null,
                draft.clazz != null && pointsSeen && Choices.pointsLeft(draft.scores) == 0,
                false};
        String[] opens = {"species.", "background.", "class.", POINTS};
        List<PanelScreen.Tab> out = new ArrayList<>();
        for (int i = 0; i < STEPS.length; i++) {
            int step = i;
            boolean all = done[0] && done[1] && done[2] && done[3];
            Runnable run = i < 4 ? done[i] ? () -> show(opens[step]) : null : all ? CharacterCreation::open : null;
            out.add(new PanelScreen.Tab(STEPS[i], i == current, done[i], run));
        }
        return out;
    }

    private static ChoiceScreen.Guide guide(String id) {
        if (id.equals(POINTS)) return new ChoiceScreen.Guide(steps(3), "");
        String parent = id.substring(0, id.indexOf('.'));
        int step = List.of("species", "background", "class").indexOf(parent);
        List<String> ids = new ArrayList<>(List.of(parent + "."));
        Choices.forBuild(draft).stream().map(Choice::id).filter(i -> i.startsWith(parent + ".")).forEach(ids::add);
        // Before the first pick the number of follow-up questions isn't known yet
        return new ChoiceScreen.Guide(steps(step), id.equals(parent + ".") || ids.size() < 2 ? "" : ids.indexOf(id) + 1 + " of " + ids.size());
    }

    private static void show(String id) {
        now = id;
        ChoiceScreen.Guide guide = guide(id);
        int accent = ModUiPalette.accent(draft.clazz);
        if (id.equals(POINTS)) {
            setScreen(new PointsScreen(null, "Set your abilities", accent, guide, new StartingScores(), () -> draft.scores = draft.clazz.getSuggestedScores(), CharacterCreation::back));
            return;
        }
        Choice c = resolve(id);
        if (c.maxEach() > 1) {
            setScreen(new PointsScreen(null, c.title(), accent, guide, new BonusPoints(c, draft, picks -> finish(id, picks)), null, CharacterCreation::back));
        } else {
            setScreen(new ChoiceScreen(null, c, draft, current(id), guide, picks -> finish(id, picks), CharacterCreation::back));
        }
    }

    private static void finish(String id, List<String> picks) {
        switch (id) {
            case "species." -> draft.species = Content.species().get(picks.get(0));
            case "background." -> draft.background = Content.backgrounds().get(picks.get(0));
            case "class." -> {
                CharacterClass before = draft.clazz;
                draft.clazz = CharacterClass.get(picks.get(0));
                boolean untouched = before == null || Arrays.equals(draft.scores, before.getSuggestedScores());
                if (untouched) draft.scores = draft.clazz.getSuggestedScores();
            }
            default -> draft.setPicks(id, picks);
        }
        Choices.prune(draft);
        open();
    }

    /** Point buy: 27 points, 8 to 15 before bonuses. */
    private static final class StartingScores implements PointsScreen.Points {
        @Override
        public List<Ability> abilities() {
            return List.of(Ability.values());
        }

        @Override
        public int base(Ability a) {
            return draft.scores[a.ordinal()];
        }

        @Override
        public int added(Ability a) {
            return draft.score(a) - base(a);
        }

        @Override
        public boolean canAdd(Ability a) {
            int s = base(a);
            return s < Ability.POINT_BUY_MAX && Ability.pointBuyCost(s + 1) - Ability.pointBuyCost(s) <= left();
        }

        @Override
        public boolean canRemove(Ability a) {
            return base(a) > Ability.POINT_BUY_MIN;
        }

        @Override
        public void change(Ability a, int by) {
            draft.scores[a.ordinal()] += by;
        }

        @Override
        public int left() {
            return Choices.pointsLeft(draft.scores);
        }

        @Override
        public String help() {
            return "Ready for a " + draft.clazz.getDisplayName() + ". Change it if you like.";
        }

        @Override
        public List<Details.Trait> results() {
            List<Details.Trait> out = new ArrayList<>(Details.totals(draft));
            out.add(new Details.Trait("", ""));
            out.add(new Details.Trait("", "Green scores include your background bonus. Raising a score to 14 or 15 costs 2 points."));
            return out;
        }

        @Override
        public void done() {
            pointsSeen = true;
            open();
        }
    }

    /** The finished character. Every line can be clicked to change it. */
    private static final class Summary extends PanelScreen {
        Summary() {
            super(null, draft.species.name() + " " + draft.clazz.getDisplayName(), ModUiPalette.accent(draft.clazz));
        }

        @Override
        protected List<Tab> tabs() {
            return steps(4);
        }

        @Override
        protected String help() {
            return "All set. Click a line to change it.";
        }

        @Override
        protected void drawBody(GuiGraphics g) {
            int w = half - 6;
            CharacterSheetScreen.drawPlayer(g, px, bodyY, w, bodyH - 48);
            int y = bodyY + bodyH - 46;
            y = line(g, "Hit points", String.valueOf(draft.maxHp()), ModUiPalette.TEXT, px + PAD, y, w - 2 * PAD);
            y = line(g, "Base AC", String.valueOf(Math.max(0, draft.mod(Ability.DEX))), ModUiPalette.TEXT, px + PAD, y, w - 2 * PAD);
            line(g, "Speed", draft.speedFt() + " ft", ModUiPalette.TEXT, px + PAD, y, w - 2 * PAD);
            rightPage(g, (x, top, width) -> {
                int at = item(g, draft.species.icon(), "Species", draft.species.name(), 0, x, top, width, "species.");
                at = follow(g, "species", x, at, width);
                at = item(g, draft.background.icon(), "Background", draft.background.name(), 0, x, at, width, "background.");
                at = follow(g, "background", x, at, width);
                at = item(g, draft.clazz.getIcon(), "Class", draft.clazz.getDisplayName(), 0, x, at, width, "class.");
                at = follow(g, "class", x, at, width);
                String scores = Arrays.stream(Ability.values()).map(a -> a.getShortName() + " " + draft.score(a)).collect(Collectors.joining("  "));
                return item(g, "abilities", "Abilities", scores, 0, x, at, width, POINTS);
            });
        }

        private int item(GuiGraphics g, String icon, String name, String value, int indent, int x, int y, int w, String opens) {
            int h = indent == 0 ? 19 : 14;
            boolean over = over(x, y, w, h);
            if (over) Art.piece(g, Art.Piece.LIGHT, x, y - 1, w, h + 2, 0x14000000);
            if (indent == 0) Art.icon(g, icon, x + 1, y + 1, 16);
            int ty = y + (h - 8) / 2;
            g.drawString(font, name, x + 21, ty, ModUiPalette.TEXT_MUTED, false);
            String shown = ModUiPalette.fit(font, value, w - font.width(name) - 31);
            g.drawString(font, shown, x + w - 3 - font.width(shown), ty, indent == 0 ? accent : ModUiPalette.TEXT, false);
            if (over && !shown.equals(value)) setTooltipForNextRenderPass(font.split(Component.literal(value), 220));
            hit(name, x, y, w, h, () -> {
                fromReview = true;
                show(opens);
            });
            return y + h;
        }

        private int follow(GuiGraphics g, String parent, int x, int y, int w) {
            for (Choice c : Choices.forBuild(draft)) {
                if (!c.parent().equals(parent)) continue;
                List<String> picks = draft.picks(c.id());
                String value = picks.stream().distinct().map(p -> (c.maxEach() > 1 ? p : c.option(p).shortName())
                        + (c.maxEach() > 1 ? " +" + picks.stream().filter(p::equals).count() : "")).collect(Collectors.joining(", "));
                String name = c.title().substring(c.title().indexOf(':') + 2);
                y = item(g, null, Character.toUpperCase(name.charAt(0)) + name.substring(1), value, 1, x, y, w, c.id());
            }
            return y;
        }

        @Override
        protected void addButtons(int x, int y, int w) {
            addRenderableWidget(new PanelButton(x, y, 60, "Back", 0, CharacterCreation::back));
            int bw = Math.min(half - 20, w - 66);
            addRenderableWidget(new PanelButton(x + w - bw, y, bw, "Begin adventure", accent, () -> {
                ModNetwork.sendToServer(new CreateCharacterC2SPacket(draft.save()));
                onClose();
            }));
        }
    }
}
