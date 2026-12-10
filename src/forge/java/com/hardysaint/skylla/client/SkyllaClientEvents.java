package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.gui.RuneMenuScreen;
import com.hardysaint.skylla.client.gui.RuneUiStateCache;
import com.hardysaint.skylla.client.gui.SkillTreeView;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.rune.tree.SkillTreeGraphCache;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Client-only FORGE bus listeners (registered exclusively on {@code Dist.CLIENT}).
 */
public final class SkyllaClientEvents {
    private SkyllaClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        SkyllaClientConfig.tickPendingSave();
        Minecraft mc = Minecraft.getInstance();
        while (SkyllaKeyBindings.OPEN_MENU.consumeClick()) {
            if (mc.player == null) {
                continue;
            }
            if (mc.screen instanceof RuneMenuScreen menu) {
                // Never close the menu while the player is typing in a search box (e.g. "lifesteal").
                if (!menu.isTextInputFocused()) {
                    mc.screen.onClose();
                }
            } else if (mc.screen == null) {
                mc.setScreen(new RuneMenuScreen());
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGuiPre(final RenderGuiEvent.Pre event) {
        // Forge fires RenderGuiEvent.Pre on every rendered frame (including while any Screen is open).
        // Advancing again from ScreenEvent.Render.Pre could overwrite dt after a slow Screen init/resize.
        UiClock.onFrameStart();
    }

    @SubscribeEvent
    public static void onClientLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
        ClientProfileCache.clear();
        ClientEconomyCache.clear();
        ClientEconomySnapshot.clearDerivedCaches();
        ClientRuneStatusCache.clear();
        SkillTreeView.clearSessionCamera();
        SkillTreeGraphCache.clear();
        RuneUiStateCache.clearSessionCache();
        SkyllaClientConfig.flushPendingSave();
        SkyllaHudOverlay.resetAnimations();
        UiClock.reset();
        ClientLang.clear();
    }
}
