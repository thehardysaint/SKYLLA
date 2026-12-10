package com.hardysaint.skylla.network.packet;

import net.minecraft.server.level.ServerPlayer;

/**
 * The loader-neutral envelope a packet handler needs, and the template method that carries the whole
 * cross-loader contract for SKYLLA's protocol.
 *
 * <p>Every packet in this package is a plain record with {@code encode}/{@code decode} over vanilla
 * {@code FriendlyByteBuf} — that half is identical on Forge, NeoForge and Fabric, so it lives in the
 * shared source set. Only the *delivery* differs: Forge/NeoForge hand you a {@code NetworkEvent.Context}
 * with a sender and an {@code enqueueWork} queue; Fabric hands you a {@code PacketSender} and a
 * {@code ClientPacketListener}.</p>
 *
 * <p>So each packet implements exactly one of two methods:</p>
 * <ul>
 *   <li>{@link ServerBound#onServer(ServerPlayer)} — the server-authoritative intent, always re-validated
 *       by the service it calls;</li>
 *   <li>{@link ClientBound#onClient()} — the client-side application of a server push.</li>
 * </ul>
 *
 * <p>and {@link #dispatch} — which is written once, here — applies the scheduling rules that must hold on
 * all three loaders: client-bound payloads are ignored while playing on a dedicated server, and both
 * directions run their work on the game thread rather than the network thread.</p>
 *
 * <p>Do not move {@code dispatch} into a loader class: the whole point is that this ordering rule
 * (check side, then hop to the main thread, then handle) exists once instead of three times.</p>
 */
public interface PacketContext {

    /** True when the receiving side is a normal client, i.e. client-bound handlers should run. */
    boolean isClientSide();

    /** Runs {@code work} on the game thread, off the network thread. */
    void enqueue(Runnable work);

    /**
     * Delivers {@code packet} to the correct side, following the shared rules described above.
     *
     * @return true when the packet was accepted for handling (so the loader can mark it handled)
     */
    static boolean dispatch(final PacketContext context, final Object packet) {
        if (context == null || packet == null) {
            return false;
        }
        if (packet instanceof ClientBound clientBound) {
            if (!context.isClientSide()) {
                // A dedicated server received a client-bound payload: drop it rather than throwing.
                return false;
            }
            context.enqueue(clientBound::onClient);
            return true;
        }
        if (packet instanceof ServerBound serverBound) {
            context.enqueue(() -> serverBound.onServer(context.serverSender()));
            return true;
        }
        return false;
    }

    /** The player who sent this packet, or null when unavailable (client side, or a closed connection). */
    default ServerPlayer serverSender() {
        return null;
    }

    /** A server-authoritative intent: runs on the server thread with the sending player resolved. */
    interface ServerBound {
        void onServer(ServerPlayer sender);
    }

    /** A server push: applies state on the client thread. */
    interface ClientBound {
        void onClient();
    }
}
