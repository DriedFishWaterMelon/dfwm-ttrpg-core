package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.fx.Look;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The larger pieces effects are built from. Each makes itself up anew: no pictures that repeat. */
final class Things {
    private static final Random RNG = FxManager.RNG;

    private Things() {}

    abstract static class Thing {
        final int life;
        int age;

        Thing(int delay, int life) {
            this.age = -delay;
            this.life = life;
        }

        /** Returns whether it is over. */
        final boolean step() {
            if (++age >= 0) tick();
            return age >= life;
        }

        void tick() {}

        abstract void draw(Canvas c, float now);

        /** Lets something that lasts fade away early. */
        void finish() {
            age = Math.max(age, life - 10);
        }
    }

    /** The first bright moment of an impact. */
    static final class Flash extends Thing {
        private final Vec3 at;
        private final double size, roll = RNG.nextDouble() * Mth.TWO_PI;
        private final Look look;
        private final int which = RNG.nextInt(2);

        Flash(Vec3 at, double size, Look look, int delay, int life) {
            super(delay, life);
            this.at = at;
            this.size = Math.min(2.6, size * 1.25);
            this.look = look;
        }

        @Override
        void draw(Canvas c, float now) {
            if (at.distanceToSqr(c.eye) < 1.5 + size * size) return;
            c.billboard(Canvas.sheet(look), Canvas.star(which, Math.min(3, (int) (now * 4 / life))), -1, Canvas.BRIGHT, at, size * (0.8 + 0.2 * Math.min(1, now)), roll);
        }
    }

    /** Pressed air that runs outward: a rolling crest along the ground, or a ring that faces the viewer. */
    static final class Wave extends Thing {
        private static final int PIECES = 48;
        private final Vec3 at;
        private final double size, high, shift = RNG.nextDouble() * 9;
        private final Look look;
        private final boolean ground;

        /** @param high how high the crest stands; 0 for a ring that faces the viewer */
        Wave(Vec3 at, double size, double high, Look look, int delay, int life) {
            super(delay, life);
            this.at = at;
            this.size = size;
            this.high = high;
            this.look = look;
            this.ground = high > 0;
        }

        private Vec3 spot(Canvas c, int i, double r) {
            double t = i * Mth.TWO_PI / PIECES;
            r *= 1 + 0.03 * Math.sin(t * 3 + shift) + 0.02 * Math.sin(t * 7 - shift);
            return ground ? at.add(Math.cos(t) * r, 0, Math.sin(t) * r) : at.add(c.seen(Math.cos(t) * r, Math.sin(t) * r));
        }

        @Override
        void draw(Canvas c, float now) {
            double t = now / life;
            double far = size * (0.15 + 0.85 * (1 - (1 - t) * (1 - t)));
            Canvas.Cell crest = Canvas.wave(Math.min(7, (int) (t * 8)));
            // Pieces are cut so that dots stay about square, whatever the size
            int around = Math.max(1, (int) Math.round(far * 0.7));
            double thick = Mth.clamp(ground ? high * 1.5 : size * 0.22, 0.25, 0.8) * Math.min(1, 0.4 + far / size);
            for (int i = 0; i < PIECES; i++) {
                Vec3 a = spot(c, i, far), b = spot(c, i + 1, far);
                if (a.distanceToSqr(c.eye) < 2) continue;
                double u = (double) (i * around) / PIECES % 1;
                Canvas.Cell part = crest.slice(u, Math.min(1, u + (double) around / PIECES));
                Vec3 a1 = spot(c, i, far - thick), b1 = spot(c, i + 1, far - thick);
                c.quad(Canvas.sheet(look), part, -1, Canvas.BRIGHT, a, b, b1, a1);
                if (!ground) continue;
                Vec3 up = new Vec3(0, thick, 0);
                c.quad(Canvas.sheet(look), part, -1, Canvas.BRIGHT, a.lerp(a1, 0.35).add(up), b.lerp(b1, 0.35).add(up), b, a);
            }
        }
    }

    /** Lightning. It finds a new way every moment, forks, flares up and goes out when it likes. */
    static final class Arc extends Thing {
        private final Vec3 from, to;
        private final Look look;
        private final double wide, wild;
        private final int forks;
        private final List<Vec3[]> paths = new ArrayList<>();
        private double bright = 1;

