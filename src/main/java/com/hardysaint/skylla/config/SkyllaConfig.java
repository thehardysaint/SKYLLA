package com.hardysaint.skylla.config;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.SkyllaRunes;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

/**
 * Server-authoritative configuration for SKYLLA.
 *
 * <p>Registered as {@link ModConfig.Type#SERVER}, so dedicated servers own the values and Forge
 * automatically syncs them to connected clients for accurate tooltips and GUI displays.
 * Values are both range-validated by Forge and defensively clamped at read time so hand-edited
 * or corrupted TOML values (including NaN/Infinity) can never break gameplay or balances.</p>
 *
 * <p>Never call getters from static initializers or mod construction: Forge config values are
 * only readable after the config file has loaded.</p>
 */
public final class SkyllaConfig {
    public static final ForgeConfigSpec SERVER_SPEC;

    private static final ForgeConfigSpec.BooleanValue REQUIRE_ACTIVATION;
    private static final ForgeConfigSpec.BooleanValue AUTO_ACTIVATE_ON_UNLOCK;
    private static final ForgeConfigSpec.IntValue MAX_ACTIVE_RUNES;
    private static final ForgeConfigSpec.BooleanValue SHOW_ABILITY_EFFECTS;
    private static final ForgeConfigSpec.BooleanValue ANNOUNCE_UNLOCKS;

    private static final ForgeConfigSpec.BooleanValue LIFESTEAL_ENABLED;
    private static final ForgeConfigSpec.DoubleValue LIFESTEAL_HEALING_PER_HIT;
    private static final ForgeConfigSpec.BooleanValue LIFESTEAL_ALLOW_PROJECTILES;

    private static final ForgeConfigSpec.BooleanValue SHURA_ENABLED;
    private static final ForgeConfigSpec.DoubleValue SHURA_CHANCE_PERCENT;
    private static final ForgeConfigSpec.EnumValue<ShuraHealMode> SHURA_HEAL_MODE;
    private static final ForgeConfigSpec.DoubleValue SHURA_HEAL_PERCENT_OF_MAX;
    private static final ForgeConfigSpec.DoubleValue SHURA_FLAT_HEAL_AMOUNT;
    private static final ForgeConfigSpec.BooleanValue SHURA_ALLOW_PROJECTILES;

    private static final ForgeConfigSpec.BooleanValue EXECUTION_ENABLED;
    private static final ForgeConfigSpec.DoubleValue EXECUTION_HEALTH_THRESHOLD_PERCENT;
    private static final ForgeConfigSpec.DoubleValue EXECUTION_BONUS_DAMAGE_PERCENT;
    private static final ForgeConfigSpec.BooleanValue EXECUTION_ALLOW_PROJECTILES;

    private static final ForgeConfigSpec.BooleanValue BLOODRUSH_ENABLED;
    private static final ForgeConfigSpec.DoubleValue BLOODRUSH_DURATION_SECONDS;
    private static final ForgeConfigSpec.IntValue BLOODRUSH_SPEED_AMPLIFIER;
    private static final ForgeConfigSpec.IntValue BLOODRUSH_STRENGTH_AMPLIFIER;
    private static final ForgeConfigSpec.BooleanValue BLOODRUSH_ALLOW_PROJECTILES;

    private static final ForgeConfigSpec.BooleanValue AEGIS_ENABLED;
    private static final ForgeConfigSpec.DoubleValue AEGIS_TRIGGER_MAX_HEALTH_PERCENT;
    private static final ForgeConfigSpec.DoubleValue AEGIS_ABSORB_PERCENT;
    private static final ForgeConfigSpec.DoubleValue AEGIS_COOLDOWN_SECONDS;

    private static final ForgeConfigSpec.BooleanValue STONEGUARD_ENABLED;
    private static final ForgeConfigSpec.DoubleValue STONEGUARD_DAMAGE_REDUCTION_PERCENT;

    /** Open/closed per-rune lookups so new runes need no branches in runeEnabled/defaultStorePrice. */
    private static final java.util.Map<ResourceLocation, ForgeConfigSpec.BooleanValue> RUNE_ENABLED_FLAGS =
            new java.util.HashMap<>();
    private static final java.util.Map<ResourceLocation, ForgeConfigSpec.LongValue> RUNE_STORE_PRICES =
            new java.util.HashMap<>();

