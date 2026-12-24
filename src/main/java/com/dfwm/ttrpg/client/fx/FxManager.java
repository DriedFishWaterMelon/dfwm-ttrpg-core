package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Mine;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Hold;
import com.dfwm.ttrpg.fx.Look;
import com.dfwm.ttrpg.fx.ModSounds;
import com.dfwm.ttrpg.network.FxS2CPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Draws spells. The server says what happens where, {@link Spectacle} makes a scene of it out of {@link Bit}s and {@link Things},
 * and this keeps them going and draws them, together with the blocky 3D models.
 */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID, value = Dist.CLIENT)
public final class FxManager {
    static final Random RNG = new Random();
    private static final int MAX_BITS = 2200;
    private static final int MAX_THINGS = 500;
    private static final List<Bit> BITS = new ArrayList<>();
    private static final List<Things.Thing> THINGS = new ArrayList<>();
    private static final List<Effect> EFFECTS = new ArrayList<>();
    /** What came up while the lists were being walked through. */
    private static final List<Bit> NEW_BITS = new ArrayList<>();
    private static final List<Things.Thing> NEW_THINGS = new ArrayList<>();
    private static final List<Shake> SHAKES = new ArrayList<>();
    private static ClientLevel level;
    private static int ticks;
    /** How hard the view shakes, in degrees. It dies down by itself. */
    private static float shake;
    /** Far away fewer small things do. */
    private static double near = 1;

    /** The longest a frame took to draw all magic, in nanoseconds. */
    private static long slowest;

    private record Shake(double strong, int at) {}

    private FxManager() {}

    /** Something that goes on for a while. */
    private static final class Effect {
        final FxS2CPacket m;
        final long seed;
        int age;
        /** The age at which it ends. */
        int until;
        boolean stopped;
        /** Where each model stands, on the ground. */
        final List<Vec3> spots = new ArrayList<>();
        /** What ends together with it. */
        final List<Things.Thing> owned = new ArrayList<>();

        Effect(FxS2CPacket m) {
            this.m = m;
            this.until = m.ticks();
            this.seed = m.id() * 7919L;
        }

        void own(Things.Thing t) {
            owned.add(t);
            add(t);
        }
    }

    // --- For Spectacle ---

    static void add(Bit b) {
        if (BITS.size() + NEW_BITS.size() < MAX_BITS) NEW_BITS.add(b);
    }

    static void add(Things.Thing t) {
        if (THINGS.size() + NEW_THINGS.size() < MAX_THINGS) NEW_THINGS.add(t);
    }

    /** How many small things to make: fewer far away, and as many as the player wants. */
    static int few(double n) {
        double want = n * near * Mine.SPARKS.get() / 100.0;
        return (int) want + (RNG.nextDouble() < want - (int) want ? 1 : 0);
    }

    static int lightAt(Vec3 at) {
        return LevelRenderer.getLightColor(level, BlockPos.containing(at.x, at.y + 0.5, at.z));
    }

    /** The air is never still: smooth eddies that change with place and time. */
    static Vec3 air(Vec3 p) {
        double t = ticks * 0.045;
        return new Vec3(Math.sin(p.y * 1.3 + t) + Math.sin(p.z * 0.7 - t * 0.6), 0.5 * Math.sin(p.x * 1.1 + p.z * 0.9 + t * 0.8), Math.cos(p.x * 1.2 - t) + Math.sin(p.y * 0.9 + t * 0.7));
    }

    /** Shakes the view in so many ticks, less from far away. */
    static void shake(Vec3 at, double strong, int delay) {
        SHAKES.add(new Shake(strong * Math.max(0, 1 - eye().distanceTo(at) / 40), ticks + delay));
    }

    /** Lights up the whole sky for a moment, as lightning does. The game's option "Hide Lightning Flashes" turns it off. */
    static void flashSky(Vec3 at) {
        if (eye().distanceTo(at) < 48) level.setSkyFlashTime(2);
    }

    private static Vec3 eye() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static void nearTo(Vec3 at) {
        near = Mth.clamp(1.35 - eye().distanceTo(at) / 64, 0.3, 1);
    }

    // --- Starting ---

