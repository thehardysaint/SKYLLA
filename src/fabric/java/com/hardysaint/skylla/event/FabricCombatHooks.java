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

        // Applies whatever the read-only pre-damage pass asked for. This runs right after the hit has been
        // resolved, so the extra damage lands on the same tick and sees the health the player expected.
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            float delta = RuneCombatContext.DeferredAmount.take();
            if (delta <= 0.0F || blocked || entity.level().isClientSide() || !entity.isAlive()) {
                return;
            }
            if (RuneCombatContext.isSuppressed()) {
                return;
            }
            // Suppressed so the follow-up cannot recursively trigger runes, and it is applied as a plain
            // source with no attacker so it cannot itself become a "kill by player" credit.
            RuneCombatContext.runSuppressed(() -> entity.hurt(
                    entity.damageSources().magic(), delta));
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
        // Open the frame the read-only contexts write into; AFTER_DAMAGE collects it.
        RuneCombatContext.DeferredAmount.begin(amount);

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
     * <p>The amount is read-only here, so {@code set} records the intended total in
     * {@link RuneCombatContext.DeferredAmount} and {@code AFTER_DAMAGE} applies the difference. The context
     * is marked non-mutable so the shared rules can tell that writing it does not change this hit directly.
     * Mitigation is clamped by the same frame, so the follow-up can never add damage.</p>
     */
    private static DamageContext fixed(final net.minecraft.world.damagesource.DamageSource source,
                                       final LivingEntity victim, final float amount) {
        return new DamageContext(
                new DamageContext.Amount() {
                    @Override
                    public float get() {
                        // The frame holds the running total for this hit, already seeded with `amount`.
                        RuneCombatContext.DeferredAmount frame = RuneCombatContext.DeferredAmount.current();
                        return frame == null ? amount : frame.total();
                    }

                    @Override
                    public void set(final float value) {
                        RuneCombatContext.DeferredAmount frame = RuneCombatContext.DeferredAmount.current();
                        if (frame != null) {
                            frame.set(value);
                        }
                    }
                },
                source,
                victim,
                false);
    }
}
