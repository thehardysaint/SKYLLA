package com.hardysaint.skylla.rune;

/**
 * Optional datapack overrides for a registered rune's presentation and store availability.
 * Abilities themselves always come from code so datapacks cannot fabricate unfinished runes.
 */
public record RuneMetadataOverride(
        Boolean enabled,
        Boolean storePurchasable,
        Long storePrice,
        String discoveryHintKey
) {
    public RuneMetadataOverride {
        if (storePrice != null && storePrice < 0L) {
            throw new IllegalArgumentException("storePrice must be >= 0");
        }
    }
}
