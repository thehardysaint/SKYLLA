package com.hardysaint.skylla.rune.ability;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.event.RuneTriggerEffects;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;

import java.util.List;
import java.util.Objects;

/**
 * Universal server-authoritative ability implementation for all 120 built-in leveled runes.
 *
 * <p>Each instance binds one concrete rune ID (e.g. {@code skylla:lifesteal_4}) to its {@link RuneFamily}
 * lineage. Numeric values always come from {@link SkyllaConfig#effectiveSpec(ResourceLocation)} on the
 * logical server; cooldowns are family-keyed via {@link RuneCooldowns}; secondary damage is recursion-
 * guarded via {@link RuneCombatContext}.</p>
 */
public final class LeveledRuneAbility implements RuneAbility {
    private final ResourceLocation runeId;
    private final RuneFamily family;

    public LeveledRuneAbility(final ResourceLocation runeId, final RuneFamily family) {
        this.runeId = Objects.requireNonNull(runeId, "runeId");
        this.family = Objects.requireNonNull(family, "family");
    }

    @Override
    public ResourceLocation runeId() {
        return runeId;
    }

    public RuneFamily family() {
        return family;
    }

    @Override
    public boolean isOffensive() {
        return family.mechanic().isOffensive();
    }

    @Override
    public boolean allowsProjectiles() {
        return SkyllaConfig.allowProjectiles(runeId);
    }

    @Override
    public boolean allowsProjectiles(final AbilityTuning tuning) {
        return tuning.allowsProjectiles(runeId);
    }

    @Override
    public List<Component> statLines() {
        return RuneStatLines.forSpec(family.mechanic(), SkyllaConfig.effectiveSpec(runeId));
    }

    @Override
    public List<Component> statLines(final AbilityTuning tuning) {
        return RuneStatLines.forSpec(family.mechanic(), tuning.specFor(runeId));
    }

