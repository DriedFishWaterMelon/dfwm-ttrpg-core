package com.dfwm.ttrpg.client;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.Turns;
import com.dfwm.ttrpg.data.CharacterClass;
import com.dfwm.ttrpg.data.Pool;
import com.dfwm.ttrpg.data.Power;
import com.dfwm.ttrpg.data.Tuning;
import com.dfwm.ttrpg.network.CastSpellC2SPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.network.UsePowerC2SPacket;
import com.dfwm.ttrpg.rules.DamageType;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import com.dfwm.ttrpg.systems.Buffs;
import com.dfwm.ttrpg.systems.Cooldowns;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;

/** Spells and features that can be made active, which ones are, and the favourites on the quick bar. */
public final class Actives {
    /**
     * @param cost  in words, for what has no uses to count
     * @param level the spell's level, or -1 for a feature
     * @param left  uses or slots left
     * @param most  of how many, or 0 when there is nothing to count
     * @param mind  whether it needs concentration
     * @param inside what a group opens, or empty
     * @param slots the levels of slot it can be cast with right now, cheapest first
     * @param back  what {@link Cooldowns} calls its slots or uses, or empty
     * @param use   called with the slot level to use, or 0 for the cheapest
     */
    public record Active(String id, String name, String cost, String description, String icon, int color, int level, int left, int most, boolean mind,
                         boolean ready, String whyNot, List<Integer> slots, List<Active> inside, String back, Consumer<Integer> use) {
        boolean isGroup() {
            return !inside.isEmpty();
        }

        boolean holds(String other) {
            return id.equals(other) || inside.stream().anyMatch(a -> a.id.equals(other));
        }
    }

    /** "Back in 1:20" when none is left, "Next in 1:20" when some are missing, or empty. */
    static String soon(CharacterSheet s, String back, boolean none) {
        String time = Cooldowns.left(s, back);
        return time.isEmpty() ? "" : time.equals("paused") ? "Timer paused" : (none ? "Back in " : "Next in ") + time;
    }

    private static String whyNot(CharacterSheet s, Recovers kind, String back, String text) {
        String time = Cooldowns.left(s, back);
        if (time.isEmpty()) return Turns.words(text, kind);
        return text.substring(0, text.indexOf('.') + 1) + (time.equals("paused") ? " It returns after the fight." : " Back in " + time + ".");
    }

    /** Something on the quick bar. @param slot the slot level it is cast with, or 0 for the cheapest */
    public record Favourite(boolean spell, String id, int slot) {
        private static Favourite read(String text) {
            String[] parts = text.split(" ");
            if (parts.length != 3 || !parts[2].matches("[0-9]")) return null;
            return new Favourite(parts[0].equals("spell"), parts[1], Integer.parseInt(parts[2]));
        }

        private String written() {
            return (spell ? "spell " : "feature ") + id + " " + slot;
        }
    }

    public static final int BAR = 9;
    private static final Favourite[] FAVOURITES = new Favourite[BAR];

    private static String spellId = "";
    /** The slot level chosen for the active spell, or 0 for the cheapest there is. */
    private static int slot;
    private static String featureId = "";

    private Actives() {}

