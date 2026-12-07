package com.hardysaint.skylla.rune.ability;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * Compatibility facade exposing non-downgrading potion refresh helpers. Bloodrush gameplay logic lives
 * in {@link LeveledRuneAbility}; the merge rules are shared by every buff rune via {@link RuneEffects}.
 */
public final class BloodrushAbility {
    private BloodrushAbility() {
    }

    public static boolean shouldApplyOrRefresh(
            @Nullable final MobEffectInstance existing,
            final int amplifier,
            final int durationTicks) {
        return RuneEffects.shouldApplyOrRefresh(existing, amplifier, durationTicks);
    }

    public static boolean applyOrRefresh(
            final LivingEntity entity,
            final MobEffect effect,
            final int amplifier,
            final int durationTicks) {
        return RuneEffects.applyOrRefresh(entity, effect, amplifier, durationTicks);
    }

    public static String romanLevel(final int amplifier) {
        return RuneEffects.romanEffectLevel(amplifier);
    }
}
