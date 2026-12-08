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

    /**
     * v0.3.0 Leviathan: capped %max-health strike in HP. Never negative or NaN; honors the flat HP cap so
     * bosses take meaningful chip damage without invalidating their health pools on small mobs.
     */
    public static float leviathanDamage(
            final float targetMaxHealth, final double maxHealthPercent, final double flatCap) {
        if (Float.isNaN(targetMaxHealth) || targetMaxHealth <= 0.0F
                || Double.isNaN(maxHealthPercent) || maxHealthPercent <= 0.0D
                || Double.isNaN(flatCap) || flatCap <= 0.0D) {
            return 0.0F;
        }
        double scaled = (double) targetMaxHealth * (clampPercent(maxHealthPercent) / 100.0D);
        double capped = Math.min(scaled, flatCap);
        return capped >= Float.MAX_VALUE ? Float.MAX_VALUE : (float) Math.max(0.0D, capped);
    }

    /** v0.3.0 Cinderwake: base ember damage, plus the kindled bonus when the target is already burning. */
    public static float cinderwakeBonus(
            final boolean alreadyBurning, final double basePower, final double kindledBonus) {
        double base = Double.isNaN(basePower) ? 0.0D : Math.max(0.0D, basePower);
        double extra = alreadyBurning && !Double.isNaN(kindledBonus) ? Math.max(0.0D, kindledBonus) : 0.0D;
        double total = base + extra;
        return total >= Float.MAX_VALUE ? Float.MAX_VALUE : (float) total;
    }

    /**
     * v0.3.0 Rewind: delayed temporal refund of a heavy post-mitigation hit, capped at {@code capFraction}
     * of max health (default 50%) so stacked heavy blows cannot bank an unbounded heal.
     */
    public static float rewindRefund(
            final float incomingDamage,
            final float maxHealth,
            final double refundPercent,
            final double capFraction) {
        if (Float.isNaN(incomingDamage) || Float.isNaN(maxHealth)
                || incomingDamage <= 0.0F || maxHealth <= 0.0F
                || Double.isNaN(refundPercent) || refundPercent <= 0.0D) {
            return 0.0F;
        }
        double capMul = Double.isNaN(capFraction) ? 0.5D : Math.max(0.0D, Math.min(1.0D, capFraction));
        double raw = (double) incomingDamage * (clampPercent(refundPercent) / 100.0D);
        double capped = Math.min(raw, (double) maxHealth * capMul);
        return capped >= Float.MAX_VALUE ? Float.MAX_VALUE : (float) Math.max(0.0D, capped);
    }

    /** v0.3.0 Tempo: bonus % on the current melee hit from {@code activeStacks} (before adding this hit). */
    public static double tempoBonusPercent(
            final int activeStacks, final int maxStacks, final double perStackPercent) {
        if (activeStacks <= 0 || maxStacks <= 0 || Double.isNaN(perStackPercent) || perStackPercent <= 0.0D) {
            return 0.0D;
        }
        return Math.min(activeStacks, maxStacks) * Math.min(perStackPercent, 1000.0D);
    }

    /** True when health + absorption after {@code incomingDamage} would sit at/below {@code thresholdPercent}. */
    public static boolean wouldBeAtOrBelowHealthPercent(
            final float health,
            final float absorption,
            final float maxHealth,
            final float incomingDamage,
            final double thresholdPercent) {
        if (Float.isNaN(health) || Float.isNaN(absorption) || Float.isNaN(maxHealth)
                || Float.isNaN(incomingDamage) || maxHealth <= 0.0F || health <= 0.0F) {
            return false;
        }
        float pool = Math.max(0.0F, health) + Math.max(0.0F, absorption);
        float remaining = pool - Math.max(0.0F, incomingDamage);
        if (remaining <= 0.0F) {
            return true;
        }
        return (double) remaining <= (double) maxHealth * (clampPercent(thresholdPercent) / 100.0D) + 1.0E-4D;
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
