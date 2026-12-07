package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pure, config-free catalog of the 24 built-in rune families and all 120 leveled rune specifications
 * (24 families × 5 levels). Shared by server combat/config, client display fallbacks, tree layout, and
 * headless GameTests.
 *
 * <p>ID convention: level I keeps the clean base ID ({@code skylla:lifesteal}) so v0.2.0 datapacks and
 * profiles resolve naturally; levels II–V append {@code _2}..{@code _5} ({@code skylla:lifesteal_5}).</p>
 */
public final class RuneCatalog {
    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V"};

    private static final Map<ResourceLocation, RuneFamily> FAMILIES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, RuneFamily> FAMILY_BY_RUNE = new LinkedHashMap<>();
    private static final Map<ResourceLocation, Integer> LEVEL_BY_RUNE = new LinkedHashMap<>();

    /** v0.2.0 (schema 1) rune ID -> leveled rune ID whose default numbers match v0.2.0 power exactly. */
    private static final Map<ResourceLocation, ResourceLocation> LEGACY_V1_UPGRADES = Map.of(
            Skylla.id("stoneguard"), Skylla.id("stoneguard_2"),
            Skylla.id("execution"), Skylla.id("execution_2"),
            Skylla.id("bloodrush"), Skylla.id("bloodrush_3"),
            Skylla.id("aegis"), Skylla.id("aegis_3"),
            Skylla.id("shura"), Skylla.id("shura_5"));

