package com.hardysaint.skylla.economy;

/**
 * Outcome of a server-validated Rune Store purchase attempt.
 */
public enum PurchaseResult {
    PURCHASED("message.skylla.store.purchased", true, true),
    STORE_DISABLED("message.skylla.store.disabled", false, false),
    UNKNOWN_RUNE("message.skylla.store.unknown_rune", false, false),
    RUNE_DISABLED("message.skylla.activation.rune_disabled", false, true),
    NOT_PURCHASABLE("message.skylla.store.not_purchasable", false, true),
    ALREADY_OWNED("message.skylla.store.already_owned", false, true),
    HIGHER_TIER_OWNED("message.skylla.store.higher_tier_owned", false, true),
    INSUFFICIENT_COINS("message.skylla.store.insufficient_coins", false, true);

    private final String translationKey;
    private final boolean changed;
    private final boolean takesRuneName;

    PurchaseResult(final String translationKey, final boolean changed, final boolean takesRuneName) {
        this.translationKey = translationKey;
        this.changed = changed;
        this.takesRuneName = takesRuneName;
    }

    public String translationKey() {
        return translationKey;
    }

    public boolean changed() {
        return changed;
    }

    public boolean takesRuneName() {
        return takesRuneName;
    }
}
