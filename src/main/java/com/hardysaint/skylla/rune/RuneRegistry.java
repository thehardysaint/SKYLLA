package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.rune.ability.RuneAbility;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Central registry of implemented runes and their attached abilities.
 *
 * <p>Adding a new rune only requires registering its {@link RuneCategory} (if new) and a
 * {@link RuneDefinition} with an optional {@link RuneAbility}. Ownership, persistence, networking,
 * commands, store listings, and collection UI read from this registry automatically.</p>
 */
public final class RuneRegistry {
    private static final Map<ResourceLocation, RuneDefinition> RUNES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, RuneAbility> ABILITIES = new LinkedHashMap<>();

    /** Category -> family -> level I..V so every lineage reads as a contiguous progression in lists. */
    private static final Comparator<RuneDefinition> DISPLAY_ORDER = Comparator
            .comparingInt((RuneDefinition def) -> def.category().sortOrder())
            .thenComparing(def -> def.category().id().toString())
            .thenComparing(def -> def.familyId().toString())
            .thenComparingInt(RuneDefinition::level)
            .thenComparing(def -> def.id().toString());

    private RuneRegistry() {
    }

    public static synchronized RuneDefinition register(final RuneDefinition definition) {
        ResourceLocation id = definition.id();
        if (RUNES.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate rune registration: " + id);
        }
        if (RuneCategories.get(definition.category().id()).isEmpty()) {
            throw new IllegalArgumentException("Rune " + id + " references unregistered category " + definition.category().id());
        }
        RUNES.put(id, definition);
        if (definition.ability() != null) {
            ABILITIES.put(id, definition.ability());
        }
        return definition;
    }

    public static synchronized Optional<RuneDefinition> get(final ResourceLocation id) {
        return id == null ? Optional.empty() : Optional.ofNullable(RUNES.get(id));
    }

    public static synchronized boolean contains(final ResourceLocation id) {
        return id != null && RUNES.containsKey(id);
    }

    public static synchronized Collection<RuneAbility> abilities() {
        return List.copyOf(ABILITIES.values());
    }

    public static synchronized List<RuneDefinition> all() {
        return RUNES.values().stream().sorted(DISPLAY_ORDER).toList();
    }

    public static synchronized List<RuneDefinition> byCategory(final ResourceLocation categoryId) {
        return RUNES.values().stream()
                .filter(def -> def.category().id().equals(categoryId))
                .sorted(DISPLAY_ORDER)
                .toList();
    }

    public static synchronized List<RuneDefinition> byFamily(final ResourceLocation familyId) {
        if (familyId == null) {
            return List.of();
        }
        return RUNES.values().stream()
                .filter(def -> def.familyId().equals(familyId))
                .sorted(Comparator.comparingInt(RuneDefinition::level).thenComparing(def -> def.id().toString()))
                .toList();
    }

    public static synchronized int size() {
        return RUNES.size();
    }
}
