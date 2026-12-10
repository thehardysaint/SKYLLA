package com.hardysaint.skylla.item;

import com.hardysaint.skylla.Skylla;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Forge item registration. The item itself is built by the shared {@link SkyllaItems}; this class only
 * publishes it to Forge's registry and hands the instance back to shared code.
 */
public final class ForgeItemRegistration {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, Skylla.MOD_ID);

    public static final RegistryObject<SealedRuneItem> SEALED_RUNE =
            ITEMS.register("sealed_rune", SkyllaItems::createSealedRune);

    private ForgeItemRegistration() {
    }

    public static void register(final IEventBus modBus) {
        ITEMS.register(modBus);
        // Shared code stamps tome stacks, so it needs the instance rather than Forge's lazy wrapper.
        SkyllaItems.publishSealedRune(SEALED_RUNE.get());
    }
}
