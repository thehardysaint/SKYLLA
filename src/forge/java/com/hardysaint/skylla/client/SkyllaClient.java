package com.hardysaint.skylla.client;

import com.hardysaint.skylla.client.gui.RuneIconAtlas;
import com.hardysaint.skylla.client.keybind.ForgeKeyBindingRegistration;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * Client-only bootstrap, invoked exclusively from {@code Dist.CLIENT} via {@code DistExecutor}.
 * No class in this package may be referenced directly from common/server code outside a dist guard.
 */
public final class SkyllaClient {
    private SkyllaClient() {
    }

    public static void init(final IEventBus modBus, final ModContainer container) {
        SkyllaClientConfig.register(container);
        // Client intents (purchase/activate/ascend/sell/open-chest) go through the shared transport.
        com.hardysaint.skylla.network.PacketSender.installClient(
                packet -> com.hardysaint.skylla.network.SkyllaNetwork.CHANNEL.sendToServer(packet));
        modBus.addListener((ModConfigEvent.Loading event) -> SkyllaClientConfig.onConfigEvent(event));
        modBus.addListener((ModConfigEvent.Reloading event) -> SkyllaClientConfig.onConfigEvent(event));
        modBus.addListener((ModConfigEvent.Unloading event) -> SkyllaClientConfig.onConfigEvent(event));
        modBus.addListener(ForgeKeyBindingRegistration::onRegisterKeyMappings);
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener(RuneIconAtlas.reloadListener()));
        MinecraftForge.EVENT_BUS.register(SkyllaClientEvents.class);
        MinecraftForge.EVENT_BUS.register(ForgeHudOverlayHook.class);
    }
}
