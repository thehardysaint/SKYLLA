package com.hardysaint.skylla.client;

import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleResult;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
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
        boolean chestsEnabled,
        boolean allowEnchanted,
        boolean allowDamaged,
        boolean scaleByDurability,
        boolean allowCreative,
        double payoutMultiplier,
        Map<ResourceLocation, Listing> listings,
        List<S2CSyncEconomyPacket.ChestTierInfo> chestTiers,
        Map<ResourceLocation, Long> itemValues,
        Set<ResourceLocation> blacklistedItems,
        Set<ResourceLocation> blacklistedTags,
        AbilityTuning tuning
) {
    public record Listing(
            long price,
            boolean purchasable,
            boolean enabled,
            String discoveryHintKey,
            SkillTreeGraph.TreeOverride treeOverride) {

        public Listing {
            treeOverride = treeOverride == null ? SkillTreeGraph.TreeOverride.NONE : treeOverride;
        }

        public Listing(
                final long price,
                final boolean purchasable,
                final boolean enabled,
                final String discoveryHintKey) {
            this(price, purchasable, enabled, discoveryHintKey, SkillTreeGraph.TreeOverride.NONE);
        }
    }

    /** Single conversion path from wire packet to immutable client snapshot (shared by handlers & tests). */
    public static ClientEconomySnapshot fromPacket(final S2CSyncEconomyPacket packet) {
        Map<ResourceLocation, Listing> syncedListings = new LinkedHashMap<>();
        for (S2CSyncEconomyPacket.StoreListing entry : packet.storeListings()) {
            syncedListings.put(entry.runeId(), new Listing(
                    entry.price(), entry.purchasable(), entry.enabled(),
                    entry.discoveryHintKey(), entry.toTreeOverride()));
        }
        return new ClientEconomySnapshot(
                true,
                packet.storeEnabled(),
                packet.sellingEnabled(),
                packet.chestsEnabled(),
                packet.allowEnchanted(),
                packet.allowDamaged(),
                packet.scaleByDurability(),
                packet.allowCreative(),
                packet.payoutMultiplier(),
                Map.copyOf(syncedListings),
                packet.chestTiers(),
                packet.itemValues(),
                packet.blacklistedItems(),
                packet.blacklistedTags(),
                packet.tuning());
    }

    public static ClientEconomySnapshot unsynced() {
        return new ClientEconomySnapshot(
                false, false, false, false, false, true, true, false, 1.0D,
                Map.of(), List.of(), Map.of(), Set.of(), Set.of(), AbilityTuning.fromServerConfig());
    }

    /** Authoritative activation rule when synced; local config fallback before first sync. */
    public boolean requireActivation() {
        return synced ? tuning.requireActivation() : com.hardysaint.skylla.config.SkyllaConfig.requireActivation();
    }

    /** Server-synced tuning for stat lines/HUD/tooltips when synced; local defaults otherwise. */
    public AbilityTuning displayTuning() {
        return synced ? tuning : AbilityTuning.fromServerConfig();
    }

    public Optional<S2CSyncEconomyPacket.ChestTierInfo> chestTier(final ResourceLocation tierId) {
        return chestTiers.stream().filter(t -> t.id().equals(tierId)).findFirst();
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
        if (listing != null) {
            return listing.enabled();
        }
        return !synced;
    }

    /** Mirrors server ChestService eligibility: currently registered in RuneRegistry and enabled. */
    public boolean isRuneEligibleForChests(final ResourceLocation runeId) {
        return RuneRegistry.contains(runeId) && isRuneEnabled(runeId);
    }

    public String discoveryHintKey(final ResourceLocation runeId, final String fallback) {
        Listing listing = listings.get(runeId);
        return listing == null || listing.discoveryHintKey().isBlank() ? fallback : listing.discoveryHintKey();
    }

    public boolean isPurchasable(final ResourceLocation runeId) {
        Listing listing = listings.get(runeId);
        return storeEnabled && listing != null && listing.purchasable() && listing.enabled();
    }

    /** Synced server datapack tree placement when connected; pure deterministic defaults before sync. */
    public SkillTreeGraph.TreeOverride treeOverride(final ResourceLocation runeId) {
        if (!synced) {
            return SkillTreeGraph.TreeOverride.NONE;
        }
        Listing listing = listings.get(runeId);
        return listing == null ? SkillTreeGraph.TreeOverride.NONE : listing.treeOverride();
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
        for (ResourceLocation tag : blacklistedTags) {
            if (ItemValueService.matchesTag(stack, tag)) {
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
