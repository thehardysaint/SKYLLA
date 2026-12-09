package com.hardysaint.skylla.rune.ascension;

import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLevelSpec;

import javax.annotation.Nullable;

/**
 * Pure Rune Ascension eligibility &amp; rounding math shared by server commits, client Inspector previews,
 * and headless GameTests.
 */
public final class AscensionMath {
    public enum Status {
        READY("message.skylla.ascend.ready"),
        DISABLED("message.skylla.ascend.disabled"),
        INVALID_TIER("message.skylla.ascend.invalid_tier"),
        RUNE_DISABLED("message.skylla.ascend.rune_disabled"),
        ALREADY_OWNED("message.skylla.ascend.already_owned"),
        HIGHER_TIER_OWNED("message.skylla.ascend.higher_owned"),
        MISSING_PREREQUISITE("message.skylla.ascend.missing_prereq"),
        INSUFFICIENT_COINS("message.skylla.ascend.need_coins"),
        INSUFFICIENT_RESONANCE("message.skylla.ascend.need_resonance"),
        INSUFFICIENT_BOTH("message.skylla.ascend.need_both"),
        UNKNOWN_RUNE("message.skylla.ascend.unknown"),
        ASCENDED("message.skylla.ascend.success");

        private final String translationKey;

        Status(final String key) {
            this.translationKey = key;
        }

        public String translationKey() {
            return translationKey;
        }

        public boolean canCommit() {
            return this == READY;
        }
    }

    public record Quote(
            Status status,
            int targetLevel,
            long coinCost,
            long resonanceCost,
            long missingCoins,
            long missingResonance) {
        public boolean canAscend() {
            return status.canCommit() && missingCoins == 0L && missingResonance == 0L;
        }
    }

    private AscensionMath() {
    }

    /** Rounds non-negative values UP to the next 25 coins, saturating instead of overflowing. */
    public static long roundTo25(final long value) {
        long v = Math.max(0L, value);
        long rem = v % 25L;
        if (rem == 0L) {
            return v;
        }
        long add = 25L - rem;
        return v > Long.MAX_VALUE - add ? Long.MAX_VALUE : v + add;
    }

    public static boolean isAscendableLevel(final int level) {
        return level >= RuneLevelSpec.ASCENSION_MIN_LEVEL && level <= RuneLevelSpec.MAX_LEVEL;
    }

    /** Pure dual-currency quote shared by {@code AscensionService}, client previews, and GameTests. */
    public static Quote quote(
            @Nullable final RuneDefinition targetDef,
            final long prereqEffectivePrice,
            final long baseFamilyPrice,
            final boolean targetEnabled,
            final boolean ownsTarget,
            final boolean ownsHigher,
            final boolean ownsPrereq,
            final long balanceCoins,
            final long balanceResonance,
            @Nullable final AscensionRules rules) {
        AscensionRules safeRules = rules == null ? AscensionRules.DEFAULT : rules;
        int level = targetDef != null && targetDef.level() > 0 ? targetDef.level() : 0;
        long resCost = safeRules.resonanceCost(level, baseFamilyPrice);
        long coinCost = safeRules.coinCost(level, prereqEffectivePrice);
        return evaluate(
                targetDef != null,
                safeRules.enabled(),
                targetEnabled,
                level,
                ownsTarget,
                ownsHigher,
                ownsPrereq,
                balanceCoins,
                balanceResonance,
                coinCost,
                resCost);
    }

    public static Quote evaluate(
            final boolean knownRune,
            final boolean ascensionEnabled,
            final boolean targetEnabled,
            final int targetLevel,
            final boolean ownsTarget,
            final boolean ownsHigher,
            final boolean ownsPrereq,
            final long balanceCoins,
            final long balanceResonance,
            final long coinCost,
            final long resonanceCost) {
        long coins = Math.max(0L, coinCost);
        long res = Math.max(0L, resonanceCost);
        long coinsHave = Math.max(0L, balanceCoins);
        long resHave = Math.max(0L, balanceResonance);
        long missCoins = Math.max(0L, coins - coinsHave);
        long missRes = Math.max(0L, res - resHave);

        Status status;
        if (!knownRune) {
            status = Status.UNKNOWN_RUNE;
        } else if (!ascensionEnabled) {
            status = Status.DISABLED;
        } else if (!isAscendableLevel(targetLevel)) {
            status = Status.INVALID_TIER;
        } else if (!targetEnabled) {
            status = Status.RUNE_DISABLED;
        } else if (ownsTarget) {
            status = Status.ALREADY_OWNED;
        } else if (ownsHigher) {
            status = Status.HIGHER_TIER_OWNED;
        } else if (!ownsPrereq) {
            status = Status.MISSING_PREREQUISITE;
        } else if (missCoins > 0L && missRes > 0L) {
            status = Status.INSUFFICIENT_BOTH;
        } else if (missCoins > 0L) {
            status = Status.INSUFFICIENT_COINS;
        } else if (missRes > 0L) {
            status = Status.INSUFFICIENT_RESONANCE;
        } else {
            status = Status.READY;
        }
        return new Quote(status, targetLevel, coins, res, missCoins, missRes);
    }
}
