package com.hardysaint.skylla.economy;

import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.chest.ChestTier;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative Rune Store and item-selling service.
 *
 * <p>All coin and ownership mutations happen atomically on the server thread against the player's
 * capability, followed by a single profile sync. Clients never submit prices, payouts, or balances.</p>
 */
public final class EconomyService {
    private static final long ACTION_COOLDOWN_TICKS = 2L;
    private static final Map<UUID, Long> LAST_SALE_TICK = new ConcurrentHashMap<>();

    private EconomyService() {
    }

    // ------------------------------------------------------------------ Rune Store

    public static PurchaseResult purchaseRune(final ServerPlayer player, final ResourceLocation runeId) {
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (profile == null || runeId == null) {
            return PurchaseResult.UNKNOWN_RUNE;
        }
        if (!SkyllaConfig.storeEnabled()) {
            sendPurchaseFeedback(player, PurchaseResult.STORE_DISABLED, null, 0L);
            return PurchaseResult.STORE_DISABLED;
        }
        RuneDefinition definition = RuneRegistry.get(runeId).orElse(null);
        if (definition == null) {
            sendPurchaseFeedback(player, PurchaseResult.UNKNOWN_RUNE, null, 0L);
            return PurchaseResult.UNKNOWN_RUNE;
        }
        if (!RuneMetadataService.isEnabled(definition)) {
            sendPurchaseFeedback(player, PurchaseResult.RUNE_DISABLED, definition, 0L);
            return PurchaseResult.RUNE_DISABLED;
        }
        if (!RuneMetadataService.isStorePurchasable(definition)) {
            sendPurchaseFeedback(player, PurchaseResult.NOT_PURCHASABLE, definition, 0L);
            return PurchaseResult.NOT_PURCHASABLE;
        }
        if (profile.isOwned(runeId)) {
            sendPurchaseFeedback(player, PurchaseResult.ALREADY_OWNED, definition, 0L);
            return PurchaseResult.ALREADY_OWNED;
        }
        if (profile.ownsEqualOrHigherTier(runeId)) {
            sendPurchaseFeedback(player, PurchaseResult.HIGHER_TIER_OWNED, definition, 0L);
            return PurchaseResult.HIGHER_TIER_OWNED;
        }

        long price = Math.max(0L, RuneMetadataService.storePrice(definition));
        if (price > 0L && !profile.trySpendCoins(price)) {
            sendPurchaseFeedback(player, PurchaseResult.INSUFFICIENT_COINS, definition, price);
            return PurchaseResult.INSUFFICIENT_COINS;
        }

        // Atomic on the server thread: coins already deducted; grant discovery + ownership together.
        profile.unlock(runeId);
        com.hardysaint.skylla.data.ProfileService.grantKeystoneResonance(profile, definition);
        com.hardysaint.skylla.data.ProfileService.revealNextTier(profile, definition);
        if (SkyllaConfig.autoActivateOnUnlock() && SkyllaConfig.requireActivation()) {
            profile.setActive(runeId, true, SkyllaConfig.maxActiveRunes());
        }
        com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
        ProfileService.sync(player, profile);
        sendPurchaseFeedback(player, PurchaseResult.PURCHASED, definition, price);
        return PurchaseResult.PURCHASED;
    }

    private static void sendPurchaseFeedback(
            final ServerPlayer player,
            final PurchaseResult result,
            final RuneDefinition definition,
            final long price) {
        if (player.connection == null) {
            return;
        }
        Component runeName = definition != null
                ? Component.translatable(definition.translationKey()).withStyle(definition.rarity().chatFormatting())
                : Component.literal("?");
        if (result.changed()) {
            player.displayClientMessage(Component.translatable("message.skylla.store.unlocked_bar", runeName)
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            player.sendSystemMessage(Component.translatable(result.translationKey(), runeName, price)
                    .withStyle(ChatFormatting.GOLD));
            playPurchaseEffects(player);
        } else {
            Component message = result.takesRuneName()
                    ? Component.translatable(result.translationKey(), runeName)
                    : Component.translatable(result.translationKey());
            player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
        }
    }

    private static void playPurchaseEffects(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.4F);
        level.sendParticles(ParticleTypes.ENCHANT,
                player.getX(), player.getY() + 1.0D, player.getZ(),
                18, 0.4D, 0.6D, 0.4D, 0.4D);
    }

    // ------------------------------------------------------------------ Item selling

