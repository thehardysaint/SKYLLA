package com.hardysaint.skylla.event;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.discovery.DiscoveryService;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.RuneAbility;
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

/**
 * Server-authoritative combat hooks for rune abilities and kill-based rune discovery.
 *
 * <p>Listening at {@link EventPriority#LOWEST} (ignoring canceled events) ensures other mods have
 * finished modifying or canceling damage/death before SKYLLA reacts.</p>
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CombatEventHandler {
    private CombatEventHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamage(final LivingDamageEvent event) {
        if (event.isCanceled() || event.getAmount() <= 0.0F) {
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
                for (RuneAbility ability : RuneRegistry.abilities()) {
                    if (event.getAmount() <= 0.0F) {
                        break;
                    }
                    if (!isAbilityUsable(profile, ability.runeId(), requireActivation)) {
                        continue;
                    }
                    if (!directHit && !ability.allowsProjectiles()) {
                        continue;
                    }
                    ability.onSuccessfulHit(attacker, target, event);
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
            PlayerRuneProfile victimProfile = PlayerProfileCapability.get(victim).orElse(null);
            if (victimProfile != null) {
                for (RuneAbility ability : RuneRegistry.abilities()) {
                    if (event.getAmount() <= 0.0F) {
                        break;
                    }
                    if (isAbilityUsable(victimProfile, ability.runeId(), requireActivation)) {
                        ability.onDamaged(victim, livingSource, event);
                    }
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
        boolean requireActivation = SkyllaConfig.requireActivation();
        for (RuneAbility ability : RuneRegistry.abilities()) {
            if (!isAbilityUsable(profile, ability.runeId(), requireActivation)) {
                continue;
            }
            if (!directHit && !ability.allowsProjectiles()) {
                continue;
            }
            ability.onValidKill(killer, target, event);
        }

        // Discovery depends on a valid player kill, not on owning/activating ability runes.
        DiscoveryService.onEntityKilledByPlayer(killer, target);
    }

    /**
     * Offensive runes and kill discovery never trigger on inanimate ArmorStands, FakePlayers, scoreboard
     * teammates, or the attacker's own tamed/owned entities (prevents wolf/team kill-farming exploits).
     */
    public static boolean isValidOffensiveTarget(final ServerPlayer attacker, final LivingEntity target) {
        if (target instanceof ArmorStand || target instanceof FakePlayer) {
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

    private static boolean isAbilityUsable(
            final PlayerRuneProfile profile,
            final ResourceLocation runeId,
            final boolean requireActivation) {
        if (!profile.isEffectivelyActive(runeId, requireActivation)) {
            return false;
        }
        return RuneRegistry.get(runeId)
                .map(RuneMetadataService::isEnabled)
                .orElse(false);
    }
}
