package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.economy.EconomyService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Client → server intent to buy a rune from the Rune Store.
 * Carries no price: the server resolves and validates the authoritative price atomically.
 */
public record C2SPurchaseRunePacket(ResourceLocation runeId) {
    public C2SPurchaseRunePacket {
        Objects.requireNonNull(runeId, "runeId");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(runeId);
    }

    public static C2SPurchaseRunePacket decode(final FriendlyByteBuf buf) {
        return new C2SPurchaseRunePacket(buf.readResourceLocation());
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ServerPlayer sender = ctx.getSender();
        if (sender != null) {
            ctx.enqueueWork(() -> EconomyService.purchaseRune(sender, runeId));
        }
        ctx.setPacketHandled(true);
    }
}
