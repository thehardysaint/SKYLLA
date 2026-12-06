package com.hardysaint.skylla.client;

/**
 * Client-thread cache of the latest server-synced economy snapshot. Cleared on logout so store prices
 * and sale values never leak between servers or worlds.
 */
public final class ClientEconomyCache {
    private static ClientEconomySnapshot snapshot = ClientEconomySnapshot.unsynced();

    private ClientEconomyCache() {
    }

    public static ClientEconomySnapshot get() {
        return snapshot;
    }

    static void accept(final ClientEconomySnapshot incoming) {
        snapshot = incoming;
    }

    static void clear() {
        snapshot = ClientEconomySnapshot.unsynced();
    }
}
