package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.rune.ascension.AscensionService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * v0.3.0 intent-only Rune Ascension request (V→VI Relic or VI→VII Transcendent). Carries no prices;
 * {@link AscensionService} re-quotes and validates every prerequisite, balance, and config rule.
 */
public record C2SAscendRunePacket(ResourceLocation runeId) implements PacketContext.ServerBound{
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

    @Override
    public void onServer(final ServerPlayer sender) {
        if (sender != null && runeId != null) {
            UUID id = sender.getUUID();
            int now = sender.tickCount;
            if (!passRateLimit(LAST_TICK.get(id), now)) {
                return;
            }
            LAST_TICK.put(id, now);
            AscensionService.ascend(sender, runeId);
        }
    }
}
