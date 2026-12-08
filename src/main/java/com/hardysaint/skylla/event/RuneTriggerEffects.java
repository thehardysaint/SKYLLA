package com.hardysaint.skylla.event;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneMechanic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Subtle, vanilla-compatible server-side feedback when runes trigger (particles, sounds, and actionbar
 * text for major procs). Uses only common/server-safe classes so dedicated servers are always safe.
 *
 * <p>Rapid hit procs are throttled per (player, mechanic) so high-attack-speed builds stay readable and
 * network-light; major cooldown/kill procs always play their full effect.</p>
 */
public final class RuneTriggerEffects {
    private static final long HIT_FX_COOLDOWN_TICKS = 5L;
    private static final Map<UUID, long[]> LAST_HIT_FX_TICK = new ConcurrentHashMap<>();

    private RuneTriggerEffects() {
    }

    /** Legacy particle/sound hook without a HUD proc pulse (no concrete tier context). */
    public static void onProc(final RuneFamily family, final ServerPlayer player, final LivingEntity focus) {
        onProcInternal(family, -1, player, focus);
    }

    /** Canonical hook: emits a tier-accurate rate-limited HUD proc pulse plus world feedback. */
    public static void onProc(
            final RuneFamily family, final int level, final ServerPlayer player, final LivingEntity focus) {
        com.hardysaint.skylla.network.RuneProcService.noteProc(family, level, player);
        onProcInternal(family, level, player, focus);
    }

    private static void onProcInternal(
            final RuneFamily family, final int runeLevel, final ServerPlayer player, final LivingEntity focus) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        RuneMechanic m = family.mechanic();
        if (isRapidHit(m) && !passHitFxCooldown(player.getUUID(), m, level.getGameTime())) {
            return;
        }
        double fx = focus.getX();
        double fy = focus.getY() + focus.getBbHeight() * 0.55D;
        double fz = focus.getZ();

