package com.hardysaint.skylla.item;

import com.hardysaint.skylla.Skylla;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Deferred item registrations for SKYLLA. */
public final class SkyllaItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, Skylla.MOD_ID);

    public static final RegistryObject<SealedRuneItem> SEALED_RUNE = ITEMS.register("sealed_rune",
            () -> new SealedRuneItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE)));

    private SkyllaItems() {
    }

    public static void register(final IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
