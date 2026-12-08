package com.hardysaint.skylla.client;

import com.hardysaint.skylla.rune.LoadoutMath;
import com.hardysaint.skylla.rune.LoadoutPreset;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure client-safe loadout preset diff for popover previews and GameTests. Mirrors server resolution
 * ({@link LoadoutMath#resolvePreset}) against the synced profile &amp; enabled-rune snapshot.
 */
public final class LoadoutPreview {
    public record Diff(
            int slot,
            boolean saved,
            boolean requireActivation,
            int maxActiveRunes,
            int storedCount,
            List<ResourceLocation> resolved,
            List<ResourceLocation> added,
            List<ResourceLocation> removed,
            List<ResourceLocation> unavailable) {
        public boolean alreadyActive() {
            return saved && !resolved.isEmpty() && added.isEmpty() && removed.isEmpty();
        }

        public boolean canApply() {
            return saved && requireActivation && !resolved.isEmpty();
        }

        public boolean capped() {
            return maxActiveRunes > 0 && resolved.size() >= maxActiveRunes;
        }
    }

    private LoadoutPreview() {
    }

    public static Diff inspect(
            final int slot,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy) {
        LoadoutPreset preset = profile == null ? null : profile.loadoutPresets().get(slot);
        if (profile == null || economy == null) {
            return new Diff(slot, false, true, -1, 0, List.of(), List.of(), List.of(), List.of());
        }
        boolean requireActivation = economy.requireActivation();
        int cap = economy.synced() ? economy.displayTuning().maxActiveRunes() : -1;
        List<ResourceLocation> resolved = preset == null ? List.of() : LoadoutMath.resolvePreset(
                preset.runeIds(), profile.ownedRunes(), economy::isRuneEnabled, cap);
        Set<ResourceLocation> active = profile.activeRunes();
        Set<ResourceLocation> next = new LinkedHashSet<>(resolved);
        List<ResourceLocation> added = new ArrayList<>();
        for (ResourceLocation id : resolved) {
            if (!active.contains(id)) {
                added.add(id);
            }
        }
        List<ResourceLocation> removed = new ArrayList<>();
        for (ResourceLocation id : active) {
            if (!next.contains(id)) {
                removed.add(id);
            }
        }
        List<ResourceLocation> unavailable = new ArrayList<>();
        if (preset != null) {
            for (ResourceLocation id : preset.runeIds()) {
                if (!RuneRegistry.contains(id) || !profile.isOwned(id) || !economy.isRuneEnabled(id)) {
                    unavailable.add(id);
                }
            }
        }
        return new Diff(
                slot,
                preset != null && !preset.runeIds().isEmpty(),
                requireActivation,
                cap,
                preset == null ? 0 : preset.runeIds().size(),
                List.copyOf(resolved),
                List.copyOf(added),
                List.copyOf(removed),
                List.copyOf(unavailable));
    }

    /** Human-readable default label for a slot when saving without a custom name. */
    public static String displayName(@Nullable final LoadoutPreset preset, final int slot) {
        if (preset == null || preset.name().isEmpty()) {
            return "Set " + Math.max(1, Math.min(LoadoutPreset.MAX_SLOT, slot));
        }
        return preset.name();
    }
}
