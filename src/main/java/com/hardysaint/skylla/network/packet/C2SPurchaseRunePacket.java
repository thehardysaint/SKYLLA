package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.economy.EconomyService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;

/**
 * Client → server intent to buy a rune from the Rune Store.
 * Carries no price: the server resolves and validates the authoritative price atomically.
 */
public record C2SPurchaseRunePacket(ResourceLocation runeId) implements PacketContext.ServerBound{
    public C2SPurchaseRunePacket {
        Objects.requireNonNull(runeId, "runeId");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(runeId);
    }

    public static C2SPurchaseRunePacket decode(final FriendlyByteBuf buf) {
        return new C2SPurchaseRunePacket(buf.readResourceLocation());
    }

    @Override
    public void onServer(final ServerPlayer sender) {
        if (sender != null) {
            EconomyService.purchaseRune(sender, runeId);
        }
    }
}