        /** @param wild how far it strays, in parts of its length */
        Arc(Vec3 from, Vec3 to, Look look, double wide, double wild, int forks, int delay, int life) {
            super(delay, life);
            this.from = from;
            this.to = to;
            this.look = look;
            this.wide = wide;
            this.wild = wild;
            this.forks = forks;
            reroll();
        }

        private static Vec3[] path(Vec3 from, Vec3 to, double wild) {
            double length = from.distanceTo(to);
            int n = 2;
            while (n < 64 && length / n > 0.38) n *= 2;
            Vec3[] p = new Vec3[n + 1];
            p[0] = from;
            p[n] = to;
            for (int step = n; step > 1; step /= 2) {
                double off = length * wild * step / n;
                for (int i = step / 2; i < n; i += step) p[i] = p[i - step / 2].add(p[i + step / 2]).scale(0.5).add(Spectacle.dir().scale(off * RNG.nextDouble()));
            }
            return p;
        }

        private void reroll() {
            paths.clear();
            Vec3[] main = path(from, to, wild);
            paths.add(main);
            double length = from.distanceTo(to);
            for (int i = 0; i < forks; i++) {
                int start = RNG.nextInt(main.length - 1);
                Vec3 way = to.subtract(from).normalize().add(Spectacle.dir().scale(0.9)).normalize();
                paths.add(path(main[start], main[start].add(way.scale(length * (0.12 + 0.28 * RNG.nextDouble()))), wild * 1.3));
            }
        }

        @Override
        void tick() {
            if (RNG.nextInt(3) > 0) reroll();
            bright = age < 2 ? 1 : new double[] {1, 0.75, 0.45, 0.12, 0}[RNG.nextInt(5)];
        }

        @Override
        void draw(Canvas c, float now) {
            double strong = bright * Math.min(1, 1.6 * (1 - now / life) + 0.2);
            if (strong < 0.05) return;
            for (int k = 0; k < paths.size(); k++) {
                Vec3[] p = paths.get(k);
                double w = wide * (k == 0 ? 1 : 0.6) * (0.6 + 0.4 * strong);
                for (int i = 0; i + 1 < p.length; i++) {
                    if (p[i].distanceToSqr(c.eye) < 0.2) continue;
                    double thin = w * (k == 0 ? 1 : 1 - 0.6 * i / p.length) * c.slim(p[i]);
                    // The pieces overlap a little, so that no corner stands open
                    Vec3 over = p[i + 1].subtract(p[i]).normalize().scale(thin * 0.35);
                    double part = Math.min(1, p[i].distanceTo(p[i + 1]) / (thin * 8)), start = (i * 0.37) % 1 * (1 - part);
                    c.strip(Canvas.sheet(look), Canvas.arc((i + age & 3) + (strong > 0.4 ? 0 : 4)).slice(start, start + part), p[i].subtract(over), p[i + 1].add(over), thin, thin);
                }
            }
        }
    }

    /** A block of ice that shoots up and breaks to pieces. */
    static final class Crystal extends Thing {
        private final Vec3 foot, way;
        private final float length, wide;
        private final Look look;
        private final Quaternionf turn;
        private final int which = RNG.nextInt(4);

