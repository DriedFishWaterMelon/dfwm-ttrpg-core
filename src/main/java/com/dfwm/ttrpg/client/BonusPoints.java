package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.CharacterBuild;
import com.dfwm.ttrpg.data.Choice;
import com.dfwm.ttrpg.data.Details;
import com.dfwm.ttrpg.rules.Ability;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.function.Consumer;

/** An ability bonus from a background or a level, edited in a {@link PointsScreen}. */
final class BonusPoints implements PointsScreen.Points {
    private final Choice choice;
    private final CharacterBuild build;
    private final Consumer<List<String>> onDone;
    private final List<String> picks;

    BonusPoints(Choice choice, CharacterBuild build, Consumer<List<String>> onDone) {
        this.choice = choice;
        this.build = build;
        this.onDone = onDone;
        this.picks = new ArrayList<>(build.picks(choice.id()));
    }

    @Override
    public List<Ability> abilities() {
        return choice.options().stream().map(o -> Ability.valueOf(o.id())).toList();
    }

    @Override
    public int base(Ability a) {
        return build.score(a) - Collections.frequency(build.picks(choice.id()), a.name());
    }

    @Override
    public boolean scoresKnown() {
        return build.clazz != null;
    }

    @Override
    public int added(Ability a) {
        return Collections.frequency(picks, a.name());
    }

    @Override
    public boolean canAdd(Ability a) {
        return left() > 0 && added(a) < choice.maxEach() && base(a) + added(a) < 20;
    }

    @Override
    public boolean canRemove(Ability a) {
        return added(a) > 0;
    }

    @Override
    public void change(Ability a, int by) {
        if (by > 0) picks.add(a.name());
        else picks.remove(a.name());
    }

    @Override
    public int left() {
        return choice.count() - picks.size();
    }

    @Override
    public String help() {
        return choice.help();
    }

    @Override
    public List<Details.Trait> results() {
        if (build.clazz == null) {
            List<Details.Trait> wants = new ArrayList<>(List.of(new Details.Trait("", "What each class wants most:")));
            for (Ability a : Ability.values()) {
                String who = CharacterClass.values().stream().filter(c -> c.getPrimaryAbility() == a).map(CharacterClass::getDisplayName).collect(Collectors.joining(", "));
                if (!who.isEmpty()) wants.add(new Details.Trait("", a.getDisplayName() + ": " + who));
            }
            return wants;
        }
        List<String> saved = build.picks(choice.id());
        build.setPicks(choice.id(), picks);
        List<Details.Trait> out = Details.totals(build);
        build.setPicks(choice.id(), saved);
        return out;
    }

    @Override
    public void done() {
        onDone.accept(List.copyOf(picks));
    }
}
