package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.fx.Hold;
import com.dfwm.ttrpg.fx.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Ribbons of magic: they fly to a creature, wind around it, and stay on it in a way that tells what it suffers from. */
final class Bonds {
    /** How long a ribbon takes to wind around its target. */
    static final int WIND = 9;
    private static final int PIECES = 24;
    private static final double TURNS = 2.25;

    private Bonds() {}

    // --- The way there ---

    /** Flies from a hand to a creature and winds around it from the feet up. The head runs ahead, the tail follows. */
    static final class Ribbon extends Things.Thing {
        private final Vec3 from;
        final Entity on;
        private final Look look;
        private final int flight;
        private final double tail, bend = FxManager.RNG.nextDouble() - 0.5;

        Ribbon(Vec3 from, Entity on, Look look, int flight) {
            super(0, flight + WIND + length(flight));
            this.from = from;
            this.on = on;
            this.look = look;
            this.flight = flight;
            this.tail = length(flight);
        }

        private static int length(int flight) {
            return 4 + flight / 2;
        }

        /** Where the ribbon is after so many ticks. */
        private Vec3 spot(double t, Vec3 feet) {
            double start = Math.atan2(from.z - feet.z, from.x - feet.x), wide = wide(on);
            double w = Mth.clamp((t - flight) / WIND, 0, 1), a = start + w * TURNS * Mth.TWO_PI, r = wide + 0.3 * (1 - w);
            Vec3 round = feet.add(Math.cos(a) * r, on.getBbHeight() * (0.12 + 0.74 * w), Math.sin(a) * r);
            if (t >= flight) return round;
            double f = Math.max(0, t / flight), arch = Math.sin(f * Math.PI);
            Vec3 way = round.subtract(from);
            Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize();
            double sway = Math.min(0.9, way.length() * 0.09);
            return from.add(way.scale(f)).add(0, arch * sway * 0.8, 0).add(side.scale(arch * sway * (Math.sin(f * 7) * 0.7 + bend)));
        }

        @Override
        void tick() {
            if (on.isRemoved()) return;
            Vec3 head = spot(Math.min(age, flight + WIND), on.position());
            if (age <= flight + WIND) Spectacle.shed(head, look);
            // It found no hold: the ribbon tears
            if (age == flight + WIND + 1 && !FxManager.isHeld(on)) Spectacle.tear(on.position(), wide(on), on.getBbHeight(), look, 14);
        }

        @Override
        void draw(Canvas c, float now) {
            if (on.isRemoved()) return;
            Vec3 feet = on.getPosition(c.part);
            double head = Math.min(now, flight + WIND), end = Math.max(0, now - tail);
            int n = 44;
            double half = 0.16, run = 0;
            Vec3 a = null, a0 = null;
            for (int i = 0; i <= n; i++) {
                double k = i / (double) n, t = Mth.lerp(k, end, head);
                Vec3 p = spot(t, feet), ahead = spot(t + 0.05, feet).subtract(spot(t - 0.05, feet));
                // It twists on its way and lies flat against the target
                double twist = Math.max(0, flight - t) * 0.55;
                Vec3 across = ahead.cross(new Vec3(0, 1, 0)).normalize();
                Vec3 broad = new Vec3(0, Math.cos(twist), 0).add(across.scale(Math.sin(twist))).scale(half * Math.min(1, Math.min(k, 1 - k) * 7 + 0.15) * c.slim(p));
                if (a != null && p.distanceToSqr(c.eye) > 0.5 && a.distanceToSqr(p) > 1e-7) {
                    double step = Math.min(1, a.distanceTo(p) / (half * 16)), u = Math.min(1 - step, run % 1);
                    c.quad(Canvas.band(look), Canvas.bandCell(0).slice(u, u + step), -1, Canvas.BRIGHT, a.add(a0), p.add(broad), p.subtract(broad), a.subtract(a0));
                    run += step;
                }
                a = p;
                a0 = broad;
            }
        }
    }

    private static double wide(Entity e) {
        return e.getBbWidth() * 0.5 + 0.2;
    }

    // --- While it lasts ---

