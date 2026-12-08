package com.hardysaint.skylla.client;

/**
 * Pure GUI-scissor geometry shared by {@code GuiDraw.withScissor} and headless GameTests.
 *
 * <p>Callers pass rectangles in local GUI space while {@code GuiGraphics.pose()} may carry an entrance
 * translation ({@code contentDy} / {@code slideDy}), HUD scale, or another mod's affine transform.
 * Transforming all four corners by the 2D affine part of the current pose and rounding outward
 * ({@code floor} min, {@code ceil} max) guarantees the scissor box never clips a visible edge pixel,
 * while clamping to {@code [0, maxW] x [0, maxH]} keeps every emitted coordinate non-negative and
 * overflow-free.</p>
 *
 * <p>Contains no Minecraft or client imports so edge cases (NaN/Infinity, inverted rects, extreme ints,
 * negative scale, rotation, nested intersection) are verified on the dedicated GameTest server.</p>
 */
public final class ScissorMath {
    private ScissorMath() {
    }

    /**
     * Computes the outward-rounded, window-clamped GUI scissor box for local rect
     * {@code [x0,x1] x [y0,y1]} under JOML column-major 2D affine pose coefficients:
     * {@code sx = m00*x + m10*y + m30}, {@code sy = m01*x + m11*y + m31} (z = 0).
     *
     * <p>Writes {@code [left, top, right, bottom]} into {@code out4} (normalized even when empty).
     * Returns {@code false} for empty/inverted-after-clamp rects, non-positive window bounds, or any
     * non-finite input — callers must skip drawing rather than enable a degenerate GL scissor box.</p>
     */
    public static boolean transformedBounds(
            final double x0, final double y0, final double x1, final double y1,
            final double m00, final double m01,
            final double m10, final double m11,
            final double m30, final double m31,
            final int maxW, final int maxH,
            final int[] out4) {
        if (out4 == null || out4.length < 4) {
            throw new IllegalArgumentException("out4 must hold at least 4 ints");
        }
        if (maxW <= 0 || maxH <= 0
                || !Double.isFinite(x0) || !Double.isFinite(y0)
                || !Double.isFinite(x1) || !Double.isFinite(y1)
                || !Double.isFinite(m00) || !Double.isFinite(m01)
                || !Double.isFinite(m10) || !Double.isFinite(m11)
                || !Double.isFinite(m30) || !Double.isFinite(m31)) {
            clear(out4);
            return false;
        }
        double lx = Math.min(x0, x1);
        double rx = Math.max(x0, x1);
        double ty = Math.min(y0, y1);
        double by = Math.max(y0, y1);
        if (!(rx - lx > 0.0D) || !(by - ty > 0.0D)) {
            clear(out4);
            return false;
        }

        double sx0 = m00 * lx + m10 * ty + m30;
        double sy0 = m01 * lx + m11 * ty + m31;
        double sx1 = m00 * lx + m10 * by + m30;
        double sy1 = m01 * lx + m11 * by + m31;
        double sx2 = m00 * rx + m10 * by + m30;
        double sy2 = m01 * rx + m11 * by + m31;
        double sx3 = m00 * rx + m10 * ty + m30;
        double sy3 = m01 * rx + m11 * ty + m31;
        if (!Double.isFinite(sx0) || !Double.isFinite(sy0)
                || !Double.isFinite(sx1) || !Double.isFinite(sy1)
                || !Double.isFinite(sx2) || !Double.isFinite(sy2)
                || !Double.isFinite(sx3) || !Double.isFinite(sy3)) {
            clear(out4);
            return false;
        }

        double minX = Math.min(Math.min(sx0, sx1), Math.min(sx2, sx3));
        double maxX = Math.max(Math.max(sx0, sx1), Math.max(sx2, sx3));
        double minY = Math.min(Math.min(sy0, sy1), Math.min(sy2, sy3));
        double maxY = Math.max(Math.max(sy0, sy1), Math.max(sy2, sy3));

        int left = clampFloor(minX, maxW);
        int right = clampCeil(maxX, maxW);
        int top = clampFloor(minY, maxH);
        int bottom = clampCeil(maxY, maxH);
        out4[0] = left;
        out4[1] = top;
        out4[2] = right;
        out4[3] = bottom;
        return right > left && bottom > top;
    }

    /** Identity-pose convenience overload (same outward rounding & window clamp). */
    public static boolean bounds(
            final double x0, final double y0, final double x1, final double y1,
            final int maxW, final int maxH, final int[] out4) {
        return transformedBounds(x0, y0, x1, y1,
                1.0D, 0.0D, 0.0D, 1.0D, 0.0D, 0.0D, maxW, maxH, out4);
    }

    /**
     * Intersects {@code rect4} ({@code [left, top, right, bottom]}) with a parent box in place.
     * Always writes a normalized box; returns {@code false} when the intersection has no positive area.
     * Uses only min/max comparisons (never coordinate sums/differences) so even extreme ints cannot overflow.
     */
    public static boolean intersectInPlace(
            final int[] rect4, final int px0, final int py0, final int px1, final int py1) {
        if (rect4 == null || rect4.length < 4) {
            throw new IllegalArgumentException("rect4 must hold at least 4 ints");
        }
        int left = Math.max(Math.min(rect4[0], rect4[2]), Math.min(px0, px1));
        int top = Math.max(Math.min(rect4[1], rect4[3]), Math.min(py0, py1));
        int right = Math.min(Math.max(rect4[0], rect4[2]), Math.max(px0, px1));
        int bottom = Math.min(Math.max(rect4[1], rect4[3]), Math.max(py0, py1));
        rect4[0] = left;
        rect4[1] = top;
        rect4[2] = Math.max(left, right);
        rect4[3] = Math.max(top, bottom);
        return right > left && bottom > top;
    }

    private static int clampFloor(final double value, final int hi) {
        if (value <= 0.0D) {
            return 0;
        }
        if (value >= hi) {
            return hi;
        }
        return (int) Math.floor(value);
    }

    private static int clampCeil(final double value, final int hi) {
        if (value <= 0.0D) {
            return 0;
        }
        if (value >= hi) {
            return hi;
        }
        return (int) Math.ceil(value);
    }

    private static void clear(final int[] out4) {
        out4[0] = 0;
        out4[1] = 0;
        out4[2] = 0;
        out4[3] = 0;
    }
}