    private static final ForgeConfigSpec.LongValue STARTING_RUNIC_COINS;
    private static final ForgeConfigSpec.BooleanValue STORE_ENABLED;
    private static final ForgeConfigSpec.BooleanValue CHESTS_ENABLED;
    private static final ForgeConfigSpec.LongValue LIFESTEAL_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue SHURA_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue EXECUTION_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue BLOODRUSH_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue STONEGUARD_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue AEGIS_STORE_PRICE;

    private static final ForgeConfigSpec.BooleanValue SELLING_ENABLED;
    private static final ForgeConfigSpec.DoubleValue SELL_PAYOUT_MULTIPLIER;
    private static final ForgeConfigSpec.BooleanValue SELL_ALLOW_ENCHANTED;
    private static final ForgeConfigSpec.BooleanValue SELL_ALLOW_DAMAGED;
    private static final ForgeConfigSpec.BooleanValue SELL_SCALE_BY_DURABILITY;
    private static final ForgeConfigSpec.BooleanValue SELL_ALLOW_CREATIVE;
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SELL_BLACKLIST;
    private static final ForgeConfigSpec.ConfigValue<java.util.List<? extends String>> SELL_VALUE_OVERRIDES;

    private static final ForgeConfigSpec.BooleanValue ENTITY_KILL_DISCOVERY_ENABLED;
    private static final ForgeConfigSpec.BooleanValue ADVANCEMENT_DISCOVERY_ENABLED;
    private static final ForgeConfigSpec.DoubleValue LIFESTEAL_KILL_DISCOVERY_CHANCE_PERCENT;
    private static final ForgeConfigSpec.DoubleValue SHURA_KILL_DISCOVERY_CHANCE_PERCENT;

    private static final ForgeConfigSpec.BooleanValue TOME_WORLD_LOOT_ENABLED;
    private static final ForgeConfigSpec.DoubleValue TOME_LOOT_CHANCE_MULTIPLIER;
    private static final ForgeConfigSpec.IntValue TOME_SALVAGE_PERCENT_OF_STORE_PRICE;
    private static final ForgeConfigSpec.LongValue TOME_MINIMUM_SALVAGE_COINS;
    private static final ForgeConfigSpec.BooleanValue TOME_ALLOW_DUPLICATE_SALVAGE;

    public enum ShuraHealMode {
        /** Restore health up to the player's current maximum health (initial SKYLLA behavior). */
        FULL,
        /** Heal a configurable fraction of maximum health. */
        PERCENT_OF_MAX,
        /** Heal a configurable flat HP amount, clamped to maximum health. */
        FLAT
    }

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("General rune ownership and activation rules").push("runes");
        REQUIRE_ACTIVATION = builder
                .comment("If true, owned runes must be activated before their abilities apply. "
                        + "If false, every owned rune is always considered active.")
                .define("requireActivation", true);
        AUTO_ACTIVATE_ON_UNLOCK = builder
                .comment("Automatically activate a rune when it is newly unlocked (respects maxActiveRunes).")
                .define("autoActivateOnUnlock", false);
        MAX_ACTIVE_RUNES = builder
                .comment("Maximum number of simultaneously active runes per player. Set to -1 for unlimited.")
                .defineInRange("maxActiveRunes", -1, -1, 1000);
        SHOW_ABILITY_EFFECTS = builder
                .comment("Spawn subtle vanilla particles/sounds and HUD notifications when runes trigger.")
                .define("showAbilityEffects", true);
        ANNOUNCE_UNLOCKS = builder
                .comment("Send a chat announcement to a player when they discover or unlock a rune.")
                .define("announceUnlocks", true);

        builder.comment("Lifesteal — recover health on successful hits against living entities.").push("lifesteal");
        LIFESTEAL_ENABLED = builder.define("enabled", true);
        LIFESTEAL_HEALING_PER_HIT = builder
                .comment("HP restored per successful hit (2.0 HP = 1 heart; 0.5 HP = 1/4 heart).")
                .defineInRange("healingPerHit", 0.5D, 0.0D, 1000.0D);
        LIFESTEAL_ALLOW_PROJECTILES = builder
                .comment("Whether player-owned projectiles (arrows, tridents) also trigger Lifesteal.")
                .define("allowProjectiles", true);
        builder.pop();

