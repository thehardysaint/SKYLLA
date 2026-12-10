package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.SkyllaFabricNetwork;
import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.client.ClientRuneStatusCache;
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
 * <p>Runs only on the physical client ({@code client} entrypoint), so it may touch client-only types.
 * It installs the client half of the shared {@link PacketSender} transport and registers a receiver per
 * client-bound channel. The packets themselves and the side/threading rules are shared code, so this
 * class stays purely mechanical.</p>
 */
public final class SkyllaFabricClient implements ClientModInitializer {
    private SkyllaFabricClient() {
    }

    @Override
    public void onInitializeClient() {
        Skylla.LOGGER.debug("SKYLLA client bootstrap (Fabric)");

        // Client intents (purchase / activate / ascend / sell / open chest) out to the server.
        PacketSender.installClient(SkyllaFabricClient::sendToServer);

        SkyllaFabricNetwork.registerClientReceivers((id, packet) ->
                PacketContext.dispatch(new ClientContext(), packet));

        // HUD state must not survive a world change, or a stale profile paints the next server's HUD.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientProfileCache.clear();
            ClientEconomyCache.clear();
            ClientRuneStatusCache.clear();
        });
    }

    private static void sendToServer(final Object packet) {
        ResourceLocation id = SkyllaFabricNetwork.clientBoundChannelFor(packet);
        if (id == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        SkyllaFabricNetwork.encodeOutbound(packet, buf);
        ClientPlayNetworking.send(id, buf);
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
