package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

import java.util.List;

/**
 * Stoneguard: steady passive damage reduction against living-entity damage sources (default 10%,
 * hard-capped at 80% in config so complete invulnerability is impossible). Silent by design — no
 * per-hit particle spam for an always-on passive.
 */
public final class StoneguardAbility implements RuneAbility {
    @Override
    public ResourceLocation runeId() {
        return SkyllaRunes.STONEGUARD_ID;
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        return List.of(Component.translatable("gui.skylla.stat.stoneguard",
                RuneMath.formatDecimal(tuning.stoneguardDamageReductionPercent())));
    }

    @Override
    public void onDamaged(final ServerPlayer victim, final LivingEntity attacker, final LivingDamageEvent event) {
        if (!SkyllaConfig.stoneguardEnabled() || victim.isDeadOrDying()) {
            return;
        }
        float reduced = RuneMath.reduceDamage(event.getAmount(), SkyllaConfig.stoneguardDamageReductionPercent());
        if (reduced < event.getAmount()) {
            event.setAmount(reduced);
        }
    }
}