        builder.comment("Shura — rare full recovery after killing a living entity.").push("shura");
        SHURA_ENABLED = builder.define("enabled", true);
        SHURA_CHANCE_PERCENT = builder
                .comment("Activation chance per qualifying player kill, in percent (2.0 = 2%).")
                .defineInRange("activationChancePercent", 2.0D, 0.0D, 100.0D);
        SHURA_HEAL_MODE = builder
                .comment("FULL restores to max health; PERCENT_OF_MAX uses healPercentOfMax; FLAT uses flatHealAmount.")
                .defineEnum("healMode", ShuraHealMode.FULL);
        SHURA_HEAL_PERCENT_OF_MAX = builder
                .comment("Used when healMode = PERCENT_OF_MAX (100.0 = full max health).")
                .defineInRange("healPercentOfMax", 100.0D, 0.0D, 100.0D);
        SHURA_FLAT_HEAL_AMOUNT = builder
                .comment("Used when healMode = FLAT, in HP (2.0 HP = 1 heart).")
                .defineInRange("flatHealAmount", 20.0D, 0.0D, 10000.0D);
        SHURA_ALLOW_PROJECTILES = builder
                .comment("Whether player-owned projectile kills can trigger Shura.")
                .define("allowProjectiles", true);
        builder.pop();

        builder.comment("Execution — bonus damage against weakened foes.").push("execution");
        EXECUTION_ENABLED = builder.define("enabled", true);
        EXECUTION_HEALTH_THRESHOLD_PERCENT = builder
                .comment("Targets at or below this percentage of their max health take bonus damage.")
                .defineInRange("healthThresholdPercent", 30.0D, 0.0D, 100.0D);
        EXECUTION_BONUS_DAMAGE_PERCENT = builder
                .comment("Bonus damage dealt to qualifying targets, in percent (25.0 = +25%).")
                .defineInRange("bonusDamagePercent", 25.0D, 0.0D, 500.0D);
        EXECUTION_ALLOW_PROJECTILES = builder
                .comment("Whether player-owned projectiles also benefit from Execution.")
                .define("allowProjectiles", false);
        builder.pop();

        builder.comment("Bloodrush — refreshable Speed and Strength surge on valid kills.").push("bloodrush");
        BLOODRUSH_ENABLED = builder.define("enabled", true);
        BLOODRUSH_DURATION_SECONDS = builder
                .comment("Duration of the kill surge in seconds (refreshed on each qualifying kill).")
                .defineInRange("durationSeconds", 5.0D, 0.0D, 120.0D);
        BLOODRUSH_SPEED_AMPLIFIER = builder
                .comment("Speed amplifier (0 = Speed I, 1 = Speed II).")
                .defineInRange("speedAmplifier", 1, 0, 4);
        BLOODRUSH_STRENGTH_AMPLIFIER = builder
                .comment("Strength amplifier (0 = Strength I, 1 = Strength II).")
                .defineInRange("strengthAmplifier", 0, 0, 4);
        BLOODRUSH_ALLOW_PROJECTILES = builder
                .comment("Whether player-owned projectile kills can trigger Bloodrush.")
                .define("allowProjectiles", true);
        builder.pop();

        builder.comment("Aegis — absorbs part of a single heavy blow, then enters cooldown.").push("aegis");
        AEGIS_ENABLED = builder.define("enabled", true);
        AEGIS_TRIGGER_MAX_HEALTH_PERCENT = builder
                .comment("Minimum incoming hit size (percent of your max health) required to trigger Aegis.")
                .defineInRange("triggerMaxHealthPercent", 25.0D, 1.0D, 100.0D);
        AEGIS_ABSORB_PERCENT = builder
                .comment("Percentage of a qualifying heavy hit absorbed by Aegis (capped at 90%).")
                .defineInRange("absorbPercent", 50.0D, 0.0D, 90.0D);
        AEGIS_COOLDOWN_SECONDS = builder
                .comment("Cooldown in seconds after Aegis absorbs a heavy hit.")
                .defineInRange("cooldownSeconds", 20.0D, 0.0D, 600.0D);
        builder.pop();

