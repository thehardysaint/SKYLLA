package com.hardysaint.skylla.event;

import com.hardysaint.skylla.config.SkyllaConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Subtle, vanilla-compatible server-side feedback when runes trigger. Uses only common/server-safe
 * Minecraft classes (particles, sounds, actionbar text), so dedicated servers are always safe.
 */
public final class RuneTriggerEffects {
    private static final long HIT_FX_COOLDOWN_TICKS = 5L;
    private static final Map<UUID, Long> LAST_LIFESTEAL_FX_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_EXECUTION_FX_TICK = new ConcurrentHashMap<>();

    private RuneTriggerEffects() {
    }

    private static boolean passHitFxCooldown(
            final Map<UUID, Long> map,
            final ServerPlayer player,
            final ServerLevel level) {
        long now = level.getGameTime();
        Long last = map.get(player.getUUID());
        if (last != null && now - last < HIT_FX_COOLDOWN_TICKS) {
            return false;
        }
        map.put(player.getUUID(), now);
        return true;
    }

    public static void onLifesteal(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (!passHitFxCooldown(LAST_LIFESTEAL_FX_TICK, player, level)) {
            return;
        }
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
        sendActionbar(player, "message.skylla.shura_triggered", ChatFormatting.LIGHT_PURPLE);
    }

    public static void onExecution(final ServerPlayer attacker, final LivingEntity target) {
        if (!SkyllaConfig.showAbilityEffects() || !(attacker.level() instanceof ServerLevel level)) {
            return;
        }
        if (!passHitFxCooldown(LAST_EXECUTION_FX_TICK, attacker, level)) {
            return;
        }
        level.sendParticles(ParticleTypes.CRIT,
                target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                6, 0.25D, 0.25D, 0.25D, 0.15D);
        level.sendParticles(ParticleTypes.SMALL_FLAME,
                target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                3, 0.15D, 0.15D, 0.15D, 0.01D);
        level.playSound(null, target.blockPosition(),
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.35F, 0.85F);
    }

    public static void onBloodrush(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        level.sendParticles(ParticleTypes.FLAME,
                player.getX(), player.getY() + 0.8D, player.getZ(),
                12, 0.3D, 0.5D, 0.3D, 0.02D);
        level.playSound(null, player.blockPosition(),
                SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.35F, 1.6F);
        sendActionbar(player, "message.skylla.bloodrush_triggered", ChatFormatting.RED);
    }

    public static void onAegis(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                player.getX(), player.getY() + 1.0D, player.getZ(),
                16, 0.35D, 0.5D, 0.35D, 0.05D);
        level.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.0D, player.getZ(),
                6, 0.25D, 0.35D, 0.25D, 0.02D);
        level.playSound(null, player.blockPosition(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 0.85F);
        sendActionbar(player, "message.skylla.aegis_triggered", ChatFormatting.GOLD);
    }

    private static void sendActionbar(
            final ServerPlayer player,
            final String translationKey,
            final ChatFormatting color) {
        if (player.connection != null) {
            player.displayClientMessage(Component.translatable(translationKey).withStyle(color), true);
        }
    }

    public static void clearPlayer(final UUID playerId) {
        LAST_LIFESTEAL_FX_TICK.remove(playerId);
        LAST_EXECUTION_FX_TICK.remove(playerId);
    }

    public static void clearAll() {
        LAST_LIFESTEAL_FX_TICK.clear();
        LAST_EXECUTION_FX_TICK.clear();
    }
}
