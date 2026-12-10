package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.discovery.DiscoveryService;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.RuneAbility;
import com.hardysaint.skylla.rune.ability.DamageContext;
import com.hardysaint.skylla.rune.ability.RuneCombatContext;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Server-authoritative combat hooks for leveled rune abilities and kill-based rune discovery.
 *
 * <p>Listening at {@link EventPriority#LOWEST} (ignoring canceled events) ensures other mods have
 * finished modifying or canceling damage/death before SKYLLA reacts. Each event resolves at most one
 * effective rune per family in O(owned) time rather than scanning all 120 registered runes.</p>
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatEventHandler {
    private CombatEventHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamage(final LivingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0.0F || RuneCombatContext.isSuppressed()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        boolean requireActivation = SkyllaConfig.requireActivation();
        ServerPlayer attacker = resolvePlayerAttacker(event.getSource(), target);
        if (attacker != null
                && !attacker.isDeadOrDying()
                && !attacker.isSpectator()
                && isValidOffensiveTarget(attacker, target)) {
            boolean directHit = event.getSource().getDirectEntity() == attacker;
            PlayerRuneProfile profile = PlayerProfileCapability.get(attacker).orElse(null);
            if (profile != null) {
                List<ResourceLocation> effective = RuneLoadout
                        .forProfile(profile, requireActivation)
                        .forPhase(RuneLoadout.Phase.OFFENSIVE_HIT);
                DamageContext damage = toDamageContext(event, target);
                for (ResourceLocation runeId : effective) {
                    if (damage.amount() <= 0.0F) {
                        break;
                    }
                    RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
                    if (def == null || def.ability() == null || !allowsHitSource(runeId, def.ability(), directHit)) {
                        continue;
                    }
                    def.ability().onSuccessfulHit(attacker, target, damage);
                }
            }
        }

        // Defensive runes on a player victim struck by another living entity's damage source.
        if (event.getAmount() > 0.0F
                && target instanceof ServerPlayer victim
                && !(victim instanceof FakePlayer)
                && !victim.isDeadOrDying()
                && !victim.isSpectator()
                && event.getSource().getEntity() instanceof LivingEntity livingSource
                && livingSource != victim
                && !(livingSource instanceof ArmorStand)
                && !(livingSource instanceof FakePlayer)
                && !isAlliedOrOwnedBy(livingSource, victim)) {
            RuneCooldowns.markHurt(victim);
            PlayerRuneProfile victimProfile = PlayerProfileCapability.get(victim).orElse(null);
            if (victimProfile != null) {
                List<ResourceLocation> effective = RuneLoadout
                        .forProfile(victimProfile, requireActivation)
                        .forPhase(RuneLoadout.Phase.DEFENSIVE);
                RuneCombatContext.beginMitigation(event.getAmount());
                try {
                    DamageContext damage = toDamageContext(event, victim);
                    for (ResourceLocation runeId : effective) {
                        if (damage.amount() <= 0.0F) {
                            break;
                        }
                        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
                        if (def != null && def.ability() != null) {
                            def.ability().onDamaged(victim, livingSource, damage);
                        }
                    }
                } finally {
                    RuneCombatContext.endMitigation();
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(final LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }
        ServerPlayer killer = resolvePlayerAttacker(event.getSource(), target);
        if (killer == null || killer.isDeadOrDying() || killer.isSpectator()
                || !isValidOffensiveTarget(killer, target)) {
            return;
        }
        PlayerRuneProfile profile = PlayerProfileCapability.get(killer).orElse(null);
        if (profile == null) {
            return;
        }

        boolean directHit = event.getSource().getDirectEntity() == killer;
        List<ResourceLocation> effective = RuneLoadout
                .forProfile(profile, SkyllaConfig.requireActivation())
                .forPhase(RuneLoadout.Phase.KILL);
        for (ResourceLocation runeId : effective) {
            RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
            if (def == null || def.ability() == null) {
                continue;
            }
            if (!directHit && !def.ability().allowsProjectiles()) {
                continue;
            }
            def.ability().onValidKill(killer, target, target);
        }

        // Discovery depends on a valid player kill, not on owning/activating ability runes.
        DiscoveryService.onEntityKilledByPlayer(killer, target);
    }

    /**
     * Wraps Forge's damage event in the loader-neutral shape the shared abilities take. Writes go straight
     * back to the event, so a rune that amplifies or mitigates damage changes the hit being resolved.
     */
    private static DamageContext toDamageContext(final LivingDamageEvent event, final LivingEntity victim) {
        return new DamageContext(
                new DamageContext.Amount() {
                    @Override
                    public float get() {
                        return event.getAmount();
                    }

                    @Override
                    public void set(final float value) {
                        event.setAmount(value);
                    }
                },
                event.getSource(),
                victim);
    }

    private static boolean allowsHitSource(
            final ResourceLocation runeId, final RuneAbility ability, final boolean directHit) {
        boolean requiresProjectile = RuneCatalog.familyOfRune(runeId)
                .map(f -> f.mechanic().requiresProjectile())
                .orElse(false);
        if (requiresProjectile) {
            return !directHit;
        }
        return directHit || ability.allowsProjectiles();
    }

    /**
     * Offensive runes and kill discovery never trigger on inanimate ArmorStands, FakePlayers, scoreboard
     * teammates, or the attacker's own tamed/owned entities (prevents wolf/team kill-farming exploits).
     */
    public static boolean isValidOffensiveTarget(final ServerPlayer attacker, final LivingEntity target) {
        if (target instanceof ArmorStand || target instanceof FakePlayer || target == attacker) {
            return false;
        }
        return !isAlliedOrOwnedBy(target, attacker);
    }

    private static boolean isAlliedOrOwnedBy(final LivingEntity entity, final LivingEntity owner) {
        if (owner.isAlliedTo(entity)) {
            return true;
        }
        return entity instanceof OwnableEntity ownable && owner.getUUID().equals(ownable.getOwnerUUID());
    }

    private static ServerPlayer resolvePlayerAttacker(final DamageSource source, final LivingEntity target) {
        Entity owner = source.getEntity();
        // Reject non-players, fake players, and self-inflicted damage (e.g. own splash harming potion).
        if (!(owner instanceof ServerPlayer player) || player instanceof FakePlayer || owner == target) {
            return null;
        }
        return player;
    }

}
