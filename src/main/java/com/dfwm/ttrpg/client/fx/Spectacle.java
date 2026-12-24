package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.client.fx.Bit.Art;
import com.dfwm.ttrpg.fx.Hold;
import com.dfwm.ttrpg.fx.Look;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * What each kind of magic does: a short windup, a fat and fast impact, a slow aftermath in which black smoke fades.
 * The impact is over within half a second, so that fights stay readable; only smoke and small things linger.
 */
final class Spectacle {
    private static final Random RNG = FxManager.RNG;

    private Spectacle() {}

    // --- Chance ---

    static Vec3 dir() {
        return dir(RNG);
    }

    static Vec3 dir(Random r) {
        return new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
    }

    /** A direction that doesn't point down. */
    private static Vec3 upward(double least) {
        Vec3 d = dir();
        return new Vec3(d.x, Math.abs(d.y) + least, d.z).normalize();
    }

    private static Vec3 around(double a, double far) {
        return new Vec3(Math.cos(a) * far, 0, Math.sin(a) * far);
    }

    private static Vec3 scatter(double radius) {
        return dir().scale(radius * Math.cbrt(RNG.nextDouble()));
    }

    private static double some(double from, double to) {
        return from + (to - from) * RNG.nextDouble();
    }

    private static int few(double n) {
        return FxManager.few(n);
    }

    // --- Signs ---

    private static final int DOT = 0, STAR = 7, SHARD = 9, BUBBLE = 11, LEAF = 12, CHIP = 14, ASH = 15;

    private static Canvas.Shape mote(int... columns) {
        return new Canvas.Shape(columns[RNG.nextInt(columns.length)], 0);
    }

    /** A sign that stands for this kind of magic. */
    static Canvas.Shape sign(Look look, Random r) {
        int[] of = switch (look) {
            case FIRE -> new int[] {13};
            case FROST -> new int[] {2};
            case LIGHTNING -> new int[] {7};
            case ACID -> new int[] {12};
            case POISON -> new int[] {1, 12};
            case HOLY -> new int[] {4, 5, 9, 15};
            case NECROTIC -> new int[] {1, 1, 10, 14};
            case PSYCHIC -> new int[] {0, 0, 0, 8};
            case NATURE -> new int[] {3};
            case THUNDER -> new int[] {11, 8};
            case SHADOW -> new int[] {10, 6};
            case HEAL -> new int[] {9, 9, 0};
            case WIND -> new int[] {8};
            case ELDRITCH -> new int[] {6, -1, -1};
            case FORCE, STONE, ARCANE -> new int[] {-1};
        };
        int i = of[r.nextInt(of.length)];
        return i < 0 ? new Canvas.Shape(r.nextInt(16), 2) : new Canvas.Shape(i, 1);
    }

    /** A small thing that flies off when this magic strikes. */
    private static Canvas.Shape spark(Look look) {
        return switch (look) {
            case FIRE -> mote(DOT, 1, CHIP, 4);
            case FROST -> mote(8, 4, SHARD);
            case LIGHTNING -> mote(5, 6, 6, 2);
            case ACID, POISON -> mote(10, BUBBLE, DOT);
            case HOLY, HEAL -> mote(STAR, 2, 4);
            case NATURE -> mote(LEAF, LEAF, 5);
            case STONE -> mote(CHIP, SHARD, ASH);
            case FORCE -> mote(SHARD, 4, 5);
            case THUNDER -> mote(6, 3, 5);
            case PSYCHIC -> mote(DOT, STAR, BUBBLE);
            case WIND -> mote(6, 5);
            case NECROTIC, SHADOW, ELDRITCH -> mote(ASH, CHIP, DOT, 6);
            case ARCANE -> mote(4, STAR, 3);
        };
    }

    // --- Building blocks ---

    private static void smoke(Vec3 at, double spread, double n, Look look, int delay, double size, int life) {
        for (int i = few(n); i > 0; i--) {
            Vec3 off = scatter(spread);
            Vec3 speed = off.scale(0.02).add(0, some(0.008, 0.035), 0);
            FxManager.add(Bit.puff(Art.SMOKE, look, at.add(off.x, Math.abs(off.y) * 0.8, off.z), speed, size * some(0.6, 1.4), delay + RNG.nextInt(8), (int) (life * some(0.6, 1.4))).drift(0.97, 0.0003, 0.0035));
        }
    }

    private static void mist(Vec3 at, double spread, double n, Look look, int delay, double size, int life) {
        for (int i = few(n); i > 0; i--) {
            Vec3 off = scatter(spread);
            FxManager.add(Bit.puff(Art.FOG, look, at.add(off.x, Math.abs(off.y) * 0.5, off.z), off.scale(0.03), size * some(0.6, 1.4), delay + RNG.nextInt(4), (int) (life * some(0.6, 1.4))).drift(0.94, 0, 0.004));
        }
    }

