package com.hardysaint.skylla.rune.ascension;

import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneTierCurve;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Pure, client-safe snapshot of server Resonance &amp; Rune Ascension tuning. Mirrored inside
 * {@link com.hardysaint.skylla.rune.ability.AbilityTuning} so the Inspector and HUD wallet always quote
 * exact server costs without reading {@code SkyllaConfig} on the client.
 */
public record AscensionRules(
        boolean enabled,
        int relicResonanceBase,
        int transcendentResonanceBase,
        int ascendantResonanceBase,
        int sovereignResonanceBase,
        int eternalResonanceBase,
        int familyPriceDivisor,
        int coinPercentOfPrereq,
        long minCoins,
        int chestResonancePercent) {

    /** v0.3.1 defaults: VI 40 · VII 120 · VIII 450 · IX 1,500 · X 5,000 Resonance (+ basePrice/divisor). */
    public static final AscensionRules DEFAULT = new AscensionRules(
            true, 40, 120, 450, 1500, 5000, 100, 35, 1500L, 3);

    public AscensionRules {
        relicResonanceBase = clampInt(relicResonanceBase, 0, 1_000_000);
        transcendentResonanceBase = clampInt(transcendentResonanceBase, 0, 1_000_000);
        ascendantResonanceBase = clampInt(ascendantResonanceBase, 0, 5_000_000);
        sovereignResonanceBase = clampInt(sovereignResonanceBase, 0, 20_000_000);
        eternalResonanceBase = clampInt(eternalResonanceBase, 0, 50_000_000);
        familyPriceDivisor = clampInt(familyPriceDivisor, 1, 10_000);
        coinPercentOfPrereq = clampInt(coinPercentOfPrereq, 0, 500);
        minCoins = Math.max(0L, Math.min(1_000_000_000L, minCoins));
        chestResonancePercent = clampInt(chestResonancePercent, 0, 100);
    }

    public static AscensionRules clamped(
            final boolean enabled,
            final int relicBase,
            final int transcendentBase,
            final int ascendantBase,
            final int sovereignBase,
            final int eternalBase,
            final int divisor,
            final int coinPct,
            final long minCoin,
            final int chestPct) {
        return new AscensionRules(enabled, relicBase, transcendentBase, ascendantBase, sovereignBase, eternalBase,
                divisor, coinPct, minCoin, chestPct);
    }

    /** Resonance base configured for the step that ends at {@code targetLevel}. */
    public long resonanceBaseFor(final int targetLevel) {
        return switch (Math.max(1, Math.min(RuneLevelSpec.MAX_LEVEL, targetLevel))) {
            case 7 -> transcendentResonanceBase;
            case 8 -> ascendantResonanceBase;
            case 9 -> sovereignResonanceBase;
            case 10 -> eternalResonanceBase;
            default -> relicResonanceBase;
        };
    }

    /** Resonance required to ascend into {@code targetLevel} (V→VI … IX→X). */
    public long resonanceCost(final int targetLevel, final long baseFamilyPrice) {
        long base = resonanceBaseFor(targetLevel);
        long extra = Math.max(0L, baseFamilyPrice) / Math.max(1, familyPriceDivisor);
        return base > Long.MAX_VALUE - extra ? Long.MAX_VALUE : base + extra;
    }

    /** Coin share of the prerequisite's reference price; the apex steps scale far harder than 35%. */
    public int coinPercentFor(final int targetLevel) {
        int curvePct = RuneTierCurve.ascensionCoinPercent(targetLevel);
        return Math.max(curvePct, Math.max(0, Math.min(500, coinPercentOfPrereq)));
    }

    /** Coin floor for the step, so a cheap family cannot buy its way into the apex for pocket change. */
    public long coinFloorFor(final int targetLevel) {
        return Math.max(minCoins, RuneTierCurve.ascensionCoinFloor(targetLevel));
    }

    /** Coin cost derived from the effective reference price of the prerequisite tier. */
    public long coinCost(final int targetLevel, final long prereqEffectivePrice) {
        long price = Math.max(0L, prereqEffectivePrice);
        int pct = coinPercentFor(targetLevel);
        long scaled = (price / 100L) * pct + ((price % 100L) * pct) / 100L;
        long rounded = AscensionMath.roundTo25(Math.max(coinFloorFor(targetLevel), scaled));
        return Math.max(0L, rounded);
    }

    /** Resonance earned from a Rune Chest that unlocks a new rune tier (cashback/duplicates pay coins only). */
    public long chestResonance(final long chestPrice) {
        if (chestResonancePercent <= 0 || chestPrice <= 0L) {
            return 0L;
        }
        long price = Math.min(chestPrice, Long.MAX_VALUE / 100L);
        return Math.max(1L, price * chestResonancePercent / 100L);
    }

    /** One-time Resonance award for newly owning any keystone tier (V Mythical … X Eternal). */
    public static long keystoneUnlockBonus(final int level) {
        return level >= 5 ? RuneTierCurve.keystoneBonus(level) : 0L;
    }

    /** Base Resonance yield when salvaging a duplicate Sealed Rune at 35% salvage (scales with salvage %). */
    public static long tomeSalvageResonance(final int level, final int salvagePercent) {
        if (salvagePercent <= 0) {
            return 0L;
        }
        long base = RuneTierCurve.tomeSalvageBase(level);
        int pct = Math.max(0, Math.min(100, salvagePercent));
        return Math.max(1L, (base * pct + 34L) / 35L);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeBoolean(enabled);
        buf.writeVarInt(relicResonanceBase);
        buf.writeVarInt(transcendentResonanceBase);
        buf.writeVarInt(ascendantResonanceBase);
        buf.writeVarInt(sovereignResonanceBase);
        buf.writeVarInt(eternalResonanceBase);
        buf.writeVarInt(familyPriceDivisor);
        buf.writeVarInt(coinPercentOfPrereq);
        buf.writeVarLong(minCoins);
        buf.writeVarInt(chestResonancePercent);
    }

    public static AscensionRules decode(final FriendlyByteBuf buf) {
        boolean enabled = buf.readBoolean();
        int relic = Math.min(1_000_000, buf.readVarInt());
        int transc = Math.min(1_000_000, buf.readVarInt());
        int ascendant = Math.min(5_000_000, buf.readVarInt());
        int sovereign = Math.min(20_000_000, buf.readVarInt());
        int eternal = Math.min(50_000_000, buf.readVarInt());
        int div = Math.max(1, Math.min(10_000, buf.readVarInt()));
        int pct = Math.min(500, buf.readVarInt());
        long min = Math.min(1_000_000_000L, buf.readVarLong());
        int chest = Math.min(100, buf.readVarInt());
        return new AscensionRules(enabled, relic, transc, ascendant, sovereign, eternal, div, pct, min, chest);
    }

    private static int clampInt(final int v, final int lo, final int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
