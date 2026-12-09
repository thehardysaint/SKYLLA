package com.hardysaint.skylla.discovery;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.event.CombatEventHandler;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRarity;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.RuneMath;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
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
    private record TaggedKillRule(DiscoveryRule rule, TagKey<EntityType<?>> tag) {
    }

    /** Pre-indexed rules so kills/advancements only visit matching entries instead of scanning all 52. */
    private record RuleIndex(
            List<DiscoveryRule> ordered,
            Map<ResourceLocation, List<DiscoveryRule>> killByEntityId,
            List<TaggedKillRule> taggedKillRules,
            Map<ResourceLocation, List<DiscoveryRule>> advancementById) {
        private static final RuleIndex EMPTY = new RuleIndex(List.of(), Map.of(), List.of(), Map.of());
    }

    /** Enabled, sorted built-in rune IDs per level [1..5]; rebuilt only on config/datapack reload. */
    private record PoolSnapshot(
            long configVersion,
            long overridesVersion,
            List<List<ResourceLocation>> byLevel) {
    }

    private static volatile RuleIndex ruleIndex = RuleIndex.EMPTY;
    private static volatile PoolSnapshot poolSnapshot;

    private DiscoveryService() {
    }

    static void replaceRules(final Collection<DiscoveryRule> newRules) {
        Map<ResourceLocation, DiscoveryRule> unique = new LinkedHashMap<>();
        for (DiscoveryRule rule : newRules) {
            unique.put(rule.id(), rule);
        }
        List<DiscoveryRule> ordered = unique.values().stream()
                .sorted(Comparator.comparing((DiscoveryRule r) -> r.source().ordinal())
                        .thenComparing(r -> r.id().toString()))
                .toList();
        Map<ResourceLocation, List<DiscoveryRule>> byEntity = new HashMap<>();
        Map<ResourceLocation, List<DiscoveryRule>> byAdvancement = new HashMap<>();
        List<TaggedKillRule> tagged = new ArrayList<>();
        for (DiscoveryRule rule : ordered) {
            if (rule.source() == DiscoverySource.ENTITY_KILL) {
                for (ResourceLocation entityId : rule.entityIds()) {
                    byEntity.computeIfAbsent(entityId, k -> new ArrayList<>(2)).add(rule);
                }
                if (rule.entityTag() != null) {
                    tagged.add(new TaggedKillRule(rule, TagKey.create(Registries.ENTITY_TYPE, rule.entityTag())));
                }
            } else if (rule.source() == DiscoverySource.ADVANCEMENT && rule.advancementId() != null) {
                byAdvancement.computeIfAbsent(rule.advancementId(), k -> new ArrayList<>(2)).add(rule);
            }
        }
        Map<ResourceLocation, List<DiscoveryRule>> frozenEntity = new HashMap<>();
        byEntity.forEach((k, v) -> frozenEntity.put(k, List.copyOf(v)));
        Map<ResourceLocation, List<DiscoveryRule>> frozenAdv = new HashMap<>();
        byAdvancement.forEach((k, v) -> frozenAdv.put(k, List.copyOf(v)));
        ruleIndex = new RuleIndex(ordered, Map.copyOf(frozenEntity), List.copyOf(tagged), Map.copyOf(frozenAdv));
    }

    private static List<List<ResourceLocation>> enabledByLevel() {
        long cfgVer = SkyllaConfig.configVersion();
        long metaVer = RuneMetadataService.overridesVersion();
        PoolSnapshot snap = poolSnapshot;
        if (snap != null && snap.configVersion() == cfgVer && snap.overridesVersion() == metaVer) {
            return snap.byLevel();
        }
        List<List<ResourceLocation>> levels = new ArrayList<>(RuneLevelSpec.MAX_LEVEL + 1);
        for (int i = 0; i <= RuneLevelSpec.MAX_LEVEL; i++) {
            levels.add(new ArrayList<>());
        }
        for (RuneDefinition def : RuneRegistry.all()) {
            if (RuneMetadataService.isEnabled(def)) {
                int lvl = Math.max(1, Math.min(RuneLevelSpec.MAX_LEVEL, RuneCatalog.levelOf(def.id())));
                levels.get(lvl).add(def.id());
            }
        }
        List<List<ResourceLocation>> frozen = new ArrayList<>(levels.size());
        frozen.add(List.of());
        for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
            List<ResourceLocation> list = levels.get(lvl);
            list.sort(RuneLoadout::compareIds);
            frozen.add(List.copyOf(list));
        }
        List<List<ResourceLocation>> immutable = List.copyOf(frozen);
        poolSnapshot = new PoolSnapshot(cfgVer, metaVer, immutable);
        return immutable;
    }

    public static Collection<DiscoveryRule> rules() {
        return ruleIndex.ordered();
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
        RuleIndex index = ruleIndex;
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(type);
        List<DiscoveryRule> directRules = typeId != null ? index.killByEntityId().get(typeId) : null;
        boolean hasTagged = !index.taggedKillRules().isEmpty();
        Set<ResourceLocation> datapackRuneTargets = Set.of();
        if ((directRules != null && !directRules.isEmpty()) || hasTagged) {
            Set<ResourceLocation> mutableTargets = new HashSet<>(4);
            if (!hasTagged) {
                if (directRules != null) {
                    for (DiscoveryRule rule : directRules) {
                        syncedRevision = rollKillRule(killer, profile, syncedRevision, rule, mutableTargets);
                    }
                }
            } else {
                // Merge direct + tag matches and restore global sorted-rule-ID priority.
                List<DiscoveryRule> combined = new ArrayList<>(4);
                if (directRules != null) {
                    combined.addAll(directRules);
                }
                for (TaggedKillRule tagged : index.taggedKillRules()) {
                    if (type.is(tagged.tag()) && !combined.contains(tagged.rule())) {
                        combined.add(tagged.rule());
                    }
                }
                if (combined.size() > 1) {
                    combined.sort(Comparator.comparing(r -> r.id().toString()));
                }
                for (DiscoveryRule rule : combined) {
                    syncedRevision = rollKillRule(killer, profile, syncedRevision, rule, mutableTargets);
                }
            }
            datapackRuneTargets = mutableTargets;
        }

        syncedRevision = evaluateFallbackKill(killer, target, profile, syncedRevision, datapackRuneTargets);
        if (profile.revision() != syncedRevision) {
            ProfileService.sync(killer, profile);
        }
    }

    private static long rollKillRule(
            final ServerPlayer killer,
            final PlayerRuneProfile profile,
            long syncedRevision,
            final DiscoveryRule rule,
            final Set<ResourceLocation> rolledTargets) {
        if (profile.ownsEqualOrHigherTier(rule.runeId()) || !rolledTargets.add(rule.runeId())) {
            return syncedRevision;
        }
        // At most one datapack roll per rune per kill, chosen deterministically by sorted rule ID.
        profile.addDiscoveryProgress(rule.id(), 1L);
        if (RuneMath.rollChance(killer.getRandom(), rule.chanceFraction())) {
            if (ProfileService.unlockRune(killer, rule.runeId(), DiscoverySource.ENTITY_KILL).changed()) {
                syncedRevision = profile.revision();
            }
        }
        return syncedRevision;
    }

    private static long evaluateFallbackKill(
            final ServerPlayer killer,
            final LivingEntity target,
            final PlayerRuneProfile profile,
            long syncedRevision,
            final Set<ResourceLocation> datapackRuneTargets) {
        if (!datapackRuneTargets.contains(SkyllaRunes.LIFESTEAL_ID)
                && target instanceof Monster
                && target.getMobType() == MobType.UNDEAD
                && hasUnowned(profile, datapackRuneTargets, 1, 1)) {
            profile.addDiscoveryProgress(Skylla.id("fallback/undead_kills"), 1L);
            if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.lifestealKillDiscoveryChanceFraction())) {
                List<ResourceLocation> tierOnePool = unownedPool(profile, datapackRuneTargets, 1, 1);
                if (!tierOnePool.isEmpty()) {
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
        // Generic boss fallback covers II..V only; Relic VI & Transcendent VII stay exclusive to explicit
        // keystone rules, high chests, End/Ancient tomes, and Rune Ascension.
        int maxBossFallbackLevel = RuneRarity.MYTHICAL.sortOrder();
        if (boss && !datapackRuneTargets.contains(SkyllaRunes.SHURA_ID)
                && hasUnowned(profile, datapackRuneTargets, 2, maxBossFallbackLevel)) {
            profile.addDiscoveryProgress(Skylla.id("fallback/boss_kills"), 1L);
            if (RuneMath.rollChance(killer.getRandom(), SkyllaConfig.shuraKillDiscoveryChanceFraction())) {
                List<ResourceLocation> bossPool = unownedPool(profile, datapackRuneTargets, 2, maxBossFallbackLevel);
                if (!bossPool.isEmpty()) {
                    ResourceLocation pick = pickWeightedByTier(killer.getRandom(), bossPool);
                    if (ProfileService.unlockRune(killer, pick, DiscoverySource.ENTITY_KILL).changed()) {
                        syncedRevision = profile.revision();
                    }
                }
            }
        }
        return syncedRevision;
    }

    /** Allocation-free eligibility probe so failed fallback rolls never build candidate lists. */
    private static boolean hasUnowned(
            final PlayerRuneProfile profile,
            final Set<ResourceLocation> excluded,
            final int minLevel,
            final int maxLevel) {
        List<List<ResourceLocation>> byLevel = enabledByLevel();
        int lo = Math.max(1, minLevel);
        int hi = Math.min(RuneLevelSpec.MAX_LEVEL, maxLevel);
        for (int lvl = lo; lvl <= hi; lvl++) {
            for (ResourceLocation id : byLevel.get(lvl)) {
                if (!excluded.contains(id) && !profile.ownsEqualOrHigherTier(id)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Deterministically ordered unowned, enabled built-in rune IDs in [minLevel..maxLevel]. */
    private static List<ResourceLocation> unownedPool(
            final PlayerRuneProfile profile,
            final Set<ResourceLocation> excluded,
            final int minLevel,
            final int maxLevel) {
        List<List<ResourceLocation>> byLevel = enabledByLevel();
        List<ResourceLocation> out = new ArrayList<>();
        int lo = Math.max(1, minLevel);
        int hi = Math.min(RuneLevelSpec.MAX_LEVEL, maxLevel);
        for (int lvl = lo; lvl <= hi; lvl++) {
            for (ResourceLocation id : byLevel.get(lvl)) {
                if (!excluded.contains(id) && !profile.ownsEqualOrHigherTier(id)) {
                    out.add(id);
                }
            }
        }
        return out;
    }

    private static final int[] BOSS_TIER_WEIGHTS = {0, 0, 40, 25, 20, 6};

    /**
     * Weights II/III/IV/V as 40/25/20/6 so boss fallback upgrades stay tier-appropriate.
     *
     * <p>VI–X are deliberately excluded: they are only reachable through explicit discovery rules, chests,
     * tomes, or Ascension, so a fallback roll can never hand out an apex tier.</p>
     */
    static ResourceLocation pickWeightedByTier(
            final net.minecraft.util.RandomSource random, final java.util.List<ResourceLocation> pool) {
        long total = 0L;
        for (ResourceLocation id : pool) {
            total += BOSS_TIER_WEIGHTS[Math.max(0, Math.min(5, RuneCatalog.levelOf(id)))];
        }
        if (total <= 0L) {
            return pool.get(random.nextInt(pool.size()));
        }
        long roll = (long) (random.nextDouble() * total);
        for (ResourceLocation id : pool) {
            roll -= BOSS_TIER_WEIGHTS[Math.max(0, Math.min(5, RuneCatalog.levelOf(id)))];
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
        List<DiscoveryRule> matching = ruleIndex.advancementById().get(advancementId);
        if (matching == null || matching.isEmpty()) {
            return;
        }
        for (DiscoveryRule rule : matching) {
            if (profile.ownsEqualOrHigherTier(rule.runeId())) {
                continue;
            }
            if (RuneMath.rollChance(player.getRandom(), rule.chanceFraction())) {
                ProfileService.unlockRune(player, rule.runeId(), DiscoverySource.ADVANCEMENT);
            }
        }
    }
}