    private static void sparks(Vec3 at, double n, Look look, double fast, double fall, int delay, int life) {
        for (int i = few(n * 0.7); i > 0; i--) {
            Bit b = Bit.shape(spark(look), look, at, dir().add(0, 0.25, 0).scale(fast * some(0.35, 1)), some(0.07, 0.17), delay, (int) (life * some(0.6, 1.4)))
                    .drift(0.86, -fall, 0.004).turn(some(0, 6), some(-0.4, 0.4));
            FxManager.add(b);
        }
    }

    /** Signs that float up, each its own way. */
    private static void signs(Vec3 at, double spread, double n, Look look, int delay, int life) {
        for (int i = few(n); i > 0; i--) {
            Vec3 off = scatter(spread);
            FxManager.add(Bit.shape(sign(look, RNG), look, at.add(off.x, Math.abs(off.y), off.z), new Vec3(off.x * 0.02, some(0.02, 0.06), off.z * 0.02), some(0.12, 0.24), delay + RNG.nextInt(6), (int) (life * some(0.6, 1.4)))
                    .drift(0.95, 0.0008, 0.006).turn(some(-0.4, 0.4), some(-0.04, 0.04)));
        }
    }

    /** Things that rush to the middle before it goes off. */
    private static void gather(Vec3 at, double size, double n, Look look, int ticks) {
        for (int i = few(n); i > 0; i--) {
            Vec3 off = dir().scale(size * some(0.6, 1.1));
            FxManager.add(Bit.shape(spark(look), look, at.add(off), off.scale(-0.9 / ticks), some(0.08, 0.16), 0, ticks).turn(some(0, 6), 0.3));
        }
        for (int i = few(n * 0.3 * look.smoke); i > 0; i--) {
            Vec3 off = dir().scale(size * 0.8);
            FxManager.add(Bit.puff(Art.SMOKE, look, at.add(off), off.scale(-0.8 / ticks), 0.35, 0, ticks + 3));
        }
    }

    // --- Windup ---

    /** @param hand where the magic leaves the caster
     *  @param level of the spell, 0 for a cantrip */
    static void cast(Entity caster, Vec3 hand, Look look, int level, boolean ownEyes) {
        for (int i = few(4 + level * 1.6); i > 0; i--) {
            Vec3 off = dir().scale(some(0.4, 0.8 + level * 0.06));
            FxManager.add(Bit.shape(i % 4 == 0 ? sign(look, RNG) : spark(look), look, hand.add(off), off.scale(-0.2), some(0.05, 0.11) * (ownEyes ? 0.4 : 1), 0, 5).turn(some(0, 6), 0.3));
        }
        Vec3 feet = caster.position().add(0, 0.06, 0);
        for (int i = few((2 + level * 0.9) * look.smoke); i > 0; i--) {
            // Smoke creeps out from under the caster and curls up
            double a = some(0, Mth.TWO_PI);
            FxManager.add(Bit.puff(Art.SMOKE, look, feet.add(around(a, 0.5)).add(0, 0.2, 0), around(a + 0.8, some(0.02, 0.07)), some(0.16, 0.3) + level * 0.012, RNG.nextInt(5), (int) some(24, 40 + level * 3)).drift(0.93, 0.0009, 0.003));
        }
        if (!ownEyes) smoke(hand, 0.2, 1.5 * look.smoke, look, 3, 0.16, 26);
        if (level > 0) FxManager.add(new Things.Sigil(feet, 0.75 + level * 0.09, look, RNG.nextLong(), false, 0, 13 + level));
        if (level > 5) FxManager.add(new Things.Wave(feet.add(0, 0.05, 0), 1.6 + level * 0.15, 0.3, look, 3, 9));
    }

    // --- Impact ---

    /** @param size how far it reaches, in blocks. About 1 for a hit on one creature */
    static void impact(Vec3 at, double size, Look look, int delay) {
        int wait = delay;
        if (size >= 2 && delay == 0) {
            gather(at, size, 6 + size * 3, look, 3);
            wait = 3;
        }
        Vec3 ground = FxManager.floor(at);
        boolean low = ground != at && at.y - ground.y < 2.2;
        double big = Math.sqrt(size);
        FxManager.add(new Things.Flash(at, 0.55 * big + size * 0.22, look, wait, size < 2 ? 4 : 5));
        if (size >= 2) {
            if (low) FxManager.add(new Things.Wave(ground.add(0, 0.08, 0), size * 1.05, 0.25 + size * 0.09, look, wait, 9));
            if (size >= 3) FxManager.shake(at, Math.min(1.2, size * 0.14), wait);
        }
        strike(at, size, look, wait, low ? ground : null);
        // Aftermath
        smoke(at.add(0, -0.2, 0), size * 0.6, (2 + size * 3.4) * look.smoke, look, wait + 4, 0.16 + 0.12 * big, 28 + (int) Math.min(34, size * 7));
        signs(at, size * 0.6, 1.2 + size * 1.5, look, wait + 3, 22 + (int) Math.min(18, size * 4));
    }