        Crystal(Vec3 foot, Vec3 way, double length, double wide, Look look, int delay, int life) {
            super(delay, life);
            this.foot = foot;
            this.way = way.normalize();
            this.length = (float) length;
            this.wide = (float) wide;
            this.look = look;
            this.turn = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), this.way.toVector3f()).rotateY(RNG.nextFloat() * 6);
        }

        @Override
        void tick() {
            if (age != life - 1) return;
            int n = FxManager.few(2 + length * 2);
            for (int i = 0; i < n; i++) {
                Vec3 at = foot.add(way.scale(length * RNG.nextDouble()));
                FxManager.add(new Chunk(at, Spectacle.dir().scale(0.10).add(0, 0.12, 0), wide * (0.3 + 0.4 * RNG.nextDouble()), look, true, 0, 12 + RNG.nextInt(16)));
            }
            Vec3 middle = foot.add(way.scale(length * 0.5));
FxManager.add(Bit.puff(Bit.Art.FOG, look, middle, new Vec3(0, -0.01, 0), wide * 1.6, 0, 22 + RNG.nextInt(14)).drift(0.95, 0, 0.003));
        }

        @Override
        void finish() {
            age = Math.max(age, life - 2);
        }

        @Override
        void draw(Canvas c, float now) {
            // Shoots out a little too far and settles
            double g = now < 2.5 ? now / 2.5 * 1.18 : Math.max(1, 1.18 - (now - 2.5) * 0.09);
            float half = (float) (length * g / 2);
            if (half < 0.02f || foot.distanceToSqr(c.eye) < 1) return;
            // Three blocks, each slimmer than the one below
            c.box(look, Canvas.ice(which), Canvas.BRIGHT, foot.add(way.scale(half * 0.55)), turn, wide, half * 0.55f, wide);
            c.box(look, Canvas.ice(which + 1), Canvas.BRIGHT, foot.add(way.scale(half * 1.35)), turn, wide * 0.72f, half * 0.35f, wide * 0.72f);
            c.box(look, Canvas.ice(which + 2), Canvas.BRIGHT, foot.add(way.scale(half * 1.82)), turn, wide * 0.4f, half * 0.18f, wide * 0.4f);
        }
    }

    /** A broken piece that flies, bounces once or twice and shrinks away. */
    static final class Chunk extends Thing {
        private final Look look;
        private final boolean ice;
        private final float size;
        private final Vector3f axis = Spectacle.dir().toVector3f();
        private final float spin = 0.15f + RNG.nextFloat() * 0.4f;
        private final Canvas.Cell cell;
        private final int light;
        private final double floor;
        private Vec3 at, speed;

        Chunk(Vec3 at, Vec3 speed, double size, Look look, boolean ice, int delay, int life) {
            super(delay, life);
            this.at = at;
            this.speed = speed;
            this.size = (float) size;
            this.look = look;
            this.ice = ice;
            this.cell = ice ? Canvas.ice(RNG.nextInt(4)) : Canvas.rock(RNG.nextInt(4));
            this.light = FxManager.lightAt(at);
            this.floor = FxManager.floor(at).y + size;
        }

        @Override
        void tick() {
            at = at.add(speed);
            speed = speed.scale(0.96).add(0, -0.045, 0);
            if (at.y < floor && speed.y < 0) speed = new Vec3(speed.x * 0.6, -speed.y * 0.4, speed.z * 0.6);
        }

        @Override
        void draw(Canvas c, float now) {
            Vec3 p = at.add(speed.scale(c.part));
            float s = size * Math.min(1, (life - now) / 6);
            if (p.distanceToSqr(c.eye) < 0.6) return;
            Quaternionf turn = new Quaternionf().rotationAxis(now * spin, axis);
            c.box(look, cell, ice ? Canvas.BRIGHT : light, p, turn, s, s, s);
        }
    }

    /** A magic circle: one of many rings, stars and rows of runes on top of each other. It draws itself, turns, and crumbles piece by piece. */
    static final class Sigil extends Thing {
        private static final int PARTS = 8;
        private final Vec3 at;
        private final double size;
        private final Look look;
        private final boolean lasts;
        private final int[] which = new int[3];
        private final double[] turn = new double[3], pace = new double[3];
        private final float[][] chance = new float[3][PARTS * PARTS];

        /** @param lasts dims after it is drawn, because it stays for long */
        Sigil(Vec3 at, double size, Look look, long seed, boolean lasts, int delay, int life) {
            super(delay, life);
            this.at = at;
            this.size = size;
            this.look = look;
            this.lasts = lasts;
            Random r = new Random(seed);
            for (int k = 0; k < 3; k++) {
                which[k] = r.nextInt(8);
                turn[k] = r.nextDouble() * Mth.TWO_PI;
                pace[k] = (k == 1 ? -1 : 1) * (0.6 + r.nextDouble() * 0.6) * (lasts ? 0.008 : 0.03);
                for (int i = 0; i < chance[k].length; i++) chance[k][i] = r.nextFloat();
            }
        }

        @Override
        void draw(Canvas c, float now) {
            double left = (life - now) / Math.min(10, life * 0.6);
            RenderType type = size < 2 ? Canvas.SIGIL_SMALL : Canvas.SIGIL;
            for (int k = 0; k < 3; k++) {
                int tone = now < 4 + k ? 5 : lasts && now > 25 ? 2 : k == 1 ? 3 : 4;
                int color = Canvas.mix(look.tone(tone), look.tone(tone), 0);
                double a = turn[k] + pace[k] * now;
                Vec3 x = new Vec3(Math.cos(a), 0, Math.sin(a)).scale(size), z = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(size);
                Vec3 low = at.add(0, k * 0.012, 0);
                for (int i = 0; i < PARTS * PARTS; i++) {
                    if (now < chance[k][i] * 4 + k || left < chance[k][PARTS * PARTS - 1 - i]) continue;
                    int px = i % PARTS, pz = i / PARTS;
                    double x0 = px * 2.0 / PARTS - 1, x1 = x0 + 2.0 / PARTS, z0 = pz * 2.0 / PARTS - 1, z1 = z0 + 2.0 / PARTS;
                    float u = (which[k] + px / (float) PARTS) / 8, v = (k + pz / (float) PARTS) / 3;
                    c.quad(type, new Canvas.Cell(u, v, u + 1f / 8 / PARTS, v + 1f / 3 / PARTS), color, Canvas.BRIGHT,
                            low.add(x.scale(x0)).add(z.scale(z0)), low.add(x.scale(x1)).add(z.scale(z0)), low.add(x.scale(x1)).add(z.scale(z1)), low.add(x.scale(x0)).add(z.scale(z1)));
                }
            }
        }
    }

    /** A dead straight beam that flows along, cools and breaks up. Dark magic has a black heart. */
    static final class Ray extends Thing {
        private final Vec3 from, to;
        private final Look look;
        private final double wide;

        Ray(Vec3 from, Vec3 to, Look look, double wide, int delay, int life) {
            super(delay, life);
            this.from = from;
            this.to = to;
            this.look = look;
            this.wide = wide;
        }

        @Override
        void draw(Canvas c, float now) {
            double t = now / life, length = from.distanceTo(to), tile = wide * 8;
            Vec3 way = to.subtract(from).normalize();
            Canvas.Cell cell = Canvas.ray(Math.min(7, (int) (t * 8)));
            double w = wide * Math.min(1, 0.4 + now * 0.4) * (1 - 0.3 * t);
            // Short pieces near the eye, where it widens quickly
            for (double s = -(now * 0.9 % tile); s < length; s += tile / 4) {
                double a = Math.max(0, s), b = Math.min(length, s + tile / 4);
                if (b <= a) continue;
                double part = (Math.round((s + now * 0.9 % tile) / (tile / 4)) % 4) / 4.0;
                Vec3 p = from.add(way.scale(a)), q = from.add(way.scale(b));
                c.strip(Canvas.sheet(look), cell.slice(part + (a - s) / tile, part + (b - s) / tile), p, q, w * c.slim(p), w * c.slim(q));
            }
        }
    }

    /** Power that falls from the sky: three streams side by side. */
    static final class Shaft extends Thing {
        private final Vec3 at;
        private final double size;
        private final Look look;

        Shaft(Vec3 at, double size, Look look, int delay, int life) {
            super(delay, life);
            this.at = at;
            this.size = size;
            this.look = look;
        }

        @Override
        void draw(Canvas c, float now) {
            double t = now / life, tall = 16, half = size * 0.42 * (now < 2 ? now / 2 : 1 - 0.5 * t);
            if (half < 0.03) return;
            Canvas.Cell cell = Canvas.ray(Math.min(7, (int) (t * 8)));
            for (int k = -1; k <= 1; k++) {
                Vec3 foot = at.add(c.seen(k * half * 1.25, 0)).add(at.subtract(c.eye).normalize().scale(k == 0 ? -0.05 : 0));
                double w = half * (k == 0 ? 1 : 0.75), tile = w * 8, flow = (now * 1.6 + k * 1.7 + 10) % tile;
                for (double s = -flow; s < tall; s += tile) {
                    double a = Math.max(0, s), b = Math.min(tall, s + tile);
                    if (b > a) c.strip(Canvas.sheet(look), cell.slice((a - s) / tile, (b - s) / tile), foot.add(0, tall - a, 0), foot.add(0, tall - b, 0), w, w);
                }
            }
        }
    }

    /** Burnt ground. */
    static final class Scorch extends Thing {
        private final Vec3 at;
        private final double size, turn = RNG.nextDouble() * 6;
        private final int light;

        Scorch(Vec3 at, double size, int delay, int life) {
            super(delay, life);
            this.at = at;
            this.size = size;
            this.light = FxManager.lightAt(at);
        }

        @Override
        void draw(Canvas c, float now) {
            int frame = Math.min(5, (int) (now * 6 / life));
            c.flat(Canvas.SCORCH, new Canvas.Cell(0, frame / 6f, 1, (frame + 1) / 6f), -1, light, at, size, turn);
        }
    }
}
