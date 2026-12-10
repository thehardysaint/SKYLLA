package com.hardysaint.skylla.config;

import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.ascension.AscensionRules;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Fabric implementation of SKYLLA's server-authoritative configuration.
 *
 * <p>This must expose the exact same static API as the Forge/NeoForge implementation, because the shared
 * core in {@code src/main/java} calls it directly (20 accessors across 8 files). The two copies are
 * mutually exclusive: only one lives on any given loader's source path.</p>
 *
 * <p>Values are persisted as a flat TOML file ({@code config/skylla-server.toml}) parsed here rather than
 * through a config library, so the Fabric jar has no extra runtime dependency. Semantics mirror the Forge
 * spec: dedicated servers own every value, and every getter falls back to catalog defaults before the file
 * has loaded so nothing throws during early bootstrap.</p>
 */
public final class SkyllaConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("skylla");
    private static final String FILE_NAME = "skylla-server.toml";

    /**
     * Every flat accessor key paired with the section-qualified path Forge writes for it.
     *
     * <p>One table drives both directions: {@link #legacy(String)} maps a Forge path to the accessor
     * key that reads it, and {@link #forgePath(String)} maps back so this class writes a file the
     * Forge jar can also load. Two hand-kept parallel lists are exactly how the loaders drifted.</p>
     */
    private static final List<String[]> KEY_PATHS = List.of(
            new String[] {"runes.requireActivation", "requireActivation"},
            new String[] {"runes.autoActivateOnUnlock", "autoActivateOnUnlock"},
            new String[] {"runes.maxActiveRunes", "maxActiveRunes"},
            new String[] {"runes.showAbilityEffects", "showAbilityEffects"},
            new String[] {"runes.announceUnlocks", "announceUnlocks"},
            new String[] {"runes.maxTotalDamageReductionPercent", "maxTotalDamageReductionPercent"},
            new String[] {"economy.startingRunicCoins", "startingRunicCoins"},
            new String[] {"economy.storeEnabled", "storeEnabled"},
            new String[] {"economy.chestsEnabled", "chestsEnabled"},
            new String[] {"economy.runePriceOverrides", "runePriceOverrides"},
            new String[] {"economy.selling.enabled", "sellingEnabled"},
            new String[] {"economy.selling.payoutMultiplier", "sellPayoutMultiplier"},
            new String[] {"economy.selling.allowEnchantedItems", "sellAllowEnchanted"},
            new String[] {"economy.selling.allowDamagedItems", "sellAllowDamaged"},
            new String[] {"economy.selling.scaleByDurability", "sellScaleByDurability"},
            new String[] {"economy.selling.allowCreativeSelling", "sellAllowCreative"},
            new String[] {"economy.selling.blacklist", "sellBlacklist"},
            new String[] {"economy.selling.itemValueOverrides", "sellValueOverrides"},
            new String[] {"discovery.entityKillDiscoveryEnabled", "entityKillDiscoveryEnabled"},
            new String[] {"discovery.advancementDiscoveryEnabled", "advancementDiscoveryEnabled"},
            new String[] {"discovery.lifestealKillChancePercent", "lifestealKillChancePercent"},
            new String[] {"discovery.shuraKillChancePercent", "shuraKillChancePercent"},
            new String[] {"discovery.tomes.worldLootEnabled", "tomeWorldLootEnabled"},
            new String[] {"discovery.tomes.globalChanceMultiplier", "tomeLootChanceMultiplier"},
            new String[] {"discovery.tomes.allowDuplicateSalvage", "tomeAllowDuplicateSalvage"},
            new String[] {"discovery.tomes.salvagePercentOfStorePrice", "tomeSalvagePercentOfStorePrice"},
            new String[] {"discovery.tomes.minimumSalvageCoins", "tomeMinimumSalvageCoins"},
            new String[] {"ascension.enabled", "ascensionEnabled"},
            new String[] {"ascension.relicResonanceBase", "ascensionRelicResonanceBase"},
            new String[] {"ascension.transcendentResonanceBase", "ascensionTranscendentResonanceBase"},
            new String[] {"ascension.ascendantResonanceBase", "ascensionAscendantResonanceBase"},
            new String[] {"ascension.sovereignResonanceBase", "ascensionSovereignResonanceBase"},
            new String[] {"ascension.eternalResonanceBase", "ascensionEternalResonanceBase"},
            new String[] {"ascension.familyPriceDivisor", "ascensionFamilyPriceDivisor"},
            new String[] {"ascension.coinPercentOfPrereq", "ascensionCoinPercentOfPrereq"},
            new String[] {"ascension.minCoins", "ascensionMinCoins"},
            new String[] {"ascension.chestResonancePercent", "ascensionChestResonancePercent"});

    private static String legacy(final String forgePath) {
        for (String[] pair : KEY_PATHS) {
            if (pair[0].equals(forgePath)) {
                return pair[1];
            }
        }
        return forgePath;
    }

    /** The Forge path for an accessor key, or {@code null} for a key Forge does not spell at all. */
    private static String forgePath(final String key) {
        for (String[] pair : KEY_PATHS) {
            if (pair[1].equals(key)) {
                return pair[0];
            }
        }
        return null;
    }

    /** Defaults mirror the Forge spec's documented defaults. */
    private static final Map<String, Object> DEFAULTS = new LinkedHashMap<>();

    static {
        DEFAULTS.put("requireActivation", Boolean.TRUE);
        DEFAULTS.put("autoActivateOnUnlock", Boolean.FALSE);
        DEFAULTS.put("maxActiveRunes", -1);
        DEFAULTS.put("showAbilityEffects", Boolean.TRUE);
        DEFAULTS.put("announceUnlocks", Boolean.TRUE);
        DEFAULTS.put("maxTotalDamageReductionPercent", 80.0D);
        DEFAULTS.put("startingRunicCoins", 100L);
        DEFAULTS.put("storeEnabled", Boolean.TRUE);
        DEFAULTS.put("chestsEnabled", Boolean.TRUE);
        DEFAULTS.put("sellingEnabled", Boolean.TRUE);
        DEFAULTS.put("sellPayoutMultiplier", 1.0D);
        // False by default: enchanted gear must not be sellable by accident (matches the Forge spec).
        DEFAULTS.put("sellAllowEnchanted", Boolean.FALSE);
        DEFAULTS.put("sellAllowDamaged", Boolean.TRUE);
        DEFAULTS.put("sellScaleByDurability", Boolean.TRUE);
        DEFAULTS.put("sellAllowCreative", Boolean.FALSE);
        DEFAULTS.put("entityKillDiscoveryEnabled", Boolean.TRUE);
        DEFAULTS.put("advancementDiscoveryEnabled", Boolean.TRUE);
        // Forge exposes these as percentages in TOML (0.5 and 4) and divides by 100. Mirroring the field
        // name instead of the TOML key meant a 2%/2% fallback: wrong for both runes.
        DEFAULTS.put("lifestealKillChancePercent", 0.5D);
        DEFAULTS.put("shuraKillChancePercent", 4.0D);
        DEFAULTS.put("tomeWorldLootEnabled", Boolean.TRUE);
        DEFAULTS.put("tomeLootChanceMultiplier", 1.0D);
        DEFAULTS.put("tomeAllowDuplicateSalvage", Boolean.TRUE);
        DEFAULTS.put("tomeSalvagePercentOfStorePrice", 35);
        DEFAULTS.put("tomeMinimumSalvageCoins", 25L);
        DEFAULTS.put("ascensionEnabled", Boolean.TRUE);
        DEFAULTS.put("ascensionRelicResonanceBase", 40);
        DEFAULTS.put("ascensionTranscendentResonanceBase", 120);
        DEFAULTS.put("ascensionAscendantResonanceBase", 450);
        DEFAULTS.put("ascensionSovereignResonanceBase", 1500);
        DEFAULTS.put("ascensionEternalResonanceBase", 5000);
        DEFAULTS.put("ascensionFamilyPriceDivisor", 100);
        DEFAULTS.put("ascensionCoinPercentOfPrereq", 35.0D);
        DEFAULTS.put("ascensionMinCoins", 1500L);
        DEFAULTS.put("ascensionChestResonancePercent", 3.0D);
        // Must match the Forge spec's defineList default exactly; a short list here silently un-blacklists
        // items on Fabric only. This one shipped missing the vanilla entries and nothing noticed.
        DEFAULTS.put("sellBlacklist", new ArrayList<>(List.of(
                "minecraft:air",
                "minecraft:bedrock",
                "minecraft:barrier",
                "minecraft:command_block",
                "minecraft:nether_star",
                "minecraft:dragon_egg",
                "minecraft:elytra",
                "minecraft:spawner",
                "skylla:sealed_rune",
                "#minecraft:shulker_boxes")));
        DEFAULTS.put("sellValueOverrides", new ArrayList<String>());
        // Discovery / world-loot tuning. Forge spells these with a "world." TOML section; see applySections().
        DEFAULTS.put("runePriceOverrides", new ArrayList<String>());
    }

    private static volatile Map<String, Object> values = Map.of();
    private static volatile boolean loaded;
    private static volatile long configVersion = 1L;
    private static volatile RuntimeSnapshot runtimeSnapshot;

    private SkyllaConfig() {
    }

    /**
     * Snapshot of everything derived from config that combat reads. Rebuilt only when the config
     * loads/reloads, exactly as the Forge implementation does, so the hot path stays allocation-light.
     */
    private record RuntimeSnapshot(
            boolean loaded,
            Map<ResourceLocation, RuneLevelSpec> specs,
            Map<ResourceLocation, Boolean> familyEnabled,
            Map<ResourceLocation, Boolean> familyProjectiles,
            Map<String, Long> priceOverrides,
            List<String> sellBlacklist,
            List<String> sellValueOverrides) {
    }

    /** Registers the config: creates the TOML with defaults on first run, then applies it. */
    public static synchronized void register(final Path configDir) {
        Path file = configDir.resolve(FILE_NAME);
        try {
            Files.createDirectories(configDir);
            if (!Files.exists(file)) {
                writeDefaultFile(file);
            }
            apply(readFile(file));
            LOGGER.info("Loaded SKYLLA server config from {}", file);
        } catch (IOException | RuntimeException ex) {
            LOGGER.warn("Could not read {}; falling back to catalog defaults: {}", file, ex.getMessage());
            apply(Map.of());
        }
    }

    private static void apply(final Map<String, Object> parsed) {
        Map<String, Object> merged = new LinkedHashMap<>(DEFAULTS);
        merged.putAll(parsed);
        values = Map.copyOf(merged);
        loaded = true;
        invalidateRuntimeCaches();
    }

    private static void writeDefaultFile(final Path file) throws IOException {
        StringBuilder sb = new StringBuilder("# SKYLLA server configuration\n");
        sb.append("# Generated on first run. Values mirror the documented defaults.\n");
        sb.append("# Same tables and key names as the Forge/NeoForge build, so a world can be moved\n");
        sb.append("# between loaders without editing this file.\n");
        String section = null;
        for (Map.Entry<String, Object> entry : DEFAULTS.entrySet()) {
            String path = forgePath(entry.getKey());
            String where = path == null ? "" : path.substring(0, Math.max(0, path.lastIndexOf('.')));
            String leaf = path == null ? entry.getKey() : path.substring(path.lastIndexOf('.') + 1);
            if (!where.equals(section)) {
                if (section != null) {
                    sb.append('\n');
                }
                if (!where.isEmpty()) {
                    sb.append('[').append(where).append("]\n");
                }
                section = where;
            }
            sb.append(leaf).append(" = ").append(formatValue(entry.getValue())).append('\n');
        }
        Files.writeString(file, sb.toString());
    }

    /** TOML literal for a default. A double keeps its decimal point so the reader stays in double space. */
    private static String formatValue(final Object value) {
        if (value instanceof List<?> list) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append('"').append(list.get(i)).append('"');
            }
            return sb.append(']').toString();
        }
        if (value instanceof Double d) {
            String text = Double.toString(d);
            return text.contains(".") || text.contains("E") ? text : text + ".0";
        }
        return String.valueOf(value);
    }

    /** Minimal TOML reader for the key/value file this class writes. */
    private static Map<String, Object> readFile(final Path file) throws IOException {
        Map<String, Object> parsed = new HashMap<>();
        String section = "";
        for (String raw : Files.readAllLines(file)) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[")) {
                // Forge writes one TOML section per rune family ("[families.lifesteal]"). Dropping the
                // header made every family's "enabled" collapse onto one key, so per-family tuning could
                // never be read. Keep it and qualify the keys beneath it.
                int end = line.indexOf(']');
                section = end > 1 ? line.substring(1, end).strip() : "";
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String qualified = (section.isEmpty() ? "" : section + ".") + line.substring(0, eq).strip();
            String key = legacy(qualified);
            String value = line.substring(eq + 1).strip();
            Object fallback = fallbackFor(key);
            try {
                // Store under the qualified name as well: families.* and any future nested table are read
                // by their full path, and only the documented Forge keys have a flat alias.
                parsed.put(key, parseValue(value, fallback));
                if (!qualified.equals(key)) {
                    parsed.put(qualified, parsed.get(key));
                }
            } catch (RuntimeException ex) {
                LOGGER.warn("Ignoring malformed config entry {} = {} ({})", qualified, value, ex.getMessage());
            }
        }
        return parsed;
    }

    private static Object parseValue(final String value, final Object fallback) {
        if (value.startsWith("[")) {
            List<String> items = new ArrayList<>();
            String inner = value.substring(1, value.endsWith("]") ? value.length() - 1 : value.length());
            for (String part : inner.split(",")) {
                String item = part.strip();
                if (!item.isEmpty()) {
                    items.add(item.replaceAll("^\"|\"$", ""));
                }
            }
            return items;
        }
        String unquoted = value.replaceAll("^\"|\"$", "");
        if (fallback instanceof Boolean) {
            return Boolean.parseBoolean(unquoted);
        }
        if (fallback instanceof Long) {
            return Long.parseLong(unquoted);
        }
        if (fallback instanceof Integer) {
            return Integer.parseInt(unquoted);
        }
        if (fallback instanceof Double) {
            return Double.parseDouble(unquoted);
        }
        return unquoted;
    }

    private static Object raw(final String key) {
        Object value = values.get(key);
        return value != null ? value : DEFAULTS.get(key);
    }

    private static boolean bool(final String key) {
        return Boolean.TRUE.equals(raw(key));
    }

    private static int integer(final String key) {
        return ((Number) raw(key)).intValue();
    }

    private static long lng(final String key) {
        return ((Number) raw(key)).longValue();
    }

    private static double dbl(final String key) {
        return ((Number) raw(key)).doubleValue();
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(final String key) {
        Object value = raw(key);
        return value instanceof List<?> list ? (List<String>) list : List.of();
    }

    public static long configVersion() {
        return configVersion;
    }

    public static void invalidateRuntimeCaches() {
        configVersion++;
        runtimeSnapshot = null;
    }

    /** True once the TOML has been read; before that, every getter returns catalog defaults. */
    public static boolean loaded() {
        return loaded;
    }

    /** Default used to coerce a hand-edited line: the accessor key first, then its historical alias. */
    private static Object fallbackFor(final String key) {
        Object direct = DEFAULTS.get(key);
        if (direct != null) {
            return direct;
        }
        Object stripped = DEFAULTS.get(stripSection(key));
        if (stripped != null) {
            return stripped;
        }
        // A legacy (pre-0.3.5) Fabric file wrote the unqualified accessor names; accept those too.
        for (Map.Entry<String, Object> entry : DEFAULTS.entrySet()) {
            if (legacy(entry.getKey()).equals(key)) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** The flat spelling of a qualified key, so lookups keep working for both TOML styles. */
    private static String stripSection(final String key) {
        int dot = key.lastIndexOf('.');
        return dot < 0 ? key : key.substring(dot + 1);
    }

    /** Whether a key was actually present in the TOML, so a documented default can differ from "unset". */
    private static boolean hasKey(final String key) {
        return values.containsKey(key) || DEFAULTS.containsKey(key);
    }

    private static boolean rawBool(final String key) {
        Object value = values.containsKey(key) ? values.get(key) : DEFAULTS.get(key);
        return value instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(value));
    }

    private static double rawDouble(final String key) {
        Object value = values.containsKey(key) ? values.get(key) : DEFAULTS.get(key);
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return 1.0D;
        }
    }

    private static RuntimeSnapshot snapshot() {
        RuntimeSnapshot snap = runtimeSnapshot;
        if (snap != null && snap.loaded() == loaded) {
            return snap;
        }
        synchronized (SkyllaConfig.class) {
            snap = runtimeSnapshot;
            if (snap == null || snap.loaded() != loaded) {
                snap = buildSnapshot(loaded);
                runtimeSnapshot = snap;
            }
            return snap;
        }
    }

    private static RuntimeSnapshot buildSnapshot(final boolean isLoaded) {
        Map<ResourceLocation, RuneLevelSpec> specs = new HashMap<>(256);
        Map<ResourceLocation, Boolean> enabled = new HashMap<>(64);
        Map<ResourceLocation, Boolean> projectiles = new HashMap<>(64);
        for (RuneFamily family : RuneCatalog.families()) {
            // Per-family toggles and tuning, mirroring the Forge snapshot line for line. Reading only the
            // family defaults here meant every rune was always enabled at 1.0x on Fabric, so the server's
            // family config silently did nothing.
            // Forge pops "runes" before pushing "families", then pushes family.id().getPath() — the BARE
            // path ("lifesteal"), not the namespaced id ("skylla:lifesteal"). Looking up family.id() here
            // matched nothing, so every family kept its 1.0x / enabled defaults no matter what the file
            // said; this is the same bug class as the sectioned keys, one level down.
            String key = "families." + family.id().getPath();
            boolean famEnabled = !isLoaded || !hasKey(key + ".enabled") || rawBool(key + ".enabled");
            boolean famProj = !isLoaded || !hasKey(key + ".allowProjectiles")
                    ? family.mechanic().defaultAllowProjectiles()
                    : rawBool(key + ".allowProjectiles");
            enabled.put(family.id(), famEnabled);
            projectiles.put(family.id(), famProj);
            double powerMul = !isLoaded || !hasKey(key + ".powerMultiplier")
                    ? 1.0D : clampDouble(rawDouble(key + ".powerMultiplier"), 0.0D, 10.0D);
            double cdMul = !isLoaded || !hasKey(key + ".cooldownMultiplier")
                    ? 1.0D : clampDouble(rawDouble(key + ".cooldownMultiplier"), 0.1D, 10.0D);
            boolean scaled = powerMul != 1.0D || cdMul != 1.0D;
            for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
                RuneLevelSpec base = family.spec(lvl);
                specs.put(RuneCatalog.runeId(family.id(), lvl),
                        scaled ? base.scaled(family.mechanic(), powerMul, cdMul) : base);
            }
        }
        Map<String, Long> prices = new HashMap<>();
        if (isLoaded) {
            for (String rawOverride : strings("runePriceOverrides")) {
                int eq = rawOverride.indexOf('=');
                if (eq <= 0 || eq >= rawOverride.length() - 1) {
                    continue;
                }
                try {
                    prices.put(rawOverride.substring(0, eq).strip().toLowerCase(Locale.ROOT),
                            Math.max(0L, Long.parseLong(rawOverride.substring(eq + 1).strip())));
                } catch (NumberFormatException ignored) {
                    // Malformed override ignored.
                }
            }
        }
        List<String> blacklist = isLoaded
                ? strings("sellBlacklist").stream().map(String::strip).filter(s -> !s.isEmpty()).toList()
                : List.of("skylla:sealed_rune");
        List<String> overrides = isLoaded
                ? strings("sellValueOverrides").stream().map(String::strip).filter(s -> !s.isEmpty()).toList()
                : List.of();
        return new RuntimeSnapshot(isLoaded, Map.copyOf(specs), Map.copyOf(enabled), Map.copyOf(projectiles),
                Map.copyOf(prices), blacklist, overrides);
    }

    // ------------------------------------------------------------------ Activation & global rules

    public static boolean requireActivation() {
        return !loaded || bool("requireActivation");
    }

    public static boolean autoActivateOnUnlock() {
        return loaded && bool("autoActivateOnUnlock");
    }

    public static int maxActiveRunes() {
        if (!loaded) {
            return -1;
        }
        int max = integer("maxActiveRunes");
        return max < 0 ? -1 : max;
    }

    public static boolean showAbilityEffects() {
        return !loaded || bool("showAbilityEffects");
    }

    public static boolean announceUnlocks() {
        return !loaded || bool("announceUnlocks");
    }

    public static double maxTotalDamageReductionPercent() {
        return loaded ? clampDouble(dbl("maxTotalDamageReductionPercent"), 50.0D, 90.0D) : 80.0D;
    }

    public static boolean runeEnabled(final ResourceLocation runeId) {
        Boolean cached = snapshot().familyEnabled().get(RuneCatalog.familyKeyOf(runeId));
        return cached == null || cached;
    }

    public static boolean allowProjectiles(final ResourceLocation runeId) {
        Boolean cached = snapshot().familyProjectiles().get(RuneCatalog.familyKeyOf(runeId));
        return cached == null || cached;
    }

    public static RuneLevelSpec effectiveSpec(final ResourceLocation runeId) {
        RuneLevelSpec cached = snapshot().specs().get(runeId);
        if (cached != null) {
            return cached;
        }
        Optional<RuneFamily> family = RuneCatalog.familyOfRune(runeId);
        if (family.isPresent()) {
            return family.get().spec(Math.max(1, RuneCatalog.levelOf(runeId)));
        }
        return RuneCatalog.defaultSpec(runeId)
                .orElseGet(() -> new RuneLevelSpec(1, 0.0D, 0.0D, 0, 0L, -1, -1, 0, 0));
    }

    // ------------------------------------------------------------------ Economy

    public static long startingRunicCoins() {
        return loaded ? Math.max(0L, lng("startingRunicCoins")) : 100L;
    }

    public static long defaultStorePrice(final ResourceLocation runeId, final long fallback) {
        if (runeId == null) {
            return Math.max(0L, fallback);
        }
        Long override = snapshot().priceOverrides().get(runeId.toString());
        return override != null ? override : Math.max(0L, fallback);
    }

    public static boolean storeEnabled() {
        return bool("storeEnabled");
    }

    public static boolean chestsEnabled() {
        return bool("chestsEnabled");
    }

    public static long chestResonance(final long chestPrice) {
        return ascensionRules().chestResonance(chestPrice);
    }

    public static long tomeSalvageResonance(final int level) {
        return AscensionRules.tomeSalvageResonance(level, tomeSalvagePercentOfStorePrice());
    }

    // ------------------------------------------------------------------ Selling

    public static boolean sellingEnabled() {
        return bool("sellingEnabled");
    }

    public static double sellPayoutMultiplier() {
        return clampDouble(dbl("sellPayoutMultiplier"), 0.0D, 10.0D);
    }

    public static boolean sellAllowEnchanted() {
        return bool("sellAllowEnchanted");
    }

    public static boolean sellAllowDamaged() {
        return bool("sellAllowDamaged");
    }

    public static boolean sellScaleByDurability() {
        return bool("sellScaleByDurability");
    }

    public static boolean sellAllowCreative() {
        return bool("sellAllowCreative");
    }

    public static List<String> sellBlacklist() {
        return snapshot().sellBlacklist();
    }

    public static List<String> sellValueOverrides() {
        return snapshot().sellValueOverrides();
    }

    // ------------------------------------------------------------------ Discovery

    public static boolean entityKillDiscoveryEnabled() {
        return bool("entityKillDiscoveryEnabled");
    }

    public static boolean advancementDiscoveryEnabled() {
        return bool("advancementDiscoveryEnabled");
    }

    public static double lifestealKillDiscoveryChanceFraction() {
        return clampDouble(dbl("lifestealKillChancePercent"), 0.0D, 100.0D) / 100.0D;
    }

    public static double shuraKillDiscoveryChanceFraction() {
        return clampDouble(dbl("shuraKillChancePercent"), 0.0D, 100.0D) / 100.0D;
    }

    // ------------------------------------------------------------------ Sealed rune tomes

    public static boolean tomeWorldLootEnabled() {
        return bool("tomeWorldLootEnabled");
    }

    public static double tomeLootChanceMultiplier() {
        return clampDouble(dbl("tomeLootChanceMultiplier"), 0.0D, 100.0D);
    }

    public static boolean tomeAllowDuplicateSalvage() {
        return bool("tomeAllowDuplicateSalvage");
    }

    public static int tomeSalvagePercentOfStorePrice() {
        return (int) Math.max(0L, Math.min(100L, lng("tomeSalvagePercentOfStorePrice")));
    }

    public static long tomeMinimumSalvageCoins() {
        return Math.max(0L, lng("tomeMinimumSalvageCoins"));
    }

    public static long tomeSalvageCoins(final long storePrice) {
        long price = Math.max(0L, storePrice);
        if (!tomeAllowDuplicateSalvage()) {
            return 0L;
        }
        int percent = tomeSalvagePercentOfStorePrice();
        if (percent <= 0) {
            return 0L;
        }
        return Math.max(tomeMinimumSalvageCoins(), floorPercent(price, percent));
    }

    /**
     * {@code price * percent / 100} without overflowing: {@code Long.MAX_VALUE * 50} wraps negative on
     * the obvious form, which paid out 0 instead of half (or a bogus negative) for extreme store prices.
     */
    private static long floorPercent(final long price, final int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return (price / 100L) * clamped + ((price % 100L) * clamped) / 100L;
    }

    // ------------------------------------------------------------------ Ascension

    public static AscensionRules ascensionRules() {
        if (!loaded) {
            return AscensionRules.DEFAULT;
        }
        return new AscensionRules(
                bool("ascensionEnabled"),
                integer("ascensionRelicResonanceBase"),
                integer("ascensionTranscendentResonanceBase"),
                integer("ascensionAscendantResonanceBase"),
                integer("ascensionSovereignResonanceBase"),
                integer("ascensionEternalResonanceBase"),
                integer("ascensionFamilyPriceDivisor"),
                integer("ascensionCoinPercentOfPrereq"),
                lng("ascensionMinCoins"),
                integer("ascensionChestResonancePercent"));
    }

    public static boolean ascensionEnabled() {
        return ascensionRules().enabled();
    }

    // ------------------------------------------------------------------ Helpers

    public static int secondsToTicks(final double seconds) {
        long ticks = Math.round(Math.max(0.0D, seconds) * 20.0D);
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    public static double clampDouble(final double value, final double min, final double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return Math.min(max, Math.max(min, value));
    }

    public static float clampFloat(final double value, final double min, final double max) {
        return (float) clampDouble(value, min, max);
    }
}
