package com.hardysaint.skylla.config;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Server-authoritative configuration for SKYLLA.
 *
 * <p>Registered as {@link ModConfig.Type#SERVER}: dedicated servers own every value. Combat reads these
 * values directly, while clients receive the exact resolved {@link RuneLevelSpec} per rune through
 * {@code S2CSyncEconomyPacket} so tooltips never depend on a remote client's local config.</p>
 *
 * <p>All 120 built-in runes are tuned per family (24 sections under {@code [families.<name>]}) with
 * {@code enabled}, {@code powerMultiplier}, {@code cooldownMultiplier}, and {@code allowProjectiles}.
 * Individual store prices can be overridden in {@code economy.runePriceOverrides}.</p>
 *
 * <p>Never call unguarded Forge getters from static initializers: config values are only readable after
 * the config file has loaded. Every getter here falls back safely to catalog defaults pre-load.</p>
 */
public final class SkyllaConfig {
    public static final ForgeConfigSpec SERVER_SPEC;

    private record FamilyConfig(
            ForgeConfigSpec.BooleanValue enabled,
            ForgeConfigSpec.DoubleValue powerMultiplier,
            ForgeConfigSpec.DoubleValue cooldownMultiplier,
            ForgeConfigSpec.BooleanValue allowProjectiles) {
    }

    private static final ForgeConfigSpec.BooleanValue REQUIRE_ACTIVATION;
    private static final ForgeConfigSpec.BooleanValue AUTO_ACTIVATE_ON_UNLOCK;
    private static final ForgeConfigSpec.IntValue MAX_ACTIVE_RUNES;
    private static final ForgeConfigSpec.BooleanValue SHOW_ABILITY_EFFECTS;
    private static final ForgeConfigSpec.BooleanValue ANNOUNCE_UNLOCKS;
    private static final ForgeConfigSpec.DoubleValue MAX_TOTAL_DAMAGE_REDUCTION_PERCENT;

    private static final Map<ResourceLocation, FamilyConfig> FAMILY_CONFIGS = new HashMap<>();

    private static final ForgeConfigSpec.LongValue STARTING_RUNIC_COINS;
    private static final ForgeConfigSpec.BooleanValue STORE_ENABLED;
    private static final ForgeConfigSpec.BooleanValue CHESTS_ENABLED;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> RUNE_PRICE_OVERRIDES;

    private static final ForgeConfigSpec.BooleanValue SELLING_ENABLED;
    private static final ForgeConfigSpec.DoubleValue SELL_PAYOUT_MULTIPLIER;
    private static final ForgeConfigSpec.BooleanValue SELL_ALLOW_ENCHANTED;
    private static final ForgeConfigSpec.BooleanValue SELL_ALLOW_DAMAGED;
    private static final ForgeConfigSpec.BooleanValue SELL_SCALE_BY_DURABILITY;
    private static final ForgeConfigSpec.BooleanValue SELL_ALLOW_CREATIVE;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> SELL_BLACKLIST;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> SELL_VALUE_OVERRIDES;

    private static final ForgeConfigSpec.BooleanValue ENTITY_KILL_DISCOVERY_ENABLED;
    private static final ForgeConfigSpec.BooleanValue ADVANCEMENT_DISCOVERY_ENABLED;
    private static final ForgeConfigSpec.DoubleValue LIFESTEAL_KILL_DISCOVERY_CHANCE_PERCENT;
    private static final ForgeConfigSpec.DoubleValue SHURA_KILL_DISCOVERY_CHANCE_PERCENT;

    private static final ForgeConfigSpec.BooleanValue TOME_WORLD_LOOT_ENABLED;
    private static final ForgeConfigSpec.DoubleValue TOME_LOOT_CHANCE_MULTIPLIER;
    private static final ForgeConfigSpec.IntValue TOME_SALVAGE_PERCENT_OF_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue TOME_MINIMUM_SALVAGE_COINS;
    private static final ForgeConfigSpec.BooleanValue TOME_ALLOW_DUPLICATE_SALVAGE;

    private static final ForgeConfigSpec.BooleanValue ASCENSION_ENABLED;
    private static final ForgeConfigSpec.IntValue ASCENSION_RELIC_RESONANCE_BASE;
    private static final ForgeConfigSpec.IntValue ASCENSION_TRANSCENDENT_RESONANCE_BASE;
    private static final ForgeConfigSpec.IntValue ASCENSION_ASCENDANT_RESONANCE_BASE;
    private static final ForgeConfigSpec.IntValue ASCENSION_SOVEREIGN_RESONANCE_BASE;
    private static final ForgeConfigSpec.IntValue ASCENSION_ETERNAL_RESONANCE_BASE;
    private static final ForgeConfigSpec.IntValue ASCENSION_FAMILY_PRICE_DIVISOR;
    private static final ForgeConfigSpec.IntValue ASCENSION_COIN_PERCENT_OF_PREREQ;
    private static final ForgeConfigSpec.LongValue ASCENSION_MIN_COINS;
    private static final ForgeConfigSpec.IntValue ASCENSION_CHEST_RESONANCE_PERCENT;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("General rune ownership and activation rules").push("runes");
        REQUIRE_ACTIVATION = builder
                .comment("If true, owned runes must be activated before their abilities apply. "
                        + "If false, the highest owned level of each rune family is always active.")
                .define("requireActivation", true);
        AUTO_ACTIVATE_ON_UNLOCK = builder
                .comment("Automatically activate a rune when it is newly unlocked (respects maxActiveRunes "
                        + "and replaces any lower active level of the same family).")
                .define("autoActivateOnUnlock", false);
        MAX_ACTIVE_RUNES = builder
                .comment("Maximum number of simultaneously active rune families per player. Set to -1 for unlimited.")
                .defineInRange("maxActiveRunes", -1, -1, 1000);
        SHOW_ABILITY_EFFECTS = builder
                .comment("Spawn subtle vanilla particles/sounds and HUD notifications when runes trigger.")
                .define("showAbilityEffects", true);
        ANNOUNCE_UNLOCKS = builder
                .comment("Send a chat announcement to a player when they discover or unlock a rune.")
                .define("announceUnlocks", true);
        MAX_TOTAL_DAMAGE_REDUCTION_PERCENT = builder
                .comment("Hard cap on combined rune damage reduction from all sources (Stoneguard, Aegis, Nullveil, Undying, "
                        + "etc.) so stacking defensive runes can never grant invulnerability.")
                .defineInRange("maxTotalDamageReductionPercent", 80.0D, 50.0D, 90.0D);
        builder.pop();

        builder.comment("Per-family rune tuning. Each family has levels I–X (Uncommon -> Transcendent -> "
                + "Ascendant -> Sovereign -> Eternal); powerMultiplier scales the primary effect magnitude of "
                + "all ten levels.").push("families");
        for (RuneFamily family : RuneCatalog.families()) {
            builder.push(family.id().getPath());
            ForgeConfigSpec.BooleanValue enabled = builder
                    .comment("Enable every level of the " + family.id().getPath() + " family.")
                    .define("enabled", true);
            ForgeConfigSpec.DoubleValue powerMul = builder
                    .comment("Multiplier on the family's primary magnitude (heal HP, damage %, mitigation %, etc.).")
                    .defineInRange("powerMultiplier", 1.0D, 0.0D, 10.0D);
            ForgeConfigSpec.DoubleValue cdMul = builder
                    .comment("Multiplier on cooldown / pulse interval lengths (1.0 = default, 2.0 = twice as long).")
                    .defineInRange("cooldownMultiplier", 1.0D, 0.1D, 10.0D);
            ForgeConfigSpec.BooleanValue proj = builder
                    .comment("Whether player-owned projectiles (arrows, tridents) trigger offensive effects.")
                    .define("allowProjectiles", family.mechanic().defaultAllowProjectiles());
            FAMILY_CONFIGS.put(family.id(), new FamilyConfig(enabled, powerMul, cdMul, proj));
            builder.pop();
        }
        builder.pop();

        builder.comment("Runic Coin currency and base Rune Store prices").push("economy");
        STARTING_RUNIC_COINS = builder
                .comment("Runic Coins granted once when a player first joins a world/server.")
                .defineInRange("startingRunicCoins", 100L, 0L, 1_000_000_000L);
        STORE_ENABLED = builder
                .comment("Allow players to buy store-purchasable runes (levels I–IV by default) with Runic Coins.")
                .define("storeEnabled", true);
        CHESTS_ENABLED = builder
                .comment("Allow players to open datapack-defined Rune Chests (weighted rune or 0/20/50% cashback). "
                        + "Tiers are defined in data/<namespace>/skylla/chests/*.json.")
                .define("chestsEnabled", true);
        RUNE_PRICE_OVERRIDES = builder
                .comment("Optional per-rune store price overrides in 'namespace:rune=coins' form "
                        + "(e.g. 'skylla:lifesteal_4=6000'). Datapack metadata overrides still take priority.")
                .defineList("runePriceOverrides", List.of(),
                        entry -> entry instanceof String s && s.contains("="));

        builder.comment("Selling inventory items for Runic Coins in the Rune Menu -> Sell view").push("selling");
        SELLING_ENABLED = builder
                .comment("Allow players to sell eligible inventory items for Runic Coins.")
                .define("enabled", true);
        SELL_PAYOUT_MULTIPLIER = builder
                .comment("Global multiplier applied to all item sale payouts (1.0 = 100%). Set to 0 to block all payouts.")
                .defineInRange("payoutMultiplier", 1.0D, 0.0D, 100.0D);
        SELL_ALLOW_ENCHANTED = builder
                .comment("Allow selling enchanted items. False by default to protect valuable gear from accidental sales.")
                .define("allowEnchantedItems", false);
        SELL_ALLOW_DAMAGED = builder
                .comment("Allow selling damageable items that are not at full durability.")
                .define("allowDamagedItems", true);
        SELL_SCALE_BY_DURABILITY = builder
                .comment("Scale damaged-item payouts proportionally to remaining durability (minimum 1 coin per sold item "
                        + "when base value > 0 and payoutMultiplier > 0).")
                .define("scaleByDurability", true);
        SELL_ALLOW_CREATIVE = builder
                .comment("Allow creative-mode players to sell items. False by default so infinite items cannot mint coins.")
                .define("allowCreativeSelling", false);
        SELL_BLACKLIST = builder
                .comment("Items or item tags ('#namespace:tag') that can never be sold, even if given a positive value. "
                        + "Stacks with container contents (bundles, shulker boxes, etc.) are also always rejected.")
                .defineList("blacklist",
                        List.of(
                                "minecraft:air",
                                "minecraft:bedrock",
                                "minecraft:barrier",
                                "minecraft:command_block",
                                "minecraft:nether_star",
                                "minecraft:dragon_egg",
                                "minecraft:elytra",
                                "minecraft:spawner",
                                "skylla:sealed_rune",
                                "#minecraft:shulker_boxes"),
                        entry -> entry instanceof String s && !s.isBlank());
        SELL_VALUE_OVERRIDES = builder
                .comment("Optional per-item or per-tag base value overrides in 'namespace:item=coins' or '#namespace:tag=coins' form. "
                        + "Exact item overrides take priority over tag overrides, which take priority over datapack and built-in values. "
                        + "Set to 0 to make an item unsellable without blacklisting it.")
                .defineList("itemValueOverrides",
                        List.of(),
                        entry -> entry instanceof String s && s.contains("="));
        builder.pop();
        builder.pop();

        builder.comment("Rune discovery through normal gameplay").push("discovery");
        ENTITY_KILL_DISCOVERY_ENABLED = builder
                .comment("Allow eligible hostile mob kills to discover/unlock runes using datapack rules and fallback chances.")
                .define("entityKillDiscoveryEnabled", true);
        ADVANCEMENT_DISCOVERY_ENABLED = builder
                .comment("Allow earning matching advancements to unlock runes via datapack advancement rules.")
                .define("advancementDiscoveryEnabled", true);
        LIFESTEAL_KILL_DISCOVERY_CHANCE_PERCENT = builder
                .comment("Fallback chance (percent) for an undead hostile kill to unlock an unowned tier-I rune "
                        + "when no datapack rule overrides the entity. 0 disables the fallback.")
                .defineInRange("lifestealKillChancePercent", 0.5D, 0.0D, 100.0D);
        SHURA_KILL_DISCOVERY_CHANCE_PERCENT = builder
                .comment("Fallback chance (percent) for a boss kill (Ender Dragon, Wither, Warden, Elder Guardian) "
                        + "to unlock an unowned leveled rune when no datapack rule overrides the entity.")
                .defineInRange("shuraKillChancePercent", 4.0D, 0.0D, 100.0D);

        builder.comment("Sealed Rune Tomes found in world loot chests (data/<namespace>/skylla/loot/*.json)").push("tomes");
        TOME_WORLD_LOOT_ENABLED = builder
                .comment("Inject Sealed Rune Tomes into vanilla/datapack loot tables configured in skylla/loot/*.json.")
                .define("worldLootEnabled", true);
        TOME_LOOT_CHANCE_MULTIPLIER = builder
                .comment("Global multiplier on all datapack tome drop chances (1.0 = default, 0.0 = no world tome drops).")
                .defineInRange("globalChanceMultiplier", 1.0D, 0.0D, 5.0D);
        TOME_ALLOW_DUPLICATE_SALVAGE = builder
                .comment("If true, deciphering a Sealed Rune for an already-owned rune converts it into Runic Coins. "
                        + "If false, duplicate tomes are not consumed and deciphering is refused.")
                .define("allowDuplicateSalvage", true);
        TOME_SALVAGE_PERCENT_OF_STORE_PRICE = builder
                .comment("Duplicate tome salvage payout as a percentage of the rune's effective Rune Store price.")
                .defineInRange("salvagePercentOfStorePrice", 35, 0, 100);
        TOME_MINIMUM_SALVAGE_COINS = builder
                .comment("Minimum Runic Coins awarded when salvaging a duplicate Sealed Rune (when percent > 0).")
                .defineInRange("minimumSalvageCoins", 25L, 0L, 1_000_000_000L);
        builder.pop();
        builder.pop();

        builder.comment("Resonance currency & Rune Ascension (V Mythical -> VI Relic -> ... -> X Eternal)")
                .push("ascension");
        ASCENSION_ENABLED = builder
                .comment("Allow players to ascend an owned rune to the next tier (V->VI, VI->VII, VII->VIII, "
                        + "VIII->IX, IX->X) using Resonance + Runic Coins in the Rune Inspector.")
                .define("enabled", true);
        ASCENSION_RELIC_RESONANCE_BASE = builder
                .comment("Base Resonance cost for V -> VI ascension (plus baseFamilyPrice / familyPriceDivisor).")
                .defineInRange("relicResonanceBase", 40, 0, 100_000);
        ASCENSION_TRANSCENDENT_RESONANCE_BASE = builder
                .comment("Base Resonance cost for VI -> VII ascension (plus baseFamilyPrice / familyPriceDivisor).")
                .defineInRange("transcendentResonanceBase", 120, 0, 1_000_000);
        ASCENSION_ASCENDANT_RESONANCE_BASE = builder
                .comment("Base Resonance cost for VII -> VIII Ascendant ascension (plus baseFamilyPrice / familyPriceDivisor).")
                .defineInRange("ascendantResonanceBase", 450, 0, 5_000_000);
        ASCENSION_SOVEREIGN_RESONANCE_BASE = builder
                .comment("Base Resonance cost for VIII -> IX Sovereign ascension (plus baseFamilyPrice / familyPriceDivisor).")
                .defineInRange("sovereignResonanceBase", 1500, 0, 20_000_000);
        ASCENSION_ETERNAL_RESONANCE_BASE = builder
                .comment("Base Resonance cost for IX -> X Eternal ascension (plus baseFamilyPrice / familyPriceDivisor).")
                .defineInRange("eternalResonanceBase", 5000, 0, 50_000_000);
        ASCENSION_FAMILY_PRICE_DIVISOR = builder
                .comment("Divisor converting a family's base store price into extra Resonance (100 -> +1 per 100 base coins).")
                .defineInRange("familyPriceDivisor", 100, 1, 10_000);
        ASCENSION_COIN_PERCENT_OF_PREREQ = builder
                .comment("Runic Coin cost as a percent of the prerequisite tier's effective reference price, rounded up to 25. "
                        + "The apex steps (VIII/X) impose their own higher floor shares (60/90/150%).")
                .defineInRange("coinPercentOfPrereq", 35, 0, 500);
        ASCENSION_MIN_COINS = builder
                .comment("Minimum Runic Coin cost of any ascension before rounding to 25 "
                        + "(the apex steps also enforce 60k / 250k / 1M coin floors).")
                .defineInRange("minCoins", 1500L, 0L, 1_000_000_000L);
        ASCENSION_CHEST_RESONANCE_PERCENT = builder
                .comment("Resonance earned from rune-yielding Rune Chest opens as a percent of chest price (min 1; 0 disables).")
                .defineInRange("chestResonancePercent", 3, 0, 100);
        builder.pop();

        SERVER_SPEC = builder.build();
    }

    private SkyllaConfig() {
    }

    // ------------------------------------------------------------------ Runtime resolved snapshot

    /**
     * Immutable eager resolution of all config-derived per-rune/family values. Rebuilt ONLY when the
     * server config loads/reloads (or crosses the pre-load -> loaded boundary), never on combat ticks.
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

    private static volatile RuntimeSnapshot runtimeSnapshot;
    private static volatile long configVersion = 1L;

    /** Monotonic version of resolved config state; derived caches compare against this in O(1). */
    public static long configVersion() {
        snapshot();
        return configVersion;
    }

    /** Drops resolved config caches; safe to call after in-memory config edits in tests/tools. */
    public static void invalidateRuntimeCaches() {
        runtimeSnapshot = null;
        com.hardysaint.skylla.rune.ability.AbilityTuning.invalidateServerCache();
        com.hardysaint.skylla.economy.ItemValueService.invalidateCaches();
        com.hardysaint.skylla.economy.EconomyService.invalidateSyncPacketCache();
    }

    private static RuntimeSnapshot snapshot() {
        boolean loaded = SERVER_SPEC.isLoaded();
        RuntimeSnapshot snap = runtimeSnapshot;
        if (snap != null && snap.loaded() == loaded) {
            return snap;
        }
        synchronized (SkyllaConfig.class) {
            snap = runtimeSnapshot;
            if (snap != null && snap.loaded() == loaded) {
                return snap;
            }
            snap = buildSnapshot(loaded);
            runtimeSnapshot = snap;
            configVersion++;
            com.hardysaint.skylla.rune.ability.AbilityTuning.invalidateServerCache();
            com.hardysaint.skylla.economy.ItemValueService.invalidateCaches();
            com.hardysaint.skylla.economy.EconomyService.invalidateSyncPacketCache();
            return snap;
        }
    }

    private static RuntimeSnapshot buildSnapshot(final boolean loaded) {
        Map<ResourceLocation, RuneLevelSpec> specs = new HashMap<>(256);
        Map<ResourceLocation, Boolean> enabled = new HashMap<>(64);
        Map<ResourceLocation, Boolean> projectiles = new HashMap<>(64);
        for (RuneFamily family : RuneCatalog.families()) {
            FamilyConfig cfg = loaded ? FAMILY_CONFIGS.get(family.id()) : null;
            boolean famEnabled = cfg == null || Boolean.TRUE.equals(cfg.enabled().get());
            boolean famProj = cfg == null
                    ? family.mechanic().defaultAllowProjectiles()
                    : Boolean.TRUE.equals(cfg.allowProjectiles().get());
            enabled.put(family.id(), famEnabled);
            projectiles.put(family.id(), famProj);
            double powerMul = cfg == null ? 1.0D : clampDouble(cfg.powerMultiplier().get(), 0.0D, 10.0D);
            double cdMul = cfg == null ? 1.0D : clampDouble(cfg.cooldownMultiplier().get(), 0.1D, 10.0D);
            boolean scaled = powerMul != 1.0D || cdMul != 1.0D;
            for (int lvl = 1; lvl <= RuneLevelSpec.MAX_LEVEL; lvl++) {
                RuneLevelSpec base = family.spec(lvl);
                RuneLevelSpec eff = scaled ? base.scaled(family.mechanic(), powerMul, cdMul) : base;
                specs.put(RuneCatalog.runeId(family.id(), lvl), eff);
            }
        }
        Map<String, Long> prices = new HashMap<>();
        if (loaded) {
            for (String raw : RUNE_PRICE_OVERRIDES.get()) {
                if (raw == null) continue;
                int eq = raw.indexOf('=');
                if (eq <= 0 || eq >= raw.length() - 1) continue;
                try {
                    long value = Math.max(0L, Long.parseLong(raw.substring(eq + 1).trim()));
                    prices.put(raw.substring(0, eq).trim().toLowerCase(Locale.ROOT), value);
                } catch (NumberFormatException ignored) {
                    // Malformed override ignored (validated by config spec).
                }
            }
        }
        List<String> blacklist = loaded
                ? SELL_BLACKLIST.get().stream().map(String::trim).filter(s -> !s.isEmpty()).toList()
                : List.of("skylla:sealed_rune");
        List<String> overrides = loaded
                ? SELL_VALUE_OVERRIDES.get().stream().map(String::trim).filter(s -> !s.isEmpty()).toList()
                : List.of();
        return new RuntimeSnapshot(loaded, Map.copyOf(specs), Map.copyOf(enabled), Map.copyOf(projectiles),
                Map.copyOf(prices), blacklist, overrides);
    }

    @SuppressWarnings("removal") // Forge 47.4 backports 1.21's deprecation; ModLoadingContext.get() is still the 1.20.1 API.
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SERVER_SPEC, "skylla-server.toml");
    }

    @SubscribeEvent
    public static void onModConfigEvent(final ModConfigEvent event) {
        if (event.getConfig().getSpec() == SERVER_SPEC) {
            invalidateRuntimeCaches();
            Skylla.LOGGER.debug("Loaded SKYLLA server config ({})", event.getConfig().getFileName());
        }
    }

    // ------------------------------------------------------------------ Activation & global rules

    public static boolean requireActivation() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(REQUIRE_ACTIVATION.get());
    }

    public static boolean autoActivateOnUnlock() {
        return SERVER_SPEC.isLoaded() && Boolean.TRUE.equals(AUTO_ACTIVATE_ON_UNLOCK.get());
    }

    public static int maxActiveRunes() {
        if (!SERVER_SPEC.isLoaded()) {
            return -1;
        }
        int max = MAX_ACTIVE_RUNES.get();
        return max < 0 ? -1 : max;
    }

    public static boolean showAbilityEffects() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(SHOW_ABILITY_EFFECTS.get());
    }

    public static boolean announceUnlocks() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(ANNOUNCE_UNLOCKS.get());
    }

    public static double maxTotalDamageReductionPercent() {
        return SERVER_SPEC.isLoaded()
                ? clampDouble(MAX_TOTAL_DAMAGE_REDUCTION_PERCENT.get(), 50.0D, 90.0D)
                : 80.0D;
    }

    // ------------------------------------------------------------------ Per-family / per-rune tuning

    /** Default enabled state from server config for any registered rune (datapacks may further override). */
    public static boolean runeEnabled(final ResourceLocation runeId) {
        Boolean cached = snapshot().familyEnabled().get(RuneCatalog.familyKeyOf(runeId));
        return cached == null || cached;
    }

    public static boolean allowProjectiles(final ResourceLocation runeId) {
        Boolean cached = snapshot().familyProjectiles().get(RuneCatalog.familyKeyOf(runeId));
        if (cached != null) {
            return cached;
        }
        return RuneCatalog.familyOfRune(runeId).map(f -> f.mechanic().defaultAllowProjectiles()).orElse(false);
    }

    /** Effective server-adjusted numeric spec for a leveled rune; catalog defaults before config load. */
    public static RuneLevelSpec effectiveSpec(final ResourceLocation runeId) {
        RuneLevelSpec cached = snapshot().specs().get(runeId);
        if (cached != null) {
            return cached;
        }
        Optional<RuneFamily> familyOpt = RuneCatalog.familyOfRune(runeId);
        if (familyOpt.isPresent()) {
            return familyOpt.get().spec(Math.max(1, RuneCatalog.levelOf(runeId)));
        }
        return RuneCatalog.defaultSpec(runeId).orElseGet(() ->
                new RuneLevelSpec(1, 0.0D, 0.0D, 0, 0L, -1, -1, 0, 0));
    }

    // ------------------------------------------------------------------ Economy

    public static long startingRunicCoins() {
        return SERVER_SPEC.isLoaded() ? Math.max(0L, STARTING_RUNIC_COINS.get()) : 100L;
    }

    public static long defaultStorePrice(final ResourceLocation runeId, final long fallback) {
        if (runeId == null) {
            return Math.max(0L, fallback);
        }
        Long override = snapshot().priceOverrides().get(runeId.toString());
        return override != null ? override : Math.max(0L, fallback);
    }

    public static boolean storeEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(STORE_ENABLED.get());
    }

    public static boolean chestsEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(CHESTS_ENABLED.get());
    }

    public static boolean sellingEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(SELLING_ENABLED.get());
    }

    public static double sellPayoutMultiplier() {
        return SERVER_SPEC.isLoaded() ? clampDouble(SELL_PAYOUT_MULTIPLIER.get(), 0.0D, 100.0D) : 1.0D;
    }

    public static boolean sellAllowEnchanted() {
        return SERVER_SPEC.isLoaded() && Boolean.TRUE.equals(SELL_ALLOW_ENCHANTED.get());
    }

    public static boolean sellAllowDamaged() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(SELL_ALLOW_DAMAGED.get());
    }

    public static boolean sellScaleByDurability() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(SELL_SCALE_BY_DURABILITY.get());
    }

    public static boolean sellAllowCreative() {
        return SERVER_SPEC.isLoaded() && Boolean.TRUE.equals(SELL_ALLOW_CREATIVE.get());
    }

    public static List<String> sellBlacklist() {
        return snapshot().sellBlacklist();
    }

    public static List<String> sellValueOverrides() {
        return snapshot().sellValueOverrides();
    }

    // ------------------------------------------------------------------ Discovery

    public static boolean entityKillDiscoveryEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(ENTITY_KILL_DISCOVERY_ENABLED.get());
    }

    public static boolean advancementDiscoveryEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(ADVANCEMENT_DISCOVERY_ENABLED.get());
    }

    public static double lifestealKillDiscoveryChanceFraction() {
        double pct = SERVER_SPEC.isLoaded()
                ? clampDouble(LIFESTEAL_KILL_DISCOVERY_CHANCE_PERCENT.get(), 0.0D, 100.0D) : 0.5D;
        return pct / 100.0D;
    }

    public static double shuraKillDiscoveryChanceFraction() {
        double pct = SERVER_SPEC.isLoaded()
                ? clampDouble(SHURA_KILL_DISCOVERY_CHANCE_PERCENT.get(), 0.0D, 100.0D) : 4.0D;
        return pct / 100.0D;
    }

    // ------------------------------------------------------------------ Tomes

    public static boolean tomeWorldLootEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(TOME_WORLD_LOOT_ENABLED.get());
    }

    public static double tomeLootChanceMultiplier() {
        return SERVER_SPEC.isLoaded() ? clampDouble(TOME_LOOT_CHANCE_MULTIPLIER.get(), 0.0D, 5.0D) : 1.0D;
    }

    public static boolean tomeAllowDuplicateSalvage() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(TOME_ALLOW_DUPLICATE_SALVAGE.get());
    }

    public static int tomeSalvagePercentOfStorePrice() {
        return SERVER_SPEC.isLoaded()
                ? Math.max(0, Math.min(100, TOME_SALVAGE_PERCENT_OF_STORE_PRICE.get()))
                : 35;
    }

    public static long tomeMinimumSalvageCoins() {
        return SERVER_SPEC.isLoaded()
                ? Math.max(0L, Math.min(1_000_000_000L, TOME_MINIMUM_SALVAGE_COINS.get()))
                : 25L;
    }

    /** Overflow-safe salvage payout for a duplicate Sealed Rune whose rune has the given store price. */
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

    // ------------------------------------------------------------------ v0.3.0 · Ascension & Resonance

    public static com.hardysaint.skylla.rune.ascension.AscensionRules ascensionRules() {
        if (!SERVER_SPEC.isLoaded()) {
            return com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT;
        }
        return new com.hardysaint.skylla.rune.ascension.AscensionRules(
                Boolean.TRUE.equals(ASCENSION_ENABLED.get()),
                ASCENSION_RELIC_RESONANCE_BASE.get(),
                ASCENSION_TRANSCENDENT_RESONANCE_BASE.get(),
                ASCENSION_ASCENDANT_RESONANCE_BASE.get(),
                ASCENSION_SOVEREIGN_RESONANCE_BASE.get(),
                ASCENSION_ETERNAL_RESONANCE_BASE.get(),
                ASCENSION_FAMILY_PRICE_DIVISOR.get(),
                ASCENSION_COIN_PERCENT_OF_PREREQ.get(),
                ASCENSION_MIN_COINS.get(),
                ASCENSION_CHEST_RESONANCE_PERCENT.get());
    }

    public static boolean ascensionEnabled() {
        return ascensionRules().enabled();
    }

    public static long chestResonance(final long chestPrice) {
        return ascensionRules().chestResonance(chestPrice);
    }

    public static long tomeSalvageResonance(final int level) {
        return com.hardysaint.skylla.rune.ascension.AscensionRules.tomeSalvageResonance(
                level, tomeSalvagePercentOfStorePrice());
    }

    private static long floorPercent(final long price, final int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return (price / 100L) * clamped + ((price % 100L) * clamped) / 100L;
    }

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
