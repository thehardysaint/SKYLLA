package com.hardysaint.skylla.rune.ability;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * v0.3.0 Chronos · Tempo: per-player melee rhythm stacks.
 *
 * <p>Stacks open a fixed window on the first strike; each subsequent strike inside that window raises the
 * stack count (up to {@code maxStacks}) and refreshes the window. The <em>current</em> strike gains
 * {@code activeStacksBefore * perStackPercent}, so a fresh engagement never front-loads max stacks.</p>
 */
public final class RuneTempoTracker {
    public record TempoState(int stacks, int maxStacks, long expiresAtTick) {
        public static final TempoState EMPTY = new TempoState(0, 0, 0L);

        public TempoState(final int stacks, final long expiresAtTick) {
            this(stacks, Math.max(0, stacks), expiresAtTick);
        }
    }

    public record Step(int activeStacksBefore, int stacksAfter, TempoState next) {
    }

    private static final Map<UUID, TempoState> STATES = new ConcurrentHashMap<>();

    private RuneTempoTracker() {
    }

    /** Pure transition: deterministic, overflow-safe on {@code now + windowTicks}, clock-rollback safe. */
    public static Step step(
            @Nullable final TempoState current,
            final int maxStacks,
            final long windowTicks,
            final long now) {
        if (maxStacks <= 0 || windowTicks <= 0L) {
            return new Step(0, 0, TempoState.EMPTY);
        }
        TempoState safe = current == null ? TempoState.EMPTY : current;
        boolean active = safe.stacks() > 0 && now >= 0L && safe.expiresAtTick() > now;
        int before = active ? Math.min(safe.stacks(), maxStacks) : 0;
        int after = Math.min(maxStacks, before + 1);
        long expires = now > Long.MAX_VALUE - windowTicks ? Long.MAX_VALUE : Math.max(0L, now) + windowTicks;
        return new Step(before, after, new TempoState(after, maxStacks, expires));
    }

    /** Applies one melee hit on the server thread and returns the pure step result. */
    public static Step onMeleeHit(
            final ServerPlayer player,
            final ResourceLocation familyId,
            final int maxStacks,
            final long windowTicks) {
        long now = player.level().getGameTime();
        UUID id = player.getUUID();
        Step step = step(STATES.get(id), maxStacks, windowTicks, now);
        if (step.stacksAfter() <= 0) {
            STATES.remove(id);
        } else {
            STATES.put(id, step.next());
        }
        return step;
    }

    /** Active non-expired state for HUD gauge sync, or {@code null} when no stacks are running. */
    @Nullable
    public static TempoState activeState(final ServerPlayer player) {
        TempoState state = STATES.get(player.getUUID());
        if (state == null || state.stacks() <= 0) {
            return null;
        }
        long now = player.level().getGameTime();
        if (state.expiresAtTick() <= now) {
            STATES.remove(player.getUUID(), state);
            return null;
        }
        return state;
    }

    public static int activeStacks(final ServerPlayer player) {
        TempoState state = STATES.get(player.getUUID());
        if (state == null) {
            return 0;
        }
        long now = player.level().getGameTime();
        return state.stacks() > 0 && state.expiresAtTick() > now ? state.stacks() : 0;
    }

    public static void clearPlayer(@Nullable final UUID playerId) {
        if (playerId != null) {
            STATES.remove(playerId);
        }
    }

    public static void clearAll() {
        STATES.clear();
    }
}
