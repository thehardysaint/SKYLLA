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
                    || profile.isOwned(rule.runeId())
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
        if (!profile.isOwned(SkyllaRunes.LIFESTEAL_ID)
                && !datapackRuneTargets.contains(SkyllaRunes.LIFESTEAL_ID)
                && target instanceof Monster
                && target.getMobType() == MobType.UNDEAD) {
            profile.addDiscoveryProgress(Skylla.id("fallback/undead_kills"), 1L);
            if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.lifestealKillDiscoveryChanceFraction())
                    && ProfileService.unlockRune(killer, SkyllaRunes.LIFESTEAL_ID, DiscoverySource.ENTITY_KILL).changed()) {
                syncedRevision = profile.revision();
            }
        }

        EntityType<?> type = target.getType();
        boolean boss = type == EntityType.ENDER_DRAGON
                || type == EntityType.WITHER
                || type == EntityType.WARDEN
                || type == EntityType.ELDER_GUARDIAN;
        if (!profile.isOwned(SkyllaRunes.SHURA_ID)
                && !datapackRuneTargets.contains(SkyllaRunes.SHURA_ID)
                && boss) {
            profile.addDiscoveryProgress(Skylla.id("fallback/boss_kills"), 1L);
            if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.shuraKillDiscoveryChanceFraction())
                    && ProfileService.unlockRune(killer, SkyllaRunes.SHURA_ID, DiscoverySource.ENTITY_KILL).changed()) {
                syncedRevision = profile.revision();
            }
        }
        return syncedRevision;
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
                    || profile.isOwned(rule.runeId())
                    || !rule.matchesAdvancement(advancementId)) {
                continue;
            }
            if (RuneMath.rollChance(player.getRandom(), rule.chanceFraction())) {
                ProfileService.unlockRune(player, rule.runeId(), DiscoverySource.ADVANCEMENT);
            }
        }
    }
}
