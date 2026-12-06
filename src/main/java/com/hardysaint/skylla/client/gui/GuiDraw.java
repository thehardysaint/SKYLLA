package com.hardysaint.skylla.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Quaternionf;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Allocation-conscious 2D drawing primitives for SKYLLA's constellation UI.
 *
 * <p>Thick lines, arcs, and dashed curves are drawn as rotated {@link GuiGraphics#fill} quads
 * (per-vertex color, batched into a single {@code RenderType.gui()} pass). Tinted sprites flush around
 * {@code RenderSystem.setShaderColor} so batched vanilla blits can never inherit a stale tint.</p>
 */
public final class GuiDraw {
    private static final Quaternionf ROT_Z = new Quaternionf();
    private static final int WRAP_CACHE_LIMIT = 256;

    private record WrapKey(Component text, int width) {
    }

    private static final Map<WrapKey, List<FormattedCharSequence>> WRAP_CACHE =
            new LinkedHashMap<>(64, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<WrapKey, List<FormattedCharSequence>> eldest) {
                    return size() > WRAP_CACHE_LIMIT;
                }
            };

    private GuiDraw() {
    }

    /**
     * Runs {@code body} inside a scissor rectangle only when it has positive area; MC's scissor breaks
     * on zero/inverted rectangles. Safely restores unscissored state afterwards.
     */
    public static void withScissor(
            final GuiGraphics g,
            final int x0,
            final int y0,
            final int x1,
            final int y1,
            final Runnable body) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        g.enableScissor(x0, y0, x1, y1);
        try {
            body.run();
        } finally {
            g.disableScissor();
        }
    }

    public static boolean inside(
            final double mouseX, final double mouseY,
            final int x, final int y, final int w, final int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /**
     * Blits a white/grayscale mask texture tinted with ARGB at arbitrary pose scale.
     * Expects the caller's pose transform to position/scale the sprite; draws in {@code [0,size]²}.
     */
    public static void blitTintedLocal(
            final GuiGraphics g,
            final ResourceLocation texture,
            final float size,
            final int textureSize,
            final int argb) {
        if (size <= 0.01F || (argb >>> 24) == 0) {
            return;
        }
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(
                ((argb >> 16) & 0xFF) / 255.0F,
                ((argb >> 8) & 0xFF) / 255.0F,
                (argb & 0xFF) / 255.0F,
                ((argb >>> 24) & 0xFF) / 255.0F);
        g.blit(texture, 0, 0, (int) Math.max(1, Math.round(size)), (int) Math.max(1, Math.round(size)),
                0.0F, 0.0F, textureSize, textureSize, textureSize, textureSize);
        g.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws a centered radial glow sprite of diameter {@code diameter} (in current pose units). */
    public static void glow(
            final GuiGraphics g,
            final ResourceLocation texture,
            final int textureSize,
            final float centerX,
            final float centerY,
            final float diameter,
            final int argb) {
        if (diameter <= 0.05F || (argb >>> 24) == 0) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(centerX - diameter * 0.5F, centerY - diameter * 0.5F, 0.0F);
        float scale = diameter / textureSize;
        g.pose().scale(scale, scale, 1.0F);
        blitTintedLocal(g, texture, textureSize, textureSize, argb);
        g.pose().popPose();
    }

    /** Draws a centered radial soft glow (64x64 mask). */
    public static void softGlow(
            final GuiGraphics g, final float cx, final float cy, final float diameter, final int argb) {
        glow(g, RuneTheme.TEX_SOFT_GLOW, 64, cx, cy, diameter, argb);
    }

    /**
     * Zero-allocation thick line segment using a rotated unit-quad fill (per-vertex ARGB).
     * Coordinates and thickness are in current screen/pose space.
     */
    public static void thickLine(
            final GuiGraphics g,
            final float x0,
            final float y0,
            final float x1,
            final float y1,
            final float thickness,
            final int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.01F || thickness <= 0.01F || (color >>> 24) == 0) {
            return;
        }
        // Axis-aligned fast path avoids pose churn for horizontal/vertical lines.
        if (Math.abs(dy) < 0.01F) {
            float minX = Math.min(x0, x1);
            g.fill(Math.round(minX), Math.round(y0 - thickness * 0.5F),
                    Math.round(minX + len), Math.round(y0 + Math.max(1.0F, thickness * 0.5F)), color);
            return;
        }
        if (Math.abs(dx) < 0.01F) {
            float minY = Math.min(y0, y1);
            g.fill(Math.round(x0 - thickness * 0.5F), Math.round(minY),
                    Math.round(x0 + Math.max(1.0F, thickness * 0.5F)), Math.round(minY + len), color);
            return;
        }
        float angle = (float) Math.atan2(dy, dx);
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0.0F);
        g.pose().mulPose(ROT_Z.setAngleAxis(angle, 0.0F, 0.0F, 1.0F));
        g.pose().translate(0.0F, -thickness * 0.5F, 0.0F);
        g.pose().scale(len, thickness, 1.0F);
        g.fill(0, 0, 1, 1, color);
        g.pose().popPose();
    }

    public static void dashedLine(
            final GuiGraphics g,
            final float x0,
            final float y0,
            final float x1,
            final float y1,
            final float thickness,
            final float dash,
            final float gap,
            final float phase,
            final int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        float period = dash + gap;
        if (len < 0.01F || period <= 0.01F) {
            return;
        }
        float ux = dx / len;
        float uy = dy / len;
        float offset = ((phase % period) + period) % period;
        float t = -offset;
        while (t < len) {
            float s0 = Math.max(0.0F, t);
            float s1 = Math.min(len, t + dash);
            if (s1 > s0 + 0.2F) {
                thickLine(g, x0 + ux * s0, y0 + uy * s0, x0 + ux * s1, y0 + uy * s1, thickness, color);
            }
            t += period;
        }
    }

    /**
     * Samples a quadratic bezier curve with screen-space level of detail (more segments only when long
     * on screen). Returns the number of segments emitted.
     */
    public static int bezier(
            final GuiGraphics g,
            final float x0, final float y0,
            final float cx, final float cy,
            final float x1, final float y1,
            final float thickness,
            final int color,
            final boolean dashed,
            final float dashPhase) {
        float approxLen = (float) (Math.hypot(cx - x0, cy - y0) + Math.hypot(x1 - cx, y1 - cy));
        int segments = Math.max(4, Math.min(28, (int) Math.ceil(approxLen / 14.0F)));
        float px = x0;
        float py = y0;
        float dashAcc = dashPhase;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            float u = 1.0F - t;
            float qx = u * u * x0 + 2.0F * u * t * cx + t * t * x1;
            float qy = u * u * y0 + 2.0F * u * t * cy + t * t * y1;
            if (dashed) {
                dashedLine(g, px, py, qx, qy, thickness, 4.5F, 3.5F, -dashAcc, color);
                dashAcc += (float) Math.hypot(qx - px, qy - py);
            } else {
                thickLine(g, px, py, qx, qy, thickness, color);
            }
            px = qx;
            py = qy;
        }
        return segments;
    }

    /** Draws a circular/octagonal arc out of thick line chords (used for orbital rings & node frames). */
    public static void arc(
            final GuiGraphics g,
            final float cx,
            final float cy,
            final float radius,
            final double startRad,
            final double endRad,
            final int segments,
            final float thickness,
            final int color) {
        if (radius <= 0.5F || segments < 1) {
            return;
        }
        double step = (endRad - startRad) / segments;
        float px = (float) (cx + Math.cos(startRad) * radius);
        float py = (float) (cy + Math.sin(startRad) * radius);
        for (int i = 1; i <= segments; i++) {
            double a = startRad + step * i;
            float qx = (float) (cx + Math.cos(a) * radius);
            float qy = (float) (cy + Math.sin(a) * radius);
            thickLine(g, px, py, qx, qy, thickness, color);
            px = qx;
            py = qy;
        }
    }

    /** Octagonal ring whose vertices match the rune medallion octagon metric exactly. */
    public static void octagonOutline(
            final GuiGraphics g,
            final float cx,
            final float cy,
            final float radius,
            final float thickness,
            final int color) {
        float px = cx + radius;
        float py = cy;
        for (int k = 1; k <= 8; k++) {
            double a = k * Math.PI / 4.0D;
            float qx = (float) (cx + Math.cos(a) * radius);
            float qy = (float) (cy + Math.sin(a) * radius);
            thickLine(g, px, py, qx, qy, thickness, color);
            px = qx;
            py = qy;
        }
    }

    /** Filled octagon via horizontal bands (screen-space crisp backdrop/veil). */
    public static void octagonFill(
            final GuiGraphics g,
            final float cx,
            final float cy,
            final float radius,
            final int color) {
        if (radius < 1.0F) {
            return;
        }
        float cut = (float) (radius * (2.0D - Math.sqrt(2.0D)));
        int r = Math.round(radius);
        int c = Math.max(1, Math.min(r - 1, Math.round(cut)));
        int ix = Math.round(cx);
        int iy = Math.round(cy);
        g.fill(ix - r + c, iy - r, ix + r - c, iy + r, color);
        for (int row = 0; row < c; row++) {
            int half = r - c + row;
            g.fill(ix - half, iy - r + row, ix + half, iy - r + row + 1, color);
            g.fill(ix - half, iy + r - row - 1, ix + half, iy + r - row, color);
        }
    }

    public static void drawTrimmed(
            final GuiGraphics g,
            final Font font,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int color) {
        drawTrimmed(g, font, text, x, y, maxW, color, false);
    }

    public static void drawTrimmed(
            final GuiGraphics g,
            final Font font,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int color,
            final boolean shadow) {
        if (maxW <= 4) {
            return;
        }
        if (font.width(text) > maxW) {
            String trimmed = font.plainSubstrByWidth(text.getString(), Math.max(4, maxW - 6)) + "…";
            g.drawString(font, trimmed, x, y, color, shadow);
        } else {
            g.drawString(font, text, x, y, color, shadow);
        }
    }

    /** Cached word-wrap (bounded 256-entry LRU) so static inspector text is never re-split per frame. */
    public static List<FormattedCharSequence> wrapCached(
            final Font font, final Component text, final int maxWidth) {
        int w = Math.max(10, maxWidth);
        if (font.width(text) <= w) {
            return List.of(text.getVisualOrderText());
        }
        WrapKey key = new WrapKey(text, w);
        List<FormattedCharSequence> cached = WRAP_CACHE.get(key);
        if (cached == null) {
            cached = List.copyOf(font.split(text, w));
            WRAP_CACHE.put(key, cached);
        }
        return cached;
    }

    /** Draws wrapped lines clipped to {@code maxBottom}; returns next Y cursor. */
    public static int drawWrapped(
            final GuiGraphics g,
            final Font font,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int maxBottom,
            final int color) {
        List<FormattedCharSequence> lines = wrapCached(font, text, maxW);
        int cursorY = y;
        for (FormattedCharSequence line : lines) {
            if (cursorY + font.lineHeight > maxBottom) {
                break;
            }
            g.drawString(font, line, x, cursorY, color, false);
            cursorY += font.lineHeight + 2;
        }
        return cursorY;
    }

    /** Measures wrapped height in pixels without drawing. */
    public static int measureWrapped(final Font font, final Component text, final int maxW) {
        return wrapCached(font, text, maxW).size() * (font.lineHeight + 2);
    }

    public static void progressBar(
            final GuiGraphics g,
            final int x,
            final int y,
            final int w,
            final int h,
            final double fraction,
            final int fillColor,
            final int trackColor) {
        if (w <= 0 || h <= 0) {
            return;
        }
        g.fill(x, y, x + w, y + h, trackColor);
        double f = Double.isNaN(fraction) ? 0.0D : Math.max(0.0D, Math.min(1.0D, fraction));
        int filled = (int) Math.round(w * f);
        if (filled > 0) {
            g.fill(x, y, x + filled, y + h, fillColor);
        }
    }
}
