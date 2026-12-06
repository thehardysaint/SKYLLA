package com.hardysaint.skylla.client;

import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable client-side mirror of server-synced economy rules. Used for previews and button states only;
 * every transaction is re-quoted and validated by the server.
 *
 * <p>Contains no {@code net.minecraft.client.*} types so its preview math can be verified in server GameTests.</p>
 */
public record ClientEconomySnapshot(
        boolean synced,
        boolean storeEnabled,
        boolean sellingEnabled,
        boolean allowEnchanted,
        boolean allowDamaged,
        boolean scaleByDurability,
        boolean allowCreative,
        double payoutMultiplier,
        Map<ResourceLocation, Listing> listings,
        Map<ResourceLocation, Long> itemValues,
        Set<ResourceLocation> blacklistedItems,
        Set<TagKey<Item>> blacklistedTags
) {
    public record Listing(long price, boolean purchasable, boolean enabled, String discoveryHintKey) {
    }

    public static ClientEconomySnapshot unsynced() {
        return new ClientEconomySnapshot(
                false, false, false, false, true, true, false, 1.0D,
                Map.of(), Map.of(), Set.of(), Set.of());
    }

    public Optional<Listing> listing(final ResourceLocation runeId) {
        return Optional.ofNullable(listings.get(runeId));
    }

    public long storePrice(final ResourceLocation runeId) {
        Listing listing = listings.get(runeId);
        return listing == null ? 0L : listing.price();
    }

    public boolean isRuneEnabled(final ResourceLocation runeId) {
        Listing listing = listings.get(runeId);
        return listing == null || listing.enabled();
    }

    public String discoveryHintKey(final ResourceLocation runeId, final String fallback) {
        Listing listing = listings.get(runeId);
        return listing == null || listing.discoveryHintKey().isBlank() ? fallback : listing.discoveryHintKey();
    }

    public boolean isPurchasable(final ResourceLocation runeId) {
        Listing listing = listings.get(runeId);
        return storeEnabled && listing != null && listing.purchasable() && listing.enabled();
    }

    public List<ResourceLocation> storeRuneIds() {
        return listings.entrySet().stream()
                .filter(e -> e.getValue().purchasable())
                .map(Map.Entry::getKey)
                .toList();
    }

    public long baseValue(final ItemStack stack) {
        if (stack.isEmpty()) {
            return 0L;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id == null ? 0L : itemValues.getOrDefault(id, 0L);
    }

    public boolean isBlacklisted(final ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null && blacklistedItems.contains(id)) {
            return true;
        }
        for (TagKey<Item> tag : blacklistedTags) {
            if (stack.is(tag)) {
                return true;
            }
        }
        return false;
    }

    public SaleQuote quote(final ItemStack stack, final int requestedCount) {
        if (!sellingEnabled) {
            return SaleQuote.rejected(SaleResult.SELLING_DISABLED);
        }
        return ItemValueService.quoteWithRules(
                stack,
                requestedCount,
                baseValue(stack),
                isBlacklisted(stack),
                allowEnchanted,
                allowDamaged,
                scaleByDurability,
                payoutMultiplier);
    }
}
