package com.hardysaint.skylla.rune;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads optional datapack metadata from {@code data/<namespace>/skylla/runes/<rune>.json}.
 *
 * <p>Supported fields:</p>
 * <pre>{@code
 * {
 *   "enabled": true,
 *   "store_purchasable": true,
 *   "store_price": 500,
 *   "discovery_hint": "rune.skylla.lifesteal.hint"
 * }
 * }</pre>
 */
public final class RuneMetadataReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public RuneMetadataReloadListener() {
        super(GSON, "skylla/runes");
    }

    @Override
    protected void apply(
            final Map<ResourceLocation, JsonElement> resources,
            final ResourceManager resourceManager,
            final ProfilerFiller profiler) {
        Map<ResourceLocation, RuneMetadataOverride> parsed = new LinkedHashMap<>();
        resources.forEach((fileId, element) -> {
            if (!element.isJsonObject()) {
                Skylla.LOGGER.warn("Ignoring rune metadata {}: root must be a JSON object", fileId);
                return;
            }
            ResourceLocation runeId = ResourceLocation.fromNamespaceAndPath(fileId.getNamespace(), fileId.getPath());
            if (!RuneRegistry.contains(runeId)) {
                Skylla.LOGGER.warn("Ignoring rune metadata {}: no implemented rune {}", fileId, runeId);
                return;
            }
            try {
                JsonObject obj = element.getAsJsonObject();
                Boolean enabled = obj.has("enabled") ? GsonHelper.getAsBoolean(obj, "enabled") : null;
                Boolean purchasable = obj.has("store_purchasable") ? GsonHelper.getAsBoolean(obj, "store_purchasable") : null;
                Long price = obj.has("store_price") ? GsonHelper.getAsLong(obj, "store_price") : null;
                if (price != null && price < 0L) {
                    Skylla.LOGGER.warn("Ignoring negative store_price in {}", fileId);
                    price = null;
                }
                String hint = obj.has("discovery_hint") ? GsonHelper.getAsString(obj, "discovery_hint") : null;
                parsed.put(runeId, new RuneMetadataOverride(enabled, purchasable, price, hint));
            } catch (RuntimeException ex) {
                Skylla.LOGGER.warn("Invalid rune metadata {}: {}", fileId, ex.getMessage());
            }
        });
        RuneMetadataService.applyOverrides(parsed);
        Skylla.LOGGER.info("Applied {} datapack rune metadata override(s)", parsed.size());
    }
}
