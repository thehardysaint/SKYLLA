package com.hardysaint.skylla.economy;

/**
 * Aggregate outcome of a single-slot or sell-all transaction.
 */
public record SaleSummary(SaleResult result, int itemsSold, int stacksSold, long coinsCredited) {
    public static SaleSummary rejected(final SaleResult reason) {
        return new SaleSummary(reason, 0, 0, 0L);
    }

    public boolean changed() {
        return result.changed() && itemsSold > 0;
    }
}
