package com.hardysaint.skylla.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

/**
 * SKYLLA's item definitions.
 *
 * <p>Item <em>registration</em> is the most loader-specific thing in the mod — Forge uses a
 * {@code DeferredRegister} and hands out {@code RegistryObject}, Fabric registers into
 * {@code BuiltInRegistries.ITEM} directly — so each loader registers the item itself. What shared code
 * needs is only the <em>instance</em>, which it uses for statistics and for stamping tome stacks.</p>
 *
 * <p>So this class owns the construction (properties, stack size, rarity) and exposes the finished
 * {@link Item}; the loader registration classes call {@link #createSealedRune()} exactly once and publish
 * the result with {@link #publishSealedRune}. Keeping construction here means the two loaders cannot ship
 * subtly different tome stacks.</p>
 */
public final class SkyllaItems {
    /** Maximum stack size of a sealed rune tome; the salvage and lore paths assume this value. */
    public static final int SEALED_RUNE_MAX_STACK = 16;

    private static volatile SealedRuneItem sealedRune;

    private SkyllaItems() {
    }

    /**
     * Builds the sealed rune tome. Called once by the loader's registration step, before any world loads.
     */
    public static SealedRuneItem createSealedRune() {
        return new SealedRuneItem(new Item.Properties()
                .stacksTo(SEALED_RUNE_MAX_STACK)
                .rarity(Rarity.RARE));
    }

    /** Called by the loader once its registry has accepted the item. */
    public static void publishSealedRune(final SealedRuneItem item) {
        sealedRune = item;
    }

    /**
     * The registered sealed rune tome.
     *
     * @throws IllegalStateException if called before the loader registered its items, which would mean a
     *                               bootstrap-ordering bug rather than a missing item
     */
    public static SealedRuneItem sealedRune() {
        SealedRuneItem item = sealedRune;
        if (item == null) {
            throw new IllegalStateException("SKYLLA items were used before registration completed");
        }
        return item;
    }
}
