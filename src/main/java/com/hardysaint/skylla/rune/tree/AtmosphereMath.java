package com.hardysaint.skylla.rune.tree;

/**
 * Pure deterministic math for the constellation's abyssal atmosphere: parallax nebula veils, drifting
 * dust motes, streaming edge comets, counter-rotating keystone coronae, and Nexus shockwave rings.
 *
 * <p>No {@code net.minecraft.client.*} imports: every placement rule is pure integer/float math on a
 * world-space lattice so panning or zooming never shimmers, allocates, or pops between frames.</p>
 */
public final class AtmosphereMath {
    /** World-space lattice pitch for large background nebula veils. */
    public static final int NEBULA_CELL = 1_250;
    /** Foreground astral dust mote lattice pitch. */
    public static final int DUST_CELL = 190;

    /**
     * Curated eldritch nebula tints (RGB): void indigo, abyssal violet, blood nebula, spectral teal,
     * eldritch rose, cold starlight. Kept dark-saturated so text & icons stay high-contrast above them.
     */
    private static final int[] NEBULA_PALETTE = {
            0x3B2A6E,
            0x542B78,
            0x6E2342,
            0x1F4E5E,
            0x5E2A5A,
            0x253B70,
            0x47215E,
            0x214A48
    };

    /** Parallax factors from deepest void to foreground dust. */
    public static final float[] PARALLAX_DEPTHS = {0.08F, 0.18F, 0.34F, 0.72F};

    private AtmosphereMath() {
    }

    public static int nebulaColor(final int cellX, final int cellY, final long salt) {
        int h = StarfieldMath.hashCell(cellX, cellY, salt);
        return NEBULA_PALETTE[(h >>> 4) & (NEBULA_PALETTE.length - 1)];
    }

    /** Screen offset of a parallax plane for a camera world position. */
    public static double parallaxOffset(
            final double cameraCoord, final double zoom, final float depth, final double viewportCenter) {
        return viewportCenter - cameraCoord * zoom * depth;
    }

    /** First integer lattice cell intersecting {@code minScreen}; clamped to avoid int overflow at extremes. */
    public static int firstCell(final double minScreen, final double offset, final int cellSize) {
        double v = Math.floor((minScreen - offset) / cellSize);
        if (v < -1_000_000.0D) return -1_000_000;
        if (v > 1_000_000.0D) return 1_000_000;
        return (int) v;
    }

    /** Upper bound (inclusive) lattice cell intersecting {@code maxScreen}, capped at maxCells past first. */
    public static int lastCell(
            final double maxScreen, final double offset, final int cellSize,
            final int firstCell, final int maxCells) {
        double v = Math.ceil((maxScreen - offset) / cellSize);
        long last = (long) Math.max(firstCell, Math.min((long) firstCell + maxCells, (long) v));
        return (int) Math.min(Integer.MAX_VALUE, last);
    }

    /**
     * Cells past {@code firstCell} needed to cover {@code viewportPx} with screen-space pitch
     * {@code cellPx} (one spare cell covers fractional origin + drift overhang), hard-capped so
     * extreme window sizes or tiny zoom never emit large batches of fully clipped glow quads.
     */
    public static int latticeCellSpan(
            final double viewportPx, final double cellPx, final int hardMaxCellsPastFirst) {
        int cap = Math.max(0, hardMaxCellsPastFirst);
        if (!(viewportPx > 0.0D) || Double.isNaN(viewportPx)) {
            return 0;
        }
        double pitch = Double.isNaN(cellPx) ? 1.0D : Math.max(1.0D, cellPx);
        double needed = Math.ceil(viewportPx / pitch) + 1.0D;
        if (needed >= cap) {
            return cap;
        }
        return Math.max(0, (int) needed);
    }

    /** True when a screen-space circle can contribute at least one pixel inside {@code [x0,x1]x[y0,y1]}. */
    public static boolean circleIntersectsRect(
            final float cx, final float cy, final float radius,
            final float x0, final float y0, final float x1, final float y1) {
        if (!(radius > 0.0F) || Float.isNaN(cx) || Float.isNaN(cy)
                || Float.isNaN(x0) || Float.isNaN(y0) || Float.isNaN(x1) || Float.isNaN(y1)) {
            return false;
        }
        float minX = Math.min(x0, x1);
        float maxX = Math.max(x0, x1);
        float minY = Math.min(y0, y1);
        float maxY = Math.max(y0, y1);
        if (maxX < minX || maxY < minY) {
            return false;
        }
        double nearestX = Math.max(minX, Math.min(maxX, cx));
        double nearestY = Math.max(minY, Math.min(maxY, cy));
        double dx = cx - nearestX;
        double dy = cy - nearestY;
        return dx * dx + dy * dy < (double) radius * (double) radius;
    }