    public static void add(FxS2CPacket m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        changeLevel(mc.level);
        nearTo(m.to());
        Entity on = m.entity() < 0 ? null : mc.level.getEntity(m.entity());
        switch (m.kind()) {
            case STOP -> EFFECTS.forEach(e -> {
                if (e.m.id() == m.id()) e.stopped = true;
            });
            case CAST -> {
                if (on != null) Spectacle.cast(on, m.to(), m.look(), m.count(), on == mc.player && mc.options.getCameraType().isFirstPerson());
            }
            case RIBBON -> {
                if (on != null) add(new Bonds.Ribbon(m.from(), on, m.look(), m.ticks()));
                EFFECTS.add(new Effect(m)); // so that the impact waits
            }
            case HOLD -> {
                if (on != null) hold(m, on);
            }
            case BURST -> Spectacle.impact(m.to(), m.size(), m.look(), delayAt(m.to()));
            case BLAST -> blast(m.to(), m.size(), m.look(), delayAt(m.to()));
            case CONE -> Spectacle.cone(m.from(), m.to().subtract(m.from()).normalize(), m.size(), m.look());
            case RING -> Spectacle.ring(m.to(), m.size(), m.look());
            case BEAM -> Spectacle.beam(m.from(), m.to(), m.look(), m.size());
            case GUST -> Spectacle.gust(m.from(), m.to(), m.size(), m.look());
            case COLUMN -> Spectacle.column(m.to(), m.size(), m.look());
            case ON -> {
                if (on != null) Spectacle.on(on, m.look());
            }
            case BOLT, ORBIT, ECHO -> EFFECTS.add(new Effect(m));
            case ZONE, RISE, FALL -> {
                Effect e = new Effect(m);
                place(e);
                if (m.kind() == Fx.Kind.ZONE) e.own(new Things.Sigil(m.to().add(0, 0.05, 0), m.size(), m.look(), e.seed, true, 0, m.ticks()));
                EFFECTS.add(e);
            }
        }
    }

    private static void hold(FxS2CPacket m, Entity on) {
        Effect old = null;
        for (Effect e : EFFECTS) if (e.m.kind() == Fx.Kind.HOLD && e.m.entity() == m.entity() && e.m.count() == m.count()) old = e;
        if (m.ticks() == 0) {
            if (old == null) return;
            EFFECTS.remove(old);
            if (old.age > 0) Bonds.end(on, old.m.look());
            return;
        }
        Effect now = new Effect(m);
        if (old != null) {
            EFFECTS.remove(old);
            now.age = old.age;
        } else for (Things.Thing t : NEW_THINGS) {
            // It shows once the ribbon is there
            if (t instanceof Bonds.Ribbon r && r.on == on) now.age = -r.life + 4;
        }
        now.until = Math.max(0, now.age) + m.ticks() + Math.min(0, now.age);
        EFFECTS.add(now);
    }

    /** Whether any magic has hold of this creature. */
    static boolean isHeld(Entity e) {
        return EFFECTS.stream().anyMatch(x -> x.m.kind() == Fx.Kind.HOLD && x.m.entity() == e.getId());
    }

    private static void blast(Vec3 at, float size, Look look, int delay) {
        Spectacle.blast(at, size, look, delay);
        EFFECTS.add(new Effect(new FxS2CPacket(Fx.Kind.BLAST, look, "", at, at, -1, size, delay + 1, 1, 0)));
    }

    /** What an explosion does at the moment it goes off. */
    private static void boom(FxS2CPacket m) {
        Vec3 at = m.to();
        // The game's own explosion, the one of TNT, over the sound of this kind of magic
        level.playLocalSound(at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 4, 0.6f + RNG.nextFloat() * 0.16f, false);
        level.playLocalSound(at.x, at.y, at.z, ModSounds.get(m.look().hitSound()), SoundSource.PLAYERS, 0.8f, 0.8f + RNG.nextFloat() * 0.1f, false);
        shake(at, Math.min(1, m.size() / 6) * 2.2, 0);
    }

    /** Clears the picture, so that the next one shows a single spell. For automated checks. */
    public static void forget() {
        for (List<?> l : List.of(BITS, THINGS, EFFECTS, NEW_BITS, NEW_THINGS, SHAKES)) l.clear();
        shake = 0;
    }

