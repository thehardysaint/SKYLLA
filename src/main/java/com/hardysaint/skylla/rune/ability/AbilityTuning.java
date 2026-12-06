package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Immutable snapshot of server ability & activation tuning mirrored to clients in
 * {@link com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket} so GUI stat lines, projectile notes,
 * activation buttons, HUD bars, and Sealed Rune tooltips never read a remote client's local config file.
 *
 * <p>Server combat logic always reads {@link SkyllaConfig} directly; this snapshot exists purely for
 * presentation and preview. All decoded values are clamped to the same bounds as the server spec.</p>
 */
public record AbilityTuning(
        boolean requireActivation,
        double lifestealHealingPerHit,
        boolean lifestealAllowProjectiles,
        double shuraActivationChancePercent,
        boolean shuraAllowProjectiles,
        double executionBonusDamagePercent,
        double executionHealthThresholdPercent,
        boolean executionAllowProjectiles,
        int bloodrushSpeedAmplifier,
        int bloodrushStrengthAmplifier,
        int bloodrushDurationTicks,
        boolean bloodrushAllowProjectiles,
        double aegisTriggerMaxHealthPercent,
        double aegisAbsorbPercent,
        long aegisCooldownTicks,
        double stoneguardDamageReductionPercent,
        boolean tomeAllowDuplicateSalvage,
        int tomeSalvagePercentOfStorePrice,
        long tomeMinimumSalvageCoins
) {
    public static AbilityTuning fromServerConfig() {
        return new AbilityTuning(
                SkyllaConfig.requireActivation(),
                SkyllaConfig.lifestealHealingPerHit(),
                SkyllaConfig.lifestealAllowProjectiles(),
                SkyllaConfig.shuraActivationChancePercent(),
                SkyllaConfig.shuraAllowProjectiles(),
                SkyllaConfig.executionBonusDamagePercent(),
                SkyllaConfig.executionHealthThresholdPercent(),
                SkyllaConfig.executionAllowProjectiles(),
                SkyllaConfig.bloodrushSpeedAmplifier(),
                SkyllaConfig.bloodrushStrengthAmplifier(),
                SkyllaConfig.bloodrushDurationTicks(),
                SkyllaConfig.bloodrushAllowProjectiles(),
                SkyllaConfig.aegisTriggerMaxHealthPercent(),
                SkyllaConfig.aegisAbsorbPercent(),
                SkyllaConfig.aegisCooldownTicks(),
                SkyllaConfig.stoneguardDamageReductionPercent(),
                SkyllaConfig.tomeAllowDuplicateSalvage(),
                SkyllaConfig.tomeSalvagePercentOfStorePrice(),
                SkyllaConfig.tomeMinimumSalvageCoins());
    }

    public double bloodrushDurationSeconds() {
        return bloodrushDurationTicks / 20.0D;
    }

    public double aegisCooldownSeconds() {
        return aegisCooldownTicks / 20.0D;
    }

    /** Overflow-safe duplicate salvage quote matching server {@link SkyllaConfig#tomeSalvageCoins(long)}. */
    public long tomeSalvageCoins(final long storePrice) {
        long price = Math.max(0L, storePrice);
        if (!tomeAllowDuplicateSalvage || tomeSalvagePercentOfStorePrice <= 0) {
            return 0L;
        }
        int pct = Math.max(0, Math.min(100, tomeSalvagePercentOfStorePrice));
        long scaled = (price / 100L) * pct + ((price % 100L) * pct) / 100L;
        return Math.max(tomeMinimumSalvageCoins, scaled);
    }

    public void encode(final FriendlyByteBuf buf) {
        int flags = (requireActivation ? 1 : 0)
                | (lifestealAllowProjectiles ? 2 : 0)
                | (shuraAllowProjectiles ? 4 : 0)
                | (executionAllowProjectiles ? 8 : 0)
                | (bloodrushAllowProjectiles ? 16 : 0)
                | (tomeAllowDuplicateSalvage ? 32 : 0);
        buf.writeByte(flags);
        buf.writeDouble(lifestealHealingPerHit);
        buf.writeDouble(shuraActivationChancePercent);
        buf.writeDouble(executionBonusDamagePercent);
        buf.writeDouble(executionHealthThresholdPercent);
        buf.writeByte(bloodrushSpeedAmplifier);
        buf.writeByte(bloodrushStrengthAmplifier);
        buf.writeVarInt(bloodrushDurationTicks);
        buf.writeDouble(aegisTriggerMaxHealthPercent);
        buf.writeDouble(aegisAbsorbPercent);
        buf.writeVarLong(aegisCooldownTicks);
        buf.writeDouble(stoneguardDamageReductionPercent);
        buf.writeByte(tomeSalvagePercentOfStorePrice);
        buf.writeVarLong(tomeMinimumSalvageCoins);
    }

    public static AbilityTuning decode(final FriendlyByteBuf buf) {
        int flags = buf.readUnsignedByte();
        double lsHeal = SkyllaConfig.clampDouble(buf.readDouble(), 0.0D, 1000.0D);
        double shuraPct = SkyllaConfig.clampDouble(buf.readDouble(), 0.0D, 100.0D);
        double execBonus = SkyllaConfig.clampDouble(buf.readDouble(), 0.0D, 500.0D);
        double execThreshold = SkyllaConfig.clampDouble(buf.readDouble(), 0.0D, 100.0D);
        int brSpeed = Math.max(0, Math.min(4, buf.readByte()));
        int brStrength = Math.max(0, Math.min(4, buf.readByte()));
        int brTicks = Math.max(0, Math.min(2400, buf.readVarInt()));
        double aegisTrigger = SkyllaConfig.clampDouble(buf.readDouble(), 1.0D, 100.0D);
        double aegisAbsorb = SkyllaConfig.clampDouble(buf.readDouble(), 0.0D, 90.0D);
        long aegisTicks = Math.max(0L, Math.min(12000L, buf.readVarLong()));
        double sgReduce = SkyllaConfig.clampDouble(buf.readDouble(), 0.0D, 80.0D);
        int salvagePct = Math.max(0, Math.min(100, buf.readByte()));
        long salvageMin = Math.max(0L, Math.min(1_000_000_000L, buf.readVarLong()));
        return new AbilityTuning(
                (flags & 1) != 0,
                lsHeal, (flags & 2) != 0,
                shuraPct, (flags & 4) != 0,
                execBonus, execThreshold, (flags & 8) != 0,
                brSpeed, brStrength, brTicks, (flags & 16) != 0,
                aegisTrigger, aegisAbsorb, aegisTicks,
                sgReduce,
                (flags & 32) != 0, salvagePct, salvageMin);
    }
}
