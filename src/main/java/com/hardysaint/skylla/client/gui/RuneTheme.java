package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.client.HudLayoutMath;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

/**
 * Shared SKYLLA visual identity (v0.2.2 Abyssal Constellation): deep-space obsidian canvas,
 * chamfered charcoal-violet glass panels with specular hairlines, and luminous category/rarity accents.
 * Colors are ARGB unless suffixed {@code Rgb}.
 */
public final class RuneTheme {
    public static final ResourceLocation UNKNOWN_RUNE_ICON = Skylla.id("textures/gui/runes/rune_unknown.png");

    public static final ResourceLocation TEX_SOFT_GLOW = Skylla.id("textures/gui/tree/soft_glow.png");
    public static final ResourceLocation TEX_OCT_RING = Skylla.id("textures/gui/tree/oct_ring.png");
    public static final ResourceLocation TEX_OCT_DISC = Skylla.id("textures/gui/tree/oct_disc.png");
    public static final ResourceLocation TEX_SPARKLE = Skylla.id("textures/gui/tree/sparkle.png");
    public static final ResourceLocation TEX_NEXUS_SIGIL = Skylla.id("textures/gui/tree/nexus_sigil.png");
    public static final ResourceLocation TEX_NEBULA_VEIL = Skylla.id("textures/gui/tree/nebula_veil.png");
    public static final ResourceLocation TEX_STAR_DUST = Skylla.id("textures/gui/tree/star_dust.png");
    public static final ResourceLocation TEX_HALO_RUNE = Skylla.id("textures/gui/tree/halo_rune.png");
    public static final ResourceLocation TEX_CORONA_SPIKES = Skylla.id("textures/gui/tree/corona_spikes.png");
    public static final ResourceLocation TEX_CORONA_RELIC = Skylla.id("textures/gui/tree/corona_relic.png");
    public static final ResourceLocation TEX_CORONA_TRANSCENDENT = Skylla.id(
            "textures/gui/tree/corona_transcendent.png");
    /** v0.3.1 apex corona, per-tier tinted gold/violet/jade for VIII, IX, and X. */
    public static final ResourceLocation TEX_CORONA_APEX = Skylla.id(
            "textures/gui/tree/corona_apex.png");
    public static final ResourceLocation TEX_RING_KEYSTONE = Skylla.id("textures/gui/tree/ring_keystone.png");
    public static final ResourceLocation TEX_RUNE_RETICLE = Skylla.id("textures/gui/tree/rune_reticle.png");
    public static final ResourceLocation TEX_VIGNETTE = Skylla.id("textures/gui/tree/vignette.png");

    // Canvas & shell
    public static final int CANVAS_BG = 0xFF08070F;
    public static final int CANVAS_VIGNETTE = 0x55100C1C;
    public static final int SHELL_BG = 0xF40F0D17;
    public static final int PANEL_BG = 0xF615131F;
    public static final int PANEL_SOLID = 0xFF16141F;
    public static final int PANEL_INNER = 0xFF1C1827;
    public static final int PANEL_RAISED = 0xFF251F35;
    public static final int HEADER_BG = 0xFA1A1525;
    public static final int FOOTER_BG = 0xF513101D;

    public static final int BORDER_DARK = 0xFF08070D;
    public static final int BORDER_MID = 0xFF3B3250;
    public static final int BORDER_LIGHT = 0xFF6A5890;
    public static final int BORDER_GLOW = 0xFF8B6CC7;
    public static final int DIVIDER = 0xFF2E2740;
    public static final int SPECULAR_TOP = 0x3AB79BFF;
    public static final int INNER_BOTTOM_SHADOW = 0x5506050B;

    public static final int GRID_MINOR = 0x122A223E;
    public static final int GRID_MAJOR = 0x243A2E54;
    public static final int GRID_AXIS = 0x3A4B3D6B;

    // Accents
    public static final int ACCENT_PURPLE = 0xFFA97BFF;
    public static final int ACCENT_PURPLE_SOFT = 0xFF8B5CF6;
    public static final int ACCENT_MYTHICAL = 0xFFF45B9A;
    public static final int ACCENT_RELIC = 0xFFFF8A5C;
    public static final int ACCENT_TRANSCENDENT = 0xFF9BF6FF;
    /** v0.3.1 apex ladder: VIII Ascendant (sun-gold), IX Sovereign (regal violet), X Eternal (jade nova). */
    public static final int ACCENT_ASCENDANT = 0xFFFFC94D;
    public static final int ACCENT_SOVEREIGN = 0xFFC77DFF;
    public static final int ACCENT_ETERNAL = 0xFF7DFFD4;
    public static final int RESONANCE_AQUA = 0xFF7EE8FA;
    public static final int COIN_GOLD = 0xFFF0B35A;
    public static final int COIN_BRIGHT = 0xFFFFD98A;