    /** The viewer's own bonds would hang before their eyes; there the icon of the effect tells it. */
    private static boolean hidden(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.player && (mc.options.getCameraType().isFirstPerson() || !Mine.CIRCLING_ME.get());
    }

    /** @param left  ticks until it ends
     *  @param fraysAt so many ticks before the end it begins to wear out
     *  @param place which of the creature's bonds this is, of so many */
    static void draw(Canvas c, Entity e, Hold hold, Look look, float age, float left, float fraysAt, int place, int of) {
        if (age < 0 || hidden(e)) return;
        Vec3 at = e.getPosition(c.part);
        if (at.distanceToSqr(c.eye) > 64 * 64) return;
        double w = wide(e), h = e.getBbHeight(), in = Math.min(1, age / 5);
        int worn = left > fraysAt ? 0 : Mth.clamp(1 + (int) (3 * (1 - left / fraysAt)), 1, 3);
        w *= 1 + 0.5 * (1 - in); // it tightens
        Hoop b = new Hoop(c, look, worn);
        switch (hold) {
            case HELD -> {
                for (int i = 0; i < 3; i++) b.draw(at.add(0, h * (0.2 + 0.29 * i), 0), w, 0.1, 0.10 * (i - 1), 0.08, (i % 2 == 0 ? 1 : -1) * age * 0.05 + i);
            }
            case CHARMED -> b.spiral(at, w * 1.12, h, age * 0.06);
            case ASLEEP -> b.draw(at.add(0, h * 0.3 + 0.06 * Mth.sin(age * 0.06f), 0), w * 1.25, 0.1, 0.12, 0, age * 0.02);
            case FRIGHTENED -> {
                b.draw(at.add(0, h * 0.62, 0), w * 1.1, 0.1, 0.3, 0.1, age * 0.11);
                b.draw(at.add(0, h * 0.62, 0), w * 1.1, 0.1, -0.3, 0.1, -age * 0.11);
            }
            case RESTRAINED -> {
                b.draw(at.add(0, 0.28, 0), w * 1.05, 0.12, 0.2, 0, age * 0.015);
                b.draw(at.add(0, 0.28, 0), w * 1.05, 0.12, -0.2, 0.1, 2 - age * 0.015);
            }
            case PRONE -> b.draw(at.add(0, 0.14, 0), w * 1.3, 0.1, 0, 0, age * 0.08);
            case BLINDED -> b.draw(at.add(0, e.getEyeHeight(), 0), Math.min(w, 0.25 + e.getBbWidth() * 0.32), 0.13, 0.04, 0, age * 0.03);
            case REVEALED -> b.draw(at.add(0, 0.08, 0), w * 1.2, 0.07, 0, 0, age * 0.05);
            case BANED -> b.draw(at.add(0, h * 0.42, 0), w * 1.08, 0.1, 0.26, 0, -age * 0.04);
            case BANISHED -> {
                double r = Math.max(w, h * 0.5) + 0.2;
                for (int i = 0; i < 3; i++) b.circle(at.add(0, h * 0.5, 0), r, 0.1, i * Mth.PI / 3 + age * 0.03, i * 1.05);
            }
            case DOMINATED -> b.draw(at.add(0, h + 0.28, 0), Math.max(0.36, e.getBbWidth() * 0.65), 0.14, 0.1, 0, age * 0.05);
            case MARKED -> b.draw(at.add(0, h * 0.74, 0), w * 1.05, 0.08, -0.16, 0.1, age * 0.05);
            case LIFTED -> {
                for (int i = 0; i < 2; i++) b.draw(at.add(0, -0.1 - 0.35 * i, 0), w * (1 - 0.25 * i), 0.09, 0, 0, age * 0.16 + i);
            }
            case CHANGED -> b.draw(at.add(0, 0.12, 0), w * 1.2, 0.1, 0, 0, age * 0.04);
        }
        int sign = sign(hold);
        // It blinks when little time is left
        if (sign < 0 || worn > 0 && (int) age / 4 % 2 == 0) return;
        double up = h + (hold == Hold.DOMINATED ? 0.8 : 0.55) + 0.05 * Mth.sin(age * 0.12f);
        boolean dark = look == Look.ELDRITCH || look == Look.SHADOW || look == Look.NECROTIC;
        c.billboard(Canvas.sheet(look), new Canvas.Shape(sign, 1).cell(dark ? 0 : 1), -1, Canvas.BRIGHT, at.add(0, up, 0).add(c.seen((place - (of - 1) / 2.0) * 0.55, 0)), 0.24 * in, 0);
    }