    /**
     * Conservative visibility test for centered glow quads without rescaling texture UVs: unrotated
     * squares use half-diameter; rotated squares use the circumscribed corner radius ({@code d / sqrt(2)})
     * so a visible corner is never culled regardless of rotation angle, while fully off-screen halos,
     * pulse waves, and veils are skipped before vertex emission.
     */
    public static boolean glowIntersectsRect(
            final float cx, final float cy, final float diameter, final boolean rotated,
            final float x0, final float y0, final float x1, final float y1) {
        if (!(diameter > 0.0F)) {
            return false;
        }
        // +0.5 px guard band absorbs float rounding on d/sqrt(2) without keeping off-screen quads alive.
        float radius = (rotated ? diameter * 0.7071068F : diameter * 0.5F) + 0.5F;
        return circleIntersectsRect(cx, cy, radius, x0, y0, x1, y1);
    }

    /** Drifting nebula center on screen from its integer lattice coordinate (stable + slow drift). */
    public static float nebulaCenter(
            final int cell, final double offset, final float unitPos,
            final double driftCosOrSin, final float driftAmplitude) {
        return (float) (offset + cell * (double) NEBULA_CELL
                + (0.15D + unitPos * 0.70D) * NEBULA_CELL + driftCosOrSin * driftAmplitude);
    }

    /** Smooth breathing wave in [0, 1]. */
    public static float breath(final double timeSec, final double speed, final double phase) {
        return 0.5F + 0.5F * (float) Math.sin(timeSec * speed + phase);
    }

    /** Wrapped angle in [-PI, PI) for rotating halos/coronae so long sessions never lose float precision. */
    public static double wrappedAngle(final double timeSec, final double speed, final double phase) {
        double twoPi = Math.PI * 2.0D;
        double raw = (timeSec * speed + phase) % twoPi;
        if (raw >= Math.PI) raw -= twoPi;
        if (raw < -Math.PI) raw += twoPi;
        return raw;
    }

    /** Deterministic phase offset [0, 2*PI) from a stable integer node/edge salt. */
    public static double saltPhase(final int salt) {
        long h = salt * 0x9E3779B97F4A7C15L;
        h ^= h >>> 31;
        return ((h >>> 11) & 0xFFFFL) / 65536.0D * (Math.PI * 2.0D);
    }

    /** Comet head position along an edge in [0, 1). */
    public static double cometHeadT(final double timeSec, final double speed, final double phase) {
        double t = (timeSec * speed + phase) % 1.0D;
        return t < 0.0D ? t + 1.0D : t;
    }

    /**
     * Tail sample position clamped to [0, 1]. {@code trailIndex} 0 is the head, {@code trailCount - 1}
     * is the tail tip; tail fades out naturally near t=0 and fades in near t=1.
     */
    public static double cometTailT(
            final double headT, final int trailIndex, final int trailCount, final double tailFraction) {
        if (trailIndex <= 0 || trailCount <= 1) {
            return UiClamp.unit(headT);
        }
        double frac = (double) Math.min(trailIndex, trailCount - 1) / (double) (trailCount - 1);
        return UiClamp.unit(headT - frac * tailFraction);
    }

    /** Visibility envelope for a comet near path endpoints (smooth fade in/out, no pop at t=0/1). */
    public static float cometEnvelope(final double headT) {
        double t = UiClamp.unit(headT);
        double fadeIn = Math.min(1.0D, t / 0.10D);
        double fadeOut = Math.min(1.0D, (1.0D - t) / 0.10D);
        return (float) (fadeIn * fadeOut);
    }

    /**
     * Expanding Nexus ley-line pulse: returns radius fraction in [0, 1); alpha envelope fades in over
     * the first 12% and out over the final 45% so the wave never pops at the outer rim.
     */
    public static float pulseWaveFraction(final double timeSec, final double periodSec, final double phase) {
        if (periodSec <= 0.0D) {
            return 1.0F;
        }
        double f = ((timeSec / periodSec + phase) % 1.0D + 1.0D) % 1.0D;
        return (float) f;
    }

    public static float pulseWaveAlpha(final float fraction) {
        float f = UiClamp.unit(fraction);
        float in = Math.min(1.0F, f / 0.12F);
        float out = f <= 0.55F ? 1.0F : Math.max(0.0F, (1.0F - f) / 0.45F);
        return in * out;
    }

    /** Eased radius curve (accelerating expansion) for Nexus pulse rings. */
    public static float pulseWaveRadius(final float fraction, final float innerRadius, final float outerRadius) {
        float f = UiClamp.unit(fraction);
        float eased = 1.0F - (1.0F - f) * (1.0F - f);
        return innerRadius + (outerRadius - innerRadius) * eased;
    }

    /** Small shared clamp so this package has zero dependency on client classes. */
    static final class UiClamp {
        private UiClamp() {
        }

        static double unit(final double v) {
            return Double.isNaN(v) || v <= 0.0D ? 0.0D : Math.min(1.0D, v);
        }

        static float unit(final float v) {
            return Float.isNaN(v) || v <= 0.0F ? 0.0F : Math.min(1.0F, v);
        }
    }
}
