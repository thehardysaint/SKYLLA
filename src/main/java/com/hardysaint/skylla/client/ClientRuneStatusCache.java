package com.hardysaint.skylla.client;

/**
 * Client-thread ability status cache. Contains no client-only Minecraft imports so its countdown math
 * is directly verifiable on a headless dedicated server in GameTests.
 */
public final class ClientRuneStatusCache {
    private static long syncedServerGameTime = -1L;
    private static long syncedAegisCooldownTicks;

    private ClientRuneStatusCache() {
    }

    public static void accept(final long serverGameTime, final long aegisCooldownTicks) {
        syncedServerGameTime = Math.max(0L, serverGameTime);
        syncedAegisCooldownTicks = Math.max(0L, aegisCooldownTicks);
    }

    public static boolean isSynced() {
        return syncedServerGameTime >= 0L;
    }

    public static long remainingAegisCooldownTicks(final long currentGameTime) {
        return computeRemainingTicks(syncedServerGameTime, syncedAegisCooldownTicks, currentGameTime);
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
        syncedAegisCooldownTicks = 0L;
    }
}
