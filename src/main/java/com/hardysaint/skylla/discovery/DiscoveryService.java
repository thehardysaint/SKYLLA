package com.hardysaint.skylla.discovery;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.RuneMath;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.monster.Monster;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Modular discovery pipeline. New acquisition methods call {@link ProfileService#unlockRune} or
 * {@link ProfileService#discoverRune} with their {@link DiscoverySource}; datapack kill/advancement
 * rules are evaluated here on the server.
 */
public final class DiscoveryService {
    private static volatile Map<ResourceLocation, DiscoveryRule> rules = Map.of();

    private DiscoveryService() {
    }

    static void replaceRules(final Collection<DiscoveryRule> newRules) {
        Map<ResourceLocation, DiscoveryRule> copy = new LinkedHashMap<>();
        for (DiscoveryRule rule : newRules) {
            copy.put(rule.id(), rule);
        }
        rules = Map.copyOf(copy);
    }

    public static Collection<DiscoveryRule> rules() {
        return rules.values();
    }

    public static void onEntityKilledByPlayer(final ServerPlayer killer, final LivingEntity target) {
        if (!SkyllaConfig.entityKillDiscoveryEnabled()) {
            return;
        }
        PlayerRuneProfile profile = PlayerProfileCapability.get(killer).orElse(null);
        if (profile == null) {
            return;
        }

        long syncedRevision = profile.revision();
        EntityType<?> type = target.getType();
        boolean matchedDatapackRule = false;
        for (DiscoveryRule rule : rules.values()) {
            if (profile.isOwned(rule.runeId()) || !rule.matchesKill(type)) {
                continue;
            }
            matchedDatapackRule = true;
            profile.addDiscoveryProgress(rule.id(), 1L);
            if (RuneMath.rollChance(killer.getRandom(), rule.chanceFraction())) {
                if (ProfileService.unlockRune(killer, rule.runeId(), DiscoverySource.ENTITY_KILL).changed()) {
                    syncedRevision = profile.revision();
                }
            }
        }

        if (!matchedDatapackRule) {
            syncedRevision = evaluateFallbackKill(killer, target, profile, syncedRevision);
        }
        if (profile.revision() != syncedRevision) {
            ProfileService.sync(killer, profile);
        }
    }

    private static long evaluateFallbackKill(
            final ServerPlayer killer,
            final LivingEntity target,
            final PlayerRuneProfile profile,
            long syncedRevision) {
        if (!profile.isOwned(SkyllaRunes.LIFESTEAL_ID)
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
        if (!profile.isOwned(SkyllaRunes.SHURA_ID) && boss) {
            profile.addDiscoveryProgress(Skylla.id("fallback/boss_kills"), 1L);
            if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.shuraKillDiscoveryChanceFraction())
                    && ProfileService.unlockRune(killer, SkyllaRunes.SHURA_ID, DiscoverySource.ENTITY_KILL).changed()) {
                syncedRevision = profile.revision();
            }
        }
        return syncedRevision;
    }

    public static void onAdvancementEarned(final ServerPlayer player, final ResourceLocation advancementId) {
        PlayerRuneProfile profile = PlayerProfileCapability.get(player).orElse(null);
        if (profile == null) {
            return;
        }
        for (DiscoveryRule rule : rules.values()) {
            if (profile.isOwned(rule.runeId()) || !rule.matchesAdvancement(advancementId)) {
                continue;
            }
            if (RuneMath.rollChance(player.getRandom(), rule.chanceFraction())) {
                ProfileService.unlockRune(player, rule.runeId(), DiscoverySource.ADVANCEMENT);
            }
        }
    }
}
