package com.hardysaint.skylla;

import com.hardysaint.skylla.network.ProtocolVersion;

import com.hardysaint.skylla.network.PacketSender;
import com.hardysaint.skylla.network.packet.C2SAscendRunePacket;
import com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket;
import com.hardysaint.skylla.network.packet.C2SOpenChestPacket;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.network.packet.PacketContext;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CRuneProcPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Fabric delivery layer for SKYLLA's protocol.
 *
 * <p>The packets, their codecs and the side/threading rules live in the shared source set
 * ({@link PacketContext}, {@link PacketSender}); this class only supplies Fabric's mechanics — one channel
 * id per packet type and {@link ServerPlayNetworking} for the wire. Because the payload is written by the
 * shared {@code encode(FriendlyByteBuf)} and read by the shared {@code decode(FriendlyByteBuf)}, the two
 * loaders cannot disagree about the format.</p>
 *
 * <p>Deliberately concrete: each packet gets its own one-line registration rather than a generic adapter,
 * so the codec types are checked by the compiler instead of by inference.</p>
 */
public final class SkyllaFabricNetwork {
    /** Single source of truth: the shared {@link ProtocolVersion#CURRENT}. */
    public static final String PROTOCOL_VERSION = ProtocolVersion.CURRENT;

    /** Inbound channels (client → server intents), in registration order. */
    private static final Map<ResourceLocation, Clientbound> INBOUND = new LinkedHashMap<>();

    /** Outbound channels (server → client pushes), indexed by packet type for lookup when sending. */
    private static final Map<Class<?>, Outbound> OUTBOUND = new LinkedHashMap<>();

    /** One decoder plus the channel it arrives on. */
    public record Inbound(ResourceLocation channel, Function<FriendlyByteBuf, Object> decode) {
    }

    /** One encoder plus the channel it is sent on, and the matching decoder for the client side. */
    public record Outbound(ResourceLocation channel, BiConsumer<Object, FriendlyByteBuf> encode,
                           Function<FriendlyByteBuf, Object> decode) {
    }

    private record Clientbound(Function<FriendlyByteBuf, Object> decode) {
    }

    private static boolean registered;

    private SkyllaFabricNetwork() {
    }

    private static ResourceLocation c2s(final String name) {
        return Skylla.id("c2s/" + name);
    }

    private static ResourceLocation s2c(final String name) {
        return Skylla.id("s2c/" + name);
    }

    private static <T> void inbound(final String name, final Function<FriendlyByteBuf, T> decode) {
        INBOUND.put(c2s(name), new Clientbound(buf -> decode.apply(buf)));
    }

    private static <T> void outbound(final String name, final Class<T> type,
                                     final BiConsumer<T, FriendlyByteBuf> encode,
                                     final Function<FriendlyByteBuf, T> decode) {
        OUTBOUND.put(type, new Outbound(s2c(name),
                (packet, buf) -> encode.accept(type.cast(packet), buf),
                buf -> decode.apply(buf)));
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        inbound("set_rune_active", C2SSetRuneActivePacket::decode);
        inbound("purchase_rune", C2SPurchaseRunePacket::decode);
        inbound("sell_items", C2SSellItemsPacket::decode);
        inbound("open_chest", C2SOpenChestPacket::decode);
        inbound("ascend_rune", C2SAscendRunePacket::decode);
        inbound("loadout_preset", C2SLoadoutPresetPacket::decode);

        outbound("sync_profile", S2CSyncProfilePacket.class, S2CSyncProfilePacket::encode, S2CSyncProfilePacket::decode);
        outbound("sync_economy", S2CSyncEconomyPacket.class, S2CSyncEconomyPacket::encode, S2CSyncEconomyPacket::decode);
        outbound("chest_opened", S2CChestOpenedPacket.class, S2CChestOpenedPacket::encode, S2CChestOpenedPacket::decode);
        outbound("sync_rune_status", S2CSyncRuneStatusPacket.class, S2CSyncRuneStatusPacket::encode, S2CSyncRuneStatusPacket::decode);
        outbound("rune_proc", S2CRuneProcPacket.class, S2CRuneProcPacket::encode, S2CRuneProcPacket::decode);

        // Every server-bound channel resolves the sending player, then defers to PacketContext.dispatch so
        // the "server thread, sender resolved" rule is identical to the Forge implementation.
        INBOUND.forEach((channel, codec) ->
                ServerPlayNetworking.registerGlobalReceiver(channel, (server, player, handler, buf, sender) -> {
                    Object packet = codec.decode().apply(buf);
                    server.execute(() -> PacketContext.dispatch(new FabricServerContext(player), packet));
                }));

        PacketSender.install(new PacketSender.Sender() {
            @Override
            public void toPlayer(final ServerPlayer player, final Object packet) {
                sendToPlayer(player, packet);
            }

            @Override
            public void toAll(final net.minecraft.server.MinecraftServer server, final Object packet) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    sendToPlayer(player, packet);
                }
            }
        });

        Skylla.LOGGER.debug("SKYLLA Fabric network registered ({} inbound, {} outbound, protocol {})",
                INBOUND.size(), OUTBOUND.size(), PROTOCOL_VERSION);
    }

    private static void sendToPlayer(final ServerPlayer player, final Object packet) {
        Outbound outbound = OUTBOUND.get(packet.getClass());
        if (outbound == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        outbound.encode().accept(packet, buf);
        ServerPlayNetworking.send(player, outbound.channel(), buf);
    }

    /**
     * Publishes the client-bound receivers. Called from the client initialiser, because
     * {@link ClientPlayNetworking} must not be touched on a dedicated server.
     */
    public static void registerClientReceivers(final java.util.function.BiConsumer<ResourceLocation, FriendlyByteBuf> sink) {
        OUTBOUND.values().forEach(outbound -> ClientPlayNetworking.registerGlobalReceiver(
                outbound.channel(), (client, handler, buf, sender) ->
                        sink.accept(outbound.channel(), buf)));
    }

    /** Turns a received client-bound payload back into a packet, or null for an unknown channel. */
    public static Object decodeClientBound(final ResourceLocation channel, final FriendlyByteBuf buf) {
        for (Outbound outbound : OUTBOUND.values()) {
            if (outbound.channel().equals(channel)) {
                return outbound.decode().apply(buf);
            }
        }
        return null;
    }

    /** The channel a client intent is sent on, or null when the packet is not a client intent. */
    public static ResourceLocation channelFor(final Class<?> type) {
        Outbound outbound = OUTBOUND.get(type);
        return outbound != null ? outbound.channel() : null;
    }

    /** Writes {@code packet} into {@code buf} using its shared codec. */
    public static void encode(final Object packet, final FriendlyByteBuf buf) {
        Outbound outbound = OUTBOUND.get(packet.getClass());
        if (outbound != null) {
            outbound.encode().accept(packet, buf);
        }
    }

    /** Inbound Fabric context: always on the server, with the sender already known. */
    private record FabricServerContext(ServerPlayer player) implements PacketContext {
        @Override
        public boolean isClientSide() {
            return false;
        }

        @Override
        public void enqueue(final Runnable work) {
            // dispatch() is already invoked from the server thread by the receiver above.
            work.run();
        }

        @Override
        public ServerPlayer serverSender() {
            return player;
        }
    }
}
