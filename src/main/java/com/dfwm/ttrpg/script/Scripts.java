package com.dfwm.ttrpg.script;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.Content;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.spell.Cast;
import com.dfwm.ttrpg.systems.MonsterStats;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * "TTRPG" in scripts. A script says what a feature does when something happens; the methods with "on" keep that, and the rest of the mod
 * calls {@code fire...} at the right moment. Knows nothing about the mod that runs the scripts: that is KubePlugin.
 */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class Scripts {
    /** Written instead of a feature: every hero. */
    private static final String EVERYONE = "*";
    /** A script that causes what it waits for would never end. */
    private static final int DEEPEST = 4;

    private record Handler<T>(String feature, Consumer<T> run) {}

    private static final Map<Class<?>, List<Handler<Object>>> HANDLERS = new HashMap<>();
    private static final Map<String, List<Handler<Object>>> NAMED = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    private static final Map<LivingEntity, Map<String, Mark>> MARKS = new WeakHashMap<>();
    private static final List<Hero> CHANGED = new ArrayList<>();
    private static Consumer<String> console = s -> {};
    private static boolean running;
    private static int depth;

    private record Later(long at, Runnable run) {}

    private record Mark(long until, int power) {}

    // --- For the mod that runs scripts ---

    /** Scripts are read again: forget what the old ones said. @param errors where script makers look for mistakes */
    public static void restart(Consumer<String> errors) {
        HANDLERS.clear();
        NAMED.clear();
        LATER.clear();
        console = errors;
        running = true;
    }

    /** Whether there is anything that can run scripts. */
    public static boolean canRun() {
        return running;
    }

    // --- Waiting for something, called by scripts ---

    @SuppressWarnings("unchecked")
    private static <T> void keep(List<Handler<Object>> list, String feature, Consumer<T> run) {
        list.add(new Handler<>(feature, (Consumer<Object>) run));
    }

    private static <T> void on(Class<T> moment, String feature, Consumer<T> run) {
        keep(HANDLERS.computeIfAbsent(moment, k -> new ArrayList<>()), feature, run);
    }

    private static <T> void on(String moment, String feature, Consumer<T> run) {
        keep(NAMED.computeIfAbsent(moment, k -> new ArrayList<>()), feature, run);
    }

    public void onPower(String power, Consumer<Moments.Use> run) {
        on(Moments.Use.class, power, run);
    }

    public void onAttack(String feature, Consumer<Moments.Attack> run) {
        on(Moments.Attack.class, feature, run);
    }

    public void onAttackRoll(String feature, Consumer<Moments.Roll> run) {
        on("attack", feature, run);
    }

    public void onSkillRoll(String feature, Consumer<Moments.Roll> run) {
        on("skill", feature, run);
    }

    public void onFailedSave(String feature, Consumer<Moments.Roll> run) {
        on("save", feature, run);
    }

    public void onHit(String feature, Consumer<Moments.Hit> run) {
        on(Moments.Hit.class, feature, run);
    }

    public void onHurt(String feature, Consumer<Moments.Hurt> run) {
        on(Moments.Hurt.class, feature, run);
    }

    public void onDodge(String feature, Consumer<Moments.Meeting> run) {
        on("dodge", feature, run);
    }

    public void onKill(String feature, Consumer<Moments.Meeting> run) {
        on("kill", feature, run);
    }

    public void onCast(String feature, Consumer<Moments.Casting> run) {
        on(Moments.Casting.class, feature, run);
    }

    /** What a spell does, by its id. */
    public void onSpell(String spell, Consumer<Moments.Spell> run) {
        on("spell", spell, run);
    }

    /** Looks before the spell costs anything, and may refuse it. */
    public void beforeSpell(String spell, Consumer<Moments.Spell> run) {
        on("before_spell", spell, run);
    }

    /** For each creature the spell takes hold of. */
    public void onSpellHit(String spell, Consumer<Moments.Spell> run) {
        on("spell_hit", spell, run);
    }

    public void onRest(String feature, Consumer<Moments.Rest> run) {
        on(Moments.Rest.class, feature, run);
    }

    public void onDowned(String feature, Consumer<Moments.Moment> run) {
        on("downed", feature, run);
    }

    public void everySecond(String feature, Consumer<Moments.Moment> run) {
        on("second", feature, run);
    }

    public void onAnyBlow(Consumer<Moments.Blow> run) {
        on(Moments.Blow.class, EVERYONE, run);
    }

    public void onAnyHealing(Consumer<Moments.Healing> run) {
        on(Moments.Healing.class, EVERYONE, run);
    }

    // --- Tools for scripts ---

    /** The hero a creature is, or null for monsters and players without a character. */
    public Hero hero(LivingEntity e) {
        CharacterSheet s = e instanceof ServerPlayer p ? PlayerSheetCapability.get(p).filter(CharacterSheet::isCreated).orElse(null) : null;
        return s == null ? null : new Hero((ServerPlayer) e, s);
    }

    /** Heroes around a creature, without itself. */
    public List<Hero> heroesNear(LivingEntity e, double blocks) {
        List<Hero> out = new ArrayList<>();
        for (Player p : e.level().players()) if (p != e && p.isAlive() && !p.isSpectator() && p.distanceTo(e) <= blocks && hero(p) != null) out.add(hero(p));
        return out;
    }

    /** Remembers something about any creature for a while. Forgotten when the game closes. */
    public void mark(LivingEntity e, String id, double seconds, int power) {
        MARKS.computeIfAbsent(e, k -> new HashMap<>()).put(id, new Mark(e.level().getGameTime() + Hero.ticks(seconds), power));
    }

    public boolean isMarked(LivingEntity e, String id) {
        Mark m = MARKS.getOrDefault(e, Map.of()).get(id);
        return m != null && e.level().getGameTime() < m.until;
    }

    /** The number it was marked with, or 0. */
    public int markPower(LivingEntity e, String id) {
        return isMarked(e, id) ? MARKS.get(e).get(id).power : 0;
    }

    /** @return whether it was there */
    public boolean unmark(LivingEntity e, String id) {
        boolean was = isMarked(e, id);
        MARKS.getOrDefault(e, new HashMap<>()).remove(id);
        return was;
    }

    /** One blow of any creature with what it holds. */
    public void strike(LivingEntity attacker, LivingEntity target, double more) {
        blow(attacker, target, more);
    }

    static void blow(LivingEntity attacker, LivingEntity target, double more) {
        double own = attacker.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 1 : attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        DamageSource source = attacker instanceof Player p ? attacker.damageSources().playerAttack(p) : attacker.damageSources().mobAttack(attacker);
        target.invulnerableTime = 0;
        target.hurt(source, (float) (own + more));
        attacker.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
    }

    /** The elements a creature takes less of, more of, or nothing from. */
    public List<String> resistances(LivingEntity e) {
        return names(MonsterStats.resistances(e).value());
    }

    public List<String> weaknesses(LivingEntity e) {
        return names(MonsterStats.weaknesses(e).value());
    }

    public List<String> immunities(LivingEntity e) {
        return names(MonsterStats.immunities(e).value());
    }

    private static List<String> names(List<DamageType> types) {
        return types.stream().map(t -> t.name().toLowerCase(Locale.ROOT)).toList();
    }

    /** How many seconds something lasts that lasts one turn. */
    public double getTurn() {
        return Turns.effect() / 20.0;
    }

    public void later(double seconds, Runnable run) {
        after(seconds, run);
    }

    static void after(double seconds, Runnable run) {
        LATER.add(new Later(tick + Math.max(1, Hero.ticks(seconds)), run));
    }

    private static long tick;

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        tick++;
        if (LATER.isEmpty()) return;
        List<Later> due = LATER.stream().filter(l -> l.at <= tick).toList();
        LATER.removeAll(due);
        for (Later l : due) run("later", l.run);
    }

    /** Something a script left for another moment. */
    static void run(String what, Runnable run) {
        safely(what, x -> run.run(), null);
    }

    // --- When it happens, called by the mod ---

    private static <T> T fire(List<Handler<Object>> handlers, ServerPlayer p, CharacterSheet s, Function<Hero, T> make) {
        if (handlers == null || depth >= DEEPEST) return null;
        T moment = null;
        Hero hero = null;
        for (Handler<Object> h : List.copyOf(handlers)) {
            if (!h.feature.equals(EVERYONE) && !s.build().has(h.feature) && !s.build().answered(h.feature)) continue;
            if (hero == null) moment = make.apply(hero = new Hero(p, s));
            safely(h.feature, h.run, moment);
        }
        return moment;
    }

    /** Heroes that scripts changed, told to their games when the scripts are done. */
    static void settleLater(Hero hero) {
        CHANGED.add(hero);
    }

    /** A mistake in a script must not stop the game. */
    private static void safely(String feature, Consumer<Object> run, Object moment) {
        depth++;
        try {
            run.accept(moment);
        } catch (Throwable t) {
            if (moment instanceof Moments.Use use && use.refused != null || moment instanceof Moments.Spell cast && cast.refused != null) return;
            String problem = "The script for \"" + feature + "\" has a mistake: " + t.getMessage();
            TtrpgMod.LOGGER.error("[ttrpg] {}", problem, t);
            console.accept(problem);
            if (!Content.problems().contains(problem)) Content.addProblems(List.of(problem));
        } finally {
            if (--depth == 0) {
                List<Hero> done = List.copyOf(CHANGED);
                CHANGED.clear();
                done.forEach(Hero::settle);
            }
        }
    }

    /** @param kind "spell" or "spell_hit" @return what to tell the player */
    public static String fireSpell(String kind, Cast cast, LivingEntity target, float dealt) {
        List<Handler<Object>> all = NAMED.get(kind);
        if (all == null || depth >= DEEPEST) return "";
        Moments.Spell moment = null;
        for (Handler<Object> h : List.copyOf(all)) {
            if (!h.feature.equals(cast.spell().id())) continue;
            if (moment == null) moment = new Moments.Spell(new Hero(cast.caster(), cast.sheet()), cast, target, dealt);
            safely(h.feature, h.run, moment);
        }
        return moment == null ? "" : moment.told;
    }

    /** @throws Power.Refused when a script says the spell can't do anything now */
    public static void checkSpell(Cast cast) {
        if (cast.spell().action().equals("script") && !running) throw new Power.Refused("This needs the mod KubeJS.");
        for (Handler<Object> h : List.copyOf(NAMED.getOrDefault("before_spell", List.of()))) {
            if (!h.feature.equals(cast.spell().id())) continue;
            Moments.Spell moment = new Moments.Spell(new Hero(cast.caster(), cast.sheet()), cast, cast.target(), 0);
            safely(h.feature, h.run, moment);
            if (moment.refused != null) throw new Power.Refused(moment.refused);
        }
    }

    /** @return what to tell the player */
    public static String firePower(String power, ServerPlayer p, CharacterSheet s) {
        if (!running) throw new Power.Refused("This needs the mod KubeJS.");
        List<Handler<Object>> mine = HANDLERS.getOrDefault(Moments.Use.class, List.of()).stream().filter(h -> h.feature.equals(power)).toList();
        if (mine.isEmpty()) throw new Power.Refused("No script says what this does.");
        Hero hero = new Hero(p, s);
        Moments.Use use = new Moments.Use(hero);
        for (Handler<Object> h : mine) {
            safely(power, h.run, use);
            if (use.refused != null) throw new Power.Refused(use.refused);
        }
        return use.told;
    }

    public static Moments.Attack fireAttack(ServerPlayer p, CharacterSheet s, LivingEntity target, boolean melee, Weapon weapon) {
        return fire(HANDLERS.get(Moments.Attack.class), p, s, h -> new Moments.Attack(h, target, melee, weapon));
    }

    /** @param kind "attack", "skill" or "save" @return what to add */
    public static int fireRoll(String kind, ServerPlayer p, CharacterSheet s, LivingEntity target, boolean melee, int die, int missing, String about) {
        Moments.Roll r = fire(NAMED.get(kind), p, s, h -> new Moments.Roll(h, target, melee, die, missing, about));
        return r == null ? 0 : r.getAdded();
    }

    /** @return extra damage */
    public static float fireHit(ServerPlayer p, CharacterSheet s, LivingEntity target, boolean melee, boolean critical, Weapon weapon, List<String> notes) {
        Moments.Hit hit = fire(HANDLERS.get(Moments.Hit.class), p, s, h -> new Moments.Hit(h, target, melee, critical, weapon, notes));
        return hit == null ? 0 : hit.getAdded();
    }

    /** @return the damage that is left */
    public static float fireHurt(ServerPlayer p, CharacterSheet s, LivingEntity attacker, boolean melee, float damage, DamageType type) {
        String element = type == null ? "" : type.name().toLowerCase(Locale.ROOT);
        Moments.Hurt hurt = fire(HANDLERS.get(Moments.Hurt.class), p, s, h -> new Moments.Hurt(h, attacker, melee, damage, element));
        return hurt == null ? damage : hurt.getDamage();
    }

    /** @param kind "dodge" or "kill" */
    public static void fireMeeting(String kind, ServerPlayer p, CharacterSheet s, LivingEntity other, boolean melee) {
        fire(NAMED.get(kind), p, s, h -> new Moments.Meeting(h, other, melee));
    }

    /** @param kind "second" or "downed" */
    public static void fireMoment(String kind, ServerPlayer p, CharacterSheet s) {
        fire(NAMED.get(kind), p, s, Moments.Moment::new);
    }

    public static void fireCast(ServerPlayer p, CharacterSheet s, String spell, int slot) {
        fire(HANDLERS.get(Moments.Casting.class), p, s, h -> new Moments.Casting(h, spell, slot));
    }

    public static void fireRest(ServerPlayer p, CharacterSheet s, boolean isLong) {
        fire(HANDLERS.get(Moments.Rest.class), p, s, h -> new Moments.Rest(h, isLong));
    }

    /** @return the damage that is left */
    public static float fireBlow(LivingEntity attacker, LivingEntity target, boolean melee, float damage) {
        List<Handler<Object>> all = HANDLERS.get(Moments.Blow.class);
        if (all == null || depth >= DEEPEST) return damage;
        Moments.Blow blow = new Moments.Blow(attacker, target, melee, damage);
        for (Handler<Object> h : List.copyOf(all)) safely("onAnyBlow", h.run, blow);
        return blow.getDamage();
    }

    /** @return whether it is stopped */
    public static boolean fireHealing(LivingEntity target, float amount) {
        List<Handler<Object>> all = HANDLERS.get(Moments.Healing.class);
        if (all == null || depth >= DEEPEST) return false;
        Moments.Healing healing = new Moments.Healing(target, amount);
        for (Handler<Object> h : List.copyOf(all)) safely("onAnyHealing", h.run, healing);
        return healing.isStopped();
    }
}
