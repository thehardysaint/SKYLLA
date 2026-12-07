package com.hardysaint.skylla.data;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.discovery.DiscoveryResult;
import com.hardysaint.skylla.discovery.DiscoverySource;
import com.hardysaint.skylla.economy.CoinReason;
import com.hardysaint.skylla.network.RuneStatusService;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.Optional;

/**
 * Single server-side entry point for all profile mutations.
 *
 * <p>Every mutation validates rune state and config rules, applies changes to the authoritative
 * capability, and synchronizes the owning client only when state actually changed.</p>
 */
public final class ProfileService {
    private ProfileService() {
    }

    public static Optional<PlayerRuneProfile> get(final ServerPlayer player) {
        return player == null ? Optional.empty() : PlayerProfileCapability.get(player).resolve();
    }

    public static void initializeAndSync(final ServerPlayer player) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null) {
            return;
        }
        boolean firstJoin = !profile.startingBalanceGranted();
        long startingCoins = SkyllaConfig.startingRunicCoins();
        profile.grantStartingBalanceIfNeeded(startingCoins);
        profile.normalize(SkyllaConfig.maxActiveRunes());
        for (ResourceLocation ownedId : java.util.List.copyOf(profile.ownedRunes())) {
            RuneRegistry.get(ownedId).ifPresent(def -> revealNextTier(profile, def));
        }
        com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
        sync(player, profile);
        RuneStatusService.sync(player);

        if (firstJoin && startingCoins > 0L && player.connection != null) {
            player.sendSystemMessage(Component.translatable("message.skylla.starting_coins", startingCoins)
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    public static void sync(final ServerPlayer player) {
        get(player).ifPresent(profile -> sync(player, profile));
    }

    public static void sync(final ServerPlayer player, final PlayerRuneProfile profile) {
        if (player.connection == null) {
            // Offline/mock players (e.g. GameTest mock players before connection) have no client to sync.
            return;
        }
        SkyllaNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new S2CSyncProfilePacket(profile));
    }

    public static DiscoveryResult unlockRune(
            final ServerPlayer player,
            final ResourceLocation runeId,
            final DiscoverySource source) {
        return grantRune(player, runeId, source, true);
    }

    public static DiscoveryResult discoverRune(
            final ServerPlayer player,
            final ResourceLocation runeId,
            final DiscoverySource source) {
        return grantRune(player, runeId, source, false);
    }

    private static DiscoveryResult grantRune(
            final ServerPlayer player,
            final ResourceLocation runeId,
            final DiscoverySource source,
            final boolean grantOwnership) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null || runeId == null) {
            return DiscoveryResult.UNKNOWN_RUNE;
        }
        RuneDefinition definition = RuneRegistry.get(runeId).orElse(null);
        if (definition == null) {
            return DiscoveryResult.UNKNOWN_RUNE;
        }
        if (!RuneMetadataService.isEnabled(definition)) {
            return DiscoveryResult.RUNE_DISABLED;
        }

        if (grantOwnership && profile.isOwned(runeId)) {
            return DiscoveryResult.ALREADY_OWNED;
        }
        if (!grantOwnership && profile.isDiscovered(runeId)) {
            return DiscoveryResult.ALREADY_DISCOVERED;
        }

        boolean newlyDiscovered = !profile.isDiscovered(runeId);
        boolean newlyOwned = false;
        if (grantOwnership) {
            newlyOwned = profile.unlock(runeId);
            if (newlyOwned) {
                revealNextTier(profile, definition);
                if (SkyllaConfig.autoActivateOnUnlock() && SkyllaConfig.requireActivation()) {
                    profile.setActive(runeId, true, SkyllaConfig.maxActiveRunes());
                }
                com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
            }
        } else {
            profile.discover(runeId);
        }

        sync(player, profile);

        if (SkyllaConfig.announceUnlocks() && player.connection != null) {
            Component runeName = Component.translatable(definition.translationKey())
                    .withStyle(definition.rarity().chatFormatting());
            if (newlyOwned) {
                player.sendSystemMessage(Component.translatable("message.skylla.rune_unlocked",
                        runeName, Component.translatable(source.translationKey())).withStyle(ChatFormatting.GRAY));
            } else if (newlyDiscovered) {
                player.sendSystemMessage(Component.translatable("message.skylla.rune_discovered", runeName)
                        .withStyle(ChatFormatting.GRAY));
            }
        }

        if (newlyOwned) {
            return newlyDiscovered ? DiscoveryResult.DISCOVERED_AND_UNLOCKED : DiscoveryResult.UNLOCKED;
        }
        return newlyDiscovered ? DiscoveryResult.DISCOVERED : DiscoveryResult.ALREADY_DISCOVERED;
    }

    public static boolean revokeRune(final ServerPlayer player, final ResourceLocation runeId) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null || !profile.revoke(runeId)) {
            return false;
        }
        com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
        sync(player, profile);
        return true;
    }

    public static ActivationResult setRuneActive(
            final ServerPlayer player,
            final ResourceLocation runeId,
            final boolean active) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null || runeId == null) {
            return ActivationResult.UNKNOWN_RUNE;
        }
        RuneDefinition definition = RuneRegistry.get(runeId).orElse(null);
        if (definition == null) {
            return ActivationResult.UNKNOWN_RUNE;
        }
        if (!RuneMetadataService.isEnabled(definition)) {
            return ActivationResult.RUNE_DISABLED;
        }
        if (!SkyllaConfig.requireActivation()) {
            return ActivationResult.ACTIVATION_NOT_REQUIRED;
        }

        ActivationResult result = profile.setActive(runeId, active, SkyllaConfig.maxActiveRunes());
        if (result.changed()) {
            com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
            RuneStatusService.sync(player);
            sync(player, profile);
        }
        Component runeName = Component.translatable(definition.translationKey())
                .withStyle(definition.rarity().chatFormatting());
        if (player.connection != null) {
            ChatFormatting feedbackColor = result.changed() ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.RED;
            player.displayClientMessage(Component.translatable(result.translationKey(), runeName).withStyle(feedbackColor), true);
        }
        return result;
    }

    /**
     * Progressive spoiler-safe reveal: unlocking level N of a family reveals level N+1's inscription
     * (without granting ownership) so the constellation always shows your next attainable goal.
     */
    public static void revealNextTier(final PlayerRuneProfile profile, final RuneDefinition unlockedDef) {
        int nextLevel = unlockedDef.level() + 1;
        if (nextLevel > com.hardysaint.skylla.rune.RuneLevelSpec.MAX_LEVEL) {
            return;
        }
        ResourceLocation nextId = com.hardysaint.skylla.rune.RuneCatalog.runeId(unlockedDef.familyId(), nextLevel);
        if (profile.isDiscovered(nextId)) {
            return;
        }
        RuneRegistry.get(nextId)
                .filter(RuneMetadataService::isEnabled)
                .ifPresent(nextDef -> profile.discover(nextDef.id()));
    }

    public static long addCoins(final ServerPlayer player, final long amount, final CoinReason reason) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null) {
            return 0L;
        }
        long credited = profile.addCoins(amount);
        if (credited > 0L) {
            sync(player, profile);
        }
        return credited;
    }

    public static boolean trySpendCoins(final ServerPlayer player, final long amount, final CoinReason reason) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null || !profile.trySpendCoins(amount)) {
            return false;
        }
        if (amount > 0L) {
            sync(player, profile);
        }
        return true;
    }

    public static boolean setCoins(final ServerPlayer player, final long balance) {
        PlayerRuneProfile profile = get(player).orElse(null);
        if (profile == null || !profile.setCoins(balance)) {
            return false;
        }
        sync(player, profile);
        return true;
    }
}
