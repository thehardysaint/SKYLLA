package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.event.RuneTriggerEffects;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.List;

/**
 * Bloodrush: valid player kills ignite a refreshable surge of Speed and Strength (default Speed II +
 * Strength I for 5 seconds). Never downgrades a stronger or longer-lasting effect already present.
 */
public final class BloodrushAbility implements RuneAbility {
    @Override
    public ResourceLocation runeId() {
        return SkyllaRunes.BLOODRUSH_ID;
    }

    @Override
    public boolean isOffensive() {
        return true;
    }

    @Override
    public boolean allowsProjectiles(final AbilityTuning tuning) {
        return tuning.bloodrushAllowProjectiles();
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        return List.of(Component.translatable("gui.skylla.stat.bloodrush",
                romanLevel(tuning.bloodrushSpeedAmplifier()),
                romanLevel(tuning.bloodrushStrengthAmplifier()),
                RuneMath.formatDecimal(tuning.bloodrushDurationSeconds())));
    }

    @Override
    public void onValidKill(final ServerPlayer killer, final LivingEntity target, final LivingDeathEvent event) {
        if (!SkyllaConfig.bloodrushEnabled() || killer.isDeadOrDying() || killer.connection == null) {
            return;
        }
        int duration = SkyllaConfig.bloodrushDurationTicks();
        if (duration <= 0) {
            return;
        }
        boolean changed = applyOrRefresh(killer, MobEffects.MOVEMENT_SPEED,
                SkyllaConfig.bloodrushSpeedAmplifier(), duration);
        changed |= applyOrRefresh(killer, MobEffects.DAMAGE_BOOST,
                SkyllaConfig.bloodrushStrengthAmplifier(), duration);
        if (changed) {
            RuneTriggerEffects.onBloodrush(killer);
        }
    }

    /**
     * Applies a non-instant potion effect only when the new (amplifier, duration) improves upon or
     * refreshes an expiring instance of the same effect. Returns true when an effect was applied.
     */
    public static boolean applyOrRefresh(
            final LivingEntity entity,
            final MobEffect effect,
            final int amplifier,
            final int durationTicks) {
        MobEffectInstance existing = entity.getEffect(effect);
        if (!shouldApplyOrRefresh(existing, amplifier, durationTicks)) {
            return false;
        }
        // Replace outright rather than relying on MobEffectInstance.update() merge/hiddenEffect semantics,
        // which in 1.20.1 only returns true on strictly higher amplifier.
        if (existing != null) {
            entity.removeEffect(effect);
        }
        return entity.addEffect(new MobEffectInstance(effect, durationTicks, amplifier, false, true, true));
    }

    /**
     * Pure decision rule: apply when absent, higher amplifier, or equal amplifier with shorter remaining
     * duration (an infinite effect has duration {@code -1} and is never overwritten at equal amplifier).
     */
    public static boolean shouldApplyOrRefresh(
            final MobEffectInstance existing,
            final int amplifier,
            final int durationTicks) {
        if (durationTicks <= 0 || amplifier < 0) {
            return false;
        }
        if (existing == null) {
            return true;
        }
        if (existing.getAmplifier() > amplifier) {
            return false; // Never downgrade a stronger buff (e.g. vanilla Strength II potion).
        }
        if (existing.getAmplifier() == amplifier) {
            return !existing.isInfiniteDuration() && existing.getDuration() < durationTicks;
        }
        return true;
    }

    public static String romanLevel(final int amplifier) {
        int level = Math.max(1, Math.min(10, amplifier + 1));
        String[] numerals = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return numerals[level - 1];
    }
}
