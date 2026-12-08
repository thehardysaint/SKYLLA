package com.hardysaint.skylla.client;

import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import com.hardysaint.skylla.rune.ascension.AscensionMath;
import com.hardysaint.skylla.rune.ascension.AscensionRules;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Pure client-safe V→VI / VI→VII ascension quote resolver. Uses ONLY synced economy listings + tuning
 * (never local config), falling back to catalog reference prices before first sync so pre-sync UI and
 * dedicated servers stay deterministic.
 */
public final class AscensionPreview {
    public record Preview(RuneDefinition prerequisite, RuneDefinition target, AscensionMath.Quote quote) {
    }

    private AscensionPreview() {
    }

    /**
     * Returns the next ascension step when {@code selected} is Mythical V (→Relic VI) or Relic VI
     * (→Transcendent VII); {@code null} for lower tiers, apex VII, or non-lineage synthetic runes.
     */
    @Nullable
    public static Preview of(
            @Nullable final RuneDefinition selected,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy) {
        if (selected == null || profile == null || economy == null) {
            return null;
        }
        int prereqLevel = selected.level();
        if (prereqLevel < RuneLevelSpec.ASCENSION_MIN_LEVEL - 1 || prereqLevel >= RuneLevelSpec.MAX_LEVEL) {
            return null;
        }
        ResourceLocation targetId = RuneCatalog.runeId(selected.familyId(), prereqLevel + 1);
        RuneDefinition target = RuneRegistry.get(targetId).orElse(null);
        if (target == null) {
            return null;
        }
        RuneFamily family = RuneCatalog.family(selected.familyId()).orElse(null);
        long basePrice = family != null ? family.baseStorePrice() : 500L;
        long prereqPrice;
        ClientEconomySnapshot.Listing listing = economy.listingOrNull(selected.id());
        if (economy.synced() && listing != null) {
            prereqPrice = listing.price();
        } else if (family != null) {
            prereqPrice = family.defaultStorePrice(prereqLevel);
        } else {
            prereqPrice = 0L;
        }
        AbilityTuning tuning = economy.displayTuning();
        AscensionRules rules = tuning.ascension();
        boolean ownsTarget = profile.isOwned(target.id());
        boolean ownsHigher = !ownsTarget && profile.ownsEqualOrHigherTier(target.id());
        AscensionMath.Quote quote = AscensionMath.quote(
                target,
                prereqPrice,
                basePrice,
                economy.isRuneEnabled(target.id()),
                ownsTarget,
                ownsHigher,
                profile.isOwned(selected.id()),
                profile.runicCoins(),
                profile.resonance(),
                rules);
        return new Preview(selected, target, quote);
    }
}
