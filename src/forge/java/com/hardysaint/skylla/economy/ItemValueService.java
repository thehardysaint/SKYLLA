package com.hardysaint.skylla.economy;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.config.SkyllaConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Resolves Runic Coin sale values for items and evaluates sale quotes.
 *
 * <p>Value priority (highest first):</p>
 * <ol>
 *   <li>Server config {@code itemValueOverrides} exact item entries</li>
 *   <li>Server config {@code itemValueOverrides} {@code #tag} entries (max across matching tags)</li>
 *   <li>Datapack {@code data/<ns>/skylla/sell_values/*.json} exact item entries</li>
 *   <li>Datapack {@code #tag} entries (max across matching tags)</li>
 *   <li>Curated built-in vanilla values</li>
 * </ol>
 *
 * <p>Blacklist entries (config + datapack) always win over every positive value. Stacks holding
 * container contents (bundles, shulker boxes, modded backpacks with {@code BlockEntityTag}/{@code Items})
 * are always rejected so items can never be silently destroyed inside a sold container.</p>
 */
public final class ItemValueService {
    /** Upper bound for a single configured unit value; prevents absurd payouts while remaining generous. */
    public static final long MAX_UNIT_VALUE = 1_000_000_000L;

    public record ItemSelector(boolean tag, ResourceLocation id) {
        public static ItemSelector parse(final String raw) {
            String trimmed = raw.trim();
            boolean isTag = trimmed.startsWith("#");
            String idPart = isTag ? trimmed.substring(1) : trimmed;
            ResourceLocation id = ResourceLocation.tryParse(idPart);
            return id == null ? null : new ItemSelector(isTag, id);
        }

        @Override
        public String toString() {
            return (tag ? "#" : "") + id;
        }
    }

    public record ValueTables(
            Map<ResourceLocation, Long> datapackItems,
            Map<ResourceLocation, Long> datapackTags,
            Set<ResourceLocation> datapackBlacklistItems,
            Set<ResourceLocation> datapackBlacklistTags
    ) {
        public static ValueTables empty() {
            return new ValueTables(Map.of(), Map.of(), Set.of(), Set.of());
        }
    }

    private record ParsedConfig(
            List<String> rawOverrides,
            Map<ResourceLocation, Long> items,
            List<Map.Entry<ResourceLocation, Long>> tags,
            List<String> rawBlacklist,
            Set<ResourceLocation> blacklistItems,
            Set<ResourceLocation> blacklistTags
    ) {
    }

    /** Precompiled item tag + matching block tag (1.20.1 defines shulker_boxes only as a block tag). */
    private record TagPair(TagKey<Item> itemTag, TagKey<Block> blockTag) {
    }

    private record TagValue(TagPair pair, long value) {
    }

    private static final Map<ResourceLocation, TagPair> TAG_PAIR_CACHE =
            Collections.synchronizedMap(new LinkedHashMap<>(128, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(final Map.Entry<ResourceLocation, TagPair> eldest) {
                    return size() > 512;
                }
            });

    /**
     * Fully compiled view of config + datapack sell rules, rebuilt only on config/datapack reload.
     * Item-level memoization lives inside this snapshot so tag/datapack reloads invalidate automatically.
     */
    private static final class CompiledRules {
        private final long configVersion;
        private final ValueTables datapack;
        private final ParsedConfig config;
        private final ParsedConfigView blacklistView;
        private final List<TagPair> blacklistTagPairs;
        private final List<TagValue> configTagValues;
        private final List<TagValue> datapackTagValues;
        private final Map<Item, Long> unitValueCache = new HashMap<>();
        private final Map<Item, Boolean> blacklistCache = new HashMap<>();

        private CompiledRules(final long configVersion, final ValueTables datapack, final ParsedConfig config) {
            this.configVersion = configVersion;
            this.datapack = datapack;
            this.config = config;
            Set<ResourceLocation> items = new LinkedHashSet<>(config.blacklistItems());
            items.addAll(datapack.datapackBlacklistItems());
            Set<ResourceLocation> tags = new LinkedHashSet<>(config.blacklistTags());
            tags.addAll(datapack.datapackBlacklistTags());
            this.blacklistView = new ParsedConfigView(Set.copyOf(items), Set.copyOf(tags));
            List<TagPair> blPairs = new ArrayList<>(tags.size());
            for (ResourceLocation tagId : tags) {
                blPairs.add(tagPair(tagId));
            }
            this.blacklistTagPairs = List.copyOf(blPairs);
            List<TagValue> cfgVals = new ArrayList<>(config.tags().size());
            for (Map.Entry<ResourceLocation, Long> e : config.tags()) {
                cfgVals.add(new TagValue(tagPair(e.getKey()), e.getValue()));
            }
            this.configTagValues = List.copyOf(cfgVals);
            List<TagValue> dpVals = new ArrayList<>(datapack.datapackTags().size());
            for (Map.Entry<ResourceLocation, Long> e : datapack.datapackTags().entrySet()) {
                dpVals.add(new TagValue(tagPair(e.getKey()), e.getValue()));
            }
            this.datapackTagValues = List.copyOf(dpVals);
        }
    }

    private static volatile ValueTables tables = ValueTables.empty();
    private static volatile Map<ResourceLocation, Long> defaults;
    private static volatile ParsedConfig cachedConfig;
    private static volatile CompiledRules compiledRules;

    private ItemValueService() {
    }

    /** Drops compiled sell-rule caches (called on server config load/reload). */
    public static void invalidateCaches() {
        cachedConfig = null;
        compiledRules = null;
    }

    static void applyDatapackTables(final ValueTables newTables) {
        tables = Objects.requireNonNull(newTables, "newTables");
        compiledRules = null;
    }

    private static TagPair tagPair(final ResourceLocation tagId) {
        return TAG_PAIR_CACHE.computeIfAbsent(tagId, id ->
                new TagPair(TagKey.create(Registries.ITEM, id), TagKey.create(Registries.BLOCK, id)));
    }

    private static CompiledRules rules() {
        long cfgVer = SkyllaConfig.configVersion();
        ValueTables dp = tables;
        CompiledRules rules = compiledRules;
        if (rules != null && rules.configVersion == cfgVer && rules.datapack == dp) {
            return rules;
        }
        synchronized (ItemValueService.class) {
            rules = compiledRules;
            if (rules != null && rules.configVersion == cfgVer && rules.datapack == dp) {
                return rules;
            }
            rules = new CompiledRules(cfgVer, dp, config());
            compiledRules = rules;
            return rules;
        }
    }

    public static ValueTables currentTables() {
        return tables;
    }

    private static Map<ResourceLocation, Long> defaults() {
        Map<ResourceLocation, Long> map = defaults;
        if (map == null) {
            map = buildDefaults();
            defaults = map;
        }
        return map;
    }

    private static void put(final Map<ResourceLocation, Long> map, final Item item, final long value) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        if (id != null) {
            map.put(id, value);
        }
    }

    /** Curated vanilla+ baseline prices (coins per undamaged item). Junk blocks intentionally have no value. */
    private static Map<ResourceLocation, Long> buildDefaults() {
        Map<ResourceLocation, Long> m = new LinkedHashMap<>();
        // Ores, gems & ingots
        put(m, Items.COAL, 2L);
        put(m, Items.CHARCOAL, 1L);
        put(m, Items.RAW_COPPER, 1L);
        put(m, Items.COPPER_INGOT, 1L);
        put(m, Items.RAW_IRON, 4L);
        put(m, Items.IRON_INGOT, 4L);
        put(m, Items.IRON_NUGGET, 1L);
        put(m, Items.RAW_GOLD, 6L);
        put(m, Items.GOLD_INGOT, 6L);
        put(m, Items.GOLD_NUGGET, 1L);
        put(m, Items.REDSTONE, 2L);
        put(m, Items.LAPIS_LAZULI, 3L);
        put(m, Items.QUARTZ, 2L);
        put(m, Items.AMETHYST_SHARD, 4L);
        put(m, Items.DIAMOND, 25L);
        put(m, Items.EMERALD, 15L);
        put(m, Items.ANCIENT_DEBRIS, 100L);
        put(m, Items.NETHERITE_SCRAP, 100L);
        put(m, Items.NETHERITE_INGOT, 400L);
        put(m, Items.ECHO_SHARD, 50L);

        // Mob drops
        put(m, Items.ROTTEN_FLESH, 1L);
        put(m, Items.BONE, 1L);
        put(m, Items.STRING, 1L);
        put(m, Items.SPIDER_EYE, 2L);
        put(m, Items.FERMENTED_SPIDER_EYE, 4L);
        put(m, Items.GUNPOWDER, 2L);
        put(m, Items.ARROW, 1L);
        put(m, Items.SLIME_BALL, 3L);
        put(m, Items.LEATHER, 2L);
        put(m, Items.RABBIT_HIDE, 1L);
        put(m, Items.RABBIT_FOOT, 15L);
        put(m, Items.ENDER_PEARL, 10L);
        put(m, Items.BLAZE_ROD, 12L);
        put(m, Items.BLAZE_POWDER, 6L);
        put(m, Items.GHAST_TEAR, 30L);
        put(m, Items.MAGMA_CREAM, 6L);
        put(m, Items.PHANTOM_MEMBRANE, 8L);
        put(m, Items.PRISMARINE_SHARD, 3L);
        put(m, Items.PRISMARINE_CRYSTALS, 4L);
        put(m, Items.NAUTILUS_SHELL, 25L);
        put(m, Items.HEART_OF_THE_SEA, 100L);
        put(m, Items.SHULKER_SHELL, 20L);
        put(m, Items.SCUTE, 10L);
        put(m, Items.INK_SAC, 1L);
        put(m, Items.GLOW_INK_SAC, 3L);
        put(m, Items.GLOWSTONE_DUST, 2L);
        put(m, Items.TOTEM_OF_UNDYING, 150L);

        // Farming & food
        put(m, Items.WHEAT, 1L);
        put(m, Items.CARROT, 1L);
        put(m, Items.POTATO, 1L);
        put(m, Items.BEETROOT, 1L);
        put(m, Items.SUGAR_CANE, 1L);
        put(m, Items.CACTUS, 1L);
        put(m, Items.PUMPKIN, 2L);
        put(m, Items.MELON_SLICE, 1L);
        put(m, Items.APPLE, 2L);
        put(m, Items.SWEET_BERRIES, 1L);
        put(m, Items.GLOW_BERRIES, 2L);
        put(m, Items.COCOA_BEANS, 2L);
        put(m, Items.NETHER_WART, 2L);
        put(m, Items.HONEYCOMB, 3L);
        put(m, Items.WHITE_WOOL, 2L);
        put(m, Items.BEEF, 2L);
        put(m, Items.PORKCHOP, 2L);
        put(m, Items.MUTTON, 2L);
        put(m, Items.CHICKEN, 2L);
        put(m, Items.RABBIT, 2L);
        put(m, Items.COD, 1L);
        put(m, Items.SALMON, 2L);
        put(m, Items.EGG, 1L);
        put(m, Items.FEATHER, 1L);
        return Map.copyOf(m);
    }

    private static ParsedConfig config() {
        List<String> overrides = SkyllaConfig.sellValueOverrides();
        List<String> blacklist = SkyllaConfig.sellBlacklist();
        ParsedConfig cached = cachedConfig;
        if (cached != null && cached.rawOverrides().equals(overrides) && cached.rawBlacklist().equals(blacklist)) {
            return cached;
        }

        Map<ResourceLocation, Long> items = new LinkedHashMap<>();
        List<Map.Entry<ResourceLocation, Long>> tags = new ArrayList<>();
        for (String entry : overrides) {
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq == entry.length() - 1) {
                Skylla.LOGGER.warn("Ignoring malformed economy.selling.itemValueOverrides entry '{}'", entry);
                continue;
            }
            ItemSelector selector = ItemSelector.parse(entry.substring(0, eq));
            Long value = parseValue(entry.substring(eq + 1));
            if (selector == null || value == null) {
                Skylla.LOGGER.warn("Ignoring invalid economy.selling.itemValueOverrides entry '{}'", entry);
                continue;
            }
            if (selector.tag()) {
                tags.add(Map.entry(selector.id(), value));
            } else {
                items.put(selector.id(), value);
            }
        }

        Set<ResourceLocation> blacklistItems = new LinkedHashSet<>();
        Set<ResourceLocation> blacklistTags = new LinkedHashSet<>();
        blacklistItems.add(PlatformCompat.id("minecraft", "air"));
        for (String entry : blacklist) {
            ItemSelector selector = ItemSelector.parse(entry);
            if (selector == null) {
                Skylla.LOGGER.warn("Ignoring invalid economy.selling.blacklist entry '{}'", entry);
            } else if (selector.tag()) {
                blacklistTags.add(selector.id());
            } else {
                blacklistItems.add(selector.id());
            }
        }

        ParsedConfig parsed = new ParsedConfig(
                List.copyOf(overrides), Map.copyOf(items), List.copyOf(tags),
                List.copyOf(blacklist), Set.copyOf(blacklistItems), Set.copyOf(blacklistTags));
        cachedConfig = parsed;
        return parsed;
    }

    public static Long parseValue(final String raw) {
        try {
            long parsed = Long.parseLong(raw.trim());
            if (parsed < 0L) {
                return null;
            }
            return Math.min(MAX_UNIT_VALUE, parsed);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static boolean isBlacklisted(final ItemStack stack, final ParsedConfigView view) {
        if (stack.isEmpty()) {
            return true;
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || view.blacklistItems().contains(id)) {
            return true;
        }
        for (ResourceLocation tag : view.blacklistTags()) {
            if (matchesTag(stack, tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlacklistedFast(final ItemStack stack, final CompiledRules rules) {
        if (stack.isEmpty()) {
            return true;
        }
        Item item = stack.getItem();
        synchronized (rules) {
            Boolean cached = rules.blacklistCache.get(item);
            if (cached != null) {
                return cached;
            }
        }
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        boolean blocked = id == null || rules.blacklistView.blacklistItems().contains(id);
        if (!blocked) {
            for (TagPair pair : rules.blacklistTagPairs) {
                if (matchesTag(stack, pair)) {
                    blocked = true;
                    break;
                }
            }
        }
        synchronized (rules) {
            rules.blacklistCache.put(item, blocked);
        }
        return blocked;
    }

    /** Read-only view of combined config + datapack blacklist entries (usable from client snapshots too). */
    public record ParsedConfigView(Set<ResourceLocation> blacklistItems, Set<ResourceLocation> blacklistTags) {
    }

    private static ParsedConfigView serverBlacklistView() {
        return rules().blacklistView;
    }

    /** Resolves the unscaled base unit value of an item (0 if unsellable/unvalued). Blacklist is checked separately. */
    public static long baseUnitValue(final ItemStack stack) {
        if (stack.isEmpty()) {
            return 0L;
        }
        CompiledRules rules = rules();
        Item item = stack.getItem();
        synchronized (rules) {
            Long cached = rules.unitValueCache.get(item);
            if (cached != null) {
                return cached;
            }
        }
        long resolved = resolveBaseUnitValue(stack, rules);
        synchronized (rules) {
            if (rules.unitValueCache.size() < 16_384) {
                rules.unitValueCache.put(item, resolved);
            }
        }
        return resolved;
    }

    private static long resolveBaseUnitValue(final ItemStack stack, final CompiledRules rules) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) {
            return 0L;
        }
        Long configItem = rules.config.items().get(id);
        if (configItem != null) {
            return configItem;
        }
        if (!rules.configTagValues.isEmpty()) {
            long bestConfigTag = -1L;
            for (TagValue entry : rules.configTagValues) {
                if (matchesTag(stack, entry.pair())) {
                    bestConfigTag = Math.max(bestConfigTag, entry.value());
                }
            }
            if (bestConfigTag >= 0L) {
                return bestConfigTag;
            }
        }

        Long dpItem = rules.datapack.datapackItems().get(id);
        if (dpItem != null) {
            return dpItem;
        }
        if (!rules.datapackTagValues.isEmpty()) {
            long bestDpTag = -1L;
            for (TagValue entry : rules.datapackTagValues) {
                if (matchesTag(stack, entry.pair())) {
                    bestDpTag = Math.max(bestDpTag, entry.value());
                }
            }
            if (bestDpTag >= 0L) {
                return bestDpTag;
            }
        }
        return defaults().getOrDefault(id, 0L);
    }

    private static boolean matchesTag(final ItemStack stack, final TagPair pair) {
        if (stack.is(pair.itemTag())) {
            return true;
        }
        return stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock().defaultBlockState().is(pair.blockTag());
    }

    /**
     * Matches a tag selector against item tags and, for {@link BlockItem}s, block tags of the same ID.
     * Vanilla 1.20.1 defines several tags (such as {@code minecraft:shulker_boxes}) only as block tags.
     */
    public static boolean matchesTag(final ItemStack stack, final ResourceLocation tagId) {
        return matchesTag(stack, tagPair(tagId));
    }

    /** True if the stack carries bundle items or block-entity/container data that could destroy stored items. */
    public static boolean hasContainerContents(final ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return false;
        }
        if (tag.contains("Items", Tag.TAG_LIST) && !tag.getList("Items", Tag.TAG_COMPOUND).isEmpty()) {
            return true;
        }
        if (tag.contains("BlockEntityTag", Tag.TAG_COMPOUND) && !tag.getCompound("BlockEntityTag").isEmpty()) {
            return true;
        }
        return false;
    }

    /** Remaining durability fraction in [0, 1]; returns 1.0 for non-damageable stacks. */
    public static double remainingDurabilityFactor(final ItemStack stack) {
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
            return 1.0D;
        }
        int remaining = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
        return SkyllaConfig.clampDouble((double) remaining / (double) stack.getMaxDamage(), 0.0D, 1.0D);
    }

    /**
     * Pure overflow-safe payout calculation for {@code count} items at {@code durabilityFactor}.
     * Never returns 0 for a sellable item when base > 0, factor > 0, and multiplier > 0.
     */
    public static long computePayout(
            final long baseUnitValue,
            final int count,
            final double durabilityFactor,
            final double multiplier) {
        if (baseUnitValue <= 0L || count <= 0 || !(durabilityFactor > 0.0D) || !(multiplier > 0.0D)) {
            return 0L;
        }
        double perItem = baseUnitValue * SkyllaConfig.clampDouble(durabilityFactor, 0.0D, 1.0D)
                * SkyllaConfig.clampDouble(multiplier, 0.0D, 100.0D);
        long perItemCoins = Math.max(1L, doubleToSaturatedLong(Math.round(perItem)));
        return safeMultiply(perItemCoins, count);
    }

    private static long safeMultiply(final long a, final long b) {
        if (a > 0L && b > Long.MAX_VALUE / a) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }

    private static long doubleToSaturatedLong(final double value) {
        if (Double.isNaN(value) || value <= 0.0D) {
            return 0L;
        }
        if (value >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) value;
    }

    /** Evaluates {@code requestedCount} items from {@code stack} using full server config/datapack rules. */
    public static SaleQuote quote(final ItemStack stack, final int requestedCount) {
        if (!SkyllaConfig.sellingEnabled()) {
            return SaleQuote.rejected(SaleResult.SELLING_DISABLED);
        }
        CompiledRules rules = rules();
        return quoteWithRules(
                stack,
                requestedCount,
                baseUnitValue(stack),
                isBlacklistedFast(stack, rules),
                SkyllaConfig.sellAllowEnchanted(),
                SkyllaConfig.sellAllowDamaged(),
                SkyllaConfig.sellScaleByDurability(),
                SkyllaConfig.sellPayoutMultiplier());
    }

    /** Pure rule evaluator shared by the server and by client previews using synced server rules. */
    public static SaleQuote quoteWithRules(
            final ItemStack stack,
            final int requestedCount,
            final long baseValue,
            final boolean blacklisted,
            final boolean allowEnchanted,
            final boolean allowDamaged,
            final boolean scaleByDurability,
            final double multiplier) {
        if (stack.isEmpty()) {
            return SaleQuote.rejected(SaleResult.EMPTY);
        }
        if (blacklisted) {
            return SaleQuote.rejected(SaleResult.BLACKLISTED);
        }
        if (hasContainerContents(stack)) {
            return SaleQuote.rejected(SaleResult.CONTAINER_NOT_EMPTY_SAFE);
        }
        if (!allowEnchanted && stack.isEnchanted()) {
            return SaleQuote.rejected(SaleResult.ENCHANTED_PROTECTED);
        }
        double remaining = remainingDurabilityFactor(stack);
        if (stack.isDamageableItem() && remaining < 1.0D && !allowDamaged) {
            return SaleQuote.rejected(SaleResult.DAMAGED_NOT_ALLOWED);
        }
        if (baseValue <= 0L || !(multiplier > 0.0D)) {
            return SaleQuote.rejected(SaleResult.NO_VALUE);
        }
        int count = Math.max(1, Math.min(requestedCount, stack.getCount()));
        double factor = scaleByDurability ? remaining : 1.0D;
        long unitPayout = computePayout(baseValue, 1, factor, multiplier);
        long total = computePayout(baseValue, count, factor, multiplier);
        if (unitPayout <= 0L || total <= 0L) {
            return SaleQuote.rejected(SaleResult.NO_VALUE);
        }
        return new SaleQuote(SaleResult.SOLD, baseValue, factor, unitPayout, total, count);
    }

    /** Builds the complete effective item value table (post-blacklist, pre-multiplier) for client sync. */
    public static Map<ResourceLocation, Long> effectiveSellableValues() {
        ParsedConfigView blacklist = serverBlacklistView();
        Map<ResourceLocation, Long> result = new LinkedHashMap<>();
        for (Item item : ForgeRegistries.ITEMS.getValues()) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
            if (id == null || blacklist.blacklistItems().contains(id)) {
                continue;
            }
            ItemStack probe = new ItemStack(item);
            if (isBlacklisted(probe, blacklist)) {
                continue;
            }
            long value = baseUnitValue(probe);
            if (value > 0L) {
                result.put(id, value);
            }
        }
        return Map.copyOf(result);
    }

    public static ParsedConfigView currentBlacklistView() {
        return serverBlacklistView();
    }
}
