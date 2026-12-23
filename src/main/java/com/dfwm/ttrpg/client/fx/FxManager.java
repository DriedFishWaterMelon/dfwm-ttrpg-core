package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.network.FxS2CPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Draws spells: rendered pixel-art pictures that face the viewer, magic circles on the ground, and blocky 3D models. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT)
public final class FxManager {
    private static final int MAX_SPRITES = 900;
    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final Random RNG = new Random();
    private static ClientLevel level;

    private FxManager() {}

    /** The flipbooks in textures/fx: how many frames, stacked from top to bottom. */
    private enum Book {
        BURST(12), PUFF(8), RING(10), BEAM(6), ORB(6), RUNE(1);

        final int frames;

        Book(int frames) {
            this.frames = frames;
        }

        ResourceLocation texture(Look look) {
            return new ResourceLocation(TtrpgMod.MOD_ID, "textures/fx/" + name().toLowerCase() + "_" + look.id() + ".png");
        }
    }

    /** One picture that plays once. */
    private static final class Sprite {
        final Book book;
        final Look look;
        final Entity follows;
        final Vec3 speed;
        final float half;
        final int life;
        Vec3 at;
        int age;

        Sprite(Book book, Look look, Vec3 at, Vec3 speed, Entity follows, float half, int delay, int life) {
            this.book = book;
            this.look = look;
            this.at = at;
            this.speed = speed;
            this.follows = follows;
            this.half = half;
            this.age = -delay;
            this.life = life;
        }
    }

    /** Something that goes on for a while and may give off sprites. */
    private static final class Effect {
        final FxS2CPacket m;
        final long seed;
        int age;
        boolean stopped;
        /** Where each model stands, on the ground. */
        final List<Vec3> spots = new ArrayList<>();

        Effect(FxS2CPacket m) {
            this.m = m;
            this.seed = m.id() * 7919L;
        }
    }

    // --- Starting ---

    public static void add(FxS2CPacket m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        changeLevel(mc.level);
        Vec3 at = m.from();
        switch (m.kind()) {
            case STOP -> EFFECTS.forEach(e -> {
                if (e.m.id() == m.id()) e.stopped = true;
            });
            case BURST -> burst(m, delayAt(m.to()));
            case CONE -> cone(m);
            case ON -> {
                Entity on = mc.level.getEntity(m.entity());
                if (on != null) glow(on, m.look());
            }
            case RING, COLUMN, BOLT, BEAM -> {
                EFFECTS.add(new Effect(m));
                if (m.kind() == Fx.Kind.RING) {
                    int n = Math.min(24, 6 + (int) (m.size() * 2));
                    for (int i = 0; i < n; i++) {
                        double a = i * Math.PI * 2 / n + RNG.nextDouble() * 0.3;
                        Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
                        sprite(Book.PUFF, m.look(), at.add(out.scale(0.5)).add(0, 0.35, 0), out.scale(m.size() / 13), null, 0.28f, RNG.nextInt(3), 11);
                    }
                }
            }
            case ZONE, RISE, FALL -> {
                Effect e = new Effect(m);
                place(e);
                EFFECTS.add(e);
            }
            case ORBIT -> EFFECTS.add(new Effect(m));
        }
    }

    /** Clears the picture, so that the next one shows a single spell. For automated checks. */
    public static void forget() {
        SPRITES.clear();
        EFFECTS.clear();
    }

    private static void changeLevel(ClientLevel now) {
        if (level == now) return;
        level = now;
        SPRITES.clear();
        EFFECTS.clear();
    }

    private static void sprite(Book book, Look look, Vec3 at, Vec3 speed, Entity follows, float half, int delay, int life) {
        if (SPRITES.size() < MAX_SPRITES) SPRITES.add(new Sprite(book, look, at, speed, follows, half, delay, life));
    }

    /** A burst waits for the bolt that brings it. */
    private static int delayAt(Vec3 at) {
        int wait = 0;
        for (Effect e : EFFECTS) {
            if (e.m.kind() == Fx.Kind.BOLT && e.age <= 1 && e.m.to().distanceToSqr(at) < 2.5) wait = Math.max(wait, e.m.ticks() - 1);
        }
        return wait;
    }

    private static Vec3 scatter(double radius) {
        Vec3 v = new Vec3(RNG.nextGaussian(), RNG.nextGaussian(), RNG.nextGaussian()).normalize();
        return v.scale(radius * Math.cbrt(RNG.nextDouble()));
    }

