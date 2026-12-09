package com.hardysaint.skylla.network;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.network.packet.C2SAscendRunePacket;
import com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket;
import com.hardysaint.skylla.network.packet.C2SOpenChestPacket;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CRuneProcPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.network.packet.S2CSyncProfilePacket;
import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * Versioned SKYLLA network channel. Clients send intent-only requests; every gameplay and economy
 * mutation is re-validated on the server thread.
 */
public final class SkyllaNetwork {
    /**
     * v9 (v0.3.1): 360-rune I–X catalog (VIII Ascendant / IX Sovereign / X Eternal), five-step Ascension
     * ladder (V→VI through IX→X), and the three extra Resonance bases carried by AscensionRules.
     *
     * <p>v8 (v0.3.0): 252-rune I–VII catalog, Resonance + loadout presets in profile sync, AscensionRules in
     * AbilityTuning, C2S Rune Ascension / Loadout Preset intents, and S2C rate-limited HUD proc pulses.</p>
     */
    public static final String PROTOCOL_VERSION = "9";

    public static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
            .named(Skylla.id("network"))
            .networkProtocolVersion(() -> PROTOCOL_VERSION)
            .clientAcceptedVersions(PROTOCOL_VERSION::equals)
            .serverAcceptedVersions(PROTOCOL_VERSION::equals)
            .simpleChannel();

    private static boolean registered;

    private SkyllaNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        int id = 0;

        CHANNEL.registerMessage(
                id++,
                S2CSyncProfilePacket.class,
                S2CSyncProfilePacket::encode,
                S2CSyncProfilePacket::decode,
                (packet, ctx) -> packet.handle(ctx));

        CHANNEL.registerMessage(
                id++,
                C2SSetRuneActivePacket.class,
                C2SSetRuneActivePacket::encode,
                C2SSetRuneActivePacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SPurchaseRunePacket.class,
                C2SPurchaseRunePacket::encode,
                C2SPurchaseRunePacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SSellItemsPacket.class,
                C2SSellItemsPacket::encode,
                C2SSellItemsPacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CSyncEconomyPacket.class,
                S2CSyncEconomyPacket::encode,
                S2CSyncEconomyPacket::decode,
                (packet, ctx) -> packet.handle(ctx));

        CHANNEL.registerMessage(
                id++,
                C2SOpenChestPacket.class,
                C2SOpenChestPacket::encode,
                C2SOpenChestPacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CChestOpenedPacket.class,
                S2CChestOpenedPacket::encode,
                S2CChestOpenedPacket::decode,
                (packet, ctx) -> packet.handle(ctx));

        CHANNEL.registerMessage(
                id++,
                S2CSyncRuneStatusPacket.class,
                S2CSyncRuneStatusPacket::encode,
                S2CSyncRuneStatusPacket::decode,
                (packet, ctx) -> packet.handle(ctx));

        CHANNEL.registerMessage(
                id++,
                C2SAscendRunePacket.class,
                C2SAscendRunePacket::encode,
                C2SAscendRunePacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                C2SLoadoutPresetPacket.class,
                C2SLoadoutPresetPacket::encode,
                C2SLoadoutPresetPacket::decode,
                (packet, ctx) -> packet.handle(ctx),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        CHANNEL.registerMessage(
                id++,
                S2CRuneProcPacket.class,
                S2CRuneProcPacket::encode,
                S2CRuneProcPacket::decode,
                (packet, ctx) -> packet.handle(ctx));
    }
}
