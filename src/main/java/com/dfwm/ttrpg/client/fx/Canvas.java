package com.dfwm.ttrpg.client.fx;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.fx.Look;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the magic of one frame is painted on. All pictures come from fx_art.py, have hard edges and hide what is behind them. */
final class Canvas {
    private static final List<ResourceLocation> FILES = new ArrayList<>();
    static final int BRIGHT = LightTexture.FULL_BRIGHT;
    static final RenderType SMOKE = file("smoke"), SCORCH = file("scorch"), SIGIL = file("sigil"), SIGIL_SMALL = file("sigil_small");
    private static final RenderType[] CLOUDS = new RenderType[Look.values().length], FOGS = new RenderType[CLOUDS.length], SHEETS = new RenderType[CLOUDS.length], BANDS = new RenderType[CLOUDS.length];
    private static final Map<RenderType, BufferBuilder> OWN = new LinkedHashMap<>();
    private static final MultiBufferSource.BufferSource BUFFERS;

    static {
        for (RenderType t : List.of(SMOKE, SCORCH, SIGIL, SIGIL_SMALL)) OWN.put(t, new BufferBuilder(2048));
        for (Look look : Look.values()) {
            int i = look.ordinal();
            OWN.put(CLOUDS[i] = file("cloud_" + look.id()), new BufferBuilder(256));
            OWN.put(FOGS[i] = file("fog_" + look.id()), new BufferBuilder(256));
            OWN.put(BANDS[i] = file("band_" + look.id()), new BufferBuilder(256));
            OWN.put(SHEETS[i] = file("fx_" + look.id()), new BufferBuilder(256));
        }
        BUFFERS = MultiBufferSource.immediateWithBuffers(OWN, new BufferBuilder(256));
    }

    /** Part of a picture, from 0 to 1. */
    record Cell(float u0, float v0, float u1, float v1) {
        static Cell of(int x, int y, int wide, int high) {
            return new Cell(x / 128f, y / 256f, (x + wide) / 128f, (y + high) / 256f);
        }

        /** The piece from a to b, along its length. */
        Cell slice(double a, double b) {
            return new Cell((float) (u0 + (u1 - u0) * a), v0, (float) (u0 + (u1 - u0) * b), v1);
        }

        Cell flipped() {
            return new Cell(u0, v1, u1, v0);
        }
    }

    /** A small shape on the sheet of each kind of magic. @param group 0 motes, 1 signs, 2 runes */
    record Shape(int column, int group) {
        /** @param cooled 0 hot to 3 cold */
        Cell cell(int cooled) {
            return Cell.of(column * 8, group * 32 + cooled * 8, 8, 8);
        }
    }

    static Cell ice(int i) {
        return Cell.of((i & 3) * 16, 96, 16, 16);
    }

    static Cell rock(int i) {
        return Cell.of(64 + (i & 3) * 16, 96, 16, 16);
    }

    static Cell orb(int frame) {
        return Cell.of((frame & 7) * 16, 112, 16, 16);
    }

    static Cell ray(int frame) {
        return Cell.of(0, 128 + frame * 8, 32, 8);
    }

    static Cell arc(int frame) {
        return Cell.of(32, 128 + frame * 8, 32, 8);
    }

    static Cell wave(int frame) {
        return Cell.of(64, 128 + frame * 8, 64, 8);
    }

    static Cell star(int which, int frame) {
        return Cell.of(frame * 32, 192 + which * 32, 32, 32);
    }

    final Vec3 eye;
    final float part;
    final PoseStack pose;
    private final Matrix4f place;
    private final Vec3 left, up;

    Canvas(PoseStack pose, Camera camera, float part) {
        this.pose = pose;
        this.place = pose.last().pose();
        this.part = part;
        this.eye = camera.getPosition();
        this.left = new Vec3(camera.getLeftVector());
        this.up = new Vec3(camera.getUpVector());
    }

    static RenderType cloud(Look look) {
        return CLOUDS[look.ordinal()];
    }

    static RenderType fog(Look look) {
        return FOGS[look.ordinal()];
    }

    static RenderType sheet(Look look) {
        return SHEETS[look.ordinal()];
    }

    static RenderType band(Look look) {
        return BANDS[look.ordinal()];
    }

    /** @param worn 0 whole to 3 nearly gone */
    static Cell bandCell(int worn) {
        return new Cell(0, worn / 4f, 1, (worn + 1) / 4f);
    }

    private static RenderType file(String name) {
        ResourceLocation at = new ResourceLocation(TtrpgMod.MOD_ID, "textures/fx/" + name + ".png");
        FILES.add(at);
        return RenderType.entityCutoutNoCull(at);
    }

    /** Loads all pictures, so that the first spell of the day doesn't make the game stumble. */
    static void prepare() {
        for (ResourceLocation at : FILES) Minecraft.getInstance().getTextureManager().getTexture(at);
    }

