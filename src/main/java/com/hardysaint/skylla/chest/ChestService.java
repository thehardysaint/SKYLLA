package com.hardysaint.skylla.chest;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Server-authoritative Rune Chest resolution.
 *
 * <p>Exactly one RNG roll per chest selects a rune or a 0% / 20% / 50% cashback band. Coin deduction,
 * rune unlock (with optional auto-activation), and cashback are applied atomically to the player's
 * capability and pushed in a single profile sync.</p>
 */
public final class ChestService {
    private static final long OPEN_COOLDOWN_TICKS = 5L;
    private static final int[] CASHBACK_PERCENTS = {0, 20, 50};

    private static volatile Map<ResourceLocation, ChestTier> tiers = Map.of();
    private static volatile List<ChestTier> orderedTiers = List.of();
    private static final Map<UUID, Long> LAST_OPEN_TICK = new ConcurrentHashMap<>();

    private ChestService() {
    }

    static void replaceTiers(final Map<ResourceLocation, ChestTier> parsed) {
        Map<ResourceLocation, ChestTier> copy = Map.copyOf(parsed);
        tiers = copy;
        orderedTiers = copy.values().stream()
                .sorted(Comparator.comparingLong(ChestTier::price).thenComparing(t -> t.id().toString()))
                .toList();
    }

    public static List<ChestTier> allTiers() {
        return orderedTiers;
    }

    public static Optional<ChestTier> getTier(@Nullable final ResourceLocation id) {
        return id == null ? Optional.empty() : Optional.ofNullable(tiers.get(id));
    }

