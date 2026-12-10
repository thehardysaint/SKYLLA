package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.client.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;


/**
 * v0.3.0 lightweight server → client proc pulse for the overhauled HUD. Sent at most once per family
 * every 10 ticks, regardless of particle/actionbar settings, so no-cooldown runes (Lifesteal, Execution,
 * Cinderwake, Tempo, …) get authoritative proc flashes instead of client-side guesses.
 */
public record S2CRuneProcPacket(ResourceLocation familyId, int raritySortOrder, long serverGameTime) implements PacketContext.ClientBound{
    /** Client HUD flash envelope duration in game ticks (1.6s). */
    public static final long PULSE_WINDOW_TICKS = 32L;

    public S2CRuneProcPacket {
        raritySortOrder = Math.max(0, Math.min(7, raritySortOrder));
        serverGameTime = Math.max(0L, serverGameTime);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeResourceLocation(familyId);
        buf.writeByte(raritySortOrder);
        buf.writeLong(serverGameTime);
    }

    public static S2CRuneProcPacket decode(final FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int rarity = buf.readUnsignedByte();
        long time = buf.readLong();
        return new S2CRuneProcPacket(id, rarity, time);
    }

    public void onClient() {
        com.hardysaint.skylla.client.ClientPacketHandlers.handleRuneProc(this);
    }
}