    static {
        // ---- Vitality: sustain, regeneration, and kill-shielding ----
        register("lifesteal", RuneCategories.VITALITY, RuneMechanic.LIFESTEAL, 0xE05360, 500L, 1, List.of(
                spec(1, 0.5D),
                spec(2, 1.0D),
                spec(3, 2.0D),
                spec(4, 3.5D),
                spec(5, 5.0D)));
        register("renewal", RuneCategories.VITALITY, RuneMechanic.RENEWAL, 0x7EE081, 650L, 0, List.of(
                new RuneLevelSpec(1, 0.5D, 6.0D, 0, 160L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 0.75D, 6.0D, 0, 140L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 1.0D, 5.0D, 0, 120L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 1.5D, 5.0D, 0, 100L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 2.0D, 4.0D, 0, 80L, -1, -1, 0, 0)));
        register("reaper", RuneCategories.VITALITY, RuneMechanic.REAPER, 0xF28BA0, 900L, 2, List.of(
                new RuneLevelSpec(1, 2.0D, 6.0D, 120, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 3.0D, 8.0D, 160, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 4.0D, 10.0D, 200, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 6.0D, 12.0D, 240, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 8.0D, 16.0D, 300, 0L, -1, -1, 0, 0)));

        // ---- Soul: burst recovery, spectral bolts, and clutch survival ----
        register("shura", RuneCategories.SOUL, RuneMechanic.SHURA, 0xB36BFF, 1500L, 0, List.of(
                new RuneLevelSpec(1, 20.0D, 4.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 30.0D, 3.5D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 45.0D, 3.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 65.0D, 2.5D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 100.0D, 2.0D, 0, 0L, -1, -1, 0, 0)));
        register("soulbolt", RuneCategories.SOUL, RuneMechanic.SOULBOLT, 0x9D7BFF, 1400L, 1, List.of(
                new RuneLevelSpec(1, 3.0D, 0.0D, 0, 180L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 5.0D, 0.0D, 0, 160L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 7.0D, 0.0D, 0, 140L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 10.0D, 0.0D, 0, 120L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 14.0D, 0.0D, 0, 100L, -1, -1, 0, 0)));
        register("undying", RuneCategories.SOUL, RuneMechanic.UNDYING, 0xE7B8FF, 2200L, 2, List.of(
                new RuneLevelSpec(1, 2.0D, 0.0D, 40, 6000L, 1, -1, 0, 0),
                new RuneLevelSpec(2, 4.0D, 0.0D, 50, 5400L, 1, -1, 0, 0),
                new RuneLevelSpec(3, 6.0D, 0.0D, 60, 4800L, 1, -1, 0, 0),
                new RuneLevelSpec(4, 8.0D, 0.0D, 70, 4200L, 2, -1, 0, 0),
                new RuneLevelSpec(5, 12.0D, 0.0D, 80, 3600L, 2, -1, 0, 0)));

        // ---- Fury: finishers, kill surges, and low-health rage ----
        register("execution", RuneCategories.FURY, RuneMechanic.EXECUTION, 0xF0783C, 800L, 2, List.of(
                new RuneLevelSpec(1, 15.0D, 25.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 25.0D, 30.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 35.0D, 35.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 50.0D, 40.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 70.0D, 45.0D, 0, 0L, -1, -1, 0, 0)));
        register("bloodrush", RuneCategories.FURY, RuneMechanic.BLOODRUSH, 0xFF5A36, 1200L, 1, List.of(
                new RuneLevelSpec(1, 0.0D, 0.0D, 60, 0L, 0, 0, 0, 0),
                new RuneLevelSpec(2, 0.0D, 0.0D, 90, 0L, 0, 0, 0, 0),
                new RuneLevelSpec(3, 0.0D, 0.0D, 100, 0L, 1, 0, 0, 0),
                new RuneLevelSpec(4, 0.0D, 0.0D, 120, 0L, 1, 1, 0, 0),
                new RuneLevelSpec(5, 0.0D, 0.0D, 160, 0L, 2, 1, 0, 0)));
        register("berserker", RuneCategories.FURY, RuneMechanic.BERSERKER, 0xFF8A3D, 1100L, 0, List.of(
                new RuneLevelSpec(1, 12.0D, 30.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 20.0D, 35.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 30.0D, 40.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 42.0D, 45.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 60.0D, 50.0D, 0, 0L, -1, -1, 0, 0)));

        // ---- Bulwark: mitigation, heavy-hit barriers, and retaliation ----
        register("stoneguard", RuneCategories.BULWARK, RuneMechanic.STONEGUARD, 0x7FB3C8, 600L, 0, List.of(
                spec(1, 6.0D),
                spec(2, 10.0D),
                spec(3, 14.0D),
                spec(4, 18.0D),
                spec(5, 24.0D)));
        register("aegis", RuneCategories.BULWARK, RuneMechanic.AEGIS, 0xF0D78C, 2200L, 1, List.of(
                new RuneLevelSpec(1, 30.0D, 30.0D, 0, 520L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 40.0D, 28.0D, 0, 460L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 50.0D, 25.0D, 0, 400L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 60.0D, 22.0D, 0, 340L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 75.0D, 20.0D, 0, 280L, -1, -1, 0, 0)));
        register("thorns", RuneCategories.BULWARK, RuneMechanic.THORNS, 0x8FD6B8, 1000L, 2, List.of(
                new RuneLevelSpec(1, 15.0D, 4.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 22.0D, 6.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 30.0D, 8.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 40.0D, 12.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 55.0D, 16.0D, 0, 0L, -1, -1, 0, 0)));

        // ---- Storm: chain lightning, deep frost, and shockwaves ----
        register("tempest", RuneCategories.STORM, RuneMechanic.TEMPEST, 0x7CC7FF, 1300L, 0, List.of(
                new RuneLevelSpec(1, 2.0D, 0.0D, 0, 120L, -1, -1, 4, 4),
                new RuneLevelSpec(2, 3.0D, 0.0D, 0, 110L, -1, -1, 4, 4),
                new RuneLevelSpec(3, 4.5D, 0.0D, 0, 100L, -1, -1, 5, 5),
                new RuneLevelSpec(4, 6.0D, 0.0D, 0, 90L, -1, -1, 5, 5),
                new RuneLevelSpec(5, 8.0D, 0.0D, 0, 80L, -1, -1, 6, 6)));
        register("frostbite", RuneCategories.STORM, RuneMechanic.FROSTBITE, 0xA8E6FF, 950L, 2, List.of(
                new RuneLevelSpec(1, 1.0D, 0.0D, 40, 0L, 0, -1, 0, 0),
                new RuneLevelSpec(2, 1.5D, 0.0D, 60, 0L, 0, -1, 0, 0),
                new RuneLevelSpec(3, 2.0D, 0.0D, 70, 0L, 1, -1, 0, 0),
                new RuneLevelSpec(4, 3.0D, 0.0D, 90, 0L, 1, 0, 0, 0),
                new RuneLevelSpec(5, 4.0D, 0.0D, 120, 0L, 2, 0, 0, 0)));
        register("sunder", RuneCategories.STORM, RuneMechanic.SUNDER, 0x6FA8FF, 1250L, 1, List.of(
                new RuneLevelSpec(1, 2.0D, 0.6D, 0, 100L, -1, -1, 3, 0),
                new RuneLevelSpec(2, 3.0D, 0.7D, 0, 90L, -1, -1, 3, 0),
                new RuneLevelSpec(3, 4.0D, 0.8D, 0, 80L, -1, -1, 4, 0),
                new RuneLevelSpec(4, 6.0D, 0.95D, 0, 70L, -1, -1, 4, 0),
                new RuneLevelSpec(5, 8.0D, 1.1D, 0, 60L, -1, -1, 5, 0)));

        // ---- Venom: stacking toxins, retaliatory wither, and crippling blight ----
        register("venom", RuneCategories.VENOM, RuneMechanic.VENOM, 0x6EE787, 850L, 0, List.of(
                new RuneLevelSpec(1, 2.0D, 0.0D, 60, 0L, 0, -1, 0, 0),
                new RuneLevelSpec(2, 3.0D, 0.0D, 80, 0L, 0, -1, 0, 0),
                new RuneLevelSpec(3, 4.0D, 0.0D, 100, 0L, 1, -1, 0, 0),
                new RuneLevelSpec(4, 6.0D, 0.0D, 120, 0L, 1, -1, 0, 0),
                new RuneLevelSpec(5, 8.0D, 0.0D, 160, 0L, 2, -1, 0, 0)));
        register("wither", RuneCategories.VENOM, RuneMechanic.WITHER, 0x9BC49A, 1350L, 2, List.of(
                new RuneLevelSpec(1, 0.0D, 0.0D, 60, 160L, 0, -1, 0, 0),
                new RuneLevelSpec(2, 0.0D, 0.0D, 80, 140L, 0, -1, 0, 0),
                new RuneLevelSpec(3, 0.0D, 0.0D, 100, 120L, 1, -1, 0, 0),
                new RuneLevelSpec(4, 0.0D, 0.0D, 120, 100L, 1, -1, 0, 0),
                new RuneLevelSpec(5, 0.0D, 0.0D, 140, 80L, 2, -1, 0, 0)));
        register("blight", RuneCategories.VENOM, RuneMechanic.BLIGHT, 0xB7E36B, 750L, 1, List.of(
                new RuneLevelSpec(1, 0.0D, 0.0D, 60, 0L, 0, -1, 0, 0),
                new RuneLevelSpec(2, 0.0D, 0.0D, 80, 0L, 0, -1, 0, 0),
                new RuneLevelSpec(3, 0.0D, 0.0D, 100, 0L, 0, -1, 0, 1),
                new RuneLevelSpec(4, 0.0D, 0.0D, 120, 0L, 1, -1, 0, 1),
                new RuneLevelSpec(5, 0.0D, 0.0D, 160, 0L, 1, -1, 0, 1)));

        // ---- Gale: ranged precision, combo haste, and evasive tailwinds ----
        register("deadeye", RuneCategories.GALE, RuneMechanic.DEADEYE, 0x9EE8E2, 900L, 2, List.of(
                new RuneLevelSpec(1, 15.0D, 0.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 25.0D, 0.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 35.0D, 0.0D, 40, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 50.0D, 0.0D, 60, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 70.0D, 0.0D, 80, 0L, -1, -1, 0, 0)));
        register("frenzy", RuneCategories.GALE, RuneMechanic.FRENZY, 0x7FFFD4, 1000L, 0, List.of(
                new RuneLevelSpec(1, 0.0D, 0.0D, 60, 80L, 0, -1, 0, 0),
                new RuneLevelSpec(2, 0.0D, 0.0D, 80, 70L, 0, -1, 0, 0),
                new RuneLevelSpec(3, 0.0D, 0.0D, 100, 60L, 1, -1, 0, 0),
                new RuneLevelSpec(4, 0.0D, 0.0D, 120, 50L, 1, -1, 0, 0),
                new RuneLevelSpec(5, 0.0D, 0.0D, 160, 40L, 2, 0, 0, 0)));
        register("tailwind", RuneCategories.GALE, RuneMechanic.TAILWIND, 0xB5F5EC, 800L, 1, List.of(
                new RuneLevelSpec(1, 0.0D, 0.0D, 60, 200L, 0, 0, 0, 0),
                new RuneLevelSpec(2, 0.0D, 0.0D, 80, 180L, 1, 0, 0, 0),
                new RuneLevelSpec(3, 0.0D, 0.4D, 100, 160L, 1, 0, 0, 0),
                new RuneLevelSpec(4, 0.0D, 0.55D, 120, 140L, 2, 1, 0, 0),
                new RuneLevelSpec(5, 0.0D, 0.7D, 160, 120L, 3, 1, 0, 0)));

        // ---- Astral: opener bursts, armor-piercing spellblades, and titanic vitality ----
        register("opener", RuneCategories.ASTRAL, RuneMechanic.OPENER, 0xF49AC2, 950L, 0, List.of(
                new RuneLevelSpec(1, 20.0D, 80.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 30.0D, 85.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 45.0D, 90.0D, 40, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 65.0D, 90.0D, 60, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 90.0D, 95.0D, 80, 0L, -1, -1, 0, 0)));
        register("spellblade", RuneCategories.ASTRAL, RuneMechanic.SPELLBLADE, 0xD8B4FE, 1150L, 1, List.of(
                new RuneLevelSpec(1, 1.0D, 12.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 1.5D, 18.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 2.0D, 25.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 3.0D, 35.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 4.0D, 50.0D, 0, 0L, -1, -1, 0, 0)));
        register("colossus", RuneCategories.ASTRAL, RuneMechanic.COLOSSUS, 0xFBCFE8, 1600L, 2, List.of(
                new RuneLevelSpec(1, 2.0D, 0.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(2, 4.0D, 0.0D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(3, 6.0D, 0.15D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(4, 8.0D, 0.25D, 0, 0L, -1, -1, 0, 0),
                new RuneLevelSpec(5, 10.0D, 0.40D, 0, 0L, -1, -1, 0, 0)));
    }

    private RuneCatalog() {
    }

    private static RuneLevelSpec spec(final int level, final double power) {
        return new RuneLevelSpec(level, power, 0.0D, 0, 0L, -1, -1, 0, 0);
    }

    private static void register(
            final String path,
            final RuneCategory category,
            final RuneMechanic mechanic,
            final int accent,
            final long basePrice,
            final int branchIndex,
            final List<RuneLevelSpec> levels) {
        ResourceLocation familyId = Skylla.id(path);
        RuneFamily family = new RuneFamily(familyId, category, mechanic, accent, basePrice, branchIndex, levels);
        FAMILIES.put(familyId, family);
        for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
            ResourceLocation runeId = runeId(familyId, lvl);
            FAMILY_BY_RUNE.put(runeId, family);
            LEVEL_BY_RUNE.put(runeId, lvl);
        }
    }

    public static List<RuneFamily> families() {
        return List.copyOf(FAMILIES.values());
    }

    public static int familyCount() {
        return FAMILIES.size();
    }

    public static int runeCount() {
        return FAMILY_BY_RUNE.size();
    }

    public static Optional<RuneFamily> family(final ResourceLocation familyId) {
        return Optional.ofNullable(familyId == null ? null : FAMILIES.get(familyId));
    }

    public static Optional<RuneFamily> familyOfRune(final ResourceLocation runeId) {
        return Optional.ofNullable(runeId == null ? null : FAMILY_BY_RUNE.get(runeId));
    }

    public static Optional<RuneLevelSpec> defaultSpec(final ResourceLocation runeId) {
        RuneFamily family = FAMILY_BY_RUNE.get(runeId);
        Integer level = LEVEL_BY_RUNE.get(runeId);
        return family != null && level != null ? Optional.of(family.spec(level)) : Optional.empty();
    }

    public static int levelOf(final ResourceLocation runeId) {
        return LEVEL_BY_RUNE.getOrDefault(runeId, 0);
    }

    /** Activation-group key: leveled runes share their family ID; unknown external runes use their own ID. */
    public static ResourceLocation familyKeyOf(final ResourceLocation runeId) {
        if (runeId == null) {
            return Skylla.id("unknown");
        }
        RuneFamily family = FAMILY_BY_RUNE.get(runeId);
        return family != null ? family.id() : runeId;
    }

    public static ResourceLocation runeId(final ResourceLocation familyId, final int level) {
        int clamped = Math.max(1, Math.min(RuneLevelSpec.MAX_LEVEL, level));
        if (clamped == 1) {
            return familyId;
        }
        return ResourceLocation.fromNamespaceAndPath(familyId.getNamespace(), familyId.getPath() + "_" + clamped);
    }

    public static List<ResourceLocation> runeIdsInCategory(final ResourceLocation categoryId) {
        List<ResourceLocation> out = new ArrayList<>();
        for (RuneFamily family : FAMILIES.values()) {
            if (family.category().id().equals(categoryId)) {
                for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
                    out.add(runeId(family.id(), lvl));
                }
            }
        }
        return List.copyOf(out);
    }

    public static String roman(final int level) {
        return ROMAN[Math.max(0, Math.min(ROMAN.length - 1, level))];
    }

    public static Map<ResourceLocation, ResourceLocation> legacyV1Upgrades() {
        return Collections.unmodifiableMap(LEGACY_V1_UPGRADES);
    }

    @Nullable
    public static ResourceLocation upgradeLegacyV1(final ResourceLocation legacyId) {
        return LEGACY_V1_UPGRADES.get(legacyId);
    }
}
