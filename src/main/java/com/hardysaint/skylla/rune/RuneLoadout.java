package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * Pure loadout resolution: at most one effective rune per family, deterministic priority ordering,
 * and O(owned) combat dispatch instead of scanning all 120 registered runes on every hit.
 */
public final class RuneLoadout {
    /**
     * Defensive abilities apply short-CD mitigation first (Aegis, Nullveil, Stoneguard), then sustain /
     * control (Rewind, Springtide, Undertow, Timewarp, Thorns, Wither, Tailwind, Phoenix), Undying last.
     */
    private static final List<RuneMechanic> DEFENSIVE_ORDER = List.of(
            RuneMechanic.AEGIS,
            RuneMechanic.NULLVEIL,
            RuneMechanic.STONEGUARD,
            RuneMechanic.REWIND,
            RuneMechanic.SPRINGTIDE,
            RuneMechanic.UNDERTOW,
            RuneMechanic.TIMEWARP,
            RuneMechanic.THORNS,
            RuneMechanic.WITHER,
            RuneMechanic.TAILWIND,
            RuneMechanic.PHOENIX,
            RuneMechanic.UNDYING);

    /** Offensive amplifiers read pre-hit HP first; direct hits, capped %max-HP strikes, AoE, debuffs follow. */
    private static final List<RuneMechanic> OFFENSIVE_HIT_ORDER = List.of(
            RuneMechanic.OPENER,
            RuneMechanic.EXECUTION,
            RuneMechanic.BERSERKER,
            RuneMechanic.DEADEYE,
            RuneMechanic.TEMPO,
            RuneMechanic.LIFESTEAL,
            RuneMechanic.SPELLBLADE,
            RuneMechanic.SOULBOLT,
            RuneMechanic.CINDERWAKE,
            RuneMechanic.LEVIATHAN,
            RuneMechanic.TEMPEST,
            RuneMechanic.SUNDER,
            RuneMechanic.WILDFIRE,
            RuneMechanic.SINGULARITY,
            RuneMechanic.FROSTBITE,
            RuneMechanic.VENOM,
            RuneMechanic.BLIGHT,
            RuneMechanic.FRENZY);

    private static final List<RuneMechanic> KILL_ORDER = List.of(
            RuneMechanic.SHURA,
            RuneMechanic.REAPER,
            RuneMechanic.BLOODRUSH,
            RuneMechanic.ECLIPSE);

    private static final List<RuneMechanic> PASSIVE_ORDER = List.of(
            RuneMechanic.RENEWAL,
            RuneMechanic.COLOSSUS);

    /** O(1) dispatch rank per (phase, mechanic); unmapped mechanics sort last deterministically by ID. */
    private static final int[][] PHASE_RANK = buildPhaseRanks();

    private static int[][] buildPhaseRanks() {
        int mechanicCount = RuneMechanic.values().length;
        int[][] ranks = new int[Phase.values().length][mechanicCount];
        List<List<RuneMechanic>> orders = List.of(OFFENSIVE_HIT_ORDER, DEFENSIVE_ORDER, KILL_ORDER, PASSIVE_ORDER);
        for (int p = 0; p < orders.size(); p++) {
            List<RuneMechanic> order = orders.get(p);
            Arrays.fill(ranks[p], order.size());
            for (int i = 0; i < order.size(); i++) {
                ranks[p][order.get(i).ordinal()] = i;
            }
        }
        return ranks;
    }

    /**
     * Immutable effective rune set pre-partitioned into all four combat/tick phases in one pass.
     * Reused across every hit/tick until the profile revision, activation rule, or config changes.
     */
    public static final class EffectiveLoadout {
        private final List<ResourceLocation> all;
        private final List<List<ResourceLocation>> byPhase;

        private EffectiveLoadout(final List<ResourceLocation> all, final List<List<ResourceLocation>> byPhase) {
            this.all = all;
            this.byPhase = byPhase;
        }

        public List<ResourceLocation> all() {
            return all;
        }

        public List<ResourceLocation> forPhase(final Phase phase) {
            return byPhase.get(phase.ordinal());
        }

        public boolean isEmpty() {
            return all.isEmpty();
        }

