package com.hardysaint.skylla.event;

import com.hardysaint.skylla.rune.ability.DamageContext;
import com.hardysaint.skylla.rune.ability.RuneCombatContext;
import com.hardysaint.skylla.rune.ability.RuneCombatContext;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.entity.LivingEntity;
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

        // Fabric API 1.20.1 has no after-damage event, so the deferred delta is drained on the next server
        // tick. That is a real difference from Forge, which mutates the hit before it resolves: here the
        // extra damage lands up to one tick later, on the entity that is still alive to take it.
        ServerTickEvents.END_SERVER_TICK.register(server -> applyDeferredDamage());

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

    /** Applies whatever the read-only pre-damage pass asked for, once per tick. */
    private static void applyDeferredDamage() {
        RuneCombatContext.DeferredAmount.Pending pending = RuneCombatContext.DeferredAmount.drain();
        if (pending == null) {
            return;
        }
        LivingEntity target = pending.target();
        // Only extra damage is applied. A negative delta is a mitigation the source could not express as a
        // reduction, and inventing healing from it would be worse than letting it go.
        if (pending.delta() <= 0.0F || target.level().isClientSide() || !target.isAlive()) {
            return;
        }
        // Suppressed so the follow-up cannot recursively trigger runes, and unattributed so it cannot
        // itself earn a "killed by player" credit.
        RuneCombatContext.runSuppressed(() -> target.hurt(target.damageSources().magic(), pending.delta()));
    }

    private static void onDamage(final LivingEntity target, final net.minecraft.world.damagesource.DamageSource source,
                                 final float amount) {
        if (amount <= 0.0F || target.level().isClientSide() || RuneCombatContext.isSuppressed()) {
            return;
        }
        // Open the frame the read-only contexts write into; the tick hook drains it.
        RuneCombatContext.DeferredAmount.begin(amount, target);

        ServerPlayer attacker = CombatRules.resolvePlayerAttacker(source, target);
        if (attacker != null && !attacker.isDeadOrDying() && !attacker.isSpectator()) {
            CombatRules.onDamageDealt(attacker, target, source, fixed(source, target, amount));
        }

        if (target instanceof ServerPlayer victim && source.getEntity() instanceof LivingEntity livingSource) {
            CombatRules.onDamageTaken(victim, livingSource, source, fixed(source, victim, amount));
        }

        // Close the frame for this hit; anything recorded is already queued for the tick hook.
        RuneCombatContext.DeferredAmount.end();
    }

    /**
     * Wraps the damage amount in the loader-neutral shape the shared rules take.
     *
     * <p>The amount is read-only here, so {@code set} records the intended total in
     * {@link RuneCombatContext.DeferredAmount} and the tick hook applies the difference. The context
     * is marked non-mutable so the shared rules can tell that writing it does not change this hit directly.
     * Mitigation is clamped by the same frame, so the follow-up can never add damage.</p>
     */
    private static DamageContext fixed(final net.minecraft.world.damagesource.DamageSource source,
                                       final LivingEntity victim, final float amount) {
        return new DamageContext(
                new DamageContext.Amount() {
                    @Override
                    public float get() {
                        return RuneCombatContext.DeferredAmount.total(amount);
                    }

                    @Override
                    public void set(final float value) {
                        RuneCombatContext.DeferredAmount.record(value);
                    }
                },
                source,
                victim,
                false);
    }
}
