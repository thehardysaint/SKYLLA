package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.economy.EconomyService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Client → server intent to sell items from the main inventory.
 * Carries no item count or price beyond a mode and a slot index; the server re-reads the live
 * inventory stack, validates slot bounds, re-quotes under server rules, and credits coins atomically.
 */
public record C2SSellItemsPacket(Mode mode, int slot) {
    public static final int MAIN_INVENTORY_SLOTS = 36;

    public enum Mode {
        SELL_ONE,
        SELL_STACK,
        SELL_ALL_VALUABLES
    }

    public C2SSellItemsPacket {
        Objects.requireNonNull(mode, "mode");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeEnum(mode);
        buf.writeVarInt(slot);
    }

    public static C2SSellItemsPacket decode(final FriendlyByteBuf buf) {
        // Slot range is intentionally validated by EconomyService on the server thread so malformed
        // wire values are safely rejected as INVALID_SLOT rather than crashing decode.
        return new C2SSellItemsPacket(buf.readEnum(Mode.class), buf.readVarInt());
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ServerPlayer sender = ctx.getSender();
        if (sender != null) {
            ctx.enqueueWork(() -> {
                switch (mode) {
                    case SELL_ONE -> EconomyService.sellSlot(sender, slot, false);
                    case SELL_STACK -> EconomyService.sellSlot(sender, slot, true);
                    case SELL_ALL_VALUABLES -> EconomyService.sellAllValuables(sender);
                }
            });
        }
        ctx.setPacketHandled(true);
    }
}