        /**
         * Returns the first rune in {@code phase} belonging to {@code mechanic}, or {@code null}.
         * Never assumes phase position (PASSIVE_ORDER places Renewal before Colossus).
         */
        @javax.annotation.Nullable
        public ResourceLocation firstOfMechanic(final Phase phase, final RuneMechanic mechanic) {
            if (mechanic == null) {
                return null;
            }
            for (ResourceLocation id : forPhase(phase)) {
                RuneFamily family = RuneCatalog.familyOf(id);
                if (family != null && family.mechanic() == mechanic) {
                    return id;
                }
            }
            return null;
        }
    }

    /** Single canonical server-side usability rule shared by every cached {@link #forProfile} caller. */
    public static boolean isServerUsable(final ResourceLocation runeId) {
        return runeId != null && RuneRegistry.get(runeId).map(RuneMetadataService::isEnabled).orElse(false);
    }

    private record CacheEntry(
            long revision,
            boolean requireActivation,
            long configVersion,
            long overridesVersion,
            EffectiveLoadout loadout) {
    }

    private static final Map<PlayerRuneProfile, CacheEntry> PROFILE_CACHE = new WeakHashMap<>();
    private static final EffectiveLoadout EMPTY_LOADOUT =
            new EffectiveLoadout(List.of(), List.of(List.of(), List.of(), List.of(), List.of()));

    private RuneLoadout() {
    }

    public static void clearProfileCache() {
        synchronized (PROFILE_CACHE) {
            PROFILE_CACHE.clear();
        }
    }

    public enum Phase {
        OFFENSIVE_HIT,
        DEFENSIVE,
        KILL,
        PASSIVE
    }

    /**
     * Returns the cached {@link EffectiveLoadout} for a server player profile using the single
     * canonical {@link #isServerUsable} predicate. Keying by (revision, requireActivation,
     * configVersion, overridesVersion) is sound precisely because every caller shares that predicate —
     * caller-specific subsets (e.g. Colossus-only) MUST post-filter the returned loadout instead of
     * passing a different predicate, which would otherwise poison the cache for combat dispatch.
     * Zero allocation on the hot path (combat hits, deaths, passive ticks).
     */
    public static EffectiveLoadout forProfile(
            final PlayerRuneProfile profile,
            final boolean requireActivation) {
        if (profile == null) {
            return EMPTY_LOADOUT;
        }
        long rev = profile.revision();
        long cfgVer = SkyllaConfig.configVersion();
        long metaVer = RuneMetadataService.overridesVersion();
        synchronized (PROFILE_CACHE) {
            CacheEntry entry = PROFILE_CACHE.get(profile);
            if (entry != null
                    && entry.revision() == rev
                    && entry.requireActivation() == requireActivation
                    && entry.configVersion() == cfgVer
                    && entry.overridesVersion() == metaVer) {
                return entry.loadout();
            }
            EffectiveLoadout built = resolvePhased(
                    profile.ownedRunes(), profile.activeRunes(), requireActivation,
                    RuneLoadout::isServerUsable);
            PROFILE_CACHE.put(profile, new CacheEntry(rev, requireActivation, cfgVer, metaVer, built));
            return built;
        }
    }

    /** Single-pass effective resolution + phase partitioning (at most one sort per non-empty phase). */
    public static EffectiveLoadout resolvePhased(
            final Collection<ResourceLocation> owned,
            final Set<ResourceLocation> explicitActive,
            final boolean requireActivation,
            final Predicate<ResourceLocation> isUsable) {
        List<ResourceLocation> all = resolveEffective(owned, explicitActive, requireActivation, isUsable);
        if (all.isEmpty()) {
            return EMPTY_LOADOUT;
        }
        List<List<ResourceLocation>> buckets = new ArrayList<>(Phase.values().length);
        for (int i = 0; i < Phase.values().length; i++) {
            buckets.add(new ArrayList<>(4));
        }
        for (ResourceLocation id : all) {
            RuneMechanic m = mechanicOf(id);
            if (m == null) {
                buckets.get(Phase.OFFENSIVE_HIT.ordinal()).add(id);
                buckets.get(Phase.DEFENSIVE.ordinal()).add(id);
                buckets.get(Phase.KILL.ordinal()).add(id);
                continue;
            }
            for (Phase phase : Phase.values()) {
                int rank = PHASE_RANK[phase.ordinal()][m.ordinal()];
                if (rank < phaseOrderSize(phase)) {
                    buckets.get(phase.ordinal()).add(id);
                }
            }
        }
        List<List<ResourceLocation>> frozen = new ArrayList<>(Phase.values().length);
        for (Phase phase : Phase.values()) {
            List<ResourceLocation> bucket = buckets.get(phase.ordinal());
            if (bucket.isEmpty()) {
                frozen.add(List.of());
            } else if (bucket.size() == 1) {
                frozen.add(List.of(bucket.get(0)));
            } else {
                int[] table = PHASE_RANK[phase.ordinal()];
                bucket.sort((a, b) -> {
                    int cmp = Integer.compare(rankOf(table, a), rankOf(table, b));
                    return cmp != 0 ? cmp : compareIds(a, b);
                });
                frozen.add(List.copyOf(bucket));
            }
        }
        return new EffectiveLoadout(all, List.copyOf(frozen));
    }

