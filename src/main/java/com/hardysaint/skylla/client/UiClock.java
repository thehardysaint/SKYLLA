package com.hardysaint.skylla.client;

import com.hardysaint.skylla.config.SkyllaClientConfig;
import net.minecraft.Util;

/**
 * Render-thread UI animation clock driven by real wall-clock frame delta (not 20 Hz game ticks).
 *
 * <p>Advances once per rendered GUI/HUD frame via {@code RenderGuiEvent.Pre} / {@code ScreenEvent.Render.Pre}.
 * {@link #dt()} returns a large step when Reduced Motion is enabled so every spring snaps instantly to
 * its target, while {@link #timeSec()} freezes ambient drift/orbits without the 100-second modulo jump
 * that {@code Util.getMillis() % 100_000L} previously caused.</p>
 */
public final class UiClock {
    private static long lastFrameNanos;
    private static double frameDt;
    private static double animTimeSec;

    private UiClock() {
    }

    public static void onFrameStart() {
        long now = Util.getNanos();
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            frameDt = 1.0D / 60.0D;
            return;
        }
        // Ignore duplicate bus notifications inside the same rendered frame (<0.2 ms apart).
        if (now - lastFrameNanos < 200_000L) {
            return;
        }
        frameDt = UiAnimMath.deltaFromNanos(now, lastFrameNanos);
        lastFrameNanos = now;
        if (!SkyllaClientConfig.reducedMotion()) {
            animTimeSec += frameDt;
        }
    }

    /** Clamped frame delta in seconds (or 1.0 when Reduced Motion requests instant settling). */
    public static double dt() {
        return SkyllaClientConfig.reducedMotion() ? 1.0D : frameDt;
    }

    /** Raw clamped wall-clock delta regardless of Reduced Motion (for camera 1:1 input math). */
    public static double rawDt() {
        return frameDt;
    }

    /** Continuous ambient animation seconds; frozen under Reduced Motion. */
    public static float timeSec() {
        return (float) timeSecDouble();
    }

    /** Double-precision ambient clock for {@code AtmosphereMath} rotations (no float drift over hours). */
    public static double timeSecDouble() {
        return SkyllaClientConfig.reducedMotion() ? 0.0D : animTimeSec;
    }

    public static void reset() {
        lastFrameNanos = 0L;
        frameDt = 0.0D;
    }
}
