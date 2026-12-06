package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.data.ProfileService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;

import java.util.Objects;

/**
 * Client → server intent to activate or deactivate an owned rune.
 * The server re-validates ownership, rune availability, activation config, and slot limits.
 */
public record C2SSetRuneActivePacket(ResourceLocation runeId, boolean active) {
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

    /** Invoked on the server main thread via {@code consumerMainThread}. */
    public void handle(final CustomPayloadEvent.Context ctx) {
        ServerPlayer sender = ctx.getSender();
        if (sender != null) {
            ProfileService.setRuneActive(sender, runeId, active);
        }
    }
}
