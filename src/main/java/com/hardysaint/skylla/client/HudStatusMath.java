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

    /**
     * Continuous-tick variant for smooth partial-tick HUD readouts. Ceiling-tenths below 10s so a
     * smoothly interpolated 0.4 ticks still reads "0.1s" and never flashes "0.0s" while active.
     */
    public static String formatSecondsContinuous(final double remainingTicks) {
        if (Double.isNaN(remainingTicks) || remainingTicks <= 0.0D) {
            return "0.0s";
        }
        if (remainingTicks >= 199.999D) {
            long secs = (long) Math.ceil(remainingTicks / 20.0D - 1.0E-9D);
            return secs + "s";
        }
        long tenths = (long) Math.ceil(remainingTicks / 2.0D - 1.0E-9D);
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

    /** Sub-tick continuous bar drain fraction in [0.0, 1.0] for partial-tick HUD sweeps. */
    public static double progressFractionContinuous(final double remaining, final long total) {
        if (total <= 0L || Double.isNaN(remaining) || remaining <= 0.0D) {
            return 0.0D;
        }
        return Math.min(1.0D, remaining / (double) total);
    }

    /**
     * v0.3.0 proc-flash envelope in [0, 1]: full strength for the first 25% of the window, then smooth
     * quadratic fade to zero. Future timestamps within 40 ticks (sync skew) count as fresh; large clock
     * regressions (dimension/world change) suppress stale pulses.
     */
    public static double procFlashStrength(
            final long procGameTime, final double currentGameTime, final long windowTicks) {
        if (procGameTime < 0L || windowTicks <= 0L || Double.isNaN(currentGameTime)) {
            return 0.0D;
        }
        double age = currentGameTime - (double) procGameTime;
        if (age < -40.0D || age >= (double) windowTicks) {
            return 0.0D;
        }
        if (age <= 0.0D) {
            return 1.0D;
        }
        double t = age / (double) windowTicks;
        if (t <= 0.25D) {
            return 1.0D;
        }
        double fade = 1.0D - (t - 0.25D) / 0.75D;
        return Math.max(0.0D, Math.min(1.0D, fade * fade));
    }

    /**
     * Specular top-edge alpha for a progress bar fill. Must never exceed the fill's own alpha and
     * must scale down with translucent fills (bug fix: fixed 140 alpha made fading bars flash opaque).
     */
    public static int specularAlpha(final int fillAlpha) {
        int a = Math.max(0, Math.min(255, fillAlpha));
        return Math.min(a, Math.round(a * (140.0F / 255.0F)));
    }
}
