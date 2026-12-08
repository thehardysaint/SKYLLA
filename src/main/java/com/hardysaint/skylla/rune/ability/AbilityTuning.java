package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Immutable snapshot of server ability & activation tuning mirrored to clients in
 * {@link com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket} so GUI stat lines, projectile notes,
 * activation buttons, HUD bars, and Sealed Rune tooltips display exact server numbers for all 120 runes.
 *
 * <p>Server combat logic always reads {@link SkyllaConfig} directly; this snapshot exists purely for
 * presentation and preview. Decoded specs are defensively clamped by {@link RuneLevelSpec}.</p>
 */
public record AbilityTuning(
        boolean requireActivation,
        Map<ResourceLocation, RuneLevelSpec> specs,
        Set<ResourceLocation> projectileFamilies,
        double maxTotalDamageReductionPercent,
        boolean tomeAllowDuplicateSalvage,
        int tomeSalvagePercentOfStorePrice,
        long tomeMinimumSalvageCoins,
        com.hardysaint.skylla.rune.ascension.AscensionRules ascension,
        int maxActiveRunes
) {
    public static final int MAX_SPECS = 4096;

    private static volatile AbilityTuning serverCache;
    private static volatile long serverCacheVersion = -1L;

    public AbilityTuning {
        specs = specs == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(specs));
        projectileFamilies = projectileFamilies == null
                ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(projectileFamilies));
        maxTotalDamageReductionPercent = SkyllaConfig.clampDouble(maxTotalDamageReductionPercent, 50.0D, 90.0D);
        tomeSalvagePercentOfStorePrice = Math.max(0, Math.min(100, tomeSalvagePercentOfStorePrice));
        tomeMinimumSalvageCoins = Math.max(0L, Math.min(1_000_000_000L, tomeMinimumSalvageCoins));
        ascension = ascension == null
                ? com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT : ascension;
        maxActiveRunes = maxActiveRunes < 0 ? -1 : Math.min(1000, maxActiveRunes);
    }

    /** v7-compatible convenience constructor (uses default v0.3.0 ascension rules). */
    public AbilityTuning(
            final boolean requireActivation,
            final Map<ResourceLocation, RuneLevelSpec> specs,
            final Set<ResourceLocation> projectileFamilies,
            final double maxTotalDamageReductionPercent,
            final boolean tomeAllowDuplicateSalvage,
            final int tomeSalvagePercentOfStorePrice,
            final long tomeMinimumSalvageCoins) {
        this(requireActivation, specs, projectileFamilies, maxTotalDamageReductionPercent,
                tomeAllowDuplicateSalvage, tomeSalvagePercentOfStorePrice, tomeMinimumSalvageCoins,
                com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT, -1);
    }

    /** v8 convenience constructor (unlimited active runes when maxActiveRunes is not supplied). */
    public AbilityTuning(
            final boolean requireActivation,
            final Map<ResourceLocation, RuneLevelSpec> specs,
            final Set<ResourceLocation> projectileFamilies,
            final double maxTotalDamageReductionPercent,
            final boolean tomeAllowDuplicateSalvage,
            final int tomeSalvagePercentOfStorePrice,
            final long tomeMinimumSalvageCoins,
            final com.hardysaint.skylla.rune.ascension.AscensionRules ascension) {
        this(requireActivation, specs, projectileFamilies, maxTotalDamageReductionPercent,
                tomeAllowDuplicateSalvage, tomeSalvagePercentOfStorePrice, tomeMinimumSalvageCoins,
                ascension, -1);
    }

    public static void invalidateServerCache() {
        serverCache = null;
    }

    /**
     * Authoritative snapshot from loaded server config (falls back to defaults pre-load). Cached against
     * {@link SkyllaConfig#configVersion()} so combat projectile checks never rebuild all 120 specs per hit.
     */
    public static AbilityTuning fromServerConfig() {
        long version = SkyllaConfig.configVersion();
        AbilityTuning cached = serverCache;
        if (cached != null && serverCacheVersion == version) {
            return cached;
        }
        Map<ResourceLocation, RuneLevelSpec> resolved = new LinkedHashMap<>();
        Set<ResourceLocation> projectiles = new LinkedHashSet<>();
        for (RuneFamily family : RuneCatalog.families()) {
            if (SkyllaConfig.allowProjectiles(RuneCatalog.runeId(family.id(), 1))) {
                projectiles.add(family.id());
            }
            for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
                ResourceLocation id = RuneCatalog.runeId(family.id(), lvl);
                resolved.put(id, SkyllaConfig.effectiveSpec(id));
            }
        }
        AbilityTuning built = new AbilityTuning(
                SkyllaConfig.requireActivation(),
                resolved,
                projectiles,
                SkyllaConfig.maxTotalDamageReductionPercent(),
                SkyllaConfig.tomeAllowDuplicateSalvage(),
                SkyllaConfig.tomeSalvagePercentOfStorePrice(),
                SkyllaConfig.tomeMinimumSalvageCoins(),
                SkyllaConfig.ascensionRules(),
                SkyllaConfig.maxActiveRunes());
        serverCache = built;
        serverCacheVersion = version;
        return built;
    }

    /** Pure catalog defaults with zero config reads — safe for unsynced remote clients before login sync. */
    public static AbilityTuning defaults() {
        return DefaultsHolder.INSTANCE;
    }

    private static final class DefaultsHolder {
        private static final AbilityTuning INSTANCE = buildDefaults();

        private static AbilityTuning buildDefaults() {
            Map<ResourceLocation, RuneLevelSpec> resolved = new LinkedHashMap<>();
            Set<ResourceLocation> projectiles = new LinkedHashSet<>();
            for (RuneFamily family : RuneCatalog.families()) {
                if (family.mechanic().defaultAllowProjectiles()) {
                    projectiles.add(family.id());
                }
                for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
                    ResourceLocation id = RuneCatalog.runeId(family.id(), lvl);
                    resolved.put(id, family.spec(lvl));
                }
            }
            return new AbilityTuning(false, resolved, projectiles, 80.0D, true, 35, 25L,
                    com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT, -1);
        }
    }

    public RuneLevelSpec specFor(final ResourceLocation runeId) {
        RuneLevelSpec spec = specs.get(runeId);
        if (spec != null) {
            return spec;
        }
        return RuneCatalog.defaultSpec(runeId).orElseGet(() ->
                new RuneLevelSpec(Math.max(1, RuneCatalog.levelOf(runeId)), 0.0D, 0.0D, 0, 0L, -1, -1, 0, 0));
    }

    public boolean allowsProjectiles(final ResourceLocation runeId) {
        return projectileFamilies.contains(RuneCatalog.familyKeyOf(runeId));
    }

    /** Overflow-safe duplicate salvage quote matching server {@link SkyllaConfig#tomeSalvageCoins(long)}. */
    public long tomeSalvageCoins(final long storePrice) {
        long price = Math.max(0L, storePrice);
        if (!tomeAllowDuplicateSalvage || tomeSalvagePercentOfStorePrice <= 0) {
            return 0L;
        }
        int pct = Math.max(0, Math.min(100, tomeSalvagePercentOfStorePrice));
        long scaled = (price / 100L) * pct + ((price % 100L) * pct) / 100L;
        return Math.max(tomeMinimumSalvageCoins, scaled);
    }

    /** Client-safe duplicate-tome Resonance quote matching {@link SkyllaConfig#tomeSalvageResonance(int)}. */
    public long tomeSalvageResonance(final int level) {
        if (!tomeAllowDuplicateSalvage || tomeSalvagePercentOfStorePrice <= 0) {
            return 0L;
        }
        return com.hardysaint.skylla.rune.ascension.AscensionRules.tomeSalvageResonance(
                level, tomeSalvagePercentOfStorePrice);
    }

    public void encode(final FriendlyByteBuf buf) {
        int flags = (requireActivation ? 1 : 0) | (tomeAllowDuplicateSalvage ? 2 : 0);
        buf.writeByte(flags);
        buf.writeDouble(maxTotalDamageReductionPercent);
        buf.writeByte(tomeSalvagePercentOfStorePrice);
        buf.writeVarLong(tomeMinimumSalvageCoins);
        ascension.encode(buf);
        buf.writeVarInt(maxActiveRunes + 1); // -1 (unlimited) -> 0; 0..1000 -> 1..1001
        buf.writeVarInt(Math.min(MAX_SPECS, specs.size()));
        int written = 0;
        for (Map.Entry<ResourceLocation, RuneLevelSpec> entry : specs.entrySet()) {
            if (written++ >= MAX_SPECS) {
                break;
            }
            buf.writeResourceLocation(entry.getKey());
            entry.getValue().encode(buf);
        }
        buf.writeVarInt(Math.min(MAX_SPECS, projectileFamilies.size()));
        written = 0;
        for (ResourceLocation familyId : projectileFamilies) {
            if (familyId != null && written++ < MAX_SPECS) {
                buf.writeResourceLocation(familyId);
            }
        }
    }

    public static AbilityTuning decode(final FriendlyByteBuf buf) {
        int flags = buf.readUnsignedByte();
        double drCap = SkyllaConfig.clampDouble(buf.readDouble(), 50.0D, 90.0D);
        int salvagePct = Math.max(0, Math.min(100, buf.readUnsignedByte()));
        long salvageMin = Math.max(0L, Math.min(1_000_000_000L, buf.readVarLong()));
        com.hardysaint.skylla.rune.ascension.AscensionRules asc =
                com.hardysaint.skylla.rune.ascension.AscensionRules.decode(buf);
        int maxActive = Math.max(0, Math.min(1001, buf.readVarInt())) - 1;
        int specCount = Math.max(0, Math.min(MAX_SPECS, buf.readVarInt()));
        Map<ResourceLocation, RuneLevelSpec> decodedSpecs = new LinkedHashMap<>();
        for (int i = 0; i < specCount; i++) {
            ResourceLocation id = buf.readResourceLocation();
            RuneLevelSpec spec = RuneLevelSpec.decode(buf);
            decodedSpecs.put(id, spec);
        }
        int familyCount = Math.max(0, Math.min(MAX_SPECS, buf.readVarInt()));
        Set<ResourceLocation> decodedProjectiles = new LinkedHashSet<>();
        for (int i = 0; i < familyCount; i++) {
            decodedProjectiles.add(buf.readResourceLocation());
        }
        return new AbilityTuning(
                (flags & 1) != 0,
                decodedSpecs,
                decodedProjectiles,
                drCap,
                (flags & 2) != 0,
                salvagePct,
                salvageMin,
                asc,
                maxActive);
    }
}
