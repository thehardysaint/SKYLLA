package com.hardysaint.skylla.discovery;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.event.CombatEventHandler;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.RuneMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.monster.Monster;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Modular discovery pipeline. New acquisition methods call {@link ProfileService#unlockRune} or
 * {@link ProfileService#discoverRune} with their {@link DiscoverySource}; datapack kill/advancement
 * rules are evaluated here on the server.
 *
 * <p>Rules are kept sorted by (source, rule ID) so overlapping datapack rules resolve identically across JVM
 * restarts, and each rune rolls at most once per kill. Fallback kill rules apply per rune: a datapack
 * rule for Aegis on Elder Guardians no longer suppresses the separate Shura boss fallback.</p>
 */
public final class DiscoveryService {
    private static volatile List<DiscoveryRule> orderedRules = List.of();

    private DiscoveryService() {
    }

    static void replaceRules(final Collection<DiscoveryRule> newRules) {
        Map<ResourceLocation, DiscoveryRule> unique = new LinkedHashMap<>();
        for (DiscoveryRule rule : newRules) {
            unique.put(rule.id(), rule);
        }
        orderedRules = unique.values().stream()
                .sorted(Comparator.comparing((DiscoveryRule r) -> r.source().ordinal())
                        .thenComparing(r -> r.id().toString()))
                .toList();
    }

    public static Collection<DiscoveryRule> rules() {
        return orderedRules;
    }

    /** Test/bootstrap hook for registering an in-memory rule set without a datapack reload. */
    public static void installRulesForTesting(final Collection<DiscoveryRule> newRules) {
        replaceRules(newRules);
    }

    public static void onEntityKilledByPlayer(final ServerPlayer killer, final LivingEntity target) {
        if (!SkyllaConfig.entityKillDiscoveryEnabled()
                || !CombatEventHandler.isValidOffensiveTarget(killer, target)) {
            return;
        }
        PlayerRuneProfile profile = PlayerProfileCapability.get(killer).orElse(null);
        if (profile == null) {
            return;
        }

        long syncedRevision = profile.revision();
        EntityType<?> type = target.getType();
        Set<ResourceLocation> datapackRuneTargets = new HashSet<>();
        for (DiscoveryRule rule : orderedRules) {
            if (rule.source() != DiscoverySource.ENTITY_KILL
                    || profile.ownsEqualOrHigherTier(rule.runeId())
                    || datapackRuneTargets.contains(rule.runeId())
                    || !rule.matchesKill(type)) {
                continue;
            }
            // At most one datapack roll per rune per kill, chosen deterministically by sorted rule ID.
            datapackRuneTargets.add(rule.runeId());
            profile.addDiscoveryProgress(rule.id(), 1L);
            if (RuneMath.rollChance(killer.getRandom(), rule.chanceFraction())) {
                if (ProfileService.unlockRune(killer, rule.runeId(), DiscoverySource.ENTITY_KILL).changed()) {
                    syncedRevision = profile.revision();
                }
            }
        }

        syncedRevision = evaluateFallbackKill(killer, target, profile, syncedRevision, datapackRuneTargets);
        if (profile.revision() != syncedRevision) {
            ProfileService.sync(killer, profile);
        }
    }

    private static long evaluateFallbackKill(
            final ServerPlayer killer,
            final LivingEntity target,
            final PlayerRuneProfile profile,
            long syncedRevision,
            final Set<ResourceLocation> datapackRuneTargets) {
        if (!datapackRuneTargets.contains(SkyllaRunes.LIFESTEAL_ID)
                && target instanceof Monster
                && target.getMobType() == MobType.UNDEAD) {
            List<ResourceLocation> tierOnePool = unownedPool(profile, datapackRuneTargets, 1, 1);
            if (!tierOnePool.isEmpty()) {
                profile.addDiscoveryProgress(Skylla.id("fallback/undead_kills"), 1L);
                if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.lifestealKillDiscoveryChanceFraction())) {
                    ResourceLocation pick = tierOnePool.get(killer.getRandom().nextInt(tierOnePool.size()));
                    if (ProfileService.unlockRune(killer, pick, DiscoverySource.ENTITY_KILL).changed()) {
                        syncedRevision = profile.revision();
                    }
                }
            }
        }

        EntityType<?> type = target.getType();
        boolean boss = type == EntityType.ENDER_DRAGON
                || type == EntityType.WITHER
                || type == EntityType.WARDEN
                || type == EntityType.ELDER_GUARDIAN;
        if (boss && !datapackRuneTargets.contains(SkyllaRunes.SHURA_ID)) {
            List<ResourceLocation> bossPool = unownedPool(profile, datapackRuneTargets, 2, 5);
            if (!bossPool.isEmpty()) {
                profile.addDiscoveryProgress(Skylla.id("fallback/boss_kills"), 1L);
                if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.shuraKillDiscoveryChanceFraction())) {
                    ResourceLocation pick = pickWeightedByTier(killer.getRandom(), bossPool);
                    if (ProfileService.unlockRune(killer, pick, DiscoverySource.ENTITY_KILL).changed()) {
                        syncedRevision = profile.revision();
                    }
                }
            }
        }
        return syncedRevision;
    }

    /** Deterministically ordered unowned, enabled built-in rune IDs in [minLevel..maxLevel]. */
    private static List<ResourceLocation> unownedPool(
            final PlayerRuneProfile profile,
            final Set<ResourceLocation> excluded,
            final int minLevel,
            final int maxLevel) {
        return com.hardysaint.skylla.rune.RuneRegistry.all().stream()
                .filter(com.hardysaint.skylla.rune.RuneMetadataService::isEnabled)
                .map(com.hardysaint.skylla.rune.RuneDefinition::id)
                .filter(id -> com.hardysaint.skylla.rune.RuneCatalog.levelOf(id) >= minLevel
                        && com.hardysaint.skylla.rune.RuneCatalog.levelOf(id) <= maxLevel)
                .filter(id -> !profile.ownsEqualOrHigherTier(id) && !excluded.contains(id))
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
    }

    /** Weights II/III/IV/V as 40/25/20/6 so boss fallback upgrades stay tier-appropriate. */
    static ResourceLocation pickWeightedByTier(
            final net.minecraft.util.RandomSource random, final java.util.List<ResourceLocation> pool) {
        int[] weights = {0, 0, 40, 25, 20, 6};
        long total = 0L;
        for (ResourceLocation id : pool) {
            total += weights[Math.max(0, Math.min(5, com.hardysaint.skylla.rune.RuneCatalog.levelOf(id)))];
        }
        if (total <= 0L) {
            return pool.get(random.nextInt(pool.size()));
        }
        long roll = (long) (random.nextDouble() * total);
        for (ResourceLocation id : pool) {
            roll -= weights[Math.max(0, Math.min(5, com.hardysaint.skylla.rune.RuneCatalog.levelOf(id)))];
            if (roll < 0L) {
                return id;
            }
        }
        return pool.get(pool.size() - 1);
    }

    public static void onAdvancementEarned(final ServerPlayer player, final ResourceLocation advancementId) {
        if (!SkyllaConfig.advancementDiscoveryEnabled()) {
            return;
        }
        PlayerRuneProfile profile = PlayerProfileCapability.get(player).orElse(null);
        if (profile == null) {
            return;
        }
        for (DiscoveryRule rule : orderedRules) {
            if (rule.source() != DiscoverySource.ADVANCEMENT
                    || profile.ownsEqualOrHigherTier(rule.runeId())
                    || !rule.matchesAdvancement(advancementId)) {
                continue;
            }
            if (RuneMath.rollChance(player.getRandom(), rule.chanceFraction())) {
                ProfileService.unlockRune(player, rule.runeId(), DiscoverySource.ADVANCEMENT);
            }
        }
    }
}
