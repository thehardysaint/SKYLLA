package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.chest.ChestService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Client → server intent to open one Rune Chest tier. The server validates price, enabled state,
 * rate limit, and resolves the weighted outcome on the server thread.
 */
public record C2SOpenChestPacket(ResourceLocation tierId) {
    public C2SOpenChestPacket {
        Objects.requireNonNull(tierId, "tierId");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(tierId);
    }

    public static C2SOpenChestPacket decode(final FriendlyByteBuf buf) {
        return new C2SOpenChestPacket(buf.readResourceLocation());
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ServerPlayer sender = ctx.getSender();
        if (sender != null) {
            ctx.enqueueWork(() -> ChestService.openChest(sender, tierId));
        }
        ctx.setPacketHandled(true);
    }
}
