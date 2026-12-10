package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

/**
 * Per-damage-event server-thread context:
 * <ul>
 *   <li>Enforces the global combined rune damage-reduction cap across Stoneguard + Aegis.</li>
 *   <li>Suppresses rune dispatch during secondary rune damage (Thorns, Soulbolt, Tempest, Sunder,
 *       Spellblade, Venom) so reflected/chained hits can never recursively trigger runes.</li>
 * </ul>
 */
public final class RuneCombatContext {
    private static final ThreadLocal<MitigationFrame> MITIGATION = new ThreadLocal<>();
    private static final ThreadLocal<Integer> SUPPRESSION_DEPTH = ThreadLocal.withInitial(() -> 0);

    private record MitigationFrame(float originalAmount, float minAllowedAmount) {
    }

    private RuneCombatContext() {
    }

    public static void beginMitigation(final float incomingAmount) {
        double capFraction = SkyllaConfig.clampDouble(SkyllaConfig.maxTotalDamageReductionPercent(), 50.0D, 90.0D) / 100.0D;
        float minAllowed = (float) Math.max(0.0D, incomingAmount * (1.0D - capFraction));
        MITIGATION.set(new MitigationFrame(incomingAmount, minAllowed));
    }

    public static void endMitigation() {
        MITIGATION.remove();
    }

    /** Reduces event damage by {@code reductionPercent}, clamped to the event's global mitigation floor. */
    public static float reduceWithCap(final LivingDamageEvent event, final double reductionPercent) {
        float current = event.getAmount();
        float reduced = RuneMath.reduceDamage(current, reductionPercent);
        MitigationFrame frame = MITIGATION.get();
        if (frame != null) {
            reduced = Math.max(frame.minAllowedAmount(), reduced);
        }
        reduced = Math.max(0.0F, Math.min(current, reduced));
        if (reduced < current) {
            event.setAmount(reduced);
        }
        return current - reduced;
    }

    public static boolean isSuppressed() {
        return SUPPRESSION_DEPTH.get() > 0;
    }

    /** Runs secondary damage with rune dispatch suppressed, restoring state even on exception. */
    public static void runSuppressed(final Runnable action) {
        int depth = SUPPRESSION_DEPTH.get();
        SUPPRESSION_DEPTH.set(depth + 1);
        try {
            action.run();
        } finally {
            if (depth <= 0) {
                SUPPRESSION_DEPTH.remove();
            } else {
                SUPPRESSION_DEPTH.set(depth);
            }
        }
    }
}
