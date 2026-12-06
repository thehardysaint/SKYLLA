package com.hardysaint.skylla.chest;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Result of a resolved Rune Chest roll.
 *
 * @param runeUnlocked     true when a new rune was granted
 * @param runeId           granted rune ID when {@code runeUnlocked}, otherwise null
 * @param cashbackCoins    coins returned to the player (0 for rune unlocks or 0% cashback)
 * @param cashbackPercent  0, 20, or 50 for cashback outcomes; -1 for rune unlocks
 * @param duplicateRefund  true when a rune was rolled but already owned and converted to cashback
 */
public record ChestOutcome(
        boolean runeUnlocked,
        @Nullable ResourceLocation runeId,
        long cashbackCoins,
        int cashbackPercent,
        boolean duplicateRefund
) {
    public static ChestOutcome rune(final ResourceLocation id) {
        return new ChestOutcome(true, id, 0L, -1, false);
    }

    public static ChestOutcome cashback(final long coins, final int percent, final boolean duplicate) {
        return new ChestOutcome(false, null, Math.max(0L, coins), percent, duplicate);
    }
}
