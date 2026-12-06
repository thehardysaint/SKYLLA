package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.Skylla;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Shared SKYLLA visual identity: ancient dark charcoal stone with subtle violet bevels.
 * Colors are ARGB unless noted otherwise.
 */
public final class RuneTheme {
    public static final ResourceLocation UNKNOWN_RUNE_ICON = Skylla.id("textures/gui/runes/rune_unknown.png");

    public static final int PANEL_BG = 0xF216141D;
    public static final int PANEL_INNER = 0xFF1D1A26;
    public static final int BORDER_DARK = 0xFF0D0B12;
    public static final int BORDER_MID = 0xFF3A324B;
    public static final int BORDER_LIGHT = 0xFF5E4F7E;
    public static final int DIVIDER = 0xFF322B40;

    public static final int HEADER_BG = 0xFF201B2B;
    public static final int ACCENT_PURPLE = 0xFFA97BFF;
    public static final int ACCENT_MYTHICAL = 0xFFF45B9A;
    public static final int COIN_GOLD = 0xFFF0B35A;

    public static final int TEXT_PRIMARY = 0xFFEAE6F2;
    public static final int TEXT_SECONDARY = 0xFFB4ACC4;
    public static final int TEXT_MUTED = 0xFF7E768E;
    public static final int TEXT_LOCKED = 0xFF5D576B;

    public static final int ROW_BG = 0xFF211D2B;
    public static final int ROW_HOVER = 0xFF2E2740;
    public static final int ROW_SELECTED = 0xFF372D4D;

    public static final int STATUS_ACTIVE = 0xFF8CF7A1;
    public static final int STATUS_OWNED = 0xFFC69CFF;
    public static final int STATUS_DISCOVERED = 0xFF8C849E;
    public static final int STATUS_LOCKED = 0xFF4A4457;

    private RuneTheme() {
    }

    /** Draws a crisp beveled charcoal panel with a subtle violet top-left highlight. */
    public static void drawPanel(final GuiGraphics g, final int x, final int y, final int w, final int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, BORDER_DARK);
        g.fill(x, y, x + w, y + h, BORDER_MID);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL_BG);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, BORDER_LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, BORDER_LIGHT);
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

    /** RGB → ARGB opaque. */
    public static int opaque(final int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }
}