    /** What only this kind of magic does. @param ground below it, or null when it is in the air */
    private static void strike(Vec3 at, double size, Look look, int wait, Vec3 ground) {
        double n = 3 + size * 4;
        switch (look) {
            case FIRE -> {
                clouds(at, size, look, wait, ground != null, 3 + (int) (size * 3));
                sparks(at, n, look, 0.2 + size * 0.07, 0.02, wait, 18);
            }
            case FROST -> {
                ice(at, size, look, wait, ground);
                sparks(at, n, look, 0.18 + size * 0.06, 0.012, wait, 20);
            }
            case LIGHTNING -> {
                for (int i = 0; i < 3 + size * 1.6; i++) {
                    Vec3 end = at.add((ground == null ? dir() : upward(0)).scale(size * some(0.7, 1.25)));
                    if (ground != null && i % 2 == 0) end = ground.add(around(some(0, 6.28), size * some(0.6, 1.2))).add(0, 0.1, 0);
                    FxManager.add(new Things.Arc(at, end, look, 0.16 + size * 0.03, 0.24, 1 + RNG.nextInt(2), wait + RNG.nextInt(3), 5 + RNG.nextInt(7)));
                }
                clouds(at, size * 0.6, look, wait, ground != null, 2 + (int) (size * 1.5));
                sparks(at, n * 1.4, look, 0.3 + size * 0.07, 0.03, wait, 12);
            }
            case ACID, POISON -> {
                mist(at, size * 0.7, n * 0.8, look, wait + 1, 0.22 + size * 0.09, 34);
                sparks(at, n * 1.4, look, 0.2 + size * 0.05, 0.04, wait, 20);
            }
            case HOLY, HEAL -> {
                for (int i = few(3 + size * 3); i > 0; i--) {
                    // Rays that climb
                    Vec3 off = around(some(0, 6.28), size * some(0.2, 0.9));
                    FxManager.add(Bit.shape(new Canvas.Shape(6, 0), look, at.add(off).add(0, some(-0.6, 0.2), 0), new Vec3(0, some(0.08, 0.2), 0), some(0.16, 0.34), wait + RNG.nextInt(5), 12 + RNG.nextInt(8)).drift(0.94, 0, 0));
                }
                sparks(at, n, look, 0.14 + size * 0.05, -0.002, wait, 24);
            }
            case NECROTIC, SHADOW, ELDRITCH -> {
                // Black smoke bursts outward in tongues, then hangs
                for (int i = few(4 + size * 5); i > 0; i--) {
                    Vec3 way = ground == null ? dir() : upward(0.05);
                    double fast = some(0.05, 0.16) * (0.8 + size * 0.45);
                    FxManager.add(Bit.puff(Art.SMOKE, look, at, way.scale(fast), some(0.2, 0.34) + size * 0.06, wait, 26 + RNG.nextInt(26)).drift(0.85, 0.0012, 0.008));
                }
                clouds(at, size * 0.8, look, wait, ground != null, 3 + (int) (size * 2.4));
                sparks(at, n, look, 0.2 + size * 0.05, -0.002, wait, 28);
            }
            case FORCE -> {
                FxManager.add(new Things.Wave(at, size * 1.1, 0, look, wait, 6));
                for (int i = few(3 + size * 3); i > 0; i--) FxManager.add(new Things.Chunk(at, dir().scale(0.16 + size * 0.05), some(0.05, 0.11), look, true, wait, 12 + RNG.nextInt(8)));
                clouds(at, size * 0.7, look, wait, ground != null, 2 + (int) (size * 2));
                sparks(at, n, look, 0.32 + size * 0.08, 0.005, wait, 12);
            }
            case THUNDER -> {
                for (int i = 0; i < 3; i++) FxManager.add(new Things.Wave(at, size * (0.7 + i * 0.3), 0, look, wait + i * 2, 7));
                clouds(at, size * 0.8, look, wait, ground != null, 2 + (int) (size * 2));
                sparks(at, n, look, 0.35 + size * 0.09, 0.01, wait, 12);
            }
            case PSYCHIC -> {
                FxManager.add(new Things.Wave(at, size, 0, look, wait, 9));
                mist(at, size * 0.5, n * 0.4, look, wait, 0.25 + size * 0.05, 20);
                signs(at, size * 0.7, 1 + size * 1.6, look, wait, 26);
                sparks(at, n * 0.7, look, 0.14 + size * 0.04, -0.001, wait, 26);
            }
            case NATURE -> {
                for (int i = few(5 + size * 4); i > 0; i--)
                    FxManager.add(Bit.shape(spark(look), look, at, dir().scale(some(0.1, 0.2 + size * 0.06)), some(0.09, 0.17), wait, 24 + RNG.nextInt(20)).drift(0.88, -0.003, 0.012).turn(some(0, 6), some(-0.3, 0.3)));
            }
            case STONE -> {
                for (int i = few(4 + size * 4); i > 0; i--) FxManager.add(new Things.Chunk(at, upward(0.5).scale(some(0.15, 0.3 + size * 0.04)), some(0.06, 0.16), look, false, wait, 18 + RNG.nextInt(16)));
                mist(at.add(0, -0.3, 0), size * 0.6, n * 0.7, look, wait, 0.3 + size * 0.07, 34);
            }
            case WIND -> {
                mist(at, size * 0.6, n * 0.5, look, wait, 0.25 + size * 0.05, 18);
                sparks(at, n * 1.3, look, 0.3 + size * 0.06, 0, wait, 16);
            }
            case ARCANE -> {
                FxManager.add(new Things.Wave(at, size, 0, look, wait, 7));
                sparks(at, n, look, 0.2 + size * 0.05, 0.002, wait, 18);
            }
        }
    }

