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
 * Lifesteal: restores a configurable amount of HP (default 0.5 HP) on each successful hit against
 * another living entity. All validation and healing occur on the server.
 */
public final class LifestealAbility implements RuneAbility {
    @Override
    public ResourceLocation runeId() {
        return SkyllaRunes.LIFESTEAL_ID;
    }

    @Override
    public boolean isOffensive() {
        return true;
    }

    @Override
    public boolean allowsProjectiles(final AbilityTuning tuning) {
        return tuning.lifestealAllowProjectiles();
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        return List.of(Component.translatable("gui.skylla.stat.lifesteal",
                RuneMath.formatDecimal(tuning.lifestealHealingPerHit())));
    }

    @Override
    public void onSuccessfulHit(final ServerPlayer attacker, final LivingEntity target, final LivingDamageEvent event) {
        if (!SkyllaConfig.lifestealEnabled() || attacker.isDeadOrDying()) {
            return;
        }
        float current = attacker.getHealth();
        float max = attacker.getMaxHealth();
        float heal = RuneMath.effectiveHeal(current, max, SkyllaConfig.lifestealHealingPerHit());
        if (heal <= 0.0F) {
            return;
        }
        // LivingEntity.heal() never fires damage events, so this cannot recurse.
        attacker.heal(heal);
        if (attacker.getHealth() > current) {
            RuneTriggerEffects.onLifesteal(attacker);
        }
    }
}
