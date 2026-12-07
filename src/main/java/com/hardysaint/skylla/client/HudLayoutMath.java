package com.hardysaint.skylla.client;

import java.util.Locale;

/**
 * Pure HUD chip layout across screen corners, scales, compact/minimal modes, vertical/horizontal
 * orientation, and {@code +N} overflow slots. Contains no {@code net.minecraft.client.*} imports so
 * dedicated-server GameTests can verify every bounds &amp; opacity invariant headlessly.
 */
public final class HudLayoutMath {
    public static final int BASE_CHIP_W = 68;
    public static final int MINIMAL_CHIP_W = 30;
    public static final int BASE_CHIP_H = 20;
    public static final int COMPACT_CHIP_SIZE = 24;
    public static final int CHIP_GAP = 3;
    public static final double MIN_SCALE = 0.75D;
    public static final double MAX_SCALE = 1.50D;

    public static final int MIN_MAX_CHIPS = 1;
    public static final int MAX_MAX_CHIPS = 8;
    public static final int MIN_HUD_OPACITY_PERCENT = 0;
    public static final int MAX_HUD_OPACITY_PERCENT = 100;
    public static final int MIN_MENU_OPACITY_PERCENT = 35;
    public static final int MAX_MENU_OPACITY_PERCENT = 100;
    /** Offset step for arrow-nudge buttons (4 px normal, 16 px with Shift). */
    public static final int NUDGE_STEP = 4;
    public static final int NUDGE_STEP_FAST = 16;

    public enum Orientation {
        VERTICAL("gui.skylla.settings.orientation.vertical"),
        HORIZONTAL("gui.skylla.settings.orientation.horizontal");

        private final String translationKey;

        Orientation(final String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }

        public boolean isHorizontal() {
            return this == HORIZONTAL;
        }

        public Orientation next() {
            return this == VERTICAL ? HORIZONTAL : VERTICAL;
        }

        public static Orientation fromName(final String name) {
            if (name != null && "HORIZONTAL".equals(name.trim().toUpperCase(Locale.ROOT))) {
                return HORIZONTAL;
            }
            return VERTICAL;
        }
    }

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