    /** Crystals that burst out of the ground, broken ice, and cold air that creeps away. */
    private static void ice(Vec3 at, double size, Look look, int wait, Vec3 ground) {
        if (ground != null) {
            int n = 4 + (int) (size * 3);
            for (int i = 0; i < n; i++) {
                double a = i * 2.39996 + some(0, 0.6), far = size * Math.sqrt((i + 0.5) / n) * 0.9;
                Vec3 foot = FxManager.floor(at.add(around(a, far)));
                Vec3 way = around(a, some(0.15, 0.75)).add(0, 1, 0);
                double tall = (0.45 + 0.26 * size) * some(0.5, 1.2) * (1.15 - 0.5 * far / size);
                FxManager.add(new Things.Crystal(foot, way, Math.min(2.8, tall), Math.min(0.3, 0.08 + tall * 0.1), look, wait + (int) (far * 0.6), 16 + RNG.nextInt(14)));
            }
        }
        for (int i = few(3 + size * 4); i > 0; i--) FxManager.add(new Things.Chunk(at, upward(0.3).scale(some(0.12, 0.26 + size * 0.03)), some(0.05, 0.12), look, true, wait, 16 + RNG.nextInt(14)));
        Vec3 low = ground == null ? at : ground.add(0, 0.25, 0);
        cold(low, size, 4 + size * 4, look, wait + 2);
    }

    /** Cold air crawls outward along the ground. */
    private static void cold(Vec3 low, double size, double n, Look look, int delay) {
        for (int i = few(n); i > 0; i--) {
            double a = some(0, Mth.TWO_PI);
            FxManager.add(Bit.puff(Art.FOG, look, low.add(around(a, size * some(0, 0.6))), around(a, some(0.03, 0.05 + size * 0.018)), some(0.2, 0.32) + size * 0.05, delay + RNG.nextInt(5), 30 + RNG.nextInt(34)).drift(0.93, -0.0004, 0.003));
        }
    }

    private static void clouds(Vec3 at, double size, Look look, int wait, boolean low, int clouds) {
        for (int i = 0; i < clouds; i++) {
            Vec3 off = scatter(size * 0.92);
            if (low) off = new Vec3(off.x, Math.abs(off.y) * 0.8, off.z);
            double far = off.length() / size;
            double half = size < 2 ? some(0.3, 0.5) * size : Math.min(1.9, size * (0.32 - 0.14 * far)) * some(0.8, 1.2);
            // From the middle outward: each cloud starts part of the way and is thrown the rest
            FxManager.add(Bit.puff(Art.CLOUD, look, at.add(off.scale(0.4)), off.scale(0.14).add(0, 0.02, 0), half, wait + (int) (far * 3), (int) ((size < 2 ? 12 : 18) + some(0, 12))).drift(0.80, 0.006, 0.002));
        }
    }

    /** A real explosion. */
    static void blast(Vec3 at, double size, Look look, int delay) {
        FxManager.add(new Things.Flash(at.add(0, size * 0.1, 0), size * 0.75, look, delay, 5));
        Vec3 ground = FxManager.floor(at);
        boolean low = ground != at && at.y - ground.y < 2;
        if (low) {
            FxManager.add(new Things.Scorch(ground.add(0, 0.03, 0), size * 0.5, delay + 1, 160));
            FxManager.add(new Things.Wave(ground.add(0, 0.1, 0), size * 1.35, size * 0.16, look, delay, 10));
            // Dust the shock wave pushes along the ground
            int dust = few(size * 5);
            for (int i = 0; i < dust; i++) {
                double a = (i + RNG.nextDouble()) * Mth.TWO_PI / dust;
                FxManager.add(Bit.puff(Art.SMOKE, look, ground.add(around(a, size * 0.25)).add(0, 0.35, 0), around(a, size * some(0.11, 0.17)), some(0.4, 0.7), delay + 1, 24 + RNG.nextInt(16)).drift(0.84, 0.001, 0.002));
            }
        }
        FxManager.add(new Things.Wave(at, size * 1.1, 0, look, delay, 7));
        clouds(at, size, look, delay, low, Math.min(34, 8 + (int) (size * 4)));
        for (int i = few(size * 3.5); i > 0; i--) {
            Bit ember = Bit.shape(mote(DOT, 1, CHIP), look, at, upward(0.35).scale(0.12 + size * some(0.03, 0.08)), some(0.09, 0.18), delay + 1, 20 + RNG.nextInt(14)).drift(0.95, -0.035, 0);
            FxManager.add(i % 2 == 0 ? ember.trail() : ember);
        }
        smoke(at.add(0, 0.3, 0), size * 0.7, size * 6 * Math.max(1, look.smoke), look, delay + 8, 0.8, 110);
        for (int i = few(size * 8); i > 0; i--) {
            Vec3 off = scatter(size);
            boolean hot = i % 5 == 0;
            FxManager.add(Bit.shape(mote(ASH, CHIP, 5), hot ? look : Look.STONE, at.add(off.x, 0.8 + Math.abs(off.y) * 0.9, off.z), new Vec3(off.x * 0.01, some(0.05, 0.1), off.z * 0.01), some(0.05, 0.11), delay + 6 + RNG.nextInt(24), 70 + RNG.nextInt(70))
                    .drift(0.97, -0.0009, 0.004).turn(some(0, 6), some(-0.15, 0.15)));
        }
    }

