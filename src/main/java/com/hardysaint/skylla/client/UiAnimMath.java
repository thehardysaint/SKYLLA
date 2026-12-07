package com.hardysaint.skylla.client;

/**
 * Pure, frame-rate-independent UI animation math with zero {@code net.minecraft.client.*} imports so
 * every spring, easing, and partial-tick timer rule is verified headlessly in Forge GameTests.
 *
 * <p>All time steps are clamped to {@link #MAX_FRAME_DT_SECONDS} so alt-tab stalls, breakpoint pauses,
 * or window-drag stalls never teleport springs across the screen on resume.</p>
 */
public final class UiAnimMath {
    public static final double MAX_FRAME_DT_SECONDS = 0.1D;
    public static final float SNAP_EPSILON = 1.0E-4F;

    private UiAnimMath() {
    }

    /** Clamps any elapsed wall-clock delta into [0, 0.1] seconds; negative/NaN/Infinity become 0. */
    public static double clampDeltaSeconds(final double rawDtSeconds) {
        if (Double.isNaN(rawDtSeconds) || rawDtSeconds <= 0.0D) {
            return 0.0D;
        }
        return Math.min(MAX_FRAME_DT_SECONDS, rawDtSeconds);
    }

    /** Millisecond wall-clock delta in seconds, clamped to [0, 0.1]. */
    public static double deltaFromMillis(final long nowMs, final long lastMs) {
        if (lastMs <= 0L || nowMs <= lastMs) {
            return 0.0D;
        }
        return clampDeltaSeconds((nowMs - lastMs) / 1000.0D);
    }

    /** Monotonic nanosecond delta in seconds, clamped to [0, 0.1]. */
    public static double deltaFromNanos(final long nowNanos, final long lastNanos) {
        if (lastNanos <= 0L || nowNanos <= lastNanos) {
            return 0.0D;
        }
        return clampDeltaSeconds((nowNanos - lastNanos) / 1_000_000_000.0D);
    }

    /** Exponential damping toward {@code target} at decay {@code rate}; identical at 30/60/240 Hz. */
    public static float damp(final float current, final float target, final float rate, final double rawDtSeconds) {
        double dt = clampDeltaSeconds(rawDtSeconds);
        if (dt <= 0.0D) {
            return current;
        }
        float next = target + (current - target) * (float) Math.exp(-Math.max(0.0F, rate) * dt);
        return Math.abs(target - next) < SNAP_EPSILON ? target : next;
    }

    /**
     * Double-precision damping for 64-bit counters (Runic Coin balances / payouts &gt; 16.7M, where
     * {@code float} ULP exceeds 1.0 and a float roll-up would never snap or could overflow {@code Math.round}).
     */
    public static double damp(final double current, final double target, final double rate, final double rawDtSeconds) {
        double dt = clampDeltaSeconds(rawDtSeconds);
        if (dt <= 0.0D) {
            return current;
        }
        double next = target + (current - target) * Math.exp(-Math.max(0.0D, rate) * dt);
        return Math.abs(target - next) < 0.5D ? target : next;
    }

    /**
     * One exact step of a critically damped harmonic oscillator (no overshoot, unconditionally stable).
     * Returns the new position; writes the new velocity into {@code velocityHolder[0]}.
     *
     * @param omega natural angular frequency (rad/s): ~12 snappy hover, ~18 crisp button, ~9 weighty panel.
     */
    public static float springStep(
            final float position,
            final float velocity,
            final float target,
            final float omega,
            final double rawDtSeconds,
            final float[] velocityHolder) {
        double dt = clampDeltaSeconds(rawDtSeconds);
        if (dt <= 0.0D) {
            if (velocityHolder != null && velocityHolder.length > 0) {
                velocityHolder[0] = velocity;
            }
            return position;
        }
        float w = Math.max(0.001F, omega);
        if (w * dt > 40.0D) {
            if (velocityHolder != null && velocityHolder.length > 0) {
                velocityHolder[0] = 0.0F;
            }
            return target;
        }
        float x = position - target;
        float fdt = (float) dt;
        float exp = (float) Math.exp(-w * dt);
        float temp = (velocity + w * x) * fdt;
        float nextPos = target + (x + temp) * exp;
        float nextVel = (velocity - temp * w) * exp;
        if (Math.abs(nextPos - target) < SNAP_EPSILON && Math.abs(nextVel) < SNAP_EPSILON) {
            nextPos = target;
            nextVel = 0.0F;
        }
        if (velocityHolder != null && velocityHolder.length > 0) {
            velocityHolder[0] = nextVel;
        }
        return nextPos;
    }

