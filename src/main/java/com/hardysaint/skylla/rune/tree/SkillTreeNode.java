package com.hardysaint.skylla.rune.tree;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;

/**
 * Immutable, client-agnostic node in the SKYLLA constellation skill tree.
 * Coordinates are in world units around the Runic Nexus at {@code (0, 0)}.
 */
public record SkillTreeNode(
        ResourceLocation id,
        Kind kind,
        double x,
        double y,
        int radius,
        int accentColor,
        @Nullable ResourceLocation runeId,
        @Nullable ResourceLocation categoryId,
        boolean keystone
) {
    public enum Kind {
        NEXUS,
        CATEGORY,
        RUNE
    }

    public SkillTreeNode {
        accentColor &= 0xFFFFFF;
        if (radius <= 0) {
            throw new IllegalArgumentException("Node radius must be > 0 for " + id);
        }
    }

    public boolean contains(final double worldX, final double worldY, final double slack) {
        double r = radius + Math.max(0.0D, slack);
        double dx = worldX - x;
        double dy = worldY - y;
        return dx * dx + dy * dy <= r * r;
    }

    public boolean intersectsViewport(
            final double minX, final double minY, final double maxX, final double maxY, final double pad) {
        double r = radius + pad;
        return x + r >= minX && x - r <= maxX && y + r >= minY && y - r <= maxY;
    }
}
