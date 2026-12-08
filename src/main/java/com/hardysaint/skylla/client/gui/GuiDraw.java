package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.HudStatusMath;
import com.hardysaint.skylla.client.ScissorMath;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Allocation-free, batch-friendly 2D drawing primitives for SKYLLA's constellation UI and HUD.
 *
 * <p>Every primitive writes per-vertex ARGB directly into {@link GuiGraphics#bufferSource()}:
 * solid lines/fills share {@code RenderType.gui()}, sprites share memoized {@code POSITION_COLOR_TEX}
 * render types ({@link SkyllaRenderTypes}). There are ZERO {@code RenderSystem.setShaderColor} calls,
 * ZERO per-sprite flushes, and ZERO per-segment {@code PoseStack} rotations.</p>
 */
public final class GuiDraw {
    private static final int WRAP_CACHE_LIMIT = 512;
    private static final int TRIM_CACHE_LIMIT = 512;
    private static final int TRIG_BITS = 8;
    private static final int TRIG_SIZE = 1 << TRIG_BITS;
    private static final double TWO_PI = Math.PI * 2.0D;
    private static final float[] SIN_TABLE = new float[TRIG_SIZE + 1];
    private static final float[] COS_TABLE = new float[TRIG_SIZE + 1];
    private static final float[] OCT_X = new float[8];
    private static final float[] OCT_Y = new float[8];
    private static final float OCT_CUT_RATIO = (float) (2.0D - Math.sqrt(2.0D));

    static {
        for (int i = 0; i <= TRIG_SIZE; i++) {
            double a = i * TWO_PI / TRIG_SIZE;
            SIN_TABLE[i] = (float) Math.sin(a);
            COS_TABLE[i] = (float) Math.cos(a);
        }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0D;
            OCT_X[k] = (float) Math.cos(a);
            OCT_Y[k] = (float) Math.sin(a);
        }
    }

    private record WrapKey(Component text, int width) {
    }

    private record TrimKey(String text, int width) {
    }

    private static final Map<WrapKey, List<FormattedCharSequence>> WRAP_CACHE =
            new LinkedHashMap<>(128, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<WrapKey, List<FormattedCharSequence>> eldest) {
                    return size() > WRAP_CACHE_LIMIT;
                }
            };

    private static final Map<TrimKey, String> TRIM_CACHE =
            new LinkedHashMap<>(128, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<TrimKey, String> eldest) {
                    return size() > TRIM_CACHE_LIMIT;
                }
            };

    // Scratch buffers reused by miter-joined polylines (render thread only; never escapes).
    private static final float[] POLY_X = new float[64];
    private static final float[] POLY_Y = new float[64];

    // Nested scissor bookkeeping (e.g. minimap scissor inside canvas scissor); zero per-frame allocation.
    // Used ONLY for conservative empty-culling: actual GL state & parent restoration belong to a strict
    // 1:1 pair of GuiGraphics.enableScissor / GuiGraphics.disableScissor calls so vanilla's ScissorStack
    // can never desynchronize or leave RenderSystem scissor enabled after the outer scope exits.
    private static final int[][] SCISSOR_STACK = new int[8][4];
    private static final int[] SCISSOR_SCRATCH = new int[4];
    private static int scissorDepth;
    private static volatile int textCacheEpoch;

    private GuiDraw() {
    }

    /** Clears text layout caches on resource-pack / language reload. */
    public static void clearTextCaches() {
        WRAP_CACHE.clear();
        TRIM_CACHE.clear();
        textCacheEpoch++;
    }

    /** Bumped whenever font/atlas/language caches clear so widget-level text caches also refresh. */
    public static int textCacheEpoch() {
        return textCacheEpoch;
    }

    /** Current SKYLLA scissor nesting depth (always 0 outside {@link #withScissor}). */
    public static int activeScissorDepth() {
        return scissorDepth;
    }

    /**
     * Emergency fail-safe: if an unexpected failure ever escaped mid-scissor, flush &amp; pop every
     * SKYLLA-owned scissor scope in LIFO order so global GL scissor can never leak into world rendering.
     * No-op on the normal balanced path.
     */
    public static void unwindScissor(final GuiGraphics g) {
        if (scissorDepth <= 0) {
            scissorDepth = 0;
            return;
        }
        g.flush();
        while (scissorDepth > 0) {
            scissorDepth--;
            g.disableScissor();
        }
    }

    /**
     * Runs {@code body} inside a positive-area scissor rectangle, transformed by the current pose and
     * clamped to the GUI window ({@link ScissorMath}). Flushes pending direct-buffer vertices at BOTH
     * scissor boundaries because 1.20.1 {@code GuiGraphics.applyScissor} only calls
     * {@code flushIfManaged()} (a no-op for unmanaged direct buffer emission).
     *
     * <p>Every push has exactly ONE matching {@link GuiGraphics#disableScissor()} pop in {@code finally},
     * including nested scopes: vanilla's ScissorStack restores the enclosing parent on pop (or disables
     * scissor at the root). Re-enabling the parent on nested exit previously pushed a duplicate entry
     * intersected with the child, so the root pop left GL scissor stuck on the minimap box — clipping
     * world clear, widgets, popovers, and later frames into a corner.</p>
     */
    public static void withScissor(
            final GuiGraphics g,
            final int x0,
            final int y0,
            final int x1,
            final int y1,
            final Runnable body) {
        if (body == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return;
        }
        int maxW = mc.getWindow().getGuiScaledWidth();
        int maxH = mc.getWindow().getGuiScaledHeight();
        Matrix4f pose = g.pose().last().pose();
        int[] rect = SCISSOR_SCRATCH;
        if (!ScissorMath.transformedBounds(
                x0, y0, x1, y1,
                pose.m00(), pose.m01(), pose.m10(), pose.m11(), pose.m30(), pose.m31(),
                maxW, maxH, rect)) {
            return; // Degenerate, non-finite, or completely outside the window: draw nothing.
        }
        int depth = scissorDepth;
        if (depth > 0 && depth <= SCISSOR_STACK.length) {
            int[] parent = SCISSOR_STACK[depth - 1];
            if (!ScissorMath.intersectInPlace(rect, parent[0], parent[1], parent[2], parent[3])) {
                return; // Fully clipped by enclosing scissor: nothing inside body can contribute.
            }
        }
        int ex0 = rect[0], ey0 = rect[1], ex1 = rect[2], ey1 = rect[3];
        g.flush();
        if (depth < SCISSOR_STACK.length) {
            int[] slot = SCISSOR_STACK[depth];
            slot[0] = ex0;
            slot[1] = ey0;
            slot[2] = ex1;
            slot[3] = ey1;
        }
        scissorDepth = depth + 1;
        g.enableScissor(ex0, ey0, ex1, ey1);
        try {
            body.run();
        } finally {
            g.flush();
            while (scissorDepth > depth + 1) {
                scissorDepth--;
                g.disableScissor();
            }
            if (scissorDepth == depth + 1) {
                scissorDepth = depth;
                g.disableScissor();
            }
        }
    }

    public static boolean inside(
            final double mouseX, final double mouseY,
            final int x, final int y, final int w, final int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // ------------------------------------------------------------------ Core batched vertex emission

    /**
     * Batched replacement for {@link GuiGraphics#fill}: accepts any corner order, normalizes min/max,
     * and never triggers {@code flushIfUnmanaged()}.
     */
    public static void rect(
            final GuiGraphics g,
            final float x0, final float y0, final float x1, final float y1,
            final int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        float minX = Math.min(x0, x1);
        float maxX = Math.max(x0, x1);
        float minY = Math.min(y0, y1);
        float maxY = Math.max(y0, y1);
        if (maxX - minX <= 0.001F || maxY - minY <= 0.001F) {
            return;
        }
        solidQuad(g, minX, minY, maxX, maxY, argb);
    }

    /** Batched 1px rectangle outline (4 quads, zero flushes — replaces {@code g.renderOutline}). */
    public static void outline(
            final GuiGraphics g,
            final float x, final float y, final float w, final float h,
            final int argb) {
        outline(g, x, y, w, h, 1.0F, argb);
    }

    /** Batched rectangle outline with arbitrary stroke width in pixels. */
    public static void outline(
            final GuiGraphics g,
            final float x, final float y, final float w, final float h,
            final float stroke, final int argb) {
        if (!(w > 0.0F) || !(h > 0.0F) || !(stroke > 0.0F) || (argb >>> 24) == 0
                || !Float.isFinite(x + y + w + h + stroke)) {
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID);
        Matrix4f mat = g.pose().last().pose();
        float x1 = x + w;
        float y1 = y + h;
        solidQuadInto(vc, mat, x, y, x1, Math.min(y1, y + stroke), argb);
        if (h > stroke) {
            solidQuadInto(vc, mat, x, Math.max(y, y1 - stroke), x1, y1, argb);
        }
        if (h > stroke * 2.0F) {
            solidQuadInto(vc, mat, x, y + stroke, Math.min(x1, x + stroke), y1 - stroke, argb);
            if (w > stroke) {
                solidQuadInto(vc, mat, Math.max(x, x1 - stroke), y + stroke, x1, y1 - stroke, argb);
            }
        }
    }

    /** Float-precision solid rectangle in {@link SkyllaRenderTypes#SOLID} (no integer snapping jitter). */
    public static void solidQuad(
            final GuiGraphics g,
            final float x0, final float y0, final float x1, final float y1,
            final int argb) {
        if ((argb >>> 24) == 0 || !Float.isFinite(x0 + y0 + x1 + y1)) {
            return;
        }
        solidQuadInto(g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID), g.pose().last().pose(),
                x0, y0, x1, y1, argb);
    }

    private static void solidQuadInto(
            final VertexConsumer vc, final Matrix4f mat,
            final float x0, final float y0, final float x1, final float y1,
            final int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int gr = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        vc.vertex(mat, x0, y0, 0.0F).color(r, gr, b, a).endVertex();
        vc.vertex(mat, x0, y1, 0.0F).color(r, gr, b, a).endVertex();
        vc.vertex(mat, x1, y1, 0.0F).color(r, gr, b, a).endVertex();
        vc.vertex(mat, x1, y0, 0.0F).color(r, gr, b, a).endVertex();
    }

    /** Vertical two-color gradient rectangle in {@code RenderType.gui()}. */
    public static void verticalGradient(
            final GuiGraphics g,
            final float x0, final float y0, final float x1, final float y1,
            final int topArgb, final int bottomArgb) {
        if (((topArgb | bottomArgb) >>> 24) == 0 || !Float.isFinite(x0 + y0 + x1 + y1)) {
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID);
        Matrix4f mat = g.pose().last().pose();
        vc.vertex(mat, x0, y0, 0.0F).color(topArgb).endVertex();
        vc.vertex(mat, x0, y1, 0.0F).color(bottomArgb).endVertex();
        vc.vertex(mat, x1, y1, 0.0F).color(bottomArgb).endVertex();
        vc.vertex(mat, x1, y0, 0.0F).color(topArgb).endVertex();
    }

    /** Arbitrary textured quad with per-vertex ARGB and explicit UVs (supports atlas sub-rects). */
    public static void texturedQuad(
            final GuiGraphics g,
            final RenderType renderType,
            final float x0, final float y0, final float x1, final float y1,
            final float u0, final float v0, final float u1, final float v1,
            final int argb) {
        if ((argb >>> 24) == 0 || !Float.isFinite(x0 + y0 + x1 + y1)
                || !Float.isFinite(u0 + v0 + u1 + v1)) {
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(renderType);
        Matrix4f mat = g.pose().last().pose();
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int gr = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        vc.vertex(mat, x0, y0, 0.0F).color(r, gr, b, a).uv(u0, v0).endVertex();
        vc.vertex(mat, x0, y1, 0.0F).color(r, gr, b, a).uv(u0, v1).endVertex();
        vc.vertex(mat, x1, y1, 0.0F).color(r, gr, b, a).uv(u1, v1).endVertex();
        vc.vertex(mat, x1, y0, 0.0F).color(r, gr, b, a).uv(u1, v0).endVertex();
    }

    /** Rotated square/rectangular textured quad around (cx, cy) without touching the PoseStack. */
    public static void rotatedTexturedQuad(
            final GuiGraphics g,
            final RenderType renderType,
            final float cx, final float cy,
            final float halfW, final float halfH,
            final double angleRad,
            final float u0, final float v0, final float u1, final float v1,
            final int argb) {
        if ((argb >>> 24) == 0 || !(halfW > 0.01F) || !(halfH > 0.01F)
                || !Float.isFinite(cx + cy + halfW + halfH) || !Double.isFinite(angleRad)) {
            return;
        }
        float c = fastCos(angleRad);
        float s = fastSin(angleRad);
        float xx = c * halfW;
        float xy = s * halfW;
        float yx = -s * halfH;
        float yy = c * halfH;
        VertexConsumer vc = g.bufferSource().getBuffer(renderType);
        Matrix4f mat = g.pose().last().pose();
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int gr = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        // CCW corners in screen space: top-left, bottom-left, bottom-right, top-right.
        vc.vertex(mat, cx - xx - yx, cy - xy - yy, 0.0F).color(r, gr, b, a).uv(u0, v0).endVertex();
        vc.vertex(mat, cx - xx + yx, cy - xy + yy, 0.0F).color(r, gr, b, a).uv(u0, v1).endVertex();
        vc.vertex(mat, cx + xx + yx, cy + xy + yy, 0.0F).color(r, gr, b, a).uv(u1, v1).endVertex();
        vc.vertex(mat, cx + xx - yx, cy + xy - yy, 0.0F).color(r, gr, b, a).uv(u1, v0).endVertex();
    }

    /** Draws a full square texture into [x, x+w] x [y, y+h] with ARGB tint (batched, linear filtered). */
    public static void sprite(
            final GuiGraphics g, final ResourceLocation texture,
            final float x, final float y, final float w, final float h,
            final int textureW, final int textureH, final int argb) {
        if (w <= 0.02F || h <= 0.02F || (argb >>> 24) == 0) {
            return;
        }
        texturedQuad(g, SkyllaRenderTypes.texturedLinear(texture),
                x, y, x + w, y + h, 0.0F, 0.0F, 1.0F, 1.0F, argb);
    }

    /**
     * Batched replacement for legacy local-space tinted blits: draws in {@code [0,size]^2} under the
     * caller's current pose transform without flushing or mutating global shader color.
     */
    public static void blitTintedLocal(
            final GuiGraphics g,
            final ResourceLocation texture,
            final float size,
            final int textureSize,
            final int argb) {
        sprite(g, texture, 0.0F, 0.0F, size, size, textureSize, textureSize, argb);
    }

    /** Draws a centered sprite of diameter {@code diameter} (in current pose units). Zero pose ops. */
    public static void glow(
            final GuiGraphics g,
            final ResourceLocation texture,
            final int textureSize,
            final float centerX,
            final float centerY,
            final float diameter,
            final int argb) {
        if (!(diameter > 0.05F) || !Float.isFinite(centerX + centerY + diameter) || (argb >>> 24) == 0) {
            return;
        }
        float h = diameter * 0.5F;
        sprite(g, texture, centerX - h, centerY - h, diameter, diameter, textureSize, textureSize, argb);
    }

    /** Additive (emissive) centered glow: light accumulates over dark backgrounds & stars. */
    public static void glowAdditive(
            final GuiGraphics g,
            final ResourceLocation texture,
            final float centerX,
            final float centerY,
            final float diameter,
            final int argb) {
        if (!(diameter > 0.05F) || !Float.isFinite(centerX + centerY + diameter) || (argb >>> 24) == 0) {
            return;
        }
        float h = diameter * 0.5F;
        texturedQuad(g, SkyllaRenderTypes.additiveLinear(texture),
                centerX - h, centerY - h, centerX + h, centerY + h,
                0.0F, 0.0F, 1.0F, 1.0F, argb);
    }

    /** Rotated alpha-blended sprite around (cx, cy). */
    public static void rotatedSprite(
            final GuiGraphics g, final ResourceLocation texture,
            final float cx, final float cy, final float diameter,
            final double angleRad, final int argb) {
        if (diameter <= 0.05F || (argb >>> 24) == 0) {
            return;
        }
        float h = diameter * 0.5F;
        rotatedTexturedQuad(g, SkyllaRenderTypes.texturedLinear(texture),
                cx, cy, h, h, angleRad, 0.0F, 0.0F, 1.0F, 1.0F, argb);
    }

    /** Rotated additive (emissive) sprite around (cx, cy). */
    public static void rotatedGlowAdditive(
            final GuiGraphics g, final ResourceLocation texture,
            final float cx, final float cy, final float diameter,
            final double angleRad, final int argb) {
        if (!(diameter > 0.05F) || !Float.isFinite(cx + cy + diameter)
                || !Double.isFinite(angleRad) || (argb >>> 24) == 0) {
            return;
        }
        float h = diameter * 0.5F;
        rotatedTexturedQuad(g, SkyllaRenderTypes.additiveLinear(texture),
                cx, cy, h, h, angleRad, 0.0F, 0.0F, 1.0F, 1.0F, argb);
    }

    /** Alpha-blended radial soft glow (64x64 mask) — use behind dark medallions/panels. */
    public static void softGlow(
            final GuiGraphics g, final float cx, final float cy, final float diameter, final int argb) {
        glow(g, RuneTheme.TEX_SOFT_GLOW, 64, cx, cy, diameter, argb);
    }

    /** Emissive radial soft glow (64x64 mask) — use over dark space for active/mythical light bloom. */
    public static void softGlowAdditive(
            final GuiGraphics g, final float cx, final float cy, final float diameter, final int argb) {
        glowAdditive(g, RuneTheme.TEX_SOFT_GLOW, cx, cy, diameter, argb);
    }

    // ------------------------------------------------------------------ Lines, curves, arcs

    /**
     * Zero-trig, zero-pose thick line segment emitted as a perpendicular-normal quad into
     * {@code RenderType.gui()}. Supports sub-pixel float endpoints so panning never stair-steps.
     */
    public static void thickLine(
            final GuiGraphics g,
            final float x0, final float y0,
            final float x1, final float y1,
            final float thickness,
            final int color) {
        thickLineGradient(g, x0, y0, x1, y1, thickness, color, color);
    }

    /** Thick segment whose color interpolates from {@code color0} at (x0,y0) to {@code color1} at (x1,y1). */
    public static void thickLineGradient(
            final GuiGraphics g,
            final float x0, final float y0,
            final float x1, final float y1,
            final float thickness,
            final int color0, final int color1) {
        float half = thickness * 0.5F;
        if (!(half > 0.005F) || ((color0 | color1) >>> 24) == 0
                || !Float.isFinite(x0 + y0 + x1 + y1 + half)) {
            return;
        }
        float dx = x1 - x0;
        float dy = y1 - y0;
        float lenSq = dx * dx + dy * dy;
        if (lenSq < 1.0E-6F) {
            solidQuad(g, x0 - half, y0 - half, x0 + half, y0 + half, color0);
            return;
        }
        float invLen = (float) (1.0D / Math.sqrt(lenSq));
        float nx = -dy * invLen * half;
        float ny = dx * invLen * half;
        VertexConsumer vc = g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID);
        Matrix4f mat = g.pose().last().pose();
        vc.vertex(mat, x0 + nx, y0 + ny, 0.0F).color(color0).endVertex();
        vc.vertex(mat, x0 - nx, y0 - ny, 0.0F).color(color0).endVertex();
        vc.vertex(mat, x1 - nx, y1 - ny, 0.0F).color(color1).endVertex();
        vc.vertex(mat, x1 + nx, y1 + ny, 0.0F).color(color1).endVertex();
    }

    public static void dashedLine(
            final GuiGraphics g,
            final float x0, final float y0,
            final float x1, final float y1,
            final float thickness,
            final float dash, final float gap, final float phase,
            final int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float period = dash + gap;
        if (!Float.isFinite(len) || len < 0.01F || !Float.isFinite(period) || period <= 0.01F
                || !(dash > 0.0F) || !Float.isFinite(phase) || len / period > 4096.0F) {
            return;
        }
        float ux = dx / len;
        float uy = dy / len;
        double offset = ((phase % period) + period) % period;
        double t = -offset;
        while (t < len) {
            float s0 = (float) Math.max(0.0D, t);
            float s1 = (float) Math.min(len, t + dash);
            if (s1 > s0 + 0.15F) {
                thickLine(g, x0 + ux * s0, y0 + uy * s0, x0 + ux * s1, y0 + uy * s1, thickness, color);
            }
            t += period;
        }
    }

    /**
     * Samples a quadratic bezier with screen-space LOD and emits a miter-joined polyline (solid) or an
     * arc-length continuous dash pattern (dashed) — no chord gaps at high zoom, no per-chord dash resets.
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
        if (!Float.isFinite(approxLen) || approxLen < 0.5F || (color >>> 24) == 0
                || !Float.isFinite(thickness) || !Float.isFinite(dashPhase)) {
            return 0;
        }
        int segments = Math.max(3, Math.min(40, (int) Math.ceil(approxLen / (thickness > 1.8F ? 10.0F : 14.0F))));
        POLY_X[0] = x0;
        POLY_Y[0] = y0;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            float u = 1.0F - t;
            POLY_X[i] = u * u * x0 + 2.0F * u * t * cx + t * t * x1;
            POLY_Y[i] = u * u * y0 + 2.0F * u * t * cy + t * t * y1;
        }
        if (!dashed) {
            polyline(g, POLY_X, POLY_Y, segments + 1, thickness, color);
        } else {
            // Continuous dash pattern parameterized by true polyline arc length.
            float dash = Math.max(2.0F, 4.5F * Math.min(1.5F, Math.max(0.6F, thickness)));
            float gap = 3.5F;
            float period = dash + gap;
            float offset = ((dashPhase % period) + period) % period;
            float dist = -offset;
            for (int i = 0; i < segments; i++) {
                float sx = POLY_X[i], sy = POLY_Y[i];
                float ex = POLY_X[i + 1], ey = POLY_Y[i + 1];
                float segLen = (float) Math.hypot(ex - sx, ey - sy);
                if (!Float.isFinite(segLen) || segLen < 1.0E-4F || segLen > 1_000_000.0F) {
                    continue;
                }
                double local = 0.0D;
                for (int steps = 0; local < segLen && steps < 8192; steps++) {
                    float d = (float) (dist + local);
                    float inDash = ((d % period) + period) % period;
                    double step = inDash < dash ? Math.min(segLen - local, dash - inDash)
                            : Math.min(segLen - local, period - inDash);
                    if (inDash < dash && step > 0.12D) {
                        float t0 = (float) (local / segLen);
                        float t1 = (float) ((local + step) / segLen);
                        thickLine(g, sx + (ex - sx) * t0, sy + (ey - sy) * t0,
                                sx + (ex - sx) * t1, sy + (ey - sy) * t1, thickness, color);
                    }
                    local += Math.max(0.05D, step);
                }
                dist += segLen;
            }
        }
        return segments;
    }

    /** Miter-joined polyline strip in one {@code RenderType.gui()} buffer fetch. */
    public static void polyline(
            final GuiGraphics g, final float[] xs, final float[] ys, final int count,
            final float thickness, final int color) {
        if (count < 2 || count > xs.length || count > ys.length || (color >>> 24) == 0
                || !(thickness > 0.01F) || !Float.isFinite(thickness)) {
            return;
        }
        float half = thickness * 0.5F;
        VertexConsumer vc = g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID);
        Matrix4f mat = g.pose().last().pose();
        float prevNx = 0.0F, prevNy = 0.0F;
        for (int i = 0; i < count - 1; i++) {
            float x0 = xs[i], y0 = ys[i];
            float x1 = xs[i + 1], y1 = ys[i + 1];
            float dx = x1 - x0, dy = y1 - y0;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (!Float.isFinite(len) || len < 1.0E-4F) {
                continue;
            }
            float segNx = -dy / len * half;
            float segNy = dx / len * half;
            float nx = segNx;
            float ny = segNy;
            if (i > 0) {
                // Average adjacent unit normals (clamped miter <= 2x half-width) so joints have no gaps.
                float ux = prevNx + segNx;
                float uy = prevNy + segNy;
                float ulen = (float) Math.sqrt(ux * ux + uy * uy);
                if (ulen > 1.0E-4F) {
                    ux /= ulen;
                    uy /= ulen;
                    float dot = Math.max(0.5F, ux * (segNx / half) + uy * (segNy / half));
                    float miterLen = half / dot;
                    nx = ux * miterLen;
                    ny = uy * miterLen;
                } else {
                    nx = prevNx;
                    ny = prevNy;
                }
            }
            vc.vertex(mat, x0 + nx, y0 + ny, 0.0F).color(color).endVertex();
            vc.vertex(mat, x0 - nx, y0 - ny, 0.0F).color(color).endVertex();
            vc.vertex(mat, x1 + segNx, y1 + segNy, 0.0F).color(color).endVertex();
            vc.vertex(mat, x1 - segNx, y1 - segNy, 0.0F).color(color).endVertex();
            prevNx = segNx;
            prevNy = segNy;
        }
    }

    /** Circular arc out of joined chords (orbital rings, active-node arcs, HUD radial sweeps). */
    public static void arc(
            final GuiGraphics g,
            final float cx, final float cy,
            final float radius,
            final double startRad, final double endRad,
            final int segments,
            final float thickness,
            final int color) {
        if (!(radius > 0.25F) || !Float.isFinite(radius) || !Float.isFinite(cx + cy)
                || !Double.isFinite(startRad) || !Double.isFinite(endRad)
                || segments < 1 || (color >>> 24) == 0) {
            return;
        }
        int n = Math.min(segments, POLY_X.length - 1);
        double step = (endRad - startRad) / n;
        for (int i = 0; i <= n; i++) {
            double a = startRad + step * i;
            POLY_X[i] = cx + fastCos(a) * radius;
            POLY_Y[i] = cy + fastSin(a) * radius;
        }
        polyline(g, POLY_X, POLY_Y, n + 1, thickness, color);
    }

    /** Octagonal ring whose vertices match the rune medallion octagon metric exactly (miter-joined). */
    public static void octagonOutline(
            final GuiGraphics g,
            final float cx, final float cy,
            final float radius,
            final float thickness,
            final int color) {
        if (!(radius > 0.5F) || (color >>> 24) == 0 || !(thickness > 0.01F)
                || !Float.isFinite(cx + cy + radius + thickness)) {
            return;
        }
        float half = thickness * 0.5F;
        // For a regular octagon, outer/inner parallel offset along each vertex normal is half / cos(pi/8).
        float miter = half / (float) Math.cos(Math.PI / 8.0D);
        VertexConsumer vc = g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID);
        Matrix4f mat = g.pose().last().pose();
        for (int k = 0; k < 8; k++) {
            int j = (k + 1) & 7;
            float x0 = cx + OCT_X[k] * radius, y0 = cy + OCT_Y[k] * radius;
            float x1 = cx + OCT_X[j] * radius, y1 = cy + OCT_Y[j] * radius;
            vc.vertex(mat, x0 + OCT_X[k] * miter, y0 + OCT_Y[k] * miter, 0.0F).color(color).endVertex();
            vc.vertex(mat, x0 - OCT_X[k] * miter, y0 - OCT_Y[k] * miter, 0.0F).color(color).endVertex();
            vc.vertex(mat, x1 - OCT_X[j] * miter, y1 - OCT_Y[j] * miter, 0.0F).color(color).endVertex();
            vc.vertex(mat, x1 + OCT_X[j] * miter, y1 + OCT_Y[j] * miter, 0.0F).color(color).endVertex();
        }
    }

    /** Filled octagon in just 3 quads (center band + top/bottom trapezoids) instead of ~40 row fills. */
    public static void octagonFill(
            final GuiGraphics g,
            final float cx, final float cy,
            final float radius,
            final int color) {
        if (!(radius >= 0.5F) || (color >>> 24) == 0 || !Float.isFinite(cx + cy + radius)) {
            return;
        }
        float cut = radius * OCT_CUT_RATIO;
        float inner = radius - cut;
        VertexConsumer vc = g.bufferSource().getBuffer(SkyllaRenderTypes.SOLID);
        Matrix4f mat = g.pose().last().pose();
        // Top trapezoid: [-inner, inner] at y=-r -> [-r, r] at y=-inner.
        vc.vertex(mat, cx - inner, cy - radius, 0.0F).color(color).endVertex();
        vc.vertex(mat, cx - radius, cy - inner, 0.0F).color(color).endVertex();
        vc.vertex(mat, cx + radius, cy - inner, 0.0F).color(color).endVertex();
        vc.vertex(mat, cx + inner, cy - radius, 0.0F).color(color).endVertex();
        // Center rectangle.
        solidQuadInto(vc, mat, cx - radius, cy - inner, cx + radius, cy + inner, color);
        // Bottom trapezoid.
        vc.vertex(mat, cx - radius, cy + inner, 0.0F).color(color).endVertex();
        vc.vertex(mat, cx - inner, cy + radius, 0.0F).color(color).endVertex();
        vc.vertex(mat, cx + inner, cy + radius, 0.0F).color(color).endVertex();
        vc.vertex(mat, cx + radius, cy + inner, 0.0F).color(color).endVertex();
    }

    /** Fast table-interpolated sin/cos (max error < 3e-4 rad -> <0.03px at r=100). */
    public static float fastSin(final double angleRad) {
        double idx = angleRad * (TRIG_SIZE / TWO_PI);
        int i = (int) Math.floor(idx);
        float f = (float) (idx - i);
        int k = i & (TRIG_SIZE - 1);
        return SIN_TABLE[k] + (SIN_TABLE[k + 1] - SIN_TABLE[k]) * f;
    }

    public static float fastCos(final double angleRad) {
        double idx = angleRad * (TRIG_SIZE / TWO_PI);
        int i = (int) Math.floor(idx);
        float f = (float) (idx - i);
        int k = i & (TRIG_SIZE - 1);
        return COS_TABLE[k] + (COS_TABLE[k + 1] - COS_TABLE[k]) * f;
    }

    // ------------------------------------------------------------------ Text & bars

    public static void drawTrimmed(
            final GuiGraphics g, final Font font, final Component text,
            final int x, final int y, final int maxW, final int color) {
        drawTrimmed(g, font, text, x, y, maxW, color, false);
    }

    public static void drawTrimmed(
            final GuiGraphics g, final Font font, final Component text,
            final int x, final int y, final int maxW, final int color, final boolean shadow) {
        if (maxW <= 4) {
            return;
        }
        if (font.width(text) > maxW) {
            String trimmed = trimmedString(font, text.getString(), maxW);
            g.drawString(font, trimmed, x, y, color, shadow);
        } else {
            g.drawString(font, text, x, y, color, shadow);
        }
    }

    /** Zero-Component-allocation overload for plain strings (HUD timers, list sublines, canvas labels). */
    public static void drawTrimmed(
            final GuiGraphics g, final Font font, final String text,
            final int x, final int y, final int maxW, final int color, final boolean shadow) {
        if (maxW <= 4 || text == null || text.isEmpty()) {
            return;
        }
        String shown = font.width(text) > maxW ? trimmedString(font, text, maxW) : text;
        g.drawString(font, shown, x, y, color, shadow);
    }

    private static String trimmedString(final Font font, final String raw, final int maxW) {
        TrimKey key = new TrimKey(raw, maxW);
        String cached = TRIM_CACHE.get(key);
        if (cached == null) {
            cached = font.plainSubstrByWidth(raw, Math.max(4, maxW - font.width("…"))) + "…";
            TRIM_CACHE.put(key, cached);
        }
        return cached;
    }

    /** Cached word-wrap (bounded 512-entry LRU) so static inspector text is never re-split per frame. */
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
            final GuiGraphics g, final Font font, final Component text,
            final int x, final int y, final int maxW, final int maxBottom, final int color) {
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
            final GuiGraphics g, final int x, final int y, final int w, final int h,
            final double fraction, final int fillColor, final int trackColor) {
        progressBarF(g, x, y, w, h, fraction, fillColor, trackColor);
    }

    /** Sub-pixel smooth progress bar with a soft specular top edge on the filled portion. */
    public static void progressBarF(
            final GuiGraphics g, final float x, final float y, final float w, final float h,
            final double fraction, final int fillColor, final int trackColor) {
        if (w <= 0.0F || h <= 0.0F) {
            return;
        }
        solidQuad(g, x, y, x + w, y + h, trackColor);
        double f = Double.isNaN(fraction) ? 0.0D : Math.max(0.0D, Math.min(1.0D, fraction));
        float filled = (float) (w * f);
        if (filled > 0.05F) {
            solidQuad(g, x, y, x + filled, y + h, fillColor);
            int fillAlpha = (fillColor >>> 24) & 0xFF;
            int sheenAlpha = HudStatusMath.specularAlpha(fillAlpha);
            if (h >= 2.0F && sheenAlpha >= 24) {
                solidQuad(g, x, y, x + filled, y + 1.0F,
                        RuneTheme.withAlpha(RuneTheme.brightness(fillColor, 1.35F), sheenAlpha));
            }
        }
    }
}
