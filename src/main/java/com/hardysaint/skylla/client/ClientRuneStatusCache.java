package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client-thread ability status cache. Contains no client-only Minecraft imports so its countdown math
 * is directly verifiable on a headless dedicated server in GameTests.
 */
public final class ClientRuneStatusCache {
    private static long syncedServerGameTime = -1L;
    private static Map<ResourceLocation, Long> syncedCooldowns = Map.of();
    private static Map<ResourceLocation, Long> syncedTotals = Map.of();
    private static Map<ResourceLocation, Long> syncedGauges = Map.of();
    private record ProcPulse(long serverGameTime, int raritySortOrder) {
    }
    private static final Map<ResourceLocation, ProcPulse> RECENT_PROCS = new LinkedHashMap<>();
    private static final int MAX_RECENT_PROCS = 64;
    /** Monotonically increasing on every accept/clear so same-tick consumers never reuse stale memo entries. */
    private static long revision = 0L;

    private ClientRuneStatusCache() {
    }

    public static void accept(
            final long serverGameTime,
            final Map<ResourceLocation, Long> cooldowns,
            final Map<ResourceLocation, Long> totals) {
        accept(serverGameTime, cooldowns, totals, Map.of());
    }

    public static void accept(
            final long serverGameTime,
            final Map<ResourceLocation, Long> cooldowns,
            final Map<ResourceLocation, Long> totals,
            final Map<ResourceLocation, Long> gauges) {
        syncedServerGameTime = serverGameTime;
        syncedCooldowns = cooldowns == null || cooldowns.isEmpty() ? Map.of() : Map.copyOf(cooldowns);
        syncedTotals = totals == null || totals.isEmpty() ? Map.of() : Map.copyOf(totals);
        syncedGauges = gauges == null || gauges.isEmpty() ? Map.of() : Map.copyOf(gauges);
        revision++;
    }