    // Text
    public static final int TEXT_PRIMARY = 0xFFEFEAF7;
    public static final int TEXT_SECONDARY = 0xFFBDB3CF;
    public static final int TEXT_MUTED = 0xFF887F9D;
    public static final int TEXT_LOCKED = 0xFF5C556C;

    // Interactive surfaces
    public static final int ROW_BG = 0xFF1D1928;
    public static final int ROW_HOVER = 0xFF2D2540;
    public static final int ROW_SELECTED = 0xFF382C52;

    // Semantic state colors
    public static final int STATUS_ACTIVE = 0xFF7CF79B;
    public static final int STATUS_ACTIVE_DIM = 0xFF3E8F58;
    public static final int STATUS_OWNED = 0xFFC69CFF;
    public static final int STATUS_DISCOVERED = 0xFF9A90B2;
    public static final int STATUS_LOCKED = 0xFF4A4359;
    public static final int DANGER = 0xFFE8747A;
    public static final int WARNING = 0xFFF5A65B;
    public static final int INFO = 0xFF78C6E8;

    private static int cachedMenuOpacity = -1;
    private static float cachedSurfaceAlpha = 1.0F;
    private static float cachedRimAlpha = 1.0F;

    private RuneTheme() {
    }

    /** Structural panel fill opacity from client preferences (35%..100%); text & icons stay opaque. */
    public static float surfaceAlpha() {
        int pct = SkyllaClientConfig.menuOpacity();
        if (pct != cachedMenuOpacity) {
            cachedMenuOpacity = pct;
            cachedSurfaceAlpha = HudLayoutMath.opacityFactor(pct);
            cachedRimAlpha = 0.55F + 0.45F * cachedSurfaceAlpha;
        }
        return cachedSurfaceAlpha;
    }

    /** Applies configurable menu opacity to a structural fill surface (shell, panels, canvas, insets). */
    public static int surface(final int argb) {
        return scaleAlpha(argb, surfaceAlpha());
    }

    /** Applies menu opacity to panel rims/hairlines while keeping glass edges crisp at low fill opacity. */
    public static int rim(final int argb) {
        surfaceAlpha();
        return scaleAlpha(argb, cachedRimAlpha);
    }

    /**
     * Crisp beveled charcoal glass panel with 1px chamfered corners, violet specular top/left edge,
     * and a soft inner bottom shadow. Emits 9 batched quads with zero flushes.
     */
    public static void drawPanel(final GuiGraphics g, final int x, final int y, final int w, final int h) {
        drawPanel(g, x, y, w, h, PANEL_BG, BORDER_MID);
    }

    /** Accent-bordered variant used by inspector sheets, selected cards, and popovers. */
    public static void drawPanel(
            final GuiGraphics g, final int x, final int y, final int w, final int h,
            final int fillArgb, final int borderArgb) {
        drawPanel(g, x, y, w, h, fillArgb, borderArgb, 1.0F);
    }

