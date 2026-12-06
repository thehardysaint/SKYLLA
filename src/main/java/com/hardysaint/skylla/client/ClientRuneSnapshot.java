package com.hardysaint.skylla.client;

import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Set;

/**
 * Immutable client-side view of the local player's synced SKYLLA profile. Never authoritative.
 */
public record ClientRuneSnapshot(
        long revision,
        long runicCoins,
        long totalCoinsEarned,
        long totalCoinsSpent,
        Set<ResourceLocation> discoveredRunes,
        Set<ResourceLocation> ownedRunes,
        Set<ResourceLocation> activeRunes,
        Map<ResourceLocation, Long> discoveryProgress
) {
    public static ClientRuneSnapshot empty() {
        return new ClientRuneSnapshot(-1L, 0L, 0L, 0L, Set.of(), Set.of(), Set.of(), Map.of());
    }

    public boolean isDiscovered(final ResourceLocation id) {
        return discoveredRunes.contains(id);
    }

    public boolean isOwned(final ResourceLocation id) {
        return ownedRunes.contains(id);
    }

    public boolean isExplicitlyActive(final ResourceLocation id) {
        return activeRunes.contains(id);
    }

    public boolean isEffectivelyActive(final ResourceLocation id, final boolean requireActivation) {
        return isOwned(id) && (!requireActivation || isExplicitlyActive(id));
    }
}
