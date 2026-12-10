package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.ability.DamageContext;
import com.hardysaint.skylla.rune.ability.RuneCombatContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-authoritative combat hooks for leveled rune abilities and kill-based rune discovery.
 *
 * <p>All the decisions live in the shared {@link CombatRules}; this class only adapts Forge's events and
 * applies the checks that need the event itself (cancellation, and the {@code FakePlayer} exclusion, which
 * is a Forge-only type). Listening at {@link EventPriority#LOWEST} and ignoring cancelled events ensures
 * other mods have finished modifying damage before SKYLLA reacts.</p>
 *
 * <p>Registered by {@code @Mod.EventBusSubscriber}, so no entry-point wiring is needed.</p>
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatEventHandler {
    private CombatEventHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamage(final LivingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0.0F || RuneCombatContext.isSuppressed()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }

        ServerPlayer attacker = CombatRules.resolvePlayerAttacker(event.getSource(), target);
        if (attacker != null && !isAutomated(attacker) && !attacker.isDeadOrDying() && !attacker.isSpectator()) {
            CombatRules.onDamageDealt(attacker, target, event.getSource(), toDamageContext(event, target));
        }

        if (target instanceof ServerPlayer victim && !isAutomated(victim)) {
            if (event.getSource().getEntity() instanceof LivingEntity livingSource) {
                CombatRules.onDamageTaken(victim, livingSource, event.getSource(),
                        toDamageContext(event, victim));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        ServerPlayer killer = CombatRules.resolvePlayerAttacker(event.getSource(), target);
        if (killer == null || isAutomated(killer)) {
            return;
        }
        CombatRules.onKill(killer, target, event.getSource());
    }

    /** Forge's automation player is not a real participant and must never earn rune progress. */
    private static boolean isAutomated(final ServerPlayer player) {
        return player instanceof FakePlayer;
    }

    /**
     * Wraps Forge's damage event in the loader-neutral shape the shared rules take. Writes go straight
     * back to the event, so a rune that amplifies or mitigates damage changes the hit being resolved.
     */
    private static DamageContext toDamageContext(final LivingDamageEvent event, final LivingEntity victim) {
        return new DamageContext(
                new DamageContext.Amount() {
                    @Override
                    public float get() {
                        return event.getAmount();
                    }

                    @Override
                    public void set(final float value) {
                        event.setAmount(value);
                    }
                },
                event.getSource(),
                victim);
    }
}
