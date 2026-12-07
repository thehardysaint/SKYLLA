package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.HudLayoutMath;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * In-menu Preferences popover. Every toggle writes {@code skylla-client.toml} immediately via
 * {@link SkyllaClientConfig} setters and updates live HUD/tree rendering on the same frame.
 *
 * <p>v0.2.2: static labels are resolved once; per-frame {@code refreshLabels} only touches widgets
 * when an anchor/scale/toggle bit actually changes, and the popover opens with a soft spring.</p>
 */
public final class SettingsPopover {
    private record ToggleSpec(Component label, BooleanSupplier getter, Consumer<Boolean> setter, Component tip) {
        ToggleSpec(final String labelKey, final BooleanSupplier getter, final Consumer<Boolean> setter, final String tipKey) {
            this(Component.translatable(labelKey), getter, setter, Component.translatable(tipKey));
        }
    }

    private static final Component TITLE = Component.translatable("gui.skylla.settings.title");
    private static final Component ANCHOR_LABEL = Component.translatable("gui.skylla.settings.anchor");
    private static final Component SCALE_LABEL = Component.translatable("gui.skylla.settings.scale");
    private static final Component YES_LABEL = Component.translatable("state.skylla.yes");
    private static final Component NO_LABEL = Component.translatable("state.skylla.no");
    private static final Component[] ANCHOR_LABELS;

    static {
        HudLayoutMath.Anchor[] anchors = HudLayoutMath.Anchor.values();
        ANCHOR_LABELS = new Component[anchors.length];
        for (HudLayoutMath.Anchor a : anchors) {
            ANCHOR_LABELS[a.ordinal()] = Component.translatable(a.translationKey());
        }
    }

    private static final List<ToggleSpec> TOGGLES = List.of(
            new ToggleSpec("gui.skylla.settings.hud_enabled",
                    SkyllaClientConfig::hudEnabled, SkyllaClientConfig::setHudEnabled, "gui.skylla.settings.tip.hud"),
            new ToggleSpec("gui.skylla.settings.hud_compact",
                    SkyllaClientConfig::hudCompact, SkyllaClientConfig::setHudCompact, "gui.skylla.settings.tip.compact"),
            new ToggleSpec("gui.skylla.settings.hud_ready_cooldowns",
                    SkyllaClientConfig::hudShowReadyCooldowns, SkyllaClientConfig::setHudShowReadyCooldowns, "gui.skylla.settings.tip.ready"),
            new ToggleSpec("gui.skylla.settings.reduced_motion",
                    SkyllaClientConfig::reducedMotion, SkyllaClientConfig::setReducedMotion, "gui.skylla.settings.tip.motion"),
            new ToggleSpec("gui.skylla.settings.remember_camera",
                    SkyllaClientConfig::rememberCamera, SkyllaClientConfig::setRememberCamera, "gui.skylla.settings.tip.camera"),
            new ToggleSpec("gui.skylla.settings.tree_labels",
                    SkyllaClientConfig::treeLabels, SkyllaClientConfig::setTreeLabels, "gui.skylla.settings.tip.labels")
    );

    private final RuneMenuScreen host;
    private final List<RuneMenuButton> buttons = new ArrayList<>();
    private Rect bounds = new Rect(0, 0, 0, 0);
    private int separatorY;
    private RuneMenuButton anchorButton;
    private RuneMenuButton scaleDownButton;
    private RuneMenuButton scaleUpButton;
    private RuneMenuButton resetPosButton;

    private boolean visible;
    private int lastAnchorOrdinal = -1;
    private int lastToggleMask = -1;
    private double lastScale = Double.NaN;
    private String cachedScaleText = "1.00x";
    private final UiAnimMath.Spring openSpring = new UiAnimMath.Spring(0.0F);
    private int[] baseButtonY = new int[0];
    private int lastSlideDy;