    public static SaleSummary sellSlot(final ServerPlayer player, final int slot, final boolean wholeStack) {
        SaleResult guard = checkSellPreconditions(player);
        if (guard != null) {
            return rejectSale(player, guard, false);
        }
        if (isSaleRateLimited(player)) {
            return SaleSummary.rejected(SaleResult.RATE_LIMITED);
        }

        Inventory inventory = player.getInventory();
        if (slot < 0 || slot >= inventory.items.size()) {
            return rejectSale(player, SaleResult.INVALID_SLOT, false);
        }
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (profile == null) {
            return rejectSale(player, SaleResult.NOTHING_TO_SELL, false);
        }
        ItemStack stack = inventory.getItem(slot);
        if (stack.isEmpty()) {
            return rejectSale(player, SaleResult.EMPTY, false);
        }
        int count = wholeStack ? stack.getCount() : 1;
        SaleQuote quote = ItemValueService.quote(stack, count);
        if (!quote.sellable()) {
            return rejectSale(player, quote.result(), false);
        }
        if (profile.runicCoins() == Long.MAX_VALUE) {
            return rejectSale(player, SaleResult.BALANCE_FULL, false);
        }

        int sold = quote.evaluatedCount();
        stack.shrink(sold);
        if (stack.isEmpty()) {
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        inventory.setChanged();
        if (player.connection != null) {
            player.containerMenu.broadcastChanges();
        }

        long credited = profile.addCoins(quote.stackPayout());
        ProfileService.sync(player, profile);
        markSaleTick(player);
        sendSaleSuccess(player, sold, 1, credited, false);
        return new SaleSummary(SaleResult.SOLD, sold, 1, credited);
    }

    public static SaleSummary sellAllValuables(final ServerPlayer player) {
        SaleResult guard = checkSellPreconditions(player);
        if (guard != null) {
            return rejectSale(player, guard, true);
        }
        if (isSaleRateLimited(player)) {
            return SaleSummary.rejected(SaleResult.RATE_LIMITED);
        }
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (profile == null) {
            return rejectSale(player, SaleResult.NOTHING_TO_SELL, true);
        }
        if (profile.runicCoins() == Long.MAX_VALUE) {
            return rejectSale(player, SaleResult.BALANCE_FULL, true);
        }

        Inventory inventory = player.getInventory();
        int totalItems = 0;
        int stacksSold = 0;
        long totalCredited = 0L;

        for (int slot = 0; slot < inventory.items.size(); slot++) {
            if (profile.runicCoins() == Long.MAX_VALUE) {
                break;
            }
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            SaleQuote quote = ItemValueService.quote(stack, stack.getCount());
            if (!quote.sellable()) {
                continue;
            }
            int count = quote.evaluatedCount();
            long credited = profile.addCoins(quote.stackPayout());
            if (credited <= 0L) {
                continue;
            }
            inventory.setItem(slot, ItemStack.EMPTY);
            totalItems += count;
            stacksSold++;
            totalCredited = PlayerRuneProfile.saturatingAdd(totalCredited, credited);
        }

        if (totalItems == 0) {
            return rejectSale(player, SaleResult.NOTHING_TO_SELL, true);
        }

        inventory.setChanged();
        if (player.connection != null) {
            player.containerMenu.broadcastChanges();
        }
        ProfileService.sync(player, profile);
        markSaleTick(player);
        sendSaleSuccess(player, totalItems, stacksSold, totalCredited, true);
        return new SaleSummary(SaleResult.SOLD, totalItems, stacksSold, totalCredited);
    }

    private static SaleResult checkSellPreconditions(final ServerPlayer player) {
        if (!SkyllaConfig.sellingEnabled()) {
            return SaleResult.SELLING_DISABLED;
        }
        return saleModeRejection(player.isCreative(), player.isSpectator(), SkyllaConfig.sellAllowCreative());
    }

    /** Pure game-mode guard shared by server validation and tests (null when selling is permitted). */
    public static SaleResult saleModeRejection(
            final boolean creative,
            final boolean spectator,
            final boolean allowCreative) {
        if (spectator || (creative && !allowCreative)) {
            return SaleResult.CREATIVE_NOT_ALLOWED;
        }
        return null;
    }

    private static SaleSummary rejectSale(
            final ServerPlayer player,
            final SaleResult reason,
            final boolean sendToChat) {
        if (player.connection != null) {
            Component message = Component.translatable(reason.translationKey()).withStyle(ChatFormatting.RED);
            player.displayClientMessage(message, true);
            if (sendToChat && reason != SaleResult.NOTHING_TO_SELL) {
                player.sendSystemMessage(message);
            }
        }
        return SaleSummary.rejected(reason);
    }

    private static void sendSaleSuccess(
            final ServerPlayer player,
            final int items,
            final int stacks,
            final long credited,
            final boolean bulk) {
        if (SkyllaConfig.showAbilityEffects() && player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45F, 1.3F);
        }
        if (player.connection != null) {
            player.displayClientMessage(Component.translatable("message.skylla.sell.credited_bar", credited, items)
                    .withStyle(ChatFormatting.GOLD), true);
            if (bulk) {
                player.sendSystemMessage(Component.translatable("message.skylla.sell.sold", items, stacks, credited)
                        .withStyle(ChatFormatting.GOLD));
            }
        }
    }

