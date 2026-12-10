package com.hardysaint.skylla.rune.ability;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * The damage facts a rune ability is allowed to act on, decoupled from the loader's event object.
 *
 * <p>Forge hands abilities a {@code LivingDamageEvent}; Fabric fires its own callback. The abilities
 * only ever read three things — the amount, its mutability, and the source — so the shared core takes
 * this instead, and each loader builds one from whatever it received.</p>
 *
 * <p>Kills carry no event data at all, so {@link #onValidKill} takes the victim directly rather than a
 * wrapper. That is why this type is damage-only and why nothing here is optional.</p>
 *
 * <p>Mutability matters: {@link #setAmount} must write through to the real event, because a rune that
 * "amplifies damage" has to change the hit that is already being resolved, not a copy of it.</p>
 */
public final class DamageContext {
    /** Reads and writes the live damage amount on whatever the loader called us with. */
    public interface Amount {
        float get();

        void set(float value);
    }

    private final Amount amount;
    private final DamageSource source;
    private final LivingEntity victim;
    private final boolean mutable;

    public DamageContext(final Amount amount, final DamageSource source, final LivingEntity victim) {
        this(amount, source, victim, true);
    }

    /**
     * @param mutable whether {@link #setAmount} changes the hit being resolved. Forge's damage event owns
     *                the amount, so it is mutable. Fabric's pre-damage callback receives it by value and is
     *                read-only; saying so here keeps that difference visible to the rune code instead of
     *                letting a write vanish silently.
     */
    public DamageContext(final Amount amount, final DamageSource source, final LivingEntity victim,
                         final boolean mutable) {
        this.amount = amount;
        this.source = source;
        this.victim = victim;
        this.mutable = mutable;
    }

    /** Whether a write to {@link #setAmount} affects the hit, or is only a local calculation. */
    public boolean mutable() {
        return mutable;
    }

    /** The damage about to be applied. Writes go straight through to the underlying event. */
    public float amount() {
        return amount.get();
    }

    /** Replaces the damage about to be applied. */
    public void setAmount(final float value) {
        amount.set(value);
    }

    /** Who/what caused this damage, including the direct entity and the responsible entity. */
    public DamageSource source() {
        return source;
    }

    /** The entity taking the damage. */
    public LivingEntity victim() {
        return victim;
    }
}
