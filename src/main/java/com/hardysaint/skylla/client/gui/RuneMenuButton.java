package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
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

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Charcoal/violet SKYLLA button with optional 16px atlas icon, spring-eased selected underline,
 * frame-rate-independent hover sheen, tactile press bloom, disabled state, and deferred rich tooltip.
 */
public class RuneMenuButton extends AbstractWidget {
    private final Runnable onPress;
    private int accentRgb;
    private boolean selected;
    private final UiAnimMath.Spring hoverSpring = new UiAnimMath.Spring(0.0F);
    private final UiAnimMath.Spring selectSpring = new UiAnimMath.Spring(0.0F);
    private final UiAnimMath.Spring pressSpring = new UiAnimMath.Spring(0.0F);
    @Nullable
    private ResourceLocation icon;
    @Nullable
    private Supplier<List<Component>> tooltipSupplier;
    private boolean quietClick;

    @Nullable
    private Component cachedMessage;
    private String cachedPlain = "";
    @Nullable
    private String cachedTrimmed;
    private int cachedAvailW = -1;
    private int cachedTextEpoch = -1;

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
    public void setMessage(final Component message) {
        // Per-frame layout sync (settings toggles, inspector actions) re-applies static labels;
        // keep measured plain/trimmed text caches intact when the Component instance is unchanged.
        if (message == getMessage()) {
            return;
        }
        super.setMessage(message);
        this.cachedMessage = null;
        this.cachedTrimmed = null;
    }

    @Override
    public void onClick(final double mouseX, final double mouseY) {
        if (this.active) {
            pressSpring.snap(1.0F);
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
        if (w != this.width) {
            this.cachedTrimmed = null;
        }
        setX(x);
        setY(y);
        this.width = Math.max(1, w);
        this.height = Math.max(1, h);
    }

    @Override
    protected void renderWidget(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        double dt = UiClock.dt();
        boolean hovered = this.active && this.isHovered();
        float hoverBlend = hoverSpring.step(hovered ? 1.0F : 0.0F, 22.0F, dt);
        float selectBlend = selectSpring.step(selected ? 1.0F : 0.0F, 18.0F, dt);
        float pressBlend = pressSpring.step(0.0F, 16.0F, dt);

        float focus = Math.max(hoverBlend, selectBlend * 0.65F);
        int accent = RuneTheme.opaque(accentRgb);
        int border = !this.active ? RuneTheme.BORDER_MID
                : RuneTheme.mixArgb(
                        RuneTheme.mixRgb(RuneTheme.BORDER_MID, RuneTheme.BORDER_LIGHT, hoverBlend),
                        accent, selectBlend);
        int bg = !this.active ? 0xFF17141E
                : RuneTheme.mixArgb(
                        RuneTheme.mixRgb(RuneTheme.ROW_BG, RuneTheme.ROW_HOVER, hoverBlend),
                        RuneTheme.mixRgb(RuneTheme.ROW_SELECTED, accent, 0.14F + 0.10F * pressBlend),
                        selectBlend);

        int x = getX();
        int y = getY();
        GuiDraw.rect(g, x, y, x + width, y + height, RuneTheme.BORDER_DARK);
        if (width > 2 && height > 2) {
            GuiDraw.rect(g, x + 1, y + 1, x + width - 1, y + height - 1, border);
        }
        if (width > 4 && height > 4) {
            GuiDraw.rect(g, x + 2, y + 2, x + width - 2, y + height - 2, bg);
            // Specular top sheen grows with hover; selected underline glides open from the center.
            if (this.active && hoverBlend > 0.02F) {
                GuiDraw.rect(g, x + 2, y + 2, x + width - 2, y + 3,
                        RuneTheme.withAlphaF(accent, 0.28F * hoverBlend));
            }
            if (this.active && selectBlend > 0.02F) {
                float halfW = (width - 4) * 0.5F * selectBlend;
                float cx = x + width * 0.5F;
                GuiDraw.rect(g, cx - halfW, y + height - 3, cx + halfW, y + height - 2, accent);
            } else if (hoverBlend > 0.05F && this.active) {
                float halfW = (width - 4) * 0.5F * hoverBlend * 0.7F;
                float cx = x + width * 0.5F;
                GuiDraw.rect(g, cx - halfW, y + height - 3, cx + halfW, y + height - 2,
                        RuneTheme.withAlphaF(accent, 0.55F * hoverBlend));
            }
            if (this.active && pressBlend > 0.02F) {
                GuiDraw.rect(g, x + 2, y + 2, x + width - 2, y + height - 2,
                        RuneTheme.withAlphaF(accent, 0.18F * pressBlend));
                GuiDraw.softGlowAdditive(g, x + width * 0.5F, y + height * 0.5F,
                        Math.max(width, height) * 1.4F, RuneTheme.withAlphaF(accent, 0.28F * pressBlend));
            }
        }

        Font font = Minecraft.getInstance().font;
        int textColor = !this.active ? RuneTheme.TEXT_LOCKED
                : RuneTheme.mixRgb(RuneTheme.TEXT_SECONDARY, RuneTheme.TEXT_PRIMARY, focus);
        Component label = getMessage();
        int epoch = GuiDraw.textCacheEpoch();
        if (label != cachedMessage || epoch != cachedTextEpoch) {
            cachedMessage = label;
            cachedTextEpoch = epoch;
            cachedPlain = label.getString();
            cachedTrimmed = null;
            cachedAvailW = -1;
        }
        boolean hasText = !cachedPlain.isEmpty();
        int iconPad = (icon != null && hasText && width >= 44) ? 14 : 0;

        if (icon != null) {
            int ix = iconPad > 0 ? x + 5 : x + (width - 16) / 2;
            int iy = y + Math.max(1, (height - 16) / 2);
            if (this.active) {
                RuneIconAtlas.draw(g, icon, ix, iy, 16.0F);
            } else {
                GuiDraw.rect(g, ix, iy, ix + 16, iy + 16, RuneTheme.PANEL_INNER);
                GuiDraw.outline(g, ix, iy, 16, 16, RuneTheme.BORDER_MID);
            }
        }

        if (hasText && height >= 11 && width - iconPad > 10) {
            int availW = width - 8 - iconPad;
            if (cachedTrimmed == null || cachedAvailW != availW) {
                cachedAvailW = availW;
                cachedTrimmed = font.width(cachedPlain) > availW
                        ? font.plainSubstrByWidth(cachedPlain, Math.max(4, availW - font.width("…"))) + "…"
                        : cachedPlain;
            }
            String text = cachedTrimmed;
            int tx = iconPad > 0 ? x + 5 + 16 + 3 : x + (width - font.width(text)) / 2;
            if (iconPad == 0) {
                g.drawString(font, text, tx, y + (height - 8) / 2, textColor, false);
            } else {
                GuiDraw.drawTrimmed(g, font, text, tx, y + (height - 8) / 2,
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
