package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.network.RuneStatusService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative, family-keyed cooldown tracker.
 *
 * <p>Cooldowns are keyed by <em>family</em> ID (e.g. {@code skylla:aegis}) rather than individual tier
 * IDs so owning multiple levels of a rune never grants extra cooldown charges by swapping tiers.</p>
 */
public final class RuneCooldowns {
    private record CooldownEntry(long readyAt, long durationTicks) {
    }

    private static final Map<UUID, Map<ResourceLocation, CooldownEntry>> COOLDOWNS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_HURT_TICK = new ConcurrentHashMap<>();

    private RuneCooldowns() {
    }

    public static long remaining(final ServerPlayer player, final ResourceLocation familyId) {
        Map<ResourceLocation, CooldownEntry> perPlayer = COOLDOWNS.get(player.getUUID());
        if (perPlayer == null) {
            return 0L;
        }
        synchronized (perPlayer) {
            CooldownEntry entry = perPlayer.get(familyId);
            if (entry == null) {
                return 0L;
            }
            long now = player.level().getGameTime();
            if (now >= entry.readyAt()) {
                perPlayer.remove(familyId);
                return 0L;
            }
            return entry.readyAt() - now;
        }
    }

    public static boolean isReady(final ServerPlayer player, final ResourceLocation familyId) {
        return remaining(player, familyId) <= 0L;
    }

    /**
     * Atomically consumes the cooldown if ready. Returns true (and syncs status to the owner) only when
     * the ability actually fired. Zero-length cooldowns always succeed without state or packets.
     */
    public static boolean tryStart(
            final ServerPlayer player, final ResourceLocation familyId, final long cooldownTicks) {
        if (cooldownTicks <= 0L) {
            return true;
        }
        if (remaining(player, familyId) > 0L) {
            return false;
        }
        long now = player.level().getGameTime();
        long readyAt = now > Long.MAX_VALUE - cooldownTicks ? Long.MAX_VALUE : now + cooldownTicks;
        Map<ResourceLocation, CooldownEntry> perPlayer =
                COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
        synchronized (perPlayer) {
            perPlayer.put(familyId, new CooldownEntry(readyAt, cooldownTicks));
        }
        RuneStatusService.sync(player);
        return true;
    }

    /** Snapshot of all active family cooldowns (remaining > 0 ticks) for status sync packets. */
    public static Map<ResourceLocation, Long> activeCooldowns(final ServerPlayer player) {
        return snapshot(player, false);
    }

    /** Exact full duration of each active family cooldown as started by the tier that triggered it. */
    public static Map<ResourceLocation, Long> activeTotals(final ServerPlayer player) {
        return snapshot(player, true);
    }

    private static Map<ResourceLocation, Long> snapshot(final ServerPlayer player, final boolean totals) {
        Map<ResourceLocation, CooldownEntry> perPlayer = COOLDOWNS.get(player.getUUID());
        if (perPlayer == null) {
            return Map.of();
        }
        long now = player.level().getGameTime();
        Map<ResourceLocation, Long> out = new LinkedHashMap<>();
        synchronized (perPlayer) {
            perPlayer.entrySet().removeIf(e -> now >= e.getValue().readyAt());
            perPlayer.forEach((familyId, entry) -> out.put(familyId,
                    totals ? entry.durationTicks() : Math.max(0L, entry.readyAt() - now)));
        }
        return out;
    }

    public static void markHurt(final ServerPlayer player) {
        LAST_HURT_TICK.put(player.getUUID(), player.level().getGameTime());
    }

    public static long ticksSinceHurt(final ServerPlayer player) {
        Long last = LAST_HURT_TICK.get(player.getUUID());
        if (last == null) {
            return Long.MAX_VALUE / 2L;
        }
        long now = player.level().getGameTime();
        return now >= last ? now - last : 0L;
    }

    public static void clearPlayer(final UUID playerId) {
        COOLDOWNS.remove(playerId);
        LAST_HURT_TICK.remove(playerId);
    }

    public static void clearAll() {
        COOLDOWNS.clear();
        LAST_HURT_TICK.clear();
    }
}
