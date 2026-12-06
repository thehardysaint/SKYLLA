package com.hardysaint.skylla.client;

/**
 * Client-thread cache of the latest server-synced profile. Cleared on disconnect so data never
 * leaks between servers or single-player worlds.
 */
public final class ClientProfileCache {
    private static ClientRuneSnapshot snapshot = ClientRuneSnapshot.empty();

    private ClientProfileCache() {
    }

    public static ClientRuneSnapshot get() {
        return snapshot;
    }

    /**
     * Applies a snapshot only when its revision is not older than the cached one.
     * Public (and free of client-only imports) so dedicated-server GameTests can verify that
     * post-death / post-reload revisions are still accepted monotonically.
     */
    public static void accept(final ClientRuneSnapshot incoming) {
        // Ignore out-of-order packets from before the latest server mutation.
        if (incoming.revision() >= snapshot.revision()) {
            snapshot = incoming;
        }
    }

    public static void clear() {
        snapshot = ClientRuneSnapshot.empty();
    }
}
