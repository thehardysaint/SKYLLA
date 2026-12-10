package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.hardysaint.skylla.chest.ChestTier;
import com.hardysaint.skylla.client.ClientPacketHandlers;
import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Authoritative server → client snapshot of Rune Store listings, Rune Chest tiers, and item-selling
 * rules/values. Sent on login, datapack reload, and server config reload so remote clients always
 * display exact server prices and odds instead of guessing from local defaults.
 */
public record S2CSyncEconomyPacket(
        boolean storeEnabled,
        boolean sellingEnabled,
        boolean chestsEnabled,
        boolean allowEnchanted,
        boolean allowDamaged,
        boolean scaleByDurability,
        boolean allowCreative,
        double payoutMultiplier,
        List<StoreListing> storeListings,
        List<ChestTierInfo> chestTiers,
        Map<ResourceLocation, Long> itemValues,
        Set<ResourceLocation> blacklistedItems,
        Set<ResourceLocation> blacklistedTags,
        AbilityTuning tuning
) {
    public static final int MAX_LISTINGS = 4096;
    public static final int MAX_ITEM_VALUES = 65536;

    public record StoreListing(
            ResourceLocation runeId,
            long price,
            boolean purchasable,
            boolean enabled,
            String discoveryHintKey,
            boolean hasTreePosition,
            int treeX,
            int treeY,
            List<ResourceLocation> treeParents) {

        public StoreListing {
            treeX = hasTreePosition ? clampTreeCoord(treeX) : 0;
            treeY = hasTreePosition ? clampTreeCoord(treeY) : 0;
            if (treeParents == null || treeParents.isEmpty()) {
                treeParents = List.of();
            } else {
                LinkedHashSet<ResourceLocation> unique = new LinkedHashSet<>();
                for (ResourceLocation parent : treeParents) {
                    if (parent != null && unique.size() < SkillTreeGraph.MAX_PARENTS) {
                        unique.add(parent);
                    }
                }
                treeParents = List.copyOf(unique);
            }
        }

        public StoreListing(
                final ResourceLocation runeId,
                final long price,
                final boolean purchasable,
                final boolean enabled,
                final String discoveryHintKey) {
            this(runeId, price, purchasable, enabled, discoveryHintKey, false, 0, 0, List.of());
        }

        public SkillTreeGraph.TreeOverride toTreeOverride() {
            return new SkillTreeGraph.TreeOverride(
                    hasTreePosition ? treeX : null,
                    hasTreePosition ? treeY : null,
                    treeParents);
        }
    }

    private static int clampTreeCoord(final int value) {
        return Math.max(-SkillTreeGraph.MAX_COORD, Math.min(SkillTreeGraph.MAX_COORD, value));
    }

    public record ChestTierInfo(
            ResourceLocation id,
            long price,
            boolean enabled,
            int accentColor,
            Map<ResourceLocation, Integer> runeWeights,
            int cashback0Weight,
            int cashback20Weight,
            int cashback50Weight,
            int duplicateCashbackPercent) {

        public static ChestTierInfo fromTier(final ChestTier tier) {
            return new ChestTierInfo(
                    tier.id(), tier.price(), tier.enabled(), tier.accentColor(), tier.runeWeights(),
                    tier.cashback0Weight(), tier.cashback20Weight(), tier.cashback50Weight(),
                    tier.duplicateCashbackPercent());
        }

        public long totalRuneWeight() {
            long sum = 0L;
            for (int w : runeWeights.values()) {
                sum += Math.max(0, w);
            }
            return sum;
        }

        public long totalWeight() {
            return totalRuneWeight() + cashback0Weight + cashback20Weight + cashback50Weight;
        }

        public double runeChancePercent() {
            long total = totalWeight();
            return total <= 0L ? 0.0D : totalRuneWeight() * 100.0D / total;
        }

        public double weightPercent(final long weight) {
            long total = totalWeight();
            return total <= 0L || weight <= 0L ? 0.0D : weight * 100.0D / total;
        }

        /** Enabled + known rune weights in deterministic order, matching server ChestService eligibility. */
        public Map<ResourceLocation, Integer> eligibleRuneWeights(final Predicate<ResourceLocation> isRuneEnabled) {
            Map<ResourceLocation, Integer> eligible = new LinkedHashMap<>();
            runeWeights.forEach((runeId, weight) -> {
                if (weight > 0 && isRuneEnabled.test(runeId)) {
                    eligible.put(runeId, weight);
                }
            });
            return Collections.unmodifiableMap(eligible);
        }

        public long effectiveTotalWeight(final Predicate<ResourceLocation> isRuneEnabled) {
            long sum = (long) cashback0Weight + cashback20Weight + cashback50Weight;
            for (int weight : eligibleRuneWeights(isRuneEnabled).values()) {
                sum += weight;
            }
            return sum;
        }

        public double effectiveRuneChancePercent(final Predicate<ResourceLocation> isRuneEnabled) {
            long total = effectiveTotalWeight(isRuneEnabled);
            if (total <= 0L) {
                return 0.0D;
            }
            long runeSum = 0L;
            for (int weight : eligibleRuneWeights(isRuneEnabled).values()) {
                runeSum += weight;
            }
            return runeSum * 100.0D / total;
        }

        public ResourceLocation icon() {
            return PlatformCompat.id(id.getNamespace(), "textures/gui/chests/" + id.getPath() + ".png");
        }

        public String translationKey() {
            return "chest." + id.getNamespace() + "." + id.getPath();
        }

        public String descriptionKey() {
            return translationKey() + ".desc";
        }
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeBoolean(storeEnabled);
        buf.writeBoolean(sellingEnabled);
        buf.writeBoolean(chestsEnabled);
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
            buf.writeBoolean(listing.hasTreePosition());
            if (listing.hasTreePosition()) {
                buf.writeShort(listing.treeX());
                buf.writeShort(listing.treeY());
            }
            buf.writeVarInt(listing.treeParents().size());
            for (ResourceLocation parent : listing.treeParents()) {
                buf.writeResourceLocation(parent);
            }
        }

        buf.writeVarInt(chestTiers.size());
        for (ChestTierInfo tier : chestTiers) {
            buf.writeResourceLocation(tier.id());
            buf.writeLong(tier.price());
            buf.writeBoolean(tier.enabled());
            buf.writeInt(tier.accentColor());
            buf.writeVarInt(tier.runeWeights().size());
            for (Map.Entry<ResourceLocation, Integer> entry : tier.runeWeights().entrySet()) {
                buf.writeResourceLocation(entry.getKey());
                buf.writeVarInt(entry.getValue());
            }
            buf.writeVarInt(tier.cashback0Weight());
            buf.writeVarInt(tier.cashback20Weight());
            buf.writeVarInt(tier.cashback50Weight());
            buf.writeVarInt(tier.duplicateCashbackPercent());
        }

        buf.writeVarInt(itemValues.size());
        for (Map.Entry<ResourceLocation, Long> entry : itemValues.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            buf.writeLong(entry.getValue());
        }

        writeIds(buf, blacklistedItems);
        writeIds(buf, blacklistedTags);
        tuning.encode(buf);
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
        boolean chestsEnabled = buf.readBoolean();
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
            boolean hasTreePos = buf.readBoolean();
            int tx = hasTreePos ? buf.readShort() : 0;
            int ty = hasTreePos ? buf.readShort() : 0;
            int parentCount = readBoundedCount(buf, SkillTreeGraph.MAX_PARENTS);
            List<ResourceLocation> parents = new ArrayList<>(parentCount);
            for (int p = 0; p < parentCount; p++) {
                parents.add(buf.readResourceLocation());
            }
            listings.add(new StoreListing(
                    runeId, price, purchasable, enabled, hintKey, hasTreePos, tx, ty, parents));
        }

        int chestCount = readBoundedCount(buf, 256);
        List<ChestTierInfo> chests = new ArrayList<>(Math.min(chestCount, 16));
        for (int i = 0; i < chestCount; i++) {
            ResourceLocation id = buf.readResourceLocation();
            long price = Math.max(0L, buf.readLong());
            boolean enabled = buf.readBoolean();
            int accent = buf.readInt() & 0xFFFFFF;
            int runeCount = readBoundedCount(buf, MAX_LISTINGS);
            Map<ResourceLocation, Integer> runeWeights = new LinkedHashMap<>();
            for (int r = 0; r < runeCount; r++) {
                ResourceLocation runeId = buf.readResourceLocation();
                int weight = Math.max(0, buf.readVarInt());
                if (weight > 0) {
                    runeWeights.put(runeId, weight);
                }
            }
            int w0 = Math.max(0, buf.readVarInt());
            int w20 = Math.max(0, buf.readVarInt());
            int w50 = Math.max(0, buf.readVarInt());
            int dupPercent = Math.max(0, Math.min(100, buf.readVarInt()));
            chests.add(new ChestTierInfo(id, price, enabled, accent,
                    Collections.unmodifiableMap(runeWeights), w0, w20, w50, dupPercent));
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
        AbilityTuning tuning = AbilityTuning.decode(buf);
        return new S2CSyncEconomyPacket(
                storeEnabled, sellingEnabled, chestsEnabled, allowEnchanted, allowDamaged, scaleByDurability, allowCreative,
                Double.isNaN(payoutMultiplier) ? 1.0D : Math.max(0.0D, payoutMultiplier),
                List.copyOf(listings), List.copyOf(chests), Map.copyOf(values),
                Set.copyOf(blacklistItems), Set.copyOf(blacklistTags), tuning);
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

    /** Server-side factory combining config, datapack tables, chest tiers, and rune metadata. */
    public static S2CSyncEconomyPacket fromServer(
            final List<StoreListing> listings,
            final List<ChestTierInfo> chests,
            final Map<ResourceLocation, Long> values,
            final ItemValueService.ParsedConfigView blacklist,
            final boolean storeEnabled,
            final boolean sellingEnabled,
            final boolean chestsEnabled,
            final boolean allowEnchanted,
            final boolean allowDamaged,
            final boolean scaleByDurability,
            final boolean allowCreative,
            final double payoutMultiplier,
            final AbilityTuning tuning) {
        return new S2CSyncEconomyPacket(
                storeEnabled, sellingEnabled, chestsEnabled, allowEnchanted, allowDamaged, scaleByDurability, allowCreative,
                payoutMultiplier, List.copyOf(listings), List.copyOf(chests), Map.copyOf(values),
                Set.copyOf(blacklist.blacklistItems()), Set.copyOf(blacklist.blacklistTags()), tuning);
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleEconomySync(this)));
        ctx.setPacketHandled(true);
    }
}
