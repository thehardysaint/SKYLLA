package com.hardysaint.skylla.network;

import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import com.hardysaint.skylla.rune.ability.AegisAbility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/** Server-side sender for lightweight ability status snapshots. */
public final class RuneStatusService {
    private RuneStatusService() {
    }

    public static void sync(final ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        long remaining = AegisAbility.remainingCooldownTicks(player);
        SkyllaNetwork.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> player),
                new S2CSyncRuneStatusPacket(player.level().getGameTime(), remaining));
    }
}
