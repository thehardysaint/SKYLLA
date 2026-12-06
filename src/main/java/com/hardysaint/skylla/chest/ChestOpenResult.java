package com.hardysaint.skylla.chest;

import javax.annotation.Nullable;

/**
 * Server outcome of a chest-open request.
 */
public record ChestOpenResult(Status status, @Nullable ChestOutcome outcome) {
    public enum Status {
        OPENED("message.skylla.chest.opened", true),
        CHESTS_DISABLED("message.skylla.chest.disabled", false),
        UNKNOWN_TIER("message.skylla.chest.unknown_tier", false),
        TIER_DISABLED("message.skylla.chest.tier_disabled", false),
        EMPTY_TABLE("message.skylla.chest.empty_table", false),
        INSUFFICIENT_COINS("message.skylla.chest.insufficient_coins", false),
        RATE_LIMITED("message.skylla.chest.rate_limited", false);

        private final String translationKey;
        private final boolean changed;

        Status(final String translationKey, final boolean changed) {
            this.translationKey = translationKey;
            this.changed = changed;
        }

        public String translationKey() {
            return translationKey;
        }

        public boolean changed() {
            return changed;
        }
    }

    public static ChestOpenResult rejected(final Status status) {
        return new ChestOpenResult(status, null);
    }

    public static ChestOpenResult opened(final ChestOutcome outcome) {
        return new ChestOpenResult(Status.OPENED, outcome);
    }

    public boolean changed() {
        return status.changed() && outcome != null;
    }
}
