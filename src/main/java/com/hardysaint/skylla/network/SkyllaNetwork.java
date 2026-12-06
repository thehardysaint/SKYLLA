package com.hardysaint.skylla.network;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Versioned SKYLLA network channel. Clients send intent-only requests; every gameplay and economy
 * mutation is re-validated on the server thread.
 */
public final class SkyllaNetwork {
    public static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(Skylla.id("network"))
            .networkProtocolVersion(() -> PROTOCOL_VERSION)
            .clientAcceptedVersions(PROTOCOL_VERSION::equals)
            .serverAcceptedVersions(PROTOCOL_VERSION::equals)
            .simpleChannel();

    private static boolean registered;

    private SkyllaNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;

        CHANNEL.messageBuilder(S2CSyncProfilePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(S2CSyncProfilePacket::encode)
                .decoder(S2CSyncProfilePacket::decode)
                .consumerMainThread((packet, ctx) -> packet.handle(ctx))
                .add();

        CHANNEL.messageBuilder(C2SSetRuneActivePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSetRuneActivePacket::encode)
                .decoder(C2SSetRuneActivePacket::decode)
                .consumerMainThread((packet, ctx) -> packet.handle(ctx))
                .add();
    }
}
