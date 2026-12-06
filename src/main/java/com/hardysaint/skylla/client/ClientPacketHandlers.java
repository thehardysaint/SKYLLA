package com.hardysaint.skylla.client;

import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;

/**
 * Client-only packet handlers. Loaded solely through {@code DistExecutor} on {@code Dist.CLIENT}.
 */
public final class ClientPacketHandlers {
    private ClientPacketHandlers() {
    }

    public static void handleProfileSync(final S2CSyncProfilePacket packet) {
        ClientProfileCache.accept(new ClientRuneSnapshot(
                packet.revision(),
                packet.runicCoins(),
                packet.totalCoinsEarned(),
                packet.totalCoinsSpent(),
                packet.discoveredRunes(),
                packet.ownedRunes(),
                packet.activeRunes(),
                packet.discoveryProgress()
        ));
    }
}