    /**
     * Resolved stack geometry. {@code width} / {@code height} remain the per-chip dimensions for
     * backward compatibility; {@link #chipX(int)} / {@link #chipY(int)} place any slot in either
     * orientation, and {@link #totalWidth()} / {@link #totalHeight()} give the full footprint.
     */
    public record Placement(
            int x, int y, int width, int height,
            int stepX, int stepY, float scale, boolean horizontal) {

        public int chipX(final int index) {
            return x + Math.max(0, index) * stepX;
        }

        public int chipY(final int index) {
            return y + Math.max(0, index) * stepY;
        }

        public int totalWidth(final int slotCount) {
            int n = Math.max(0, slotCount);
            return n == 0 ? 0 : width + (n - 1) * Math.abs(stepX);
        }

        public int totalHeight(final int slotCount) {
            int n = Math.max(0, slotCount);
            return n == 0 ? 0 : height + (n - 1) * Math.abs(stepY);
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

    public static int clampMaxChips(final int value) {
        return Math.max(MIN_MAX_CHIPS, Math.min(MAX_MAX_CHIPS, value));
    }

    public static int clampHudOpacityPercent(final int percent) {
        return Math.max(MIN_HUD_OPACITY_PERCENT, Math.min(MAX_HUD_OPACITY_PERCENT, percent));
    }

    public static int clampMenuOpacityPercent(final int percent) {
        return Math.max(MIN_MENU_OPACITY_PERCENT, Math.min(MAX_MENU_OPACITY_PERCENT, percent));
    }

    /**
     * Full-window outer ambient glows (alpha &lt;= 26/255) are visually lost beneath a near-opaque shell
     * over an opaque void backdrop (&lt; 2/255 surviving contribution at 90%+), so skip those two
     * full-screen additive passes unless the live world or translucent glass panels can show them.
     */
    public static boolean outerGlowVisible(final boolean liveBackdrop, final int menuOpacityPercent) {
        return liveBackdrop || clampMenuOpacityPercent(menuOpacityPercent) < 90;
    }

    /** Per-kind HUD visibility bitmask (bit 0 = SURGE, bit 1 = COOLDOWN, bit 2 = STANCE). */
    public static int kindMask(final boolean surges, final boolean cooldowns, final boolean stances) {
        return (surges ? 1 : 0) | (cooldowns ? 2 : 0) | (stances ? 4 : 0);
    }

    /** Opacity fraction in [0, 1] from a percentage; NaN-safe. */
    public static float opacityFactor(final int percent) {
        return Math.max(0, Math.min(100, percent)) / 100.0F;
    }

    /** Visible slot count when {@code total} statuses must fit into {@code maxChips} with a {@code +N} overflow slot. */
    public static int visibleStatusSlots(final int totalStatuses, final int maxChips) {
        int limit = clampMaxChips(maxChips);
        if (totalStatuses <= limit) {
            return Math.max(0, totalStatuses);
        }
        // Reserve the final slot for the "+N" overflow indicator.
        return Math.max(0, limit - 1);
    }

    public static int hiddenStatusCount(final int totalStatuses, final int maxChips) {
        return Math.max(0, totalStatuses - visibleStatusSlots(totalStatuses, maxChips));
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
        return compute(screenW, screenH, anchorRaw, offsetX, offsetY, rawScale, chipCount, compact,
                false, Orientation.VERTICAL);
    }

    /**
     * Computes chip placement for any corner, scale, compact/minimal width, and orientation.
     * Bottom anchors reserve the 44px hotbar strip when shrinking oversized stacks so chips never
     * slide underneath the hotbar on short windows; horizontal right-anchored rows grow right-to-left
     * so the highest-priority chip stays pinned to the outer corner.
     */
    public static Placement compute(
            final int screenW,
            final int screenH,
            final Anchor anchorRaw,
            final int offsetX,
            final int offsetY,
            final double rawScale,
            final int chipCount,
            final boolean compact,
            final boolean minimalWidth,
            final Orientation orientationRaw) {
        Anchor anchor = anchorRaw == null ? Anchor.BOTTOM_RIGHT : anchorRaw;
        boolean horizontal = !compact && orientationRaw != null && orientationRaw.isHorizontal();
        int count = Math.max(0, chipCount);
        float scale = (float) snapScale(rawScale);
        int baseW = compact ? COMPACT_CHIP_SIZE : minimalWidth ? MINIMAL_CHIP_W : BASE_CHIP_W;
        int baseH = compact ? COMPACT_CHIP_SIZE : BASE_CHIP_H;
        int chipW = Math.round(baseW * scale);
        int chipH = Math.round(baseH * scale);
        int gap = Math.max(1, Math.round(CHIP_GAP * scale));
        int stepX = horizontal ? (anchor.isRight() ? -(chipW + gap) : chipW + gap) : 0;
        int stepY = horizontal ? 0 : chipH + gap;

        int safeW = Math.max(1, screenW);
        int safeH = Math.max(1, screenH);
        int maxStackH = Math.max(1, safeH - (anchor.isBottom() ? 46 : 4));
        maxStackH = Math.max(Math.min(chipH, safeH - 4), maxStackH);
        int maxStackW = Math.max(1, safeW - 4);

        if (horizontal && count > 1) {
            int totalW = chipW + (count - 1) * (chipW + gap);
            if (totalW > maxStackW) {
                int availForChips = Math.max(count, maxStackW - (count - 1));
                chipW = Math.max(1, Math.min(chipW, availForChips / count));
                gap = Math.max(0, Math.min(gap, (maxStackW - chipW * count) / (count - 1)));
                stepX = anchor.isRight() ? -(chipW + gap) : chipW + gap;
            }
            chipH = Math.min(chipH, maxStackH);
        } else if (!horizontal && count > 1) {
            chipW = Math.min(chipW, maxStackW);
            int totalH = chipH + (count - 1) * (chipH + gap);
            if (totalH > maxStackH) {
                // Short windows: collapse gaps first, then shrink chip heights so the whole stack fits.
                int availForChips = Math.max(count, maxStackH - (count - 1));
                chipH = Math.max(1, Math.min(chipH, availForChips / count));
                gap = Math.max(0, Math.min(gap, (maxStackH - chipH * count) / (count - 1)));
                stepY = chipH + gap;
            }
        } else {
            chipW = Math.min(chipW, maxStackW);
            chipH = Math.min(chipH, maxStackH);
            stepX = horizontal ? (anchor.isRight() ? -chipW : chipW) : 0;
            stepY = horizontal ? 0 : chipH;
        }

        int totalW = horizontal && count > 0 ? chipW + (count - 1) * (chipW + gap) : chipW;
        int totalH = !horizontal && count > 0 ? chipH + (count - 1) * (chipH + gap) : chipH;
        if (count <= 0) {
            totalW = chipW;
            totalH = chipH;
        }

        int baseX = anchor.isRight() ? safeW - chipW - 8 : 8;
        int baseY = anchor.isBottom() ? safeH - 44 - totalH : 6;

        int minX = anchor.isRight() && horizontal ? 2 + totalW - chipW : 2;
        int maxX = horizontal
                ? Math.max(2, (anchor.isRight() ? safeW - chipW : safeW - totalW) - 2)
                : Math.max(2, safeW - chipW - 2);
        int loX = Math.min(minX, maxX);
        int hiX = Math.max(loX, maxX);
        int x = Math.max(loX, Math.min(hiX, baseX + offsetX));
        int y = Math.max(2, Math.min(Math.max(2, safeH - totalH - 2), baseY + offsetY));
        return new Placement(x, y, chipW, chipH, stepX, stepY, scale, horizontal);
    }
}
