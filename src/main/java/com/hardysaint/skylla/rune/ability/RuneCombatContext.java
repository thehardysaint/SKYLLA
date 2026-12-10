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
     * receives the amount by value, so a rune's amplification has nowhere to go: the adapter stashes the
     * difference here and applies it as follow-up damage later.</p>
     *
     * <p>A queue rather than a thread-local, because the follow-up is not necessarily on the same tick as
     * the hit -- Fabric has no after-damage event in 1.20.1 -- so a second hit must not overwrite a pending
     * one.</p>
     */
    public static final class DeferredAmount {
        /** One pending adjustment: the entity that should take it and how much. */
        public record Pending(net.minecraft.world.entity.LivingEntity target, float delta) {
        }

        private static final java.util.concurrent.ConcurrentLinkedQueue<Pending> PENDING =
                new java.util.concurrent.ConcurrentLinkedQueue<>();
        private static final ThreadLocal<float[]> FRAME = new ThreadLocal<>();
        private static final ThreadLocal<net.minecraft.world.entity.LivingEntity> VICTIM = new ThreadLocal<>();

        /** Opens a frame for the hit being resolved on this thread. */
        public static void begin(final float original, final net.minecraft.world.entity.LivingEntity victim) {
            FRAME.set(new float[]{original});
            VICTIM.set(victim);
        }

        /** The running total for this hit, or the original amount when no frame is open. */
        public static float total(final float fallback) {
            float[] frame = FRAME.get();
            return frame == null ? fallback : frame[0];
        }

        /** Records the intended total, queueing the difference if it differs from what was reported. */
        public static void record(final float value) {
            float[] frame = FRAME.get();
            net.minecraft.world.entity.LivingEntity victim = VICTIM.get();
            if (frame == null || victim == null) {
                return;
            }
            float delta = value - frame[0];
            if (delta != 0.0F) {
                PENDING.add(new Pending(victim, delta));
                frame[0] = value;
            }
        }

        /** Closes the frame for the current hit. */
        public static void end() {
            FRAME.remove();
            VICTIM.remove();
        }

        /** Takes one pending adjustment, or null when nothing is queued. */
        public static Pending drain() {
            return PENDING.poll();
        }

        /** Drops everything queued; used when a server stops. */
        public static void clearAll() {
            PENDING.clear();
            FRAME.remove();
            VICTIM.remove();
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
