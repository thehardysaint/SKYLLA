package com.hardysaint.skylla.rune;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Immutable numeric tuning for one specific rune level (I–X) within a family.
 *
 * <p>Field roles are defined per {@link RuneMechanic}; keeping a single compact value object lets the
 * server scale any of the 360 built-in runes from config and mirror the exact effective numbers to
 * clients in one packet, without 360 hardcoded tuning fields.</p>
 *
 * @param level           1..10
 * @param power           primary magnitude (HP healed, bonus damage %, mitigation %, magic damage, etc.)
 * @param secondary       secondary magnitude (proc chance %, HP threshold %, armor scale %, knockback)
 * @param durationTicks   potion / mark duration in ticks (0 if instantaneous)
 * @param cooldownTicks   internal cooldown or pulse interval in ticks (0 if none)
 * @param amplifier       primary potion amplifier (0 = effect level I, -1 = none)
 * @param amplifier2      secondary potion amplifier (-1 = none)
 * @param radius          area-of-effect radius in whole blocks (0 if single-target)
 * @param count           extra chain targets or boolean flag depending on mechanic
 */
public record RuneLevelSpec(
        int level,
        double power,
        double secondary,
        int durationTicks,
        long cooldownTicks,
        int amplifier,
        int amplifier2,
        int radius,
        int count
) {
    public static final int MIN_LEVEL = 1;
    /**
     * v0.3.1: lineages extend from I–VII to I–X. VIII Ascendant, IX Sovereign, and X Eternal are generated
     * from VII by {@link RuneTierCurve}; I–VII keep their exact v0.3.0 numbers and IDs.
     */
    public static final int MAX_LEVEL = RuneTierCurve.MAX_LEVEL;
    /** Levels I–IV remain the default Rune Store range (V–X are world / chest / ascension keystones). */
    public static final int STORE_MAX_LEVEL = 4;
    /** Relic VI and every tier above it is ascended from the preceding tier via Resonance + coins. */
    public static final int ASCENSION_MIN_LEVEL = 6;

    public RuneLevelSpec {
        level = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        power = sanitize(power);
        secondary = sanitize(secondary);
        durationTicks = Math.max(0, Math.min(72_000, durationTicks));
        cooldownTicks = Math.max(0L, Math.min(1_440_000L, cooldownTicks));
        amplifier = Math.max(-1, Math.min(9, amplifier));
        amplifier2 = Math.max(-1, Math.min(9, amplifier2));
        radius = Math.max(0, Math.min(32, radius));
        count = Math.max(0, Math.min(64, count));
    }

    /** Level I..X maps to Uncommon, Rare, Epic, Legendary, Mythical, Relic, Transcendent, Ascendant,
     *  Sovereign, Eternal. */
    public static RuneRarity runeRarityForLevel(final int level) {
        return switch (Math.max(1, Math.min(MAX_LEVEL, level))) {
            case 1 -> RuneRarity.UNCOMMON;
            case 2 -> RuneRarity.RARE;
            case 3 -> RuneRarity.EPIC;
            case 4 -> RuneRarity.LEGENDARY;
            case 5 -> RuneRarity.MYTHICAL;
            case 6 -> RuneRarity.RELIC;
            case 7 -> RuneRarity.TRANSCENDENT;
            case 8 -> RuneRarity.ASCENDANT;
            case 9 -> RuneRarity.SOVEREIGN;
            default -> RuneRarity.ETERNAL;
        };
    }

    public double durationSeconds() {
        return durationTicks / 20.0D;
    }

    public double cooldownSeconds() {
        return cooldownTicks / 20.0D;
    }

    /**
     * Applies server config multipliers. Only the primary magnitude scales with {@code powerMultiplier};
     * thresholds, proc chances, and potion durations stay predictable, while cooldowns scale inversely
     * in time (higher cooldownMultiplier = longer cooldown).
     */
    public RuneLevelSpec scaled(final RuneMechanic mechanic, final double powerMultiplier, final double cooldownMultiplier) {
        double pMul = sanitize(powerMultiplier);
        double cMul = Math.max(0.1D, Math.min(10.0D, sanitize(cooldownMultiplier)));
        double scaledPower = switch (mechanic) {
            case COLOSSUS -> Math.round(Math.min(RuneTierCurve.COLOSSUS_HP_CEILING, power * pMul));
            case STONEGUARD, NULLVEIL -> Math.min(RuneTierCurve.MITIGATION_CEILING, power * pMul);
            case AEGIS -> Math.min(RuneTierCurve.ABSORB_CEILING, power * pMul);
            case REWIND -> Math.min(RuneTierCurve.REWIND_CEILING, power * pMul);
            case SHURA -> Math.min(RuneTierCurve.SHURA_CEILING, power * pMul);
            default -> Math.min(10_000.0D, power * pMul);
        };
        long scaledCooldown = cooldownTicks <= 0L
                ? 0L
                : Math.max(1L, Math.min(1_440_000L, Math.round(cooldownTicks * cMul)));
        return new RuneLevelSpec(level, scaledPower, secondary, durationTicks, scaledCooldown,
                amplifier, amplifier2, radius, count);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeByte(level);
        buf.writeDouble(power);
        buf.writeDouble(secondary);
        buf.writeVarInt(durationTicks);
        buf.writeVarLong(cooldownTicks);
        buf.writeByte(amplifier);
        buf.writeByte(amplifier2);
        buf.writeByte(radius);
        buf.writeByte(count);
    }

    public static RuneLevelSpec decode(final FriendlyByteBuf buf) {
        int lvl = buf.readUnsignedByte();
        double pow = buf.readDouble();
        double sec = buf.readDouble();
        int dur = buf.readVarInt();
        long cd = buf.readVarLong();
        int amp = buf.readByte();
        int amp2 = buf.readByte();
        int rad = buf.readUnsignedByte();
        int cnt = buf.readUnsignedByte();
        return new RuneLevelSpec(lvl, pow, sec, dur, cd, amp, amp2, rad, cnt);
    }

    private static double sanitize(final double value) {
        if (Double.isNaN(value) || value <= 0.0D) {
            return 0.0D;
        }
        return Double.isInfinite(value) ? 10_000.0D : Math.min(10_000.0D, value);
    }
}
