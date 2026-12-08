package com.hardysaint.skylla.rune;

import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Objects;

/**
 * A five-level rune lineage (I–V) sharing one mechanic, category, icon glyph, and activation slot.
 * Each level is registered as its own unique rune with ascending rarity and power.
 */
public record RuneFamily(
        ResourceLocation id,
        RuneCategory category,
        RuneMechanic mechanic,
        int accentColor,
        long baseStorePrice,
        int branchIndex,
        List<RuneLevelSpec> levels
) {
    /** Reference price growth per level I..VII (V–VII are keystones: world, chests, or ascension). */
    private static final long[] PRICE_MULTIPLIERS_PERMILLE =
            {1000L, 2200L, 4500L, 9000L, 25000L, 75000L, 200000L};

    public RuneFamily {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(mechanic, "mechanic");
        accentColor &= 0xFFFFFF;
        if (baseStorePrice < 0L) {
            throw new IllegalArgumentException("baseStorePrice must be >= 0 for " + id);
        }
        levels = List.copyOf(levels);
        if (levels.size() != RuneLevelSpec.MAX_LEVEL) {
            throw new IllegalArgumentException(
                    "Family " + id + " must define exactly " + RuneLevelSpec.MAX_LEVEL + " levels");
        }
        for (int i = 0; i < levels.size(); i++) {
            if (levels.get(i).level() != i + 1) {
                throw new IllegalArgumentException("Family " + id + " level " + (i + 1) + " out of order");
            }
        }
    }

    public RuneLevelSpec spec(final int level) {
        return levels.get(Math.max(1, Math.min(RuneLevelSpec.MAX_LEVEL, level)) - 1);
    }

    /** Levels I–IV are purchasable in the Rune Store; V–VII are earned in the world or via Ascension. */
    public boolean storePurchasableByDefault(final int level) {
        return level >= RuneLevelSpec.MIN_LEVEL && level <= RuneLevelSpec.STORE_MAX_LEVEL;
    }

    public long defaultStorePrice(final int level) {
        if (level <= 1) {
            return baseStorePrice;
        }
        long mul = PRICE_MULTIPLIERS_PERMILLE[Math.max(1, Math.min(level, RuneLevelSpec.MAX_LEVEL)) - 1];
        // Round to the nearest 25 coins for clean store prices; saturate instead of overflowing.
        if (baseStorePrice > Long.MAX_VALUE / mul) {
            return Long.MAX_VALUE;
        }
        long raw = (baseStorePrice * mul) / 1000L;
        if (raw > Long.MAX_VALUE - 24L) {
            return Long.MAX_VALUE;
        }
        long rounded = ((raw + 12L) / 25L) * 25L;
        return Math.max(baseStorePrice, rounded);
    }

    public String familyNameKey() {
        return "rune_family." + id.getNamespace() + "." + id.getPath();
    }

    public String triggerMessageKey() {
        return "message.skylla.proc." + id.getPath();
    }
}
