package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.systems.ContentLoader;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** One piece of the server's addon files, so that players see the same classes and spells without having the files. */
public record ContentS2CPacket(int part, int parts, byte[] bytes) {
    private static final int PIECE = 500_000;
    private static final int LIMIT = 64_000_000;
    private static final Gson GSON = new Gson();

    /** Pieces that arrived so far. Only touched on the client's main thread. */
    private static ByteArrayOutputStream arrived = new ByteArrayOutputStream();

    public static void encode(ContentS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.part);
        buf.writeVarInt(msg.parts);
        buf.writeByteArray(msg.bytes);
    }

    public static ContentS2CPacket decode(FriendlyByteBuf buf) {
        return new ContentS2CPacket(buf.readVarInt(), buf.readVarInt(), buf.readByteArray(PIECE));
    }

    /** Sends the files, also when there are none: the player may come from another server. */
    public static void send(ServerPlayer player, Map<String, Map<String, String>> files) {
        if (player.connection.connection.isMemoryConnection()) return; // the same game, which has read them already
        byte[] all = pack(files);
        int parts = Math.max(1, (all.length + PIECE - 1) / PIECE);
        for (int i = 0; i < parts; i++) {
            byte[] piece = Arrays.copyOfRange(all, i * PIECE, Math.min(all.length, (i + 1) * PIECE));
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ContentS2CPacket(i, parts, piece));
        }
    }

    static byte[] pack(Map<String, Map<String, String>> files) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(out)) {
            zip.write(GSON.toJson(files).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    static Map<String, Map<String, String>> unpack(byte[] bytes) throws IOException {
        try (GZIPInputStream zip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            byte[] text = zip.readNBytes(LIMIT);
            return GSON.fromJson(new String(text, StandardCharsets.UTF_8), new TypeToken<Map<String, Map<String, String>>>() {}.getType());
        }
    }

    public static void handle(ContentS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> receive(msg)));
        ctx.get().setPacketHandled(true);
    }

    private static void receive(ContentS2CPacket msg) {
        if (msg.part == 0) arrived = new ByteArrayOutputStream();
        if (arrived.size() + msg.bytes.length > LIMIT) return;
        arrived.writeBytes(msg.bytes);
        if (msg.part != msg.parts - 1) return;
        try {
            ContentLoader.loadAll(unpack(arrived.toByteArray()));
        } catch (IOException | RuntimeException e) {
            TtrpgMod.LOGGER.error("Could not read the server's addon files", e);
        }
        arrived = new ByteArrayOutputStream();
    }
}
