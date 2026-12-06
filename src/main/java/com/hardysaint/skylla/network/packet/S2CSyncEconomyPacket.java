package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.client.ClientPacketHandlers;
import com.hardysaint.skylla.economy.ItemValueService;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Authoritative server → client snapshot of Rune Store listings and item-selling rules/values.
 * Sent on login, datapack reload, and server config reload so remote clients always display exact
 * server prices instead of guessing from local defaults.
 */
public record S2CSyncEconomyPacket(
        boolean storeEnabled,
        boolean sellingEnabled,
        boolean allowEnchanted,
        boolean allowDamaged,
        boolean scaleByDurability,
        boolean allowCreative,
        double payoutMultiplier,
        List<StoreListing> storeListings,
        Map<ResourceLocation, Long> itemValues,
        Set<ResourceLocation> blacklistedItems,
        Set<ResourceLocation> blacklistedTags
) {
    public static final int MAX_LISTINGS = 4096;
    public static final int MAX_ITEM_VALUES = 65536;

    public record StoreListing(
            ResourceLocation runeId,
            long price,
            boolean purchasable,
            boolean enabled,
            String discoveryHintKey) {
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeBoolean(storeEnabled);
        buf.writeBoolean(sellingEnabled);
        buf.writeBoolean(allowEnchanted);
        buf.writeBoolean(allowDamaged);
        buf.writeBoolean(scaleByDurability);
        buf.writeBoolean(allowCreative);
        buf.writeDouble(payoutMultiplier);

        buf.writeVarInt(storeListings.size());
        for (StoreListing listing : storeListings) {
            buf.writeResourceLocation(listing.runeId());
            buf.writeLong(listing.price());
            buf.writeBoolean(listing.purchasable());
            buf.writeBoolean(listing.enabled());
            buf.writeUtf(listing.discoveryHintKey(), 256);
        }

        buf.writeVarInt(itemValues.size());
        for (Map.Entry<ResourceLocation, Long> entry : itemValues.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            buf.writeLong(entry.getValue());
        }

        writeIds(buf, blacklistedItems);
        writeIds(buf, blacklistedTags);
    }

    private static void writeIds(final FriendlyByteBuf buf, final Set<ResourceLocation> ids) {
        buf.writeVarInt(ids.size());
        for (ResourceLocation id : ids) {
            buf.writeResourceLocation(id);
        }
    }

    public static S2CSyncEconomyPacket decode(final FriendlyByteBuf buf) {
        boolean storeEnabled = buf.readBoolean();
        boolean sellingEnabled = buf.readBoolean();
        boolean allowEnchanted = buf.readBoolean();
        boolean allowDamaged = buf.readBoolean();
        boolean scaleByDurability = buf.readBoolean();
        boolean allowCreative = buf.readBoolean();
        double payoutMultiplier = buf.readDouble();

        int listingCount = readBoundedCount(buf, MAX_LISTINGS);
        List<StoreListing> listings = new ArrayList<>(Math.min(listingCount, 64));
        for (int i = 0; i < listingCount; i++) {
            ResourceLocation runeId = buf.readResourceLocation();
            long price = Math.max(0L, buf.readLong());
            boolean purchasable = buf.readBoolean();
            boolean enabled = buf.readBoolean();
            String hintKey = buf.readUtf(256);
            listings.add(new StoreListing(runeId, price, purchasable, enabled, hintKey));
        }

        int valueCount = readBoundedCount(buf, MAX_ITEM_VALUES);
        Map<ResourceLocation, Long> values = new LinkedHashMap<>();
        for (int i = 0; i < valueCount; i++) {
            ResourceLocation itemId = buf.readResourceLocation();
            long value = Math.max(0L, buf.readLong());
            if (value > 0L) {
                values.put(itemId, value);
            }
        }

        Set<ResourceLocation> blacklistItems = readIds(buf);
        Set<ResourceLocation> blacklistTags = readIds(buf);
        return new S2CSyncEconomyPacket(
                storeEnabled, sellingEnabled, allowEnchanted, allowDamaged, scaleByDurability, allowCreative,
                Double.isNaN(payoutMultiplier) ? 1.0D : Math.max(0.0D, payoutMultiplier),
                List.copyOf(listings), Map.copyOf(values), Set.copyOf(blacklistItems), Set.copyOf(blacklistTags));
    }

    private static int readBoundedCount(final FriendlyByteBuf buf, final int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) {
            throw new IllegalArgumentException("Economy sync collection size out of bounds: " + count);
        }
        return count;
    }

    private static Set<ResourceLocation> readIds(final FriendlyByteBuf buf) {
        int count = readBoundedCount(buf, MAX_ITEM_VALUES);
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            ids.add(buf.readResourceLocation());
        }
        return ids;
    }

    public Set<TagKey<Item>> blacklistTagKeys() {
        Set<TagKey<Item>> keys = new LinkedHashSet<>();
        for (ResourceLocation id : blacklistedTags) {
            keys.add(TagKey.create(Registries.ITEM, id));
        }
        return Set.copyOf(keys);
    }

    /** Server-side factory combining config, datapack sell tables, and rune metadata. */
    public static S2CSyncEconomyPacket fromServer(
            final List<StoreListing> listings,
            final Map<ResourceLocation, Long> values,
            final ItemValueService.ParsedConfigView blacklist,
            final boolean storeEnabled,
            final boolean sellingEnabled,
            final boolean allowEnchanted,
            final boolean allowDamaged,
            final boolean scaleByDurability,
            final boolean allowCreative,
            final double payoutMultiplier) {
        Set<ResourceLocation> tagIds = new LinkedHashSet<>();
        for (TagKey<Item> tag : blacklist.blacklistTags()) {
            tagIds.add(tag.location());
        }
        return new S2CSyncEconomyPacket(
                storeEnabled, sellingEnabled, allowEnchanted, allowDamaged, scaleByDurability, allowCreative,
                payoutMultiplier, List.copyOf(listings), Map.copyOf(values),
                Set.copyOf(blacklist.blacklistItems()), Set.copyOf(tagIds));
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleEconomySync(this)));
        ctx.setPacketHandled(true);
    }
}
