package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.rules.Ability;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.Locale;

/** Hands out points between abilities, with the results beside them. For starting scores, backgrounds and level 4. */
public final class PointsScreen extends PanelScreen {
    /** The numbers being edited. */
    public interface Points {
        List<Ability> abilities();

        /** The score before these points. */
        int base(Ability a);

        /** Whether whole scores are known yet; before the class is picked only the bonus is. */
        default boolean scoresKnown() {
            return true;
        }

        /** What is added on top of the base. */
        int added(Ability a);

        boolean canAdd(Ability a);

        boolean canRemove(Ability a);

        void change(Ability a, int by);

        int left();

        String help();

        /** What the scores lead to: name and value. */
        List<Details.Trait> results();

        void done();
    }

    private final Points points;
    private final ChoiceScreen.Guide guide;
    private final Runnable onBack;
    private final Runnable suggest;

    /** @param suggest fills in a good spread, or null for none */
    public PointsScreen(Screen parent, String title, int accent, ChoiceScreen.Guide guide, Points points, Runnable suggest, Runnable onBack) {
        super(parent, title, accent);
        this.guide = guide;
        this.points = points;
        this.suggest = suggest;
        this.onBack = onBack;
    }

    @Override
    protected List<Tab> tabs() {
        return guide.steps();
    }

    @Override
    protected String progress() {
        return guide.progress();
    }

    @Override
    protected String help() {
        return points.help();
    }

    @Override
    protected void drawBody(GuiGraphics g) {
        int rowH = Math.min(26, Math.max(22, bodyH / 6));
        leftPage(g, (x, y, w) -> {
            for (Ability a : points.abilities()) {
                if (over(x, y, w, rowH)) Art.piece(g, Art.Piece.LIGHT, x + 1, y, w - 1, rowH, 0x14000000);
                Art.icon(g, a.getDisplayName().toLowerCase(Locale.ROOT), x + PAD - 4, y + (rowH - 16) / 2, 16);
                int mid = y + (rowH - 9) / 2;
                boolean narrow = w < 180;
                g.drawString(font, narrow ? a.getShortName() : a.getDisplayName(), x + PAD + 16, narrow ? mid + 1 : y + (rowH - 19) / 2, ModUiPalette.TEXT, false);
                if (!narrow) g.drawString(font, ModUiPalette.fit(font, a.getSummary(), w - PAD - 108), x + PAD + 16, y + (rowH - 19) / 2 + 10, ModUiPalette.TEXT_MUTED, false);
                int right = x + w;
                stepper(g, a, "-", right - 86, y + (rowH - 16) / 2, points.canRemove(a), -1);
                stepper(g, a, "+", right - 44, y + (rowH - 16) / 2, points.canAdd(a), 1);
                int score = points.base(a) + points.added(a);
                String shown = points.scoresKnown() ? String.valueOf(score) : points.added(a) == 0 ? "0" : "+" + points.added(a);
                g.drawString(font, bold(shown), right - 57 - font.width(bold(shown)) / 2, mid + 1, points.added(a) > 0 ? ModUiPalette.GOOD : ModUiPalette.TEXT, false);
                String mod = points.scoresKnown() ? ModUiPalette.signed(Ability.modifier(score)) : "";
                g.drawString(font, mod, right - 6 - font.width(mod), mid + 1, accent, false);
                y += rowH;
            }
            return y;
        });
        rightPage(g, (tx, y, w) -> {
            int left = points.left();
            g.pose().pushPose();
            g.pose().translate(tx, y, 0);
            g.pose().scale(2, 2, 1);
            g.drawString(font, String.valueOf(left), 0, 0, left > 0 ? accent : ModUiPalette.TEXT_MUTED, false);
            g.pose().popPose();
            g.drawString(font, left == 1 ? "point left" : "points left", tx + 5 + 2 * font.width(String.valueOf(left)), y + 6, ModUiPalette.TEXT_MUTED, false);
            y += 24;
            for (Details.Trait t : points.results()) {
                y = t.name().isEmpty() ? text(g, t.text(), tx, y, w, ModUiPalette.TEXT) + 4 : line(g, t.name(), t.text(), ModUiPalette.TEXT, tx, y, w);
            }
            return y;
        });
    }

    private void stepper(GuiGraphics g, Ability a, String sign, int x, int y, boolean on, int by) {
        Art.piece(g, !on ? Art.Piece.STEP_OFF : over(x, y, 16, 16) ? Art.Piece.STEP_HOVER : Art.Piece.STEP, x, y, 16, 16, Art.WHITE);
        g.drawString(font, sign, x + 5, y + 4, on ? ModUiPalette.TEXT : 0xFFA09988, false);
        hit(sign + a.getShortName(), x, y, 16, 16, () -> {
            if (by > 0 ? points.canAdd(a) : points.canRemove(a)) points.change(a, by);
            rebuildWidgets();
        });
    }

    @Override
    protected void addButtons(int x, int y, int w) {
        addRenderableWidget(new PanelButton(x, y, 60, "Back", 0, onBack));
        if (suggest != null) {
            addRenderableWidget(new PanelButton(x + 66, y, 74, "Suggested", 0, () -> {
                suggest.run();
                rebuildWidgets();
            }));
        }
        int left = points.left();
        int bw = Math.min(half - 20, w - (suggest == null ? 66 : 146));
        addRenderableWidget(new PanelButton(x + w - bw, y, bw, left == 0 ? "Continue" : "Place " + left + " more", accent, points::done).enabled(left == 0));
    }
}