    private static void burst(FxS2CPacket m, int delay) {
        float middle = Math.min(2.6f, m.size() * 1.05f);
        sprite(Book.BURST, m.look(), m.to(), Vec3.ZERO, null, middle, delay, 14);
        if (m.size() > 1.7f) {
            int more = Math.min(26, (int) (m.size() * m.size() * 0.7));
            for (int i = 0; i < more; i++) {
                Vec3 off = scatter(m.size() * 0.92).multiply(1, 0.6, 1);
                sprite(Book.BURST, m.look(), m.to().add(off.x, Math.max(-0.2, off.y), off.z), off.scale(0.01), null, 0.8f + RNG.nextFloat() * 0.8f, delay + 1 + (int) (off.length() * 0.7), 11 + RNG.nextInt(4));
            }
        }
        for (int i = 0; i < 6 + m.size() * 3; i++) {
            Vec3 way = scatter(1).normalize();
            sprite(Book.PUFF, m.look(), m.to(), way.scale(0.06 + m.size() * 0.055 * RNG.nextDouble()), null, 0.14f + RNG.nextFloat() * 0.16f, delay + RNG.nextInt(4), 10 + RNG.nextInt(7));
        }
    }

    private static void cone(FxS2CPacket m) {
        Vec3 way = m.to().subtract(m.from()).normalize();
        Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(way);
        for (int i = 0; i < 34; i++) {
            double far = m.size() * Math.sqrt((i + 1) / 34.0);
            double a = RNG.nextDouble() * Math.PI * 2;
            double wide = far * 0.55 * Math.sqrt(RNG.nextDouble());
            Vec3 at = m.from().add(way.scale(far)).add(side.scale(Math.cos(a) * wide)).add(up.scale(Math.sin(a) * wide * 0.6));
            boolean big = i % 2 == 0;
            sprite(big ? Book.BURST : Book.PUFF, m.look(), at, way.scale(0.09), null, big ? 0.25f + (float) far * 0.11f : 0.25f, (int) (far * 0.9), 11);
        }
    }