        builder.comment("Stoneguard — steady passive damage reduction.").push("stoneguard");
        STONEGUARD_ENABLED = builder.define("enabled", true);
        STONEGUARD_DAMAGE_REDUCTION_PERCENT = builder
                .comment("Passive reduction of living-entity damage, in percent (capped at 80%).")
                .defineInRange("damageReductionPercent", 10.0D, 0.0D, 80.0D);
        builder.pop();

        RUNE_ENABLED_FLAGS.put(SkyllaRunes.LIFESTEAL_ID, LIFESTEAL_ENABLED);
        RUNE_ENABLED_FLAGS.put(SkyllaRunes.SHURA_ID, SHURA_ENABLED);
        RUNE_ENABLED_FLAGS.put(SkyllaRunes.EXECUTION_ID, EXECUTION_ENABLED);
        RUNE_ENABLED_FLAGS.put(SkyllaRunes.BLOODRUSH_ID, BLOODRUSH_ENABLED);
        RUNE_ENABLED_FLAGS.put(SkyllaRunes.AEGIS_ID, AEGIS_ENABLED);
        RUNE_ENABLED_FLAGS.put(SkyllaRunes.STONEGUARD_ID, STONEGUARD_ENABLED);
        builder.pop();

        builder.comment("Runic Coin currency and base Rune Store prices").push("economy");
        STARTING_RUNIC_COINS = builder
                .comment("Runic Coins granted once when a player first joins a world/server.")
                .defineInRange("startingRunicCoins", 100L, 0L, 1_000_000_000L);
        STORE_ENABLED = builder
                .comment("Allow players to buy store-purchasable runes with Runic Coins in the Rune Store.")
                .define("storeEnabled", true);
        CHESTS_ENABLED = builder
                .comment("Allow players to open datapack-defined Rune Chests (weighted rune or 0/20/50% cashback). "
                        + "Tiers are defined in data/<namespace>/skylla/chests/*.json.")
                .define("chestsEnabled", true);
        LIFESTEAL_STORE_PRICE = builder
                .comment("Base Rune Store price of Lifesteal (datapack rune metadata may override).")
                .defineInRange("lifestealStorePrice", 500L, 0L, Long.MAX_VALUE);
        SHURA_STORE_PRICE = builder
                .comment("Base Rune Store price of Shura (datapack rune metadata may override).")
                .defineInRange("shuraStorePrice", 1500L, 0L, Long.MAX_VALUE);
        EXECUTION_STORE_PRICE = builder
                .comment("Base Rune Store price of Execution (datapack rune metadata may override).")
                .defineInRange("executionStorePrice", 800L, 0L, Long.MAX_VALUE);
        BLOODRUSH_STORE_PRICE = builder
                .comment("Base Rune Store price of Bloodrush (datapack rune metadata may override).")
                .defineInRange("bloodrushStorePrice", 1200L, 0L, Long.MAX_VALUE);
        STONEGUARD_STORE_PRICE = builder
                .comment("Base Rune Store price of Stoneguard (datapack rune metadata may override).")
                .defineInRange("stoneguardStorePrice", 600L, 0L, Long.MAX_VALUE);
        AEGIS_STORE_PRICE = builder
                .comment("Base Rune Store price of Aegis (datapack rune metadata may override).")
                .defineInRange("aegisStorePrice", 2200L, 0L, Long.MAX_VALUE);
        RUNE_STORE_PRICES.put(SkyllaRunes.LIFESTEAL_ID, LIFESTEAL_STORE_PRICE);
        RUNE_STORE_PRICES.put(SkyllaRunes.SHURA_ID, SHURA_STORE_PRICE);
        RUNE_STORE_PRICES.put(SkyllaRunes.EXECUTION_ID, EXECUTION_STORE_PRICE);
        RUNE_STORE_PRICES.put(SkyllaRunes.BLOODRUSH_ID, BLOODRUSH_STORE_PRICE);
        RUNE_STORE_PRICES.put(SkyllaRunes.STONEGUARD_ID, STONEGUARD_STORE_PRICE);
        RUNE_STORE_PRICES.put(SkyllaRunes.AEGIS_ID, AEGIS_STORE_PRICE);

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
                        java.util.List.of(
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
                        java.util.List.of(),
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
                .comment("Fallback chance (percent) for an unowned Lifesteal rune to drop from undead hostile kills "
                        + "when no datapack rule overrides the entity. 0 disables the fallback.")
                .defineInRange("lifestealKillChancePercent", 0.5D, 0.0D, 100.0D);
        SHURA_KILL_DISCOVERY_CHANCE_PERCENT = builder
                .comment("Fallback chance (percent) for an unowned Shura rune to drop from boss kills "
                        + "(Ender Dragon, Wither, Warden, Elder Guardian) when no datapack rule overrides the entity.")
                .defineInRange("shuraKillChancePercent", 2.0D, 0.0D, 100.0D);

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

        SERVER_SPEC = builder.build();
    }

