package com.hardysaint.skylla.network.packet;

import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.rune.LoadoutPreset;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * v0.3.0 intent-only loadout-preset request. Clients never submit rune ID lists: SAVE snapshots the
 * server's current active set; APPLY re-filters the stored preset against ownership &amp; enabled rules.
 */
public record C2SLoadoutPresetPacket(int slot, Action action, String name) {
    public enum Action {
        SAVE,
        APPLY,
        CLEAR;

        public static Action byOrdinal(final int ord) {
            Action[] values = values();
            return ord >= 0 && ord < values.length ? values[ord] : APPLY;
        }
    }

    private static final int MIN_INTERVAL_TICKS = 3;
    private static final Map<UUID, Integer> LAST_TICK = new ConcurrentHashMap<>();

    public C2SLoadoutPresetPacket {
        action = action == null ? Action.APPLY : action;
        name = LoadoutPreset.sanitizeName(name);
    }

    public C2SLoadoutPresetPacket(final int slot, final Action action) {
        this(slot, action, "");
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeVarInt(slot);
        buf.writeVarInt(action.ordinal());
        buf.writeUtf(name, LoadoutPreset.MAX_NAME_LENGTH * 4);
    }

    public static C2SLoadoutPresetPacket decode(final FriendlyByteBuf buf) {
        int slot = buf.readVarInt();
        Action action = Action.byOrdinal(buf.readVarInt());
        String name = buf.readUtf(LoadoutPreset.MAX_NAME_LENGTH * 4);
        return new C2SLoadoutPresetPacket(slot, action, name);
    }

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
        if (sender != null && LoadoutPreset.isValidSlot(slot)) {
            ctx.enqueueWork(() -> {
                UUID id = sender.getUUID();
                int now = sender.tickCount;
                if (!passRateLimit(LAST_TICK.get(id), now)) {
                    return;
                }
                LAST_TICK.put(id, now);
                switch (action) {
                    case SAVE -> {
                        // Default label keeps presets identifiable; custom names keep their sanitized case.
                        String label = name.isEmpty() ? "Set " + slot : name;
                        ProfileService.saveLoadoutPreset(sender, slot, label);
                    }
                    case APPLY -> ProfileService.applyLoadoutPreset(sender, slot);
                    case CLEAR -> ProfileService.clearLoadoutPreset(sender, slot);
                }
            });
        }
        ctx.setPacketHandled(true);
    }
}
