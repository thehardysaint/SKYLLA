package com.hardysaint.skylla.client;

import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Client-only bootstrap, invoked exclusively from {@code Dist.CLIENT} via {@code DistExecutor}.
 * No class in this package may be referenced directly from common/server code outside a dist guard.
 */
public final class SkyllaClient {
    private SkyllaClient() {
    }

    public static void init(final IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(SkyllaClient::onClientLoggingOut);
    }

    private static void onClientLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
        ClientProfileCache.clear();
    }
}