    // --- Other shapes ---

    static void ring(Vec3 at, double size, Look look) {
        FxManager.add(new Things.Wave(at.add(0, 0.08, 0), size * 1.05, 0.3 + size * 0.08, look, 1, 11));
        FxManager.add(new Things.Sigil(at.add(0, 0.05, 0), size * 0.55, look, RNG.nextLong(), false, 0, 18));
        int n = few(6 + size * 3);
        for (int i = 0; i < n; i++) {
            double a = (i + RNG.nextDouble()) * Mth.TWO_PI / n;
            FxManager.add(Bit.shape(i % 3 == 0 ? sign(look, RNG) : spark(look), look, at.add(around(a, 0.6)).add(0, some(0.2, 0.9), 0), around(a, size * some(0.08, 0.15)), some(0.09, 0.2), 1, 16 + RNG.nextInt(12)).drift(0.86, 0.001, 0.005).turn(some(-0.5, 0.5), some(-0.1, 0.1)));
            if (i < n * look.smoke * 0.6) FxManager.add(Bit.puff(Art.SMOKE, look, at.add(around(a, 0.8)).add(0, 0.3, 0), around(a, size * some(0.07, 0.13)), some(0.25, 0.5), 2, 28 + RNG.nextInt(24)).drift(0.86, 0.001, 0.004));
        }
        if (look == Look.THUNDER) {
            for (int i = 1; i < 3; i++) FxManager.add(new Things.Wave(at.add(0, 0.08 + i * 0.5, 0), size * 1.05, 0.5, look, 1 + i * 2, 9));
            FxManager.shake(at, 0.8, 1);
        }
    }

    static void cone(Vec3 from, Vec3 way, double length, Look look) {
        Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(way);
        FxManager.add(new Things.Flash(from.add(way.scale(0.8)), 0.8, look, 0, 4));
        int n = 26 + (int) (length * 2.2);
        for (int i = 0; i < n; i++) {
            double far = length * Math.sqrt((i + RNG.nextDouble()) / n);
            double a = some(0, Mth.TWO_PI), wide = far * 0.55 * Math.sqrt(RNG.nextDouble());
            Vec3 at = from.add(way.scale(far)).add(side.scale(Math.cos(a) * wide)).add(up.scale(Math.sin(a) * wide * 0.6));
            int when = (int) (far * 0.55); // it rolls forward
            Vec3 push = way.scale(some(0.1, 0.22));
            double half = 0.18 + far * 0.055;
            if (i % 2 == 0) {
                Bit b = look.smoke >= 1 ? Bit.puff(Art.CLOUD, look, at, push, half * 1.5, when, 14 + RNG.nextInt(8)).drift(0.86, 0.008, 0.002)
                        : Bit.puff(Art.FOG, look, at, push, half * 1.3, when, 16 + RNG.nextInt(18)).drift(0.88, 0, 0.004);
                FxManager.add(b);
            } else FxManager.add(Bit.shape(i % 7 == 0 ? sign(look, RNG) : spark(look), look, at, push.scale(1.8).add(dir().scale(0.04)), some(0.08, 0.18), when, 14 + RNG.nextInt(12)).drift(0.88, 0, 0.004).turn(some(0, 6), some(-0.3, 0.3)));
            if (i % 3 == 0) smoke(at, 0.3, look.smoke, look, when + 8, half, 34);
            if (look == Look.FROST && i % 2 == 0) {
                Vec3 foot = FxManager.floor(at);
                if (foot != at) FxManager.add(new Things.Crystal(foot, way.multiply(0.8, 0, 0.8).add(side.scale(some(-0.3, 0.3))).add(0, 1, 0), Math.min(2.2, some(0.4, 0.7) + far * 0.11), 0.1 + far * 0.012, look, when, 14 + RNG.nextInt(14)));
            }
        }
    }

