package com.dfwm.ttrpg.sheet;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;

import java.util.Optional;

public final class PlayerSheetCapability {
    public static final Capability<CharacterSheet> INSTANCE = CapabilityManager.get(new CapabilityToken<>() {});

    private PlayerSheetCapability() {}

    public static Optional<CharacterSheet> get(Player player) {
        if (player == null) return Optional.empty();
        return player.getCapability(INSTANCE).resolve();
    }
}
