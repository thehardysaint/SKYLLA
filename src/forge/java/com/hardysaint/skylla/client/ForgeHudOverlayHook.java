package com.hardysaint.skylla.client;

import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Forge's overlay hook for the ability HUD.
 *
 * <p>All the rendering lives in the shared {@link SkyllaHudOverlay}; this class only decides <em>when</em>
 * to call it, using Forge's overlay event. Fabric supplies the same timing from its own hook, so the two
 * can never draw different things — only at the same moment by different means.</p>
 *
 * <p>Drawing after the hotbar (rather than at a fixed screen position) keeps the chips anchored to the
 * player's actual HUD layout, including when a resource pack moves it.</p>
 */
public final class ForgeHudOverlayHook {
    private ForgeHudOverlayHook() {
    }

    @SubscribeEvent
    public static void onRenderOverlay(final RenderGuiOverlayEvent.Post event) {
        if (!VanillaGuiOverlay.HOTBAR.id().equals(event.getOverlay().id())) {
            return;
        }
        SkyllaHudOverlay.onRenderOverlay(event.getGuiGraphics(), event.getWindow());
    }
}
