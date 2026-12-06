package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.event.RuneTriggerEffects;
import com.hardysaint.skylla.network.RuneStatusService;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Aegis: when a single incoming living-entity hit meets a heavy-hit threshold (default 25% of the
 * player's max health), absorbs a fraction of that hit (default 50%), then enters cooldown (default 20s).
 *
 * <p>Registered before {@link StoneguardAbility} so heavy-hit detection sees the raw post-armor hit and
 * Stoneguard then shaves its passive reduction off the remainder.</p>
 */
public final class AegisAbility implements RuneAbility {
    private static final Map<UUID, Long> READY_AT_TICK = new ConcurrentHashMap<>();

    @Override
    public ResourceLocation runeId() {
        return SkyllaRunes.AEGIS_ID;
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        // Template: "Heavy hits (>=%s%% max HP): -%s%% dmg · %ss CD" -> (trigger %, absorb %, cooldown s).
        return List.of(Component.translatable("gui.skylla.stat.aegis",
                RuneMath.formatDecimal(tuning.aegisTriggerMaxHealthPercent()),
                RuneMath.formatDecimal(tuning.aegisAbsorbPercent()),
                RuneMath.formatDecimal(tuning.aegisCooldownSeconds())));
    }

    @Override
    public void onDamaged(final ServerPlayer victim, final LivingEntity attacker, final LivingDamageEvent event) {
        if (!SkyllaConfig.aegisEnabled() || victim.isDeadOrDying()) {
            return;
        }
        if (!RuneMath.isHeavyHit(event.getAmount(), victim.getMaxHealth(),
                SkyllaConfig.aegisTriggerMaxHealthPercent())) {
            return;
        }
        if (remainingCooldownTicks(victim) > 0L) {
            return;
        }
        double absorbPercent = SkyllaConfig.aegisAbsorbPercent();
        float reduced = RuneMath.reduceDamage(event.getAmount(), absorbPercent);
        if (reduced < event.getAmount()) {
            event.setAmount(reduced);
            long now = victim.level().getGameTime();
            long cooldown = SkyllaConfig.aegisCooldownTicks();
            long readyAt = now > Long.MAX_VALUE - cooldown ? Long.MAX_VALUE : now + cooldown;
            READY_AT_TICK.put(victim.getUUID(), readyAt);
            RuneStatusService.sync(victim);
            RuneTriggerEffects.onAegis(victim);
        }
    }

    /** Remaining server ticks until Aegis can trigger again for this player (0 when ready). */
    public static long remainingCooldownTicks(final ServerPlayer player) {
        Long readyAt = READY_AT_TICK.get(player.getUUID());
        if (readyAt == null) {
            return 0L;
        }
        long now = player.level().getGameTime();
        if (now >= readyAt) {
            READY_AT_TICK.remove(player.getUUID(), readyAt);
            return 0L;
        }
        return readyAt - now;
    }

    public static void clearPlayer(final UUID playerId) {
        READY_AT_TICK.remove(playerId);
    }

    public static void clearAll() {
        READY_AT_TICK.clear();
    }
}
