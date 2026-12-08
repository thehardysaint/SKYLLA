package com.hardysaint.skylla.network;

import com.hardysaint.skylla.network.packet.S2CRuneProcPacket;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneMechanic;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * v0.3.0 rate-limited HUD proc-pulse sender. Independent of {@code showAbilityEffects} so muting world
 * particles never blinds the HUD; rapid-hit families emit at most one pulse packet per 10 server ticks.
 */
public final class RuneProcService {
    public static final long PROC_PULSE_WINDOW_TICKS = S2CRuneProcPacket.PULSE_WINDOW_TICKS;
    private static final long MIN_PACKET_INTERVAL_TICKS = 10L;
    private static final Map<UUID, long[]> LAST_SENT = new ConcurrentHashMap<>();

    private RuneProcService() {
    }

    /** Pure rate-limit decision (handles clock regressions safely). */
    public static boolean shouldEmit(final long lastSentTick, final long now, final long minInterval) {
        if (lastSentTick == Long.MIN_VALUE) {
            return true;
        }
        if (now < lastSentTick) {
            return true;
        }
        return now - lastSentTick >= Math.max(0L, minInterval);
    }

    public static void noteProc(final RuneFamily family, final int level, final ServerPlayer player) {
        if (family == null || player == null || player.connection == null
                || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        long now = serverLevel.getGameTime();
        int idx = family.mechanic().ordinal();
        long[] sent = LAST_SENT.computeIfAbsent(player.getUUID(), id -> {
            long[] arr = new long[RuneMechanic.values().length];
            Arrays.fill(arr, Long.MIN_VALUE);
            return arr;
        });
        if (!shouldEmit(sent[idx], now, MIN_PACKET_INTERVAL_TICKS)) {
            return;
        }
        sent[idx] = now;
        int rarityOrder = RuneLevelSpec.runeRarityForLevel(Math.max(1, level)).sortOrder();
        SkyllaNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new S2CRuneProcPacket(family.id(), rarityOrder, now));
    }

    public static void clearPlayer(@Nullable final UUID playerId) {
        if (playerId != null) {
            LAST_SENT.remove(playerId);
        }
    }

    public static void clearAll() {
        LAST_SENT.clear();
    }
}
