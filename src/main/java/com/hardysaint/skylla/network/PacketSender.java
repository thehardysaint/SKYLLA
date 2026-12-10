package com.hardysaint.skylla.network;

import net.minecraft.server.level.ServerPlayer;

/**
 * The one operation that genuinely differs between loaders: putting a packet on the wire to a specific
 * player (Forge {@code SimpleChannel.send(PacketDistributor.PLAYER…)}, Fabric
 * {@code ServerPlayNetworking.send(…)}).
 *
 * <p>Everything else about SKYLLA's networking — packet layout, the encode/decode codecs, the side and
 * threading rules, the rate limits, and the decision of *which* payload to emit — is loader-neutral and
 * lives in the shared source set. Services in shared code therefore call {@link #toPlayer} and never
 * touch a loader channel directly.</p>
 *
 * <p>The concrete implementation is installed once by each loader's entrypoint during initialisation.
 * Calls before installation are dropped; that can only happen during startup, before any player exists.</p>
 */
public final class PacketSender {
    private static volatile Sender sender;

    private PacketSender() {
    }

    /** Functional contract a loader implements. */
    public interface Sender {
        void toPlayer(ServerPlayer player, Object packet);

        /** Broadcast to every connected player. Used by server-wide state resyncs. */
        void toAll(net.minecraft.server.MinecraftServer server, Object packet);
    }

    /** Client-side transport for the player's own intents. */
    public interface ClientSender {
        void toServer(Object packet);
    }

    private static volatile ClientSender clientSender;

    /** Installed by the client initialiser on each loader. */
    public static void installClient(final ClientSender implementation) {
        clientSender = implementation;
    }

    /**
     * Sends a client intent (purchase, activate, ascend, sell, open chest…) to the server.
     *
     * <p>Every one of these is a request, not a mutation: the server re-validates the player, the coin
     * balance, the rate limit and the rune state before anything changes.</p>
     */
    public static void toServer(final Object packet) {
        ClientSender current = clientSender;
        if (current == null || packet == null) {
            return;
        }
        current.toServer(packet);
    }

    /** Installed once per loader from its entrypoint. */
    public static void install(final Sender implementation) {
        sender = implementation;
    }

    /** Sends {@code packet} to exactly one player. No-op if the transport is not installed yet. */
    public static void toPlayer(final ServerPlayer player, final Object packet) {
        Sender current = sender;
        if (current == null || player == null || packet == null) {
            return;
        }
        current.toPlayer(player, packet);
    }

    /** Sends {@code packet} to every connected player. No-op if the transport is not installed yet. */
    public static void toAll(final net.minecraft.server.MinecraftServer server, final Object packet) {
        Sender current = sender;
        if (current == null || server == null || packet == null) {
            return;
        }
        current.toAll(server, packet);
    }

    /** True once a loader has installed its transport; used by diagnostics and tests. */
    public static boolean isInstalled() {
        return sender != null;
    }
}
