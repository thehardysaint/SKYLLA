package com.hardysaint.skylla.item;

import com.hardysaint.skylla.Skylla;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/**
 * Fabric item registration.
 *
 * <p>Fabric has no deferred registry: items are registered into {@code BuiltInRegistries.ITEM} during
 * initialisation, and the instance is available immediately. That is the opposite of Forge, where a
 * {@code RegistryObject} cannot be resolved inside the constructor — hence the two implementations despite
 * the item itself being built by the shared {@link SkyllaItems}.</p>
 */
public final class FabricItemRegistration {
    private FabricItemRegistration() {
    }

    /** Registers the sealed rune tome and hands the finished instance to shared code. */
    public static void register() {
        SealedRuneItem sealedRune = SkyllaItems.createSealedRune();
        Registry.register(BuiltInRegistries.ITEM, Skylla.id("sealed_rune"), sealedRune);
        SkyllaItems.publishSealedRune(sealedRune);
    }
}
