package com.hardysaint.skylla.rune.tree;

/**
 * Pure infinite-canvas background helpers: adaptive grid LOD (prevents sub-pixel moiré when zoomed out)
 * and deterministic integer-lattice hashing so parallax stars stay stable in world space while panning.
 */
public final class StarfieldMath {
    public static final int BASE_GRID_STEP = 32;

    private StarfieldMath() {
    }

    /**
     * Smallest power-of-two multiple of {@link #BASE_GRID_STEP} whose on-screen pitch is at least 18px.
     * Minor lines render at this step; major lines at {@code step * 4}.
     */
    public static int minorGridStep(final double zoom) {
        double z = TreeCamera.clampZoom(zoom);
        int step = BASE_GRID_STEP;
        while (step * z < 18.0D && step < 1024) {
            step *= 2;
        }
        return step;
    }

    public static int majorGridStep(final double zoom) {
        return minorGridStep(zoom) * 4;
    }

    /** Fast deterministic 2D integer hash → unsigned 32-bit int. Stable across JVMs and restarts. */
    public static int hashCell(final int cellX, final int cellY, final long seed) {
        long h = (long) cellX * 0x8DA6B343L ^ (long) cellY * 0xD8163841L ^ seed * 0xCB1AB31FL;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (int) h;
    }

    /** Deterministic unit float [0, 1) from a cell coordinate pair + stream salt. */
    public static float unit(final int cellX, final int cellY, final long salt) {
        return (hashCell(cellX, cellY, salt) >>> 8) / 16_777_216.0F;
    }
}