    private SkyllaConfig() {
    }

    @SuppressWarnings("removal") // Forge 47.4 backports 1.21's deprecation; ModLoadingContext.get() is still the 1.20.1 API.
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SERVER_SPEC, "skylla-server.toml");
    }

    @SubscribeEvent
    public static void onModConfigEvent(final ModConfigEvent event) {
        if (event.getConfig().getSpec() == SERVER_SPEC) {
            Skylla.LOGGER.debug("Loaded SKYLLA server config ({})", event.getConfig().getFileName());
        }
    }

    public static boolean requireActivation() {
        return REQUIRE_ACTIVATION.get();
    }

    public static boolean autoActivateOnUnlock() {
        return AUTO_ACTIVATE_ON_UNLOCK.get();
    }

    public static int maxActiveRunes() {
        int max = MAX_ACTIVE_RUNES.get();
        return max < 0 ? -1 : max;
    }

    public static boolean showAbilityEffects() {
        return SHOW_ABILITY_EFFECTS.get();
    }

    public static boolean announceUnlocks() {
        return ANNOUNCE_UNLOCKS.get();
    }

    /** Default enabled state from server config for any registered rune (datapacks may override). */
    public static boolean runeEnabled(final ResourceLocation runeId) {
        ForgeConfigSpec.BooleanValue flag = RUNE_ENABLED_FLAGS.get(runeId);
        return flag == null || Boolean.TRUE.equals(flag.get());
    }

    public static boolean lifestealEnabled() {
        return LIFESTEAL_ENABLED.get();
    }

    public static float lifestealHealingPerHit() {
        return clampFloat(LIFESTEAL_HEALING_PER_HIT.get(), 0.0D, 1000.0D);
    }

    public static boolean lifestealAllowProjectiles() {
        return LIFESTEAL_ALLOW_PROJECTILES.get();
    }

    public static boolean shuraEnabled() {
        return SHURA_ENABLED.get();
    }

    /** Returns Shura probability as a fraction in [0.0, 1.0]. */
    public static double shuraActivationChanceFraction() {
        return clampDouble(SHURA_CHANCE_PERCENT.get(), 0.0D, 100.0D) / 100.0D;
    }

    public static double shuraActivationChancePercent() {
        return clampDouble(SHURA_CHANCE_PERCENT.get(), 0.0D, 100.0D);
    }

    public static ShuraHealMode shuraHealMode() {
        ShuraHealMode mode = SHURA_HEAL_MODE.get();
        return mode == null ? ShuraHealMode.FULL : mode;
    }

    public static float shuraHealAmountForMaxHealth(final float maxHealth) {
        return switch (shuraHealMode()) {
            case FULL -> maxHealth;
            case PERCENT_OF_MAX -> (float) (maxHealth * (clampDouble(SHURA_HEAL_PERCENT_OF_MAX.get(), 0.0D, 100.0D) / 100.0D));
            case FLAT -> clampFloat(SHURA_FLAT_HEAL_AMOUNT.get(), 0.0D, 10000.0D);
        };
    }

    public static boolean shuraAllowProjectiles() {
        return SHURA_ALLOW_PROJECTILES.get();
    }

    public static boolean executionEnabled() {
        return EXECUTION_ENABLED.get();
    }

    public static double executionHealthThresholdPercent() {
        return clampDouble(EXECUTION_HEALTH_THRESHOLD_PERCENT.get(), 0.0D, 100.0D);
    }

    public static double executionBonusDamagePercent() {
        return clampDouble(EXECUTION_BONUS_DAMAGE_PERCENT.get(), 0.0D, 500.0D);
    }

    public static boolean executionAllowProjectiles() {
        return EXECUTION_ALLOW_PROJECTILES.get();
    }

    public static boolean bloodrushEnabled() {
        return BLOODRUSH_ENABLED.get();
    }

    public static double bloodrushDurationSeconds() {
        return clampDouble(BLOODRUSH_DURATION_SECONDS.get(), 0.0D, 120.0D);
    }

    public static int bloodrushDurationTicks() {
        return secondsToTicks(bloodrushDurationSeconds());
    }

    public static int bloodrushSpeedAmplifier() {
        return Math.max(0, Math.min(4, BLOODRUSH_SPEED_AMPLIFIER.get()));
    }

    public static int bloodrushStrengthAmplifier() {
        return Math.max(0, Math.min(4, BLOODRUSH_STRENGTH_AMPLIFIER.get()));
    }

    public static boolean bloodrushAllowProjectiles() {
        return BLOODRUSH_ALLOW_PROJECTILES.get();
    }

    public static boolean aegisEnabled() {
        return AEGIS_ENABLED.get();
    }

    public static double aegisTriggerMaxHealthPercent() {
        return clampDouble(AEGIS_TRIGGER_MAX_HEALTH_PERCENT.get(), 1.0D, 100.0D);
    }

    public static double aegisAbsorbPercent() {
        return clampDouble(AEGIS_ABSORB_PERCENT.get(), 0.0D, 90.0D);
    }

    public static double aegisCooldownSeconds() {
        return clampDouble(AEGIS_COOLDOWN_SECONDS.get(), 0.0D, 600.0D);
    }

    public static long aegisCooldownTicks() {
        return secondsToTicks(aegisCooldownSeconds());
    }

    public static boolean stoneguardEnabled() {
        return STONEGUARD_ENABLED.get();
    }

    public static double stoneguardDamageReductionPercent() {
        return clampDouble(STONEGUARD_DAMAGE_REDUCTION_PERCENT.get(), 0.0D, 80.0D);
    }

    private static int secondsToTicks(final double seconds) {
        long ticks = Math.round(Math.max(0.0D, seconds) * 20.0D);
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    public static long startingRunicCoins() {
        return Math.max(0L, STARTING_RUNIC_COINS.get());
    }

    public static long defaultStorePrice(final ResourceLocation runeId, final long fallback) {
        ForgeConfigSpec.LongValue configured = RUNE_STORE_PRICES.get(runeId);
        return configured != null ? Math.max(0L, configured.get()) : Math.max(0L, fallback);
    }

    public static boolean storeEnabled() {
        return STORE_ENABLED.get();
    }

    public static boolean chestsEnabled() {
        return CHESTS_ENABLED.get();
    }

    public static boolean sellingEnabled() {
        return SELLING_ENABLED.get();
    }

    public static double sellPayoutMultiplier() {
        return clampDouble(SELL_PAYOUT_MULTIPLIER.get(), 0.0D, 100.0D);
    }

    public static boolean sellAllowEnchanted() {
        return SELL_ALLOW_ENCHANTED.get();
    }

    public static boolean sellAllowDamaged() {
        return SELL_ALLOW_DAMAGED.get();
    }

    public static boolean sellScaleByDurability() {
        return SELL_SCALE_BY_DURABILITY.get();
    }

    public static boolean sellAllowCreative() {
        return SELL_ALLOW_CREATIVE.get();
    }

    public static java.util.List<String> sellBlacklist() {
        return SELL_BLACKLIST.get().stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public static java.util.List<String> sellValueOverrides() {
        return SELL_VALUE_OVERRIDES.get().stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public static boolean entityKillDiscoveryEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(ENTITY_KILL_DISCOVERY_ENABLED.get());
    }

    public static boolean advancementDiscoveryEnabled() {
        return !SERVER_SPEC.isLoaded() || Boolean.TRUE.equals(ADVANCEMENT_DISCOVERY_ENABLED.get());
    }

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

    private static long floorPercent(final long price, final int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return (price / 100L) * clamped + ((price % 100L) * clamped) / 100L;
    }

    public static double lifestealKillDiscoveryChanceFraction() {
        return clampDouble(LIFESTEAL_KILL_DISCOVERY_CHANCE_PERCENT.get(), 0.0D, 100.0D) / 100.0D;
    }

    public static double shuraKillDiscoveryChanceFraction() {
        return clampDouble(SHURA_KILL_DISCOVERY_CHANCE_PERCENT.get(), 0.0D, 100.0D) / 100.0D;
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