    @Override
    public void onSuccessfulHit(
            final ServerPlayer attacker, final LivingEntity target, final LivingDamageEvent event) {
        if (attacker.isDeadOrDying() || !target.isAlive() || event.getAmount() <= 0.0F) {
            return;
        }
        RuneLevelSpec s = SkyllaConfig.effectiveSpec(runeId);
        switch (family.mechanic()) {
            case LIFESTEAL -> {
                float current = attacker.getHealth();
                float heal = RuneMath.effectiveHeal(current, attacker.getMaxHealth(), (float) s.power());
                if (heal > 0.0F) {
                    attacker.heal(heal);
                    if (attacker.getHealth() > current) {
                        RuneTriggerEffects.onProc(family, attacker, attacker);
                    }
                }
            }
            case EXECUTION -> {
                if (RuneMath.isAtOrBelowHealthPercent(target.getHealth(), target.getMaxHealth(), s.secondary())) {
                    amplify(event, s.power());
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case OPENER -> {
                if (isAtOrAboveHealthPercent(target.getHealth(), target.getMaxHealth(), s.secondary())) {
                    amplify(event, s.power());
                    if (s.durationTicks() > 0) {
                        RuneEffects.applyOrRefresh(target, MobEffects.GLOWING, 0, s.durationTicks());
                    }
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case BERSERKER -> {
                if (RuneMath.isAtOrBelowHealthPercent(attacker.getHealth(), attacker.getMaxHealth(), s.secondary())) {
                    amplify(event, s.power());
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case DEADEYE -> {
                amplify(event, s.power());
                if (s.durationTicks() > 0) {
                    RuneEffects.applyOrRefresh(target, MobEffects.GLOWING, 0, s.durationTicks());
                }
                RuneTriggerEffects.onProc(family, attacker, target);
            }
            case SPELLBLADE -> {
                double armorScaled = Math.max(0, target.getArmorValue()) * (s.secondary() / 100.0D);
                float bonus = (float) Math.max(s.power(), armorScaled);
                if (RuneEffects.dealBonusMagic(attacker, target, bonus)) {
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case SOULBOLT -> {
                if (RuneCooldowns.tryStart(attacker, family.id(), s.cooldownTicks())
                        && RuneEffects.dealBonusMagic(attacker, target, (float) s.power())) {
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case TEMPEST -> {
                if (!RuneCooldowns.tryStart(attacker, family.id(), s.cooldownTicks())) {
                    return;
                }
                List<LivingEntity> chain = RuneEffects.nearbyValidTargets(attacker, target, s.radius(), target);
                int struck = 0;
                LivingEntity from = target;
                for (LivingEntity next : chain) {
                    if (struck >= s.count()) {
                        break;
                    }
                    RuneTriggerEffects.onChainArc(attacker, from, next);
                    RuneEffects.dealBonusMagic(attacker, next, (float) s.power());
                    from = next;
                    struck++;
                }
                if (struck > 0) {
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case SUNDER -> {
                if (!RuneCooldowns.tryStart(attacker, family.id(), s.cooldownTicks())) {
                    return;
                }
                List<LivingEntity> nearby = RuneEffects.nearbyValidTargets(attacker, target, s.radius(), target);
                if (!nearby.isEmpty()) {
                    for (LivingEntity other : nearby) {
                        RuneEffects.dealBonusMagic(attacker, other, (float) s.power());
                        double dx = other.getX() - target.getX();
                        double dz = other.getZ() - target.getZ();
                        if (Math.abs(dx) + Math.abs(dz) < 1.0E-4D) {
                            dx = attacker.getRandom().nextDouble() - 0.5D;
                            dz = attacker.getRandom().nextDouble() - 0.5D;
                        }
                        other.knockback(s.secondary(), -dx, -dz);
                    }
                    RuneTriggerEffects.onShockwave(attacker, target, s.radius());
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case FROSTBITE -> {
                boolean chilled = RuneEffects.applyOrRefresh(
                        target, MobEffects.MOVEMENT_SLOWDOWN, s.amplifier(), s.durationTicks());
                if (s.amplifier2() >= 0) {
                    chilled |= RuneEffects.applyOrRefresh(
                            target, MobEffects.WEAKNESS, s.amplifier2(), s.durationTicks());
                }
                boolean hurt = RuneEffects.dealBonusMagic(attacker, target, (float) s.power());
                if (chilled || hurt) {
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case VENOM -> {
                if (target.getMobType() == MobType.UNDEAD || target.isInvertedHealAndHarm()) {
                    if (RuneEffects.dealBonusMagic(attacker, target, (float) s.power())) {
                        RuneTriggerEffects.onProc(family, attacker, target);
                    }
                } else if (RuneEffects.applyOrRefresh(
                        target, MobEffects.POISON, s.amplifier(), s.durationTicks())) {
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case BLIGHT -> {
                boolean applied = RuneEffects.applyOrRefresh(
                        target, MobEffects.WEAKNESS, s.amplifier(), s.durationTicks());
                if (s.count() > 0) {
                    applied |= RuneEffects.applyOrRefresh(target, MobEffects.GLOWING, 0, s.durationTicks());
                }
                if (applied) {
                    RuneTriggerEffects.onProc(family, attacker, target);
                }
            }
            case FRENZY -> {
                if (attacker.connection != null
                        && RuneCooldowns.tryStart(attacker, family.id(), s.cooldownTicks())) {
                    RuneEffects.applyOrRefresh(attacker, MobEffects.DIG_SPEED, s.amplifier(), s.durationTicks());
                    if (s.amplifier2() >= 0) {
                        RuneEffects.applyOrRefresh(attacker, MobEffects.MOVEMENT_SPEED, s.amplifier2(), s.durationTicks());
                    }
                    RuneTriggerEffects.onProc(family, attacker, attacker);
                }
            }
            default -> {
                // Kill, defensive, and passive mechanics do not act in onSuccessfulHit.
            }
        }
    }

    @Override
    public void onValidKill(
            final ServerPlayer killer, final LivingEntity target, final LivingDeathEvent event) {
        if (killer.isDeadOrDying()) {
            return;
        }
        RuneLevelSpec s = SkyllaConfig.effectiveSpec(runeId);
        switch (family.mechanic()) {
            case SHURA -> {
                if (!RuneMath.rollChance(killer.getRandom(), s.secondary() / 100.0D)) {
                    return;
                }
                float max = killer.getMaxHealth();
                float requested = (float) (max * Math.min(100.0D, s.power()) / 100.0D);
                float heal = RuneMath.effectiveHeal(killer.getHealth(), max, requested);
                if (heal > 0.0F) {
                    killer.heal(heal);
                }
                // Acknowledge even at full health so players see Shura answer without overhealing.
                RuneTriggerEffects.onProc(family, killer, killer);
            }
            case REAPER -> {
                if (killer.connection == null || s.durationTicks() <= 0) {
                    return;
                }
                float cap = (float) Math.max(s.power(), s.secondary());
                float current = killer.getAbsorptionAmount();
                if (current < cap) {
                    float next = Math.min(cap, current + (float) s.power());
                    if (RuneEffects.applyOrRefresh(killer, MobEffects.ABSORPTION, 0, s.durationTicks())) {
                        killer.setAbsorptionAmount(Math.max(0.0F, next));
                        RuneTriggerEffects.onProc(family, killer, killer);
                    }
                } else if (RuneEffects.applyOrRefresh(killer, MobEffects.ABSORPTION, 0, s.durationTicks())) {
                    RuneTriggerEffects.onProc(family, killer, killer);
                }
            }
            case BLOODRUSH -> {
                // Unconnected mock players have no ServerGamePacketListenerImpl for effect-add packets.
                if (killer.connection == null || s.durationTicks() <= 0) {
                    return;
                }
                boolean changed = RuneEffects.applyOrRefresh(
                        killer, MobEffects.MOVEMENT_SPEED, s.amplifier(), s.durationTicks());
                changed |= RuneEffects.applyOrRefresh(
                        killer, MobEffects.DAMAGE_BOOST, s.amplifier2(), s.durationTicks());
                if (changed) {
                    RuneTriggerEffects.onProc(family, killer, killer);
                }
            }
            default -> {
            }
        }
    }

    @Override
    public void onDamaged(
            final ServerPlayer victim, final LivingEntity attacker, final LivingDamageEvent event) {
        if (victim.isDeadOrDying() || event.getAmount() <= 0.0F) {
            return;
        }
        RuneLevelSpec s = SkyllaConfig.effectiveSpec(runeId);
        switch (family.mechanic()) {
            case AEGIS -> {
                if (!RuneMath.isHeavyHit(event.getAmount(), victim.getMaxHealth(), s.secondary())
                        || !RuneCooldowns.isReady(victim, family.id())) {
                    return;
                }
                float absorbed = RuneCombatContext.reduceWithCap(event, s.power());
                if (absorbed > 0.0F && RuneCooldowns.tryStart(victim, family.id(), s.cooldownTicks())) {
                    RuneTriggerEffects.onProc(family, victim, victim);
                }
            }
            case STONEGUARD -> RuneCombatContext.reduceWithCap(event, s.power());
            case THORNS -> {
                // Direct melee retaliation only (reflected arrows cannot proc Thorns).
                if (event.getSource().getDirectEntity() != attacker) {
                    return;
                }
                float reflect = (float) Math.min(s.secondary(), event.getAmount() * (s.power() / 100.0D));
                if (RuneEffects.dealThorns(victim, attacker, reflect)) {
                    RuneTriggerEffects.onProc(family, victim, attacker);
                }
            }
            case WITHER -> {
                if (RuneCooldowns.tryStart(victim, family.id(), s.cooldownTicks())
                        && RuneEffects.applyOrRefresh(attacker, MobEffects.WITHER, s.amplifier(), s.durationTicks())) {
                    RuneTriggerEffects.onProc(family, victim, attacker);
                }
            }
            case TAILWIND -> {
                if (!RuneCooldowns.tryStart(victim, family.id(), s.cooldownTicks())) {
                    return;
                }
                if (victim.connection != null) {
                    RuneEffects.applyOrRefresh(victim, MobEffects.MOVEMENT_SPEED, s.amplifier(), s.durationTicks());
                    if (s.amplifier2() >= 0) {
                        RuneEffects.applyOrRefresh(victim, MobEffects.JUMP, s.amplifier2(), s.durationTicks());
                    }
                }
                if (s.secondary() > 0.0D) {
                    double dx = attacker.getX() - victim.getX();
                    double dz = attacker.getZ() - victim.getZ();
                    if (Math.abs(dx) + Math.abs(dz) > 1.0E-4D) {
                        attacker.knockback(s.secondary(), dx, dz);
                    }
                }
                RuneTriggerEffects.onProc(family, victim, victim);
            }
            case UNDYING -> {
                float effectivePool = victim.getHealth() + victim.getAbsorptionAmount();
                if (event.getAmount() < effectivePool || !RuneCooldowns.isReady(victim, family.id())) {
                    return;
                }
                if (!RuneCooldowns.tryStart(victim, family.id(), s.cooldownTicks())) {
                    return;
                }
                event.setAmount(0.0F);
                float restored = Math.max(1.0F, Math.min(victim.getMaxHealth(), (float) s.power()));
                victim.setHealth(restored);
                if (victim.connection != null && s.durationTicks() > 0) {
                    RuneEffects.applyOrRefresh(victim, MobEffects.DAMAGE_RESISTANCE, s.amplifier(), s.durationTicks());
                }
                RuneTriggerEffects.onProc(family, victim, victim);
            }
            default -> {
            }
        }
    }

    /** Called every 10 server ticks by {@link RunePassiveTicker} when Renewal is active. */
    public void tickRenewal(final ServerPlayer player) {
        if (family.mechanic() != com.hardysaint.skylla.rune.RuneMechanic.RENEWAL || player.isDeadOrDying()) {
            return;
        }
        RuneLevelSpec s = SkyllaConfig.effectiveSpec(runeId);
        long lockoutTicks = Math.round(s.secondary() * 20.0D);
        if (RuneCooldowns.ticksSinceHurt(player) < lockoutTicks) {
            return;
        }
        float current = player.getHealth();
        float heal = RuneMath.effectiveHeal(current, player.getMaxHealth(), (float) s.power());
        if (heal <= 0.0F || !RuneCooldowns.isReady(player, family.id())) {
            return;
        }
        if (RuneCooldowns.tryStart(player, family.id(), s.cooldownTicks())) {
            player.heal(heal);
            RuneTriggerEffects.onProc(family, player, player);
        }
    }

    private static void amplify(final LivingDamageEvent event, final double bonusPercent) {
        float before = event.getAmount();
        float after = RuneMath.amplifyDamage(before, bonusPercent);
        if (after > before) {
            event.setAmount(after);
        }
    }

    /** Pure threshold helper shared with headless tests (Opener / high-HP first strike). */
    public static boolean isAtOrAboveHealthPercent(
            final float health, final float maxHealth, final double thresholdPercent) {
        if (Float.isNaN(health) || Float.isNaN(maxHealth) || maxHealth <= 0.0F || health <= 0.0F) {
            return false;
        }
        double clamped = RuneMath.clampPercent(thresholdPercent);
        return (double) health + 1.0E-4D >= (double) maxHealth * (clamped / 100.0D);
    }
}