    /** How much is in the air and how long the slowest frame took since the last call. For automated checks. */
    public static String load() {
        String out = BITS.size() + " bits, " + THINGS.size() + " things, slowest frame " + slowest / 10_000 / 100.0 + " ms";
        slowest = 0;
        return out;
    }

    private static void changeLevel(ClientLevel now) {
        if (level == now) return;
        level = now;
        forget();
        Canvas.prepare();
    }

    /** A burst waits for the bolt that brings it. */
    private static int delayAt(Vec3 at) {
        int wait = 0;
        for (Effect e : EFFECTS) {
            if ((e.m.kind() == Fx.Kind.BOLT || e.m.kind() == Fx.Kind.RIBBON) && e.age <= 1 && e.m.to().distanceToSqr(at) < 2.5) wait = Math.max(wait, e.m.ticks() - 1);
        }
        return wait;
    }

    private static void place(Effect e) {
        FxS2CPacket m = e.m;
        if (m.model().isEmpty()) return;
        boolean ice = m.model().equals("ice_shard");
        Random r = new Random(e.seed);
        int n = m.kind() == Fx.Kind.ZONE ? m.model().equals("guardian") || m.model().equals("fireball") ? 1 : Mth.clamp((int) (m.size() * m.size() * 0.6), 4, 26) : m.count();
        for (int i = 0; i < n; i++) {
            double a = i * 2.39996 + r.nextDouble() * 0.4; // the angle that spreads points evenly
            double far = n == 1 ? 0 : m.size() * Math.sqrt((i + 0.5) / n) * 0.95;
            Vec3 spot = floor(m.to().add(Math.cos(a) * far, 0, Math.sin(a) * far));
            if (ice) e.own(new Things.Crystal(spot, new Vec3(r.nextGaussian() * 0.22, 1, r.nextGaussian() * 0.22), 1.2 + r.nextDouble() * 1.3, 0.18 + r.nextDouble() * 0.12, m.look(), i / 3, m.ticks() - 2));
            else e.spots.add(spot);
        }
    }