    private static boolean isSaleRateLimited(final ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_SALE_TICK.get(player.getUUID());
        return last != null && now - last < ACTION_COOLDOWN_TICKS;
    }

    private static void markSaleTick(final ServerPlayer player) {
        LAST_SALE_TICK.put(player.getUUID(), player.level().getGameTime());
    }

    public static void clearPlayer(final UUID playerId) {
        LAST_SALE_TICK.remove(playerId);
    }

    public static void clearAll() {
        LAST_SALE_TICK.clear();
    }

    // ------------------------------------------------------------------ Economy sync

    private static long syncCacheConfigVersion = Long.MIN_VALUE;
    private static long syncCacheOverridesVersion = Long.MIN_VALUE;
    @javax.annotation.Nullable
    private static List<ChestTier> syncCacheTiers;
    @javax.annotation.Nullable
    private static Object syncCacheValueTables;
    @javax.annotation.Nullable
    private static S2CSyncEconomyPacket cachedSyncPacket;

    public static synchronized void invalidateSyncPacketCache() {
        syncCacheConfigVersion = Long.MIN_VALUE;
        cachedSyncPacket = null;
    }

    /**
     * Builds (or reuses) the server-authoritative economy sync packet. Rebuilt only when server config,
     * rune metadata overrides, chest datapack tiers, or item-value datapack tables actually change —
     * so 50 players joining simultaneously never rebuild 120 listings + value tables per login.
     */
    public static S2CSyncEconomyPacket createEconomySyncPacket() {
        long cfgVer = SkyllaConfig.configVersion();
        long metaVer = RuneMetadataService.overridesVersion();
        List<ChestTier> tiersNow = ChestService.allTiers();
        Object tablesNow = ItemValueService.currentTables();
        synchronized (EconomyService.class) {
            if (cachedSyncPacket != null
                    && syncCacheConfigVersion == cfgVer
                    && syncCacheOverridesVersion == metaVer
                    && syncCacheTiers == tiersNow
                    && syncCacheValueTables == tablesNow) {
                return cachedSyncPacket;
            }
        }
        S2CSyncEconomyPacket built = buildEconomySyncPacket(tiersNow);
        synchronized (EconomyService.class) {
            syncCacheConfigVersion = cfgVer;
            syncCacheOverridesVersion = metaVer;
            syncCacheTiers = tiersNow;
            syncCacheValueTables = tablesNow;
            cachedSyncPacket = built;
            return built;
        }
    }

    private static S2CSyncEconomyPacket buildEconomySyncPacket(final List<ChestTier> tiersNow) {
        List<S2CSyncEconomyPacket.StoreListing> listings = new ArrayList<>();
        for (RuneDefinition def : RuneRegistry.all()) {
            com.hardysaint.skylla.rune.tree.SkillTreeGraph.TreeOverride tree =
                    RuneMetadataService.treeOverride(def.id());
            listings.add(new S2CSyncEconomyPacket.StoreListing(
                    def.id(),
                    Math.max(0L, RuneMetadataService.storePrice(def)),
                    RuneMetadataService.isStorePurchasable(def),
                    RuneMetadataService.isEnabled(def),
                    RuneMetadataService.discoveryHintKey(def),
                    tree.hasPosition(),
                    tree.x() != null ? tree.x() : 0,
                    tree.y() != null ? tree.y() : 0,
                    tree.parents()));
        }
        List<S2CSyncEconomyPacket.ChestTierInfo> chests = new ArrayList<>();
        for (ChestTier tier : tiersNow) {
            chests.add(S2CSyncEconomyPacket.ChestTierInfo.fromTier(tier));
        }
        return S2CSyncEconomyPacket.fromServer(
                listings,
                chests,
                ItemValueService.effectiveSellableValues(),
                ItemValueService.currentBlacklistView(),
                SkyllaConfig.storeEnabled(),
                SkyllaConfig.sellingEnabled(),
                SkyllaConfig.chestsEnabled(),
                SkyllaConfig.sellAllowEnchanted(),
                SkyllaConfig.sellAllowDamaged(),
                SkyllaConfig.sellScaleByDurability(),
                SkyllaConfig.sellAllowCreative(),
                SkyllaConfig.sellPayoutMultiplier(),
                AbilityTuning.fromServerConfig());
    }

    public static void syncEconomy(final ServerPlayer player) {
        if (player.connection == null) {
            return;
        }
        SkyllaNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), createEconomySyncPacket());
    }

    public static void syncEconomyToAll(final MinecraftServer server) {
        if (server == null) {
            return;
        }
        S2CSyncEconomyPacket packet = createEconomySyncPacket();
        SkyllaNetwork.CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
    }
}
