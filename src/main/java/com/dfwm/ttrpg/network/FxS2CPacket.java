package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.client.fx.FxManager;
import com.dfwm.ttrpg.fx.Fx;
import com.dfwm.ttrpg.fx.Look;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * One effect to draw. Looks only: nothing in the game depends on it.
 *
 * @param model  a model in models/fx, or empty
 * @param entity the creature it follows, or -1
 * @param id     lets a later STOP end it early
 */
public record FxS2CPacket(Fx.Kind kind, Look look, String model, Vec3 from, Vec3 to, int entity, float size, int ticks, int count, int id) {
    public static void encode(FxS2CPacket m, FriendlyByteBuf buf) {
        buf.writeEnum(m.kind);
        buf.writeEnum(m.look);
        buf.writeUtf(m.model, 32);
        write(buf, m.from);
        write(buf, m.to);
        buf.writeVarInt(m.entity + 1);
        buf.writeFloat(m.size);
        buf.writeVarInt(m.ticks);
        buf.writeVarInt(m.count);
        buf.writeVarInt(m.id);
    }

    public static FxS2CPacket decode(FriendlyByteBuf buf) {
        return new FxS2CPacket(buf.readEnum(Fx.Kind.class), buf.readEnum(Look.class), buf.readUtf(32), read(buf), read(buf),
                buf.readVarInt() - 1, buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    private static void write(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 read(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public static void handle(FxS2CPacket m, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> FxManager.add(m)));
        ctx.get().setPacketHandled(true);
    }
}
