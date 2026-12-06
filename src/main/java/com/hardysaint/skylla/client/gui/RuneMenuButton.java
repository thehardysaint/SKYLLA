package com.hardysaint.skylla.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Charcoal/violet SKYLLA button with optional 16px icon, selected-tab underline, smooth hover glow,
 * disabled state, and deferred rich tooltip. Every button executes a real callback.
 */
public class RuneMenuButton extends AbstractWidget {
    private final Runnable onPress;
    private int accentRgb;
    private boolean selected;
    private float hoverBlend;
    @Nullable
    private ResourceLocation icon;
    @Nullable
    private Supplier<List<Component>> tooltipSupplier;
    private boolean quietClick;

    public RuneMenuButton(
            final int x,
            final int y,
            final int width,
            final int height,
            final Component label,
            final int accentRgb,
            final Runnable onPress) {
        super(x, y, width, height, label);
        this.onPress = onPress;
        this.accentRgb = accentRgb & 0xFFFFFF;
    }

    public RuneMenuButton icon(@Nullable final ResourceLocation iconTexture) {
        this.icon = iconTexture;
        return this;
    }

    public RuneMenuButton tooltip(final Supplier<List<Component>> supplier) {
        this.tooltipSupplier = supplier;
        return this;
    }

    public RuneMenuButton tooltip(final Component... lines) {
        List<Component> copy = List.of(lines);
        this.tooltipSupplier = () -> copy;
        return this;
    }

    public RuneMenuButton quietClick() {
        this.quietClick = true;
        return this;
    }

    public void setSelected(final boolean value) {
        this.selected = value;
    }

    public boolean isSelected() {
        return selected;
    }

    public void setAccent(final int rgb) {
        this.accentRgb = rgb & 0xFFFFFF;
    }

    @Override
    public void onClick(final double mouseX, final double mouseY) {
        if (this.active) {
            onPress.run();
        }
    }

    @Override
    public void playDownSound(final SoundManager soundManager) {
        if (!quietClick) {
            soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, selected ? 1.15F : 1.0F));
        }
    }

    public void setBounds(final int x, final int y, final int w, final int h) {
        setX(x);
        setY(y);
        this.width = Math.max(1, w);
        this.height = Math.max(1, h);
    }

    @Override
    protected void renderWidget(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        boolean hovered = this.active && this.isHovered();
        hoverBlend = Mth.lerp(0.28F, hoverBlend, hovered ? 1.0F : 0.0F);

        int accent = RuneTheme.opaque(accentRgb);
        int border = !this.active ? RuneTheme.BORDER_MID
                : selected ? accent
                : RuneTheme.mixRgb(RuneTheme.BORDER_MID, RuneTheme.BORDER_LIGHT, hoverBlend);
        int bg = !this.active ? 0xFF17141E
                : selected ? RuneTheme.mixRgb(RuneTheme.ROW_SELECTED, accent, 0.12F)
                : RuneTheme.mixRgb(RuneTheme.ROW_BG, RuneTheme.ROW_HOVER, hoverBlend);

        int x = getX();
        int y = getY();
        g.fill(x, y, x + width, y + height, RuneTheme.BORDER_DARK);
        if (width > 2 && height > 2) {
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, border);
        }
        if (width > 4 && height > 4) {
            g.fill(x + 2, y + 2, x + width - 2, y + height - 2, bg);
        }
        if (selected && width > 4 && height > 4) {
            g.fill(x + 2, y + height - 3, x + width - 2, y + height - 2, accent);
        } else if (hoverBlend > 0.05F && this.active && width > 4) {
            g.fill(x + 2, y + 2, x + width - 2, y + 3, RuneTheme.withAlphaF(accent, 0.35F * hoverBlend));
        }

        Font font = Minecraft.getInstance().font;
        int textColor = !this.active ? RuneTheme.TEXT_LOCKED
                : (hovered || selected) ? RuneTheme.TEXT_PRIMARY : RuneTheme.TEXT_SECONDARY;
        Component label = getMessage();
        boolean hasText = !label.getString().isEmpty();
        int iconPad = (icon != null && hasText && width >= 44) ? 14 : 0;

        if (icon != null) {
            int ix = iconPad > 0 ? x + 5 : x + (width - 16) / 2;
            int iy = y + Math.max(1, (height - 16) / 2);
            if (this.active) {
                RuneTheme.drawRuneIcon16(g, icon, ix, iy);
            } else {
                g.fill(ix, iy, ix + 16, iy + 16, RuneTheme.PANEL_INNER);
                g.renderOutline(ix, iy, 16, 16, RuneTheme.BORDER_MID);
            }
        }

        if (hasText && height >= 11 && width - iconPad > 10) {
            int availW = width - 8 - iconPad;
            String text = font.width(label) > availW
                    ? font.plainSubstrByWidth(label.getString(), Math.max(4, availW - 6)) + "…"
                    : label.getString();
            int tx = iconPad > 0 ? x + 5 + 16 + 3 : x + (width - font.width(text)) / 2;
            if (iconPad == 0) {
                g.drawString(font, text, tx, y + (height - 8) / 2, textColor, false);
            } else {
                GuiDraw.drawTrimmed(g, font, Component.literal(text), tx, y + (height - 8) / 2,
                        Math.max(4, x + width - 3 - tx), textColor, false);
            }
        }
    }

    public void renderTooltipIfHovered(final GuiGraphics g, final Font font, final int mouseX, final int mouseY) {
        if (tooltipSupplier != null && this.visible && GuiDraw.inside(mouseX, mouseY, getX(), getY(), width, height)) {
            List<Component> lines = tooltipSupplier.get();
            if (lines != null && !lines.isEmpty()) {
                g.renderComponentTooltip(font, lines, mouseX, mouseY);
            }
        }
    }

    @Override
    protected void updateWidgetNarration(final NarrationElementOutput narrationElementOutput) {
        this.defaultButtonNarrationText(narrationElementOutput);
    }
}
