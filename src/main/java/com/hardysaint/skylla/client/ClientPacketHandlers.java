package com.hardysaint.skylla.client;

import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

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

    public static void handleEconomySync(final S2CSyncEconomyPacket packet) {
        Map<ResourceLocation, ClientEconomySnapshot.Listing> listings = new LinkedHashMap<>();
        for (S2CSyncEconomyPacket.StoreListing entry : packet.storeListings()) {
            listings.put(entry.runeId(), new ClientEconomySnapshot.Listing(
                    entry.price(), entry.purchasable(), entry.enabled(), entry.discoveryHintKey()));
        }
        ClientEconomyCache.accept(new ClientEconomySnapshot(
                true,
                packet.storeEnabled(),
                packet.sellingEnabled(),
                packet.chestsEnabled(),
                packet.allowEnchanted(),
                packet.allowDamaged(),
                packet.scaleByDurability(),
                packet.allowCreative(),
                packet.payoutMultiplier(),
                Map.copyOf(listings),
                packet.chestTiers(),
                packet.itemValues(),
                packet.blacklistedItems(),
                packet.blacklistedTags(),
                packet.tuning()
        ));
    }

    public static void handleChestOpened(final S2CChestOpenedPacket packet) {
        ClientEconomyCache.acceptChestReveal(packet);
    }

    public static void handleRuneStatusSync(final S2CSyncRuneStatusPacket packet) {
        ClientRuneStatusCache.accept(packet.serverGameTime(), packet.aegisCooldownTicks());
    }
}
