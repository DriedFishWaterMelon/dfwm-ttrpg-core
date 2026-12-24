package com.dfwm.ttrpg.fx;

import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.network.FxS2CPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Shows rendered effects and plays sounds for everyone near. Called on the server; client/fx draws them. */
public final class Fx {
    private static final double SEEN_FROM = 96.0;
    private static int nextId = 1;
    /** Whose magic is happening right now, or null. The server does one thing at a time. */
    private static CharacterSheet acting;

    private Fx() {}

    public enum Kind {
        /** Magic gathers around someone who casts a spell. */
        CAST,
        /** Flies from one point to another, then bursts. */
        BOLT,
        /** A straight ray between two points. */
        BEAM,
        /** Wind that rushes along a line. */
        GUST,
        /** A ribbon that flies to a creature and winds around it. */
        RIBBON,
        /** Shows that magic has hold of a creature. The count says which {@link Hold}; no ticks end it. */
        HOLD,
        /** A sound that follows a moment later. The model is its name. */
        ECHO,
        /** A column of light from the sky. */
        COLUMN,
        BURST,
        /** A real explosion: shock wave, fire clouds, embers, then slow smoke and ash. Brings its own sound. */
        BLAST,
        /** A wave spreading over the ground. */
        RING,
        /** @see #cone */
        CONE,
        /** Covers an area until its time is over or it is stopped. */
        ZONE,
        /** Models circling a creature until its time is over or it is stopped. */
        ORBIT,
        /** Models shooting up from the ground in an area. */
        RISE,
        /** Models crashing down on an area. */
        FALL,
        /** Glows around a creature for a moment. */
        ON,
        STOP
    }

    /** Everything shown meanwhile has the look this player chose for their magic. */
    public static <T> T by(CharacterSheet sheet, Supplier<T> magic) {
        CharacterSheet before = acting;
        acting = sheet;
        try {
            return magic.get();
        } finally {
            acting = before;
        }
    }

    /** The look a player chose, or the usual one. */
    public static Look lookOf(CharacterSheet sheet, Look usual) {
        return sheet == null || sheet.getMagicLook() == null || !TtrpgConfig.PLAYERS_CHOOSE_MAGIC_LOOK.get() ? usual : sheet.getMagicLook();
    }

    /** The look of the magic that happens right now, if a player chose one. */
    public static Look chosen(Look usual) {
        return lookOf(acting, usual);
    }

    private static int send(Level level, Kind kind, Look look, String model, Vec3 from, Vec3 to, int entity, double size, int ticks, int count) {
        int id = nextId++;
        send(level, new FxS2CPacket(kind, lookOf(acting, look), model, from, to, entity, (float) size, ticks, count, id));
        return id;
    }