    /** The ground below, or the same point when there is none near. */
    static Vec3 floor(Vec3 at) {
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
            forget();
            return;
        }
        changeLevel(mc.level);
        ticks++;
        shake *= 0.80f;
        SHAKES.removeIf(s -> {
            if (s.at > ticks) return false;
            shake = Math.max(shake, (float) s.strong);
            return true;
        });
        BITS.removeIf(Bit::tick);
        THINGS.removeIf(Things.Thing::step);
        List<Runnable> blasts = new ArrayList<>(); // they add effects of their own
        EFFECTS.removeIf(e -> {
            e.age++;
            boolean over = e.m.entity() >= 0 && mc.level.getEntity(e.m.entity()) == null;
            if (!over) {
                nearTo(e.m.to());
                giveOff(e, blasts);
                // The server says when a hold ends. It lets go a moment later than its time, so nothing ends too early here
                over = e.stopped || e.age >= e.until + (e.m.kind() == Fx.Kind.HOLD ? 40 : 0);
            }
            if (over) e.owned.forEach(Things.Thing::finish);
            return over;
        });
        blasts.forEach(Runnable::run);
        BITS.addAll(NEW_BITS);
        THINGS.addAll(NEW_THINGS);
        NEW_BITS.clear();
        NEW_THINGS.clear();
    }

    private static void giveOff(Effect e, List<Runnable> blasts) {
        FxS2CPacket m = e.m;
        switch (m.kind()) {
            case BLAST -> {
                if (e.age >= m.ticks()) boom(m);
            }
            case HOLD -> Bonds.tick(level.getEntity(m.entity()), Hold.values()[m.count()], m.look(), e.age);
            case ECHO -> {
                if (e.age < m.ticks()) return;
                level.playLocalSound(m.to().x, m.to().y, m.to().z, ModSounds.get(m.model()), SoundSource.PLAYERS, 0.9f, 1, false);
                if (ModSounds.low(m.model()) != null) level.playLocalSound(m.to().x, m.to().y, m.to().z, ModSounds.low(m.model()), SoundSource.PLAYERS, 0.9f, 1, false);
            }
            case BOLT -> {
                Vec3 at = m.from().lerp(m.to(), Math.min(1, e.age / (double) m.ticks()));
                Spectacle.trail(at, m.from().subtract(m.to()).scale(1.0 / m.ticks()), m.look(), m.model().equals("fireball"));
            }
            case ZONE -> Spectacle.area(m.to(), m.size(), m.look(), e.age);
            case ORBIT -> {
                Entity around = level.getEntity(m.entity());
                if (e.age % 5 == 0 && m.count() > 1 && around != null && !(around == Minecraft.getInstance().player && !Mine.CIRCLING_ME.get()))
                    Spectacle.area(around.position(), m.size(), m.look(), 2);
            }
            case FALL -> {
                for (int i = 0; i < e.spots.size(); i++) {
                    Vec3 spot = e.spots.get(i).add(0, 0.6, 0);
                    if (e.age < landing(e, i) && e.age > landing(e, i) - 10) Spectacle.trail(falling(e, i, e.age), new Vec3(0.5, 1.5, 0.3), m.look(), true);
                    if (e.age != landing(e, i)) continue;
                    if (m.model().equals("meteor")) blasts.add(() -> blast(spot, 4.5f, m.look(), 0));
                    else {
                        Spectacle.impact(spot, 1.7, m.look(), 1);
                        if (i % 2 == 0) level.playLocalSound(spot.x, spot.y, spot.z, ModSounds.get(m.look().hitSound()), SoundSource.PLAYERS, 0.9f, 0.75f + RNG.nextFloat() * 0.35f, false);
                    }
                }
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

    /** Explosions shake the view a little. The game's own slider "Distortion Effects" weakens it or turns it off. */
    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (shake < 0.02f || level == null) return;
        float strong = shake * Minecraft.getInstance().options.screenEffectScale().get().floatValue();
        double t = ticks + event.getPartialTick();
        event.setRoll(event.getRoll() + strong * Mth.sin((float) (t % 1000) * 2.3f));
        event.setPitch(event.getPitch() + strong * 0.6f * Mth.sin((float) (t % 1000) * 3.1f));
    }

    // --- Drawing ---

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || BITS.isEmpty() && EFFECTS.isEmpty() && THINGS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) return;
        long start = System.nanoTime();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float part = event.getPartialTick();
        pose.pushPose();
        Vec3 eye = event.getCamera().getPosition();
        pose.translate(-eye.x, -eye.y, -eye.z);
        Canvas c = new Canvas(pose, event.getCamera(), part);
        for (Effect e : EFFECTS) draw(e, c, buffers);
        buffers.endBatch();
        for (Bit b : BITS) b.draw(c);
        for (Things.Thing t : THINGS) if (t.age >= 0) t.draw(c, t.age + part);
        c.finish();
        pose.popPose();
        slowest = Math.max(slowest, System.nanoTime() - start);
    }

    private static void draw(Effect e, Canvas c, MultiBufferSource buffers) {
        FxS2CPacket m = e.m;
        PoseStack pose = c.pose;
        float age = e.age + c.part;
        switch (m.kind()) {
            case BOLT -> {
                Vec3 at = m.from().lerp(m.to(), Mth.clamp(age / m.ticks(), 0, 1));
                if (at.distanceToSqr(c.eye) < 1.2) return;
                Vec3 way = m.to().subtract(m.from());
                if (m.model().isEmpty() || m.model().equals("orb")) {
                    orb(c, at, m.look(), 0.36, age, e.seed);
                    return;
                }
                if (m.model().equals("ice_shard")) {
                    ice(c, at, m.look(), new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way.normalize().toVector3f()).rotateY(age * 0.4f), 0.13f, 0.55f);
                    return;
                }
                pose.pushPose();
                pose.translate(at.x, at.y, at.z);
                pose.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
                pose.mulPose(Axis.XP.rotation((float) -Math.atan2(way.y, way.horizontalDistance())));
                boolean upright = m.model().equals("sword") || m.model().equals("hammer");
                pose.mulPose(upright ? Axis.XP.rotationDegrees(age * 40) : Axis.ZP.rotationDegrees(age * 24));
                model(m.model(), pose, buffers, m.model().equals("fireball") ? 0.9f : 0.75f, 1, upright);
                pose.popPose();
            }
            case HOLD -> {
                Entity on = level.getEntity(m.entity());
                if (on == null) return;
                int place = 0, of = 0;
                for (Effect o : EFFECTS) {
                    if (o.m.kind() != Fx.Kind.HOLD || o.m.entity() != m.entity() || Bonds.sign(Hold.values()[o.m.count()]) < 0) continue;
                    if (o == e) place = of;
                    of++;
                }
                Bonds.draw(c, on, Hold.values()[m.count()], m.look(), age, Math.max(0, e.until - age), Math.min(60, m.ticks() * 0.35f), place, of);
            }
            case ZONE -> standing(e, pose, buffers, Math.min(1, age / 8) * Math.min(1, (m.ticks() - age) / 8), age);
            case RISE -> standing(e, pose, buffers, Math.min(1, age / 5) * Math.min(1, (m.ticks() - age) / 8), age);
            case ORBIT -> orbit(e, c, buffers, age);
            case FALL -> {
                for (int i = 0; i < e.spots.size(); i++) {
                    if (age > landing(e, i) || age < landing(e, i) - 12) continue;
                    Vec3 at = falling(e, i, age);
                    if (m.model().equals("hail")) {
                        ice(c, at, m.look(), new Quaternionf().rotationXYZ(age * 0.3f + i, i * 1.2f, age * 0.2f), 0.34f, 0.34f);
                        continue;
                    }
                    pose.pushPose();
                    pose.translate(at.x, at.y, at.z);
                    pose.mulPose(Axis.YP.rotationDegrees(age * 13 + i * 70));
                    pose.mulPose(Axis.XP.rotationDegrees(age * 17));
                    model(m.model(), pose, buffers, 2.4f, 1, false);
                    pose.popPose();
                }
            }
            default -> {}
        }
    }

    private static void ice(Canvas c, Vec3 at, Look look, Quaternionf turn, float wide, float high) {
        c.box(look, Canvas.ice(1), Canvas.BRIGHT, at, turn, wide, high, wide);
        c.box(look, Canvas.ice(2), Canvas.BRIGHT, at, turn, wide * 0.7f, high * 1.25f, wide * 0.7f);
    }

    /** Raw magic: a small boiling cloud with sparks that whirl around it. */
    private static void orb(Canvas c, Vec3 at, Look look, double size, float age, long seed) {
        c.billboard(Canvas.sheet(look), Canvas.orb((int) (age * 0.8f)), -1, Canvas.BRIGHT, at, size * (1 + 0.1 * Math.sin(age * 0.7 + seed)), 0);
        for (int i = 0; i < 3; i++) {
            double a = age * (0.4 + i * 0.1) + i * 2.1 + seed, b = age * 0.23 + i * 2.1;
            Vec3 off = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)).scale(size * 1.3);
            c.billboard(Canvas.sheet(look), new Canvas.Shape((i * 4 + (int) seed) & 7, 0).cell(1), -1, Canvas.BRIGHT, at.add(off), size * 0.35, a * 0.5);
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

    private static void orbit(Effect e, Canvas c, MultiBufferSource buffers, float age) {
        FxS2CPacket m = e.m;
        PoseStack pose = c.pose;
        Entity around = level.getEntity(m.entity());
        if (around == null) return;
        Vec3 middle = around.getPosition(c.part).add(0, around.getBbHeight() * 0.55, 0);
        boolean lone = m.count() == 1;
        // What circles the viewer stays low and small, so that it doesn't stand in the way
        Minecraft mc = Minecraft.getInstance();
        boolean own = !lone && around == mc.player && mc.options.getCameraType().isFirstPerson();
        if (own && !Mine.CIRCLING_ME.get()) return;
        if (own) middle = middle.subtract(0, 0.75, 0);
        float grow = Math.min(1, age / 6) * Math.min(1, (m.ticks() - age) / 6);
        for (int i = 0; i < m.count(); i++) {
            float a = age * (lone ? 0.05f : 0.09f) + i * Mth.TWO_PI / m.count();
            Vec3 at = middle.add(Mth.cos(a) * m.size(), (lone ? 0.7 : 0) + 0.15 * Mth.sin(age * 0.12f + i * 2), Mth.sin(a) * m.size());
            if (at.distanceToSqr(c.eye) < 0.35) continue;
            if (m.model().isEmpty()) {
                orb(c, at, m.look(), 0.2 * grow, age, e.seed + i);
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
