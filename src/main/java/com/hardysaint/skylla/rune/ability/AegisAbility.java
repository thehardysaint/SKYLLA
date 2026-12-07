package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Compatibility facade for Aegis family cooldowns. Gameplay logic lives in {@link LeveledRuneAbility};
 * cooldown state is family-keyed in {@link RuneCooldowns} so all Aegis levels I–V share one cooldown.
 */
public final class AegisAbility {
    public static final ResourceLocation FAMILY_ID = Skylla.id("aegis");

    private AegisAbility() {
    }

    public static long remainingCooldownTicks(final ServerPlayer player) {
        return RuneCooldowns.remaining(player, FAMILY_ID);
    }

    public static void clearPlayer(final UUID playerId) {
        RuneCooldowns.clearPlayer(playerId);
    }

    public static void clearAll() {
        RuneCooldowns.clearAll();
    }
}
