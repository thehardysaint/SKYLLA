package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneMechanic;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Low-frequency (every 10 ticks) server-side passive maintenance:
 * <ul>
 *   <li>Renewal: out-of-combat regeneration pulses.</li>
 *   <li>Colossus: additive max-health and knockback-resistance attribute modifiers, kept in sync with
 *       activation, config reloads, respawns, and datapack enable/disable changes.</li>
 *   <li>Chronos gauges: settles matured Rewind refunds (even at full HP) and confirms Tempo/Rewind sync.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RunePassiveTicker {
    public static final UUID COLOSSUS_HEALTH_UUID = UUID.fromString("8f3c2a10-6b4e-4f7a-9c21-5d0e8a7b6c01");
    public static final UUID COLOSSUS_KB_UUID = UUID.fromString("8f3c2a10-6b4e-4f7a-9c21-5d0e8a7b6c02");
    private static final int INTERVAL_TICKS = 10;

    private RunePassiveTicker() {
    }

    @SubscribeEvent
    public static void onPlayerTick(final TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END
                || !(event.player instanceof ServerPlayer player)
                || player instanceof FakePlayer
                || player.level().isClientSide()
                || player.tickCount % INTERVAL_TICKS != 0) {
            return;
        }
        refreshPlayer(player);
    }

    public static void refreshPlayer(final ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        PlayerRuneProfile profile = PlayerProfileCapability.get(player).orElse(null);
        if (profile == null) {
            return;
        }
        RuneLoadout.EffectiveLoadout loadout = RuneLoadout.forProfile(
                profile, SkyllaConfig.requireActivation());

        // Chronos · Rewind: settle any matured temporal refund independently of current loadout swaps.
        // Snapshot before pollDue: even a full-HP maturation (0 HP healed) consumes the bank and must sync.
        RuneRewindTracker.PendingRefund rewindBefore = RuneRewindTracker.pending(player);
        float rewound = RuneRewindTracker.pollDue(player);
        boolean rewindMatured = rewindBefore != null && RuneRewindTracker.pending(player) == null;
        boolean hadPendingGauge = rewound > 0.0F || rewindMatured
                || RuneRewindTracker.pending(player) != null
                || RuneTempoTracker.activeState(player) != null;
        if (hadPendingGauge && player.connection != null) {
            com.hardysaint.skylla.network.RuneStatusService.sync(player);
        }

        ResourceLocation colossusId = null;
        for (ResourceLocation id : loadout.forPhase(RuneLoadout.Phase.PASSIVE)) {
            RuneDefinition def = RuneRegistry.get(id).orElse(null);
            if (def == null || !(def.ability() instanceof LeveledRuneAbility ability)) {
                continue;
            }
            if (ability.family().mechanic() == RuneMechanic.RENEWAL && !player.isDeadOrDying()) {
                ability.tickRenewal(player);
            } else if (ability.family().mechanic() == RuneMechanic.COLOSSUS) {
                colossusId = id;
            }
        }
        syncColossus(player, colossusId);
    }

    public static void syncColossus(final ServerPlayer player, final ResourceLocation colossusRuneId) {
        double bonusHealth = 0.0D;
        double knockbackResist = 0.0D;
        if (colossusRuneId != null) {
            RuneLevelSpec spec = SkyllaConfig.effectiveSpec(colossusRuneId);
            bonusHealth = Math.max(0.0D, Math.round(spec.power()));
            knockbackResist = RuneMath.clampPercent(spec.secondary() * 100.0D) / 100.0D;
        }

        AttributeInstance healthAttr = player.getAttribute(Attributes.MAX_HEALTH);
        if (healthAttr != null) {
            AttributeModifier existing = healthAttr.getModifier(COLOSSUS_HEALTH_UUID);
            double previous = existing != null ? existing.getAmount() : 0.0D;
            if (Math.abs(previous - bonusHealth) > 1.0E-4D) {
                healthAttr.removeModifier(COLOSSUS_HEALTH_UUID);
                if (bonusHealth > 0.0D) {
                    healthAttr.addTransientModifier(new AttributeModifier(
                            COLOSSUS_HEALTH_UUID, "Skylla Colossus vitality", bonusHealth,
                            AttributeModifier.Operation.ADDITION));
                    if (bonusHealth > previous && !player.isDeadOrDying()) {
                        player.heal((float) (bonusHealth - previous));
                    }
                }
                if (player.getHealth() > player.getMaxHealth()) {
                    player.setHealth(player.getMaxHealth());
                }
            }
        }

        AttributeInstance kbAttr = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            AttributeModifier existing = kbAttr.getModifier(COLOSSUS_KB_UUID);
            double previous = existing != null ? existing.getAmount() : 0.0D;
            if (Math.abs(previous - knockbackResist) > 1.0E-4D) {
                kbAttr.removeModifier(COLOSSUS_KB_UUID);
                if (knockbackResist > 0.0D) {
                    kbAttr.addTransientModifier(new AttributeModifier(
                            COLOSSUS_KB_UUID, "Skylla Colossus poise", knockbackResist,
                            AttributeModifier.Operation.ADDITION));
                }
            }
        }
    }

    /** Strips SKYLLA-owned transient attributes on death clone source cleanup if needed. */
    public static void clearAttributes(final ServerPlayer player) {
        syncColossus(player, null);
    }

    /** Exposed for tests: resolves the active Colossus rune ID (or null) without ticking Renewal. */
    public static ResourceLocation activeColossusRune(final PlayerRuneProfile profile, final boolean requireActivation) {
        return RuneLoadout.forProfile(profile, requireActivation)
                .firstOfMechanic(RuneLoadout.Phase.PASSIVE, RuneMechanic.COLOSSUS);
    }
}
