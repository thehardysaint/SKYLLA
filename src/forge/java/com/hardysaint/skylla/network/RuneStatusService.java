package com.hardysaint.skylla.network;

import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import com.hardysaint.skylla.rune.ability.RuneGaugeMath;
import com.hardysaint.skylla.rune.ability.RuneRewindTracker;
import com.hardysaint.skylla.rune.ability.RuneTempoTracker;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.LinkedHashMap;
import java.util.Map;

/** Server-side sender for lightweight, event-driven ability cooldown snapshots. */
public final class RuneStatusService {
    private RuneStatusService() {
    }

    public static void sync(final ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        long now = player.level().getGameTime();
        SkyllaNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new S2CSyncRuneStatusPacket(now, RuneCooldowns.activeCooldowns(player),
                        RuneCooldowns.activeTotals(player), snapshotGauges(player, now)));
    }

    /** Pure-ish server gauge snapshot: only non-empty, non-expired Tempo / Rewind states are included. */
    public static Map<ResourceLocation, Long> snapshotGauges(final ServerPlayer player, final long now) {
        Map<ResourceLocation, Long> out = new LinkedHashMap<>();
        RuneTempoTracker.TempoState tempo = RuneTempoTracker.activeState(player);
        if (tempo != null && tempo.expiresAtTick() > now) {
            long packed = RuneGaugeMath.tempo(tempo.stacks(), tempo.maxStacks(), tempo.expiresAtTick() - now);
            if (packed != 0L) {
                out.put(Skylla.id("tempo"), packed);
            }
        }
        RuneRewindTracker.PendingRefund rewind = RuneRewindTracker.pending(player);
        if (rewind != null && rewind.dueTick() > now && rewind.amount() > 0.0F) {
            long packed = RuneGaugeMath.rewind(rewind.amount(), rewind.dueTick() - now);
            if (packed != 0L) {
                out.put(rewind.familyId(), packed);
            }
        }
        return out.isEmpty() ? Map.of() : Map.copyOf(out);
    }
}
