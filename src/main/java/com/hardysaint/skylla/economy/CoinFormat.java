package com.hardysaint.skylla.economy;

import java.util.Locale;

/**
 * Locale-stable Runic Coin formatting for dense UI pills and full-precision tooltips.
 * Pure and overflow-safe so dedicated-server GameTests can verify every boundary.
 */
public final class CoinFormat {
    private CoinFormat() {
    }

    /** Full grouped integer format, e.g. {@code 1,234,567}. Negative balances clamp to 0. */
    public static String exact(final long value) {
        return String.format(Locale.ROOT, "%,d", Math.max(0L, value));
    }

    /**
     * Compact format for narrow badges:
     * {@code < 10,000} exact grouped; {@code < 1M} k; {@code < 1B} M; otherwise B (trailing .0 stripped).
     */
    public static String compact(final long value) {
        long v = Math.max(0L, value);
        if (v < 10_000L) {
            return exact(v);
        }
        if (v < 1_000_000L) {
            return scaled(v, 1_000.0D, "k");
        }
        if (v < 1_000_000_000L) {
            return scaled(v, 1_000_000.0D, "M");
        }
        return scaled(v, 1_000_000_000.0D, "B");
    }

    /** Signed delta label for balance-change animations ({@code +250}, {@code -1,200}, {@code ±0}). */
    public static String signedDelta(final long delta) {
        if (delta == 0L) {
            return "±0";
        }
        if (delta == Long.MIN_VALUE) {
            return "-9,223,372,036,854,775,808";
        }
        long mag = Math.abs(delta);
        return (delta > 0L ? "+" : "-") + String.format(Locale.ROOT, "%,d", mag);
    }

    private static String scaled(final long value, final double divisor, final String suffix) {
        double scaled = value / divisor;
        String s = String.format(Locale.ROOT, "%.1f", scaled);
        if (s.endsWith(".0")) {
            s = s.substring(0, s.length() - 2);
        }
        return s + suffix;
    }
}
