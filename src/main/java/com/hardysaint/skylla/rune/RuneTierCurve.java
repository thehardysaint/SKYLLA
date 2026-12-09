package com.hardysaint.skylla.rune;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic extension of every rune lineage from VII (Transcendent) to X (Eternal).
 *
 * <p>SKYLLA v0.3.0 stopped at VII. v0.3.1 continues the same lineage three more times — **VIII Ascendant**,
 * **IX Sovereign**, and **X Eternal** — without hand-editing 36 families. Levels I–VII keep their exact
 * published numbers; VIII–X are derived from VII by one auditable rule per field role, so every new tier is
 * strictly stronger than the one below it and the whole endgame stays explainable in a table.</p>
 *
 * <p>Field roles are implied by {@link RuneMechanic}; this class only knows which way a field should move:</p>
 * <ul>
 *   <li><b>Power</b> (damage, healing, mitigation, absorb %, chance) — always up, then clamped to the
 *       mechanic's own ceiling so VIII–X cannot break a cap the game already enforces.</li>
 *   <li><b>{@code secondary}</b> — rises for health gates, chances, and scales, but <em>falls</em> for the
 *       three families where a smaller number is stronger (Aegis/Rewind heavy-hit gates, Renewal's lockout).
 *       See {@link #secondaryFallsWithTier}</li>
 *   <li><b>Cooldown</b> — always down, floored per mechanical family (defensive long, offensive short, sustain
 *       very short) so a capped cooldown can never become free.</li>
 *   <li><b>Duration / amplifier / radius / count</b> — only ever raised, with potion amplifiers capped by
 *       {@link #MAX_AMPLIFIER} and areas capped by {@link #MAX_RADIUS}/{@link #MAX_COUNT}.</li>
 * </ul>
 *
 * <p>Pure math, no Minecraft imports at runtime beyond the shared {@link RuneLevelSpec} record, so the whole
 * curve is verifiable in headless GameTests.</p>
 */
public final class RuneTierCurve {
    /** Highest lineage level. */
    public static final int MAX_LEVEL = 10;
    /** VIII, IX, and X are ascended on top of the v0.3.0 V→VI→VII ladder. */
    public static final int FIRST_BEYOND_LEVEL = 8;

    /** Absolute ceiling for rising {@code secondary} fields (percent-style stats never exceed 100). */
    public static final double THRESHOLD_CEILING = 100.0D;
    /** Potion amplifier ceiling; VIII–X add one level each tier up to this (V = amplifier 4). */
    public static final int MAX_AMPLIFIER = 5;
    public static final int MAX_RADIUS = 12;
    public static final int MAX_COUNT = 12;

    /** Per-mechanic power ceilings, matching what the ability code can actually consume. */
    public static final double ABSORB_CEILING = 100.0D;     // Aegis (reduceWithCap clamps 0..100%)
    public static final double MITIGATION_CEILING = 60.0D;  // Stoneguard / Nullveil (engine cap)
    public static final double SHURA_CEILING = 100.0D;      // Shura (percent, hard capped)
    public static final double REWIND_CEILING = 50.0D;
    public static final double REAPER_SHIELD_CEILING = 40.0D;
    public static final double COLOSSUS_HP_CEILING = 60.0D;  // bonus hearts; 60 = 30 hearts on top

    /**
     * Growth applied per step above VII: {power, secondary, cooldown, duration, amplifier}.
     *
     * <p>Steep on purpose — VIII–X are meant to feel like a different league, not a rounding error. The
     * taper keeps X from doubling VIII while still stacking to roughly +70% power and −15% cooldown
     * across the three new tiers.</p>
     */
    private static final double[][] STEPS = {
            {1.25D, 1.25D, 0.90D, 1.26D},   // VII -> VIII Ascendant
            {1.22D, 1.22D, 0.92D, 1.24D},   // VIII -> IX Sovereign
            {1.20D, 1.20D, 0.94D, 1.22D},   // IX -> X Eternal
    };

    /** Cooldown floors, in ticks, chosen so every lineage still improves past VII. */
    private static final long DEFENSIVE_FLOOR = 120L;   // 6s   (Aegis, Undying, Phoenix)
    private static final long OFFENSIVE_FLOOR = 20L;    // 1s   (Tempest, Frenzy, Eclipse, ...)
    private static final long SUSTAIN_FLOOR = 36L;      // 1.8s (Renewal, Reaper)
    private static final long REACTIVE_FLOOR = 60L;     // 3s   (Stoneguard / Thorns retaliation)

    private RuneTierCurve() {
    }

    /** Builds the full I–X level list for {@code mechanic} from the seven authored v0.3.0 specs. */
    public static List<RuneLevelSpec> extendToMax(final RuneMechanic mechanic, final List<RuneLevelSpec> authored) {
        if (authored.size() != 7) {
            throw new IllegalArgumentException(
                    "Expected seven authored levels (I–VII) for " + mechanic + ", got " + authored.size());
        }
        List<RuneLevelSpec> out = new ArrayList<>(MAX_LEVEL);
        out.addAll(authored);
        RuneLevelSpec previous = authored.get(6);
        for (int step = 0; step < STEPS.length; step++) {
            int level = FIRST_BEYOND_LEVEL + step;
            previous = nextLevel(mechanic, previous, level, STEPS[step][0], STEPS[step][1], STEPS[step][2],
                    STEPS[step][3]);
            out.add(previous);
        }
        return List.copyOf(out);
    }

    /**
     * Derives level {@code level} from the tier below it. Pure function, safe to unit test.
     *
     * @param powerMul     multiplier applied to positive power fields (1.0 = unchanged)
     * @param secondaryMul multiplier applied to {@code secondary} in its own "better" direction
     * @param cooldownMul  multiplier applied to the cooldown (values below 1.0 shorten it)
     * @param durationMul  multiplier applied to the effect duration
     */
    public static RuneLevelSpec nextLevel(
            final RuneMechanic mechanic,
            final RuneLevelSpec below,
            final int level,
            final double powerMul,
            final double secondaryMul,
            final double cooldownMul,
            final double durationMul) {
        double power = below.power() <= 0.0D
                ? 0.0D
                : Math.min(powerCeiling(mechanic), round1(below.power() * powerMul));

        double secondary;
        if (below.secondary() <= 0.0D) {
            secondary = 0.0D;
        } else if (secondaryFallsWithTier(mechanic)) {
            // Ascension lowers the bar: heavy-hit gates and Renewal's lockout get *cheaper*, never to zero.
            secondary = Math.max(secondaryFloor(mechanic), round1(below.secondary() / secondaryMul));
        } else {
            secondary = Math.min(secondaryCeiling(mechanic), round1(below.secondary() * secondaryMul));
        }

        long cooldown = below.cooldownTicks() <= 0L
                ? 0L
                : Math.max(cooldownFloor(mechanic), Math.round(below.cooldownTicks() * cooldownMul));

        // Duration is the primary axis for amplification families (Bloodrush, Wither, Timewarp, ...).
        int duration = below.durationTicks() <= 0
                ? 0
                : (int) Math.min(7_200L, Math.round(below.durationTicks() * durationMul));

        int amplifier = below.amplifier() < 0
                ? below.amplifier()
                : Math.min(MAX_AMPLIFIER, below.amplifier() + 1);
        int amplifier2 = below.amplifier2() < 0
                ? below.amplifier2()
                : Math.min(MAX_AMPLIFIER, below.amplifier2() + 1);

        int radius = below.radius() <= 0 ? below.radius() : Math.min(MAX_RADIUS, below.radius() + 1);
        int count = below.count() <= 0 ? below.count() : Math.min(MAX_COUNT, below.count() + 1);

        return new RuneLevelSpec(level, power, secondary, duration, cooldown, amplifier, amplifier2, radius, count);
    }

    /**
     * True when a <em>lower</em> {@code secondary} is the stronger tier.
     *
     * <p>Aegis and Rewind treat it as the "heavy hit" threshold (lower = proc on smaller hits), and Renewal
     * treats it as a seconds-based lockout (lower = more often). Every other family reads it as a chance,
     * scale, or health gate where higher is better.</p>
     */
    public static boolean secondaryFallsWithTier(final RuneMechanic mechanic) {
        return switch (mechanic) {
            case AEGIS, REWIND, RENEWAL -> true;
            default -> false;
        };
    }

    /**
     * Lower bound for a descending {@code secondary} (see {@link #secondaryFallsWithTier}).
     *
     * <p>Kept deliberately conservative: Aegis VIII–X should proc on normal hits but never on chip damage,
     * and Rewind should stay a reaction to genuinely big hits rather than every tick of contact.</p>
     */
    public static double secondaryFloor(final RuneMechanic mechanic) {
        return switch (mechanic) {
            case AEGIS -> 6.0D;    // absorb when a hit reaches 6% of max health
            case REWIND -> 22.0D;  // bank a refund on hits of 22% max health or more
            case RENEWAL -> 0.6D;  // 0.6s lockout between heals
            default -> 0.0D;
        };
    }

    /** Upper bound for a rising {@code secondary}; a few families use fractional scales instead of percents. */
    public static double secondaryCeiling(final RuneMechanic mechanic) {
        return switch (mechanic) {
            case COLOSSUS, SINGULARITY -> 1.0D;    // knockback resistance / pull scale, capped at 1.0
            case TEMPO -> 8.0D;                    // flat speed steps
            case SUNDER, UNDERTOW, TAILWIND -> 6.0D;
            case CINDERWAKE -> 24.0D;
            default -> THRESHOLD_CEILING;
        };
    }

    /** Upper bound for {@link RuneLevelSpec#power()} at any tier, matching the engine's own caps. */
    public static double powerCeiling(final RuneMechanic mechanic) {
        return switch (mechanic) {
            case AEGIS -> ABSORB_CEILING;
            case STONEGUARD, NULLVEIL -> MITIGATION_CEILING;
            case SHURA -> SHURA_CEILING;
            case REWIND -> REWIND_CEILING;
            case COLOSSUS -> COLOSSUS_HP_CEILING;
            default -> 10_000.0D;
        };
    }

    /** Lowest cooldown any tier of this mechanic may reach, in ticks. */
    public static long cooldownFloor(final RuneMechanic mechanic) {
        return switch (mechanic) {
            case AEGIS, UNDYING, PHOENIX -> DEFENSIVE_FLOOR;
            case RENEWAL, REAPER -> SUSTAIN_FLOOR;
            case STONEGUARD, THORNS -> REACTIVE_FLOOR;
            default -> OFFENSIVE_FLOOR;
        };
    }

    /** Reference store-price multiplier (permille) for a level I–X. Keystones are discoveries, not purchases. */
    public static long priceMultiplierPermille(final int level) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, level))) {
            case 1 -> 1_000L;
            case 2 -> 2_200L;
            case 3 -> 4_500L;
            case 4 -> 9_000L;
            case 5 -> 25_000L;
            case 6 -> 75_000L;
            case 7 -> 200_000L;
            case 8 -> 500_000L;
            case 9 -> 1_200_000L;
            default -> 3_000_000L;
        };
    }

    /** One-time Resonance rebate for the first unlock of a keystone tier. */
    public static long keystoneBonus(final int level) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, level))) {
            case 5 -> 10L;
            case 6 -> 25L;
            case 7 -> 60L;
            case 8 -> 150L;
            case 9 -> 375L;
            default -> 900L;
        };
    }

    /** Base Resonance yield when salvaging a duplicate sealed rune (before the salvage-percent scale). */
    public static long tomeSalvageBase(final int level) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, level))) {
            case 1 -> 4L;
            case 2 -> 6L;
            case 3 -> 10L;
            case 4 -> 16L;
            case 5 -> 30L;
            case 6 -> 50L;
            case 7 -> 90L;
            case 8 -> 240L;
            case 9 -> 650L;
            default -> 1_750L;
        };
    }

    /** Base Resonance required to ascend INTO {@code targetLevel}; the family-price divisor is added on top. */
    public static long ascensionResonanceBase(final int targetLevel) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, targetLevel))) {
            case 5 -> 0L;
            case 6 -> 40L;
            case 7 -> 120L;
            case 8 -> 450L;
            case 9 -> 1_500L;
            case 10 -> 5_000L;
            default -> 0L;
        };
    }

    /** Runic coins required to ascend INTO {@code targetLevel} at a 35% prerequisite share, before rounding. */
    public static int ascensionCoinPercent(final int targetLevel) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, targetLevel))) {
            case 6 -> 35;
            case 7 -> 35;
            case 8 -> 60;
            case 9 -> 90;
            case 10 -> 150;
            default -> 35;
        };
    }

    /** Hard coin floor for each ascension step; the top steps are deliberately prohibitive. */
    public static long ascensionCoinFloor(final int targetLevel) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, targetLevel))) {
            case 6 -> 1_500L;
            case 7 -> 1_500L;
            case 8 -> 60_000L;
            case 9 -> 250_000L;
            case 10 -> 1_000_000L;
            default -> 1_500L;
        };
    }

    private static double round1(final double value) {
        return Math.round(value * 10.0D) / 10.0D;
    }
}
