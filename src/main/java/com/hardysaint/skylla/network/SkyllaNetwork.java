package com.hardysaint.skylla.network;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * Versioned SKYLLA network channel. Clients send intent-only requests; every gameplay and economy
 * mutation is re-validated on the server thread.
 */
public final class SkyllaNetwork {
    /** v2 (Milestone 4): adds Rune Store purchase, item selling, and authoritative economy sync. */
    public static final String PROTOCOL_VERSION = "2";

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

        CHANNEL.registerMessage(
                id++,
                S2CSyncProfilePacket.class,
                S2CSyncProfilePacket::encode,
                S2CSyncProfilePacket::decode,
                (packet, ctx) -> packet.handle(ctx));

        CHANNEL.registerMessage(
                id++,
                C2SSetRuneActivePacket.class,
                C2SSetRuneActivePacket::encode,
                C2SSetRuneActivePacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SPurchaseRunePacket.class,
                C2SPurchaseRunePacket::encode,
                C2SPurchaseRunePacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SSellItemsPacket.class,
                C2SSellItemsPacket::encode,
                C2SSellItemsPacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CSyncEconomyPacket.class,
                S2CSyncEconomyPacket::encode,
                S2CSyncEconomyPacket::decode,
                (packet, ctx) -> packet.handle(ctx));
    }
}
