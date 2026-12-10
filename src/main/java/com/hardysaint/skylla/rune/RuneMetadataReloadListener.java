package com.hardysaint.skylla.rune;

import com.hardysaint.skylla.compat.PlatformCompat;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
 *   "discovery_hint": "rune.skylla.lifesteal.hint",
 *   "skill_tree": { "x": 260, "y": -180, "parents": ["skylla:stoneguard"] }
 * }
 * }</pre>
 * <p>Flat {@code tree_x}, {@code tree_y}, and {@code tree_parents} keys are also accepted. Coordinates are
 * clamped to ±2800 world units; at most 8 valid rune/hub/nexus parent IDs are kept. Cycles and self-loops
 * are repaired deterministically when the constellation graph is built.</p>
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
            ResourceLocation runeId = PlatformCompat.id(fileId.getNamespace(), fileId.getPath());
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

                JsonObject tree = obj.has("skill_tree") && obj.get("skill_tree").isJsonObject()
                        ? obj.getAsJsonObject("skill_tree") : obj;
                Integer treeX = readClampedCoord(tree, fileId, "x", "tree_x");
                Integer treeY = readClampedCoord(tree, fileId, "y", "tree_y");
                List<ResourceLocation> parents = new ArrayList<>();
                JsonElement parentsEl = tree.has("parents") ? tree.get("parents") : tree.get("tree_parents");
                if (parentsEl != null && parentsEl.isJsonArray()) {
                    for (JsonElement el : parentsEl.getAsJsonArray()) {
                        if (parents.size() >= 8) {
                            Skylla.LOGGER.warn("Rune metadata {}: truncating skill-tree parents to 8", fileId);
                            break;
                        }
                        ResourceLocation parentId = ResourceLocation.tryParse(el.getAsString());
                        if (parentId != null && !parents.contains(parentId)) {
                            parents.add(parentId);
                        } else if (parentId == null) {
                            Skylla.LOGGER.warn("Rune metadata {}: ignoring invalid parent ID '{}'", fileId, el);
                        }
                    }
                }
                parsed.put(runeId, new RuneMetadataOverride(
                        enabled, purchasable, price, hint, treeX, treeY, parents));
            } catch (RuntimeException ex) {
                Skylla.LOGGER.warn("Invalid rune metadata {}: {}", fileId, ex.getMessage());
            }
        });
        RuneMetadataService.applyOverrides(parsed);
        Skylla.LOGGER.info("Applied {} datapack rune metadata override(s)", parsed.size());
    }

    private static Integer readClampedCoord(
            final JsonObject tree,
            final ResourceLocation fileId,
            final String nestedKey,
            final String flatKey) {
        JsonElement el = tree.has(nestedKey) ? tree.get(nestedKey) : tree.get(flatKey);
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isNumber()) {
            return null;
        }
        int raw = el.getAsInt();
        if (raw < -2800 || raw > 2800) {
            Skylla.LOGGER.warn("Rune metadata {}: skill-tree coordinate {} clamped to [-2800, 2800]", fileId, raw);
        }
        return Math.max(-2800, Math.min(2800, raw));
    }
}
