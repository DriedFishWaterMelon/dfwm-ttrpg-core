package com.dfwm.ttrpg.fx;

import com.dfwm.ttrpg.network.FxS2CPacket;
import com.dfwm.ttrpg.network.ModNetwork;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Shows rendered effects and plays sounds for everyone near. Called on the server; client/fx draws them. */
public final class Fx {
    private static final double SEEN_FROM = 96.0;
    private static int nextId = 1;

    private Fx() {}

    public enum Kind {
        /** Flies from one point to another, then bursts. */
        BOLT,
        /** A straight ray between two points. */
        BEAM,
        /** A column of light from the sky. */
        COLUMN,
        BURST,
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

    private static int send(Level level, Kind kind, Look look, String model, Vec3 from, Vec3 to, int entity, double size, int ticks, int count) {
        int id = nextId++;
        send(level, new FxS2CPacket(kind, look, model, from, to, entity, (float) size, ticks, count, id));
        return id;
    }

    private static void send(Level level, FxS2CPacket packet) {
        Vec3 at = packet.to();
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(at.x, at.y, at.z, SEEN_FROM, level.dimension())), packet);
    }

    public static void bolt(Level level, Vec3 from, Vec3 to, Look look, String model) {
        send(level, Kind.BOLT, look, model, from, to, -1, 0.5, Math.max(3, (int) (from.distanceTo(to) / 2.5)), 1);
    }

    public static void beam(Level level, Vec3 from, Vec3 to, Look look) {
        send(level, Kind.BEAM, look, "", from, to, -1, 0.35, 10, 1);
    }

    public static void column(Level level, Vec3 at, double radius, Look look) {
        send(level, Kind.COLUMN, look, "", at, at, -1, radius, 16, 1);
    }

    public static void burst(Level level, Vec3 at, double radius, Look look) {
        send(level, Kind.BURST, look, "", at, at, -1, radius, 14, 1);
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
        level.playSound(null, at.x, at.y, at.z, ModSounds.get(sound), SoundSource.PLAYERS, 0.9f, 0.94f + level.random.nextFloat() * 0.12f);
    }

    public static void sound(Entity at, String sound) {
        sound(at.level(), at.position(), sound);
    }
}
