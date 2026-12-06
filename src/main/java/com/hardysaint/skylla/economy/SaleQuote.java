package com.hardysaint.skylla.economy;

/**
 * Immutable server-computed sale valuation for a stack (or a requested count from it).
 *
 * @param result          {@link SaleResult#SOLD} if the items may be sold, otherwise the rejection reason
 * @param baseUnitValue   unscaled base Runic Coin value of one undamaged item (before multiplier)
 * @param durabilityFactor remaining durability fraction in [0, 1] (1.0 when not damageable or scaling off)
 * @param unitPayout      coins paid for one item of this stack after durability and global multiplier
 * @param stackPayout     coins paid for the entire evaluated count
 * @param evaluatedCount  number of items evaluated in {@code stackPayout}
 */
public record SaleQuote(
        SaleResult result,
        long baseUnitValue,
        double durabilityFactor,
        long unitPayout,
        long stackPayout,
        int evaluatedCount
) {
    public boolean sellable() {
        return result == SaleResult.SOLD && stackPayout > 0L && evaluatedCount > 0;
    }

    public static SaleQuote rejected(final SaleResult reason) {
        return new SaleQuote(reason, 0L, 1.0D, 0L, 0L, 0);
    }
}
