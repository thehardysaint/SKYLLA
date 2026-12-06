package com.hardysaint.skylla.loot;

import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.item.SealedRuneItem;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.RuneMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Deterministic, datapack-driven Sealed Rune loot resolution. Uses the {@link net.minecraft.world.level.storage.loot.LootContext}
 * {@link RandomSource} so generated structure chests roll identically for the same world seed and position.
 */
public final class RuneLootService {
    private static volatile List<RuneLootRule> orderedRules = List.of();

    private RuneLootService() {
    }

    static void replaceRules(final Collection<RuneLootRule> newRules) {
        Map<ResourceLocation, RuneLootRule> unique = new LinkedHashMap<>();
        for (RuneLootRule rule : newRules) {
            unique.put(rule.id(), rule);
        }
        orderedRules = unique.values().stream()
                .sorted(Comparator.comparing((RuneLootRule r) -> r.id().toString()))
                .toList();
    }

    public static void installRulesForTesting(final Collection<RuneLootRule> newRules) {
        replaceRules(newRules);
    }

    public static List<RuneLootRule> rules() {
        return orderedRules;
    }

    public static double effectiveChanceFraction(final RuneLootRule rule, final double multiplier) {
        if (Double.isNaN(multiplier) || multiplier <= 0.0D) {
            return 0.0D;
        }
        return Math.min(1.0D, rule.chanceFraction() * multiplier);
    }

    /** Rolls at most one Sealed Rune stack for the given loot table (empty when no rule procs). */
    public static ItemStack rollTomeForTable(
            @Nullable final ResourceLocation tableId,
            final RandomSource random) {
        if (tableId == null || !SkyllaConfig.tomeWorldLootEnabled()) {
            return ItemStack.EMPTY;
        }
        double multiplier = SkyllaConfig.tomeLootChanceMultiplier();
        if (!(multiplier > 0.0D)) {
            return ItemStack.EMPTY;
        }
        for (RuneLootRule rule : orderedRules) {
            if (!rule.matchesTable(tableId)) {
                continue;
            }
            double chance = effectiveChanceFraction(rule, multiplier);
            if (!RuneMath.rollChance(random, chance)) {
                continue;
            }
            Optional<ResourceLocation> rune = rollWeightedRune(
                    rule.runeWeights(),
                    id -> RuneRegistry.get(id).map(RuneMetadataService::isEnabled).orElse(false),
                    random);
            if (rune.isPresent()) {
                int count = rule.minCount() == rule.maxCount()
                        ? rule.minCount()
                        : rule.minCount() + random.nextInt(rule.maxCount() - rule.minCount() + 1);
                return SealedRuneItem.forRune(rune.get(), count);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Pure weighted selection over eligible runes with positive weight (deterministic map order). */
    public static Optional<ResourceLocation> rollWeightedRune(
            final Map<ResourceLocation, Integer> weights,
            final Predicate<ResourceLocation> eligible,
            final RandomSource random) {
        long total = 0L;
        for (Map.Entry<ResourceLocation, Integer> entry : weights.entrySet()) {
            if (entry.getValue() > 0 && eligible.test(entry.getKey())) {
                total += entry.getValue();
            }
        }
        if (total <= 0L) {
            return Optional.empty();
        }
        long roll = ChestService.nextLongBounded(random, total);
        for (Map.Entry<ResourceLocation, Integer> entry : weights.entrySet()) {
            int weight = entry.getValue();
            if (weight <= 0 || !eligible.test(entry.getKey())) {
                continue;
            }
            if (roll < weight) {
                return Optional.of(entry.getKey());
            }
            roll -= weight;
        }
        return Optional.empty();
    }
}
