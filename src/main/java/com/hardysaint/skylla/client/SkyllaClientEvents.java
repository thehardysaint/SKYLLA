package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.gui.RuneMenuScreen;
import com.hardysaint.skylla.client.gui.SkillTreeView;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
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
    public static void onClientLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
        ClientProfileCache.clear();
        ClientEconomyCache.clear();
        ClientRuneStatusCache.clear();
        SkillTreeView.clearSessionCamera();
    }
}
