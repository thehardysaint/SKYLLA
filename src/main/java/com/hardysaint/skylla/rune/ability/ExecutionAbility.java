package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.event.RuneTriggerEffects;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

import java.util.List;

/**
 * Execution: strikes against living targets already at or below a configurable fraction of their
 * maximum health (default 30%) deal bonus damage (default +25%). Melee-only by default.
 */
public final class ExecutionAbility implements RuneAbility {
    @Override
    public ResourceLocation runeId() {
        return SkyllaRunes.EXECUTION_ID;
    }

    @Override
    public boolean isOffensive() {
        return true;
    }

    @Override
    public boolean allowsProjectiles(final AbilityTuning tuning) {
        return tuning.executionAllowProjectiles();
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        return List.of(Component.translatable("gui.skylla.stat.execution",
                RuneMath.formatDecimal(tuning.executionBonusDamagePercent()),
                RuneMath.formatDecimal(tuning.executionHealthThresholdPercent())));
    }

    @Override
    public void onSuccessfulHit(final ServerPlayer attacker, final LivingEntity target, final LivingDamageEvent event) {
        if (!SkyllaConfig.executionEnabled() || attacker.isDeadOrDying() || target.isDeadOrDying()) {
            return;
        }
        if (!RuneMath.isAtOrBelowHealthPercent(
                target.getHealth(), target.getMaxHealth(), SkyllaConfig.executionHealthThresholdPercent())) {
            return;
        }
        float before = event.getAmount();
        float amplified = RuneMath.amplifyDamage(before, SkyllaConfig.executionBonusDamagePercent());
        if (amplified > before) {
            event.setAmount(amplified);
            RuneTriggerEffects.onExecution(attacker, target);
        }
    }
}
