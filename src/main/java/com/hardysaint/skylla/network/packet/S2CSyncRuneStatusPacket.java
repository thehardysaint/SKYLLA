package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Event-driven server → client ability status snapshot (sent on login, respawn, dimension change,
 * Aegis proc, and config reload — never per tick). Clients count down locally from server game time.
 */
public record S2CSyncRuneStatusPacket(long serverGameTime, long aegisCooldownTicks) {
    public void encode(final FriendlyByteBuf buf) {
        buf.writeLong(serverGameTime);
        buf.writeVarLong(Math.max(0L, aegisCooldownTicks));
    }

    public static S2CSyncRuneStatusPacket decode(final FriendlyByteBuf buf) {
        return new S2CSyncRuneStatusPacket(buf.readLong(), Math.max(0L, buf.readVarLong()));
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleRuneStatusSync(this)));
        ctx.setPacketHandled(true);
    }
}
