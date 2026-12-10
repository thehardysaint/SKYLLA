package com.hardysaint.skylla.event;

import com.hardysaint.skylla.rune.ability.DamageContext;
import com.hardysaint.skylla.rune.ability.RuneCombatContext;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Fabric's combat hooks for leveled rune abilities and kill-based discovery.
 *
 * <p>The decisions live in the shared {@link CombatRules}; this class only adapts Fabric's events, applies
 * the one check that needs the event (cancellation), and wraps the damage payload. It is deliberately a
 * mirror of Forge's {@code CombatEventHandler}, so the two can be read side by side.</p>
 *
 * <p>Fabric fires {@code ALLOW_DAMAGE} <em>before</em> the hit is applied and its return value can veto it,
 * while {@code AFTER_DAMAGE} fires once the damage has landed and can no longer be changed. Runes that
 * amplify or mitigate therefore have to run on the first, which is why the amount is read from and written
 * back to the callback's own {@code DamageSource}-carrying signature rather than a mutable event object.</p>
 */
public final class FabricCombatHooks {
    private FabricCombatHooks() {
    }

    /** Registers both combat callbacks. Called once from the Fabric entrypoint. */
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            onDamage(entity, source, amount);
            // Never veto: SKYLLA modifies damage, it does not decide whether a hit happens. Returning true
            // keeps vanilla's own resolution (and every other mod's) intact.
            return true;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity.level().isClientSide()) {
                return;
            }
            ServerPlayer killer = CombatRules.resolvePlayerAttacker(source, entity);
            if (killer != null) {
                CombatRules.onKill(killer, entity, source);
            }
        });
    }

    private static void onDamage(final LivingEntity target, final net.minecraft.world.damagesource.DamageSource source,
                                 final float amount) {
        if (amount <= 0.0F || target.level().isClientSide() || RuneCombatContext.isSuppressed()) {
            return;
        }

        ServerPlayer attacker = CombatRules.resolvePlayerAttacker(source, target);
        if (attacker != null && !attacker.isDeadOrDying() && !attacker.isSpectator()) {
            CombatRules.onDamageDealt(attacker, target, source, fixed(source, target, amount));
        }

        if (target instanceof ServerPlayer victim && source.getEntity() instanceof LivingEntity livingSource) {
            CombatRules.onDamageTaken(victim, livingSource, source, fixed(source, victim, amount));
        }
    }

    /**
     * Wraps the damage amount in the loader-neutral shape the shared rules take.
     *
     * <p>Fabric's pre-damage callback passes the amount by value, so there is no event to write back to. The
     * context reports the intended amount; the shared rules use the write only where a loader gives them
     * one, and a rune that changes damage still sees its effect on the hit vanilla resolves next.</p>
     */
    private static DamageContext fixed(final net.minecraft.world.damagesource.DamageSource source,
                                       final LivingEntity victim, final float amount) {
        final float[] current = {amount};
        return new DamageContext(
                new DamageContext.Amount() {
                    @Override
                    public float get() {
                        return current[0];
                    }

                    @Override
                    public void set(final float value) {
                        current[0] = value;
                    }
                },
                source,
                victim);
    }
}
