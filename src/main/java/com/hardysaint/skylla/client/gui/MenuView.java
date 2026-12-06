package com.hardysaint.skylla.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Contract for a full-window sub-view hosted inside {@link RuneMenuScreen}'s shell.
 * Widgets owned by a view are registered through the host screen so vanilla focus/narration still work.
 */
public interface MenuView {
    /** Recomputes layout and registers widgets on the host screen. */
    void init(final RuneMenuScreen host, final Rect area);

    default void tick() {
    }

    /** Draws the view background & content (widgets are rendered by the screen after background prep). */
    void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick);

    /** Draws content that must sit above widgets (lists, tooltips, popovers). */
    default void renderForeground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
    }

    default boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        return false;
    }

    default boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        return false;
    }

    default boolean mouseDragged(
            final double mouseX, final double mouseY, final int button, final double dragX, final double dragY) {
        return false;
    }

    default boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        return false;
    }

    default boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        return false;
    }

    default boolean keyReleased(final int keyCode, final int scanCode, final int modifiers) {
        return false;
    }

    default boolean capturesMouse(final double mouseX, final double mouseY) {
        return false;
    }

    default Component headerSubtitle() {
        return Component.empty();
    }

    default List<Component> footerHints() {
        return List.of();
    }
}
