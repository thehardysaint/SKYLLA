package com.hardysaint.skylla.client;

import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneMechanic;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Headless-friendly resolver for live rune HUD chips and Inspector progress bars. Supports every
 * cooldown rune (Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy), every timed
 * surge (Bloodrush, Reaper, Tailwind, Frenzy), and the low-health Berserker stance.
 */
public final class RuneLiveStatus {
    public enum Kind {
        SURGE,
        COOLDOWN,
        STANCE,
        /** v0.3.0 Tempo rhythm stacks + remaining rhythm window (gated by the SURGE filter bit). */
        STACKS,
        /** v0.3.0 Rewind banked hearts + maturation delay (gated by the COOLDOWN filter bit). */
        BANK
    }

    public record Entry(
            ResourceLocation runeId,
            ResourceLocation familyId,
            Kind kind,
            long remainingTicks,
            long totalTicks,
            boolean ready,
            int priorityGroup,
            int value,
            int maxValue) {

        /** v0.2.x-compatible constructor (no auxiliary gauge values). */
        public Entry(
                final ResourceLocation runeId,
                final ResourceLocation familyId,
                final Kind kind,
                final long remainingTicks,
                final long totalTicks,
                final boolean ready,
                final int priorityGroup) {
            this(runeId, familyId, kind, remainingTicks, totalTicks, ready, priorityGroup, 0, 0);
        }

        public double fraction() {
            if (kind == Kind.STANCE) {
                return remainingTicks > 0L ? 1.0D : 0.0D;
            }
            if (ready) {
                return 1.0D;
            }
            return HudStatusMath.progressFraction(remainingTicks, totalTicks);
        }
    }

    private RuneLiveStatus() {
    }

    public static List<Entry> collect(
            final Collection<ResourceLocation> effectiveRunes,
            final AbilityTuning tuning,
            final boolean statusSynced,
            final long nowGameTime,
            final Function<MobEffect, MobEffectInstance> effectLookup,
            final float health,
            final float maxHealth,
            final boolean includeReadyCooldowns) {
        return collect(effectiveRunes, tuning, statusSynced, nowGameTime, effectLookup, health, maxHealth,
                includeReadyCooldowns, 0b111);
    }

    /** Collect with a per-kind visibility bitmask (bit 0 = SURGE, bit 1 = COOLDOWN, bit 2 = STANCE). */
    public static List<Entry> collect(
            final Collection<ResourceLocation> effectiveRunes,
            final AbilityTuning tuning,
            final boolean statusSynced,
            final long nowGameTime,
            final Function<MobEffect, MobEffectInstance> effectLookup,
            final float health,
            final float maxHealth,
            final boolean includeReadyCooldowns,
            final int kindMask) {
        List<Entry> out = new ArrayList<>();
        for (ResourceLocation runeId : effectiveRunes) {
            RuneFamily family = RuneCatalog.familyOfRune(runeId).orElse(null);
            if (family == null) {
                continue;
            }
            RuneMechanic mechanic = family.mechanic();
            RuneLevelSpec spec = tuning.specFor(runeId);
            RuneMechanic.LiveKind live = mechanic.liveKind();

            // v0.3.0 Tempo: while rhythm stacks are live, show stacks + rhythm window even without Haste.
            if (mechanic == RuneMechanic.TEMPO && statusSynced && (kindMask & 0b001) != 0) {
                long packed = ClientRuneStatusCache.gaugePacked(family.id(), nowGameTime);
                int stacks = com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(packed);
                long window = ClientRuneStatusCache.gaugeWindowRemaining(family.id(), nowGameTime);
                if (stacks > 0 && window > 0L) {
                    int maxStacks = Math.max(stacks,
                            com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(packed));
                    long totalWindow = Math.max(window,
                            com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed));
                    out.add(new Entry(runeId, family.id(), Kind.STACKS, window,
                            Math.max(1L, totalWindow), false, 0, stacks, maxStacks));
                    continue;
                }
            }
            // v0.3.0 Rewind: while a temporal refund is maturing, surface banked hearts before cooldown.
            if (mechanic == RuneMechanic.REWIND && statusSynced && (kindMask & 0b010) != 0) {
                long packed = ClientRuneStatusCache.gaugePacked(family.id(), nowGameTime);
                int tenths = com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(packed);
                long delay = ClientRuneStatusCache.gaugeWindowRemaining(family.id(), nowGameTime);
                if (tenths > 0 && delay > 0L) {
                    long totalDelay = Math.max(delay,
                            com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed));
                    out.add(new Entry(runeId, family.id(), Kind.BANK, delay,
                            Math.max(1L, totalDelay), false, 0, tenths,
                            com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(packed)));
                    continue;
                }
            }