    static void beam(Vec3 from, Vec3 to, Look look, double wide) {
        Vec3 way = to.subtract(from);
        double length = way.length();
        if (look == Look.LIGHTNING) {
            FxManager.add(new Things.Arc(from, to, look, wide * 1.5, 0.08, 3 + (int) (length / 4), 0, 10));
            FxManager.add(new Things.Arc(from, to, look, wide * 0.7, 0.16, 3, 0, 7));
            FxManager.add(new Things.Arc(from, to, look, wide * 0.7, 0.2, 2, 3, 8));
            FxManager.add(new Things.Flash(from, 0.7, look, 0, 3));
            FxManager.flashSky(to);
        } else FxManager.add(new Things.Ray(from, to, look, wide * 0.75, 0, 10));
        FxManager.add(new Things.Flash(to, 0.9, look, 0, 5));
        int n = few(4 + length * 1.6);
        for (int i = 0; i < n; i++) {
            Vec3 at = from.add(way.scale((i + RNG.nextDouble()) / n));
            FxManager.add(Bit.shape(i % 6 == 0 ? sign(look, RNG) : spark(look), look, at, dir().scale(some(0.03, 0.1)), some(0.06, 0.14), RNG.nextInt(3), 10 + RNG.nextInt(14)).drift(0.9, 0, 0.004).turn(some(0, 6), some(-0.3, 0.3)));
        }
        // The path stays marked by smoke for a while
        for (int i = few(length * 1.3 * look.smoke); i > 0; i--) {
            Vec3 at = from.add(way.scale(some(Math.min(0.5, 1.5 / Math.max(1, length)), 1)));
            FxManager.add(Bit.puff(look == Look.FROST ? Art.FOG : Art.SMOKE, look, at, dir().scale(0.012), some(0.12, 0.28), 4 + RNG.nextInt(5), 24 + RNG.nextInt(26)).drift(0.96, 0.0004, 0.004));
        }
    }

    /** Wind: strands that wind around each other and rush away, and what they tear off the ground. */
    static void gust(Vec3 from, Vec3 to, double wide, Look look) {
        Vec3 way = to.subtract(from).normalize();
        double length = to.distanceTo(from);
        Vec3 side = Math.abs(way.y) > 0.99 ? new Vec3(1, 0, 0) : way.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(way);
        double start = some(0, Mth.TWO_PI);
        for (int strand = 0; strand < 4; strand++) {
            int n = few(length * 2.2);
            for (int i = 0; i < n; i++) {
                double far = length * (i + RNG.nextDouble()) / n;
                double a = start + strand * Mth.HALF_PI + far * 0.7, off = wide * Math.min(1, 0.35 + far * 0.12) * some(0.8, 1.15);
                Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 round = side.scale(-Math.sin(a)).add(up.scale(Math.cos(a)));
                Vec3 at = from.add(way.scale(far)).add(out.scale(off));
                Vec3 speed = way.scale(some(0.35, 0.6)).add(round.scale(0.14));
                int when = (int) (far * 0.45); // it rolls forward
                if (i % 3 == 0) FxManager.add(Bit.shape(i % 2 == 0 ? sign(look, RNG) : spark(look), look, at, speed, some(0.1, 0.2), when, 9 + RNG.nextInt(8)).drift(0.93, 0, 0.004).turn(some(0, 6), some(0.2, 0.5)));
                else FxManager.add(Bit.puff(Art.FOG, look, at, speed, some(0.16, 0.3) + far * 0.008, when, 9 + RNG.nextInt(9)).drift(0.92, 0, 0.004));
            }
        }
        for (int i = few(length * 1.8); i > 0; i--) {
            Vec3 at = from.add(way.scale(some(1, length))).add(side.scale(some(-wide, wide)));
            Vec3 foot = FxManager.floor(at);
            if (foot == at) continue;
            int when = (int) (foot.distanceTo(from) * 0.45);
            Vec3 speed = way.scale(some(0.25, 0.5)).add(0, some(0.05, 0.16), 0);
            if (i % 3 == 0) FxManager.add(Bit.puff(Art.SMOKE, Look.STONE, foot.add(0, 0.2, 0), speed, some(0.14, 0.26), when, 16 + RNG.nextInt(12)).drift(0.9, 0.001, 0.004));
            else FxManager.add(Bit.shape(mote(LEAF, LEAF, CHIP), Look.NATURE, foot.add(0, 0.2, 0), speed, some(0.07, 0.13), when, 20 + RNG.nextInt(16)).drift(0.94, -0.006, 0.01).turn(some(0, 6), some(-0.5, 0.5)));
        }
    }

