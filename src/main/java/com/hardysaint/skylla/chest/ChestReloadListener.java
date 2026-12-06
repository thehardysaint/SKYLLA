package com.hardysaint.skylla.chest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads datapack Rune Chest tiers from {@code data/<namespace>/skylla/chests/<tier>.json}.
 *
 * <p>Example:</p>
 * <pre>{@code
 * {
 *   "enabled": true,
 *   "price": 250,
 *   "color": "#58C9B9",
 *   "runes": { "skylla:lifesteal": 24, "skylla:shura": 6 },
 *   "cashback_weights": { "0": 30, "20": 25, "50": 15 },
 *   "duplicate_cashback_percent": 50
 * }
 * }</pre>
 */
public final class ChestReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public ChestReloadListener() {
        super(GSON, "skylla/chests");
    }

    @Override
    protected void apply(
            final Map<ResourceLocation, JsonElement> resources,
            final ResourceManager resourceManager,
            final ProfilerFiller profiler) {
        Map<ResourceLocation, ChestTier> parsed = new LinkedHashMap<>();
        resources.forEach((id, element) -> {
            try {
                JsonObject obj = GsonHelper.convertToJsonObject(element, "chest tier");
                boolean enabled = !obj.has("enabled") || GsonHelper.getAsBoolean(obj, "enabled");
                long price = GsonHelper.getAsLong(obj, "price");
                if (price < 0L || price > 1_000_000_000L) {
                    throw new IllegalArgumentException("price must be in [0, 1000000000]");
                }
                int accent = obj.has("color")
                        ? parseColor(GsonHelper.getAsString(obj, "color"))
                        : 0xA97BFF;

                Map<ResourceLocation, Integer> runeWeights = new LinkedHashMap<>();
                if (obj.has("runes")) {
                    JsonObject runes = GsonHelper.getAsJsonObject(obj, "runes");
                    for (Map.Entry<String, JsonElement> entry : runes.entrySet()) {
                        ResourceLocation runeId = ResourceLocation.tryParse(entry.getKey());
                        int weight = parseWeight(entry.getValue(), entry.getKey());
                        if (runeId == null || !RuneRegistry.contains(runeId)) {
                            Skylla.LOGGER.warn("Chest {} references unknown rune {}; skipping entry", id, entry.getKey());
                            continue;
                        }
                        if (weight > 0) {
                            runeWeights.put(runeId, weight);
                        }
                    }
                }

                int w0 = 0;
                int w20 = 0;
                int w50 = 0;
                if (obj.has("cashback_weights")) {
                    JsonObject cb = GsonHelper.getAsJsonObject(obj, "cashback_weights");
                    w0 = cb.has("0") ? parseWeight(cb.get("0"), "0") : 0;
                    w20 = cb.has("20") ? parseWeight(cb.get("20"), "20") : 0;
                    w50 = cb.has("50") ? parseWeight(cb.get("50"), "50") : 0;
                }
                int duplicatePercent = obj.has("duplicate_cashback_percent")
                        ? GsonHelper.getAsInt(obj, "duplicate_cashback_percent")
                        : 50;
                if (duplicatePercent < 0 || duplicatePercent > 100) {
                    throw new IllegalArgumentException("duplicate_cashback_percent must be in [0, 100]");
                }

                ChestTier tier = new ChestTier(id, price, enabled, accent, runeWeights, w0, w20, w50, duplicatePercent);
                if (tier.totalWeight() <= 0L) {
                    throw new IllegalArgumentException("chest tier must have at least one positive rune or cashback weight");
                }
                parsed.put(id, tier);
            } catch (RuntimeException ex) {
                Skylla.LOGGER.warn("Skipping invalid chest tier {}: {}", id, ex.getMessage());
            }
        });
        ChestService.replaceTiers(parsed);
        Skylla.LOGGER.info("Loaded {} SKYLLA Rune Chest tier(s)", parsed.size());
    }

    private static int parseWeight(final JsonElement element, final String label) {
        long raw = GsonHelper.convertToLong(element, label);
        if (raw < 0L || raw > ChestTier.MAX_WEIGHT) {
            throw new IllegalArgumentException("Weight '" + label + "' must be in [0, " + ChestTier.MAX_WEIGHT + "]");
        }
        return (int) raw;
    }

    private static int parseColor(final String raw) {
        String hex = raw.trim().replaceFirst("^#", "");
        if (hex.length() != 6) {
            throw new IllegalArgumentException("color must be a 6-digit hex RGB string like #A97BFF");
        }
        try {
            return Integer.parseInt(hex, 16) & 0xFFFFFF;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid hex color '" + raw + "'", ex);
        }
    }
}
