package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.SkyllaFabricNetwork;
import com.hardysaint.skylla.network.PacketSender;
import com.hardysaint.skylla.network.packet.PacketContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * Fabric client wiring.
 *
 * <p>Runs only on the physical client ({@code client} entrypoint), so it may touch client-only types. It
 * installs the client half of the shared {@link PacketSender} transport and registers a receiver per
 * client-bound channel. The packets themselves and the side/threading rules are shared code, so this class
 * stays purely mechanical.</p>
 */
public final class SkyllaFabricClient implements ClientModInitializer {
    private SkyllaFabricClient() {
    }

    @Override
    public void onInitializeClient() {
        Skylla.LOGGER.debug("SKYLLA client bootstrap (Fabric)");

        // Client intents (purchase / activate / ascend / sell / open chest) out to the server.
        PacketSender.installClient(SkyllaFabricClient::sendToServer);

        // Install the keybinds into Options -> Controls.
        com.hardysaint.skylla.client.keybind.SkyllaFabricKeyBindings.register();

        SkyllaFabricNetwork.registerClientReceivers(SkyllaFabricClient::receive);

        // HUD state must not survive a world change, or a stale profile paints the next server's HUD.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientProfileCache.clear();
            ClientEconomyCache.clear();
            ClientRuneStatusCache.clear();
        });
    }

    /** Applies one client-bound payload, then lets the shared rules decide where the work runs. */
    private static void receive(final ResourceLocation channel, final FriendlyByteBuf buf) {
        Object packet = SkyllaFabricNetwork.decodeClientBound(channel, buf);
        if (packet != null) {
            PacketContext.dispatch(new ClientContext(), packet);
        }
    }

    private static void sendToServer(final Object packet) {
        ResourceLocation channel = SkyllaFabricNetwork.channelFor(packet.getClass());
        if (channel == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        SkyllaFabricNetwork.encode(packet, buf);
        ClientPlayNetworking.send(channel, buf);
    }

    /** Fabric client-side context: on a physical client, and hops work onto the render thread. */
    private record ClientContext() implements PacketContext {
        @Override
        public boolean isClientSide() {
            return true;
        }

        @Override
        public void enqueue(final Runnable work) {
            Minecraft.getInstance().execute(work);
        }
    }
}
