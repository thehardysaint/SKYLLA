package com.hardysaint.skylla.network;

import com.hardysaint.skylla.Skylla;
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
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * Versioned SKYLLA network channel. Clients send intent-only requests; every gameplay and economy
 * mutation is re-validated on the server thread.
 *
 * <p>The packets themselves live in the shared source set and implement {@link PacketContext.ServerBound}
 * / {@link PacketContext.ClientBound}; this class only supplies Forge's delivery mechanics. The side and
 * threading rules live in {@link PacketContext#dispatch}, not here, so all three loaders share them.</p>
 */
public final class SkyllaNetwork {
    /**
     * v9 (v0.3.1): 360-rune I–X catalog (VIII Ascendant / IX Sovereign / X Eternal), five-step Ascension
     * ladder (V→VI through IX→X), and the three extra Resonance bases carried by AscensionRules.
     *
     * <p>v8 (v0.3.0): 252-rune I–VII catalog, Resonance + loadout presets in profile sync, AscensionRules in
     * AbilityTuning, C2S Rune Ascension / Loadout Preset intents, and S2C rate-limited HUD proc pulses.</p>
     */
    /** Single source of truth: the shared {@link ProtocolVersion#CURRENT}. */
    public static final String PROTOCOL_VERSION = ProtocolVersion.CURRENT;

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(Skylla.id("network"))
            .networkProtocolVersion(() -> PROTOCOL_VERSION)
            .clientAcceptedVersions(PROTOCOL_VERSION::equals)
            .serverAcceptedVersions(PROTOCOL_VERSION::equals)
            .simpleChannel();

    private static boolean registered;

    private SkyllaNetwork() {
    }

    /**
     * Wraps a Forge {@link NetworkEvent.Context} in the loader-neutral {@link PacketContext}, then hands
     * delivery to {@link PacketContext#dispatch}.
     */
    private static void handle(final NetworkEvent.Context ctx, final Object packet) {
        PacketContext.dispatch(new ForgePacketContext(ctx), packet);
        // Forge requires this flag on every path, including dropped payloads.
        ctx.setPacketHandled(true);
    }

    /** Forge's view of a packet: has a sender, and can hop work onto the game thread. */
    private record ForgePacketContext(NetworkEvent.Context ctx) implements PacketContext {
        @Override
        public boolean isClientSide() {
            // A client-bound payload is only meaningful on a physical client. Using the sender's absence
            // (Forge leaves it null for client-bound traffic) avoids the DistExecutor detour entirely.
            return ctx.getSender() == null;
        }

        @Override
        public void enqueue(final Runnable work) {
            ctx.enqueueWork(work);
        }

        @Override
        public net.minecraft.server.level.ServerPlayer serverSender() {
            return ctx.getSender();
        }
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        // Install the shared->loader transport hook once; shared services send through PacketSender.
        PacketSender.install(new PacketSender.Sender() {
            @Override
            public void toPlayer(final net.minecraft.server.level.ServerPlayer player, final Object packet) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
            }

            @Override
            public void toAll(final net.minecraft.server.MinecraftServer server, final Object packet) {
                CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
            }
        });
        int id = 0;

        CHANNEL.registerMessage(
                id++,
                S2CSyncProfilePacket.class,
                S2CSyncProfilePacket::encode,
                S2CSyncProfilePacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet));

        CHANNEL.registerMessage(
                id++,
                C2SSetRuneActivePacket.class,
                C2SSetRuneActivePacket::encode,
                C2SSetRuneActivePacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SPurchaseRunePacket.class,
                C2SPurchaseRunePacket::encode,
                C2SPurchaseRunePacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SSellItemsPacket.class,
                C2SSellItemsPacket::encode,
                C2SSellItemsPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CSyncEconomyPacket.class,
                S2CSyncEconomyPacket::encode,
                S2CSyncEconomyPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet));

        CHANNEL.registerMessage(
                id++,
                C2SOpenChestPacket.class,
                C2SOpenChestPacket::encode,
                C2SOpenChestPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CChestOpenedPacket.class,
                S2CChestOpenedPacket::encode,
                S2CChestOpenedPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet));

        CHANNEL.registerMessage(
                id++,
                S2CSyncRuneStatusPacket.class,
                S2CSyncRuneStatusPacket::encode,
                S2CSyncRuneStatusPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet));

        CHANNEL.registerMessage(
                id++,
                C2SAscendRunePacket.class,
                C2SAscendRunePacket::encode,
                C2SAscendRunePacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SLoadoutPresetPacket.class,
                C2SLoadoutPresetPacket::encode,
                C2SLoadoutPresetPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CRuneProcPacket.class,
                S2CRuneProcPacket::encode,
                S2CRuneProcPacket::decode,
                (packet, ctx) -> handle(ctx.get(), packet));
    }
}