    public SettingsPopover(final RuneMenuScreen host) {
        this.host = host;
        anchorButton = register(new RuneMenuButton(0, 0, 60, 15, Component.empty(),
                RuneTheme.ACCENT_PURPLE, SkyllaClientConfig::cycleHudAnchor));
        scaleDownButton = register(new RuneMenuButton(0, 0, 18, 15, Component.literal("-"),
                RuneTheme.ACCENT_PURPLE, () -> SkyllaClientConfig.setHudScale(SkyllaClientConfig.hudScale() - 0.25D)));
        scaleUpButton = register(new RuneMenuButton(0, 0, 18, 15, Component.literal("+"),
                RuneTheme.ACCENT_PURPLE, () -> SkyllaClientConfig.setHudScale(SkyllaClientConfig.hudScale() + 0.25D)));
        resetPosButton = register(new RuneMenuButton(0, 0, 60, 15,
                Component.translatable("gui.skylla.settings.reset_offsets"),
                RuneTheme.BORDER_GLOW, SkyllaClientConfig::resetHudPosition));

        for (ToggleSpec spec : TOGGLES) {
            RuneMenuButton btn = register(new RuneMenuButton(0, 0, 40, 15, Component.empty(),
                    RuneTheme.STATUS_ACTIVE, () -> {
                        boolean next = !spec.getter().getAsBoolean();
                        spec.setter().accept(next);
                        refreshLabels();
                    }));
            List<Component> tip = List.of(spec.tip());
            btn.tooltip(() -> tip);
        }
    }

    private RuneMenuButton register(final RuneMenuButton b) {
        buttons.add(host.addShellWidget(b));
        return b;
    }

    public void setVisible(final boolean value) {
        if (value && !visible) {
            openSpring.snap(SkyllaClientConfig.reducedMotion() ? 1.0F : 0.0F);
        }
        this.visible = value;
        for (RuneMenuButton b : buttons) {
            b.visible = value;
        }
    }

    public void layout(final Rect newBounds) {
        this.bounds = newBounds;
        int x = bounds.x() + 8;
        int w = bounds.w() - 16;
        int y = bounds.y() + 22;

        // Row 1: HUD anchor
        int anchorW = Math.max(40, w - 58);
        anchorButton.setBounds(x + 58, y, anchorW, 15);
        y += 21;

        // Row 2: HUD scale & offsets
        int rightStart = x + w - 39;
        scaleDownButton.setBounds(rightStart, y, 18, 15);
        scaleUpButton.setBounds(rightStart + 21, y, 18, 15);
        resetPosButton.setBounds(x + 42, y, Math.max(24, rightStart - (x + 42) - 4), 15);
        y += 23;

        separatorY = y - 4;
        for (int i = 0; i < TOGGLES.size(); i++) {
            RuneMenuButton btn = buttons.get(4 + i);
            btn.setBounds(x + w - 34, y, 34, 15);
            y += 21;
        }
        if (baseButtonY.length != buttons.size()) {
            baseButtonY = new int[buttons.size()];
        }
        for (int i = 0; i < buttons.size(); i++) {
            baseButtonY[i] = buttons.get(i).getY();
        }
        lastSlideDy = 0;
        lastAnchorOrdinal = -1;
        lastToggleMask = -1;
        lastScale = Double.NaN;
        refreshLabels();
    }

    public void refreshLabels() {
        int anchorOrdinal = SkyllaClientConfig.hudAnchor().ordinal();
        if (anchorOrdinal != lastAnchorOrdinal) {
            lastAnchorOrdinal = anchorOrdinal;
            anchorButton.setMessage(ANCHOR_LABELS[anchorOrdinal]);
        }
        double scale = SkyllaClientConfig.hudScale();
        if (scale != lastScale) {
            lastScale = scale;
            scaleDownButton.active = scale > HudLayoutMath.MIN_SCALE + 0.01D;
            scaleUpButton.active = scale < HudLayoutMath.MAX_SCALE - 0.01D;
            cachedScaleText = String.format(Locale.ROOT, "%.2fx", scale);
        }
        int mask = 0;
        for (int i = 0; i < TOGGLES.size(); i++) {
            if (TOGGLES.get(i).getter().getAsBoolean()) {
                mask |= (1 << i);
            }
        }
        if (mask != lastToggleMask) {
            lastToggleMask = mask;
            for (int i = 0; i < TOGGLES.size(); i++) {
                boolean on = (mask & (1 << i)) != 0;
                RuneMenuButton btn = buttons.get(4 + i);
                btn.setMessage(on ? YES_LABEL : NO_LABEL);
                btn.setSelected(on);
                btn.setAccent(on ? RuneTheme.STATUS_ACTIVE : RuneTheme.BORDER_LIGHT);
            }
        }
    }