    /** Allocation-free mutable critically damped spring for per-widget/per-node visual state. */
    public static final class Spring {
        private float value;
        private float velocity;

        public Spring(final float initial) {
            this.value = initial;
        }

        public float value() {
            return value;
        }

        public float velocity() {
            return velocity;
        }

        public void snap(final float target) {
            this.value = target;
            this.velocity = 0.0F;
        }

        public float step(final float target, final float omega, final double rawDtSeconds) {
            double dt = clampDeltaSeconds(rawDtSeconds);
            if (dt <= 0.0D) {
                return value;
            }
            float w = Math.max(0.001F, omega);
            if (w * dt > 40.0D) {
                snap(target);
                return value;
            }
            float x = value - target;
            float fdt = (float) dt;
            float exp = (float) Math.exp(-w * dt);
            float temp = (velocity + w * x) * fdt;
            value = target + (x + temp) * exp;
            velocity = (velocity - temp * w) * exp;
            if (Math.abs(value - target) < SNAP_EPSILON && Math.abs(velocity) < SNAP_EPSILON) {
                value = target;
                velocity = 0.0F;
            }
            return value;
        }

        public boolean isSettled(final float target) {
            return Math.abs(value - target) < SNAP_EPSILON && Math.abs(velocity) < SNAP_EPSILON;
        }

        /**
         * True once {@link #step} (or {@link #snap}) has converged and zeroed residual velocity.
         * Call after {@link #step} for the current frame.
         */
        public boolean isSettled() {
            return velocity == 0.0F;
        }
    }

    public static float clamp01(final float t) {
        return Float.isNaN(t) || t <= 0.0F ? 0.0F : Math.min(1.0F, t);
    }

    public static double clamp01(final double t) {
        return Double.isNaN(t) || t <= 0.0D ? 0.0D : Math.min(1.0D, t);
    }

    public static float easeOutCubic(final float t) {
        float u = 1.0F - clamp01(t);
        return 1.0F - u * u * u;
    }

    public static float easeInCubic(final float t) {
        float c = clamp01(t);
        return c * c * c;
    }

    public static float easeInOutCubic(final float t) {
        float c = clamp01(t);
        return c < 0.5F ? 4.0F * c * c * c : 1.0F - (float) Math.pow(-2.0F * c + 2.0F, 3.0D) * 0.5F;
    }

    public static float smoothStep(final float t) {
        float c = clamp01(t);
        return c * c * (3.0F - 2.0F * c);
    }

    /** Gentle overshoot (~8%) used for toast/popover/ready-badge arrivals without rubber-banding. */
    public static float easeOutBack(final float t) {
        float c = clamp01(t);
        if (c <= 0.0F) return 0.0F;
        if (c >= 1.0F) return 1.0F;
        float s = 1.35F;
        float u = c - 1.0F;
        return 1.0F + (s + 1.0F) * u * u * u + s * u * u;
    }

    /**
     * Smooth continuous remaining ticks for HUD bars/sweeps. Subtracts partial tick while unpaused,
     * clamped so the final frame before zero stays above zero (never displays 0.0s prematurely).
     */
    public static double smoothRemainingTicks(
            final long remainingTicks, final float partialTick, final boolean paused) {
        if (remainingTicks <= 0L) {
            return 0.0D;
        }
        if (paused) {
            return remainingTicks;
        }
        double pt = clamp01(partialTick);
        return Math.max(1.0E-4D, remainingTicks - pt);
    }

    /**
     * Staggered entrance progress in [0, 1] for item {@code index} given elapsed ms since trigger.
     */
    public static float staggerProgress(
            final long elapsedMs, final int index, final long staggerMs, final long durationMs) {
        if (durationMs <= 0L) {
            return 1.0F;
        }
        long local = elapsedMs - Math.max(0L, index * Math.max(0L, staggerMs));
        return clamp01((float) local / (float) durationMs);
    }
}
