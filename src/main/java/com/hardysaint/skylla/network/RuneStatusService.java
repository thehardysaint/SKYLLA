package com.hardysaint.skylla.network;

import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

import java.util.Map;

/** Server-side sender for lightweight, event-driven ability cooldown snapshots. */
public final class RuneStatusService {
    private RuneStatusService() {
    }

    public static void sync(final ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        Map<ResourceLocation, Long> remaining = RuneCooldowns.activeCooldowns(player);
        Map<ResourceLocation, Long> totals = RuneCooldowns.activeTotals(player);
        SkyllaNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new S2CSyncRuneStatusPacket(player.level().getGameTime(), remaining, totals));
    }
}
