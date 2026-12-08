package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.rune.ascension.AscensionService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * v0.3.0 intent-only Rune Ascension request (V→VI Relic or VI→VII Transcendent). Carries no prices;
 * {@link AscensionService} re-quotes and validates every prerequisite, balance, and config rule.
 */
public record C2SAscendRunePacket(ResourceLocation runeId) {
    private static final int MIN_INTERVAL_TICKS = 4;
    private static final Map<UUID, Integer> LAST_TICK = new ConcurrentHashMap<>();

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(runeId);
    }

    public static C2SAscendRunePacket decode(final FriendlyByteBuf buf) {
        return new C2SAscendRunePacket(buf.readResourceLocation());
    }

    /** Pure anti-spam gate (4 client-intent ticks between ascension requests). */
    public static boolean passRateLimit(@javax.annotation.Nullable final Integer lastTick, final int nowTick) {
        return lastTick == null || nowTick < lastTick || nowTick - lastTick >= MIN_INTERVAL_TICKS;
    }

    public static void clearPlayer(@javax.annotation.Nullable final UUID playerId) {
        if (playerId != null) {
            LAST_TICK.remove(playerId);
        }
    }

    public static void clearAll() {
        LAST_TICK.clear();
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ServerPlayer sender = ctx.getSender();
        if (sender != null && runeId != null) {
            ctx.enqueueWork(() -> {
                UUID id = sender.getUUID();
                int now = sender.tickCount;
                if (!passRateLimit(LAST_TICK.get(id), now)) {
                    return;
                }
                LAST_TICK.put(id, now);
                AscensionService.ascend(sender, runeId);
            });
        }
        ctx.setPacketHandled(true);
    }
}