    /** Panel with an additional entrance fade factor (popover spring open / inspector sheet). */
    public static void drawPanel(
            final GuiGraphics g, final int x, final int y, final int w, final int h,
            final int fillArgb, final int borderArgb, final float extraAlpha) {
        if (w <= 2 || h <= 2) {
            return;
        }
        float ex = Float.isNaN(extraAlpha) ? 1.0F : Math.max(0.0F, Math.min(1.0F, extraAlpha));
        int fill = scaleAlpha(surface(fillArgb), ex);
        int dark = scaleAlpha(rim(BORDER_DARK), ex);
        int rimCol = scaleAlpha(rim(borderArgb), ex);
        int light = scaleAlpha(rim(BORDER_LIGHT), ex);
        GuiDraw.rect(g, x - 1, y - 1, x + w + 1, y + h + 1, dark);
        GuiDraw.rect(g, x, y, x + w, y + h, rimCol);
        GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + h - 1, fill);
        GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + 2, light);
        GuiDraw.rect(g, x + 1, y + 1, x + 2, y + h - 1, mixArgb(light, fill, 0.35F));
        GuiDraw.rect(g, x + 2, y + 2, x + w - 2, y + 2.5F, scaleAlpha(rim(SPECULAR_TOP), ex));
        if (h > 6) {
            GuiDraw.rect(g, x + 1, y + h - 2, x + w - 1, y + h - 1, scaleAlpha(surface(INNER_BOTTOM_SHADOW), ex));
        }
        if (w >= 6 && h >= 6) {
            // Chamfer the four outer corner pixels for a crafted obsidian-glass silhouette.
            GuiDraw.rect(g, x, y, x + 1, y + 1, dark);
            GuiDraw.rect(g, x + w - 1, y, x + w, y + 1, dark);
            GuiDraw.rect(g, x, y + h - 1, x + 1, y + h, dark);
            GuiDraw.rect(g, x + w - 1, y + h - 1, x + w, y + h, dark);
        }
    }

    /** Draws an inset well (search bars, scroll viewports, odds tables) with inner top shadow. */
    public static void drawInset(
            final GuiGraphics g, final int x, final int y, final int w, final int h,
            final boolean focused, final int fillColor) {
        if (w <= 2 || h <= 2) {
            return;
        }
        GuiDraw.rect(g, x, y, x + w, y + h, focused ? ACCENT_PURPLE_SOFT : rim(BORDER_MID));
        GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + h - 1, surface(fillColor));
        GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + 2, scaleAlpha(0x6606040B, surfaceAlpha()));
        if (focused && w > 4) {
            GuiDraw.rect(g, x + 2, y + h - 2, x + w - 2, y + h - 1, withAlpha(ACCENT_PURPLE, 180));
        }
    }

    /** Draws a 32x32 rune texture at 16x16 through the single-atlas batcher. */
    public static void drawRuneIcon16(final GuiGraphics g, final ResourceLocation icon, final int x, final int y) {
        RuneIconAtlas.draw(g, icon, x, y, 16.0F);
    }

    /** Draws a 32x32 rune texture at its native size through the single-atlas batcher. */
    public static void drawRuneIcon32(final GuiGraphics g, final ResourceLocation icon, final int x, final int y) {
        RuneIconAtlas.draw(g, icon, x, y, 32.0F);
    }

    /** Draws a 32x32 rune texture smoothly into a {@code size x size} box at float (x, y). */
    public static void drawRuneIconScaled(
            final GuiGraphics g, final ResourceLocation icon,
            final float x, final float y, final float size) {
        if (size <= 0.5F) {
            return;
        }
        RuneIconAtlas.draw(g, icon, x, y, size);
    }

    private static final Map<ResourceLocation, ResourceLocation> CATEGORY_ICON_CACHE =
            new java.util.LinkedHashMap<>(32, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<ResourceLocation, ResourceLocation> eldest) {
                    return size() > 128;
                }
            };

    /** Memoized category emblem path (avoids ResourceLocation + string concat every frame). */
    public static ResourceLocation categoryIcon(final ResourceLocation categoryId) {
        synchronized (CATEGORY_ICON_CACHE) {
            ResourceLocation cached = CATEGORY_ICON_CACHE.get(categoryId);
            if (cached != null) {
                return cached;
            }
            ResourceLocation built = PlatformCompat.id(
                    categoryId.getNamespace(), "textures/gui/categories/" + categoryId.getPath() + ".png");
            CATEGORY_ICON_CACHE.put(categoryId, built);
            return built;
        }
    }

    /** RGB → ARGB opaque. */
    public static int opaque(final int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    /** Replaces alpha channel (0..255) while preserving RGB. */
    public static int withAlpha(final int rgbOrArgb, final int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgbOrArgb & 0xFFFFFF);
    }

    /** Replaces alpha channel from normalized float [0, 1]. */
    public static int withAlphaF(final int rgbOrArgb, final float alpha) {
        float a = Float.isNaN(alpha) ? 0.0F : Math.max(0.0F, Math.min(1.0F, alpha));
        return withAlpha(rgbOrArgb, Math.round(a * 255.0F));
    }

    /** Multiplies existing alpha by {@code factor} in [0, 1] (for crossfades & staggered entrances). */
    public static int scaleAlpha(final int argb, final float factor) {
        float f = Float.isNaN(factor) ? 0.0F : Math.max(0.0F, Math.min(1.0F, factor));
        int a = Math.round(((argb >>> 24) & 0xFF) * f);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    /** Linear RGB interpolation (opaque ARGB result). */
    public static int mixRgb(final int a, final int b, final float t) {
        float f = Float.isNaN(t) ? 0.0F : Math.max(0.0F, Math.min(1.0F, t));
        int r = Math.round(((a >> 16) & 0xFF) * (1.0F - f) + ((b >> 16) & 0xFF) * f);
        int g = Math.round(((a >> 8) & 0xFF) * (1.0F - f) + ((b >> 8) & 0xFF) * f);
        int bl = Math.round((a & 0xFF) * (1.0F - f) + (b & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Linear ARGB interpolation including alpha (for animated fades & state transitions). */
    public static int mixArgb(final int a, final int b, final float t) {
        float f = Float.isNaN(t) ? 0.0F : Math.max(0.0F, Math.min(1.0F, t));
        int al = Math.round(((a >>> 24) & 0xFF) * (1.0F - f) + ((b >>> 24) & 0xFF) * f);
        int r = Math.round(((a >> 16) & 0xFF) * (1.0F - f) + ((b >> 16) & 0xFF) * f);
        int g = Math.round(((a >> 8) & 0xFF) * (1.0F - f) + ((b >> 8) & 0xFF) * f);
        int bl = Math.round((a & 0xFF) * (1.0F - f) + (b & 0xFF) * f);
        return (al << 24) | (r << 16) | (g << 8) | bl;
    }

    /** Multiplies RGB brightness while keeping alpha. */
    public static int brightness(final int argb, final float factor) {
        float f = Math.max(0.0F, factor);
        int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * f));
        int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * f));
        int b = Math.min(255, Math.round((argb & 0xFF) * f));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
