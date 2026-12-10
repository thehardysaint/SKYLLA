package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.data.ProfileService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;

/**
 * Client → server intent to activate or deactivate an owned rune.
 * The server re-validates ownership, rune availability, activation config, and slot limits.
 */
public record C2SSetRuneActivePacket(ResourceLocation runeId, boolean active) implements PacketContext.ServerBound{
    public C2SSetRuneActivePacket {
        Objects.requireNonNull(runeId, "runeId");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(runeId);
        buf.writeBoolean(active);
    }

    public static C2SSetRuneActivePacket decode(final FriendlyByteBuf buf) {
        return new C2SSetRuneActivePacket(buf.readResourceLocation(), buf.readBoolean());
    }

    @Override
    public void onServer(final ServerPlayer sender) {
        if (sender != null) {
            ProfileService.setRuneActive(sender, runeId, active);
        }
    }
}
