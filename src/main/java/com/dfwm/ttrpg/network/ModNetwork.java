package com.dfwm.ttrpg.network;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class ModNetwork {
    private static final String PROTOCOL_VERSION = "14";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TtrpgMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private ModNetwork() {}

    /** The longest a name may be: addons have long ones. */
    static final int NAME = 256;

    /** Who sent this, or null when they can't act: the dead and spectators play no part. */
    static ServerPlayer actor(NetworkEvent.Context ctx) {
        ServerPlayer p = ctx.getSender();
        return p == null || !p.isAlive() || p.isSpectator() ? null : p;
    }

    public static void register() {
        int id = 0;
        // Append-only: never reuse or reorder these IDs
        CHANNEL.registerMessage(id++, SyncSheetS2CPacket.class, SyncSheetS2CPacket::encode, SyncSheetS2CPacket::decode, SyncSheetS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, RetiredPacket.class, RetiredPacket::encode, RetiredPacket::decode, RetiredPacket::handle); // was DiceFeedS2C
        CHANNEL.registerMessage(id++, CreateCharacterC2SPacket.class, CreateCharacterC2SPacket::encode, CreateCharacterC2SPacket::decode, CreateCharacterC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, RetiredPacket.class, RetiredPacket::encode, RetiredPacket::decode, RetiredPacket::handle); // was SpendAsiC2S
        CHANNEL.registerMessage(id++, CastSpellC2SPacket.class, CastSpellC2SPacket::encode, CastSpellC2SPacket::decode, CastSpellC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, RetiredPacket.class, RetiredPacket::encode, RetiredPacket::decode, RetiredPacket::handle); // was SelectSpellC2S
        CHANNEL.registerMessage(id++, RetiredPacket.class, RetiredPacket::encode, RetiredPacket::decode, RetiredPacket::handle); // was TogglePrepareSpellC2S
        CHANNEL.registerMessage(id++, ClassActionC2SPacket.class, ClassActionC2SPacket::encode, ClassActionC2SPacket::decode, ClassActionC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, SetPicksC2SPacket.class, SetPicksC2SPacket::encode, SetPicksC2SPacket::decode, SetPicksC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, LevelUpC2SPacket.class, LevelUpC2SPacket::encode, LevelUpC2SPacket::decode, LevelUpC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, UsePowerC2SPacket.class, UsePowerC2SPacket::encode, UsePowerC2SPacket::decode, UsePowerC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, FxS2CPacket.class, FxS2CPacket::encode, FxS2CPacket::decode, FxS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ShapeS2CPacket.class, ShapeS2CPacket::encode, ShapeS2CPacket::decode, ShapeS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ContentS2CPacket.class, ContentS2CPacket::encode, ContentS2CPacket::decode, ContentS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, DiceS2CPacket.class, DiceS2CPacket::encode, DiceS2CPacket::decode, DiceS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ScribeC2SPacket.class, ScribeC2SPacket::encode, ScribeC2SPacket::decode, ScribeC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ChangeRulesC2SPacket.class, ChangeRulesC2SPacket::encode, ChangeRulesC2SPacket::decode, ChangeRulesC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, RulesS2CPacket.class, RulesS2CPacket::encode, RulesS2CPacket::decode, RulesS2CPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, MagicLookC2SPacket.class, MagicLookC2SPacket::encode, MagicLookC2SPacket::decode, MagicLookC2SPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void syncToPlayer(ServerPlayer player, CharacterSheet sheet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncSheetS2CPacket(sheet.saveNbt()));
    }

    /** Tells the player what they rolled and what came of it. Their own settings decide how it is shown. */
    public static void sendDiceFeed(ServerPlayer player, CharacterSheet sheet, String message) {
        sendDiceFeed(player, sheet, message, false);
    }

    /** @param important also said when the player switched off everything about dice */
    public static void sendDiceFeed(ServerPlayer player, CharacterSheet sheet, String message, boolean important) {
        var dice = sheet.dice().close();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new DiceS2CPacket(message.substring(0, Math.min(300, message.length())), dice.subList(0, Math.min(DiceS2CPacket.MOST, dice.size())), important));
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }
}
