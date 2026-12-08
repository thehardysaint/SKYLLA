package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.chest.ChestOutcome;
import com.hardysaint.skylla.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Server → client reveal of an authoritative Rune Chest outcome so the Chests view can display a
 * reveal banner without trusting any client-side roll.
 */
public record S2CChestOpenedPacket(
        ResourceLocation tierId,
        boolean runeUnlocked,
        @Nullable ResourceLocation runeId,
        long cashbackCoins,
        int cashbackPercent,
        boolean duplicateRefund,
        long resonanceGranted
) {
    public S2CChestOpenedPacket(
            final ResourceLocation tierId,
            final boolean runeUnlocked,
            @Nullable final ResourceLocation runeId,
            final long cashbackCoins,
            final int cashbackPercent,
            final boolean duplicateRefund) {
        this(tierId, runeUnlocked, runeId, cashbackCoins, cashbackPercent, duplicateRefund, 0L);
    }

    public static S2CChestOpenedPacket fromOutcome(final ResourceLocation tierId, final ChestOutcome outcome) {
        return fromOutcome(tierId, outcome, 0L);
    }

    public static S2CChestOpenedPacket fromOutcome(
            final ResourceLocation tierId, final ChestOutcome outcome, final long resonanceGranted) {
        return new S2CChestOpenedPacket(
                tierId,
                outcome.runeUnlocked(),
                outcome.runeId(),
                outcome.cashbackCoins(),
                outcome.cashbackPercent(),
                outcome.duplicateRefund(),
                Math.max(0L, resonanceGranted));
    }

    public S2CChestOpenedPacket {
        Objects.requireNonNull(tierId, "tierId");
        if (runeUnlocked) {
            Objects.requireNonNull(runeId, "runeId required for runeUnlocked outcome");
        }
        if (cashbackCoins < 0L) {
            cashbackCoins = 0L;
        }
        cashbackPercent = Math.max(-1, Math.min(100, cashbackPercent));
        resonanceGranted = Math.max(0L, resonanceGranted);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(tierId);
        buf.writeBoolean(runeUnlocked);
        buf.writeBoolean(runeId != null);
        if (runeId != null) {
            buf.writeResourceLocation(runeId);
        }
        buf.writeLong(cashbackCoins);
        buf.writeVarInt(cashbackPercent);
        buf.writeBoolean(duplicateRefund);
        buf.writeVarLong(resonanceGranted);
    }

    public static S2CChestOpenedPacket decode(final FriendlyByteBuf buf) {
        ResourceLocation tierId = buf.readResourceLocation();
        boolean runeUnlocked = buf.readBoolean();
        ResourceLocation runeId = buf.readBoolean() ? buf.readResourceLocation() : null;
        long cashbackCoins = Math.max(0L, buf.readLong());
        int cashbackPercent = buf.readVarInt();
        boolean duplicateRefund = buf.readBoolean();
        long resonanceGranted = Math.max(0L, buf.readVarLong());
        if (runeUnlocked && runeId == null) {
            // Malformed packet guard: degrade to a harmless 0% reveal rather than throwing in compact ctor.
            return new S2CChestOpenedPacket(tierId, false, null, 0L, 0, false, 0L);
        }
        return new S2CChestOpenedPacket(tierId, runeUnlocked, runeId, cashbackCoins, cashbackPercent,
                duplicateRefund, resonanceGranted);
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleChestOpened(this)));
        ctx.setPacketHandled(true);
    }
}