    static void column(Vec3 at, double size, Look look) {
        FxManager.add(new Things.Shaft(at, Math.min(2.6, size), look, 0, 15));
        FxManager.add(new Things.Sigil(at.add(0, 0.06, 0), size * 1.5, look, RNG.nextLong(), false, 0, 20));
        FxManager.add(new Things.Wave(at.add(0, 0.08, 0), size * 1.8, 0.3, look, 2, 9));
        for (int i = few(8 + size * 5); i > 0; i--)
            FxManager.add(Bit.shape(i % 4 == 0 ? sign(look, RNG) : new Canvas.Shape(6, 0), look, at.add(around(some(0, 6.28), size * some(0.3, 1.1))).add(0, some(0, 3), 0), new Vec3(0, some(0.06, 0.2), 0), some(0.1, 0.24), RNG.nextInt(8), 14 + RNG.nextInt(16)).drift(0.95, 0, 0.002));
        smoke(at, size, 3 * size * look.smoke, look, 8, 0.35, 36);
    }

    /** Around a creature that magic changes. */
    static void on(Entity e, Look look) {
        double wide = e.getBbWidth() * 0.5 + 0.35, tall = e.getBbHeight();
        double start = some(0, 6.28), turns = some(1.2, 2.6);
        int n = few(13);
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            Vec3 off = around(start + t * turns * Mth.TWO_PI, wide * some(0.85, 1.2)).add(0, tall * t * 0.9, 0);
            FxManager.add(Bit.shape(i % 3 == 0 ? sign(look, RNG) : spark(look), look, off, new Vec3(0, some(0.02, 0.05), 0), some(0.07, 0.15), (int) (t * 7), 12 + RNG.nextInt(10)).follow(e).turn(some(-0.3, 0.3), some(-0.1, 0.1)));
        }
        FxManager.add(new Things.Wave(e.position().add(0, 0.08, 0), wide * 2.2, 0.35, look, 0, 8));
        smoke(e.position().add(0, 0.2, 0), wide, 3 * look.smoke, look, 5, 0.2, 28);
    }

    /** What a bolt leaves behind on its way. */
    static void trail(Vec3 at, Vec3 back, Look look, boolean explodes) {
        for (int i = few(2.4); i > 0; i--) FxManager.add(Bit.shape(spark(look), look, at.add(back.scale(RNG.nextDouble())).add(dir().scale(0.12)), dir().scale(0.03), some(0.06, 0.14), 0, 7 + RNG.nextInt(8)).drift(0.92, 0, 0.004).turn(some(0, 6), 0.2));
        if (look == Look.FIRE) FxManager.add(Bit.puff(Art.CLOUD, look, at.add(back.scale(0.5)), dir().scale(0.02), explodes ? 0.4 : 0.22, 0, 11));
        if (look == Look.FROST) FxManager.add(Bit.puff(Art.FOG, look, at.add(back.scale(0.5)), dir().scale(0.02), 0.24, 0, 20 + RNG.nextInt(12)).drift(0.95, -0.0006, 0.003));
        else smoke(at.add(back.scale(0.7)), 0.1, (explodes ? 0.4 : 0.9) * look.smoke, look, 1, 0.2, 24);
    }

    // --- Bonds ---

    /** What the head of a ribbon loses on its way. */
    static void shed(Vec3 at, Look look) {
        for (int i = few(1.3); i > 0; i--) FxManager.add(Bit.shape(i % 2 == 0 ? sign(look, RNG) : spark(look), look, at, dir().scale(0.02), some(0.05, 0.11), 0, 9 + RNG.nextInt(9)).drift(0.93, -0.001, 0.004).turn(some(-0.4, 0.4), some(-0.1, 0.1)));
        if (look.smoke > 0) smoke(at, 0.08, 0.35 * look.smoke, look, 1, 0.13, 22);
    }

    /** Ribbons around someone tear to pieces. */
    static void tear(Vec3 feet, double wide, double tall, Look look, double n) {
        for (int i = few(n); i > 0; i--) {
            Vec3 out = around(some(0, 6.28), 1);
            boolean rune = i % 2 == 0;
            FxManager.add(Bit.shape(rune ? new Canvas.Shape(RNG.nextInt(16), 2) : spark(look), look, feet.add(out.scale(wide)).add(0, tall * some(0.15, 0.9), 0), out.scale(some(0.04, 0.12)).add(0, some(0.02, 0.08), 0), some(0.08, 0.15), 0, 14 + RNG.nextInt(12))
                    .drift(0.92, -0.008, 0.003).turn(some(0, 6), some(-0.3, 0.3)));
        }
        smoke(feet.add(0, tall * 0.5, 0), wide, 3 * look.smoke, look, 2, 0.18, 28);
    }

    /** One tick of magic that has hold of a creature. @param sign what floats over it, or -1 */
    static void bond(Entity e, Hold hold, Look look, double wide, int sign) {
        double tall = e.getBbHeight();
        Vec3 off = around(some(0, 6.28), wide * some(0.9, 1.25));
        switch (hold) {
            case CHARMED, ASLEEP, REVEALED, CHANGED, LIFTED, MARKED, DOMINATED -> {
                if (RNG.nextInt(hold == Hold.MARKED ? 16 : 7) != 0) return;
                boolean own = sign >= 0 && hold != Hold.MARKED;
                for (int i = few(1); i > 0; i--) FxManager.add(Bit.shape(own ? new Canvas.Shape(sign, 1) : spark(look), look, off.add(0, tall * some(0.3, 0.9), 0), new Vec3(0, some(0.015, 0.04), 0), some(0.06, 0.11), 0, 22 + RNG.nextInt(14)).follow(e).turn(some(-0.4, 0.4), some(-0.03, 0.03)));
            }
            case FRIGHTENED, BLINDED -> {
                if (RNG.nextInt(5) == 0) smoke(e.position().add(off.scale(0.8)).add(0, tall * some(0.4, 0.9), 0), 0.1, 1, look, 0, 0.2, 26);
            }
            case BANED, PRONE -> {
                if (RNG.nextInt(6) == 0) for (int i = few(1); i > 0; i--) FxManager.add(Bit.shape(spark(look), look, off.add(0, tall * some(0.5, 0.9), 0), new Vec3(0, -some(0.02, 0.05), 0), some(0.05, 0.1), 0, 16 + RNG.nextInt(8)).follow(e));
            }
            case HELD, RESTRAINED, BANISHED -> {
                if (RNG.nextInt(9) == 0) for (int i = few(1); i > 0; i--) FxManager.add(Bit.shape(new Canvas.Shape(RNG.nextInt(16), 2), look, off.add(0, tall * some(0.1, 0.8), 0), new Vec3(0, 0.01, 0), some(0.06, 0.1), 0, 18 + RNG.nextInt(10)).follow(e));
            }
        }
    }

    // --- Areas that stay ---

    /** One tick of an area that lasts. */
    static void area(Vec3 at, double size, Look look, int age) {
        double busy = Math.min(1.6, 0.4 + size * 0.14);
        Vec3 spot = at.add(around(some(0, 6.28), size * Math.sqrt(RNG.nextDouble())));
        boolean fog = look == Look.POISON || look == Look.SHADOW || look == Look.WIND;
        if (RNG.nextDouble() < busy * (fog ? 1.6 : 0.35)) {
            Bit b = look == Look.SHADOW ? Bit.puff(Art.SMOKE, look, spot.add(0, some(0.2, 1.8), 0), dir().scale(0.015), some(0.6, 1.2), 0, 34 + RNG.nextInt(30))
                    : Bit.puff(fog || look == Look.FROST ? Art.FOG : Art.SMOKE, look, spot.add(0, some(0.15, fog ? 1.6 : 0.4), 0), dir().scale(0.02), some(0.3, fog ? 1.0 : 0.5), 0, 34 + RNG.nextInt(30));
            FxManager.add(b.drift(0.97, fog ? 0 : 0.0005, 0.004));
        }
        for (int i = few(busy * 0.7); i > 0; i--) {
            Vec3 p = at.add(around(some(0, 6.28), size * Math.sqrt(RNG.nextDouble()))).add(0, some(0.1, 0.9), 0);
            FxManager.add(Bit.shape(RNG.nextInt(3) == 0 ? sign(look, RNG) : spark(look), look, p, new Vec3(0, some(0.01, 0.05), 0), some(0.07, 0.17), 0, 18 + RNG.nextInt(22)).drift(0.97, 0.0003, 0.007).turn(some(-0.5, 0.5), some(-0.12, 0.12)));
        }
        switch (look) {
            case FIRE -> {
                if (RNG.nextDouble() < busy * 0.8) FxManager.add(Bit.puff(Art.CLOUD, look, spot.add(0, 0.3, 0), new Vec3(0, some(0.03, 0.08), 0), some(0.3, 0.7), 0, 16 + RNG.nextInt(8)).drift(0.95, 0.002, 0.003));
            }
            case LIGHTNING -> {
                if (age % 40 == 1) {
                    Vec3 foot = FxManager.floor(spot);
                    FxManager.add(new Things.Arc(foot.add(some(-3, 3), 18, some(-3, 3)), foot, look, 0.3, 0.1, 6, 0, 9));
                    impact(foot.add(0, 0.3, 0), 1.6, look, 1);
                    FxManager.flashSky(foot);
                } else if (RNG.nextInt(7) == 0) FxManager.add(new Things.Arc(spot.add(0, 0.15, 0), spot.add(dir().scale(1.6)).add(0, 0.5, 0), look, 0.09, 0.3, 1, 0, 4 + RNG.nextInt(4)));
            }
            case FROST -> {
                if (RNG.nextInt(9) == 0) FxManager.add(new Things.Crystal(FxManager.floor(spot), upward(1.2), some(0.4, 0.9), 0.09, look, 0, 24 + RNG.nextInt(20)));
            }
            case ELDRITCH, NECROTIC -> {
                if (RNG.nextDouble() < busy * 0.4) FxManager.add(Bit.puff(Art.CLOUD, look, spot.add(0, 0.2, 0), new Vec3(0, some(0.02, 0.06), 0), some(0.2, 0.5), 0, 20 + RNG.nextInt(10)).drift(0.95, 0.001, 0.003));
            }
            default -> {}
        }
    }
}
