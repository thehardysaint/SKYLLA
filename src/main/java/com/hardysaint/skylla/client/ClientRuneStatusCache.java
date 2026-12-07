package com.hardysaint.skylla.client;

import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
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

    private ClientRuneStatusCache() {
    }

    public static void accept(
            final long serverGameTime,
            final Map<ResourceLocation, Long> cooldowns,
            final Map<ResourceLocation, Long> totals) {
        syncedServerGameTime = Math.max(0L, serverGameTime);
        syncedCooldowns = cooldowns == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(cooldowns));
        syncedTotals = totals == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(totals));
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

    public static void clear() {
        syncedServerGameTime = -1L;
        syncedCooldowns = Map.of();
        syncedTotals = Map.of();
    }
}
