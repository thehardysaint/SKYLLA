package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.HudLayoutMath;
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
 */
public final class SettingsPopover {
    private record ToggleSpec(String labelKey, BooleanSupplier getter, Consumer<Boolean> setter, String tipKey) {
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
                    }));
            btn.tooltip(() -> List.of(Component.translatable(spec.tipKey())));
        }
    }

    private RuneMenuButton register(final RuneMenuButton b) {
        buttons.add(host.addShellWidget(b));
        return b;
    }

    public void setVisible(final boolean visible) {
        for (RuneMenuButton b : buttons) {
            b.visible = visible;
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
        refreshLabels();
    }

    public void refreshLabels() {
        anchorButton.setMessage(Component.translatable(SkyllaClientConfig.hudAnchor().translationKey()));
        scaleDownButton.active = SkyllaClientConfig.hudScale() > HudLayoutMath.MIN_SCALE + 0.01D;
        scaleUpButton.active = SkyllaClientConfig.hudScale() < HudLayoutMath.MAX_SCALE - 0.01D;
        for (int i = 0; i < TOGGLES.size(); i++) {
            boolean on = TOGGLES.get(i).getter().getAsBoolean();
            RuneMenuButton btn = buttons.get(4 + i);
            btn.setMessage(Component.translatable(on ? "state.skylla.yes" : "state.skylla.no"));
            btn.setSelected(on);
            btn.setAccent(on ? RuneTheme.STATUS_ACTIVE : RuneTheme.BORDER_LIGHT);
        }
    }

    public void render(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (bounds.isEmpty()) {
            return;
        }
        refreshLabels();
        g.fill(bounds.x() - 3, bounds.y() - 3, bounds.right() + 3, bounds.bottom() + 3, 0x7705040B);
        RuneTheme.drawPanel(g, bounds.x(), bounds.y(), bounds.w(), bounds.h());
        g.fill(bounds.x() + 1, bounds.y() + 1, bounds.right() - 1, bounds.y() + 18, RuneTheme.HEADER_BG);
        GuiDraw.drawTrimmed(g, host.uiFont(), Component.translatable("gui.skylla.settings.title"),
                bounds.x() + 8, bounds.y() + 6, bounds.w() - 16, RuneTheme.TEXT_PRIMARY);

        Font font = host.uiFont();
        int x = bounds.x() + 8;
        int w = bounds.w() - 16;
        int y = anchorButton.getY() + 4;
        g.drawString(font, Component.translatable("gui.skylla.settings.anchor"), x, y, RuneTheme.TEXT_SECONDARY, false);

        y = scaleDownButton.getY() + 4;
        g.drawString(font, Component.translatable("gui.skylla.settings.scale"), x, y, RuneTheme.TEXT_SECONDARY, false);
        String scaleTxt = String.format(Locale.ROOT, "%.2fx", SkyllaClientConfig.hudScale());
        int midX = scaleDownButton.getX() - 4 - resetPosButton.getX() - resetPosButton.getWidth();
        if (midX >= 20) {
            g.drawString(font, scaleTxt,
                    resetPosButton.getX() + resetPosButton.getWidth() + (midX - font.width(scaleTxt)) / 2,
                    y, RuneTheme.ACCENT_PURPLE, false);
        }

        g.fill(x, separatorY, x + w, separatorY + 1, RuneTheme.DIVIDER);
        for (int i = 0; i < TOGGLES.size(); i++) {
            RuneMenuButton btn = buttons.get(4 + i);
            GuiDraw.drawTrimmed(g, font, Component.translatable(TOGGLES.get(i).labelKey()),
                    x, btn.getY() + 4, btn.getX() - x - 6, RuneTheme.TEXT_SECONDARY);
        }
    }

    public void renderTooltips(final GuiGraphics g, final int mouseX, final int mouseY) {
        for (RuneMenuButton b : buttons) {
            b.renderTooltipIfHovered(g, host.uiFont(), mouseX, mouseY);
        }
    }

    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return bounds.contains(mouseX, mouseY);
    }
}
