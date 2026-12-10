package com.hardysaint.skylla.rune.ability;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.List;

/**
 * Behavior and presentation contract for a rune's gameplay effect.
 *
 * <p>All combat methods are invoked exclusively on the logical server thread, after common checks have
 * confirmed that the player owns and has activated the rune, the rune is enabled, the other entity is a
 * living entity other than the player, and the event was not canceled.</p>
 *
 * <p>{@link #statLines()} and {@link #allowsProjectiles()} use only common Minecraft classes so both the
 * dedicated server ({@code /skylla rune info}, combat dispatch) and the client Rune Menu can query them
 * without any per-rune hardcoded branches.</p>
 */
public interface RuneAbility {
    ResourceLocation runeId();

    /** Whether this rune triggers on offensive hits or kills (controls projectile-rule display). */
    default boolean isOffensive() {
        return false;
    }

    /** Whether player-owned projectiles (arrows, tridents) can trigger offensive hit/kill hooks. */
    default boolean allowsProjectiles() {
        return allowsProjectiles(AbilityTuning.fromServerConfig());
    }

    /** Projectile policy under a specific (possibly server-synced) tuning snapshot. */
    default boolean allowsProjectiles(AbilityTuning tuning) {
        return false;
    }

    /** Server-config stat lines (used by {@code /skylla rune info} on the logical server). */
    default List<Component> statLines() {
        return statLines(AbilityTuning.fromServerConfig());
    }

    /** Stat lines rendered from a specific (possibly server-synced) tuning snapshot. */
    default List<Component> statLines(AbilityTuning tuning) {
        return List.of();
    }

    /** Called when {@code attacker} has successfully dealt final (> 0) damage to {@code target}. */
    default void onSuccessfulHit(ServerPlayer attacker, LivingEntity target, LivingDamageEvent event) {
    }

    /** Called once when {@code killer} has validly killed {@code target}. */
    default void onValidKill(ServerPlayer killer, LivingEntity target, LivingDeathEvent event) {
    }

    /**
     * Called at {@code LivingDamageEvent} LOWEST when {@code victim} is being damaged by another living
     * entity's damage source. Implementations may reduce {@code event.setAmount(...)} (clamped >= 0).
     */
    default void onDamaged(ServerPlayer victim, LivingEntity attacker, LivingDamageEvent event) {
    }
}
