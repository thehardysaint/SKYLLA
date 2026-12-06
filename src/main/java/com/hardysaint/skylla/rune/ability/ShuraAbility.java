package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.event.RuneTriggerEffects;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.List;

/**
 * Shura: on a valid player kill of another living entity, rolls once (default 2% chance) and
 * instantly restores health (default: up to maximum health).
 */
public final class ShuraAbility implements RuneAbility {
    @Override
    public ResourceLocation runeId() {
        return SkyllaRunes.SHURA_ID;
    }

    @Override
    public boolean isOffensive() {
        return true;
    }

    @Override
    public boolean allowsProjectiles(final AbilityTuning tuning) {
        return tuning.shuraAllowProjectiles();
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        return List.of(Component.translatable("gui.skylla.stat.shura",
                RuneMath.formatDecimal(tuning.shuraActivationChancePercent())));
    }

    @Override
    public void onValidKill(final ServerPlayer killer, final LivingEntity target, final LivingDeathEvent event) {
        if (!SkyllaConfig.shuraEnabled() || killer.isDeadOrDying()) {
            return;
        }
        // Exactly one RNG roll per qualifying kill event.
        if (!RuneMath.rollChance(killer.getRandom(), SkyllaConfig.shuraActivationChanceFraction())) {
            return;
        }
        float current = killer.getHealth();
        float max = killer.getMaxHealth();
        float requested = SkyllaConfig.shuraHealAmountForMaxHealth(max);
        float heal = RuneMath.effectiveHeal(current, max, requested);
        if (heal > 0.0F) {
            killer.heal(heal);
        }
        // Still acknowledge the proc when already at full health so players see Shura activate,
        // without ever exceeding max health.
        RuneTriggerEffects.onShura(killer);
    }
}
