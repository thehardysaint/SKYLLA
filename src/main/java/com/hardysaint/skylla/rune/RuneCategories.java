package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Registry of implemented rune categories. Future categories can be registered without modifying
 * existing runes or UI code.
 */
public final class RuneCategories {
    private static final Map<ResourceLocation, RuneCategory> CATEGORIES = new LinkedHashMap<>();

    public static final RuneCategory VITALITY = register(new RuneCategory(Skylla.id("vitality"), 0xD95763, 10));
    public static final RuneCategory SOUL = register(new RuneCategory(Skylla.id("soul"), 0xA97BFF, 20));
    public static final RuneCategory FURY = register(new RuneCategory(Skylla.id("fury"), 0xF0783C, 30));
    public static final RuneCategory BULWARK = register(new RuneCategory(Skylla.id("bulwark"), 0x6FB7D6, 40));
    public static final RuneCategory STORM = register(new RuneCategory(Skylla.id("storm"), 0x7CC7FF, 50));
    public static final RuneCategory VENOM = register(new RuneCategory(Skylla.id("venom"), 0x7CE38B, 60));
    public static final RuneCategory GALE = register(new RuneCategory(Skylla.id("gale"), 0x9EE8E2, 70));
    public static final RuneCategory ASTRAL = register(new RuneCategory(Skylla.id("astral"), 0xF49AC2, 80));
    public static final RuneCategory EMBER = register(new RuneCategory(Skylla.id("ember"), 0xFF7847, 90));
    public static final RuneCategory CHRONOS = register(new RuneCategory(Skylla.id("chronos"), 0xC8B8FF, 100));
    public static final RuneCategory VOID = register(new RuneCategory(Skylla.id("void"), 0x8B6CFF, 110));
    public static final RuneCategory TIDE = register(new RuneCategory(Skylla.id("tide"), 0x4FD1C5, 120));

    private RuneCategories() {
    }

    public static synchronized RuneCategory register(final RuneCategory category) {
        ResourceLocation id = category.id();
        RuneCategory existing = CATEGORIES.get(id);
        if (existing != null) {
            if (!existing.equals(category)) {
                throw new IllegalArgumentException("Conflicting rune category registration for " + id);
            }
            return existing;
        }
        CATEGORIES.put(id, category);
        return category;
    }

    public static synchronized Optional<RuneCategory> get(final ResourceLocation id) {
        return Optional.ofNullable(CATEGORIES.get(id));
    }

    public static synchronized List<RuneCategory> all() {
        return CATEGORIES.values().stream()
                .sorted(Comparator.comparingInt(RuneCategory::sortOrder).thenComparing(c -> c.id().toString()))
                .toList();
    }

    public static synchronized Collection<RuneCategory> values() {
        return Collections.unmodifiableCollection(CATEGORIES.values());
    }
}
