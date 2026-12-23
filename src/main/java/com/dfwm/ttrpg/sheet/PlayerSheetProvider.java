package com.dfwm.ttrpg.sheet;

import com.dfwm.ttrpg.TtrpgMod;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PlayerSheetProvider implements ICapabilitySerializable<CompoundTag> {
    public static final ResourceLocation ID = new ResourceLocation(TtrpgMod.MOD_ID, "character_sheet");

    private final CharacterSheet sheet = new CharacterSheet();
    private LazyOptional<CharacterSheet> optional = LazyOptional.of(() -> sheet);

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == PlayerSheetCapability.INSTANCE) {
            return optional.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        return sheet.saveNbt();
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        sheet.loadNbt(nbt);
    }

    /** Minecraft does this at every death and portal, and then goes on with the same player: the next one who asks needs a fresh link. */
    public void invalidate() {
        optional.invalidate();
        optional = LazyOptional.of(() -> sheet);
    }
}
