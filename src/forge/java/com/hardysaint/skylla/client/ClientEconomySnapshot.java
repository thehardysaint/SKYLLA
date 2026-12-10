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

import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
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
                Map.of(), List.of(), Map.of(), Set.of(), Set.of(), AbilityTuning.defaults());
    }

    /** Authoritative activation rule when synced; default activation-on before first sync. */
    public boolean requireActivation() {
        return synced ? tuning.requireActivation() : true;
    }

    /** Server-synced tuning for stat lines/HUD/tooltips when synced; pure catalog defaults otherwise. */
    public AbilityTuning displayTuning() {
        return synced ? tuning : AbilityTuning.defaults();
    }

    public Optional<S2CSyncEconomyPacket.ChestTierInfo> chestTier(final ResourceLocation tierId) {
        return chestTiers.stream().filter(t -> t.id().equals(tierId)).findFirst();
    }

    public Optional<Listing> listing(final ResourceLocation runeId) {
        return Optional.ofNullable(listings.get(runeId));
    }

    /** Zero-allocation lookup for per-frame UI paths. */
    @Nullable
    public Listing listingOrNull(final ResourceLocation runeId) {
        return listings.get(runeId);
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

    /** Precomputed enabled-rune chest odds for one synced snapshot (avoids per-frame map rebuilds). */
    public record ChestTable(
            Map<ResourceLocation, Integer> weights,
            long totalWeight,
            long runeWeight) {
        public double runeChancePercent() {
            return totalWeight <= 0L ? 0.0D : runeWeight * 100.0D / totalWeight;
        }
    }

    // Only one server snapshot is active on the client thread at a time; invalidated on logout.
    @Nullable
    private static ClientEconomySnapshot chestMemoOwner;
    private static Map<ResourceLocation, ChestTable> chestMemo = new HashMap<>();
    @Nullable
    private static Set<ResourceLocation> blacklistMemoOwner;
    private static Map<Item, Boolean> blacklistMemo = new HashMap<>();

    public static synchronized void clearDerivedCaches() {
        chestMemoOwner = null;
        chestMemo = new HashMap<>();
        blacklistMemoOwner = null;
        blacklistMemo = new HashMap<>();
    }

    public synchronized ChestTable chestTable(final S2CSyncEconomyPacket.ChestTierInfo tier) {
        if (chestMemoOwner != this) {
            chestMemoOwner = this;
            chestMemo = new HashMap<>();
        }
        ChestTable cached = chestMemo.get(tier.id());
        if (cached != null) {
            return cached;
        }
        Map<ResourceLocation, Integer> weights = new LinkedHashMap<>();
        long runeSum = 0L;
        for (Map.Entry<ResourceLocation, Integer> e : tier.runeWeights().entrySet()) {
            if (e.getValue() > 0 && isRuneEligibleForChests(e.getKey())) {
                weights.put(e.getKey(), e.getValue());
                runeSum += e.getValue();
            }
        }
        long total = runeSum + (long) tier.cashback0Weight() + tier.cashback20Weight() + tier.cashback50Weight();
        ChestTable built = new ChestTable(
                Collections.unmodifiableMap(weights), Math.max(0L, total), Math.max(0L, runeSum));
        chestMemo.put(tier.id(), built);
        return built;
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
        Item item = stack.getItem();
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        if (id != null && blacklistedItems.contains(id)) {
            return true;
        }
        if (blacklistedTags.isEmpty()) {
            return false;
        }
        synchronized (ClientEconomySnapshot.class) {
            if (blacklistMemoOwner != blacklistedTags) {
                blacklistMemoOwner = blacklistedTags;
                blacklistMemo = new HashMap<>();
            }
            Boolean cached = blacklistMemo.get(item);
            if (cached != null) {
                return cached;
            }
        }
        boolean matched = false;
        for (ResourceLocation tag : blacklistedTags) {
            if (ItemValueService.matchesTag(stack, tag)) {
                matched = true;
                break;
            }
        }
        synchronized (ClientEconomySnapshot.class) {
            if (blacklistMemoOwner == blacklistedTags) {
                blacklistMemo.put(item, matched);
            }
        }
        return matched;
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
