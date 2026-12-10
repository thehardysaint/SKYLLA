package com.hardysaint.skylla.data;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class PlayerProfileProvider implements ICapabilitySerializable<CompoundTag> {
    private final PlayerRuneProfile profile = new PlayerRuneProfile();
    private final LazyOptional<PlayerRuneProfile> optional = LazyOptional.of(() -> profile);

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(
            final @NotNull Capability<T> cap,
            final @Nullable Direction side) {
        return PlayerProfileCapability.PLAYER_PROFILE.orEmpty(cap, optional);
    }

    @Override
    public CompoundTag serializeNBT() {
        return profile.saveNBT();
    }

    @Override
    public void deserializeNBT(final CompoundTag nbt) {
        profile.loadNBT(nbt);
    }
}
