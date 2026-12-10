package com.hardysaint.skylla.event;

import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileAttachment;
import com.hardysaint.skylla.discovery.DiscoveryService;
import com.hardysaint.skylla.rune.ability.DamageContext;
import com.hardysaint.skylla.rune.ability.RuneAbility;
import com.hardysaint.skylla.rune.ability.RuneCombatContext;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.List;

/**
 * Server-authoritative combat logic for leveled rune abilities and kill-based discovery.
 *
 * <p>Everything here is loader-neutral: it takes a {@link DamageContext} (or the victim, for kills) and
 * decides which runes fire. Each loader's event handler does nothing but adapt its own event type and
 * apply the "is this event even relevant" checks — primarily cancellation, which only the event knows.</p>
 *
 * <p>Runes resolve to at most one effective level per family in O(owned) time rather than scanning the
 * whole catalog. Abilities run sequentially and stop as soon as the damage pool is exhausted, which is why
 * the loops re-read {@code damage.amount()} each iteration instead of caching it.</p>
 */
public final class CombatRules {
    private CombatRules() {
    }

    /** Runs an offensive hit. Returns the damage remaining after every rune that fired. */
    public static float onDamageDealt(final ServerPlayer attacker, final LivingEntity target,
                                      final DamageSource source, final DamageContext damage) {
        boolean requireActivation = SkyllaConfig.requireActivation();
        if (!isValidOffensiveTarget(attacker, target)) {
            return damage.amount();
        }
        boolean directHit = source.getDirectEntity() == attacker;
        PlayerRuneProfile profile = ProfileAttachment.get(attacker).orElse(null);
        if (profile == null) {
            return damage.amount();
        }
        List<ResourceLocation> effective = RuneLoadout
                .forProfile(profile, requireActivation)
                .forPhase(RuneLoadout.Phase.OFFENSIVE_HIT);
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
        return damage.amount();
    }

    /**
     * Runs defensive runes for a player being hit by another living entity.
     *
     * <p>Mitigation is opened and closed around the whole batch so the combined reduction cap applies to
     * the sum of Stoneguard + Aegis rather than to each independently — otherwise two half-reductions
     * would stack past the configured maximum.</p>
     */
    public static void onDamageTaken(final ServerPlayer victim, final LivingEntity livingSource,
                                     final DamageSource source, final DamageContext damage) {
        if (!isValidDefensiveSource(victim, livingSource, source)) {
            return;
        }
        boolean requireActivation = SkyllaConfig.requireActivation();
        RuneCooldowns.markHurt(victim);
        PlayerRuneProfile victimProfile = ProfileAttachment.get(victim).orElse(null);
        if (victimProfile == null) {
            return;
        }
        List<ResourceLocation> effective = RuneLoadout
                .forProfile(victimProfile, requireActivation)
                .forPhase(RuneLoadout.Phase.DEFENSIVE);
        RuneCombatContext.beginMitigation(damage.amount());
        try {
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

    /** Runs kill-phase abilities, then kill-based discovery, for a player who killed {@code target}. */
    public static void onKill(final ServerPlayer killer, final LivingEntity target, final DamageSource source) {
        if (!isValidOffensiveTarget(killer, target)) {
            return;
        }
        PlayerRuneProfile profile = ProfileAttachment.get(killer).orElse(null);
        if (profile == null) {
            return;
        }
        boolean directHit = source.getDirectEntity() == killer;
        List<ResourceLocation> effective = RuneLoadout
                .forProfile(profile, SkyllaConfig.requireActivation())
                .forPhase(RuneLoadout.Phase.KILL);
        for (ResourceLocation runeId : effective) {
            RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
            if (def == null || def.ability() == null || (!directHit && !def.ability().allowsProjectiles())) {
                continue;
            }
            def.ability().onValidKill(killer, target, target);
        }

        // Discovery depends on a valid player kill, not on owning/activating ability runes.
        DiscoveryService.onEntityKilledByPlayer(killer, target);
    }

    /**
     * Offensive runes and kill discovery never trigger on inanimate ArmorStands, scoreboard teammates, or
     * the attacker's own tamed/owned entities (prevents wolf/team kill-farming exploits).
     *
     * <p>Creative and spectator players are excluded because they cannot legitimately earn progress.</p>
     */
    public static boolean isValidOffensiveTarget(final ServerPlayer attacker, final LivingEntity target) {
        if (attacker == null || target == null || target instanceof ArmorStand) {
            return false;
        }
        if (attacker == target || target.isDeadOrDying() || target.isSpectator()) {
            return false;
        }
        if (attacker.isDeadOrDying() || attacker.isSpectator()) {
            return false;
        }
        if (target instanceof ServerPlayer other && other.getScoreboardTeam() != null
                && other.getScoreboardTeam() == attacker.getScoreboardTeam()) {
            return false;
        }
        return !isAlliedOrOwnedBy(attacker, target);
    }

    /**
     * A defensive trigger needs a real hostile living source: not an environmental damage type, not the
     * victim itself, not a decorative armour stand, and not something the victim owns.
     */
    public static boolean isValidDefensiveSource(final ServerPlayer victim, final LivingEntity livingSource,
                                                 final DamageSource source) {
        return victim != null
                && livingSource != null
                && livingSource != victim
                && !victim.isDeadOrDying()
                && !victim.isSpectator()
                && !(livingSource instanceof ArmorStand)
                && source != null
                && !isAlliedOrOwnedBy(livingSource, victim);
    }

    /** True when {@code entity} is owned by or allied with {@code player} (tamed pets, team members). */
    public static boolean isAlliedOrOwnedBy(final LivingEntity entity, final ServerPlayer player) {
        if (entity == null || player == null) {
            return false;
        }
        if (entity instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null
                && ownable.getOwnerUUID().equals(player.getUUID())) {
            return true;
        }
        return entity instanceof ServerPlayer other
                && other.getScoreboardTeam() != null
                && other.getScoreboardTeam() == player.getScoreboardTeam();
    }

    /**
     * Resolves the responsible player for a damage source, following projectiles back to their shooter.
     *
     * <p>The direct entity is tried first (a sword swing), then the owner of an arrow or trident, then the
     * source's responsible entity. Returns null for environmental damage.</p>
     */
    public static ServerPlayer resolvePlayerAttacker(final DamageSource source, final LivingEntity target) {
        if (source == null) {
            return null;
        }
        if (source.getDirectEntity() instanceof ServerPlayer direct && direct != target) {
            return direct;
        }
        if (source.getEntity() instanceof ServerPlayer owner && owner != target) {
            return owner;
        }
        return null;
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
}
