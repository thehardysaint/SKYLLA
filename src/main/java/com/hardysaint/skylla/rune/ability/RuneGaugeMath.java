package com.hardysaint.skylla.rune.ability;

import java.util.Locale;

/**
 * Pure bit-packed auxiliary HUD gauge codec (v0.3.0): three unsigned 21-bit fields in one {@code long}
 * ({@code value} | {@code maxValue << 21} | {@code windowTicks << 42}).
 *
 * <ul>
 *   <li><b>Tempo:</b> {@code value = stacks}, {@code maxValue = maxStacks}, {@code windowTicks = window left}.</li>
 *   <li><b>Rewind:</b> {@code value = banked tenths of a heart}, {@code maxValue = 100} (format tag),
 *       {@code windowTicks = ticks until temporal refund matures}.</li>
 * </ul>
 */
public final class RuneGaugeMath {
    public static final int FIELD_MASK = 0x1F_FFFF;
    public static final int MAX_FIELD = FIELD_MASK;
    public static final int HEARTS_X10_TAG = 100;

    private RuneGaugeMath() {
    }

    public static int clampField(final int v) {
        return Math.max(0, Math.min(MAX_FIELD, v));
    }

    public static int clampTicks(final long ticks) {
        return (int) Math.max(0L, Math.min(MAX_FIELD, ticks));
    }

    public static long pack(final int value, final int maxValue, final long windowTicks) {
        int v = clampField(value);
        if (v <= 0) {
            return 0L;
        }
        return (v & 0x1F_FFFFL)
                | ((clampField(maxValue) & 0x1F_FFFFL) << 21)
                | ((clampTicks(windowTicks) & 0x1F_FFFFL) << 42);
    }

    public static int value(final long packed) {
        return packed <= 0L ? 0 : (int) (packed & 0x1F_FFFFL);
    }

    public static int maxValue(final long packed) {
        return packed <= 0L ? 0 : (int) ((packed >>> 21) & 0x1F_FFFFL);
    }

    public static int windowTicks(final long packed) {
        return packed <= 0L ? 0 : (int) ((packed >>> 42) & 0x1F_FFFFL);
    }

    public static long tempo(final int stacks, final int maxStacks, final long windowRemaining) {
        return pack(stacks, Math.max(stacks, maxStacks), windowRemaining);
    }

    /** Converts HP to non-negative tenths of a heart (1 heart = 2 HP = 20 tenths), NaN/Inf-safe. */
    public static int heartsToTenths(final float hp) {
        if (Float.isNaN(hp) || !(hp > 0.0F)) {
            return 0;
        }
        double tenths = Math.round(hp * 5.0D);
        return (int) Math.max(0L, Math.min(MAX_FIELD, (long) Math.min(MAX_FIELD, tenths)));
    }

    public static long rewind(final float bankedHp, final long delayRemaining) {
        return pack(heartsToTenths(bankedHp), HEARTS_X10_TAG, delayRemaining);
    }

    /** Remaining window ticks after {@code elapsedTicks} since snapshot (saturating, rollback-safe). */
    public static int remainingWindow(final long packed, final long elapsedTicks) {
        int initial = windowTicks(packed);
        if (initial <= 0) {
            return 0;
        }
        long elapsed = Math.max(0L, elapsedTicks);
        return elapsed >= initial ? 0 : (int) (initial - elapsed);
    }

    /** Formats packed tenths-of-a-heart as e.g. {@code "6♥"} or {@code "4.5♥"} ({@code "0♥"} when empty). */
    public static String formatHearts(final int tenths) {
        int t = clampField(tenths);
        int whole = t / 10;
        int frac = t % 10;
        return frac == 0 ? whole + "♥" : String.format(Locale.ROOT, "%d.%d♥", whole, frac);
    }

    /** Formats Tempo stack readout, e.g. {@code "×3/5"} (full) or {@code "3/5"} (compact). */
    public static String formatStacks(final int stacks, final int maxStacks, final boolean compact) {
        int max = Math.max(0, maxStacks);
        int cur = Math.max(0, max > 0 ? Math.min(stacks, max) : stacks);
        return max > 0
                ? (compact ? cur + "/" + max : "×" + cur + "/" + max)
                : (compact ? String.valueOf(cur) : "×" + cur);
    }
}
