package com.dfwm.ttrpg.systems;

import com.dfwm.ttrpg.TtrpgMod;
import com.dfwm.ttrpg.config.Recovers;
import com.dfwm.ttrpg.config.TtrpgConfig;
import com.dfwm.ttrpg.item.Handbook;
import com.dfwm.ttrpg.network.ModNetwork;
import com.dfwm.ttrpg.sheet.CharacterSheet;
import com.dfwm.ttrpg.sheet.PlayerSheetCapability;
import com.dfwm.ttrpg.sheet.PlayerSheetProvider;
import com.dfwm.ttrpg.spell.Materials;
import com.dfwm.ttrpg.spell.SpellDef;
import com.dfwm.ttrpg.spell.SpellRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

/** Where Minecraft tells us that a player joins, leaves, changes worlds or wakes up, and what happens to each once a second. */
@Mod.EventBusSubscriber(modid = TtrpgMod.MOD_ID)
public final class PlayerEvents {
    private PlayerEvents() {}

    @SubscribeEvent
    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(CharacterSheet.class);
    }

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            PlayerSheetProvider provider = new PlayerSheetProvider();
            event.addCapability(PlayerSheetProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        PlayerSheetCapability.get(event.getOriginal()).ifPresent(oldSheet ->
                PlayerSheetCapability.get(event.getEntity()).ifPresent(newSheet -> {
                    newSheet.copyFrom(oldSheet);
                    newSheet.clearDownedState();
                    if (event.isWasDeath()) newSheet.forgetBuffs();
                }));
        event.getOriginal().invalidateCaps();
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            Handbook.welcome(sp);
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (sheet.isCreated()) {
                    sheet.endBuffsFrom(caster -> {
                        ServerPlayer other = sp.server.getPlayerList().getPlayer(caster);
                        return other == null || PlayerSheetCapability.get(other).filter(s -> !s.getConcentratingSpellId().isEmpty()).isEmpty();
                    });
                    PlayerAttributeSync.applyAll(sp, sheet);
                    Materials.giveFocus(sp, sheet);
                } else if (!sheet.missingContent().isEmpty()) {
                    ContentLoader.tellMissing(sp, sheet);
                } else {
                    sp.sendSystemMessage(Component.literal("Open your inventory and press the d20 button to create your character."));
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerShapes.forget(sp);
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (sheet.isCreated()) {
                    Concentration.end(sp, sheet); // also after leaving the End, which makes a new player too
                    PlayerAttributeSync.applyAll(sp, sheet);
                    if (!event.isEndConquered()) sp.setHealth(sp.getMaxHealth());
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
        }
    }

    /** Spells of these kinds belong to a place. What circles or follows the caster comes along. */
    private static final Set<SpellDef.Shape> STAYS_BEHIND = Set.of(SpellDef.Shape.ZONE, SpellDef.Shape.BURST, SpellDef.Shape.NOVA);

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (sheet.isCreated()) {
                    PlayerAttributeSync.applyAll(sp, sheet);
                    SpellDef spell = SpellRegistry.get(sheet.getConcentratingSpellId());
                    if (spell != null && STAYS_BEHIND.contains(spell.shape())) Concentration.lose(sp, sheet);
                }
                ModNetwork.syncToPlayer(sp, sheet);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerWakeUp(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        RestEngine.leaveBed(sp);
        if (!event.wakeImmediately() && !event.updateLevel()) { // the night has passed
            PlayerSheetCapability.get(sp).ifPresent(sheet -> {
                if (!sheet.isCreated() || !TtrpgConfig.hasLongRests()) return;
                RestEngine.finishLongRest(sp, sheet, Recovers::onLongRest);
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        RestEngine.cancel(sp);
        RestEngine.leaveBed(sp);
        PlayerSheetCapability.get(sp).ifPresent(sheet -> Concentration.end(sp, sheet));
        Buffs.forget(sp);
        Defenses.forget(sp);
        Downed.forget(sp);
        Fights.forget(sp);
        Weariness.forget(sp);
        PlayerShapes.forget(sp);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer sp) || !sp.isAlive()) return;
        long now = sp.level().getGameTime();
        if (now % 20L != 0L) return;

        PlayerSheetCapability.get(sp).filter(CharacterSheet::isCreated).ifPresent(sheet -> {
            if (!sheet.getConcentratingSpellId().isEmpty() && !CharacterSheet.isTimerActive(sheet.getConcentrationExpiryTick(), now, 144_000)) {
                Concentration.end(sp, sheet);
                ModNetwork.syncToPlayer(sp, sheet);
            }
            if (sheet.isDowned() && !TtrpgConfig.ENABLE_DEATH_SAVES.get()) Downed.getUp(sp, sheet, 1, "You are back on your feet."); // switched off meanwhile
            if (sheet.isDowned() && sp.getHealth() > 2) Downed.getUp(sp, sheet, 0, "Healed while downed. Back in the fight!"); // by a mod that sets health directly
            if (sheet.hasBuff("rage", now) && ArmorClass.worn(sp) == ArmorClass.Weight.HEAVY) {
                sheet.endBuff("rage");
                sp.displayClientMessage(Component.literal("Your rage ends: the armor is too heavy."), true);
            }
            if (RestEngine.inCombat(sp)) Fights.goOn(sp);
            Passives.tick(sp, sheet, now);
            Buffs.apply(sp, sheet); // also drops timed bonuses that ran out
            RestEngine.tick(sp, sheet);
            Weariness.tick(sp, sheet);
            if (sheet.isDowned()) Downed.tick(sp, sheet, now);
        });
    }
}