    void finish() {
        BUFFERS.endBatch();
    }

    static int mix(int a, int b, double part) {
        double p = Math.max(0, Math.min(1, part));
        int out = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) out |= (int) ((a >> s & 255) * (1 - p) + (b >> s & 255) * p) << s;
        return out;
    }

    void quad(RenderType type, Cell c, int color, int light, Vec3 a, Vec3 b, Vec3 d, Vec3 e) {
        VertexConsumer out = BUFFERS.getBuffer(type);
        corner(out, a, c.u0, c.v0, color, light);
        corner(out, b, c.u1, c.v0, color, light);
        corner(out, d, c.u1, c.v1, color, light);
        corner(out, e, c.u0, c.v1, color, light);
    }

    private void corner(VertexConsumer out, Vec3 at, float u, float v, int color, int light) {
        out.vertex(place, (float) at.x, (float) at.y, (float) at.z).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 1, 0).endVertex();
    }

    /** A square that faces the viewer. */
    void billboard(RenderType type, Cell c, int color, int light, Vec3 at, double half, double roll) {
        Vec3 l = left, u = up;
        if (roll != 0) {
            double cos = Math.cos(roll), sin = Math.sin(roll);
            l = left.scale(cos).add(up.scale(sin));
            u = up.scale(cos).subtract(left.scale(sin));
        }
        l = l.scale(half);
        u = u.scale(half);
        quad(type, c, color, light, at.add(l).add(u), at.subtract(l).add(u), at.subtract(l).subtract(u), at.add(l).subtract(u));
    }

    /** A square that lies on the ground. */
    void flat(RenderType type, Cell c, int color, int light, Vec3 at, double half, double turn) {
        Vec3 x = new Vec3(Math.cos(turn) * half, 0, Math.sin(turn) * half);
        Vec3 z = new Vec3(-Math.sin(turn) * half, 0, Math.cos(turn) * half);
        quad(type, c, color, light, at.subtract(x).subtract(z), at.add(x).subtract(z), at.add(x).add(z), at.subtract(x).add(z));
    }

    /** A piece of a line that always shows its broad side. */
    void strip(RenderType type, Cell c, Vec3 from, Vec3 to, double half0, double half1) {
        Vec3 side = to.subtract(from).cross(from.subtract(eye)).normalize();
        quad(type, c, -1, BRIGHT, from.add(side.scale(half0)), to.add(side.scale(half1)), to.subtract(side.scale(half1)), from.subtract(side.scale(half0)));
    }

    /** Things right before the eyes stay slim, or a ray from the viewer's own hand would look like a plank. */
    double slim(Vec3 at) {
        return Math.max(0.12, Math.min(1, (at.distanceTo(eye) - 0.3) / 6));
    }

    /** Which way a point lies from another as the viewer sees it. */
    Vec3 seen(double across, double upward) {
        return left.scale(across).add(up.scale(upward));
    }

    private static final float[][] FACES = {
            // x, y, z of the four corners, then how bright the side is
            {-1, 1, -1, 1, 1, -1, 1, 1, 1, -1, 1, 1, 1}, {-1, -1, 1, 1, -1, 1, 1, -1, -1, -1, -1, -1, 0.55f},
            {-1, 1, 1, 1, 1, 1, 1, -1, 1, -1, -1, 1, 0.85f}, {1, 1, -1, -1, 1, -1, -1, -1, -1, 1, -1, -1, 0.85f},
            {1, 1, 1, 1, 1, -1, 1, -1, -1, 1, -1, 1, 0.7f}, {-1, 1, -1, -1, 1, 1, -1, -1, 1, -1, -1, -1, 0.7f}};

    /** A block, turned any way. Its shadows have the colour of the magic, not grey. @param half half its width, height and depth */
    void box(Look look, Cell c, int light, Vec3 at, Quaternionf turn, float wide, float high, float deep) {
        for (float[] f : FACES) {
            Vec3[] p = new Vec3[4];
            for (int i = 0; i < 4; i++) p[i] = at.add(new Vec3(new Vector3f(f[i * 3] * wide, f[i * 3 + 1] * high, f[i * 3 + 2] * deep).rotate(turn)));
            // As many dots as fit, so that small and large blocks have dots of the same size
            float u = (float) Math.min(1, p[0].distanceTo(p[1]) * 0.8), v = (float) Math.min(1, p[1].distanceTo(p[2]) * 0.8);
            Cell part = new Cell(c.u0, c.v0, c.u0 + (c.u1 - c.u0) * u, c.v0 + (c.v1 - c.v0) * v);
            quad(sheet(look), part, mix(look.tone(1), 0xFFFFFF, f[12] * 1.6 - 0.6), light, p[0], p[1], p[2], p[3]);
        }
    }
}
