package com.hardysaint.skylla.event;

import com.hardysaint.skylla.config.SkyllaConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Subtle, vanilla-compatible server-side feedback when runes trigger. Uses only common/server-safe
 * Minecraft classes (particles, sounds, actionbar text), so dedicated servers are always safe.
 */
public final class RuneTriggerEffects {
    private static final long LIFESTEAL_FX_COOLDOWN_TICKS = 5L;
    private static final Map<UUID, Long> LAST_LIFESTEAL_FX_TICK = new ConcurrentHashMap<>();

    private RuneTriggerEffects() {
    }

    public static void onLifesteal(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_LIFESTEAL_FX_TICK.get(player.getUUID());
        if (last != null && now - last < LIFESTEAL_FX_COOLDOWN_TICKS) {
            return;
        }
        LAST_LIFESTEAL_FX_TICK.put(player.getUUID(), now);

        level.sendParticles(ParticleTypes.WITCH,
                player.getX(), player.getY() + player.getBbHeight() * 0.65D, player.getZ(),
                2, 0.25D, 0.2D, 0.25D, 0.01D);
    }

    public static void onShura(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        level.sendParticles(ParticleTypes.SOUL,
                player.getX(), player.getY() + player.getBbHeight() * 0.5D, player.getZ(),
                14, 0.35D, 0.6D, 0.35D, 0.02D);
        level.sendParticles(ParticleTypes.ENCHANT,
                player.getX(), player.getY() + 1.0D, player.getZ(),
                20, 0.4D, 0.7D, 0.4D, 0.5D);
        level.playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.7F, 1.2F);
        if (player.connection != null) {
            player.displayClientMessage(
                    Component.translatable("message.skylla.shura_triggered").withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
        }
    }

    public static void clearPlayer(final UUID playerId) {
        LAST_LIFESTEAL_FX_TICK.remove(playerId);
    }

    public static void clearAll() {
        LAST_LIFESTEAL_FX_TICK.clear();
    }
}
