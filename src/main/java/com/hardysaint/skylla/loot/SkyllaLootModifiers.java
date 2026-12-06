package com.hardysaint.skylla.loot;

import com.hardysaint.skylla.Skylla;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Deferred global loot modifier serializer registration. */
public final class SkyllaLootModifiers {
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Skylla.MOD_ID);

    public static final RegistryObject<Codec<SealedRuneLootModifier>> SEALED_RUNE_LOOT =
            SERIALIZERS.register("sealed_rune_loot", () -> SealedRuneLootModifier.CODEC);

    private SkyllaLootModifiers() {
    }

    public static void register(final IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }
}
