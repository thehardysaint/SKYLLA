package com.hardysaint.skylla.client;

import java.util.Locale;

/**
 * Pure HUD chip layout across screen corners, scales, and compact mode.
 * Contains no {@code net.minecraft.client.*} imports so dedicated-server GameTests can verify bounds.
 */
public final class HudLayoutMath {
    public static final int BASE_CHIP_W = 68;
    public static final int BASE_CHIP_H = 20;
    public static final int COMPACT_CHIP_SIZE = 24;
    public static final int CHIP_GAP = 3;
    public static final double MIN_SCALE = 0.75D;
    public static final double MAX_SCALE = 1.50D;

    public enum Anchor {
        BOTTOM_RIGHT("gui.skylla.settings.anchor.bottom_right", true, true),
        BOTTOM_LEFT("gui.skylla.settings.anchor.bottom_left", false, true),
        TOP_LEFT("gui.skylla.settings.anchor.top_left", false, false),
        TOP_RIGHT("gui.skylla.settings.anchor.top_right", true, false);

        private final String translationKey;
        private final boolean right;
        private final boolean bottom;

        Anchor(final String translationKey, final boolean right, final boolean bottom) {
            this.translationKey = translationKey;
            this.right = right;
            this.bottom = bottom;
        }

        public String translationKey() {
            return translationKey;
        }

        public boolean isRight() {
            return right;
        }

        public boolean isBottom() {
            return bottom;
        }

        public Anchor next() {
            Anchor[] values = values();
            return values[(ordinal() + 1) % values.length];
        }

        public static Anchor fromName(final String name) {
            if (name != null) {
                String norm = name.trim().toUpperCase(Locale.ROOT);
                for (Anchor a : values()) {
                    if (a.name().equals(norm)) {
                        return a;
                    }
                }
            }
            return BOTTOM_RIGHT;
        }
    }

    public record Placement(int x, int y, int width, int height, int stepY, float scale) {
        public int chipY(final int index) {
            return y + index * stepY;
        }
    }

    private HudLayoutMath() {
    }

    public static double clampScale(final double scale) {
        if (Double.isNaN(scale) || scale < MIN_SCALE) {
            return MIN_SCALE;
        }
        return Math.min(MAX_SCALE, scale);
    }

    /** Snaps to clean quarter-steps so scaled 1px borders stay crisp. */
    public static double snapScale(final double scale) {
        return Math.round(clampScale(scale) * 4.0D) / 4.0D;
    }

    public static Placement compute(
            final int screenW,
            final int screenH,
            final Anchor anchorRaw,
            final int offsetX,
            final int offsetY,
            final double rawScale,
            final int chipCount,
            final boolean compact) {
        Anchor anchor = anchorRaw == null ? Anchor.BOTTOM_RIGHT : anchorRaw;
        int count = Math.max(0, chipCount);
        float scale = (float) snapScale(rawScale);
        int chipW = Math.round((compact ? COMPACT_CHIP_SIZE : BASE_CHIP_W) * scale);
        int chipH = Math.round((compact ? COMPACT_CHIP_SIZE : BASE_CHIP_H) * scale);
        int gap = Math.max(1, Math.round(CHIP_GAP * scale));
        int step = chipH + gap;
        int totalH = count <= 0 ? 0 : chipH + (count - 1) * step;

        int safeW = Math.max(1, screenW);
        int safeH = Math.max(1, screenH);
        chipW = Math.min(chipW, Math.max(1, safeW - 4));
        int maxStackH = Math.max(1, safeH - 4);
        if (count > 1 && totalH > maxStackH) {
            // Ultra-tiny windows: collapse gaps first, then shrink chip heights so the whole stack fits.
            int availForChips = Math.max(count, maxStackH - (count - 1));
            chipH = Math.max(1, Math.min(chipH, availForChips / count));
            gap = Math.max(0, Math.min(gap, (maxStackH - chipH * count) / (count - 1)));
            step = chipH + gap;
            totalH = Math.min(maxStackH, chipH * count + gap * (count - 1));
        } else if (count == 1) {
            chipH = Math.min(chipH, maxStackH);
            totalH = chipH;
        }

        int baseX = anchor.isRight() ? safeW - chipW - 8 : 8;
        int baseY;
        if (anchor.isBottom()) {
            // Above the hotbar / offhand slot by default.
            baseY = safeH - 44 - totalH;
        } else {
            baseY = 6;
        }

        int x = baseX + offsetX;
        int y = baseY + offsetY;
        x = Math.max(2, Math.min(Math.max(2, safeW - chipW - 2), x));
        y = Math.max(2, Math.min(Math.max(2, safeH - totalH - 2), y));
        return new Placement(x, y, chipW, chipH, step, scale);
    }
}
