package com.hardysaint.skylla.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Charcoal/violet SKYLLA button used for category filters, activation toggles, and closing the menu.
 * Every button executes a real callback; selected tabs are visually distinct from clickable buttons.
 */
public class RuneMenuButton extends AbstractWidget {
    private final Runnable onPress;
    private final int accentRgb;
    private boolean selected;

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
        this.selected = false;
    }

    public void setSelected(final boolean value) {
        this.selected = value;
    }

    @Override
    public void onClick(final double mouseX, final double mouseY) {
        if (!this.active) {
            return;
        }
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        onPress.run();
    }

    @Override
    protected void renderWidget(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        boolean hovered = this.active && this.isHovered();
        int border = selected ? RuneTheme.opaque(accentRgb)
                : hovered ? RuneTheme.BORDER_LIGHT : RuneTheme.BORDER_MID;
        int bg = !this.active ? 0xFF191720
                : selected ? 0xFF332847
                : hovered ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;

        g.fill(getX(), getY(), getX() + width, getY() + height, RuneTheme.BORDER_DARK);
        g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, border);
        g.fill(getX() + 2, getY() + 2, getX() + width - 2, getY() + height - 2, bg);

        if (selected) {
            g.fill(getX() + 2, getY() + height - 3, getX() + width - 2, getY() + height - 2, RuneTheme.opaque(accentRgb));
        }

        int textColor = !this.active ? RuneTheme.TEXT_LOCKED
                : (hovered || selected) ? RuneTheme.TEXT_PRIMARY : RuneTheme.TEXT_SECONDARY;
        Component label = getMessage();
        var font = Minecraft.getInstance().font;
        if (font.width(label) > width - 8) {
            String trimmed = font.plainSubstrByWidth(label.getString(), Math.max(4, width - 12)) + "…";
            g.drawCenteredString(font, trimmed, getX() + width / 2, getY() + (height - 8) / 2, textColor);
        } else {
            g.drawCenteredString(font, label, getX() + width / 2, getY() + (height - 8) / 2, textColor);
        }
    }

    @Override
    protected void updateWidgetNarration(final NarrationElementOutput narrationElementOutput) {
        this.defaultButtonNarrationText(narrationElementOutput);
    }
}