    /** What floats over its head, on the sheet of signs, or -1. */
    static int sign(Hold hold) {
        return switch (hold) {
            case HELD, BANISHED -> 14; // an hourglass
            case ASLEEP -> 10; // the moon
            case FRIGHTENED -> 1; // a skull
            case CHARMED -> 0; // a heart
            case PRONE -> 8; // dizzy
            case DOMINATED -> 15; // a star
            case MARKED, BLINDED -> 6; // an eye
            case BANED -> 12; // strength drips away
            default -> -1;
        };
    }

    private record Hoop(Canvas c, Look look, int worn) {
        /** A belt around a creature. @param tiltX,tiltZ how much one side hangs lower */
        void draw(Vec3 middle, double r, double half, double tiltX, double tiltZ, double turn) {
            int tiles = tiles(r, half);
            Vec3 a = null;
            for (int i = 0; i <= PIECES; i++) {
                double t = turn + i * Mth.TWO_PI / PIECES, x = Math.cos(t), z = Math.sin(t);
                Vec3 p = middle.add(x * r, (x * tiltX + z * tiltZ) * r, z * r);
                if (a != null) piece(a, p, new Vec3(0, half, 0), i - 1, tiles);
                a = p;
            }
        }

        /** Standing on its edge, seen from all around like the bars of a round cage. */
        void circle(Vec3 middle, double r, double half, double turn, double shift) {
            int tiles = tiles(r, half);
            Vec3 flat = new Vec3(Math.cos(turn), 0, Math.sin(turn)), broad = new Vec3(-flat.z * half, 0, flat.x * half), a = null;
            for (int i = 0; i <= PIECES; i++) {
                double t = shift + i * Mth.TWO_PI / PIECES;
                Vec3 p = middle.add(flat.scale(Math.cos(t) * r)).add(0, Math.sin(t) * r, 0);
                if (a != null) piece(a, p, broad, i - 1, tiles);
                a = p;
            }
        }

        /** One loose ribbon from the feet to the shoulders. */
        void spiral(Vec3 feet, double r, double h, double turn) {
            int n = PIECES * 2;
            Vec3 a = null;
            for (int i = 0; i <= n; i++) {
                double k = i / (double) n, t = turn + k * 2 * Mth.TWO_PI;
                Vec3 p = feet.add(Math.cos(t) * r, h * (0.1 + 0.75 * k), Math.sin(t) * r);
                if (a != null) piece(a, p, new Vec3(0, 0.1 * Math.min(1, Math.min(k, 1 - k) * 8 + 0.1), 0), i - 1, tiles(r, 0.1));
                a = p;
            }
        }

        private static int tiles(double r, double half) {
            int want = Math.max(1, (int) Math.round(Mth.TWO_PI * r / (half * 16)));
            return want > 4 ? want > 7 ? 8 : 6 : want; // so that a picture ends where a piece ends
        }

        private void piece(Vec3 a, Vec3 b, Vec3 broad, int i, int tiles) {
            if (a.distanceToSqr(c.eye) < 0.6) return;
            double part = tiles / (double) PIECES, u = i * part % 1;
            c.quad(Canvas.band(look), Canvas.bandCell(worn).slice(u, Math.min(1, u + part)), -1, Canvas.BRIGHT, a.add(broad), b.add(broad), b.subtract(broad), a.subtract(broad));
        }
    }

    /** Small things a bond gives off, once a tick. */
    static void tick(Entity e, Hold hold, Look look, int age) {
        if (age < 0 || hidden(e)) return;
        Spectacle.bond(e, hold, look, wide(e), sign(hold));
    }

    static void end(Entity e, Look look) {
        if (!hidden(e)) Spectacle.tear(e.position(), wide(e), e.getBbHeight(), look, 12);
    }
}
