package com.hardysaint.skylla.rune;

/**
 * Distinct gameplay mechanics implemented by built-in rune families.
 *
 * <p>Pure metadata only (no client or server hooks): tells the UI and loadout resolver how a rune
 * triggers, whether projectiles are allowed by default, and which live-status readouts apply.</p>
 */
public enum RuneMechanic {
    LIFESTEAL(Trigger.ON_HIT, true, LiveKind.NONE),
    RENEWAL(Trigger.PASSIVE, false, LiveKind.NONE),
    REAPER(Trigger.ON_KILL, true, LiveKind.SURGE),
    SHURA(Trigger.ON_KILL, true, LiveKind.NONE),
    SOULBOLT(Trigger.ON_HIT, true, LiveKind.COOLDOWN),
    UNDYING(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN),
    EXECUTION(Trigger.ON_HIT, false, LiveKind.NONE),
    BLOODRUSH(Trigger.ON_KILL, true, LiveKind.SURGE),
    BERSERKER(Trigger.ON_HIT, true, LiveKind.STANCE),
    STONEGUARD(Trigger.ON_DAMAGED, false, LiveKind.NONE),
    AEGIS(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN),
    THORNS(Trigger.ON_DAMAGED, false, LiveKind.NONE),
    TEMPEST(Trigger.ON_HIT, false, LiveKind.COOLDOWN),
    FROSTBITE(Trigger.ON_HIT, true, LiveKind.NONE),
    SUNDER(Trigger.ON_HIT, false, LiveKind.COOLDOWN),
    VENOM(Trigger.ON_HIT, true, LiveKind.NONE),
    WITHER(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN),
    BLIGHT(Trigger.ON_HIT, true, LiveKind.NONE),
    DEADEYE(Trigger.ON_PROJECTILE, true, LiveKind.NONE),
    FRENZY(Trigger.ON_HIT, false, LiveKind.COOLDOWN_AND_SURGE),
    TAILWIND(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN_AND_SURGE),
    OPENER(Trigger.ON_HIT, true, LiveKind.NONE),
    SPELLBLADE(Trigger.ON_HIT, false, LiveKind.NONE),
    COLOSSUS(Trigger.PASSIVE, false, LiveKind.NONE),
    // v0.3.0 — Ember: burning synergy, wildfire spread, low-health flame rebirth ward.
    CINDERWAKE(Trigger.ON_HIT, true, LiveKind.NONE),
    WILDFIRE(Trigger.ON_HIT, false, LiveKind.COOLDOWN),
    PHOENIX(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN_AND_SURGE),
    // v0.3.0 — Chronos: attacker time-dilation, bounded post-hit rewind, melee momentum stacks.
    TIMEWARP(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN_AND_SURGE),
    REWIND(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN),
    TEMPO(Trigger.ON_HIT, false, LiveKind.SURGE),
    // v0.3.0 — Void: gravity well pull, anti-projectile veil, kill-detonation eclipse.
    SINGULARITY(Trigger.ON_HIT, false, LiveKind.COOLDOWN),
    NULLVEIL(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN),
    ECLIPSE(Trigger.ON_KILL, true, LiveKind.COOLDOWN),
    // v0.3.0 — Tide: anti-titan %max-HP strike, melee undertow repulse, debuff-purifying spring.
    LEVIATHAN(Trigger.ON_HIT, true, LiveKind.COOLDOWN),
    UNDERTOW(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN_AND_SURGE),
    SPRINGTIDE(Trigger.ON_DAMAGED, false, LiveKind.COOLDOWN_AND_SURGE);

    public enum Trigger {
        ON_HIT,
        ON_PROJECTILE,
        ON_KILL,
        ON_DAMAGED,
        PASSIVE
    }

    public enum LiveKind {
        NONE,
        COOLDOWN,
        SURGE,
        COOLDOWN_AND_SURGE,
        STANCE;

        public boolean hasCooldown() {
            return this == COOLDOWN || this == COOLDOWN_AND_SURGE;
        }

        public boolean hasSurge() {
            return this == SURGE || this == COOLDOWN_AND_SURGE;
        }
    }

    private final Trigger trigger;
    private final boolean defaultAllowProjectiles;
    private final LiveKind liveKind;

    RuneMechanic(final Trigger trigger, final boolean defaultAllowProjectiles, final LiveKind liveKind) {
        this.trigger = trigger;
        this.defaultAllowProjectiles = defaultAllowProjectiles;
        this.liveKind = liveKind;
    }

    public Trigger trigger() {
        return trigger;
    }

    public boolean defaultAllowProjectiles() {
        return defaultAllowProjectiles;
    }

    public LiveKind liveKind() {
        return liveKind;
    }

    public boolean isOffensive() {
        return trigger == Trigger.ON_HIT || trigger == Trigger.ON_PROJECTILE || trigger == Trigger.ON_KILL;
    }

    /** Projectile-only runes (Deadeye) never apply to direct melee hits. */
    public boolean requiresProjectile() {
        return trigger == Trigger.ON_PROJECTILE;
    }
}
