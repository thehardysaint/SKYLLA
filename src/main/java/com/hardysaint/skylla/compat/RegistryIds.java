package com.hardysaint.skylla.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Registry id lookup in one place.
 *
 * <p>Forge code spells this {@code ForgeRegistries.ITEMS.getKey(item)}; Fabric has no such class. But
 * {@link BuiltInRegistries#ITEM} is <em>vanilla</em> — it exists in 1.20.1 on every loader and is exactly
 * what Forge's wrapper delegates to, so the shared core can use it directly and neither loader needs a
 * shim. That is why the economy's item valuation (600+ lines, one registry call in five places) ships as
 * shared code instead of three copies.</p>
 */
public final class RegistryIds {
    private RegistryIds() {
    }

    /** The registry id of {@code stack}'s item, or the empty id for an empty stack. */
    public static ResourceLocation of(final ItemStack stack) {
        return stack == null ? empty() : of(stack.getItem());
    }

    /** The registry id of {@code item}, or the empty id when it is not registered. */
    public static ResourceLocation of(final Item item) {
        if (item == null) {
            return empty();
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return id != null ? id : empty();
    }

    /** Every registered item id, in registry order. */
    public static java.util.Set<ResourceLocation> all() {
        return BuiltInRegistries.ITEM.keySet();
    }

    /** The registry id of {@code type}, or {@code skylla:unknown} when it is not registered. */
    /**
     * Whether an entity type id exists in this loader's registry.
     *
     * <p>Datapack rules name entities by id, and an id that resolves on Forge must resolve on Fabric.
     * The registries are the same content under two APIs, so the lookup is shared and each loader's
     * difference stays in one place.</p>
     */
    public static boolean entityTypeExists(final ResourceLocation id) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id);
    }

    /** Whether an item id exists in this loader's registry. See {@link #entityTypeExists}. */
    public static boolean itemExists(final ResourceLocation id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id);
    }

    public static ResourceLocation of(final net.minecraft.world.entity.EntityType<?> type) {
        if (type == null) {
            return new ResourceLocation("skylla", "unknown");
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return id != null ? id : new ResourceLocation("skylla", "unknown");
    }

    private static ResourceLocation empty() {
        return new ResourceLocation("minecraft", "air");
    }
}
