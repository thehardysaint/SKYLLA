package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.rune.ability.RuneAbility;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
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
 *
 * <h2>Reads do not take a lock</h2>
 *
 * <p>Registration happens once, during bootstrap, but lookups run inside every combat hit, every kill and
 * every passive tick. The old pre-shaded {@code synchronized} the whole class for each of those, so all
 * players on a server serialised on one monitor to look up a rune they had already loaded. This class is
 * now copy-on-write: writers mutate the inserter's map while holding {@code AUTHORITY} and then publish an
 * immutable view, and readers only ever touch the {@code volatile} published fields.</p>
 *
 * <p>{@link #byId} additionally drops the per-call {@link Optional} allocation that a {@code get()}
 * wrapper would add to those loops; {@link #get} stays for callers that want it.</p>
 */
public final class RuneRegistry {
    private static final Object AUTHORITY = new Object();

    /** Guarded by {@link #AUTHORITY}; never read outside synchronized code. */
    private static final Map<ResourceLocation, RuneDefinition> RUNES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, RuneAbility> ABILITIES = new LinkedHashMap<>();

    /** Published views. Replaced wholesale on write, so a reader never observes a half-built map. */
    private static volatile Map<ResourceLocation, RuneDefinition> RUNE_VIEW = Map.of();
    private static volatile List<RuneDefinition> DISPLAY_VIEW = List.of();
    private static volatile List<RuneAbility> ABILITY_VIEW = List.of();

    /** Category -> family -> level I..V so every lineage reads as a contiguous progression in lists. */
    private static final Comparator<RuneDefinition> DISPLAY_ORDER = Comparator
            .comparingInt((RuneDefinition def) -> def.category().sortOrder())
            .thenComparing(def -> def.category().id().toString())
            .thenComparing(def -> def.familyId().toString())
            .thenComparingInt(RuneDefinition::level)
            .thenComparing(def -> def.id().toString());

    private RuneRegistry() {
    }

    public static RuneDefinition register(final RuneDefinition definition) {
        ResourceLocation id = definition.id();
        synchronized (AUTHORITY) {
            if (RUNES.containsKey(id)) {
                throw new IllegalArgumentException("Duplicate rune registration: " + id);
            }
            if (RuneCategories.get(definition.category().id()).isEmpty()) {
                throw new IllegalArgumentException(
                        "Rune " + id + " references unregistered category " + definition.category().id());
            }
            RUNES.put(id, definition);
            if (definition.ability() != null) {
                ABILITIES.put(id, definition.ability());
            }
            // Sorted once per registration instead of once per RuneRegistry.all() call, which the
            // inventory event, the skill-tree screen and the network sync each do on a warm path.
            List<RuneDefinition> sorted = new ArrayList<>(RUNES.values());
            sorted.sort(DISPLAY_ORDER);
            DISPLAY_VIEW = List.copyOf(sorted);
            RUNE_VIEW = Map.copyOf(RUNES);
            ABILITY_VIEW = List.copyOf(ABILITIES.values());
        }
        return definition;
    }

    /** Lock-free lookup for the hot path: combat, kills, passive ticks. {@code null} when absent. */
    public static RuneDefinition byId(final ResourceLocation id) {
        return id == null ? null : RUNE_VIEW.get(id);
    }

    public static Optional<RuneDefinition> get(final ResourceLocation id) {
        return Optional.ofNullable(byId(id));
    }

    public static boolean contains(final ResourceLocation id) {
        return id != null && RUNE_VIEW.containsKey(id);
    }

    /** Already in display order; safe to share, never copy on the caller's side. */
    public static Collection<RuneAbility> abilities() {
        return ABILITY_VIEW;
    }

    /** Already in display order; safe to share, never copy on the caller's side. */
    public static List<RuneDefinition> all() {
        return DISPLAY_VIEW;
    }

    public static List<RuneDefinition> byCategory(final ResourceLocation categoryId) {
        List<RuneDefinition> matched = new ArrayList<>();
        for (RuneDefinition def : DISPLAY_VIEW) {
            if (def.category().id().equals(categoryId)) {
                matched.add(def);
            }
        }
        return matched;
    }

    public static List<RuneDefinition> byFamily(final ResourceLocation familyId) {
        if (familyId == null) {
            return List.of();
        }
        List<RuneDefinition> matched = new ArrayList<>();
        for (RuneDefinition def : DISPLAY_VIEW) {
            if (def.familyId().equals(familyId)) {
                matched.add(def);
            }
        }
        // Display order sorts by category first, which for a family is constant, so the remaining order
        // is already family -> level. Sorting here would be a second pass for no gain.
        return matched;
    }

    public static int size() {
        return RUNE_VIEW.size();
    }
}
