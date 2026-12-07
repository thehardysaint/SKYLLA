package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * Resolves effective rune metadata by combining code defaults, server config, and datapack overrides.
 */
public final class RuneMetadataService {
    private static volatile Map<ResourceLocation, RuneMetadataOverride> overrides = Map.of();
    private static volatile long overridesVersion = 1L;

    private RuneMetadataService() {
    }

    static void applyOverrides(final Map<ResourceLocation, RuneMetadataOverride> newOverrides) {
        overrides = Map.copyOf(newOverrides);
        overridesVersion++;
    }

    /** Monotonic version of datapack metadata overrides (for O(1) derived-cache validation). */
    public static long overridesVersion() {
        return overridesVersion;
    }

    public static RuneMetadataOverride overrideFor(final ResourceLocation runeId) {
        return overrides.get(runeId);
    }

    public static boolean isEnabled(final RuneDefinition definition) {
        if (!SkyllaConfig.runeEnabled(definition.id())) {
            return false;
        }
        RuneMetadataOverride override = overrides.get(definition.id());
        return override == null || override.enabled() == null || override.enabled();
    }

    public static boolean isStorePurchasable(final RuneDefinition definition) {
        RuneMetadataOverride override = overrides.get(definition.id());
        if (override != null && override.storePurchasable() != null) {
            return override.storePurchasable();
        }
        return definition.storePurchasableByDefault();
    }

    public static long storePrice(final RuneDefinition definition) {
        RuneMetadataOverride override = overrides.get(definition.id());
        if (override != null && override.storePrice() != null) {
            return Math.max(0L, override.storePrice());
        }
        return SkyllaConfig.defaultStorePrice(definition.id(), definition.defaultStorePrice());
    }

    public static String discoveryHintKey(final RuneDefinition definition) {
        RuneMetadataOverride override = overrides.get(definition.id());
        if (override != null && override.discoveryHintKey() != null && !override.discoveryHintKey().isBlank()) {
            return override.discoveryHintKey();
        }
        return definition.defaultDiscoveryHintKey();
    }

    /** Optional server datapack skill-tree placement/parents for constellation rendering. */
    public static SkillTreeGraph.TreeOverride treeOverride(final ResourceLocation runeId) {
        RuneMetadataOverride override = overrides.get(runeId);
        return override == null ? SkillTreeGraph.TreeOverride.NONE : override.toTreeOverride();
    }
}
