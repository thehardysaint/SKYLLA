package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Optional datapack overrides for a registered rune's presentation, store availability, and
 * constellation skill-tree placement ({@code treeX}/{@code treeY}/{@code treeParents}).
 * Abilities themselves always come from code so datapacks cannot fabricate unfinished runes.
 */
public record RuneMetadataOverride(
        @Nullable Boolean enabled,
        @Nullable Boolean storePurchasable,
        @Nullable Long storePrice,
        @Nullable String discoveryHintKey,
        @Nullable Integer treeX,
        @Nullable Integer treeY,
        List<ResourceLocation> treeParents
) {
    public RuneMetadataOverride {
        if (storePrice != null && storePrice < 0L) {
            throw new IllegalArgumentException("storePrice must be >= 0");
        }
        treeParents = treeParents == null ? List.of() : List.copyOf(treeParents);
    }

    public RuneMetadataOverride(
            final Boolean enabled,
            final Boolean storePurchasable,
            final Long storePrice,
            final String discoveryHintKey) {
        this(enabled, storePurchasable, storePrice, discoveryHintKey, null, null, List.of());
    }

    public SkillTreeGraph.TreeOverride toTreeOverride() {
        return new SkillTreeGraph.TreeOverride(treeX, treeY, treeParents);
    }
}
