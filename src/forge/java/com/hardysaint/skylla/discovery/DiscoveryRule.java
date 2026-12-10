package com.hardysaint.skylla.discovery;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Objects;
import java.util.Set;

/**
 * Data-driven rule mapping a gameplay event (entity kill or advancement) to a rune unlock.
 * Loaded from {@code data/<namespace>/skylla/discovery/*.json}.
 */
public record DiscoveryRule(
        ResourceLocation id,
        DiscoverySource source,
        ResourceLocation runeId,
        Set<ResourceLocation> entityIds,
        ResourceLocation entityTag,
        ResourceLocation advancementId,
        double chanceFraction
) {
    public DiscoveryRule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(runeId, "runeId");
        entityIds = Set.copyOf(entityIds);
        if (Double.isNaN(chanceFraction) || chanceFraction < 0.0D || chanceFraction > 1.0D) {
            throw new IllegalArgumentException("chanceFraction must be within [0, 1] for " + id);
        }
    }

    public boolean matchesKill(final EntityType<?> entityType) {
        if (source != DiscoverySource.ENTITY_KILL) {
            return false;
        }
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(entityType);
        if (typeId != null && entityIds.contains(typeId)) {
            return true;
        }
        return entityTag != null && entityType.is(TagKey.create(Registries.ENTITY_TYPE, entityTag));
    }

    public boolean matchesAdvancement(final ResourceLocation earnedAdvancementId) {
        return source == DiscoverySource.ADVANCEMENT
                && advancementId != null
                && advancementId.equals(earnedAdvancementId);
    }
}
