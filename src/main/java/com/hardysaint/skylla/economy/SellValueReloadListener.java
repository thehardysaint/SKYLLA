package com.hardysaint.skylla.economy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hardysaint.skylla.Skylla;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Loads datapack item sale values from {@code data/<namespace>/skylla/sell_values/<file>.json}.
 *
 * <p>Example:</p>
 * <pre>{@code
 * {
 *   "values": {
 *     "minecraft:diamond": 40,
 *     "#minecraft:logs": 2,
 *     "minecraft:cobblestone": 0
 *   },
 *   "blacklist": ["minecraft:spawner", "#minecraft:beds"]
 * }
 * }</pre>
 *
 * <p>Files are merged in deterministic file-ID order. Exact item entries always take priority over
 * tag entries; server config {@code itemValueOverrides} takes priority over datapack entries.</p>
 */
public final class SellValueReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public SellValueReloadListener() {
        super(GSON, "skylla/sell_values");
    }

    @Override
    protected void apply(
            final Map<ResourceLocation, JsonElement> resources,
            final ResourceManager resourceManager,
            final ProfilerFiller profiler) {
        // No sell-value files means "no datapack overrides", not "nothing is sellable". Applying the empty
        // result would replace the built-in price table with nothing, and every quote would come back
        // unsellable -- including items the blacklist is supposed to name.
        if (resources.isEmpty()) {
            Skylla.LOGGER.info("No SKYLLA sell-value datapack found; keeping the built-in price table");
            return;
        }
        Map<ResourceLocation, Long> items = new LinkedHashMap<>();
        Map<ResourceLocation, Long> tags = new LinkedHashMap<>();
        Set<ResourceLocation> blacklistItems = new LinkedHashSet<>();
        Set<ResourceLocation> blacklistTags = new LinkedHashSet<>();

        resources.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)))
                .forEach(entry -> {
                    ResourceLocation fileId = entry.getKey();
                    if (!entry.getValue().isJsonObject()) {
                        Skylla.LOGGER.warn("Ignoring sell value file {}: root must be a JSON object", fileId);
                        return;
                    }
                    try {
                        JsonObject root = entry.getValue().getAsJsonObject();
                        if (root.has("values")) {
                            JsonObject values = GsonHelper.getAsJsonObject(root, "values");
                            for (Map.Entry<String, JsonElement> valueEntry : values.entrySet()) {
                                ItemValueService.ItemSelector selector =
                                        ItemValueService.ItemSelector.parse(valueEntry.getKey());
                                long rawValue = GsonHelper.convertToLong(valueEntry.getValue(), valueEntry.getKey());
                                Long value = rawValue < 0L ? null : ItemValueService.parseValue(Long.toString(rawValue));
                                if (selector == null || value == null) {
                                    Skylla.LOGGER.warn("Skipping invalid sell value '{}' in {}", valueEntry.getKey(), fileId);
                                    continue;
                                }
                                if (selector.tag()) {
                                    tags.put(selector.id(), value);
                                } else if (com.hardysaint.skylla.compat.RegistryIds.itemExists(selector.id())) {
                                    items.put(selector.id(), value);
                                } else {
                                    Skylla.LOGGER.warn("Skipping unknown item '{}' in {}", selector.id(), fileId);
                                }
                            }
                        }
                        if (root.has("blacklist")) {
                            JsonArray blacklist = GsonHelper.getAsJsonArray(root, "blacklist");
                            for (JsonElement element : blacklist) {
                                ItemValueService.ItemSelector selector = ItemValueService.ItemSelector.parse(
                                        GsonHelper.convertToString(element, "blacklist entry"));
                                if (selector == null) {
                                    Skylla.LOGGER.warn("Skipping invalid blacklist entry in {}", fileId);
                                } else if (selector.tag()) {
                                    blacklistTags.add(selector.id());
                                } else {
                                    blacklistItems.add(selector.id());
                                }
                            }
                        }
                    } catch (RuntimeException ex) {
                        Skylla.LOGGER.warn("Skipping invalid sell value file {}: {}", fileId, ex.getMessage());
                    }
                });

        ItemValueService.applyDatapackTables(new ItemValueService.ValueTables(
                Map.copyOf(items), Map.copyOf(tags), Set.copyOf(blacklistItems), Set.copyOf(blacklistTags)));
        Skylla.LOGGER.info("Loaded SKYLLA sell values ({} item(s), {} tag(s), {} blacklist item(s), {} blacklist tag(s))",
                items.size(), tags.size(), blacklistItems.size(), blacklistTags.size());
    }
}
