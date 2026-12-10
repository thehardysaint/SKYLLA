package com.hardysaint.skylla;

import com.hardysaint.skylla.Skylla;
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
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Fabric delivery layer for SKYLLA's protocol.
 *
 * <p>The packets, their codecs, the side/threading rules and the rate limits all live in the shared
 * source set ({@code PacketContext}, {@code PacketSender}); this class only supplies Fabric's mechanics
 * — a channel per packet type and {@link ServerPlayNetworking} for the wire.</p>
 *
 * <p>One channel id per packet keeps the Fabric wire format explicit and debuggable. It also means the
 * payload is written by the shared {@code encode(FriendlyByteBuf)} and read by the shared
 * {@code decode(FriendlyByteBuf)}, so the two loaders cannot disagree about the format.</p>
 */
public final class SkyllaFabricNetwork {
    private static final String PROTOCOL_VERSION = "9";

    /** Server-bound intents, in registration order (matching the Forge channel ids). */
    private static final Map<ResourceLocation, ClientCodec<?>> SERVERBOUND = new java.util.LinkedHashMap<>();
    private static final Map<ResourceLocation, ServerCodec<?>> CLIENTBOUND = new HashMap<>();

    private static boolean registered;

    private SkyllaFabricNetwork() {
    }

    private record ClientCodec<T>(Class<T> type, Function<FriendlyByteBuf, T> decode,
                                  java.util.function.BiConsumer<T, FriendlyByteBuf> encode) {
    }

    private record ServerCodec<T>(Class<T> type, Function<FriendlyByteBuf, T> decode,
                                  java.util.function.BiConsumer<T, FriendlyByteBuf> encode) {
    }

    private static ResourceLocation channel(final String name) {
        return Skylla.id("c2s/" + name);
    }

    private static ResourceLocation s2c(final String name) {
        return Skylla.id("s2c/" + name);
    }

    private static void registerServerBound(final String name, final Class<?> type,
                                            final Function<FriendlyByteBuf, ?> decode,
                                            final java.util.function.BiConsumer<Object, FriendlyByteBuf> encode) {
        SERVERBOUND.put(channel(name), new ClientCodec<>(type, decode::apply,
                (packet, buf) -> encode.accept(packet, buf)));
    }

    private static void registerClientBound(final String name, final Class<?> type,
                                            final Function<FriendlyByteBuf, ?> decode,
                                            final java.util.function.BiConsumer<Object, FriendlyByteBuf> encode) {
        CLIENTBOUND.put(s2c(name), new ServerCodec<>(type, decode::apply,
                (packet, buf) -> encode.accept(packet, buf)));
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;

        registerServerBound("set_rune_active", C2SSetRuneActivePacket.class,
                C2SSetRuneActivePacket::decode, C2SSetRuneActivePacket::encode);
        registerServerBound("purchase_rune", C2SPurchaseRunePacket.class,
                C2SPurchaseRunePacket::decode, C2SPurchaseRunePacket::encode);
        registerServerBound("sell_items", C2SSellItemsPacket.class,
                C2SSellItemsPacket::decode, C2SSellItemsPacket::encode);
        registerServerBound("open_chest", C2SOpenChestPacket.class,
                C2SOpenChestPacket::decode, C2SOpenChestPacket::encode);
        registerServerBound("ascend_rune", C2SAscendRunePacket.class,
                C2SAscendRunePacket::decode, C2SAscendRunePacket::encode);
        registerServerBound("loadout_preset", C2SLoadoutPresetPacket.class,
                C2SLoadoutPresetPacket::decode, C2SLoadoutPresetPacket::encode);

        registerClientBound("sync_profile", S2CSyncProfilePacket.class,
                S2CSyncProfilePacket::decode, S2CSyncProfilePacket::encode);
        registerClientBound("sync_economy", S2CSyncEconomyPacket.class,
                S2CSyncEconomyPacket::decode, S2CSyncEconomyPacket::encode);
        registerClientBound("chest_opened", S2CChestOpenedPacket.class,
                S2CChestOpenedPacket::decode, S2CChestOpenedPacket::encode);
        registerClientBound("sync_rune_status", S2CSyncRuneStatusPacket.class,
                S2CSyncRuneStatusPacket::decode, S2CSyncRuneStatusPacket::encode);
        registerClientBound("rune_proc", S2CRuneProcPacket.class,
                S2CRuneProcPacket::decode, S2CRuneProcPacket::encode);

        // Every server-bound channel resolves the sending player, then defers to PacketContext.dispatch
        // so the "server thread, sender resolved" rule is identical to the Forge implementation.
        SERVERBOUND.forEach((id, codec) ->
                ServerPlayNetworking.registerGlobalReceiver(id, (server, player, handler, buf, sender) -> {
                    Object packet = codec.decode().apply(buf);
                    server.execute(() -> PacketContext.dispatch(new FabricServerContext(player), packet));
                }));

        // Outbound transport for shared services (RuneProcService / RuneStatusService).
        PacketSender.install(new PacketSender.Sender() {
            @Override
            public void toPlayer(final ServerPlayer player, final Object packet) {
                ResourceLocation id = channelForClientBound(packet);
                if (id != null) {
                    sendToPlayer(player, id, packet);
                }
            }

            @Override
            public void toAll(final net.minecraft.server.MinecraftServer server, final Object packet) {
                ResourceLocation id = channelForClientBound(packet);
                if (id != null) {
                    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        sendToPlayer(player, id, packet);
                    }
                }
            }
        });

        Skylla.LOGGER.debug("SKYLLA Fabric network registered ({} inbound, {} outbound, protocol {})",
                SERVERBOUND.size(), CLIENTBOUND.size(), PROTOCOL_VERSION);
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

    /** Client-bound side, used by the client initialiser via {@link #registerClientBoundReceivers()}. */
    record FabricClientContext() implements PacketContext {
        @Override
        public boolean isClientSide() {
            return true;
        }

        @Override
        public void enqueue(final Runnable work) {
            net.minecraft.client.Minecraft.getInstance().execute(work);
        }
    }

    private static ResourceLocation channelForClientBound(final Object packet) {
        for (Map.Entry<ResourceLocation, ServerCodec<?>> entry : CLIENTBOUND.entrySet()) {
            if (entry.getValue().type().isInstance(packet)) {
                return entry.getKey();
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> void sendToPlayer(final ServerPlayer player, final ResourceLocation id, final Object packet) {
        ServerCodec<T> codec = (ServerCodec<T>) CLIENTBOUND.get(id);
        FriendlyByteBuf buf = PacketByteBufs.create();
        codec.encode().accept((T) packet, buf);
        ServerPlayNetworking.send(player, id, buf);
    }

    /** Client-bound codec lookup, used by the client-side receiver registration. */
    static Map<ResourceLocation, ServerCodec<?>> clientBoundChannels() {
        return CLIENTBOUND;
    }

    /** True when running in a client environment (Fabric's own check, kept here to isolate the import). */
    static boolean isPhysicalClient() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvTypeHolder.CLIENT;
    }

    private static final class EnvTypeHolder {
        private static final net.fabricmc.api.EnvType CLIENT = net.fabricmc.api.EnvType.CLIENT;
    }
}
