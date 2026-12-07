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

    /** True when this exact rune or a higher level of its family is owned (prevents downgrade purchases). */
    public boolean ownsEqualOrHigherTier(final ResourceLocation id) {
        if (id == null || isOwned(id)) {
            return id != null;
        }
        int targetLevel = com.hardysaint.skylla.rune.RuneCatalog.levelOf(id);
        if (targetLevel <= 0) {
            return false;
        }
        ResourceLocation family = com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(id);
        for (ResourceLocation owned : ownedRunes) {
            if (family.equals(com.hardysaint.skylla.rune.RuneCatalog.familyKeyOf(owned))
                    && com.hardysaint.skylla.rune.RuneCatalog.levelOf(owned) >= targetLevel) {
                return true;
            }
        }
        return false;
    }

    public boolean isExplicitlyActive(final ResourceLocation id) {
        return activeRunes.contains(id);
    }

    public boolean isEffectivelyActive(final ResourceLocation id, final boolean requireActivation) {
        return isOwned(id) && (!requireActivation || isExplicitlyActive(id));
    }
}