            if (live.hasSurge() && (kindMask & 0b001) != 0) {
                int surge = surgeTicks(mechanic, spec, effectLookup);
                if (surge > 0) {
                    out.add(new Entry(runeId, family.id(), Kind.SURGE,
                            surge, Math.max(surge, spec.durationTicks()), false, 0));
                    continue;
                }
            }
            if (live == RuneMechanic.LiveKind.STANCE) {
                if ((kindMask & 0b100) != 0
                        && health > 0.0F && maxHealth > 0.0F
                        && (double) health <= (double) maxHealth * (spec.secondary() / 100.0D) + 1.0E-4D) {
                    out.add(new Entry(runeId, family.id(), Kind.STANCE, 1L, 1L, true, 0));
                }
                continue;
            }
            if (live.hasCooldown() && statusSynced && (kindMask & 0b010) != 0) {
                long rem = ClientRuneStatusCache.remainingCooldownTicks(family.id(), nowGameTime);
                long syncedTotal = ClientRuneStatusCache.totalCooldownTicks(family.id());
                // While a cooldown is ticking, the server's started duration is authoritative even if the
                // player swapped to a different tier of the same family mid-cooldown.
                long baseTotal = rem > 0L && syncedTotal > 0L ? syncedTotal : spec.cooldownTicks();
                long total = Math.max(1L, Math.max(baseTotal, rem));
                if (rem > 0L) {
                    out.add(new Entry(runeId, family.id(), Kind.COOLDOWN, rem, Math.max(1L, total), false, 1));
                } else if (includeReadyCooldowns) {
                    int group = mechanic == RuneMechanic.AEGIS || mechanic == RuneMechanic.UNDYING ? 2 : 3;
                    out.add(new Entry(runeId, family.id(), Kind.COOLDOWN, 0L, Math.max(1L, total), true, group));
                }
            }
        }
        out.sort(Comparator
                .comparingInt((Entry e) -> e.priorityGroup())
                .thenComparingLong(e -> !e.ready() && (e.kind() == Kind.COOLDOWN
                        || e.kind() == Kind.STACKS || e.kind() == Kind.BANK) ? e.remainingTicks() : 0L)
                .thenComparing((e1, e2) -> RuneLoadout.compareIds(e1.familyId(), e2.familyId())));
        return List.copyOf(out);
    }

    /** Inspector readout for one rune (shows idle surge state too, even when no surge is active). */
    @Nullable
    public static Entry inspect(
            final ResourceLocation runeId,
            final AbilityTuning tuning,
            final boolean statusSynced,
            final long nowGameTime,
            final Function<MobEffect, MobEffectInstance> effectLookup,
            final float health,
            final float maxHealth) {
        RuneFamily family = RuneCatalog.familyOfRune(runeId).orElse(null);
        if (family == null) {
            return null;
        }
        RuneMechanic mechanic = family.mechanic();
        RuneLevelSpec spec = tuning.specFor(runeId);
        RuneMechanic.LiveKind live = mechanic.liveKind();
        if (statusSynced && mechanic == RuneMechanic.TEMPO) {
            long packed = ClientRuneStatusCache.gaugePacked(family.id(), nowGameTime);
            int stacks = com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(packed);
            long window = ClientRuneStatusCache.gaugeWindowRemaining(family.id(), nowGameTime);
            if (stacks > 0 && window > 0L) {
                return new Entry(runeId, family.id(), Kind.STACKS, window,
                        Math.max(1L, com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed)),
                        false, 0, stacks,
                        Math.max(stacks, com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(packed)));
            }
            if (!live.hasCooldown()) {
                int surge = surgeTicks(mechanic, spec, effectLookup);
                if (surge <= 0) {
                    return new Entry(runeId, family.id(), Kind.STACKS, 0L,
                            Math.max(1L, spec.cooldownTicks()), false, 0, 0, Math.max(1, spec.count()));
                }
            }
        }
        if (statusSynced && mechanic == RuneMechanic.REWIND) {
            long packed = ClientRuneStatusCache.gaugePacked(family.id(), nowGameTime);
            int tenths = com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(packed);
            long delay = ClientRuneStatusCache.gaugeWindowRemaining(family.id(), nowGameTime);
            if (tenths > 0 && delay > 0L) {
                return new Entry(runeId, family.id(), Kind.BANK, delay,
                        Math.max(1L, com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed)),
                        false, 0, tenths,
                        com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(packed));
            }
        }
        if (live.hasSurge()) {
            int surge = surgeTicks(mechanic, spec, effectLookup);
            if (surge > 0) {
                return new Entry(runeId, family.id(), Kind.SURGE, surge, Math.max(surge, spec.durationTicks()), false, 0);
            }
            if (!live.hasCooldown()) {
                return new Entry(runeId, family.id(), Kind.SURGE, 0L, Math.max(1L, spec.durationTicks()), false, 0);
            }
        }
        if (live.hasCooldown() && statusSynced) {
            long rem = ClientRuneStatusCache.remainingCooldownTicks(family.id(), nowGameTime);
            long syncedTotal = ClientRuneStatusCache.totalCooldownTicks(family.id());
            long baseTotal = rem > 0L && syncedTotal > 0L ? syncedTotal : spec.cooldownTicks();
            long total = Math.max(1L, Math.max(baseTotal, rem));
            return new Entry(runeId, family.id(), Kind.COOLDOWN, rem, total, rem <= 0L, 1);
        }
        if (live == RuneMechanic.LiveKind.STANCE) {
            boolean raging = health > 0.0F && maxHealth > 0.0F
                    && (double) health <= (double) maxHealth * (spec.secondary() / 100.0D) + 1.0E-4D;
            return new Entry(runeId, family.id(), Kind.STANCE, raging ? 1L : 0L, 1L, raging, 0);
        }
        return null;
    }

    private static int surgeTicks(
            final RuneMechanic mechanic,
            final RuneLevelSpec spec,
            final Function<MobEffect, MobEffectInstance> lookup) {
        return switch (mechanic) {
            case BLOODRUSH -> HudStatusMath.surgeRemainingTicks(
                    lookup.apply(MobEffects.MOVEMENT_SPEED),
                    lookup.apply(MobEffects.DAMAGE_BOOST),
                    spec.amplifier(), spec.amplifier2(), spec.durationTicks());
            case REAPER -> timedTicks(lookup.apply(MobEffects.ABSORPTION), 0, spec.durationTicks());
            case TAILWIND -> Math.max(
                    timedTicks(lookup.apply(MobEffects.MOVEMENT_SPEED), spec.amplifier(), spec.durationTicks()),
                    timedTicks(lookup.apply(MobEffects.JUMP), spec.amplifier2(), spec.durationTicks()));
            case FRENZY -> Math.max(
                    timedTicks(lookup.apply(MobEffects.DIG_SPEED), spec.amplifier(), spec.durationTicks()),
                    timedTicks(lookup.apply(MobEffects.MOVEMENT_SPEED), spec.amplifier2(), spec.durationTicks()));
            case PHOENIX -> Math.max(
                    timedTicks(lookup.apply(MobEffects.FIRE_RESISTANCE), Math.max(0, spec.amplifier()), spec.durationTicks()),
                    timedTicks(lookup.apply(MobEffects.ABSORPTION), 0, spec.durationTicks()));
            case TIMEWARP -> timedTicks(
                    lookup.apply(MobEffects.MOVEMENT_SPEED), Math.max(0, spec.count()), spec.durationTicks());
            case TEMPO -> Math.max(
                    timedTicks(lookup.apply(MobEffects.DIG_SPEED), spec.amplifier(), spec.durationTicks()),
                    timedTicks(lookup.apply(MobEffects.MOVEMENT_SPEED), spec.amplifier2(), spec.durationTicks()));
            case UNDERTOW -> Math.max(
                    timedTicks(lookup.apply(MobEffects.DOLPHINS_GRACE), spec.amplifier(), spec.durationTicks()),
                    timedTicks(lookup.apply(MobEffects.MOVEMENT_SPEED), spec.amplifier2(), spec.durationTicks()));
            case SPRINGTIDE -> timedTicks(
                    lookup.apply(MobEffects.REGENERATION), Math.max(0, spec.amplifier()), spec.durationTicks());
            default -> 0;
        };
    }

    private static int timedTicks(
            @Nullable final MobEffectInstance effect, final int expectedAmplifier, final int maxTicks) {
        return HudStatusMath.isBloodrushSurge(effect, expectedAmplifier, maxTicks) ? effect.getDuration() : 0;
    }
}