    /** Little lights that climb around a creature. */
    private static void glow(Entity on, Look look) {
        float wide = on.getBbWidth() * 0.5f + 0.35f;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI * 2 / 12 * 2.4;
            Vec3 at = new Vec3(Math.cos(a) * wide, on.getBbHeight() * i / 14.0, Math.sin(a) * wide);
            sprite(Book.PUFF, look, at, new Vec3(0, 0.05, 0), on, 0.20f + RNG.nextFloat() * 0.08f, i * 2 / 3, 12);
        }
    }

    private static void place(Effect e) {
        FxS2CPacket m = e.m;
        if (m.model().isEmpty()) return;
        Random r = new Random(e.seed);
        int n = m.kind() == Fx.Kind.ZONE ? m.model().equals("guardian") || m.model().equals("fireball") ? 1 : Mth.clamp((int) (m.size() * m.size() * 0.6), 4, 26) : m.count();
        for (int i = 0; i < n; i++) {
            double a = i * 2.39996 + r.nextDouble() * 0.4; // the angle that spreads points evenly
            double far = n == 1 ? 0 : m.size() * Math.sqrt((i + 0.5) / n) * 0.95;
            e.spots.add(floor(m.to().add(Math.cos(a) * far, 0, Math.sin(a) * far)));
        }
    }

    private static Vec3 floor(Vec3 at) {
        var hit = level.clip(new ClipContext(at.add(0, 2.5, 0), at.subtract(0, 4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? at : hit.getLocation();
    }

    // --- Moving on ---

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            level = null;
            SPRITES.clear();
            EFFECTS.clear();
            return;
        }
        changeLevel(mc.level);
        SPRITES.removeIf(s -> {
            if (++s.age > 0) s.at = s.at.add(s.speed);
            return s.age >= s.life || s.follows != null && s.follows.isRemoved();
        });
        EFFECTS.removeIf(e -> {
            e.age++;
            if (e.m.entity() >= 0 && mc.level.getEntity(e.m.entity()) == null) return true;
            giveOff(e);
            return e.stopped || e.age >= e.m.ticks();
        });
    }

    private static void giveOff(Effect e) {
        FxS2CPacket m = e.m;
        switch (m.kind()) {
            case BOLT -> {
                Vec3 at = m.from().lerp(m.to(), Math.min(1, e.age / (double) m.ticks()));
                sprite(Book.PUFF, m.look(), at, scatter(0.03), null, 0.26f, 0, 9);
                sprite(Book.PUFF, m.look(), at.lerp(m.from(), 0.5 / m.ticks()), scatter(0.02), null, 0.18f, 0, 7);
            }
            case ZONE -> {
                boolean cloud = m.look() == Look.POISON || m.look() == Look.SHADOW;
                int n = cloud ? 4 : m.size() > 5 ? 3 : 2;
                for (int i = 0; i < n; i++) {
                    double a = RNG.nextDouble() * Math.PI * 2;
                    double far = m.size() * Math.sqrt(RNG.nextDouble());
                    Vec3 at = m.to().add(Math.cos(a) * far, 0.3 + RNG.nextDouble() * 1.2, Math.sin(a) * far);
                    boolean big = i == 0 && (cloud || e.age % 3 == 0);
                    sprite(big ? Book.BURST : Book.PUFF, m.look(), at, new Vec3(0, 0.03, 0), null, big ? 0.9f : 0.24f, 0, big ? 16 : 14);
                }
            }
            case FALL -> {
                for (int i = 0; i < e.spots.size(); i++) {
                    if (e.age == landing(e, i)) {
                        sprite(Book.BURST, m.look(), e.spots.get(i).add(0, 0.6, 0), Vec3.ZERO, null, m.model().equals("meteor") ? 2.4f : 0.9f, 0, 13);
                    } else if (e.age < landing(e, i) && e.age > landing(e, i) - 10) {
                        sprite(Book.PUFF, m.look(), falling(e, i, e.age), scatter(0.04), null, 0.4f, 0, 8);
                    }
                }
            }
            case COLUMN -> {
                if (e.age > 9) return;
                double a = RNG.nextDouble() * Math.PI * 2;
                sprite(Book.PUFF, m.look(), m.to().add(Math.cos(a) * m.size(), 0.2, Math.sin(a) * m.size()), new Vec3(0, 0.16, 0), null, 0.28f, 0, 12);
            }
            default -> {}
        }
    }

    /** The tick at which this one hits the ground. */
    private static int landing(Effect e, int i) {
        return 8 + i * Math.max(1, (e.m.ticks() - 10) / e.spots.size());
    }

    private static Vec3 falling(Effect e, int i, float age) {
        double left = Math.max(0, landing(e, i) - age);
        return e.spots.get(i).add(left * 0.5, 0.4 + left * 1.5, left * 0.3);
    }

    // --- Drawing ---

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || SPRITES.isEmpty() && EFFECTS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) return;
        Camera camera = event.getCamera();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float part = event.getPartialTick();
        pose.pushPose();
        pose.translate(-camera.getPosition().x, -camera.getPosition().y, -camera.getPosition().z);
        for (Effect e : EFFECTS) draw(e, camera, pose, buffers, part);
        for (Sprite s : SPRITES) {
            if (s.age < 0) continue;
            Vec3 at = s.at.add(s.speed.scale(part));
            if (s.follows != null) at = at.add(s.follows.getPosition(part));
            // Never a wall of colour right before the eyes
            if (at.distanceToSqr(camera.getPosition()) < 0.5 + 6 * s.half * s.half) continue;
            int frame = Math.min(s.book.frames - 1, (int) ((s.age + part) * s.book.frames / s.life));
            billboard(buffers, pose, camera, s.book, s.look, frame, at, s.half);
        }
        pose.popPose();
        buffers.endBatch();
    }

    private static void draw(Effect e, Camera camera, PoseStack pose, MultiBufferSource buffers, float part) {
        FxS2CPacket m = e.m;
        float age = e.age + part;
        float through = Mth.clamp(age / m.ticks(), 0, 1);
        switch (m.kind()) {
            case BOLT -> {
                Vec3 at = m.from().lerp(m.to(), through);
                if (at.distanceToSqr(camera.getPosition()) < 1.2) return;
                if (m.model().isEmpty()) {
                    billboard(buffers, pose, camera, Book.ORB, m.look(), e.age % Book.ORB.frames, at, 0.34f);
                    return;
                }
                Vec3 way = m.to().subtract(m.from());
                pose.pushPose();
                pose.translate(at.x, at.y, at.z);
                pose.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
                pose.mulPose(Axis.XP.rotation((float) -Math.atan2(way.y, way.horizontalDistance())));
                boolean upright = m.model().equals("sword") || m.model().equals("hammer");
                pose.mulPose(upright ? Axis.XP.rotationDegrees(age * 40) : Axis.ZP.rotationDegrees(age * 24));
                model(m.model(), pose, buffers, m.model().equals("fireball") ? 0.9f : 0.75f, 1, upright);
                pose.popPose();
            }
            case BEAM -> beam(e, camera, pose, buffers, m.from(), m.to(), 0.30f * (1 - through * through));
            case COLUMN -> {
                float wide = (float) Math.min(2.2, m.size()) * Mth.sin((float) Math.PI * Math.min(1, through * 0.85f + 0.15f));
                beam(e, camera, pose, buffers, m.to(), m.to().add(0, 14, 0), wide);
                ground(buffers, pose, Book.RING, m.look(), (int) (through * 9), m.to().add(0, 0.06, 0), (float) m.size() * 1.6f, 0);
            }
            case RING -> ground(buffers, pose, Book.RING, m.look(), Math.min(9, (int) (through * 10)), m.to().add(0, 0.07, 0), m.size() * 1.08f, 0);
            case ZONE -> {
                float grow = Math.min(1, age / 8) * Math.min(1, (m.ticks() - age) / 8);
                ground(buffers, pose, Book.RUNE, m.look(), 0, m.to().add(0, 0.05, 0), m.size() * grow, age * 0.02f);
                standing(e, pose, buffers, grow, age);
            }
            case RISE -> standing(e, pose, buffers, Math.min(1, age / 5) * Math.min(1, (m.ticks() - age) / 8), age);
            case ORBIT -> orbit(e, camera, pose, buffers, age, part);
            case FALL -> {
                for (int i = 0; i < e.spots.size(); i++) {
                    if (age > landing(e, i) || age < landing(e, i) - 12) continue;
                    Vec3 at = falling(e, i, age);
                    pose.pushPose();
                    pose.translate(at.x, at.y, at.z);
                    pose.mulPose(Axis.YP.rotationDegrees(age * 13 + i * 70));
                    pose.mulPose(Axis.XP.rotationDegrees(age * 17));
                    model(m.model(), pose, buffers, m.model().equals("meteor") ? 2.4f : 1.3f, 1, false);
                    pose.popPose();
                }
            }
            default -> {}
        }
    }

    private static void standing(Effect e, PoseStack pose, MultiBufferSource buffers, float grow, float age) {
        String name = e.m.model();
        for (int i = 0; i < e.spots.size(); i++) {
            Vec3 at = e.spots.get(i);
            float size = switch (name) {
                case "guardian" -> 1.7f;
                case "fireball" -> 2.4f;
                case "web" -> 1.5f;
                default -> 0.75f + (i * 37 % 10) * 0.06f;
            };
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotationDegrees(i * 137));
            boolean grows = true;
            switch (name) {
                case "tentacle", "vine" -> pose.mulPose(Axis.ZP.rotationDegrees(9 * Mth.sin(age * 0.13f + i)));
                case "sword" -> {
                    pose.translate(0, 0.9 + 0.3 * Mth.sin(age * 0.2f + i), 0);
                    pose.mulPose(Axis.YP.rotationDegrees(age * 22));
                    pose.mulPose(Axis.ZP.rotationDegrees(90));
                    grows = false;
                }
                case "fireball" -> {
                    pose.translate(0, 1.0, 0);
                    pose.mulPose(Axis.XP.rotationDegrees(age * 9));
                    grows = false;
                }
                default -> {}
            }
            if (grow > 0) model(name, pose, buffers, size * (grows ? 1 : grow), grows ? grow : 1, grows);
            pose.popPose();
        }
    }

    private static void orbit(Effect e, Camera camera, PoseStack pose, MultiBufferSource buffers, float age, float part) {
        FxS2CPacket m = e.m;
        Entity around = level.getEntity(m.entity());
        if (around == null) return;
        Vec3 middle = around.getPosition(part).add(0, around.getBbHeight() * 0.55, 0);
        boolean lone = m.count() == 1;
        // What circles the viewer stays low and small, so that it doesn't stand in the way
        Minecraft mc = Minecraft.getInstance();
        boolean own = !lone && around == mc.player && mc.options.getCameraType().isFirstPerson();
        if (own) middle = middle.subtract(0, 0.75, 0);
        float grow = Math.min(1, age / 6) * Math.min(1, (m.ticks() - age) / 6);
        for (int i = 0; i < m.count(); i++) {
            float a = age * (lone ? 0.05f : 0.09f) + i * Mth.TWO_PI / m.count();
            Vec3 at = middle.add(Mth.cos(a) * m.size(), (lone ? 0.7 : 0) + 0.15 * Mth.sin(age * 0.12f + i * 2), Mth.sin(a) * m.size());
            if (at.distanceToSqr(camera.getPosition()) < 0.35) continue;
            if (m.model().isEmpty()) {
                billboard(buffers, pose, camera, Book.ORB, m.look(), (e.age / 2 + i) % Book.ORB.frames, at, 0.3f * grow);
                continue;
            }
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(Axis.YP.rotation(-a + Mth.HALF_PI)); // the front looks outward
            if (m.model().equals("dragon")) pose.mulPose(Axis.YP.rotationDegrees(-90));
            model(m.model(), pose, buffers, (lone ? 0.9f : own ? 0.4f : 0.7f) * grow, 1, false);
            pose.popPose();
        }
    }

    /** @param tall  stretches it upward
     *  @param stand its feet at the present point; otherwise its middle */
    private static void model(String name, PoseStack pose, MultiBufferSource buffers, float size, float tall, boolean stand) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(new ResourceLocation(TtrpgMod.MOD_ID, "fx/" + name));
        pose.pushPose();
        pose.scale(size, size * tall, size);
        pose.translate(-0.5, stand ? 0 : -0.5, -0.5);
        RenderType type = Sheets.cutoutBlockSheet();
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(type), null, model, 1, 1, 1, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        pose.popPose();
    }

    private static void billboard(MultiBufferSource buffers, PoseStack pose, Camera camera, Book book, Look look, int frame, Vec3 at, float half) {
        Vector3f left = new Vector3f(camera.getLeftVector()).mul(half);
        Vector3f up = new Vector3f(camera.getUpVector()).mul(half);
        Vec3 l = new Vec3(left);
        Vec3 u = new Vec3(up);
        quad(buffers, pose, book, look, frame, at.add(l).add(u), at.subtract(l).add(u), at.subtract(l).subtract(u), at.add(l).subtract(u));
    }

    private static void ground(MultiBufferSource buffers, PoseStack pose, Book book, Look look, int frame, Vec3 at, float half, float turn) {
        Vec3 x = new Vec3(Math.cos(turn), 0, Math.sin(turn)).scale(half);
        Vec3 z = new Vec3(-Math.sin(turn), 0, Math.cos(turn)).scale(half);
        quad(buffers, pose, book, look, frame, at.subtract(x).subtract(z), at.add(x).subtract(z), at.add(x).add(z), at.subtract(x).add(z));
    }

    /** A ray that always shows its broad side. Lightning breaks into jagged pieces that jump about. */
    private static void beam(Effect e, Camera camera, PoseStack pose, MultiBufferSource buffers, Vec3 from, Vec3 to, float half) {
        if (half <= 0.02f) return;
        Vec3 way = to.subtract(from);
        boolean jagged = e.m.look() == Look.LIGHTNING;
        int pieces = Mth.clamp((int) Math.ceil(way.length() / (jagged ? 0.9 : Math.max(1, half * 2))), 1, 60);
        Random r = new Random(e.seed + e.age / 2);
        Vec3 last = from;
        for (int i = 1; i <= pieces; i++) {
            Vec3 next = from.add(way.scale(i / (double) pieces));
            if (jagged && i < pieces) next = next.add((r.nextDouble() - 0.5) * 0.7, (r.nextDouble() - 0.5) * 0.7, (r.nextDouble() - 0.5) * 0.7);
            Vec3 side = next.subtract(last).cross(last.subtract(camera.getPosition())).normalize().scale(half);
            quad(buffers, pose, Book.BEAM, e.m.look(), e.age % Book.BEAM.frames, last.add(side), next.add(side), next.subtract(side), last.subtract(side));
            last = next;
        }
    }

    /** Corners in the order top left, top right, bottom right, bottom left. */
    private static void quad(MultiBufferSource buffers, PoseStack pose, Book book, Look look, int frame, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(book.texture(look)));
        float v0 = frame / (float) book.frames;
        float v1 = (frame + 1) / (float) book.frames;
        corner(out, pose, a, 0, v0);
        corner(out, pose, b, 1, v0);
        corner(out, pose, c, 1, v1);
        corner(out, pose, d, 0, v1);
    }

    private static void corner(VertexConsumer out, PoseStack pose, Vec3 at, float u, float v) {
        out.vertex(pose.last().pose(), (float) at.x, (float) at.y, (float) at.z).color(255, 255, 255, 255).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }

    /** Asks the game to load models/fx, which no block or item mentions. */
    @Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Models {
        private Models() {}

        @SubscribeEvent
        public static void onRegister(ModelEvent.RegisterAdditional event) {
            Minecraft.getInstance().getResourceManager().listResources("models/fx", r -> r.getNamespace().equals(TtrpgMod.MOD_ID) && r.getPath().endsWith(".json")).keySet()
                    .forEach(r -> event.register(new ResourceLocation(r.getNamespace(), r.getPath().substring("models/".length(), r.getPath().length() - ".json".length()))));
        }
    }
}