    /** Raw packed gauge for {@code familyId} (0 when absent or its window has fully elapsed). */
    public static long gaugePacked(final ResourceLocation familyId, final long nowGameTime) {
        if (familyId == null || syncedGauges.isEmpty()) {
            return 0L;
        }
        long packed = syncedGauges.getOrDefault(familyId, 0L);
        if (com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(packed) <= 0) {
            return 0L;
        }
        long elapsed = syncedServerGameTime >= 0L && nowGameTime >= syncedServerGameTime
                ? nowGameTime - syncedServerGameTime : 0L;
        int remWindow = com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed);
        return remWindow > 0 && elapsed >= remWindow ? 0L : packed;
    }

    public static int gaugeValue(final ResourceLocation familyId, final long nowGameTime) {
        return com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(gaugePacked(familyId, nowGameTime));
    }

    public static int gaugeMaxValue(final ResourceLocation familyId, final long nowGameTime) {
        return com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(gaugePacked(familyId, nowGameTime));
    }

    /** Integer-tick remaining gauge window (HUD adds smooth sub-tick interpolation separately). */
    public static long gaugeWindowRemaining(final ResourceLocation familyId, final long nowGameTime) {
        long packed = gaugePacked(familyId, nowGameTime);
        if (packed == 0L) {
            return 0L;
        }
        long elapsed = syncedServerGameTime >= 0L && nowGameTime >= syncedServerGameTime
                ? nowGameTime - syncedServerGameTime : 0L;
        return com.hardysaint.skylla.rune.ability.RuneGaugeMath.remainingWindow(packed, elapsed);
    }

    /** Smooth sub-tick remaining gauge window for HUD bars. */
    public static double gaugeWindowPartial(final ResourceLocation familyId, final double currentGameTime) {
        long packed = syncedGauges.getOrDefault(familyId, 0L);
        if (packed == 0L || syncedServerGameTime < 0L) {
            return 0.0D;
        }
        double elapsed = Math.max(0.0D, currentGameTime - (double) syncedServerGameTime);
        int initial = com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed);
        if (initial <= 0 || elapsed >= initial) {
            return 0.0D;
        }
        return initial - elapsed;
    }

    public static long revision() {
        return revision;
    }

    /** v0.3.0: records an authoritative server proc pulse; older pulses for the same family never regress. */
    public static void acceptProc(
            final ResourceLocation familyId, final int raritySortOrder, final long serverGameTime) {
        if (familyId == null || serverGameTime < 0L) {
            return;
        }
        ProcPulse prior = RECENT_PROCS.get(familyId);
        if (prior != null && prior.serverGameTime() >= serverGameTime && prior.raritySortOrder() >= raritySortOrder) {
            return;
        }
        RECENT_PROCS.put(familyId, new ProcPulse(serverGameTime, Math.max(0, Math.min(7, raritySortOrder))));
        while (RECENT_PROCS.size() > MAX_RECENT_PROCS) {
            ResourceLocation oldestKey = null;
            long oldestTick = Long.MAX_VALUE;
            for (Map.Entry<ResourceLocation, ProcPulse> e : RECENT_PROCS.entrySet()) {
                if (e.getValue().serverGameTime() < oldestTick) {
                    oldestTick = e.getValue().serverGameTime();
                    oldestKey = e.getKey();
                }
            }
            if (oldestKey == null) {
                break;
            }
            RECENT_PROCS.remove(oldestKey);
        }
        revision++;
    }

    /** Server game time of the most recent proc pulse for {@code familyId}, or -1 when none. */
    public static long recentProcTick(final ResourceLocation familyId) {
        ProcPulse pulse = familyId == null ? null : RECENT_PROCS.get(familyId);
        return pulse == null ? -1L : pulse.serverGameTime();
    }

    public static int recentProcRarityOrder(final ResourceLocation familyId) {
        ProcPulse pulse = familyId == null ? null : RECENT_PROCS.get(familyId);
        return pulse == null ? -1 : pulse.raritySortOrder();
    }

    /** Single-Aegis convenience overload retained for compatibility. */
    public static void accept(final long serverGameTime, final long aegisCooldownTicks) {
        Map<ResourceLocation, Long> map = aegisCooldownTicks > 0L
                ? Map.of(Skylla.id("aegis"), aegisCooldownTicks) : Map.of();
        accept(serverGameTime, map, map);
    }

    public static boolean isSynced() {
        return syncedServerGameTime >= 0L;
    }

    public static long remainingCooldownTicks(final ResourceLocation familyId, final long currentGameTime) {
        return computeRemainingTicks(
                syncedServerGameTime, syncedCooldowns.getOrDefault(familyId, 0L), currentGameTime);
    }

    public static long totalCooldownTicks(final ResourceLocation familyId) {
        return syncedTotals.getOrDefault(familyId, 0L);
    }

    public static long remainingAegisCooldownTicks(final long currentGameTime) {
        return remainingCooldownTicks(Skylla.id("aegis"), currentGameTime);
    }

    /** Pure countdown from the last server sync; clock regressions (dimension/world change) clamp safely. */
    public static long computeRemainingTicks(
            final long syncedGameTime,
            final long syncedCooldownTicks,
            final long currentGameTime) {
        if (syncedGameTime < 0L || syncedCooldownTicks <= 0L || currentGameTime <= syncedGameTime) {
            return Math.max(0L, syncedGameTime < 0L ? 0L : syncedCooldownTicks);
        }
        long elapsed = currentGameTime - syncedGameTime;
        return elapsed >= syncedCooldownTicks ? 0L : syncedCooldownTicks - elapsed;
    }

    /**
     * Smooth sub-tick countdown from the last server sync. {@code currentGameTime} may include the
     * render partial tick (e.g. {@code level.getGameTime() + partialTick}) when the game is unpaused.
     * While any positive fraction remains, the result stays strictly above 0 until fully elapsed.
     */
    public static double computeRemainingPartial(
            final long syncedGameTime,
            final long syncedCooldownTicks,
            final double currentGameTime) {
        if (syncedGameTime < 0L || syncedCooldownTicks <= 0L || Double.isNaN(currentGameTime)) {
            return Math.max(0L, syncedGameTime < 0L ? 0L : syncedCooldownTicks);
        }
        if (currentGameTime <= syncedGameTime) {
            return syncedCooldownTicks;
        }
        double elapsed = currentGameTime - syncedGameTime;
        if (elapsed >= syncedCooldownTicks) {
            return 0.0D;
        }
        return Math.max(1.0E-4D, syncedCooldownTicks - elapsed);
    }

    public static double remainingCooldownPartial(
            final ResourceLocation familyId, final double currentGameTime) {
        return computeRemainingPartial(
                syncedServerGameTime, syncedCooldowns.getOrDefault(familyId, 0L), currentGameTime);
    }

    public static void clear() {
        syncedServerGameTime = -1L;
        syncedCooldowns = Map.of();
        syncedTotals = Map.of();
        syncedGauges = Map.of();
        RECENT_PROCS.clear();
        revision++;
    }
}