    private static int phaseOrderSize(final Phase phase) {
        return switch (phase) {
            case OFFENSIVE_HIT -> OFFENSIVE_HIT_ORDER.size();
            case DEFENSIVE -> DEFENSIVE_ORDER.size();
            case KILL -> KILL_ORDER.size();
            case PASSIVE -> PASSIVE_ORDER.size();
        };
    }

    /**
     * Resolves the single effective rune per family.
     *
     * @param owned            owned rune IDs
     * @param explicitActive   explicitly activated rune IDs (subset of owned)
     * @param requireActivation when true, only explicitActive are considered; otherwise highest owned level wins
     * @param isUsable         registered + enabled predicate
     */
    public static List<ResourceLocation> resolveEffective(
            final Collection<ResourceLocation> owned,
            final Set<ResourceLocation> explicitActive,
            final boolean requireActivation,
            final Predicate<ResourceLocation> isUsable) {
        Collection<ResourceLocation> source = requireActivation ? explicitActive : owned;
        if (source.isEmpty()) {
            return List.of();
        }
        Map<ResourceLocation, ResourceLocation> bestByFamily = new HashMap<>();
        for (ResourceLocation id : source) {
            if (id == null || (requireActivation && !owned.contains(id)) || !isUsable.test(id)) {
                continue;
            }
            ResourceLocation familyKey = RuneCatalog.familyKeyOf(id);
            ResourceLocation current = bestByFamily.get(familyKey);
            if (current == null || RuneCatalog.levelOf(id) > RuneCatalog.levelOf(current)) {
                bestByFamily.put(familyKey, id);
            }
        }
        List<ResourceLocation> result = new ArrayList<>(bestByFamily.values());
        result.sort(RuneLoadout::compareIds);
        return List.copyOf(result);
    }

    /** Zero-allocation ID ordering (1.20.1 ResourceLocation.toString() concatenates on every call). */
    public static int compareIds(final ResourceLocation a, final ResourceLocation b) {
        int ns = a.getNamespace().compareTo(b.getNamespace());
        return ns != 0 ? ns : a.getPath().compareTo(b.getPath());
    }

    /** Mechanic of a rune's family, or {@code null}. Allocation-free: this runs per rune per hit. */
    private static RuneMechanic mechanicOf(final ResourceLocation id) {
        RuneFamily family = RuneCatalog.familyOf(id);
        return family == null ? null : family.mechanic();
    }

    private static int rankOf(final int[] table, final ResourceLocation id) {
        RuneMechanic m = mechanicOf(id);
        return m == null ? table.length : table[m.ordinal()];
    }

    public static List<ResourceLocation> forPhase(
            final Collection<ResourceLocation> effectiveRunes, final Phase phase) {
        if (effectiveRunes.isEmpty()) {
            return List.of();
        }
        int[] table = PHASE_RANK[phase.ordinal()];
        int knownLimit = phaseOrderSize(phase);
        List<ResourceLocation> out = new ArrayList<>(Math.min(8, effectiveRunes.size()));
        for (ResourceLocation id : effectiveRunes) {
            RuneMechanic mechanic = mechanicOf(id);
            if (mechanic == null) {
                if (phase != Phase.PASSIVE) {
                    out.add(id);
                }
            } else if (table[mechanic.ordinal()] < knownLimit) {
                out.add(id);
            }
        }
        if (out.isEmpty()) {
            return List.of();
        }
        if (out.size() == 1) {
            return List.of(out.get(0));
        }
        out.sort((a, b) -> {
            int cmp = Integer.compare(rankOf(table, a), rankOf(table, b));
            return cmp != 0 ? cmp : compareIds(a, b);
        });
        return List.copyOf(out);
    }
}