    private static void send(Level level, FxS2CPacket packet) {
        Vec3 at = packet.to();
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(at.x, at.y, at.z, SEEN_FROM, level.dimension())), packet);
    }

    /** The windup of a spell. @param spellLevel 0 for a cantrip */
    public static void cast(Entity caster, Vec3 hand, Look look, int spellLevel) {
        send(caster.level(), Kind.CAST, look, "", hand, hand, caster.getId(), 1, 5, spellLevel);
    }

    public static void bolt(Level level, Vec3 from, Vec3 to, Look look, String model) {
        send(level, Kind.BOLT, look, model, from, to, -1, 0.5, Math.max(3, (int) (from.distanceTo(to) / 2.5)), 1);
    }

    public static void beam(Level level, Vec3 from, Vec3 to, Look look) {
        send(level, Kind.BEAM, look, "", from, to, -1, 0.35, 10, 1);
    }

    public static void ribbon(Vec3 from, Entity to, Look look) {
        Vec3 middle = to.getBoundingBox().getCenter();
        send(to.level(), Kind.RIBBON, look, "", from, middle, to.getId(), 1, Mth.clamp((int) (from.distanceTo(middle) / 2), 4, 9), 1);
    }

    /** @param ticks 0 ends it
     *  @param only  tells one player, or everyone near when null */
    public static void hold(Entity e, Hold hold, Look look, int ticks, ServerPlayer only) {
        FxS2CPacket m = new FxS2CPacket(Kind.HOLD, look, "", e.position(), e.position(), e.getId(), 1, ticks, hold.ordinal(), 0);
        ModNetwork.CHANNEL.send(only == null ? PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> e) : PacketDistributor.PLAYER.with(() -> only), m);
    }

    public static void gust(Level level, Vec3 from, Vec3 to, Look look) {
        send(level, Kind.GUST, look, "", from, to, -1, 1.4, 14, 1);
    }

    public static void column(Level level, Vec3 at, double radius, Look look) {
        send(level, Kind.COLUMN, look, "", at, at, -1, radius, 16, 1);
    }

    public static void burst(Level level, Vec3 at, double radius, Look look) {
        send(level, Kind.BURST, look, "", at, at, -1, radius, 14, 1);
    }

    /** An explosion with its sound. It waits for a {@link #missile} on its way there. */
    public static void blast(Level level, Vec3 at, double radius, Look look) {
        send(level, Kind.BLAST, look, "", at, at, -1, radius, 14, 1);
    }

    /** Like a bolt, but so fast that the explosion follows the damage at once. */
    public static void missile(Level level, Vec3 from, Vec3 to, Look look, String model) {
        send(level, Kind.BOLT, look, model, from, to, -1, 0.5, Mth.clamp((int) (from.distanceTo(to) / 5), 3, 6), 1);
    }

    public static void ring(Level level, Vec3 at, double radius, Look look) {
        send(level, Kind.RING, look, "", at, at, -1, radius, 14, 1);
    }

    /** Fills a cone from here in this direction. */
    public static void cone(Level level, Vec3 from, Vec3 direction, double length, Look look) {
        send(level, Kind.CONE, look, "", from, from.add(direction.scale(length)), -1, length, 14, 1);
    }

    /** Returns an id for {@link #stop}. */
    public static int zone(Level level, Vec3 at, double radius, int ticks, Look look, String model) {
        return send(level, Kind.ZONE, look, model, at, at, -1, radius, ticks, 1);
    }

    /** Returns an id for {@link #stop}. */
    public static int orbit(Entity around, double radius, int ticks, Look look, String model, int count) {
        return send(around.level(), Kind.ORBIT, look, model, around.position(), around.position(), around.getId(), radius, ticks, count);
    }

    public static void rise(Level level, Vec3 at, double radius, Look look, String model, int count) {
        send(level, Kind.RISE, look, model, at, at, -1, radius, 40, count);
    }

    public static void fall(Level level, Vec3 at, double radius, Look look, String model, int count) {
        send(level, Kind.FALL, look, model, at, at, -1, radius, 24, count);
    }

    public static void on(Entity e, Look look) {
        send(e.level(), Kind.ON, look, "", e.position(), e.position(), e.getId(), Math.max(e.getBbWidth(), e.getBbHeight()), 16, 1);
    }

    public static void stop(Level level, int id, Vec3 near) {
        send(level, new FxS2CPacket(Kind.STOP, Look.FORCE, "", near, near, -1, 0, 0, 0, id));
    }

    /** @param sound a name in sounds.json */
    public static void sound(Level level, Vec3 at, String sound) {
        float pitch = 0.94f + level.random.nextFloat() * 0.12f;
        level.playSound(null, at.x, at.y, at.z, ModSounds.get(sound), SoundSource.PLAYERS, 0.9f, pitch);
        if (ModSounds.low(sound) != null) level.playSound(null, at.x, at.y, at.z, ModSounds.low(sound), SoundSource.PLAYERS, 0.9f, pitch);
    }

    /** The same, but so many ticks later. */
    public static void echo(Level level, Vec3 at, String sound, int delay) {
        send(level, Kind.ECHO, Look.ARCANE, sound, at, at, -1, 0, delay, 1);
    }

    public static void sound(Entity at, String sound) {
        sound(at.level(), at.position(), sound);
    }
}
