package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.event.CombatEventHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;

/**
 * Shared, server-side effect helpers: non-downgrading potion refresh, recursion-safe bonus magic/thorns
 * damage that bypasses hurt i-frames, and deterministic ally-safe AoE target selection.
 */
public final class RuneEffects {
    private RuneEffects() {
    }

    /** Never downgrades a stronger or longer-lasting effect, nor overwrites an infinite equal-level one. */
    public static boolean shouldApplyOrRefresh(
            @Nullable final MobEffectInstance current,
            final int newAmplifier,
            final int newDurationTicks) {
        if (newAmplifier < 0 || newDurationTicks <= 0) {
            return false;
        }
        if (current == null) {
            return true;
        }
        if (current.getAmplifier() > newAmplifier) {
            return false;
        }
        if (current.getAmplifier() == newAmplifier) {
            if (current.isInfiniteDuration()) {
                return false;
            }
            return current.getDuration() < newDurationTicks;
        }
        return true;
    }

    public static boolean applyOrRefresh(
            final LivingEntity entity,
            final MobEffect effect,
            final int amplifier,
            final int durationTicks) {
        if (amplifier < 0 || durationTicks <= 0) {
            return false;
        }
        MobEffectInstance current = entity.getEffect(effect);
        if (!shouldApplyOrRefresh(current, amplifier, durationTicks)) {
            return false;
        }
        // Replace outright: 1.20.1 MobEffectInstance.update() only upgrades on strictly higher amplifier
        // and otherwise tucks the incoming effect into hiddenEffect instead of extending duration.
        if (current != null) {
            entity.removeEffect(effect);
        }
        return entity.addEffect(new MobEffectInstance(effect, durationTicks, amplifier, false, true, true));
    }

    /**
     * Deals bonus rune magic damage credited to {@code source} without rune recursion and without being
     * swallowed by the target's just-started hurt invulnerability window.
     */
    public static boolean dealBonusMagic(final ServerPlayer source, final LivingEntity target, final float amount) {
        if (!(amount > 0.0F) || Float.isNaN(amount) || !target.isAlive() || target.isInvulnerable()) {
            return false;
        }
        int savedInvuln = target.invulnerableTime;
        boolean[] hurt = {false};
        RuneCombatContext.runSuppressed(() -> {
            target.invulnerableTime = 0;
            hurt[0] = target.hurt(source.damageSources().indirectMagic(source, source), amount);
            target.invulnerableTime = Math.max(target.invulnerableTime, savedInvuln);
        });
        return hurt[0];
    }

    /** Thorns retaliation credited to the victim, suppressed so two Thorns users cannot ping-pong forever. */
    public static boolean dealThorns(final ServerPlayer victim, final LivingEntity attacker, final float amount) {
        if (!(amount > 0.0F) || Float.isNaN(amount) || !attacker.isAlive() || attacker.isInvulnerable()) {
            return false;
        }
        boolean[] hurt = {false};
        RuneCombatContext.runSuppressed(() ->
                hurt[0] = attacker.hurt(victim.damageSources().thorns(victim), amount));
        return hurt[0];
    }

    /** Valid hostile/non-allied living entities around {@code center}, excluding owner & pets, nearest first. */
    public static List<LivingEntity> nearbyValidTargets(
            final ServerPlayer owner,
            final LivingEntity center,
            final double radius,
            @Nullable final LivingEntity exclude) {
        AABB box = center.getBoundingBox().inflate(Math.max(0.5D, radius));
        return owner.level().getEntitiesOfClass(LivingEntity.class, box, e ->
                        e.isAlive()
                                && e != owner
                                && (exclude == null || e != exclude)
                                && CombatEventHandler.isValidOffensiveTarget(owner, e))
                .stream()
                .sorted(Comparator
                        .comparingDouble((LivingEntity e) -> e.distanceToSqr(center))
                        .thenComparing(e -> e.getUUID().toString()))
                .toList();
    }

    public static String romanEffectLevel(final int amplifier) {
        return com.hardysaint.skylla.rune.RuneCatalog.roman(Math.max(0, amplifier) + 1);
    }
}
