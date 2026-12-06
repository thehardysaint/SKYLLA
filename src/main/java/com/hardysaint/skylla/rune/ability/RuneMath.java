package com.hardysaint.skylla.rune.ability;

import net.minecraft.util.RandomSource;

import java.util.Locale;

/**
 * Pure, side-effect-free math used by rune abilities so probability, healing, threshold, and damage
 * modification edge cases can be verified deterministically.
 */
public final class RuneMath {
    private RuneMath() {
    }

    /**
     * Rolls a probability in [0, 1]. Non-positive or NaN always returns false; >= 1 always returns true.
     */
    public static boolean rollChance(final RandomSource random, final double probability) {
        if (Double.isNaN(probability) || probability <= 0.0D) {
            return false;
        }
        if (probability >= 1.0D) {
            return true;
        }
        return random.nextDouble() < probability;
    }

    /**
     * Computes actual HP restored, clamped to [0, maxHealth - currentHealth].
     */
    public static float effectiveHeal(final float currentHealth, final float maxHealth, final float requestedHeal) {
        if (Float.isNaN(currentHealth) || Float.isNaN(maxHealth) || Float.isNaN(requestedHeal)) {
            return 0.0F;
        }
        if (requestedHeal <= 0.0F || maxHealth <= currentHealth) {
            return 0.0F;
        }
        float missing = maxHealth - currentHealth;
        return Math.min(missing, requestedHeal);
    }

    /** True when health / maxHealth <= thresholdPercent / 100. Never true for dead/invalid targets. */
    public static boolean isAtOrBelowHealthPercent(
            final float health,
            final float maxHealth,
            final double thresholdPercent) {
        if (Float.isNaN(health) || Float.isNaN(maxHealth) || maxHealth <= 0.0F || health <= 0.0F) {
            return false;
        }
        double clamped = clampPercent(thresholdPercent);
        return (double) health <= (double) maxHealth * (clamped / 100.0D) + 1.0E-4D;
    }

    /** True when incoming damage meets or exceeds (maxHealth * thresholdPercent / 100). */
    public static boolean isHeavyHit(
            final float incomingDamage,
            final float maxHealth,
            final double thresholdPercent) {
        if (Float.isNaN(incomingDamage) || Float.isNaN(maxHealth)
                || incomingDamage <= 0.0F || maxHealth <= 0.0F) {
            return false;
        }
        double threshold = (double) maxHealth * (clampPercent(thresholdPercent) / 100.0D);
        return (double) incomingDamage + 1.0E-4D >= threshold;
    }

    /** Scales damage by (1 + bonusPercent / 100). Non-positive bonus or NaN returns amount unchanged. */
    public static float amplifyDamage(final float amount, final double bonusPercent) {
        if (Float.isNaN(amount) || amount <= 0.0F || Double.isNaN(bonusPercent) || bonusPercent <= 0.0D) {
            return Math.max(0.0F, amount);
        }
        double result = amount * (1.0D + Math.min(bonusPercent, 10_000.0D) / 100.0D);
        return result >= Float.MAX_VALUE ? Float.MAX_VALUE : (float) result;
    }

    /** Reduces damage by reductionPercent clamped to [0, 100]; result is always in [0, amount]. */
    public static float reduceDamage(final float amount, final double reductionPercent) {
        if (Float.isNaN(amount) || amount <= 0.0F) {
            return 0.0F;
        }
        double remaining = 1.0D - clampPercent(reductionPercent) / 100.0D;
        return (float) Math.max(0.0D, amount * remaining);
    }

    public static double clampPercent(final double percent) {
        if (Double.isNaN(percent)) {
            return 0.0D;
        }
        return Math.min(100.0D, Math.max(0.0D, percent));
    }

    /** Shared 1–2 decimal formatting for stat lines on both server and client. */
    public static String formatDecimal(final double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "0.0";
        }
        if (value == Math.rint(value)) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
