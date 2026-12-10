package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.chest.ChestService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;

/**
 * Client → server intent to open one Rune Chest tier. The server validates price, enabled state,
 * rate limit, and resolves the weighted outcome on the server thread.
 */
public record C2SOpenChestPacket(ResourceLocation tierId) implements PacketContext.ServerBound{
    public C2SOpenChestPacket {
        Objects.requireNonNull(tierId, "tierId");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(tierId);
    }

    public static C2SOpenChestPacket decode(final FriendlyByteBuf buf) {
        return new C2SOpenChestPacket(buf.readResourceLocation());
    }

    @Override
    public void onServer(final ServerPlayer sender) {
        if (sender != null) {
            ChestService.openChest(sender, tierId);
        }
    }
}
