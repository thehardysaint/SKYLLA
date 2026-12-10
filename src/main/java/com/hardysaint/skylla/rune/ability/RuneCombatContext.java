package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;

/**
 * Per-damage server-thread context:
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
    public static float reduceWithCap(final DamageContext event, final double reductionPercent) {
        float current = event.amount();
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

    /**
     * Holds the amount a loader must apply *after* the hit resolves, for loaders whose damage hook is
     * read-only.
     *
     * <p>Forge's damage event owns the amount and SKYLLA writes to it directly. Fabric's pre-damage callback
     * receives the amount by value, so a rune's amplification has nowhere to go; the adapter stashes the
     * delta here and applies it as follow-up damage once the original hit has landed.</p>
     */
    public static final class DeferredAmount {
        private static final ThreadLocal<DeferredAmount> PENDING = new ThreadLocal<>();

        private final float original;
        private float current;

        private DeferredAmount(final float original) {
            this.original = original;
            this.current = original;
        }

        /** Starts collecting a delta for the damage currently being resolved. */
        public static void begin(final float original) {
            PENDING.set(new DeferredAmount(original));
        }

        /** The delta to apply afterwards: positive is extra damage, negative is a miss to correct. */
        public static float take() {
            DeferredAmount frame = PENDING.get();
            PENDING.remove();
            if (frame == null) {
                return 0.0F;
            }
            return frame.current - frame.original;
        }

        /** The running total for this hit: the original amount plus every rune's adjustment. */
        public float total() {
            return current;
        }

        /** The frame for the hit being resolved, or null when no loader has opened one. */
        static DeferredAmount current() {
            return PENDING.get();
        }

        /** Called by the {@link DamageContext.Amount} of a read-only loader. */
        void set(final float value) {
            this.current = value;
        }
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
