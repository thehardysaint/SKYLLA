package com.hardysaint.skylla.economy;

/**
 * Audit-friendly reasons for Runic Coin balance changes (used for logs, statistics, and messages).
 */
public enum CoinReason {
    STARTING_BALANCE,
    COMMAND,
    RUNE_PURCHASE,
    ITEM_SALE,
    CHEST_PURCHASE,
    CHEST_CASHBACK,
    TOME_SALVAGE
}
