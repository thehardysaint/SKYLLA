package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.event.RuneTriggerEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * v0.3.0 Chronos · Rewind: banks part of a heavy blow and restores it after a short temporal delay
 * (polled every 10 ticks by {@link RunePassiveTicker}). Banking is capped at half max health so
 * repeated heavy hits inside the delay window can never accumulate an unbounded heal.
 */
public final class RuneRewindTracker {
    public static final long DEFAULT_DELAY_TICKS = 30L;
    public static final double BANK_CAP_FRACTION = 0.5D;

    public record PendingRefund(ResourceLocation familyId, float amount, long dueTick) {
    }

    private static final Map<UUID, PendingRefund> PENDING = new ConcurrentHashMap<>();

    private RuneRewindTracker() {
    }

    /** Pure bank merge: accumulates up to {@code max(0, maxHealth * capFraction)} with overflow-safe due tick. */
    public static float mergeBank(
            @Nullable final PendingRefund existing,
            final float newAmount,
            final float maxHealth,
            final double capFraction,
            final long now) {
        if (Float.isNaN(newAmount) || newAmount <= 0.0F || Float.isNaN(maxHealth) || maxHealth <= 0.0F) {
            return 0.0F;
        }
        double capMul = Double.isNaN(capFraction) ? BANK_CAP_FRACTION
                : Math.max(0.0D, Math.min(1.0D, capFraction));
        float cap = (float) ((double) maxHealth * capMul);
        float prior = existing != null && existing.dueTick() > now && !Float.isNaN(existing.amount())
                ? Math.max(0.0F, existing.amount()) : 0.0F;
        return Math.min(cap, prior + newAmount);
    }

    public static boolean schedule(
            final ServerPlayer player,
            final RuneFamily family,
            final float amount,
            final long delayTicks) {
        if (!(amount > 0.0F) || Float.isNaN(amount) || player.isDeadOrDying()) {
            return false;
        }
        long now = player.level().getGameTime();
        long delay = Math.max(10L, delayTicks);
        long due = now > Long.MAX_VALUE - delay ? Long.MAX_VALUE : now + delay;
        float banked = mergeBank(PENDING.get(player.getUUID()), amount, player.getMaxHealth(), BANK_CAP_FRACTION, now);
        if (!(banked > 0.0F)) {
            return false;
        }
        PENDING.put(player.getUUID(), new PendingRefund(family.id(), banked, due));
        return true;
    }

    /** Called from {@link RunePassiveTicker#refreshPlayer}; heals only HP actually missing when due. */
    public static float pollDue(final ServerPlayer player) {
        PendingRefund pending = PENDING.get(player.getUUID());
        if (pending == null) {
            return 0.0F;
        }
        long now = player.level().getGameTime();
        if (now < pending.dueTick()) {
            return 0.0F;
        }
        PENDING.remove(player.getUUID(), pending);
        if (player.isDeadOrDying()) {
            return 0.0F;
        }
        float heal = RuneMath.effectiveHeal(player.getHealth(), player.getMaxHealth(), pending.amount());
        if (heal > 0.0F) {
            float before = player.getHealth();
            player.heal(heal);
            float applied = Math.max(0.0F, player.getHealth() - before);
            if (applied > 0.0F) {
                com.hardysaint.skylla.rune.RuneCatalog.family(pending.familyId())
                        .ifPresent(f -> RuneTriggerEffects.onRewindEcho(f, player));
            }
            return applied;
        }
        return 0.0F;
    }

    @Nullable
    public static PendingRefund pending(final ServerPlayer player) {
        return PENDING.get(player.getUUID());
    }

    public static void clearPlayer(@Nullable final UUID playerId) {
        if (playerId != null) {
            PENDING.remove(playerId);
        }
    }

    public static void clearAll() {
        PENDING.clear();
    }
}