    /** The world or server the choices were read for. */
    private static String readFor = "";

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config/dfwm_ttrpg-active.properties");
    }

    private static String world() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null) return "world " + mc.getSingleplayerServer().getWorldData().getLevelName();
        return mc.getCurrentServer() == null ? "" : "server " + mc.getCurrentServer().ip;
    }

    private static Properties read() {
        Properties all = new Properties();
        if (Files.exists(file())) try (var in = Files.newBufferedReader(file())) {
            all.load(in);
        } catch (IOException | IllegalArgumentException e) {
            TtrpgMod.LOGGER.warn("Could not read which spell and feature were active", e);
        }
        return all;
    }

    /** What was active the last time this world was played. */
    private static void recall() {
        String world = world();
        if (world.equals(readFor)) return;
        readFor = world;
        Properties all = read();
        spellId = all.getProperty(world + " spell", "");
        featureId = all.getProperty(world + " feature", "");
        slot = 0;
        String[] bar = all.getProperty(world + " bar", "").split(";");
        for (int i = 0; i < BAR; i++) FAVOURITES[i] = i < bar.length ? Favourite.read(bar[i]) : null;
    }

    private static void remember() {
        readFor = world();
        Properties all = read();
        all.setProperty(readFor + " spell", spellId);
        all.setProperty(readFor + " feature", featureId);
        all.setProperty(readFor + " bar", String.join(";", Arrays.stream(FAVOURITES).map(f -> f == null ? "" : f.written()).toList()));
        try (var out = Files.newBufferedWriter(file())) {
            all.store(out, "The active spell and feature in each world");
        } catch (IOException e) {
            TtrpgMod.LOGGER.warn("Could not save which spell and feature are active", e);
        }
    }

    /** What is on this place of the quick bar, or null. */
    public static Favourite favourite(int place) {
        recall();
        return FAVOURITES[place];
    }

    /** Null when the character can't use it right now, such as a spell that is no longer prepared. */
    static Active find(CharacterSheet s, Favourite f) {
        return f == null ? null : find(f.spell() ? spells(s) : features(s), f.id());
    }

    /** Puts something on the quick bar, and takes it away from its old place. @param f null empties the place */
    static void setFavourite(int place, Favourite f) {
        recall();
        for (int i = 0; i < BAR; i++) if (f != null && f.equals(FAVOURITES[i])) FAVOURITES[i] = null;
        FAVOURITES[place] = f;
        remember();
    }

    /** Null when the character knows none. Falls back to the last spell cast, then the first known. */
    public static Active spell(CharacterSheet s) {
        recall();
        List<Active> all = spells(s);
        Active a = find(all, spellId);
        if (a == null) a = find(all, s.getLastSpellId());
        return a != null ? a : all.isEmpty() ? null : all.get(0);
    }

    public static Active feature(CharacterSheet s) {
        recall();
        List<Active> all = features(s);
        Active a = find(all, featureId);
        return a != null ? a : all.isEmpty() ? null : all.get(0);
    }

    private static Active find(List<Active> all, String id) {
        for (Active a : all) if (a.id().equals(id)) return a;
        return null;
    }

    public static void chooseSpell(Active a, int slotLevel) {
        spellId = a.id();
        slot = slotLevel > a.level() ? slotLevel : 0;
        remember();
    }

    public static void chooseSpell(String id) {
        spellId = id;
        slot = 0;
        remember();
    }

    /** The name of the spell that would end if this one were cast now, or null. */
    public static String endsOnCast(CharacterSheet s, SpellDef next) {
        SpellDef now = SpellRegistry.get(s.getConcentratingSpellId());
        return now == null || next == null || !next.concentration() || now.id().equals(next.id()) ? null : now.name();
    }

    public static void chooseFeature(Active a) {
        featureId = a.id();
        remember();
    }

    /** The slot level chosen for the active spell, or 0 for the cheapest there is. */
    public static int slot() {
        return slot;
    }

    public static List<Active> spells(CharacterSheet s) {
        List<Active> out = new ArrayList<>();
        for (SpellDef spell : s.getCastableSpells()) {
            int left = 0;
            int most = 0;
            String back = "";
            List<Integer> slots = new ArrayList<>();
            for (int i = Math.max(1, spell.level()); i <= 9; i++) {
                if (most == 0) { // slots of its own level, or of the next one there is
                    left = s.getCurrentSpellSlots()[i - 1];
                    most = s.getMaxSpellSlots()[i - 1];
                    back = Cooldowns.slot(i);
                }
                if (!spell.isCantrip() && s.hasSpellSlot(i) && (slots.isEmpty() || spell.isStrongerWithSlot())) slots.add(i);
            }
            if (most == 0 && s.freeCastsUsed().contains(spell.id())) back = Cooldowns.free(spell.id()); // no slots, so only a feat or species pays for it
            boolean cantrip = spell.isCantrip();
            String cost = cantrip ? "Cantrip" : s.goesOn(spell.id()) ? "Running, free" : s.hasFreeCast(spell.id()) || s.hasDivineIntervention(spell) ? "Free cast" : left > 0 ? "" : !slots.isEmpty() ? "Uses level " + s.lowestSlot(spell.level()) : "No slot left";
            boolean counts = !cantrip && !s.goesOn(spell.id()) && !s.hasFreeCast(spell.id());
            out.add(new Active(spell.id(), spell.name(), cost, spell.description(), spell.picture(), color(spell), spell.level(), left, counts ? most : 0, spell.concentration(), s.canPayFor(spell) || spell.ritual(),
                    whyNot(s, most == 0 && s.build().freeSpells().contains(spell.id()) ? s.build().freeSpellKind(spell.id()) : Recovers.SPELL_SLOTS, back, "No " + (most == 0 ? "free casting" : "spell slots") + " left for " + spell.name() + ". A " + (s.getCharacterClass().getCaster() == CharacterClass.Caster.PACT ? "Short" : "Long") + " Rest restores them."), slots, List.of(), counts ? back : "",
                    level -> ModNetwork.sendToServer(new CastSpellC2SPacket(spell.id(), level, level == 0))));
        }
        return out;
    }

    /** Colour of the spell's element for the message over the world. */
    private static int color(SpellDef spell) {
        if (spell.shape() == SpellDef.Shape.HEAL || spell.shape() == SpellDef.Shape.HEAL_AREA) return 0xFF7ED492;
        DamageType type = spell.dealsDamage() ? spell.type() : null;
        if (type == null) return 0xFFC8D2E0;
        return switch (type) {
            case FIRE -> 0xFFFF9A5C;
            case COLD -> 0xFF8FD8FF;
            case LIGHTNING, THUNDER -> 0xFF7DA2FF;
            case ACID, POISON -> 0xFFA6D854;
            case NECROTIC -> 0xFFB58AD6;
            case RADIANT -> 0xFFFFF0A8;
            case FORCE, PSYCHIC -> 0xFFFF9BE0;
            case BLUDGEONING, PIERCING, SLASHING -> 0xFFC8D2E0;
        };
    }

    private static String payment(Power.Instead i) {
        if (i.pool() == null) return "Costs a spell slot" + (i.slot() > 1 ? " of level " + i.slot() : "");
        return i.pool() == Pool.PERSISTENT_RAGE ? "Refills your rages" : "Costs " + i.cost() + " " + i.pool().displayName().toLowerCase();
    }

    public static List<Active> features(CharacterSheet s) {
        List<Active> out = new ArrayList<>();
        long now = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime();
        for (Power p : Power.of(s.build())) {
            boolean running = Buffs.SHAPES.contains(p.icon()) && s.hasBuff(p.icon(), now) || p.act != null && s.hasBuff(p.name(), now);
            int left = p.pool == null ? 0 : s.left(p.pool);
            boolean free = s.isFree(p, now);
            String cost = p.switches() != null ? s.isOn(p.switches()) ? "On" : "Off" : running ? "Active" : free ? "Free" : p.pool == null ? "Any time" : p.cost > 1 || p.pool == Pool.FOCUS || p.pool == Pool.SORCERY_POINTS ? "Costs " + p.cost : "";
            boolean instead = !running && p.pool != null && left < p.cost && s.canPayFor(p);
            if (instead) cost = payment(p.instead(s.build()));
            out.add(new Active(p.name(), p.displayName, cost, p.description + Tuning.note(p.icon()), p.icon(), 0xFFFFD98A, -1, left, running || instead || p.pool == null ? 0 : s.max(p.pool), false, running || free || s.canPayFor(p),
                    whyNot(s, p.pool == null ? Recovers.CLASS_FEATURES : p.pool.kind(), p.pool == null ? "" : Cooldowns.uses(p.pool), "Nothing left for " + p.displayName + ". Rest to regain it."), List.of(), List.of(), running || instead || p.pool == null ? "" : Cooldowns.uses(p.pool), level -> ModNetwork.sendToServer(new UsePowerC2SPacket(p.name()))));
        }
        return out;
    }

    /** The features as the wheel shows them: groups with two or more members are one slice. */
    static List<Active> grouped(CharacterSheet s) {
        List<Active> all = features(s);
        Map<String, List<Active>> groups = new LinkedHashMap<>();
        for (Active a : all) {
            Power.Group group = Power.get(a.id()).group();
            if (group != null) groups.computeIfAbsent(group.id(), g -> new ArrayList<>()).add(a);
        }
        groups.values().removeIf(members -> members.size() < 2 || members.size() == all.size());
        List<Active> out = new ArrayList<>();
        for (Active a : all) {
            Power.Group group = Power.get(a.id()).group();
            List<Active> members = group == null ? null : groups.get(group.id());
            if (members == null) out.add(a);
            else if (members.get(0) == a) out.add(group(s, group, members));
        }
        return out;
    }

    private static Active group(CharacterSheet s, Power.Group group, List<Active> members) {
        List<Pool> pools = members.stream().map(a -> Power.get(a.id()).pool).distinct().toList();
        Pool shared = pools.size() == 1 ? pools.get(0) : null;
        String names = String.join(", ", members.stream().map(a -> a.name().replace(group.name() + ": ", "").replaceAll(" Spell$", "")).toList());
        return new Active("group:" + group.id(), group.name(), "", (group.description() + " " + names + ".").trim(), group.icon(), members.get(0).color(), -1,
                shared == null ? 0 : s.left(shared), shared == null ? 0 : s.max(shared), false, members.stream().anyMatch(Active::ready), "", List.of(), members, shared == null ? "" : Cooldowns.uses(shared), level -> {});
    }
}
