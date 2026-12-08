package com.hardysaint.skylla.rune.tree;

import net.minecraft.resources.ResourceLocation;

/**
 * Immutable quadratic-bezier connection between two resolved skill-tree nodes.
 * Endpoints are pre-trimmed to the node borders and carry a cached bounding box so the renderer can
 * cull off-screen edges in O(1) and sample points without per-frame map lookups or allocations.
 */
public record SkillTreeEdge(
        ResourceLocation fromId,
        ResourceLocation toId,
        Style style,
        double x0,
        double y0,
        double ctrlX,
        double ctrlY,
        double x1,
        double y1
) {
    public enum Style {
        /** Runic Nexus → category sigil hub. */
        TRUNK,
        /** Prerequisite chain within/between runes and hubs. */
        BRANCH,
        /** Mythical V inner constellation crown linking keystone nodes. */
        ASCENSION,
        /** v0.3.0 Relic VI category triads & Transcendent VII outer firmament web (cosmetic, non-DAG). */
        CONVERGENCE
    }

    public double pointX(final double t) {
        double u = 1.0D - t;
        return u * u * x0 + 2.0D * u * t * ctrlX + t * t * x1;
    }

    public double pointY(final double t) {
        double u = 1.0D - t;
        return u * u * y0 + 2.0D * u * t * ctrlY + t * t * y1;
    }

    public double minX() {
        return Math.min(Math.min(x0, x1), ctrlX);
    }

    public double maxX() {
        return Math.max(Math.max(x0, x1), ctrlX);
    }

    public double minY() {
        return Math.min(Math.min(y0, y1), ctrlY);
    }

    public double maxY() {
        return Math.max(Math.max(y0, y1), ctrlY);
    }

    public boolean intersectsViewport(
            final double minX, final double minY, final double maxX, final double maxY, final double pad) {
        return maxX() + pad >= minX && minX() - pad <= maxX
                && maxY() + pad >= minY && minY() - pad <= maxY;
    }

    /**
     * Builds a border-trimmed outward-bowing quadratic curve between two nodes.
     * The bow faces away from the origin so constellation branches fan out organically.
     */
    public static SkillTreeEdge between(final SkillTreeNode from, final SkillTreeNode to, final Style style) {
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double dist = Math.hypot(dx, dy);
        if (dist < 1.0E-6D) {
            dx = 1.0D;
            dy = 0.0D;
            dist = 1.0D;
        }
        double ux = dx / dist;
        double uy = dy / dist;
        double midX = (from.x() + to.x()) * 0.5D;
        double midY = (from.y() + to.y()) * 0.5D;
        // Perpendicular (-uy, ux); pick sign so the curve bows away from (0,0).
        double perpX = -uy;
        double perpY = ux;
        double outwardDot = midX * perpX + midY * perpY;
        double sign = outwardDot < -1.0E-6D ? -1.0D : 1.0D;
        if (Math.abs(outwardDot) <= 1.0E-6D && ((from.id().hashCode() ^ to.id().hashCode()) & 1) != 0) {
            sign = -1.0D;
        }
        double bendRatio = switch (style) {
            case CONVERGENCE -> 0.26D;
            case ASCENSION -> 0.22D;
            case TRUNK -> 0.08D;
            case BRANCH -> 0.13D;
        };
        double bend = Math.min(110.0D, dist * bendRatio) * sign;
        double cx = midX + perpX * bend;
        double cy = midY + perpY * bend;

        double startPad = from.radius() + (from.kind() == SkillTreeNode.Kind.NEXUS ? 4.0D : 2.0D);
        double endPad = to.radius() + 3.0D;
        double sx = from.x() + ux * Math.min(startPad, dist * 0.4D);
        double sy = from.y() + uy * Math.min(startPad, dist * 0.4D);
        double ex = to.x() - ux * Math.min(endPad, dist * 0.4D);
        double ey = to.y() - uy * Math.min(endPad, dist * 0.4D);
        return new SkillTreeEdge(from.id(), to.id(), style, sx, sy, cx, cy, ex, ey);
    }
}
