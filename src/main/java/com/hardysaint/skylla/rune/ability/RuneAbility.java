package com.hardysaint.skylla.rune.ability;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

/**
 * Behavior contract for a rune's gameplay effect.
 *
 * <p>All methods are invoked exclusively on the logical server thread, after common checks have
 * confirmed that the player owns and has activated the rune, the rune is enabled, the target is a
 * living entity other than the player, and the event was not canceled.</p>
 */
public interface RuneAbility {
    ResourceLocation runeId();

    /** Called when {@code attacker} has successfully dealt final (> 0) damage to {@code target}. */
    default void onSuccessfulHit(ServerPlayer attacker, LivingEntity target, LivingDamageEvent event) {
    }

    /** Called once when {@code killer} has validly killed {@code target}. */
    default void onValidKill(ServerPlayer killer, LivingEntity target, LivingDeathEvent event) {
    }
}
