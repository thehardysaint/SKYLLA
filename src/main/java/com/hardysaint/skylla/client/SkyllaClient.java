package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;

/**
 * Client-only bootstrap, invoked exclusively from {@code Dist.CLIENT} via {@code DistExecutor}.
 * No class in this package may be referenced directly from common/server code outside a dist guard.
 */
public final class SkyllaClient {
    private SkyllaClient() {
    }

    public static void init(final IEventBus modBus, final ModContainer container) {
        SkyllaClientConfig.register(container);
        modBus.addListener(SkyllaKeyBindings::register);
        MinecraftForge.EVENT_BUS.register(SkyllaClientEvents.class);
        MinecraftForge.EVENT_BUS.register(SkyllaHudOverlay.class);
    }
}