        switch (m) {
            case LIFESTEAL -> burst(level, ParticleTypes.WITCH, fx, fy, fz, 3, 0.25D, 0.01D);
            case RENEWAL -> {
                burst(level, ParticleTypes.HEART, fx, fy + 0.4D, fz, 1, 0.2D, 0.05D);
                burst(level, ParticleTypes.HAPPY_VILLAGER, fx, fy, fz, 3, 0.25D, 0.02D);
            }
            case REAPER -> {
                burst(level, ParticleTypes.HEART, fx, fy, fz, 2, 0.3D, 0.05D);
                burst(level, ParticleTypes.ENCHANT, fx, fy, fz, 12, 0.35D, 0.4D);
                sound(level, player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4F, 1.5F);
                actionbar(player, family, ChatFormatting.RED);
            }
            case SHURA -> {
                burst(level, ParticleTypes.SOUL, fx, fy, fz, 16, 0.35D, 0.02D);
                burst(level, ParticleTypes.ENCHANT, fx, fy + 0.4D, fz, 22, 0.4D, 0.5D);
                sound(level, player, SoundEvents.SOUL_ESCAPE, 0.7F, 1.2F);
                actionbar(player, family, ChatFormatting.LIGHT_PURPLE);
            }
            case SOULBOLT -> {
                burst(level, ParticleTypes.SOUL_FIRE_FLAME, fx, fy, fz, 10, 0.2D, 0.02D);
                burst(level, ParticleTypes.SOUL, fx, fy, fz, 6, 0.2D, 0.02D);
                sound(level, player, SoundEvents.PHANTOM_BITE, 0.45F, 1.4F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            case UNDYING -> {
                burst(level, ParticleTypes.TOTEM_OF_UNDYING, fx, fy, fz, 40, 0.4D, 0.4D);
                burst(level, ParticleTypes.END_ROD, fx, fy + 0.4D, fz, 20, 0.35D, 0.05D);
                level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.9F, 1.1F);
                actionbar(player, family, ChatFormatting.GOLD);
            }
            case EXECUTION -> {
                burst(level, ParticleTypes.CRIT, fx, fy, fz, 6, 0.25D, 0.15D);
                burst(level, ParticleTypes.SMALL_FLAME, fx, fy, fz, 3, 0.15D, 0.01D);
                sound(level, focus, SoundEvents.PLAYER_ATTACK_CRIT, 0.35F, 0.85F);
            }
            case OPENER -> {
                burst(level, ParticleTypes.ENCHANTED_HIT, fx, fy, fz, 7, 0.25D, 0.15D);
                burst(level, ParticleTypes.END_ROD, fx, fy, fz, 3, 0.15D, 0.02D);
                sound(level, focus, SoundEvents.PLAYER_ATTACK_SWEEP, 0.35F, 1.5F);
            }
            case BERSERKER -> {
                burst(level, ParticleTypes.ANGRY_VILLAGER, fx, fy + 0.3D, fz, 2, 0.2D, 0.02D);
                burst(level, ParticleTypes.CRIT, fx, fy, fz, 4, 0.25D, 0.12D);
            }
            case BLOODRUSH -> {
                burst(level, ParticleTypes.FLAME, fx, fy, fz, 12, 0.3D, 0.02D);
                sound(level, player, SoundEvents.BLAZE_SHOOT, 0.35F, 1.6F);
                actionbar(player, family, ChatFormatting.RED);
            }
            case AEGIS -> {
                burst(level, ParticleTypes.ELECTRIC_SPARK, fx, fy + 0.4D, fz, 16, 0.35D, 0.05D);
                burst(level, ParticleTypes.END_ROD, fx, fy + 0.4D, fz, 6, 0.25D, 0.02D);
                sound(level, player, SoundEvents.SHIELD_BLOCK, 0.8F, 0.85F);
                actionbar(player, family, ChatFormatting.GOLD);
            }
            case THORNS -> {
                burst(level, ParticleTypes.CRIT, fx, fy, fz, 5, 0.2D, 0.1D);
                sound(level, focus, SoundEvents.THORNS_HIT, 0.4F, 1.1F);
            }
            case TEMPEST -> sound(level, player, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.25F, 1.9F);
            case FROSTBITE -> {
                burst(level, ParticleTypes.SNOWFLAKE, fx, fy, fz, 8, 0.25D, 0.03D);
                sound(level, focus, SoundEvents.PLAYER_HURT_FREEZE, 0.35F, 1.2F);
            }
            case SUNDER -> sound(level, focus, SoundEvents.GENERIC_EXPLODE, 0.3F, 1.4F);
            case VENOM -> {
                burst(level, ParticleTypes.ITEM_SLIME, fx, fy, fz, 6, 0.2D, 0.05D);
                burst(level, ParticleTypes.SPORE_BLOSSOM_AIR, fx, fy, fz, 4, 0.25D, 0.02D);
            }
            case WITHER -> {
                burst(level, ParticleTypes.SMOKE, fx, fy, fz, 10, 0.25D, 0.02D);
                burst(level, ParticleTypes.SOUL, fx, fy, fz, 5, 0.2D, 0.02D);
                sound(level, focus, SoundEvents.WITHER_SHOOT, 0.35F, 1.3F);
                actionbar(player, family, ChatFormatting.DARK_PURPLE);
            }
            case BLIGHT -> burst(level, ParticleTypes.MYCELIUM, fx, fy, fz, 6, 0.25D, 0.02D);
            case DEADEYE -> {
                burst(level, ParticleTypes.ENCHANTED_HIT, fx, fy, fz, 5, 0.2D, 0.1D);
                sound(level, focus, SoundEvents.ARROW_HIT_PLAYER, 0.3F, 1.6F);
            }
            case FRENZY -> {
                burst(level, ParticleTypes.CLOUD, fx, fy, fz, 6, 0.25D, 0.03D);
                sound(level, player, SoundEvents.PHANTOM_FLAP, 0.35F, 1.5F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            case TAILWIND -> {
                burst(level, ParticleTypes.CLOUD, fx, fy, fz, 12, 0.35D, 0.04D);
                burst(level, ParticleTypes.POOF, fx, fy, fz, 6, 0.25D, 0.02D);
                sound(level, player, SoundEvents.ENDER_DRAGON_FLAP, 0.35F, 1.6F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            case SPELLBLADE -> {
                burst(level, ParticleTypes.ENCHANT, fx, fy, fz, 8, 0.25D, 0.4D);
                burst(level, ParticleTypes.ELECTRIC_SPARK, fx, fy, fz, 3, 0.15D, 0.02D);
                sound(level, focus, SoundEvents.ILLUSIONER_CAST_SPELL, 0.25F, 1.7F);
            }
            case CINDERWAKE -> {
                burst(level, ParticleTypes.SMALL_FLAME, fx, fy, fz, 6, 0.2D, 0.02D);
                burst(level, ParticleTypes.LAVA, fx, fy, fz, 2, 0.15D, 0.02D);
                sound(level, focus, SoundEvents.FIRECHARGE_USE, 0.25F, 1.4F);
            }
            case WILDFIRE -> {
                burst(level, ParticleTypes.FLAME, fx, fy, fz, 18, 0.45D, 0.03D);
                burst(level, ParticleTypes.ASH, fx, fy + 0.3D, fz, 10, 0.4D, 0.02D);
                sound(level, focus, SoundEvents.BLAZE_SHOOT, 0.4F, 1.1F);
                actionbar(player, family, ChatFormatting.GOLD);
            }
            case PHOENIX -> {
                burst(level, ParticleTypes.FLAME, fx, fy + 0.3D, fz, 24, 0.4D, 0.05D);
                burst(level, ParticleTypes.TOTEM_OF_UNDYING, fx, fy + 0.2D, fz, 18, 0.35D, 0.3D);
                sound(level, player, SoundEvents.FIREWORK_ROCKET_BLAST, 0.6F, 1.2F);
                actionbar(player, family, ChatFormatting.GOLD);
            }
            case TIMEWARP -> {
                burst(level, ParticleTypes.REVERSE_PORTAL, fx, fy, fz, 14, 0.3D, 0.05D);
                burst(level, ParticleTypes.ENCHANT, fx, fy + 0.3D, fz, 8, 0.25D, 0.3D);
                sound(level, player, SoundEvents.CHORUS_FRUIT_TELEPORT, 0.45F, 0.8F);
                actionbar(player, family, ChatFormatting.LIGHT_PURPLE);
            }
            case REWIND -> {
                burst(level, ParticleTypes.PORTAL, fx, fy + 0.4D, fz, 16, 0.3D, 0.3D);
                sound(level, player, SoundEvents.ENDER_EYE_DEATH, 0.4F, 1.6F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            case TEMPO -> {
                burst(level, ParticleTypes.NOTE, fx, fy + 0.4D, fz, 2, 0.25D, 0.05D);
                burst(level, ParticleTypes.ENCHANTED_HIT, fx, fy, fz, 4, 0.2D, 0.1D);
                sound(level, focus, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.22F, 1.8F);
            }
            case SINGULARITY -> {
                burst(level, ParticleTypes.REVERSE_PORTAL, fx, fy, fz, 24, 0.5D, 0.08D);
                burst(level, ParticleTypes.SQUID_INK, fx, fy, fz, 10, 0.35D, 0.02D);
                sound(level, focus, SoundEvents.ENDERMAN_TELEPORT, 0.45F, 0.6F);
                actionbar(player, family, ChatFormatting.DARK_PURPLE);
            }
            case NULLVEIL -> {
                burst(level, ParticleTypes.SQUID_INK, fx, fy + 0.3D, fz, 14, 0.35D, 0.02D);
                burst(level, ParticleTypes.END_ROD, fx, fy + 0.3D, fz, 6, 0.25D, 0.02D);
                sound(level, player, SoundEvents.ENDERMAN_TELEPORT, 0.45F, 1.3F);
                actionbar(player, family, ChatFormatting.LIGHT_PURPLE);
            }
            case ECLIPSE -> {
                burst(level, ParticleTypes.SQUID_INK, fx, fy + 0.4D, fz, 20, 0.45D, 0.03D);
                burst(level, ParticleTypes.SOUL, fx, fy + 0.2D, fz, 12, 0.35D, 0.03D);
                sound(level, player, SoundEvents.WARDEN_SONIC_BOOM, 0.25F, 1.4F);
                actionbar(player, family, ChatFormatting.DARK_PURPLE);
            }
            case LEVIATHAN -> {
                burst(level, ParticleTypes.BUBBLE, fx, fy, fz, 10, 0.3D, 0.05D);
                burst(level, ParticleTypes.SPLASH, fx, fy, fz, 12, 0.3D, 0.05D);
                sound(level, focus, SoundEvents.TRIDENT_HIT, 0.25F, 0.9F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            case UNDERTOW -> {
                burst(level, ParticleTypes.SPLASH, fx, fy, fz, 16, 0.4D, 0.06D);
                burst(level, ParticleTypes.BUBBLE_COLUMN_UP, fx, fy, fz, 10, 0.3D, 0.08D);
                sound(level, player, SoundEvents.GENERIC_SPLASH, 0.5F, 0.9F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            case SPRINGTIDE -> {
                burst(level, ParticleTypes.HAPPY_VILLAGER, fx, fy + 0.2D, fz, 6, 0.3D, 0.03D);
                burst(level, ParticleTypes.DOLPHIN, fx, fy + 0.3D, fz, 8, 0.3D, 0.03D);
                sound(level, player, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 1.4F);
                actionbar(player, family, ChatFormatting.AQUA);
            }
            default -> {
            }
        }
    }

    /** Soft temporal heal feedback when a banked Rewind refund matures. */
    public static void onRewindEcho(final RuneFamily family, final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        burst(level, ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0D, player.getZ(), 6, 0.25D, 0.04D);
        burst(level, ParticleTypes.HEART, player.getX(), player.getY() + 1.2D, player.getZ(), 1, 0.15D, 0.02D);
        sound(level, player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35F, 1.3F);
    }

    /** Draws an electric particle arc between two chain-lightning hops. */
    public static void onChainArc(
            final ServerPlayer player, final LivingEntity from, final LivingEntity to) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        double x0 = from.getX();
        double y0 = from.getY() + from.getBbHeight() * 0.6D;
        double z0 = from.getZ();
        double x1 = to.getX();
        double y1 = to.getY() + to.getBbHeight() * 0.6D;
        double z1 = to.getZ();
        // Two batched particle volumes (mid-segment arc + impact) instead of 8 individual packets per hop.
        double mx = (x0 + x1) * 0.5D;
        double my = (y0 + y1) * 0.5D;
        double mz = (z0 + z1) * 0.5D;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mx, my, mz, 10,
                Math.max(0.08D, Math.abs(x1 - x0) * 0.42D),
                Math.max(0.08D, Math.abs(y1 - y0) * 0.42D),
                Math.max(0.08D, Math.abs(z1 - z0) * 0.42D), 0.0D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x1, y1, z1, 8, 0.2D, 0.2D, 0.2D, 0.03D);
    }

    public static void onShockwave(final ServerPlayer player, final LivingEntity center, final int radius) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        double y = center.getY() + 0.25D;
        double r = Math.max(1, radius) * 0.55D;
        // Two batched packets replace (radius * 8 + 1) per-point packets on every Sunder proc.
        level.sendParticles(ParticleTypes.CLOUD, center.getX(), y, center.getZ(),
                Math.max(10, radius * 5), r, 0.04D, r, 0.01D);
        level.sendParticles(ParticleTypes.CRIT, center.getX(), y + 0.3D, center.getZ(),
                14, radius * 0.3D, 0.2D, radius * 0.3D, 0.15D);
    }

    private static boolean isRapidHit(final RuneMechanic m) {
        return switch (m) {
            case LIFESTEAL, EXECUTION, OPENER, BERSERKER, DEADEYE, SPELLBLADE, FROSTBITE, VENOM, BLIGHT, THORNS, RENEWAL,
                    CINDERWAKE, TEMPO -> true;
            default -> false;
        };
    }

    private static boolean passHitFxCooldown(final UUID playerId, final RuneMechanic mechanic, final long now) {
        long[] timestamps = LAST_HIT_FX_TICK.computeIfAbsent(playerId, id -> {
            long[] arr = new long[RuneMechanic.values().length];
            java.util.Arrays.fill(arr, Long.MIN_VALUE);
            return arr;
        });
        int idx = mechanic.ordinal();
        long last = timestamps[idx];
        if (last != Long.MIN_VALUE && now >= last && now - last < HIT_FX_COOLDOWN_TICKS) {
            return false;
        }
        timestamps[idx] = now;
        return true;
    }

    private static void burst(
            final ServerLevel level,
            final ParticleOptions particle,
            final double x, final double y, final double z,
            final int count, final double spread, final double speed) {
        level.sendParticles(particle, x, y, z, count, spread, spread, spread, speed);
    }

    private static void sound(
            final ServerLevel level,
            final LivingEntity at,
            final SoundEvent sound,
            final float volume,
            final float pitch) {
        level.playSound(null, at.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    private static void actionbar(
            final ServerPlayer player, final RuneFamily family, final ChatFormatting color) {
        if (player.connection != null) {
            player.displayClientMessage(
                    Component.translatable(family.triggerMessageKey()).withStyle(color), true);
        }
    }

    /** Legacy direct hooks retained for compatibility with external callers. */
    public static void onLifesteal(final ServerPlayer player) {
        com.hardysaint.skylla.rune.RuneCatalog.family(com.hardysaint.skylla.Skylla.id("lifesteal"))
                .ifPresent(f -> onProc(f, player, player));
    }

    public static void clearPlayer(final UUID playerId) {
        if (playerId != null) {
            LAST_HIT_FX_TICK.remove(playerId);
        }
        com.hardysaint.skylla.network.RuneProcService.clearPlayer(playerId);
    }

    public static void clearAll() {
        LAST_HIT_FX_TICK.clear();
        com.hardysaint.skylla.network.RuneProcService.clearAll();
    }
}
