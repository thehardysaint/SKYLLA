package com.hardysaint.skylla.loot;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.chest.ChestTier;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Loads datapack Sealed Rune world-loot rules from {@code data/<namespace>/skylla/loot/*.json}.
 *
 * <pre>{@code
 * {
 *   "enabled": true,
 *   "loot_tables": ["minecraft:chests/simple_dungeon"],
 *   "loot_table_prefix": "minecraft:chests/village/",
 *   "chance_percent": 8.0,
 *   "count": 1,
 *   "runes": { "skylla:stoneguard": 40, "skylla:execution": 35, "skylla:lifesteal": 25 }
 * }
 * }</pre>
 */
public final class RuneLootReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public RuneLootReloadListener() {
        super(GSON, "skylla/loot");
    }

    @Override
    protected void apply(
            final Map<ResourceLocation, JsonElement> resources,
            final ResourceManager resourceManager,
            final ProfilerFiller profiler) {
        Map<ResourceLocation, RuneLootRule> parsed = new LinkedHashMap<>();
        resources.forEach((id, element) -> {
            try {
                JsonObject obj = GsonHelper.convertToJsonObject(element, "rune loot rule");
                boolean enabled = !obj.has("enabled") || GsonHelper.getAsBoolean(obj, "enabled");

                Set<ResourceLocation> tables = new LinkedHashSet<>();
                if (obj.has("loot_table")) {
                    tables.add(PlatformCompat.parse(GsonHelper.getAsString(obj, "loot_table")));
                }
                if (obj.has("loot_tables")) {
                    JsonArray array = GsonHelper.getAsJsonArray(obj, "loot_tables");
                    for (JsonElement entry : array) {
                        tables.add(PlatformCompat.parse(GsonHelper.convertToString(entry, "loot_table")));
                    }
                }
                String prefix = obj.has("loot_table_prefix")
                        ? GsonHelper.getAsString(obj, "loot_table_prefix").trim()
                        : null;

                double chancePercent = obj.has("chance_percent")
                        ? GsonHelper.getAsDouble(obj, "chance_percent") : 10.0D;
                if (Double.isNaN(chancePercent) || chancePercent < 0.0D || chancePercent > 100.0D) {
                    throw new IllegalArgumentException("chance_percent must be in [0, 100]");
                }

                int minCount = 1;
                int maxCount = 1;
                if (obj.has("count")) {
                    minCount = maxCount = GsonHelper.getAsInt(obj, "count");
                }
                if (obj.has("min_count")) {
                    minCount = GsonHelper.getAsInt(obj, "min_count");
                }
                if (obj.has("max_count")) {
                    maxCount = GsonHelper.getAsInt(obj, "max_count");
                }

                JsonObject runes = GsonHelper.getAsJsonObject(obj, "runes");
                Map<ResourceLocation, Integer> weights = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> entry : runes.entrySet()) {
                    ResourceLocation runeId = ResourceLocation.tryParse(entry.getKey());
                    long rawWeight = GsonHelper.convertToLong(entry.getValue(), entry.getKey());
                    if (rawWeight < 0L || rawWeight > ChestTier.MAX_WEIGHT) {
                        throw new IllegalArgumentException("Weight '" + entry.getKey() + "' must be in [0, "
                                + ChestTier.MAX_WEIGHT + "]");
                    }
                    if (runeId == null || !RuneRegistry.contains(runeId)) {
                        Skylla.LOGGER.warn("Loot rule {} references unknown rune {}; skipping entry", id, entry.getKey());
                        continue;
                    }
                    if (rawWeight > 0L) {
                        weights.put(runeId, (int) rawWeight);
                    }
                }

                parsed.put(id, new RuneLootRule(
                        id, enabled, tables, prefix, chancePercent / 100.0D, minCount, maxCount, weights));
            } catch (RuntimeException ex) {
                Skylla.LOGGER.warn("Skipping invalid rune loot rule {}: {}", id, ex.getMessage());
            }
        });
        RuneLootService.replaceRules(parsed.values());
        Skylla.LOGGER.info("Loaded {} SKYLLA world-loot rule(s)", parsed.size());
    }
}
