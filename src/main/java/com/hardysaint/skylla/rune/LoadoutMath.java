package com.hardysaint.skylla.rune;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Pure loadout-preset resolution shared by {@code PlayerRuneProfile}, {@code ProfileService}, client
 * previews, and headless GameTests: owned ∩ usable → highest tier per family → slot-cap trimming.
 */
public final class LoadoutMath {
    public enum ApplyStatus {
        APPLIED("message.skylla.loadout.applied"),
        INVALID_SLOT("message.skylla.loadout.invalid_slot"),
        EMPTY_PRESET("message.skylla.loadout.empty"),
        NO_USABLE_RUNES("message.skylla.loadout.no_usable"),
        ACTIVATION_NOT_REQUIRED("message.skylla.loadout.not_required");

        private final String translationKey;

        ApplyStatus(final String key) {
            this.translationKey = key;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    private LoadoutMath() {
    }

    /**
     * Resolves which rune IDs a preset activates. Higher-level entries win family conflicts; remaining
     * entries are ordered highest-level first (then ID) before applying {@code maxActiveRunes} (-1 = unlimited).
     */
    public static List<ResourceLocation> resolvePreset(
            final Collection<ResourceLocation> presetRunes,
            final Set<ResourceLocation> ownedRunes,
            final Predicate<ResourceLocation> isUsable,
            final int maxActiveRunes) {
        if (presetRunes == null || presetRunes.isEmpty() || ownedRunes == null || ownedRunes.isEmpty()) {
            return List.of();
        }
        Map<ResourceLocation, ResourceLocation> bestByFamily = new HashMap<>();
        for (ResourceLocation id : presetRunes) {
            if (id == null || !ownedRunes.contains(id) || (isUsable != null && !isUsable.test(id))) {
                continue;
            }
            ResourceLocation family = RuneCatalog.familyKeyOf(id);
            ResourceLocation current = bestByFamily.get(family);
            if (current == null || RuneCatalog.levelOf(id) > RuneCatalog.levelOf(current)) {
                bestByFamily.put(family, id);
            }
        }
        if (bestByFamily.isEmpty()) {
            return List.of();
        }
        List<ResourceLocation> ordered = new ArrayList<>(bestByFamily.values());
        ordered.sort(java.util.Comparator
                .comparingInt((ResourceLocation id) -> RuneCatalog.levelOf(id)).reversed()
                .thenComparing(RuneLoadout::compareIds));
        if (maxActiveRunes >= 0 && ordered.size() > maxActiveRunes) {
            ordered = new ArrayList<>(ordered.subList(0, maxActiveRunes));
        }
        // Store in canonical ID order like activeRunes snapshots.
        ordered.sort(RuneLoadout::compareIds);
        return List.copyOf(ordered);
    }

    public static ApplyStatus evaluateApply(
            final boolean requireActivation,
            final int slot,
            final LoadoutPreset preset,
            final Set<ResourceLocation> ownedRunes,
            final Predicate<ResourceLocation> isUsable) {
        if (!LoadoutPreset.isValidSlot(slot) || preset == null || preset.slot() != slot) {
            return ApplyStatus.INVALID_SLOT;
        }
        if (!requireActivation) {
            return ApplyStatus.ACTIVATION_NOT_REQUIRED;
        }
        if (preset.runeIds().isEmpty()) {
            return ApplyStatus.EMPTY_PRESET;
        }
        return resolvePreset(preset.runeIds(), ownedRunes, isUsable, -1).isEmpty()
                ? ApplyStatus.NO_USABLE_RUNES : ApplyStatus.APPLIED;
    }

    /** Deduplicates a saved active set to one highest-tier rune per family for clean preset snapshots. */
    public static List<ResourceLocation> snapshotActive(final Collection<ResourceLocation> activeRunes) {
        if (activeRunes == null || activeRunes.isEmpty()) {
            return List.of();
        }
        Set<ResourceLocation> resolved = new LinkedHashSet<>(
                resolvePreset(activeRunes, new LinkedHashSet<>(activeRunes), null, -1));
        return LoadoutPreset.sanitizeRunes(new ArrayList<>(resolved));
    }
}
