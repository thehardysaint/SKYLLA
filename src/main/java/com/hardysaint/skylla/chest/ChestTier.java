package com.hardysaint.skylla.chest;

import com.hardysaint.skylla.compat.PlatformCompat;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable, datapack-defined Rune Chest tier.
 *
 * <p>One server-side roll selects either an eligible rune (weighted by {@code runeWeights}) or a
 * cashback band of 0%, 20%, or 50% of {@code price} (weighted by the three cashback weights).
 * If a rolled rune is already owned, the player instead receives {@code duplicateCashbackPercent}
 * of the chest price back.</p>
 */
public record ChestTier(
        ResourceLocation id,
        long price,
        boolean enabled,
        int accentColor,
        Map<ResourceLocation, Integer> runeWeights,
        int cashback0Weight,
        int cashback20Weight,
        int cashback50Weight,
        int duplicateCashbackPercent
) {
    public static final int MAX_WEIGHT = 1_000_000;

    public ChestTier {
        Objects.requireNonNull(id, "id");
        if (price < 0L) {
            throw new IllegalArgumentException("Chest price must be >= 0 for " + id);
        }
        accentColor &= 0xFFFFFF;
        // Deterministic weighted-roll order across JVM restarts (Map.copyOf varies with hash salt).
        Map<ResourceLocation, Integer> sortedWeights = new LinkedHashMap<>();
        runeWeights.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)))
                .forEach(e -> sortedWeights.put(e.getKey(), e.getValue()));
        runeWeights = Collections.unmodifiableMap(sortedWeights);
        if (cashback0Weight < 0 || cashback20Weight < 0 || cashback50Weight < 0) {
            throw new IllegalArgumentException("Cashback weights must be >= 0 for " + id);
        }
        if (duplicateCashbackPercent < 0 || duplicateCashbackPercent > 100) {
            throw new IllegalArgumentException("duplicateCashbackPercent must be in [0, 100] for " + id);
        }
    }

    public long totalRuneWeight() {
        long sum = 0L;
        for (int weight : runeWeights.values()) {
            sum += Math.max(0, weight);
        }
        return sum;
    }

    public long totalWeight() {
        return totalRuneWeight() + cashback0Weight + cashback20Weight + cashback50Weight;
    }

    public ResourceLocation icon() {
        return PlatformCompat.id(id.getNamespace(), "textures/gui/chests/" + id.getPath() + ".png");
    }

    public String translationKey() {
        return "chest." + id.getNamespace() + "." + id.getPath();
    }

    public String descriptionKey() {
        return translationKey() + ".desc";
    }
}
