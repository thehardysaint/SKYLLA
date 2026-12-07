package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Event-driven server → client ability status snapshot (sent on login, respawn, dimension change,
 * cooldown proc, and config reload — never per tick). Clients count down locally from server game time.
 *
 * <p>Maps are keyed by rune <em>family</em> ID (e.g. {@code skylla:aegis}, {@code skylla:tempest}).</p>
 */
public record S2CSyncRuneStatusPacket(
        long serverGameTime,
        Map<ResourceLocation, Long> cooldowns,
        Map<ResourceLocation, Long> totalCooldowns) {
    private static final int MAX_ENTRIES = 128;
    private static final long MAX_TICKS = 1_440_000L;

    public S2CSyncRuneStatusPacket {
        cooldowns = sanitize(cooldowns);
        totalCooldowns = sanitize(totalCooldowns);
    }

    /** Convenience single-Aegis constructor retained for tests and external integrations. */
    public S2CSyncRuneStatusPacket(final long serverGameTime, final long aegisCooldownTicks) {
        this(serverGameTime,
                aegisCooldownTicks > 0L ? Map.of(Skylla.id("aegis"), aegisCooldownTicks) : Map.of(),
                aegisCooldownTicks > 0L ? Map.of(Skylla.id("aegis"), aegisCooldownTicks) : Map.of());
    }

    public long aegisCooldownTicks() {
        return cooldowns.getOrDefault(Skylla.id("aegis"), 0L);
    }

    private static Map<ResourceLocation, Long> sanitize(final Map<ResourceLocation, Long> input) {
        if (input == null || input.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, Long> out = new LinkedHashMap<>();
        input.entrySet().stream()
                .filter(e -> e.getKey() != null && e.getValue() != null && e.getValue() > 0L)
                .sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(ResourceLocation::toString)))
                .limit(MAX_ENTRIES)
                .forEach(e -> out.put(e.getKey(), Math.min(MAX_TICKS, e.getValue())));
        return Collections.unmodifiableMap(out);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeLong(serverGameTime);
        buf.writeVarInt(cooldowns.size());
        cooldowns.forEach((id, ticks) -> {
            buf.writeResourceLocation(id);
            buf.writeVarLong(ticks);
            buf.writeVarLong(Math.max(ticks, totalCooldowns.getOrDefault(id, ticks)));
        });
    }

    public static S2CSyncRuneStatusPacket decode(final FriendlyByteBuf buf) {
        long gameTime = buf.readLong();
        int count = Math.max(0, Math.min(MAX_ENTRIES, buf.readVarInt()));
        Map<ResourceLocation, Long> rem = new LinkedHashMap<>();
        Map<ResourceLocation, Long> tot = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            ResourceLocation id = buf.readResourceLocation();
            long ticks = Math.max(0L, Math.min(MAX_TICKS, buf.readVarLong()));
            long total = Math.max(ticks, Math.min(MAX_TICKS, buf.readVarLong()));
            if (ticks > 0L) {
                rem.put(id, ticks);
                tot.put(id, total);
            }
        }
        return new S2CSyncRuneStatusPacket(gameTime, rem, tot);
    }

    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context ctx = contextSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                Dist.CLIENT,
                () -> () -> ClientPacketHandlers.handleRuneStatusSync(this)));
        ctx.setPacketHandled(true);
    }
}