    public void render(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (bounds.isEmpty()) {
            return;
        }
        refreshLabels();
        float open = openSpring.step(1.0F, 18.0F, UiClock.dt());
        float af = Math.max(0.0F, Math.min(1.0F, open));
        int slideDy = openSpring.isSettled() ? 0 : Math.round((1.0F - UiAnimMath.easeOutCubic(af)) * 6.0F);
        // Keep child button hitboxes & drawn rects glued to the sliding popover panel.
        if (slideDy != lastSlideDy && baseButtonY.length == buttons.size()) {
            lastSlideDy = slideDy;
            for (int i = 0; i < buttons.size(); i++) {
                buttons.get(i).setY(baseButtonY[i] + slideDy);
            }
        }

        GuiDraw.rect(g, bounds.x() - 3, bounds.y() - 3 + slideDy, bounds.right() + 3, bounds.bottom() + 3 + slideDy,
                RuneTheme.scaleAlpha(0x7705040B, af));
        g.pose().pushPose();
        g.pose().translate(0.0F, slideDy, 0.0F);
        try {
            RuneTheme.drawPanel(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(),
                    RuneTheme.scaleAlpha(RuneTheme.PANEL_BG, af), RuneTheme.scaleAlpha(RuneTheme.BORDER_LIGHT, af));
            GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 1, bounds.right() - 1, bounds.y() + 18,
                    RuneTheme.scaleAlpha(RuneTheme.HEADER_BG, af));
            Font font = host.uiFont();
            GuiDraw.drawTrimmed(g, font, TITLE, bounds.x() + 8, bounds.y() + 6, bounds.w() - 16,
                    RuneTheme.scaleAlpha(RuneTheme.TEXT_PRIMARY, af));

            int x = bounds.x() + 8;
            int w = bounds.w() - 16;
            boolean shifted = baseButtonY.length == buttons.size();
            int y = (shifted ? baseButtonY[0] : anchorButton.getY()) + 4;
            int secondary = RuneTheme.scaleAlpha(RuneTheme.TEXT_SECONDARY, af);
            g.drawString(font, ANCHOR_LABEL, x, y, secondary, false);

            y = (shifted ? baseButtonY[1] : scaleDownButton.getY()) + 4;
            g.drawString(font, SCALE_LABEL, x, y, secondary, false);
            int midX = scaleDownButton.getX() - 4 - resetPosButton.getX() - resetPosButton.getWidth();
            if (midX >= 20) {
                g.drawString(font, cachedScaleText,
                        resetPosButton.getX() + resetPosButton.getWidth() + (midX - font.width(cachedScaleText)) / 2,
                        y, RuneTheme.scaleAlpha(RuneTheme.ACCENT_PURPLE, af), false);
            }

            GuiDraw.rect(g, x, separatorY, x + w, separatorY + 1, RuneTheme.scaleAlpha(RuneTheme.DIVIDER, af));
            for (int i = 0; i < TOGGLES.size(); i++) {
                RuneMenuButton btn = buttons.get(4 + i);
                int labelY = (shifted ? baseButtonY[4 + i] : btn.getY()) + 4;
                GuiDraw.drawTrimmed(g, font, TOGGLES.get(i).label(),
                        x, labelY, btn.getX() - x - 6, secondary);
            }
        } finally {
            g.pose().popPose();
        }
    }

    public void renderTooltips(final GuiGraphics g, final int mouseX, final int mouseY) {
        for (RuneMenuButton b : buttons) {
            b.renderTooltipIfHovered(g, host.uiFont(), mouseX, mouseY);
        }
    }

    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return visible && bounds.contains(mouseX, mouseY - lastSlideDy);
    }
}