    /** Filters rune weights down to currently registered + enabled runes with positive weight. */
    public static Map<ResourceLocation, Integer> eligibleRuneWeights(final ChestTier tier) {
        Map<ResourceLocation, Integer> eligible = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, Integer> entry : tier.runeWeights().entrySet()) {
            RuneDefinition def = RuneRegistry.get(entry.getKey()).orElse(null);
            if (def != null && RuneMetadataService.isEnabled(def) && entry.getValue() > 0) {
                eligible.put(entry.getKey(), entry.getValue());
            }
        }
        return eligible;
    }

    public static long effectiveTotalWeight(final ChestTier tier) {
        long runeSum = 0L;
        for (int w : eligibleRuneWeights(tier).values()) {
            runeSum += w;
        }
        return runeSum + tier.cashback0Weight() + tier.cashback20Weight() + tier.cashback50Weight();
    }

    /**
     * Pure weighted roll against an effective tier table. Does not mutate any state.
     *
     * @param isOwned ownership predicate used for duplicate-rune conversion
     */
    public static Optional<ChestOutcome> rollOutcome(
            final ChestTier tier,
            final Predicate<ResourceLocation> isOwned,
            final RandomSource random) {
        Map<ResourceLocation, Integer> eligibleRunes = eligibleRuneWeights(tier);
        long total = (long) tier.cashback0Weight() + tier.cashback20Weight() + tier.cashback50Weight();
        for (int w : eligibleRunes.values()) {
            total += w;
        }
        if (total <= 0L) {
            return Optional.empty();
        }

        long roll = nextLongBounded(random, total);
        for (Map.Entry<ResourceLocation, Integer> entry : eligibleRunes.entrySet()) {
            if (roll < entry.getValue()) {
                ResourceLocation runeId = entry.getKey();
                if (!isOwned.test(runeId)) {
                    return Optional.of(ChestOutcome.rune(runeId));
                }
                long refund = percentOf(tier.price(), tier.duplicateCashbackPercent());
                return Optional.of(ChestOutcome.cashback(refund, tier.duplicateCashbackPercent(), true));
            }
            roll -= entry.getValue();
        }

        int[] weights = {tier.cashback0Weight(), tier.cashback20Weight(), tier.cashback50Weight()};
        for (int i = 0; i < weights.length; i++) {
            if (roll < weights[i]) {
                int percent = CASHBACK_PERCENTS[i];
                return Optional.of(ChestOutcome.cashback(percentOf(tier.price(), percent), percent, false));
            }
            roll -= weights[i];
        }
        // Defensive fallback (unreachable when roll < total).
        return Optional.of(ChestOutcome.cashback(0L, 0, false));
    }

    /** Uniform long in [0, bound) without int truncation or modulo bias (JDK-style rejection sampling). */
    public static long nextLongBounded(final RandomSource random, final long bound) {
        if (bound <= 0L) {
            throw new IllegalArgumentException("bound must be > 0");
        }
        if (bound <= Integer.MAX_VALUE) {
            return random.nextInt((int) bound);
        }
        long m = bound - 1L;
        if ((bound & m) == 0L) {
            return (random.nextLong() >>> 1) & m;
        }
        long u = random.nextLong() >>> 1;
        long r = u % bound;
        while (u + m - r < 0L) {
            u = random.nextLong() >>> 1;
            r = u % bound;
        }
        return r;
    }

    /** Exact integer percentage floor (price * percent / 100), overflow-safe. */
    public static long percentOf(final long price, final int percent) {
        if (price <= 0L || percent <= 0) {
            return 0L;
        }
        int clamped = Math.min(100, percent);
        long base = Math.max(0L, price);
        return (base / 100L) * clamped + ((base % 100L) * clamped) / 100L;
    }

    public static ChestOpenResult openChest(final ServerPlayer player, final ResourceLocation tierId) {
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (!SkyllaConfig.chestsEnabled()) {
            return reject(player, ChestOpenResult.Status.CHESTS_DISABLED);
        }
        if (profile == null || tierId == null) {
            return reject(player, ChestOpenResult.Status.UNKNOWN_TIER);
        }
        ChestTier tier = getTier(tierId).orElse(null);
        if (tier == null) {
            return reject(player, ChestOpenResult.Status.UNKNOWN_TIER);
        }
        if (!tier.enabled()) {
            return reject(player, ChestOpenResult.Status.TIER_DISABLED);
        }
        if (isRateLimited(player)) {
            return ChestOpenResult.rejected(ChestOpenResult.Status.RATE_LIMITED);
        }

        if (effectiveTotalWeight(tier) <= 0L) {
            return reject(player, ChestOpenResult.Status.EMPTY_TABLE);
        }

        long price = tier.price();
        if (price > 0L && !profile.trySpendCoins(price)) {
            return reject(player, ChestOpenResult.Status.INSUFFICIENT_COINS);
        }

        Optional<ChestOutcome> rolled = rollOutcome(tier, profile::ownsEqualOrHigherTier, player.getRandom());
        if (rolled.isEmpty()) {
            throw new IllegalStateException("Chest roll unexpectedly empty after validation for " + tier.id());
        }

        ChestOutcome outcome = rolled.get();
        long resonanceGranted = 0L;
        if (outcome.runeUnlocked() && outcome.runeId() != null) {
            boolean newlyOwned = profile.unlock(outcome.runeId());
            RuneDefinition unlockedDef = RuneRegistry.get(outcome.runeId()).orElse(null);
            if (unlockedDef != null) {
                if (newlyOwned) {
                    resonanceGranted += ProfileService.grantKeystoneResonance(profile, unlockedDef);
                }
                ProfileService.revealNextTier(profile, unlockedDef);
            }
            long chestRes = SkyllaConfig.chestResonance(tier.price());
            if (chestRes > 0L) {
                resonanceGranted += profile.addResonance(chestRes);
            }
            if (SkyllaConfig.autoActivateOnUnlock() && SkyllaConfig.requireActivation()) {
                profile.setActive(outcome.runeId(), true, SkyllaConfig.maxActiveRunes());
            }
            com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
        } else if (outcome.cashbackCoins() > 0L) {
            // Cashback <= 50% of price < price (for price > 0), so balance can never exceed pre-open balance.
            profile.addCoins(outcome.cashbackCoins());
        }

        ProfileService.sync(player, profile);
        markOpenTick(player);
        sendOpenedFeedback(player, tier, outcome, resonanceGranted);
        return ChestOpenResult.opened(outcome);
    }

    private static ChestOpenResult reject(final ServerPlayer player, final ChestOpenResult.Status status) {
        if (player.connection != null && status != ChestOpenResult.Status.RATE_LIMITED) {
            player.displayClientMessage(Component.translatable(status.translationKey())
                    .withStyle(ChatFormatting.RED), true);
        }
        return ChestOpenResult.rejected(status);
    }

    private static void sendOpenedFeedback(
            final ServerPlayer player,
            final ChestTier tier,
            final ChestOutcome outcome,
            final long resonanceGranted) {
        if (player.connection != null) {
            if (resonanceGranted > 0L) {
                player.displayClientMessage(Component.translatable(
                                "message.skylla.chest.resonance_bar", resonanceGranted)
                        .withStyle(ChatFormatting.AQUA), true);
            }
            SkyllaNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    S2CChestOpenedPacket.fromOutcome(tier.id(), outcome, resonanceGranted));
            if (outcome.runeUnlocked() && outcome.runeId() != null && SkyllaConfig.announceUnlocks()) {
                RuneDefinition def = RuneRegistry.get(outcome.runeId()).orElse(null);
                if (def != null) {
                    player.sendSystemMessage(Component.translatable("message.skylla.chest.won_rune",
                                    Component.translatable(tier.translationKey()),
                                    Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()))
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            } else if (!outcome.runeUnlocked()) {
                Component text = outcome.cashbackPercent() > 0
                        ? Component.translatable("message.skylla.chest.cashback_bar",
                                outcome.cashbackCoins(), outcome.cashbackPercent()).withStyle(ChatFormatting.GOLD)
                        : Component.translatable("message.skylla.chest.empty_bar").withStyle(ChatFormatting.GRAY);
                player.displayClientMessage(text, true);
            }
        }
        playChestEffects(player, outcome);
    }

    private static void playChestEffects(final ServerPlayer player, final ChestOutcome outcome) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        double x = player.getX();
        double y = player.getY() + 1.0D;
        double z = player.getZ();
        if (outcome.runeUnlocked()) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.5F, 1.2F);
            level.sendParticles(ParticleTypes.ENCHANT, x, y, z, 24, 0.4D, 0.5D, 0.4D, 0.5D);
            level.sendParticles(ParticleTypes.SOUL, x, y, z, 8, 0.3D, 0.4D, 0.3D, 0.02D);
        } else if (outcome.cashbackCoins() > 0L) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 1.25F);
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 10, 0.25D, 0.35D, 0.25D, 0.02D);
        } else {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.35F, 0.8F);
            level.sendParticles(ParticleTypes.ASH, x, y, z, 14, 0.3D, 0.4D, 0.3D, 0.01D);
        }
    }

    private static boolean isRateLimited(final ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_OPEN_TICK.get(player.getUUID());
        return last != null && now - last < OPEN_COOLDOWN_TICKS;
    }

    private static void markOpenTick(final ServerPlayer player) {
        LAST_OPEN_TICK.put(player.getUUID(), player.level().getGameTime());
    }

    public static void clearPlayer(final UUID playerId) {
        LAST_OPEN_TICK.remove(playerId);
    }

    public static void clearAll() {
        LAST_OPEN_TICK.clear();
    }

    /**
     * Percent numerator helper for UI/odds tests: returns cashback band shares in [0, 100] over the
     * <b>effective</b> table (disabled/unknown runes excluded), matching {@link #rollOutcome} exactly.
     */
    public static List<Double> cashbackProbabilities(final ChestTier tier) {
        long effective = effectiveTotalWeight(tier);
        double total = Math.max(1L, effective);
        List<Double> result = new ArrayList<>(3);
        result.add(tier.cashback0Weight() * 100.0D / total);
        result.add(tier.cashback20Weight() * 100.0D / total);
        result.add(tier.cashback50Weight() * 100.0D / total);
        return List.copyOf(result);
    }
}
