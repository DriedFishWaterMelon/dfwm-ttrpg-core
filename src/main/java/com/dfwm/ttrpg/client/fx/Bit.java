package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.fx.Look;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** One small thing in the air: a spark, a sign, a puff of smoke. No two of them look, turn and drift alike. */
final class Bit {
    enum Art {
        /** A small shape in the colour of the magic. */
        SHAPE(1),
        /** Black smoke. */
        SMOKE(10),
        /** A cloud that keeps the colour of the magic. */
        FOG(12),
        /** Fire that turns to soot. */
        CLOUD(12);

        final int frames;

        Art(int frames) {
            this.frames = frames;
        }
    }

    private final Art art;
    private final Look look;
    private final Canvas.Shape shape;
    private final int life;
    private Vec3 at, speed;
    private int age;
    private double keeps = 1, lift, swirl;
    private double from, to, roll, spin;
    private int light = Canvas.BRIGHT;
    private int variant;
    private boolean mirrored;
    private boolean trails;
    private Entity follows;

    private Bit(Art art, Look look, Canvas.Shape shape, Vec3 at, Vec3 speed, double size, int delay, int life) {
        this.art = art;
        this.look = look;
        this.shape = shape;
        this.at = at;
        this.speed = speed;
        this.from = this.to = size;
        this.age = -delay;
        this.life = Math.max(1, life);
    }

    static Bit shape(Canvas.Shape shape, Look look, Vec3 at, Vec3 speed, double size, int delay, int life) {
        return new Bit(Art.SHAPE, look, shape, at, speed, size * 1.5, delay, life);
    }

    static Bit puff(Art art, Look look, Vec3 at, Vec3 speed, double size, int delay, int life) {
        Bit b = new Bit(art, look, null, at, speed, size, delay, life);
        b.variant = FxManager.RNG.nextInt(8);
        b.mirrored = FxManager.RNG.nextBoolean();
        b.roll = (FxManager.RNG.nextDouble() - 0.5) * 0.9;
        b.spin = (FxManager.RNG.nextDouble() - 0.5) * (art == Art.SMOKE ? 0.025 : 0.05);
        b.from = size * 0.7;
        b.to = size * 1.25;
        if (art == Art.SMOKE) b.light = FxManager.lightAt(at);
        return b;
    }

    /** @param keeps how much of its speed is left after each tick
     *  @param lift  climbs when above 0, falls when below
     *  @param swirl how strongly the air carries it about */
    Bit drift(double keeps, double lift, double swirl) {
        this.keeps = keeps;
        this.lift = lift;
        this.swirl = swirl;
        return this;
    }

    Bit size(double from, double to) {
        this.from = from;
        this.to = to;
        return this;
    }

    Bit turn(double roll, double spin) {
        this.roll = roll;
        this.spin = spin;
        return this;
    }

    Bit trail() {
        trails = true;
        return this;
    }

    Bit follow(Entity e) {
        follows = e;
        return this;
    }

    /** Returns whether it is over. */
    boolean tick() {
        if (++age <= 0) return false;
        at = at.add(speed);
        speed = speed.scale(keeps).add(0, lift, 0);
        if (swirl > 0) speed = speed.add(FxManager.air(at).scale(swirl));
        if (trails && age < 16) FxManager.add(puff(Art.SMOKE, look, at, new Vec3(0, 0.01, 0), 0.16 + 0.1 * FxManager.RNG.nextDouble(), 0, 14 + FxManager.RNG.nextInt(12)));
        return age >= life || follows != null && follows.isRemoved();
    }

    void draw(Canvas c) {
        if (age < 0) return;
        double t = Mth.clamp((age + c.part) / life, 0, 1);
        Vec3 p = at.add(speed.scale(c.part));
        if (follows != null) p = p.add(follows.getPosition(c.part));
        double size = Mth.lerp(1 - (1 - t) * (1 - t), from, to);
        // Never a wall of colour right before the eyes
        if (p.distanceToSqr(c.eye) < (art == Art.SHAPE ? 0.4 + 80 * size * size : 3 + 9 * size * size)) return;
        double angle = roll + spin * (age + c.part);
        if (art == Art.SHAPE) {
            size *= Math.min(1, Math.min((age + c.part + 0.6) / 1.6, (1 - t) * 3.5));
            c.billboard(Canvas.sheet(look), shape.cell(Math.min(3, (int) (t * 4))), -1, Canvas.BRIGHT, p, size, angle);
            return;
        }
        int frame = Math.min(art.frames - 1, (int) (t * art.frames));
        float u = variant / 8f;
        float v = frame / (float) art.frames;
        Canvas.Cell part = mirrored ? new Canvas.Cell(u + 0.125f, v, u, v + 1f / art.frames) : new Canvas.Cell(u, v, u + 0.125f, v + 1f / art.frames);
        RenderType type = switch (art) {
            case SMOKE -> Canvas.SMOKE;
            case FOG -> Canvas.fog(look);
            default -> Canvas.cloud(look);
        };
        // Black smoke keeps a hint of its magic while it is young
        int color = art == Art.SMOKE ? Canvas.mix(Canvas.mix(0x8C8890, look.tone(3), 0.4), 0x8C8890, t * 2.5) : -1;
        c.billboard(type, part, color, light, p, size, angle);
    }
}
