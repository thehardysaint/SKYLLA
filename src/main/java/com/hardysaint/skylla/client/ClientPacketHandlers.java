package com.hardysaint.skylla.client;

import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import com.hardysaint.skylla.network.packet.S2CRuneProcPacket;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client-only packet handlers. Loaded solely through {@code DistExecutor} on {@code Dist.CLIENT}.
 */
public final class ClientPacketHandlers {
    private ClientPacketHandlers() {
    }

    public static void handleProfileSync(final S2CSyncProfilePacket packet) {
        Map<Integer, com.hardysaint.skylla.rune.LoadoutPreset> presets = new LinkedHashMap<>();
        for (com.hardysaint.skylla.rune.LoadoutPreset preset : packet.loadoutPresets()) {
            if (preset != null && com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(preset.slot())) {
                presets.put(preset.slot(), preset);
            }
        }
        ClientProfileCache.accept(new ClientRuneSnapshot(
                packet.revision(),
                packet.runicCoins(),
                packet.totalCoinsEarned(),
                packet.totalCoinsSpent(),
                packet.discoveredRunes(),
                packet.ownedRunes(),
                packet.activeRunes(),
                packet.discoveryProgress(),
                packet.resonance(),
                presets
        ));
    }

    public static void handleEconomySync(final S2CSyncEconomyPacket packet) {
        ClientEconomyCache.accept(ClientEconomySnapshot.fromPacket(packet));
    }

    public static void handleChestOpened(final S2CChestOpenedPacket packet) {
        ClientEconomyCache.acceptChestReveal(packet);
    }

    public static void handleRuneStatusSync(final S2CSyncRuneStatusPacket packet) {
        ClientRuneStatusCache.accept(packet.serverGameTime(), packet.cooldowns(), packet.totalCooldowns(),
                packet.gauges());
    }

    public static void handleRuneProc(final S2CRuneProcPacket packet) {
        ClientRuneStatusCache.acceptProc(packet.familyId(), packet.raritySortOrder(), packet.serverGameTime());
    }
}
