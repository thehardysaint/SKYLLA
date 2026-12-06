package com.hardysaint.skylla.economy;

/**
 * Outcome / rejection reason for item selling. Every rejection leaves inventory and coins untouched.
 */
public enum SaleResult {
    SOLD("message.skylla.sell.sold", true),
    SELLING_DISABLED("message.skylla.sell.disabled", false),
    CREATIVE_NOT_ALLOWED("message.skylla.sell.creative_blocked", false),
    INVALID_SLOT("message.skylla.sell.invalid_slot", false),
    EMPTY("message.skylla.sell.empty", false),
    NO_VALUE("message.skylla.sell.no_value", false),
    BLACKLISTED("message.skylla.sell.blacklisted", false),
    ENCHANTED_PROTECTED("message.skylla.sell.enchanted_protected", false),
    DAMAGED_NOT_ALLOWED("message.skylla.sell.damaged_blocked", false),
    CONTAINER_NOT_EMPTY_SAFE("message.skylla.sell.container_blocked", false),
    BALANCE_FULL("message.skylla.sell.balance_full", false),
    RATE_LIMITED("message.skylla.sell.rate_limited", false),
    NOTHING_TO_SELL("message.skylla.sell.nothing_to_sell", false);

    private final String translationKey;
    private final boolean changed;

    SaleResult(final String translationKey, final boolean changed) {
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
