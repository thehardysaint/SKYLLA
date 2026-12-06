package com.hardysaint.skylla.rune.ability;

import net.minecraft.util.RandomSource;

/**
 * Pure, side-effect-free math used by rune abilities so probability and healing edge cases can be
 * verified deterministically.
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
}
