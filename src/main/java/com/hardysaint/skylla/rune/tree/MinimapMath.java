package com.hardysaint.skylla.rune.tree;

/**
 * Pure mapping between constellation world coordinates and the corner minimap, including the
 * camera viewport rectangle. Tested headlessly in GameTests.
 */
public final class MinimapMath {
    private MinimapMath() {
    }

    public static double scaleFor(
            final SkillTreeGraph.Bounds bounds, final int mapW, final int mapH, final int pad) {
        double usableW = Math.max(1.0D, mapW - 2.0D * pad);
        double usableH = Math.max(1.0D, mapH - 2.0D * pad);
        return Math.max(1.0E-4D, Math.min(usableW / bounds.width(), usableH / bounds.height()));
    }

    public static double worldToMapX(
            final double worldX, final SkillTreeGraph.Bounds bounds, final double mapCenterX, final double scale) {
        return mapCenterX + (worldX - bounds.centerX()) * scale;
    }

    public static double worldToMapY(
            final double worldY, final SkillTreeGraph.Bounds bounds, final double mapCenterY, final double scale) {
        return mapCenterY + (worldY - bounds.centerY()) * scale;
    }

    public static double mapToWorldX(
            final double mapX, final SkillTreeGraph.Bounds bounds, final double mapCenterX, final double scale) {
        return bounds.centerX() + (mapX - mapCenterX) / Math.max(1.0E-6D, scale);
    }

    public static double mapToWorldY(
            final double mapY, final SkillTreeGraph.Bounds bounds, final double mapCenterY, final double scale) {
        return bounds.centerY() + (mapY - mapCenterY) / Math.max(1.0E-6D, scale);
    }

    /** Visible world-space half extents at the current zoom. */
    public static double viewportWorldWidth(final int viewportW, final double zoom) {
        return Math.max(1.0D, viewportW) / TreeCamera.clampZoom(zoom);
    }

    public static double viewportWorldHeight(final int viewportH, final double zoom) {
        return Math.max(1.0D, viewportH) / TreeCamera.clampZoom(zoom);
    }
}
