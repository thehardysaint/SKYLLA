package com.hardysaint.skylla.client;

import net.minecraft.world.effect.MobEffectInstance;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Pure HUD helper math with no client-only imports so formatting and Bloodrush surge detection are
 * verified headlessly in GameTests.
 */
public final class HudStatusMath {
    private HudStatusMath() {
    }

    /**
     * Formats remaining ticks as seconds: ceiling whole seconds >= 10s, ceiling tenths below 10s
     * (exact integer math avoids binary floating-point rounding like 199 ticks -> "9.9s" and never
     * displays "0.0s" while at least 1 tick remains).
     */
    public static String formatSeconds(final long remainingTicks) {
        long safe = Math.max(0L, remainingTicks);
        if (safe >= 200L) {
            return String.format(Locale.ROOT, "%ds", (safe + 19L) / 20L);
        }
        long tenths = (safe + 1L) / 2L;
        return (tenths / 10L) + "." + (tenths % 10L) + "s";
    }

    /** True if an effect matches Bloodrush's configured amplifier and short surge duration window. */
    public static boolean isBloodrushSurge(
            @Nullable final MobEffectInstance effect,
            final int expectedAmplifier,
            final int maxSurgeTicks) {
        return effect != null
                && maxSurgeTicks > 0
                && !effect.isInfiniteDuration()
                && effect.getAmplifier() == expectedAmplifier
                && effect.getDuration() > 0
                && effect.getDuration() <= maxSurgeTicks;
    }

    public static int surgeRemainingTicks(
            @Nullable final MobEffectInstance speed,
            @Nullable final MobEffectInstance strength,
            final int speedAmplifier,
            final int strengthAmplifier,
            final int maxSurgeTicks) {
        int speedTicks = isBloodrushSurge(speed, speedAmplifier, maxSurgeTicks) ? speed.getDuration() : 0;
        int strengthTicks = isBloodrushSurge(strength, strengthAmplifier, maxSurgeTicks) ? strength.getDuration() : 0;
        return Math.max(speedTicks, strengthTicks);
    }

    /** Clamped bar progress in [0.0, 1.0]. */
    public static double progressFraction(final long remaining, final long total) {
        if (total <= 0L || remaining <= 0L) {
            return 0.0D;
        }
        return Math.min(1.0D, (double) remaining / (double) total);
    }
}
