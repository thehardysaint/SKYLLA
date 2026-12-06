package com.hardysaint.skylla.loot;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable datapack rule injecting a bound Sealed Rune into matching loot tables.
 * Loaded from {@code data/<namespace>/skylla/loot/<rule>.json}.
 */
public record RuneLootRule(
        ResourceLocation id,
        boolean enabled,
        Set<ResourceLocation> lootTables,
        @Nullable String lootTablePrefix,
        double chanceFraction,
        int minCount,
        int maxCount,
        Map<ResourceLocation, Integer> runeWeights
) {
    public RuneLootRule {
        Objects.requireNonNull(id, "id");
        lootTables = Set.copyOf(lootTables);
        if (lootTables.isEmpty() && (lootTablePrefix == null || lootTablePrefix.isBlank())) {
            throw new IllegalArgumentException("Loot rule " + id + " requires loot_tables or loot_table_prefix");
        }
        if (Double.isNaN(chanceFraction) || chanceFraction < 0.0D || chanceFraction > 1.0D) {
            throw new IllegalArgumentException("chanceFraction must be within [0, 1] for " + id);
        }
        if (minCount < 1 || maxCount < minCount || maxCount > 16) {
            throw new IllegalArgumentException("Tome count range must satisfy 1 <= min <= max <= 16 for " + id);
        }
        Map<ResourceLocation, Integer> sorted = new LinkedHashMap<>();
        runeWeights.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)))
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("Loot rule " + id + " must have at least one positive rune weight");
        }
        runeWeights = Collections.unmodifiableMap(sorted);
    }

    public boolean matchesTable(final ResourceLocation tableId) {
        if (!enabled || tableId == null) {
            return false;
        }
        if (lootTables.contains(tableId)) {
            return true;
        }
        return lootTablePrefix != null && !lootTablePrefix.isBlank()
                && tableId.toString().startsWith(lootTablePrefix);
    }

    public long totalRuneWeight() {
        long sum = 0L;
        for (int weight : runeWeights.values()) {
            sum += weight;
        }
        return sum;
    }
}
