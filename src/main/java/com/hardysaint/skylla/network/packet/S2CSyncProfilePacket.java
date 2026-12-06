package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.client.ClientPacketHandlers;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Authoritative server → client snapshot of the receiving player's SKYLLA profile.
 */
public record S2CSyncProfilePacket(
        long revision,
        long runicCoins,
        long totalCoinsEarned,
        long totalCoinsSpent,
        Set<ResourceLocation> discoveredRunes,
        Set<ResourceLocation> ownedRunes,
        Set<ResourceLocation> activeRunes,
        Map<ResourceLocation, Long> discoveryProgress
) {
    public S2CSyncProfilePacket(final PlayerRuneProfile profile) {
        this(
                profile.revision(),
                profile.runicCoins(),
                profile.totalCoinsEarned(),
                profile.totalCoinsSpent(),
                Set.copyOf(profile.discoveredRunes()),
                Set.copyOf(profile.ownedRunes()),
                Set.copyOf(profile.activeRunes()),
                Map.copyOf(profile.discoveryProgress())
        );
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeLong(revision);
        buf.writeLong(runicCoins);
        buf.writeLong(totalCoinsEarned);
        buf.writeLong(totalCoinsSpent);
        buf.writeCollection(discoveredRunes, (b, id) -> b.writeResourceLocation(id));
        buf.writeCollection(ownedRunes, (b, id) -> b.writeResourceLocation(id));
        buf.writeCollection(activeRunes, (b, id) -> b.writeResourceLocation(id));
        buf.writeMap(discoveryProgress, (b, id) -> b.writeResourceLocation(id), (b, count) -> b.writeLong(count));
    }

    public static S2CSyncProfilePacket decode(final FriendlyByteBuf buf) {
        long revision = buf.readLong();
        long coins = buf.readLong();
        long earned = buf.readLong();
        long spent = buf.readLong();
        Set<ResourceLocation> discovered = buf.readCollection(LinkedHashSet::new, b -> b.readResourceLocation());
        Set<ResourceLocation> owned = buf.readCollection(LinkedHashSet::new, b -> b.readResourceLocation());
        Set<ResourceLocation> active = buf.readCollection(LinkedHashSet::new, b -> b.readResourceLocation());
        Map<ResourceLocation, Long> progress = buf.readMap(LinkedHashMap::new, b -> b.readResourceLocation(), b -> b.readLong());
        return new S2CSyncProfilePacket(revision, coins, earned, spent, discovered, owned, active, progress);
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleProfileSync(this)));
        ctx.setPacketHandled(true);
    }
}
