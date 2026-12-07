package com.hardysaint.skylla.rune;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Pure loadout resolution: at most one effective rune per family, deterministic priority ordering,
 * and O(owned) combat dispatch instead of scanning all 120 registered runes on every hit.
 */
public final class RuneLoadout {
    /** Defensive abilities apply short-CD mitigation first and clutch Undying last. */
    private static final List<RuneMechanic> DEFENSIVE_ORDER = List.of(
            RuneMechanic.AEGIS,
            RuneMechanic.STONEGUARD,
            RuneMechanic.THORNS,
            RuneMechanic.WITHER,
            RuneMechanic.TAILWIND,
            RuneMechanic.UNDYING);

    private static final Set<RuneMechanic> DEFENSIVE_SET = EnumSet.copyOf(DEFENSIVE_ORDER);

    /** Offensive amplifiers read pre-hit HP first; on-hit procs and debuffs follow. */
    private static final List<RuneMechanic> OFFENSIVE_HIT_ORDER = List.of(
            RuneMechanic.OPENER,
            RuneMechanic.EXECUTION,
            RuneMechanic.BERSERKER,
            RuneMechanic.DEADEYE,
            RuneMechanic.LIFESTEAL,
            RuneMechanic.SPELLBLADE,
            RuneMechanic.SOULBOLT,
            RuneMechanic.TEMPEST,
            RuneMechanic.SUNDER,
            RuneMechanic.FROSTBITE,
            RuneMechanic.VENOM,
            RuneMechanic.BLIGHT,
            RuneMechanic.FRENZY);

    private static final List<RuneMechanic> KILL_ORDER = List.of(
            RuneMechanic.SHURA,
            RuneMechanic.REAPER,
            RuneMechanic.BLOODRUSH);

    private RuneLoadout() {
    }

    public enum Phase {
        OFFENSIVE_HIT,
        DEFENSIVE,
        KILL,
        PASSIVE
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
        result.sort(Comparator.comparing(ResourceLocation::toString));
        return List.copyOf(result);
    }

    public static List<ResourceLocation> forPhase(
            final Collection<ResourceLocation> effectiveRunes, final Phase phase) {
        List<ResourceLocation> out = new ArrayList<>();
        for (ResourceLocation id : effectiveRunes) {
            RuneMechanic mechanic = RuneCatalog.familyOfRune(id)
                    .map(RuneFamily::mechanic)
                    .orElse(null);
            if (mechanic == null) {
                if (phase != Phase.PASSIVE) {
                    out.add(id);
                }
                continue;
            }
            boolean include = switch (phase) {
                case OFFENSIVE_HIT -> OFFENSIVE_HIT_ORDER.contains(mechanic);
                case DEFENSIVE -> DEFENSIVE_SET.contains(mechanic);
                case KILL -> KILL_ORDER.contains(mechanic);
                case PASSIVE -> mechanic == RuneMechanic.RENEWAL || mechanic == RuneMechanic.COLOSSUS;
            };
            if (include) {
                out.add(id);
            }
        }
        List<RuneMechanic> order = switch (phase) {
            case OFFENSIVE_HIT -> OFFENSIVE_HIT_ORDER;
            case DEFENSIVE -> DEFENSIVE_ORDER;
            case KILL -> KILL_ORDER;
            case PASSIVE -> List.of(RuneMechanic.RENEWAL, RuneMechanic.COLOSSUS);
        };
        out.sort(Comparator
                .comparingInt((ResourceLocation id) -> {
                    RuneMechanic m = RuneCatalog.familyOfRune(id).map(RuneFamily::mechanic).orElse(null);
                    int idx = m == null ? -1 : order.indexOf(m);
                    return idx < 0 ? order.size() : idx;
                })
                .thenComparing(ResourceLocation::toString));
        return List.copyOf(out);
    }
}
