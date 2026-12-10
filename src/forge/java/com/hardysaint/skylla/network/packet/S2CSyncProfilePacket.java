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
        Map<ResourceLocation, Long> discoveryProgress,
        long resonance,
        java.util.List<com.hardysaint.skylla.rune.LoadoutPreset> loadoutPresets
) {
    public S2CSyncProfilePacket {
        loadoutPresets = sanitizePresets(loadoutPresets);
    }

    /** Keeps at most one non-empty preset per valid slot (1..3) in slot order so count == encoded entries. */
    private static java.util.List<com.hardysaint.skylla.rune.LoadoutPreset> sanitizePresets(
            final java.util.List<com.hardysaint.skylla.rune.LoadoutPreset> raw) {
        if (raw == null || raw.isEmpty()) {
            return java.util.List.of();
        }
        Map<Integer, com.hardysaint.skylla.rune.LoadoutPreset> bySlot = new java.util.TreeMap<>();
        for (com.hardysaint.skylla.rune.LoadoutPreset preset : raw) {
            if (preset != null && com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(preset.slot())
                    && !preset.runeIds().isEmpty()) {
                bySlot.putIfAbsent(preset.slot(), preset);
            }
        }
        return java.util.List.copyOf(bySlot.values());
    }

    /** v7-compatible convenience constructor (zero Resonance, no presets). */
    public S2CSyncProfilePacket(
            final long revision,
            final long runicCoins,
            final long totalCoinsEarned,
            final long totalCoinsSpent,
            final Set<ResourceLocation> discoveredRunes,
            final Set<ResourceLocation> ownedRunes,
            final Set<ResourceLocation> activeRunes,
            final Map<ResourceLocation, Long> discoveryProgress) {
        this(revision, runicCoins, totalCoinsEarned, totalCoinsSpent, discoveredRunes, ownedRunes,
                activeRunes, discoveryProgress, 0L, java.util.List.of());
    }

    public S2CSyncProfilePacket(final PlayerRuneProfile profile) {
        this(
                profile.revision(),
                profile.runicCoins(),
                profile.totalCoinsEarned(),
                profile.totalCoinsSpent(),
                Set.copyOf(profile.discoveredRunes()),
                Set.copyOf(profile.ownedRunes()),
                Set.copyOf(profile.activeRunes()),
                Map.copyOf(profile.discoveryProgress()),
                profile.resonance(),
                java.util.List.copyOf(profile.loadoutPresets().values())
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
        buf.writeVarLong(Math.max(0L, resonance));
        buf.writeVarInt(loadoutPresets.size());
        for (com.hardysaint.skylla.rune.LoadoutPreset preset : loadoutPresets) {
            preset.encode(buf);
        }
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
        long resonance = Math.max(0L, buf.readVarLong());
        int presetCount = Math.max(0, Math.min(com.hardysaint.skylla.rune.LoadoutPreset.MAX_SLOT, buf.readVarInt()));
        java.util.List<com.hardysaint.skylla.rune.LoadoutPreset> presets = new java.util.ArrayList<>(presetCount);
        for (int i = 0; i < presetCount; i++) {
            presets.add(com.hardysaint.skylla.rune.LoadoutPreset.decode(buf));
        }
        return new S2CSyncProfilePacket(revision, coins, earned, spent, discovered, owned, active, progress,
                resonance, presets);
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleProfileSync(this)));
        ctx.setPacketHandled(true);
    }
}
