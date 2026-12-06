package com.hardysaint.skylla.client;

import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import net.minecraft.Util;

import javax.annotation.Nullable;

/**
 * Client-thread cache of the latest server-synced economy snapshot and most recent Rune Chest reveal.
 * Cleared on logout so prices, odds, and reveals never leak between servers or worlds.
 */
public final class ClientEconomyCache {
    public static final long CHEST_REVEAL_DURATION_MS = 10_000L;

    public record ChestReveal(S2CChestOpenedPacket packet, long receivedAtMillis) {
        public boolean isFresh() {
            return Util.getMillis() - receivedAtMillis <= CHEST_REVEAL_DURATION_MS;
        }
    }

    private static ClientEconomySnapshot snapshot = ClientEconomySnapshot.unsynced();
    @Nullable
    private static ChestReveal lastChestReveal;

    private ClientEconomyCache() {
    }

    public static ClientEconomySnapshot get() {
        return snapshot;
    }

    /** Public (and free of client-only imports) so headless GameTests can drive economy cache updates. */
    public static void accept(final ClientEconomySnapshot incoming) {
        snapshot = incoming;
    }

    @Nullable
    public static ChestReveal lastChestReveal() {
        return lastChestReveal != null && lastChestReveal.isFresh() ? lastChestReveal : null;
    }

    public static void acceptChestReveal(final S2CChestOpenedPacket packet) {
        lastChestReveal = new ChestReveal(packet, Util.getMillis());
    }

    public static void clearChestReveal() {
        lastChestReveal = null;
    }

    public static void clear() {
        snapshot = ClientEconomySnapshot.unsynced();
        lastChestReveal = null;
    }
}
