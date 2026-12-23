package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Choice;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/** One decision: options on the left, everything the shown one does on the right. */
public final class ChoiceScreen extends PanelScreen {
    /** The steps across the top and how far along the current step is. */
    public record Guide(List<Tab> steps, String progress) {
        public static final Guide NONE = new Guide(List.of(), "");
    }

    /** Lists that were left before they were full, by the decision they belong to. */
    private static final Map<String, List<String>> UNFINISHED = new HashMap<>();

    private final Choice choice;
    private final CharacterBuild build;
    private final Guide guide;
    private final Consumer<List<String>> onDone;
    private final Runnable onBack;
    private final List<String> locked;
    private final List<String> picks;
    private int shown;
    private Runnable onSync = () -> {};
    private final SpellList spells;

    /**
     * @param onDone receives the finished picks and decides which screen comes next
     * @param onBack where the Back button goes
     */
    public ChoiceScreen(Screen parent, Choice choice, CharacterBuild build, List<String> current, Guide guide, Consumer<List<String>> onDone, Runnable onBack) {
        super(parent, choice.title(), ModUiPalette.accent(build.clazz));
        this.choice = choice;
        this.build = build;
        this.guide = guide;
        this.onDone = onDone;
        this.onBack = onBack;
        List<String> begun = UNFINISHED.getOrDefault(choice.id(), List.of());
        boolean goesOn = current.size() < choice.count() && begun.containsAll(current) && begun.size() <= choice.count() && begun.stream().allMatch(id -> choice.option(id) != null);
        this.picks = new ArrayList<>(goesOn ? begun : current);
        // On an existing character a locked decision may gain a pick (a new cantrip) but keeps the earlier ones
        this.locked = build.level > 1 && !choice.redoable() ? List.copyOf(current) : List.of();
        this.spells = SpellList.of(this, choice.options().stream().map(Choice.Option::id).toList(), choice.count() > 1 ? "Picked" : null, picks::contains);
        if (!current.isEmpty() && choice.option(current.get(0)) != null) shown = choice.options().indexOf(choice.option(current.get(0)));
    }

    @Override
    protected SpellList spells() {
        return spells;
    }

    /** The options left after searching, as places in the list of all of them. */
    private List<Integer> visible() {
        if (spells == null) return IntStream.range(0, choice.options().size()).boxed().toList();
        List<String> ids = choice.options().stream().map(Choice.Option::id).toList();
        return spells.visible().stream().map(s -> ids.indexOf(s.id())).toList();
    }

    private boolean single() {
        return choice.count() == 1;
    }

    private Choice.Option option() {
        return choice.options().get(shown);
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
        boolean forGood = guide == Guide.NONE && !choice.redoable();
        return (single() ? choice.help() : "Pick " + choice.count() + ". " + choice.help()) + (forGood ? " You keep this for good." : "");
    }

    /** What to do when the server sends new numbers while this is open. */
    ChoiceScreen onSync(Runnable run) {
        onSync = run;
        return this;
    }

    void synced() {
        onSync.run();
    }

    @Override
    public void removed() {
        if (choice.count() > 1 && !picks.isEmpty() && picks.size() < choice.count()) UNFINISHED.put(choice.id(), List.copyOf(picks));
        else UNFINISHED.remove(choice.id());
    }

    @Override
    protected void drawBody(GuiGraphics g) {
        leftPage(g, (x, y, w) -> {
            List<Integer> visible = visible();
            for (int i : visible) {
                Choice.Option o = choice.options().get(i);
                SpellDef spell = SpellRegistry.get(o.id());
                y = row(g, o.icon(), o.shortName(), Details.tag(o), spell != null && spell.concentration(), false, i == shown, single() ? null : picks.contains(o.id()), x, y, w, () -> choose(i));
            }
            return visible.isEmpty() ? spells.drawEmpty(g, x, y, w) : y;
        });
        if (spells != null && spells.isFiltering()) {
            spells.drawFilters(g);
            return;
        }
        Choice.Option o = option();
        detail(g, o.icon(), o.shortName(), Details.longTag(o), o.description(), Details.of(build, choice, o));
    }

    private void choose(int index) {
        boolean reading = index != shown && picks.contains(choice.options().get(index).id()); // looking one up must not drop it
        show(index);
        if (!single() && !reading) toggle();
    }

    private void show(int index) {
        if (spells != null) spells.stopFiltering();
        if (index != shown) resetScroll(1);
        shown = index;
        rebuildWidgets();
    }

    private void toggle() {
        String id = option().id();
        if (picks.contains(id)) {
            if (!locked.contains(id)) picks.remove(id);
            else say(Component.literal("You keep this one for good."));
        } else if (picks.size() < choice.count()) {
            picks.add(id);
        } else {
            say(Component.literal("That is all you can pick. Take one off first."));
        }
        rebuildWidgets();
    }

    private void finish() {
        if (single()) onDone.accept(List.of(option().id()));
        else if (picks.size() == choice.count()) onDone.accept(List.copyOf(picks));
    }

    @Override
    protected void addButtons(int x, int y, int w) {
        addRenderableWidget(new PanelButton(x, y, 60, "Back", 0, onBack));
        int left = choice.count() - picks.size();
        String label = single() ? (choice.id().equals("rest.") ? "" : "Choose ") + option().shortName() : left == 0 ? "Continue" : "Pick " + left + " more";
        int bw = Math.min(half - 20, w - 66);
        addRenderableWidget(new PanelButton(x + w - bw, y, bw, label, accent, this::finish).enabled(single() || left == 0));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (spells != null && spells.keyPressed(key)) return true;
        List<Integer> visible = visible();
        int n = Math.max(1, visible.size());
        int at = visible.indexOf(shown);
        switch (key) {
            case GLFW.GLFW_KEY_UP -> move(visible, Math.floorMod(at - 1, n));
            case GLFW.GLFW_KEY_DOWN -> move(visible, (at + 1) % n);
            case GLFW.GLFW_KEY_SPACE -> {
                if (getFocused() != null) return super.keyPressed(key, scan, mods);
                if (!single()) toggle();
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    private void move(List<Integer> visible, int at) {
        if (visible.isEmpty()) return;
        show(visible.get(at));
        reveal(option().shortName());
    }

    /** Fills the open picks with the first options that fit and confirms. For automated checks. */
    public void answerWithFirst() {
        for (Choice.Option o : choice.options()) if (picks.size() < choice.count() && !picks.contains(o.id())) picks.add(o.id());
        onDone.accept(List.copyOf(picks));
    }
}
