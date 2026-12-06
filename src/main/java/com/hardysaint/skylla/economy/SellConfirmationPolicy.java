package com.hardysaint.skylla.economy;

/**
 * Client UX safety policy for bulk selling.
 *
 * <p>Normal loot sells in one click. When a server enables {@code sellAllowEnchanted}, clicking
 * "Sell All" while enchanted items are in the sale requires a second confirming click within a short
 * window so players cannot accidentally liquidate enchanted gear with one misclick.</p>
 *
 * <p>Pure presentation guard only — the server remains fully authoritative over every sale.</p>
 */
public final class SellConfirmationPolicy {
    public static final long CONFIRM_WINDOW_MILLIS = 4_000L;

    private SellConfirmationPolicy() {
    }

    public static boolean requiresConfirmation(final long totalPayout, final int enchantedSellableStacks) {
        return totalPayout > 0L && enchantedSellableStacks > 0;
    }

    public static boolean isConfirmArmed(
            final long armedAtMillis,
            final long nowMillis,
            final long armedPayout,
            final long currentPayout) {
        if (armedAtMillis < 0L) {
            return false;
        }
        long elapsed = nowMillis - armedAtMillis;
        // Any inventory/balance change disarms the pending confirmation so stale quotes never execute.
        return elapsed >= 0L && elapsed <= CONFIRM_WINDOW_MILLIS && armedPayout == currentPayout;
    }
}
