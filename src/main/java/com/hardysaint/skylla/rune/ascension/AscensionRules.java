package com.hardysaint.skylla.rune.ascension;

import com.hardysaint.skylla.rune.RuneLevelSpec;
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
        int familyPriceDivisor,
        int coinPercentOfPrereq,
        long minCoins,
        int chestResonancePercent) {

    public static final AscensionRules DEFAULT = new AscensionRules(true, 40, 120, 100, 35, 1500L, 3);

    public AscensionRules {
        relicResonanceBase = clampInt(relicResonanceBase, 0, 100_000);
        transcendentResonanceBase = clampInt(transcendentResonanceBase, 0, 1_000_000);
        familyPriceDivisor = clampInt(familyPriceDivisor, 1, 10_000);
        coinPercentOfPrereq = clampInt(coinPercentOfPrereq, 0, 500);
        minCoins = Math.max(0L, Math.min(1_000_000_000L, minCoins));
        chestResonancePercent = clampInt(chestResonancePercent, 0, 100);
    }

    public static AscensionRules clamped(
            final boolean enabled,
            final int relicBase,
            final int transcendentBase,
            final int divisor,
            final int coinPct,
            final long minCoin,
            final int chestPct) {
        return new AscensionRules(enabled, relicBase, transcendentBase, divisor, coinPct, minCoin, chestPct);
    }

    /** Resonance required to ascend V→VI (Relic) or VI→VII (Transcendent). */
    public long resonanceCost(final int targetLevel, final long baseFamilyPrice) {
        long base = targetLevel >= RuneLevelSpec.MAX_LEVEL ? transcendentResonanceBase : relicResonanceBase;
        long extra = Math.max(0L, baseFamilyPrice) / Math.max(1, familyPriceDivisor);
        return base > Long.MAX_VALUE - extra ? Long.MAX_VALUE : base + extra;
    }

    /** Coin cost derived from the effective reference price of the prerequisite tier (V or VI). */
    public long coinCost(final long prereqEffectivePrice) {
        long price = Math.max(0L, prereqEffectivePrice);
        int pct = Math.max(0, Math.min(500, coinPercentOfPrereq));
        long scaled = (price / 100L) * pct + ((price % 100L) * pct) / 100L;
        long rounded = AscensionMath.roundTo25(Math.max(minCoins, scaled));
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

    /** One-time Resonance award for newly owning a Mythical V / Relic VI / Transcendent VII keystone. */
    public static long keystoneUnlockBonus(final int level) {
        return switch (Math.max(1, Math.min(RuneLevelSpec.MAX_LEVEL, level))) {
            case 5 -> 10L;
            case 6 -> 25L;
            case 7 -> 60L;
            default -> 0L;
        };
    }

    /** Base Resonance yield when salvaging a duplicate Sealed Rune at 35% salvage (scales with salvage %). */
    public static long tomeSalvageResonance(final int level, final int salvagePercent) {
        if (salvagePercent <= 0) {
            return 0L;
        }
        long base = switch (Math.max(1, Math.min(RuneLevelSpec.MAX_LEVEL, level))) {
            case 1 -> 4L;
            case 2 -> 6L;
            case 3 -> 10L;
            case 4 -> 16L;
            case 5 -> 30L;
            case 6 -> 50L;
            default -> 90L;
        };
        int pct = Math.max(0, Math.min(100, salvagePercent));
        return Math.max(1L, (base * pct + 34L) / 35L);
    }

    public void encode(final FriendlyByteBuf buf) {
        buf.writeBoolean(enabled);
        buf.writeVarInt(relicResonanceBase);
        buf.writeVarInt(transcendentResonanceBase);
        buf.writeVarInt(familyPriceDivisor);
        buf.writeVarInt(coinPercentOfPrereq);
        buf.writeVarLong(minCoins);
        buf.writeVarInt(chestResonancePercent);
    }

    public static AscensionRules decode(final FriendlyByteBuf buf) {
        boolean enabled = buf.readBoolean();
        int relic = Math.min(100_000, buf.readVarInt());
        int transc = Math.min(1_000_000, buf.readVarInt());
        int div = Math.max(1, Math.min(10_000, buf.readVarInt()));
        int pct = Math.min(500, buf.readVarInt());
        long min = Math.min(1_000_000_000L, buf.readVarLong());
        int chest = Math.min(100, buf.readVarInt());
        return new AscensionRules(enabled, relic, transc, div, pct, min, chest);
    }

    private static int clampInt(final int v, final int lo, final int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
