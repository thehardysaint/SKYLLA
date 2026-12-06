package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.Skylla;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Shared SKYLLA visual identity (v0.2.0 Astral Constellation): deep-space obsidian canvas,
 * beveled charcoal-violet glass panels, and luminous category/rarity accents.
 * Colors are ARGB unless suffixed {@code Rgb}.
 */
public final class RuneTheme {
    public static final ResourceLocation UNKNOWN_RUNE_ICON = Skylla.id("textures/gui/runes/rune_unknown.png");

    public static final ResourceLocation TEX_SOFT_GLOW = Skylla.id("textures/gui/tree/soft_glow.png");
    public static final ResourceLocation TEX_OCT_RING = Skylla.id("textures/gui/tree/oct_ring.png");
    public static final ResourceLocation TEX_OCT_DISC = Skylla.id("textures/gui/tree/oct_disc.png");
    public static final ResourceLocation TEX_SPARKLE = Skylla.id("textures/gui/tree/sparkle.png");
    public static final ResourceLocation TEX_NEXUS_SIGIL = Skylla.id("textures/gui/tree/nexus_sigil.png");

    // Canvas & shell
    public static final int CANVAS_BG = 0xFF090812;
    public static final int CANVAS_VIGNETTE = 0x55100C1C;
    public static final int SHELL_BG = 0xF2100E18;
    public static final int PANEL_BG = 0xF216141F;
    public static final int PANEL_SOLID = 0xFF16141F;
    public static final int PANEL_INNER = 0xFF1D1928;
    public static final int PANEL_RAISED = 0xFF241E33;
    public static final int HEADER_BG = 0xFA1B1626;
    public static final int FOOTER_BG = 0xF514111E;

    public static final int BORDER_DARK = 0xFF0A080F;
    public static final int BORDER_MID = 0xFF3A324E;
    public static final int BORDER_LIGHT = 0xFF655486;
    public static final int BORDER_GLOW = 0xFF8B6CC7;
    public static final int DIVIDER = 0xFF2D263C;

    public static final int GRID_MINOR = 0x142A223E;
    public static final int GRID_MAJOR = 0x263A2E54;
    public static final int GRID_AXIS = 0x3E4B3D6B;

    // Accents
    public static final int ACCENT_PURPLE = 0xFFA97BFF;
    public static final int ACCENT_PURPLE_SOFT = 0xFF8B5CF6;
    public static final int ACCENT_MYTHICAL = 0xFFF45B9A;
    public static final int COIN_GOLD = 0xFFF0B35A;
    public static final int COIN_BRIGHT = 0xFFFFD98A;

    // Text
    public static final int TEXT_PRIMARY = 0xFFEFEAF7;
    public static final int TEXT_SECONDARY = 0xFFBDB3CF;
    public static final int TEXT_MUTED = 0xFF867D99;
    public static final int TEXT_LOCKED = 0xFF5C556C;

    // Interactive surfaces
    public static final int ROW_BG = 0xFF1E1A29;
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

    private RuneTheme() {
    }

    /** Draws a crisp beveled charcoal panel with a subtle violet top-left highlight. */
    public static void drawPanel(final GuiGraphics g, final int x, final int y, final int w, final int h) {
        if (w <= 2 || h <= 2) {
            return;
        }
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, BORDER_DARK);
        g.fill(x, y, x + w, y + h, BORDER_MID);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, BORDER_LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, BORDER_LIGHT);
    }

    /** Draws an inset well (search bars, scroll viewports, odds tables). */
    public static void drawInset(
            final GuiGraphics g, final int x, final int y, final int w, final int h,
            final boolean focused, final int fillColor) {
        if (w <= 2 || h <= 2) {
            return;
        }
        g.fill(x, y, x + w, y + h, focused ? ACCENT_PURPLE_SOFT : BORDER_MID);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fillColor);
    }

    /** Draws a 32x32 rune texture at 16x16 using an exact 2:1 nearest-neighbor scale. */
    public static void drawRuneIcon16(final GuiGraphics g, final ResourceLocation icon, final int x, final int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(0.5F, 0.5F, 1.0F);
        g.blit(icon, 0, 0, 0.0F, 0.0F, 32, 32, 32, 32);
        g.pose().popPose();
    }

    /** Draws a 32x32 rune texture at its native size. */
    public static void drawRuneIcon32(final GuiGraphics g, final ResourceLocation icon, final int x, final int y) {
        g.blit(icon, x, y, 0.0F, 0.0F, 32, 32, 32, 32);
    }

    /** Draws a 32x32 rune texture scaled smoothly into a {@code size x size} box at (x, y). */
    public static void drawRuneIconScaled(
            final GuiGraphics g, final ResourceLocation icon,
            final float x, final float y, final float size) {
        if (size <= 0.5F) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(size / 32.0F, size / 32.0F, 1.0F);
        g.blit(icon, 0, 0, 0.0F, 0.0F, 32, 32, 32, 32);
        g.pose().popPose();
    }

    public static ResourceLocation categoryIcon(final ResourceLocation categoryId) {
        return ResourceLocation.fromNamespaceAndPath(
                categoryId.getNamespace(), "textures/gui/categories/" + categoryId.getPath() + ".png");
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

    /** Linear RGB interpolation (opaque ARGB result). */
    public static int mixRgb(final int a, final int b, final float t) {
        float f = Math.max(0.0F, Math.min(1.0F, t));
        int r = Math.round(((a >> 16) & 0xFF) * (1.0F - f) + ((b >> 16) & 0xFF) * f);
        int g = Math.round(((a >> 8) & 0xFF) * (1.0F - f) + ((b >> 8) & 0xFF) * f);
        int bl = Math.round((a & 0xFF) * (1.0F - f) + (b & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Multiplies RGB brightness while keeping alpha. */
    public static int brightness(final int argb, final float factor) {
        int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * factor));
        int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * factor));
        int b = Math.min(255, Math.round((argb & 0xFF) * factor));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
