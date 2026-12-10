package com.hardysaint.skylla.discovery;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Loads datapack discovery rules from {@code data/<namespace>/skylla/discovery/*.json}.
 *
 * <p>Entity kill rule example:</p>
 * <pre>{@code
 * {
 *   "source": "entity_kill",
 *   "rune": "skylla:lifesteal",
 *   "entities": ["minecraft:zombie"],
 *   "entity_tag": "minecraft:raiders",
 *   "chance_percent": 5.0
 * }
 * }</pre>
 *
 * <p>Advancement rule example:</p>
 * <pre>{@code
 * {
 *   "source": "advancement",
 *   "rune": "skylla:shura",
 *   "advancement": "minecraft:end/kill_dragon"
 * }
 * }</pre>
 */
public final class DiscoveryReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public DiscoveryReloadListener() {
        super(GSON, "skylla/discovery");
    }

    @Override
    protected void apply(
            final Map<ResourceLocation, JsonElement> resources,
            final ResourceManager resourceManager,
            final ProfilerFiller profiler) {
        Map<ResourceLocation, DiscoveryRule> parsed = new LinkedHashMap<>();
        resources.forEach((id, element) -> {
            try {
                JsonObject obj = GsonHelper.convertToJsonObject(element, "discovery rule");
                DiscoverySource source = parseSource(GsonHelper.getAsString(obj, "source"));
                if (source != DiscoverySource.ENTITY_KILL && source != DiscoverySource.ADVANCEMENT) {
                    throw new IllegalArgumentException("Unsupported JSON discovery source: " + source);
                }
                ResourceLocation runeId = PlatformCompat.parse(GsonHelper.getAsString(obj, "rune"));
                if (!RuneRegistry.contains(runeId)) {
                    throw new IllegalArgumentException("Unknown or unimplemented rune: " + runeId);
                }

                Set<ResourceLocation> entities = new LinkedHashSet<>();
                if (obj.has("entity")) {
                    entities.add(parseEntityType(GsonHelper.getAsString(obj, "entity")));
                }
                if (obj.has("entities")) {
                    JsonArray array = GsonHelper.getAsJsonArray(obj, "entities");
                    for (JsonElement entry : array) {
                        entities.add(parseEntityType(GsonHelper.convertToString(entry, "entity")));
                    }
                }
                ResourceLocation tag = obj.has("entity_tag")
                        ? PlatformCompat.parse(GsonHelper.getAsString(obj, "entity_tag"))
                        : null;
                ResourceLocation advancement = obj.has("advancement")
                        ? PlatformCompat.parse(GsonHelper.getAsString(obj, "advancement"))
                        : null;

                if (source == DiscoverySource.ENTITY_KILL && entities.isEmpty() && tag == null) {
                    throw new IllegalArgumentException("entity_kill rule requires 'entity', 'entities', or 'entity_tag'");
                }
                if (source == DiscoverySource.ADVANCEMENT && advancement == null) {
                    throw new IllegalArgumentException("advancement rule requires 'advancement'");
                }

                double chancePercent = obj.has("chance_percent") ? GsonHelper.getAsDouble(obj, "chance_percent") : 100.0D;
                if (Double.isNaN(chancePercent) || chancePercent < 0.0D || chancePercent > 100.0D) {
                    throw new IllegalArgumentException("chance_percent must be in [0, 100]");
                }

                parsed.put(id, new DiscoveryRule(
                        id, source, runeId, entities, tag, advancement, chancePercent / 100.0D));
            } catch (RuntimeException ex) {
                Skylla.LOGGER.warn("Skipping invalid discovery rule {}: {}", id, ex.getMessage());
            }
        });
        DiscoveryService.replaceRules(parsed.values());
        Skylla.LOGGER.info("Loaded {} SKYLLA discovery rule(s)", parsed.size());
    }

    private static DiscoverySource parseSource(final String raw) {
        try {
            return DiscoverySource.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unknown discovery source '" + raw + "'");
        }
    }

    private static ResourceLocation parseEntityType(final String raw) {
        ResourceLocation id = PlatformCompat.parse(raw);
        if (!ForgeRegistries.ENTITY_TYPES.containsKey(id)) {
            throw new IllegalArgumentException("Unknown entity type: " + id);
        }
        return id;
    }
}
