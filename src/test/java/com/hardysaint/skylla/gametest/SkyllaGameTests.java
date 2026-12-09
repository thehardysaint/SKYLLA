package com.hardysaint.skylla.gametest;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.chest.ChestOpenResult;
import com.hardysaint.skylla.chest.ChestOutcome;
import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.chest.ChestTier;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.ClientRuneStatusCache;
import com.hardysaint.skylla.client.HudLayoutMath;
import com.hardysaint.skylla.client.ScissorMath;
import com.hardysaint.skylla.client.HudStatusMath;
import com.hardysaint.skylla.client.RuneAtlasMath;
import com.hardysaint.skylla.client.RuneLiveStatus;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.ActivationResult;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.discovery.DecipherResult;
import com.hardysaint.skylla.discovery.DiscoveryRule;
import com.hardysaint.skylla.discovery.DiscoveryService;
import com.hardysaint.skylla.discovery.DiscoverySource;
import com.hardysaint.skylla.discovery.TomeService;
import com.hardysaint.skylla.item.SealedRuneItem;
import com.hardysaint.skylla.item.SkyllaItems;
import com.hardysaint.skylla.loot.RuneLootRule;
import com.hardysaint.skylla.loot.RuneLootService;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.economy.PurchaseResult;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleResult;
import com.hardysaint.skylla.economy.SaleSummary;
import com.hardysaint.skylla.economy.SellConfirmationPolicy;
import com.hardysaint.skylla.event.CombatEventHandler;
import com.hardysaint.skylla.network.packet.C2SOpenChestPacket;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneFamily;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneTierCurve;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneMechanic;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneListFilter;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneRarity;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import com.hardysaint.skylla.rune.ability.AegisAbility;
import com.hardysaint.skylla.rune.ability.LeveledRuneAbility;
import com.hardysaint.skylla.rune.ability.RuneCooldowns;
import com.hardysaint.skylla.rune.ability.RunePassiveTicker;
import com.hardysaint.skylla.rune.ability.BloodrushAbility;
import com.hardysaint.skylla.rune.ability.RuneMath;
import com.hardysaint.skylla.rune.tree.AtmosphereMath;
import com.hardysaint.skylla.rune.tree.MinimapMath;
import com.hardysaint.skylla.rune.tree.SkillTreeEdge;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import com.hardysaint.skylla.rune.tree.SkillTreeGraphCache;
import com.hardysaint.skylla.rune.tree.SkillTreeNode;
import com.hardysaint.skylla.rune.tree.StarfieldMath;
import com.hardysaint.skylla.rune.tree.TreeCamera;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.ElderGuardian;

import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;

/**
 * Gameplay tests executed on a real headless Forge dedicated server via {@code runGameTestServer}.
 *
 * <p>These exercise real capabilities, the real Forge event bus, and vanilla {@code LivingEntity.hurt()}
 * rather than mocks of SKYLLA logic.</p>
 */
@GameTestHolder(Skylla.MOD_ID)
public final class SkyllaGameTests {
    private static final String TEMPLATE = "empty3x3";
    private static final float EPS = 1.0E-4F;

    private SkyllaGameTests() {
    }

    private static ServerPlayer newServerPlayer(final GameTestHelper helper) {
        ServerPlayer player = new ServerPlayer(
                helper.getLevel().getServer(),
                helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "skylla_test"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos abs = helper.absolutePos(new BlockPos(1, 1, 1));
        player.setPos(abs.getX() + 0.5D, abs.getY(), abs.getZ() + 0.5D);
        return player;
    }

    private static ServerPlayer mockPlayerAt(final GameTestHelper helper) {
        return newServerPlayer(helper);
    }

    private static PlayerRuneProfile profileOf(final GameTestHelper helper, final ServerPlayer player) {
        PlayerRuneProfile profile = PlayerProfileCapability.get(player).orElse(null);
        helper.assertTrue(profile != null, "Player capability was not attached");
        return profile;
    }

    @GameTest(template = TEMPLATE)
    public static void config_defaults_loaded(final GameTestHelper helper) {
        helper.assertTrue(Math.abs(SkyllaConfig.effectiveSpec(SkyllaRunes.LIFESTEAL_ID).power() - 0.5D) < EPS,
                "Default Lifesteal I heal should be 0.5 HP");
        RuneLevelSpec shuraV = SkyllaConfig.effectiveSpec(SkyllaRunes.id("shura", 5));
        helper.assertTrue(Math.abs(shuraV.secondary() - 2.0D) < 1.0E-6D && Math.abs(shuraV.power() - 100.0D) < 1.0E-6D,
                "Shura V should match legacy 2% full heal");
        helper.assertTrue(Math.abs(SkyllaConfig.maxTotalDamageReductionPercent() - 80.0D) < 1.0E-6D,
                "Global rune damage-reduction cap should default to 80%");
        helper.assertTrue(SkyllaConfig.runeEnabled(SkyllaRunes.id("tempest", 5)), "Built-in families enabled by default");
        helper.assertTrue(SkyllaConfig.requireActivation(), "requireActivation should default to true");
        helper.assertTrue(!SkyllaConfig.autoActivateOnUnlock(), "autoActivateOnUnlock should default to false");
        helper.assertTrue(SkyllaConfig.maxActiveRunes() == -1, "maxActiveRunes should default to unlimited (-1)");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void mythical_rarity_and_rune_registry(final GameTestHelper helper) {
        helper.assertTrue(RuneRegistry.size() == 360, "v0.3.1 must ship 360 runes (36 families x 10 levels)");
        helper.assertTrue(RuneCatalog.familyCount() == 36, "Expected 36 rune families");
        helper.assertTrue(RuneCategories.all().size() == 12, "Expected 12 rune categories");
        RuneDefinition lifesteal = RuneRegistry.get(SkyllaRunes.LIFESTEAL_ID).orElseThrow();
        RuneDefinition shura = RuneRegistry.get(SkyllaRunes.SHURA_ID).orElseThrow();
        RuneDefinition execution = RuneRegistry.get(SkyllaRunes.EXECUTION_ID).orElseThrow();
        RuneDefinition bloodrush = RuneRegistry.get(SkyllaRunes.BLOODRUSH_ID).orElseThrow();
        RuneDefinition aegis = RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow();
        RuneDefinition stoneguard = RuneRegistry.get(SkyllaRunes.STONEGUARD_ID).orElseThrow();

        RuneRarity[] tierRarities = {
                RuneRarity.UNCOMMON, RuneRarity.RARE, RuneRarity.EPIC, RuneRarity.LEGENDARY,
                RuneRarity.MYTHICAL, RuneRarity.RELIC, RuneRarity.TRANSCENDENT,
                RuneRarity.ASCENDANT, RuneRarity.SOVEREIGN, RuneRarity.ETERNAL};
        for (RuneCategory cat : RuneCategories.all()) {
            helper.assertTrue(RuneRegistry.byCategory(cat.id()).size() == 30,
                    cat.id() + " must hold 3 families x 10 levels = 30 runes");
        }
        for (RuneFamily fam : RuneCatalog.families()) {
            var lineage = RuneRegistry.byFamily(fam.id());
            helper.assertTrue(lineage.size() == 10, fam.id() + " must have 10 registered levels");
            long prevPrice = -1L;
            for (int lvl = 1; lvl <= 10; lvl++) {
                RuneDefinition d = RuneRegistry.get(RuneCatalog.runeId(fam.id(), lvl)).orElseThrow();
                helper.assertTrue(d.rarity() == tierRarities[lvl - 1], d.id() + " rarity mismatch");
                helper.assertTrue(d.level() == lvl && d.familyId().equals(fam.id()), d.id() + " lineage mismatch");
                helper.assertTrue(d.romanLevel().equals(RuneCatalog.roman(lvl)), d.id() + " roman level mismatch");
                helper.assertTrue(RuneMetadataService.isStorePurchasable(d) == (lvl < 5),
                        d.id() + " store purchasability mismatch (I-IV purchasable, V-X discovery/ascension-only)");
                long price = RuneMetadataService.storePrice(d);
                helper.assertTrue(price > prevPrice, d.id() + " price must strictly increase across levels");
                prevPrice = price;
            }
        }
        helper.assertTrue(lifesteal.rarity() == RuneRarity.UNCOMMON, "Lifesteal I must be Uncommon");
        helper.assertTrue(RuneRegistry.get(SkyllaRunes.id("shura", 5)).orElseThrow().rarity() == RuneRarity.MYTHICAL,
                "Shura V must be Mythical");
        helper.assertTrue(RuneRarity.MYTHICAL.sortOrder() > RuneRarity.LEGENDARY.sortOrder(),
                "Mythical must sort above Legendary");
        helper.assertTrue(lifesteal.category().id().equals(RuneCategories.VITALITY.id()),
                "Lifesteal must belong to Vitality");
        helper.assertTrue(shura.category().id().equals(RuneCategories.SOUL.id()),
                "Shura must belong to Soul");
        helper.assertTrue(RuneMetadataService.storePrice(lifesteal) == 500L, "Lifesteal default store price must be 500");
        helper.assertTrue(RuneMetadataService.storePrice(shura) == 1500L, "Shura default store price must be 1500");
        helper.assertTrue(RuneMetadataService.storePrice(execution) == 800L, "Execution price must be 800");
        helper.assertTrue(RuneMetadataService.storePrice(bloodrush) == 1200L, "Bloodrush price must be 1200");
        helper.assertTrue(RuneMetadataService.storePrice(stoneguard) == 600L, "Stoneguard price must be 600");
        helper.assertTrue(RuneMetadataService.storePrice(aegis) == 2200L, "Aegis price must be 2200");
        for (RuneDefinition def : RuneRegistry.all()) {
            helper.assertTrue(RuneMetadataService.isEnabled(def), def.id() + " must be enabled by default");
            helper.assertTrue(def.ability() != null && !def.ability().statLines().isEmpty(),
                    def.id() + " must expose live stat lines");
        }
        helper.assertTrue(!execution.ability().allowsProjectiles(), "Execution must be melee-only by default");
        helper.assertTrue(bloodrush.ability().allowsProjectiles(), "Bloodrush must allow projectiles by default");
        helper.assertTrue(!stoneguard.ability().isOffensive() && !aegis.ability().isOffensive(),
                "Defensive runes must not display projectile notes");

        // Client snapshot mirrors server activation semantics without loading client-only classes.
        ClientRuneSnapshot snapshot = new ClientRuneSnapshot(
                1L, 100L, 100L, 0L,
                java.util.Set.of(SkyllaRunes.LIFESTEAL_ID),
                java.util.Set.of(SkyllaRunes.LIFESTEAL_ID),
                java.util.Set.of(),
                java.util.Map.of());
        helper.assertTrue(snapshot.isDiscovered(SkyllaRunes.LIFESTEAL_ID), "Snapshot should report discovered");
        helper.assertTrue(!snapshot.isEffectivelyActive(SkyllaRunes.LIFESTEAL_ID, true),
                "Owned but inactive rune must not be effectively active when activation is required");
        helper.assertTrue(snapshot.isEffectivelyActive(SkyllaRunes.LIFESTEAL_ID, false),
                "Owned rune must be effectively active when activation is not required");
        helper.assertTrue(!snapshot.isEffectivelyActive(SkyllaRunes.SHURA_ID, false),
                "Undiscovered rune must never be effectively active");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void profile_invariants_and_activation_rules(final GameTestHelper helper) {
        PlayerRuneProfile profile = new PlayerRuneProfile();
        helper.assertTrue(profile.grantStartingBalanceIfNeeded(100L), "First starting grant should apply");
        helper.assertTrue(profile.runicCoins() == 100L, "Expected 100 starting coins");
        helper.assertTrue(!profile.grantStartingBalanceIfNeeded(100L), "Starting grant must only apply once");
        helper.assertTrue(profile.runicCoins() == 100L, "Balance changed after duplicate starting grant");

        helper.assertTrue(profile.setActive(SkyllaRunes.LIFESTEAL_ID, true, -1) == ActivationResult.NOT_OWNED,
                "Cannot activate an unowned rune");
        helper.assertTrue(profile.unlock(SkyllaRunes.LIFESTEAL_ID), "First unlock should succeed");
        helper.assertTrue(profile.isDiscovered(SkyllaRunes.LIFESTEAL_ID), "Owning must imply discovered");
        helper.assertTrue(!profile.isEffectivelyActive(SkyllaRunes.LIFESTEAL_ID, true),
                "Unlocking must not implicitly activate when activation is required");
        helper.assertTrue(profile.setActive(SkyllaRunes.LIFESTEAL_ID, true, 1) == ActivationResult.ACTIVATED,
                "Activation of owned rune should succeed");

        profile.unlock(SkyllaRunes.SHURA_ID);
        helper.assertTrue(profile.setActive(SkyllaRunes.SHURA_ID, true, 1) == ActivationResult.MAX_ACTIVE_REACHED,
                "Slot cap of 1 must reject second active rune");
        profile.normalize(1);
        helper.assertTrue(profile.activeRunes().size() == 1, "normalize must enforce slot cap");

        helper.assertTrue(profile.revoke(SkyllaRunes.LIFESTEAL_ID), "Revoke should remove ownership");
        helper.assertTrue(!profile.isOwned(SkyllaRunes.LIFESTEAL_ID), "Revoked rune still owned");
        helper.assertTrue(!profile.isExplicitlyActive(SkyllaRunes.LIFESTEAL_ID), "Revoked rune still active");
        helper.assertTrue(profile.isDiscovered(SkyllaRunes.LIFESTEAL_ID), "Discovery history should survive revoke");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void profile_nbt_round_trip_and_corruption_repair(final GameTestHelper helper) {
        PlayerRuneProfile original = new PlayerRuneProfile();
        original.grantStartingBalanceIfNeeded(250L);
        original.addCoins(75L);
        original.unlock(SkyllaRunes.LIFESTEAL_ID);
        original.setActive(SkyllaRunes.LIFESTEAL_ID, true, -1);
        original.addDiscoveryProgress(Skylla.id("fallback/undead_kills"), 12L);

        CompoundTag nbt = original.saveNBT();
        PlayerRuneProfile restored = new PlayerRuneProfile();
        restored.loadNBT(nbt);

        helper.assertTrue(restored.runicCoins() == 325L, "Coins did not survive NBT round-trip");
        helper.assertTrue(restored.totalCoinsEarned() == 325L, "Earned stat did not survive NBT round-trip");
        helper.assertTrue(restored.startingBalanceGranted(), "Starting flag did not survive NBT round-trip");
        helper.assertTrue(restored.isOwned(SkyllaRunes.LIFESTEAL_ID), "Ownership did not survive NBT round-trip");
        helper.assertTrue(restored.isExplicitlyActive(SkyllaRunes.LIFESTEAL_ID), "Activation did not survive NBT round-trip");
        helper.assertTrue(restored.discoveryProgress().get(Skylla.id("fallback/undead_kills")) == 12L,
                "Discovery progress did not survive NBT round-trip");

        // Hand-corrupted NBT: negative coins, active rune never owned.
        CompoundTag corrupted = new CompoundTag();
        corrupted.putLong("RunicCoins", -500L);
        net.minecraft.nbt.ListTag activeList = new net.minecraft.nbt.ListTag();
        activeList.add(net.minecraft.nbt.StringTag.valueOf(SkyllaRunes.SHURA_ID.toString()));
        corrupted.put("ActiveRunes", activeList);
        PlayerRuneProfile repaired = new PlayerRuneProfile();
        repaired.loadNBT(corrupted);
        helper.assertTrue(repaired.runicCoins() == 0L, "Negative balance was not clamped to 0");
        helper.assertTrue(repaired.activeRunes().isEmpty(), "Active rune without ownership was not pruned");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void player_clone_preserves_profile(final GameTestHelper helper) {
        ServerPlayer oldPlayer = mockPlayerAt(helper);
        ServerPlayer newPlayer = newServerPlayer(helper);
        PlayerRuneProfile oldProfile = profileOf(helper, oldPlayer);
        oldProfile.grantStartingBalanceIfNeeded(100L);
        oldProfile.unlock(SkyllaRunes.LIFESTEAL_ID);
        oldProfile.unlock(SkyllaRunes.SHURA_ID);
        oldProfile.setActive(SkyllaRunes.SHURA_ID, true, -1);

        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(newPlayer, oldPlayer, true));

        PlayerRuneProfile cloned = profileOf(helper, newPlayer);
        helper.assertTrue(cloned.runicCoins() == 100L, "Coins lost on player clone");
        helper.assertTrue(cloned.isOwned(SkyllaRunes.LIFESTEAL_ID), "Lifesteal lost on player clone");
        helper.assertTrue(cloned.isExplicitlyActive(SkyllaRunes.SHURA_ID), "Shura activation lost on player clone");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void coin_math_rejects_invalid_and_never_overflows(final GameTestHelper helper) {
        PlayerRuneProfile profile = new PlayerRuneProfile();
        helper.assertTrue(profile.addCoins(-50L) == 0L, "Negative coin grant must credit 0");
        helper.assertTrue(!profile.trySpendCoins(-1L), "Negative spend must fail");
        helper.assertTrue(!profile.trySpendCoins(1L), "Overspend on 0 balance must fail");

        profile.addCoins(100L);
        helper.assertTrue(!profile.trySpendCoins(101L), "Overspend must fail");
        helper.assertTrue(profile.runicCoins() == 100L, "Failed spend must not change balance");
        helper.assertTrue(profile.trySpendCoins(100L), "Exact spend should succeed");
        helper.assertTrue(profile.runicCoins() == 0L, "Balance should be 0 after exact spend");

        profile.setCoins(Long.MAX_VALUE - 5L);
        long credited = profile.addCoins(100L);
        helper.assertTrue(credited == 5L, "Saturating grant should only credit 5, got " + credited);
        helper.assertTrue(profile.runicCoins() == Long.MAX_VALUE, "Balance overflowed past Long.MAX_VALUE");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_math_probability_and_heal_bounds(final GameTestHelper helper) {
        RandomSource random = RandomSource.create(12345L);
        for (int i = 0; i < 500; i++) {
            helper.assertTrue(!RuneMath.rollChance(random, 0.0D), "0% chance rolled true");
            helper.assertTrue(!RuneMath.rollChance(random, Double.NaN), "NaN chance rolled true");
            helper.assertTrue(RuneMath.rollChance(random, 1.0D), "100% chance rolled false");
        }
        RandomSource seeded = RandomSource.create(987654321L);
        int hits = 0;
        int trials = 20_000;
        for (int i = 0; i < trials; i++) {
            if (RuneMath.rollChance(seeded, 0.02D)) {
                hits++;
            }
        }
        helper.assertTrue(hits >= 250 && hits <= 550,
                "2% roll over 20000 trials far outside expected range: " + hits);

        helper.assertTrue(Math.abs(RuneMath.effectiveHeal(19.8F, 20.0F, 0.5F) - 0.2F) < EPS,
                "Heal must clamp to missing HP");
        helper.assertTrue(RuneMath.effectiveHeal(20.0F, 20.0F, 0.5F) == 0.0F, "Full HP should heal 0");
        helper.assertTrue(RuneMath.effectiveHeal(10.0F, 20.0F, -1.0F) == 0.0F, "Negative heal should be 0");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void lifesteal_requires_ownership_and_activation(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        player.setHealth(10.0F);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        DamageSource attack = player.damageSources().playerAttack(player);

        // 1. Not owned: no healing.
        zombie.invulnerableTime = 0;
        helper.assertTrue(zombie.hurt(attack, 2.0F), "Attack should damage zombie");
        helper.assertTrue(Math.abs(player.getHealth() - 10.0F) < EPS, "Healed without owning Lifesteal");

        // 2. Owned but not activated: no healing.
        ProfileService.unlockRune(player, SkyllaRunes.LIFESTEAL_ID, DiscoverySource.COMMAND);
        helper.assertTrue(profile.isOwned(SkyllaRunes.LIFESTEAL_ID), "Unlock failed");
        zombie.invulnerableTime = 0;
        zombie.hurt(attack, 2.0F);
        helper.assertTrue(Math.abs(player.getHealth() - 10.0F) < EPS, "Healed while Lifesteal inactive");

        // 3. Owned and activated: heals exactly 0.5 HP.
        helper.assertTrue(ProfileService.setRuneActive(player, SkyllaRunes.LIFESTEAL_ID, true) == ActivationResult.ACTIVATED,
                "Activation failed");
        zombie.invulnerableTime = 0;
        zombie.hurt(attack, 2.0F);
        helper.assertTrue(Math.abs(player.getHealth() - 10.5F) < EPS,
                "Expected 10.5 HP after active Lifesteal hit, got " + player.getHealth());

        // 4. Deactivated again: no further healing.
        ProfileService.setRuneActive(player, SkyllaRunes.LIFESTEAL_ID, false);
        zombie.invulnerableTime = 0;
        zombie.hurt(attack, 2.0F);
        helper.assertTrue(Math.abs(player.getHealth() - 10.5F) < EPS, "Healed after deactivating Lifesteal");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void lifesteal_rejects_unsuccessful_and_self_hits_and_clamps_max(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        ProfileService.unlockRune(player, SkyllaRunes.LIFESTEAL_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, SkyllaRunes.LIFESTEAL_ID, true);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        DamageSource attack = player.damageSources().playerAttack(player);

        // Clamped to max health (19.8 + 0.5 -> 20.0, not 20.3).
        player.setHealth(19.8F);
        zombie.invulnerableTime = 0;
        zombie.hurt(attack, 2.0F);
        helper.assertTrue(Math.abs(player.getHealth() - 20.0F) < EPS,
                "Lifesteal exceeded max health: " + player.getHealth());

        // Unsuccessful attack during hurt-invulnerability frames must not heal.
        player.setHealth(10.0F);
        zombie.invulnerableTime = 0;
        boolean firstHit = zombie.hurt(attack, 2.0F);
        boolean blockedHit = zombie.hurt(attack, 2.0F);
        helper.assertTrue(firstHit && !blockedHit, "Expected second equal hit in invulnerability window to fail");
        helper.assertTrue(Math.abs(player.getHealth() - 10.5F) < EPS,
                "Unsuccessful hit triggered Lifesteal: " + player.getHealth());

        // Environmental damage to target (no player attacker) must not heal.
        zombie.invulnerableTime = 0;
        zombie.hurt(player.damageSources().fellOutOfWorld(), 2.0F);
        helper.assertTrue(Math.abs(player.getHealth() - 10.5F) < EPS, "Environmental target damage healed player");

        // Self-inflicted damage event (attacker == target, e.g. own harming splash potion) must not heal.
        DamageSource selfHarm = player.damageSources().indirectMagic(player, player);
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDamageEvent(player, selfHarm, 2.0F));
        helper.assertTrue(Math.abs(player.getHealth() - 10.5F) < EPS,
                "Self-damage event triggered Lifesteal; expected 10.5 HP, got " + player.getHealth());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shura_rejects_unowned_inactive_and_environmental_kills(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        DamageSource attack = player.damageSources().playerAttack(player);

        // Unowned: kill many zombies, health must never change.
        player.setHealth(5.0F);
        for (int i = 0; i < 5; i++) {
            Zombie z = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
            z.invulnerableTime = 0;
            z.hurt(attack, 1000.0F);
            helper.assertTrue(z.isDeadOrDying(), "Zombie should have died");
            z.discard();
        }
        helper.assertTrue(Math.abs(player.getHealth() - 5.0F) < EPS, "Shura healed without ownership");

        // Owned + active, but environmental kill (out of world): Shura must never roll.
        ProfileService.unlockRune(player, SkyllaRunes.SHURA_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, SkyllaRunes.SHURA_ID, true);
        for (int i = 0; i < 100; i++) {
            Zombie z = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
            z.invulnerableTime = 0;
            z.hurt(player.damageSources().fellOutOfWorld(), 1000.0F);
            z.discard();
        }
        helper.assertTrue(Math.abs(player.getHealth() - 5.0F) < EPS, "Environmental kill triggered Shura");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void shura_restores_full_health_when_procced(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        DamageSource attack = player.damageSources().playerAttack(player);
        LivingDeathEvent killEvent = new LivingDeathEvent(zombie, attack);
        var shura = (LeveledRuneAbility) RuneRegistry.get(SkyllaRunes.id("shura", 5)).orElseThrow().ability();

        int procs = 0;
        for (int i = 0; i < 2000; i++) {
            player.setHealth(5.0F);
            shura.onValidKill(player, zombie, killEvent);
            float hp = player.getHealth();
            helper.assertTrue(Math.abs(hp - 5.0F) < EPS || Math.abs(hp - player.getMaxHealth()) < EPS,
                    "Shura must leave HP at 5 or restore to max (20); got " + hp);
            if (hp > 5.0F) {
                procs++;
            }
        }
        // At 2%, P(zero procs in 2000) = 0.98^2000 < 3e-18.
        helper.assertTrue(procs > 0 && procs < 120, "Unexpected Shura proc count in 2000 rolls: " + procs);

        // Already at full health: must never exceed max health.
        player.setHealth(player.getMaxHealth());
        for (int i = 0; i < 200; i++) {
            shura.onValidKill(player, zombie, killEvent);
            helper.assertTrue(player.getHealth() <= player.getMaxHealth(), "Shura overhealed player");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void entity_kill_discovery_tracks_progress(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        DamageSource attack = player.damageSources().playerAttack(player);

        Cow cow = helper.spawn(EntityType.COW, 1, 1, 2);
        cow.invulnerableTime = 0;
        cow.hurt(attack, 1000.0F);
        cow.discard();
        helper.assertTrue(!profile.discoveryProgress().containsKey(Skylla.id("fallback/undead_kills")),
                "Passive cow kill must not count toward undead discovery");

        for (int i = 0; i < 3; i++) {
            Zombie z = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
            z.invulnerableTime = 0;
            z.hurt(attack, 1000.0F);
            z.discard();
        }
        long undeadKills = profile.discoveryProgress().getOrDefault(Skylla.id("fallback/undead_kills"), 0L);
        helper.assertTrue(undeadKills >= 1L && undeadKills <= 3L,
                "Expected between 1 and 3 tracked undead kills, got " + undeadKills);
        if (!profile.isOwned(SkyllaRunes.LIFESTEAL_ID)) {
            helper.assertTrue(undeadKills == 3L, "Unowned Lifesteal should track all 3 undead kills, got " + undeadKills);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_store_purchase_is_atomic_and_validated(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);

        profile.setCoins(499L);
        helper.assertTrue(EconomyService.purchaseRune(player, SkyllaRunes.LIFESTEAL_ID) == PurchaseResult.INSUFFICIENT_COINS,
                "Purchase below price must be rejected");
        helper.assertTrue(profile.runicCoins() == 499L, "Rejected purchase must not deduct coins");
        helper.assertTrue(!profile.isDiscovered(SkyllaRunes.LIFESTEAL_ID), "Rejected purchase must not discover rune");
        helper.assertTrue(!profile.isOwned(SkyllaRunes.LIFESTEAL_ID), "Rejected purchase must not grant rune");

        profile.setCoins(500L);
        helper.assertTrue(EconomyService.purchaseRune(player, SkyllaRunes.LIFESTEAL_ID) == PurchaseResult.PURCHASED,
                "Exact-price purchase should succeed");
        helper.assertTrue(profile.runicCoins() == 0L, "Expected 0 coins after 500-coin purchase");
        helper.assertTrue(profile.totalCoinsSpent() == 500L, "Lifetime spent must record 500");
        helper.assertTrue(profile.isOwned(SkyllaRunes.LIFESTEAL_ID) && profile.isDiscovered(SkyllaRunes.LIFESTEAL_ID),
                "Purchase must grant both discovery and ownership");
        helper.assertTrue(!profile.isExplicitlyActive(SkyllaRunes.LIFESTEAL_ID),
                "Purchase must not auto-activate when autoActivateOnUnlock=false");

        helper.assertTrue(EconomyService.purchaseRune(player, SkyllaRunes.LIFESTEAL_ID) == PurchaseResult.ALREADY_OWNED,
                "Duplicate purchase must be rejected");
        helper.assertTrue(EconomyService.purchaseRune(player, Skylla.id("does_not_exist")) == PurchaseResult.UNKNOWN_RUNE,
                "Unknown rune purchase must be rejected");

        profile.setCoins(1500L);
        helper.assertTrue(EconomyService.purchaseRune(player, SkyllaRunes.SHURA_ID) == PurchaseResult.PURCHASED,
                "Shura purchase at 1500 should succeed");
        helper.assertTrue(profile.runicCoins() == 0L && profile.isOwned(SkyllaRunes.SHURA_ID),
                "Shura purchase must deduct 1500 and grant ownership");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void item_sale_rules_protect_gear_and_scale_durability(final GameTestHelper helper) {
        helper.assertTrue(ItemValueService.baseUnitValue(new ItemStack(Items.DIAMOND)) == 25L, "Diamond base value 25");
        helper.assertTrue(ItemValueService.baseUnitValue(new ItemStack(Items.IRON_INGOT)) == 4L, "Iron ingot base value 4");
        helper.assertTrue(ItemValueService.baseUnitValue(new ItemStack(Items.COBBLESTONE)) == 0L, "Cobblestone unsellable");

        helper.assertTrue(ItemValueService.quote(new ItemStack(Items.NETHER_STAR, 1), 1).result() == SaleResult.BLACKLISTED,
                "Nether star must be blacklisted");
        helper.assertTrue(ItemValueService.quote(new ItemStack(Items.SHULKER_BOX, 1), 1).result() == SaleResult.BLACKLISTED,
                "Shulker boxes must be blacklisted via tag");

        ItemStack enchantedSword = new ItemStack(Items.DIAMOND_SWORD);
        enchantedSword.enchant(Enchantments.SHARPNESS, 5);
        helper.assertTrue(ItemValueService.quote(enchantedSword, 1).result() == SaleResult.ENCHANTED_PROTECTED,
                "Enchanted gear must be protected by default");

        ItemStack bundle = new ItemStack(Items.BUNDLE);
        CompoundTag bundleTag = new CompoundTag();
        ListTag contents = new ListTag();
        contents.add(new ItemStack(Items.DIAMOND, 3).save(new CompoundTag()));
        bundleTag.put("Items", contents);
        bundle.setTag(bundleTag);
        helper.assertTrue(ItemValueService.quote(bundle, 1).result() == SaleResult.CONTAINER_NOT_EMPTY_SAFE,
                "Bundles holding items must never be sold");

        ItemStack filledChest = new ItemStack(Items.CHEST);
        CompoundTag chestTag = new CompoundTag();
        CompoundTag bet = new CompoundTag();
        bet.put("Items", contents);
        chestTag.put("BlockEntityTag", bet);
        filledChest.setTag(chestTag);
        helper.assertTrue(ItemValueService.quote(filledChest, 1).result() == SaleResult.CONTAINER_NOT_EMPTY_SAFE,
                "Chests with BlockEntityTag contents must never be sold");

        // Durability & multiplier math (pure, overflow-safe).
        helper.assertTrue(ItemValueService.computePayout(25L, 1, 1.0D, 1.0D) == 25L, "Full durability diamond = 25");
        helper.assertTrue(ItemValueService.computePayout(25L, 1, 0.5D, 1.0D) == 13L, "Half durability diamond rounds to 13");
        helper.assertTrue(ItemValueService.computePayout(25L, 1, 0.01D, 1.0D) == 1L, "Nearly broken item pays at least 1");
        helper.assertTrue(ItemValueService.computePayout(25L, 1, 0.0D, 1.0D) == 0L, "Broken item pays 0");
        helper.assertTrue(ItemValueService.computePayout(25L, 10, 1.0D, 0.0D) == 0L, "Zero multiplier pays 0");
        helper.assertTrue(ItemValueService.computePayout(25L, 10, 1.0D, Double.NaN) == 0L, "NaN multiplier pays 0");
        helper.assertTrue(ItemValueService.computePayout(ItemValueService.MAX_UNIT_VALUE, Integer.MAX_VALUE, 1.0D, 100.0D)
                == Long.MAX_VALUE, "Payout multiplication must saturate at Long.MAX_VALUE");

        ItemStack damagedTool = new ItemStack(Items.IRON_PICKAXE);
        damagedTool.setDamageValue(100);
        SaleQuote blockedDamaged = ItemValueService.quoteWithRules(
                damagedTool, 1, 12L, false, false, false, true, 1.0D);
        helper.assertTrue(blockedDamaged.result() == SaleResult.DAMAGED_NOT_ALLOWED,
                "allowDamaged=false must reject damaged tools");
        SaleQuote scaled = ItemValueService.quoteWithRules(
                new ItemStack(Items.DIAMOND, 8), 8, 25L, false, false, true, true, 2.0D);
        helper.assertTrue(scaled.sellable() && scaled.stackPayout() == 400L,
                "8 diamonds at 2.0x multiplier should pay 400, got " + scaled.stackPayout());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void economy_sell_transactions_and_packet_roundtrip(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        player.getInventory().clearContent();

        player.getInventory().setItem(0, new ItemStack(Items.ROTTEN_FLESH, 64));
        player.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 10));
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(Enchantments.SHARPNESS, 5);
        player.getInventory().setItem(1, sword);
        player.getInventory().setItem(2, new ItemStack(Items.NETHER_STAR, 1));
        player.getInventory().setItem(3, new ItemStack(Items.COBBLESTONE, 64));

        helper.assertTrue(EconomyService.sellSlot(player, -5, true).result() == SaleResult.INVALID_SLOT,
                "Negative slot must be rejected");
        helper.assertTrue(EconomyService.sellSlot(player, 99, true).result() == SaleResult.INVALID_SLOT,
                "Out-of-range slot must be rejected");

        SaleSummary oneFlesh = EconomyService.sellSlot(player, 0, false);
        helper.assertTrue(oneFlesh.changed() && oneFlesh.itemsSold() == 1 && oneFlesh.coinsCredited() == 1L,
                "Selling 1 rotten flesh should credit 1 coin");
        helper.assertTrue(player.getInventory().getItem(0).getCount() == 63, "Expected 63 rotten flesh left");
        helper.assertTrue(profile.runicCoins() == 1L, "Expected balance 1");

        helper.assertTrue(EconomyService.sellSlot(player, 0, false).result() == SaleResult.RATE_LIMITED,
                "Same-tick repeat sale must be rate-limited");
        helper.assertTrue(player.getInventory().getItem(0).getCount() == 63, "Rate-limited sale must not consume items");

        EconomyService.clearPlayer(player.getUUID());
        SaleSummary diamonds = EconomyService.sellSlot(player, 9, true);
        helper.assertTrue(diamonds.changed() && diamonds.coinsCredited() == 250L, "10 diamonds should credit 250");
        helper.assertTrue(player.getInventory().getItem(9).isEmpty(), "Diamond slot should be empty");
        helper.assertTrue(profile.runicCoins() == 251L, "Expected balance 251");

        EconomyService.clearPlayer(player.getUUID());
        SaleSummary all = EconomyService.sellAllValuables(player);
        helper.assertTrue(all.changed() && all.itemsSold() == 63 && all.coinsCredited() == 63L,
                "Sell-all should sell only remaining 63 rotten flesh");
        helper.assertTrue(profile.runicCoins() == 314L, "Expected balance 314, got " + profile.runicCoins());
        helper.assertTrue(player.getInventory().getItem(0).isEmpty(), "Rotten flesh should be gone");
        helper.assertTrue(!player.getInventory().getItem(1).isEmpty(), "Enchanted sword must survive sell-all");
        helper.assertTrue(!player.getInventory().getItem(2).isEmpty(), "Nether star must survive sell-all");
        helper.assertTrue(player.getInventory().getItem(3).getCount() == 64, "Cobblestone must survive sell-all");

        EconomyService.clearPlayer(player.getUUID());
        helper.assertTrue(EconomyService.sellAllValuables(player).result() == SaleResult.NOTHING_TO_SELL,
                "Second sell-all with only protected items should report NOTHING_TO_SELL");

        // ServerPlayer.isCreative()/isSpectator() read ServerPlayerGameMode (setGameMode sends packets on
        // connection, which is null for unconnected test players), so exercise the pure mode guard directly.
        helper.assertTrue(EconomyService.saleModeRejection(true, false, false) == SaleResult.CREATIVE_NOT_ALLOWED,
                "Creative selling must be blocked by default");
        helper.assertTrue(EconomyService.saleModeRejection(false, true, true) == SaleResult.CREATIVE_NOT_ALLOWED,
                "Spectator selling must always be blocked");
        helper.assertTrue(EconomyService.saleModeRejection(true, false, true) == null,
                "Creative selling must be allowed when configured");
        helper.assertTrue(EconomyService.saleModeRejection(false, false, false) == null,
                "Survival selling must pass mode guard");

        // Full 64-diamond stack sale from slot 4 in survival: 64 * 25 = 1600 coins.
        player.getInventory().setItem(4, new ItemStack(Items.DIAMOND, 64));
        EconomyService.clearPlayer(player.getUUID());
        SaleSummary fullDiamondStack = EconomyService.sellSlot(player, 4, true);
        helper.assertTrue(fullDiamondStack.changed() && fullDiamondStack.coinsCredited() == 1600L,
                "64 diamonds should credit 1600, got " + fullDiamondStack.coinsCredited());
        helper.assertTrue(player.getInventory().getItem(4).isEmpty(), "Slot 4 should be empty after stack sale");
        helper.assertTrue(profile.runicCoins() == 1914L, "Expected balance 1914, got " + profile.runicCoins());

        // Packet wire round-trip + client snapshot parity.
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            S2CSyncEconomyPacket original = EconomyService.createEconomySyncPacket();
            original.encode(buf);
            S2CSyncEconomyPacket decoded = S2CSyncEconomyPacket.decode(buf);
            helper.assertTrue(decoded.storeEnabled() && decoded.sellingEnabled(), "Economy flags lost on wire");
            helper.assertTrue(decoded.itemValues().getOrDefault(
                    ResourceLocation.fromNamespaceAndPath("minecraft", "diamond"), 0L) == 25L,
                    "Diamond value lost on wire");
            helper.assertTrue(decoded.storeListings().size() == 360, "Expected all 360 rune listings on wire");
            helper.assertTrue(decoded.storeListings().stream().filter(S2CSyncEconomyPacket.StoreListing::purchasable).count() == 144L,
                    "Expected 144 store-purchasable listings (36 families x I-IV)");

            C2SPurchaseRunePacket buy = new C2SPurchaseRunePacket(SkyllaRunes.LIFESTEAL_ID);
            buy.encode(buf);
            helper.assertTrue(C2SPurchaseRunePacket.decode(buf).equals(buy), "Purchase packet round-trip failed");

            C2SSellItemsPacket sell = new C2SSellItemsPacket(C2SSellItemsPacket.Mode.SELL_STACK, 9);
            sell.encode(buf);
            helper.assertTrue(C2SSellItemsPacket.decode(buf).equals(sell), "Sell packet round-trip failed");

            ClientEconomySnapshot clientView = ClientEconomySnapshot.fromPacket(decoded);
            helper.assertTrue(clientView.quote(new ItemStack(Items.DIAMOND, 4), 4).stackPayout() == 100L,
                    "Client snapshot diamond quote mismatch");
            helper.assertTrue(clientView.quote(new ItemStack(Items.NETHER_STAR), 1).result() == SaleResult.BLACKLISTED,
                    "Client snapshot must mirror blacklist");
            helper.assertTrue(clientView.quote(sword, 1).result() == SaleResult.ENCHANTED_PROTECTED,
                    "Client snapshot must mirror enchanted protection");
        } finally {
            buf.release();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_chest_datapack_tiers_and_math(final GameTestHelper helper) {
        helper.assertTrue(SkyllaConfig.chestsEnabled(), "Rune Chests must be enabled by default");
        var tiers = ChestService.allTiers();
        helper.assertTrue(tiers.size() == 10, "Expected 10 built-in datapack chest tiers, got " + tiers.size());

        long[] expectedPrices = {100L, 250L, 550L, 1000L, 1800L, 3200L, 7500L};
        String[] expectedNames = {"worn", "runic", "arcane", "exalted", "mythical", "relic", "transcendent"};
        for (int i = 0; i < expectedPrices.length; i++) {
            ChestTier tier = tiers.get(i);
            helper.assertTrue(tier.id().equals(Skylla.id(expectedNames[i])),
                    "Tier " + i + " should be " + expectedNames[i] + ", got " + tier.id());
            helper.assertTrue(tier.price() == expectedPrices[i],
                    expectedNames[i] + " price mismatch: " + tier.price());
            helper.assertTrue(tier.enabled(), expectedNames[i] + " must be enabled");
            helper.assertTrue(ChestService.effectiveTotalWeight(tier) > 0L,
                    expectedNames[i] + " must have positive effective weight");
        }

        ChestTier mythical = ChestService.getTier(Skylla.id("mythical")).orElseThrow();
        helper.assertTrue(mythical.cashback0Weight() == 0 && mythical.cashback20Weight() == 0
                        && mythical.cashback50Weight() == 0,
                "Mythical chest must guarantee a rune (or duplicate refund)");
        helper.assertTrue(mythical.duplicateCashbackPercent() == 50, "Duplicate refund must default to 50%");
        ChestTier relic = ChestService.getTier(Skylla.id("relic")).orElseThrow();
        ChestTier transcendent = ChestService.getTier(Skylla.id("transcendent")).orElseThrow();
        helper.assertTrue(relic.cashback0Weight() == 6 && relic.cashback20Weight() == 8 && relic.cashback50Weight() == 10
                        && relic.duplicateCashbackPercent() == 60
                        && relic.totalRuneWeight() == 260L && relic.totalWeight() == 284L
                        && ChestService.effectiveTotalWeight(relic) == 284L,
                "Relic Cache must roll 260/284 (~91.55%) runes, 6/8/10 cashback bands & 60% duplicate refund");
        long vaultRuneWeight = transcendent.runeWeights().values().stream().mapToLong(Integer::longValue).sum();
        long vaultSevenWeight = transcendent.runeWeights().entrySet().stream()
                .filter(e -> RuneCatalog.levelOf(e.getKey()) == 7).mapToLong(java.util.Map.Entry::getValue).sum();
        helper.assertTrue(transcendent.cashback0Weight() == 10 && transcendent.cashback20Weight() == 10
                        && transcendent.cashback50Weight() == 10 && transcendent.duplicateCashbackPercent() == 65
                        && vaultRuneWeight == 256L && vaultSevenWeight == 4L
                        && transcendent.totalRuneWeight() == 256L && transcendent.totalWeight() == 286L
                        && ChestService.effectiveTotalWeight(transcendent) == 286L,
                "Transcendent Vault must roll 256/286 (~89.51%) runes incl. 4/286 (~1.40%) VII & 65% duplicate refund");
        helper.assertTrue(transcendent.runeWeights().keySet().stream().allMatch(id -> RuneCatalog.levelOf(id) >= 5),
                "Transcendent Vault must only roll Mythical V+ runes");

        // Overflow-safe percentage math, including near-Long.MAX_VALUE prices.
        helper.assertTrue(ChestService.percentOf(100L, 0) == 0L, "0% of 100 = 0");
        helper.assertTrue(ChestService.percentOf(100L, 20) == 20L, "20% of 100 = 20");
        helper.assertTrue(ChestService.percentOf(100L, 50) == 50L, "50% of 100 = 50");
        helper.assertTrue(ChestService.percentOf(255L, 50) == 127L, "50% of 255 floors to 127");
        helper.assertTrue(ChestService.percentOf(Long.MAX_VALUE, 50) == Long.MAX_VALUE / 2L,
                "50% of Long.MAX_VALUE must not overflow");
        helper.assertTrue(ChestService.percentOf(Long.MAX_VALUE, 20) == 1844674407370955161L,
                "20% of Long.MAX_VALUE must be exact");
        helper.assertTrue(ChestService.percentOf(500L, 150) == 500L, "Percent > 100 clamps to 100%");
        helper.assertTrue(ChestService.percentOf(-10L, 50) == 0L, "Negative price yields 0");

        RandomSource rng = RandomSource.create(42L);
        long hugeBound = (long) Integer.MAX_VALUE + 1_000_000_000L;
        for (int i = 0; i < 500; i++) {
            long v = ChestService.nextLongBounded(rng, hugeBound);
            helper.assertTrue(v >= 0L && v < hugeBound, "nextLongBounded out of range: " + v);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_chest_weighted_rolls_and_duplicate_protection(final GameTestHelper helper) {
        ChestTier worn = ChestService.getTier(Skylla.id("worn")).orElseThrow();
        // worn: stoneguard=12, execution=8, lifesteal=4, bloodrush=3, shura=1, cb0=40, cb20=20, cb50=12 -> 100.
        RandomSource rng = RandomSource.create(0x5B17_1A5EL ^ 0x1234L);
        java.util.Map<ResourceLocation, Integer> wins = new java.util.HashMap<>();
        int cb0 = 0;
        int cb20 = 0;
        int cb50 = 0;
        int trials = 20_000;
        for (int i = 0; i < trials; i++) {
            ChestOutcome outcome = ChestService.rollOutcome(worn, id -> false, rng).orElseThrow();
            if (outcome.runeUnlocked()) {
                helper.assertTrue(outcome.cashbackCoins() == 0L, "Rune win must not also pay cashback");
                helper.assertTrue(worn.runeWeights().containsKey(outcome.runeId()),
                        "Unexpected rune from Worn chest: " + outcome.runeId());
                wins.merge(outcome.runeId(), 1, Integer::sum);
            } else {
                helper.assertTrue(!outcome.duplicateRefund(), "Fresh player cannot get duplicate refund");
                if (outcome.cashbackPercent() == 0 && outcome.cashbackCoins() == 0L) {
                    cb0++;
                } else if (outcome.cashbackPercent() == 20 && outcome.cashbackCoins() == 20L) {
                    cb20++;
                } else if (outcome.cashbackPercent() == 50 && outcome.cashbackCoins() == 50L) {
                    cb50++;
                } else {
                    helper.assertTrue(false, "Invalid cashback outcome: " + outcome);
                }
            }
        }
        // Expected counts from the loaded datapack table; tolerances are >7 sigma for every bucket.
        double totalW = ChestService.effectiveTotalWeight(worn);
        for (ResourceLocation id : new ResourceLocation[]{
                SkyllaRunes.STONEGUARD_ID, SkyllaRunes.EXECUTION_ID, SkyllaRunes.LIFESTEAL_ID,
                SkyllaRunes.BLOODRUSH_ID, SkyllaRunes.SHURA_ID}) {
            double expected = trials * worn.runeWeights().get(id) / totalW;
            helper.assertTrue(Math.abs(wins.getOrDefault(id, 0) - expected) <= Math.max(90.0D, expected * 0.28D),
                    id + " rate off: got " + wins.getOrDefault(id, 0) + ", expected " + expected);
        }
        helper.assertTrue(Math.abs(cb0 - trials * worn.cashback0Weight() / totalW) <= 220, "0% cashback rate off: " + cb0);
        helper.assertTrue(Math.abs(cb20 - trials * worn.cashback20Weight() / totalW) <= 220, "20% cashback rate off: " + cb20);
        helper.assertTrue(Math.abs(cb50 - trials * worn.cashback50Weight() / totalW) <= 220, "50% cashback rate off: " + cb50);

        // Duplicate protection: owning both runes turns Mythical rolls into exact 50% refunds (900 coins).
        ChestTier mythical = ChestService.getTier(Skylla.id("mythical")).orElseThrow();
        for (int i = 0; i < 500; i++) {
            ChestOutcome dup = ChestService.rollOutcome(mythical, id -> true, rng).orElseThrow();
            helper.assertTrue(!dup.runeUnlocked() && dup.duplicateRefund()
                            && dup.cashbackPercent() == 50 && dup.cashbackCoins() == 900L,
                    "Owned Mythical roll must refund 900 coins (50%), got " + dup);
        }

        // Disabled / empty rune table with zero cashback weights must return empty, never steal coins.
        ChestTier deadTable = new ChestTier(
                Skylla.id("test_dead"), 100L, true, 0xFFFFFF,
                java.util.Map.of(Skylla.id("nonexistent_rune"), 10), 0, 0, 0, 50);
        helper.assertTrue(ChestService.effectiveTotalWeight(deadTable) == 0L, "Dead table effective weight must be 0");
        helper.assertTrue(ChestService.rollOutcome(deadTable, id -> false, rng).isEmpty(),
                "Dead table roll must be empty");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_chest_atomic_open_rate_limit_and_packets(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        ResourceLocation arcaneId = Skylla.id("arcane");

        helper.assertTrue(ChestService.openChest(player, Skylla.id("missing_tier")).status()
                        == ChestOpenResult.Status.UNKNOWN_TIER,
                "Unknown chest tier must be rejected");

        profile.setCoins(549L);
        helper.assertTrue(ChestService.openChest(player, arcaneId).status()
                        == ChestOpenResult.Status.INSUFFICIENT_COINS,
                "Arcane chest at 549 coins must be rejected");
        helper.assertTrue(profile.runicCoins() == 549L && profile.totalCoinsSpent() == 0L,
                "Rejected chest open must not touch balance or lifetime spent");
        helper.assertTrue(profile.ownedRunes().isEmpty(), "Rejected chest open must not grant runes");

        // Mythical chest has zero cashback weights: every roll picks a rune. Open #1 is therefore
        // GUARANTEED to unlock a rune, and once both runes are owned every open is GUARANTEED to be
        // an exact 900-coin (50%) duplicate refund — zero probabilistic flakiness.
        ResourceLocation mythicalId = Skylla.id("mythical");
        profile.setCoins(30_000L);
        long spentBefore = profile.totalCoinsSpent();
        int runeUnlocks = 0;
        int duplicateRefunds = 0;
        for (int i = 0; i < 8; i++) {
            ChestService.clearPlayer(player.getUUID());
            long balanceBefore = profile.runicCoins();
            long spentStepBefore = profile.totalCoinsSpent();
            boolean bothOwnedBefore = ChestService.getTier(mythicalId).orElseThrow()
                    .runeWeights().keySet().stream().allMatch(profile::ownsEqualOrHigherTier);
            ChestOpenResult opened = ChestService.openChest(player, mythicalId);
            helper.assertTrue(opened.changed() && opened.outcome() != null, "Funded Mythical open must succeed");
            ChestOutcome outcome = opened.outcome();
            helper.assertTrue(profile.totalCoinsSpent() - spentStepBefore == 1800L,
                    "Each Mythical open must record exactly 1800 spent");
            long expectedBalance = outcome.runeUnlocked()
                    ? balanceBefore - 1800L
                    : balanceBefore - 1800L + outcome.cashbackCoins();
            helper.assertTrue(profile.runicCoins() == expectedBalance,
                    "Post-open balance mismatch: expected " + expectedBalance + ", got " + profile.runicCoins());
            if (i == 0) {
                helper.assertTrue(outcome.runeUnlocked(), "First Mythical open must guarantee a new rune");
            }
            if (bothOwnedBefore) {
                helper.assertTrue(outcome.duplicateRefund() && outcome.cashbackCoins() == 900L,
                        "Mythical open with its entire rune pool owned must refund exactly 900 coins");
            }
            if (outcome.runeUnlocked()) {
                runeUnlocks++;
                helper.assertTrue(profile.isOwned(outcome.runeId()) && profile.isDiscovered(outcome.runeId()),
                        "Chest rune win must grant ownership + discovery");
            } else {
                duplicateRefunds++;
                helper.assertTrue(outcome.duplicateRefund() && outcome.cashbackCoins() == 900L
                                && outcome.cashbackPercent() == 50,
                        "Mythical non-unlock must be a 50% (900 coin) duplicate refund");
            }

            // Immediate second call must be rate-limited without touching coins.
            long afterOpenBalance = profile.runicCoins();
            helper.assertTrue(ChestService.openChest(player, mythicalId).status()
                            == ChestOpenResult.Status.RATE_LIMITED,
                    "Same-tick second chest open must be rate-limited");
            helper.assertTrue(profile.runicCoins() == afterOpenBalance, "Rate-limited open changed balance");
        }
        helper.assertTrue(profile.totalCoinsSpent() - spentBefore == 8L * 1800L, "Lifetime spent must equal 14400");
        helper.assertTrue(runeUnlocks >= 1 && runeUnlocks <= RuneRegistry.size(),
                "Mythical unlocks must be between 1 and " + RuneRegistry.size() + ", got " + runeUnlocks);
        helper.assertTrue(duplicateRefunds == 8 - runeUnlocks, "Every non-unlock Mythical open must be a duplicate");
        ChestService.clearPlayer(player.getUUID());

        // Wire round-trips: C2SOpenChestPacket, S2CChestOpenedPacket (all variants + malformed guard),
        // and S2CSyncEconomyPacket carrying chest tiers into ClientEconomySnapshot.
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            C2SOpenChestPacket req = new C2SOpenChestPacket(arcaneId);
            req.encode(buf);
            helper.assertTrue(C2SOpenChestPacket.decode(buf).equals(req), "C2SOpenChestPacket round-trip failed");

            S2CChestOpenedPacket runePkt = S2CChestOpenedPacket.fromOutcome(
                    arcaneId, ChestOutcome.rune(SkyllaRunes.SHURA_ID));
            runePkt.encode(buf);
            S2CChestOpenedPacket runeDecoded = S2CChestOpenedPacket.decode(buf);
            helper.assertTrue(runeDecoded.runeUnlocked() && SkyllaRunes.SHURA_ID.equals(runeDecoded.runeId())
                    && runeDecoded.cashbackPercent() == -1 && runeDecoded.resonanceGranted() == 0L,
                    "Rune reveal packet round-trip failed");

            S2CChestOpenedPacket dupPkt = S2CChestOpenedPacket.fromOutcome(
                    arcaneId, ChestOutcome.cashback(275L, 50, true));
            dupPkt.encode(buf);
            S2CChestOpenedPacket dupDecoded = S2CChestOpenedPacket.decode(buf);
            helper.assertTrue(!dupDecoded.runeUnlocked() && dupDecoded.duplicateRefund()
                    && dupDecoded.cashbackCoins() == 275L && dupDecoded.cashbackPercent() == 50,
                    "Duplicate reveal packet round-trip failed");

            // Malformed wire frame claiming runeUnlocked=true with null runeId degrades safely.
            buf.writeResourceLocation(arcaneId);
            buf.writeBoolean(true);
            buf.writeBoolean(false);
            buf.writeLong(0L);
            buf.writeVarInt(-1);
            buf.writeBoolean(false);
            buf.writeVarLong(0L);
            S2CChestOpenedPacket guarded = S2CChestOpenedPacket.decode(buf);
            helper.assertTrue(!guarded.runeUnlocked() && guarded.runeId() == null
                            && guarded.resonanceGranted() == 0L && buf.readableBytes() == 0,
                    "Malformed v8 reveal packet must degrade safely");

            S2CSyncEconomyPacket sync = EconomyService.createEconomySyncPacket();
            sync.encode(buf);
            S2CSyncEconomyPacket syncDecoded = S2CSyncEconomyPacket.decode(buf);
            helper.assertTrue(syncDecoded.chestsEnabled(), "chestsEnabled flag lost on wire");
            helper.assertTrue(syncDecoded.chestTiers().size() == 10, "Expected 10 synced chest tiers");
            S2CSyncEconomyPacket.ChestTierInfo syncedArcane = syncDecoded.chestTiers().stream()
                    .filter(t -> t.id().equals(arcaneId)).findFirst().orElseThrow();
            ChestTier serverArcane = ChestService.getTier(arcaneId).orElseThrow();
            double expectedArcanePct = ChestService.eligibleRuneWeights(serverArcane).values().stream()
                    .mapToLong(Integer::longValue).sum() * 100.0D / ChestService.effectiveTotalWeight(serverArcane);
            helper.assertTrue(syncedArcane.price() == 550L
                            && Math.abs(syncedArcane.runeChancePercent() - expectedArcanePct) < 1.0E-6D,
                    "Synced Arcane price/odds mismatch: " + syncedArcane.runeChancePercent() + " vs " + expectedArcanePct);
            helper.assertTrue(syncedArcane.icon().equals(Skylla.id("textures/gui/chests/arcane.png")),
                    "Synced chest icon path mismatch");
        } finally {
            buf.release();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void execution_amplifies_only_weakened_targets(final GameTestHelper helper) {
        // Pure math edge cases.
        helper.assertTrue(RuneMath.isAtOrBelowHealthPercent(6.0F, 20.0F, 30.0D), "6/20 HP is exactly 30%");
        helper.assertTrue(!RuneMath.isAtOrBelowHealthPercent(6.1F, 20.0F, 30.0D), "6.1/20 HP is above 30%");
        helper.assertTrue(!RuneMath.isAtOrBelowHealthPercent(0.0F, 20.0F, 30.0D), "Dead target is not executable");
        helper.assertTrue(!RuneMath.isAtOrBelowHealthPercent(Float.NaN, 20.0F, 30.0D), "NaN HP rejected");
        helper.assertTrue(Math.abs(RuneMath.amplifyDamage(4.0F, 25.0D) - 5.0F) < EPS, "4.0 +25% = 5.0");
        helper.assertTrue(RuneMath.amplifyDamage(4.0F, Double.NaN) == 4.0F, "NaN bonus leaves damage unchanged");
        helper.assertTrue(RuneMath.amplifyDamage(4.0F, 0.0D) == 4.0F, "0% bonus leaves damage unchanged");

        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        ResourceLocation exec2 = SkyllaRunes.id("execution", 2); // +25% at/below 30% HP (v0.2.0 parity tier)
        ProfileService.unlockRune(player, exec2, DiscoverySource.COMMAND);
        DamageSource attack = player.damageSources().playerAttack(player);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);

        // Inactive: even at 10% HP no bonus damage.
        zombie.setHealth(2.0F);
        LivingDamageEvent inactiveEvt = new LivingDamageEvent(zombie, attack, 4.0F);
        MinecraftForge.EVENT_BUS.post(inactiveEvt);
        helper.assertTrue(Math.abs(inactiveEvt.getAmount() - 4.0F) < EPS, "Inactive Execution modified damage");

        ProfileService.setRuneActive(player, exec2, true);

        // Healthy target (14/20 = 70%): unchanged.
        zombie.setHealth(14.0F);
        LivingDamageEvent healthyEvt = new LivingDamageEvent(zombie, attack, 4.0F);
        MinecraftForge.EVENT_BUS.post(healthyEvt);
        helper.assertTrue(Math.abs(healthyEvt.getAmount() - 4.0F) < EPS, "Healthy target took execute bonus");

        // Weakened target (6/20 = 30%): +25% → 5.0.
        zombie.setHealth(6.0F);
        LivingDamageEvent weakEvt = new LivingDamageEvent(zombie, attack, 4.0F);
        MinecraftForge.EVENT_BUS.post(weakEvt);
        helper.assertTrue(Math.abs(weakEvt.getAmount() - 5.0F) < EPS,
                "Expected 5.0 execute damage, got " + weakEvt.getAmount());

        // Projectile hit: Execution is melee-only by default, so arrow damage stays 4.0.
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        DamageSource arrowSrc = player.damageSources().arrow(arrow, player);
        LivingDamageEvent arrowEvt = new LivingDamageEvent(zombie, arrowSrc, 4.0F);
        MinecraftForge.EVENT_BUS.post(arrowEvt);
        helper.assertTrue(Math.abs(arrowEvt.getAmount() - 4.0F) < EPS,
                "Execution must ignore projectiles by default");
        arrow.discard();

        // Real vanilla hurt() on an unarmored Cow (zombies have 2.0 natural armor before LivingDamageEvent).
        // Scale cow max HP to 20.0 so 6.0/20.0 is exactly the 30% execute threshold:
        // 4.0 base → 5.0 execute → 1.0 HP left.
        Cow cow = helper.spawn(EntityType.COW, 1, 1, 2);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0D);
        cow.setHealth(6.0F);
        cow.invulnerableTime = 0;
        helper.assertTrue(cow.hurt(attack, 4.0F), "Vanilla execute hit should connect");
        helper.assertTrue(Math.abs(cow.getHealth() - 1.0F) < EPS,
                "Expected cow at 1.0 HP after execute, got " + cow.getHealth());
        cow.discard();
        zombie.discard();

        // Raider tag datapack discovery rule loaded and tracks pillager kills.
        helper.assertTrue(DiscoveryService.rules().size() == 86,
                "Expected 86 datapack discovery rules, got " + DiscoveryService.rules().size());
        ServerPlayer raiderHunter = mockPlayerAt(helper);
        PlayerRuneProfile hunterProfile = profileOf(helper, raiderHunter);
        var pillager = helper.spawn(EntityType.PILLAGER, 1, 1, 2);
        pillager.invulnerableTime = 0;
        pillager.hurt(raiderHunter.damageSources().playerAttack(raiderHunter), 1000.0F);
        pillager.discard();
        helper.assertTrue(hunterProfile.discoveryProgress().getOrDefault(Skylla.id("kill_execution"), 0L) == 1L
                        || hunterProfile.isOwned(SkyllaRunes.EXECUTION_ID),
                "Pillager kill must match #minecraft:raiders Execution discovery rule");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void bloodrush_kill_surge_refreshes_without_downgrading(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        DamageSource attack = player.damageSources().playerAttack(player);

        // Unowned kill grants nothing.
        Zombie first = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        first.invulnerableTime = 0;
        first.hurt(attack, 1000.0F);
        first.discard();
        helper.assertTrue(!player.hasEffect(MobEffects.MOVEMENT_SPEED) && !player.hasEffect(MobEffects.DAMAGE_BOOST),
                "Unowned Bloodrush granted effects");

        ProfileService.unlockRune(player, SkyllaRunes.BLOODRUSH_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, SkyllaRunes.BLOODRUSH_ID, true);

        // Unconnected test players (connection == null) are safely skipped by onValidKill instead of NPEing
        // inside ServerPlayer.onEffectAdded; real connected players have a non-null connection.
        Zombie second = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        second.invulnerableTime = 0;
        second.hurt(attack, 1000.0F);
        second.discard();
        helper.assertTrue(!player.hasEffect(MobEffects.MOVEMENT_SPEED), "Unconnected mock player must skip packet effects");

        // Pure decision table.
        helper.assertTrue(BloodrushAbility.shouldApplyOrRefresh(null, 0, 100), "Absent effect must apply");
        helper.assertTrue(!BloodrushAbility.shouldApplyOrRefresh(null, -1, 100), "Negative amplifier rejected");
        helper.assertTrue(!BloodrushAbility.shouldApplyOrRefresh(null, 0, 0), "Zero duration rejected");
        helper.assertTrue(!BloodrushAbility.shouldApplyOrRefresh(
                new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 1), 0, 100),
                "Higher amplifier must never be downgraded");
        helper.assertTrue(!BloodrushAbility.shouldApplyOrRefresh(
                new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 150, 1), 1, 100),
                "Equal amplifier with longer remaining duration must not be shortened");
        helper.assertTrue(!BloodrushAbility.shouldApplyOrRefresh(
                new MobEffectInstance(MobEffects.MOVEMENT_SPEED, -1, 1), 1, 100),
                "Infinite effect at equal amplifier must not be overwritten");
        helper.assertTrue(BloodrushAbility.shouldApplyOrRefresh(
                new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 1), 1, 100),
                "Expiring effect at equal amplifier must refresh");
        helper.assertTrue(BloodrushAbility.shouldApplyOrRefresh(
                new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 0), 1, 100),
                "Lower amplifier should upgrade to higher amplifier");

        // Real LivingEntity effect pipeline (Cow has no ServerPlayer packet hook).
        Cow surgeTarget = helper.spawn(EntityType.COW, 1, 1, 2);
        RuneLevelSpec br3 = SkyllaConfig.effectiveSpec(SkyllaRunes.id("bloodrush", 3));
        int ticks = br3.durationTicks();
        helper.assertTrue(ticks == 100, "Bloodrush III duration must be 100 ticks");
        helper.assertTrue(BloodrushAbility.applyOrRefresh(surgeTarget, MobEffects.MOVEMENT_SPEED,
                br3.amplifier(), ticks), "Initial Speed II should apply");
        helper.assertTrue(BloodrushAbility.applyOrRefresh(surgeTarget, MobEffects.DAMAGE_BOOST,
                br3.amplifier2(), ticks), "Initial Strength I should apply");
        MobEffectInstance speed = surgeTarget.getEffect(MobEffects.MOVEMENT_SPEED);
        MobEffectInstance strength = surgeTarget.getEffect(MobEffects.DAMAGE_BOOST);
        helper.assertTrue(speed != null && speed.getAmplifier() == 1 && speed.getDuration() == 100,
                "Expected Speed II (amp 1) for 100 ticks, got " + speed);
        helper.assertTrue(strength != null && strength.getAmplifier() == 0 && strength.getDuration() == 100,
                "Expected Strength I (amp 0) for 100 ticks, got " + strength);

        // External Strength II (300 ticks) must survive; expiring Speed II (40 ticks) must refresh to 100.
        // Remove first so addEffect doesn't merge with max(100, 40) and leave the 100-tick instance intact.
        surgeTarget.removeEffect(MobEffects.DAMAGE_BOOST);
        surgeTarget.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 1, false, false, false));
        surgeTarget.removeEffect(MobEffects.MOVEMENT_SPEED);
        surgeTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 1, false, false, false));
        helper.assertTrue(surgeTarget.getEffect(MobEffects.MOVEMENT_SPEED).getDuration() == 40,
                "Seeded Speed II should have 40 ticks remaining");
        helper.assertTrue(!BloodrushAbility.applyOrRefresh(surgeTarget, MobEffects.DAMAGE_BOOST, 0, 100),
                "External Strength II must not be downgraded");
        helper.assertTrue(BloodrushAbility.applyOrRefresh(surgeTarget, MobEffects.MOVEMENT_SPEED, 1, 100),
                "Expiring Speed II must refresh");
        MobEffectInstance strengthAfter = surgeTarget.getEffect(MobEffects.DAMAGE_BOOST);
        MobEffectInstance speedAfter = surgeTarget.getEffect(MobEffects.MOVEMENT_SPEED);
        helper.assertTrue(strengthAfter != null && strengthAfter.getAmplifier() == 1 && strengthAfter.getDuration() == 300,
                "Bloodrush downgraded or shortened external Strength II: " + strengthAfter);
        helper.assertTrue(speedAfter != null && speedAfter.getAmplifier() == 1 && speedAfter.getDuration() == 100,
                "Bloodrush failed to refresh expiring Speed II: " + speedAfter);
        surgeTarget.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void stoneguard_and_aegis_mitigate_heavy_hits_with_cooldown(final GameTestHelper helper) {
        // Pure math edge cases.
        helper.assertTrue(RuneMath.isHeavyHit(5.0F, 20.0F, 25.0D), "5.0 vs 20 max HP is 25% heavy hit");
        helper.assertTrue(!RuneMath.isHeavyHit(4.99F, 20.0F, 25.0D), "4.99 vs 20 max HP is below 25%");
        helper.assertTrue(Math.abs(RuneMath.reduceDamage(10.0F, 10.0D) - 9.0F) < EPS, "10 reduced by 10% = 9");
        helper.assertTrue(RuneMath.reduceDamage(10.0F, Double.NaN) == 10.0F, "NaN reduction leaves damage unchanged");
        helper.assertTrue(RuneMath.reduceDamage(10.0F, 500.0D) == 0.0F, "Reduction clamps to 100% in pure math");
        helper.assertTrue(SkyllaConfig.effectiveSpec(SkyllaRunes.id("stoneguard", 5)).power() <= 60.0D,
                "Stoneguard V single-rune cap 60%");
        helper.assertTrue(SkyllaConfig.effectiveSpec(SkyllaRunes.id("aegis", 5)).power() <= 85.0D,
                "Aegis V single-rune cap 85%");
        ResourceLocation sg2 = SkyllaRunes.id("stoneguard", 2);
        ResourceLocation aegis3 = SkyllaRunes.id("aegis", 3);

        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        AegisAbility.clearPlayer(player.getUUID());
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        DamageSource mobHit = zombie.damageSources().mobAttack(zombie);
        player.setHealth(player.getMaxHealth()); // 20.0 max HP → heavy threshold 5.0

        // No runes: full 10.0.
        LivingDamageEvent plain = new LivingDamageEvent(player, mobHit, 10.0F);
        MinecraftForge.EVENT_BUS.post(plain);
        helper.assertTrue(Math.abs(plain.getAmount() - 10.0F) < EPS, "Unowned defense modified damage");

        // Stoneguard alone: 10.0 → 9.0; light 4.0 → 3.6.
        ProfileService.unlockRune(player, sg2, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, sg2, true);
        LivingDamageEvent sgOnly = new LivingDamageEvent(player, mobHit, 10.0F);
        MinecraftForge.EVENT_BUS.post(sgOnly);
        helper.assertTrue(Math.abs(sgOnly.getAmount() - 9.0F) < EPS,
                "Stoneguard alone should yield 9.0, got " + sgOnly.getAmount());

        // Add Aegis: light hit (4.0 < 5.0) only gets Stoneguard (3.6) and does NOT consume Aegis cooldown.
        ProfileService.unlockRune(player, aegis3, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, aegis3, true);
        LivingDamageEvent light = new LivingDamageEvent(player, mobHit, 4.0F);
        MinecraftForge.EVENT_BUS.post(light);
        helper.assertTrue(Math.abs(light.getAmount() - 3.6F) < EPS,
                "Light hit should only get Stoneguard (3.6), got " + light.getAmount());
        helper.assertTrue(AegisAbility.remainingCooldownTicks(player) == 0L,
                "Light hit must not trigger Aegis cooldown");

        // Heavy hit (10.0 >= 5.0): Aegis 50% → 5.0, then Stoneguard 10% → 4.5 (55% total, never >100%).
        LivingDamageEvent heavy = new LivingDamageEvent(player, mobHit, 10.0F);
        MinecraftForge.EVENT_BUS.post(heavy);
        helper.assertTrue(Math.abs(heavy.getAmount() - 4.5F) < EPS,
                "Aegis + Stoneguard heavy hit should yield 4.5, got " + heavy.getAmount());
        helper.assertTrue(AegisAbility.remainingCooldownTicks(player) == 400L,
                "Aegis cooldown must be 400 ticks (20s), got " + AegisAbility.remainingCooldownTicks(player));

        // Second heavy hit while on cooldown: Stoneguard only → 9.0.
        LivingDamageEvent duringCd = new LivingDamageEvent(player, mobHit, 10.0F);
        MinecraftForge.EVENT_BUS.post(duringCd);
        helper.assertTrue(Math.abs(duringCd.getAmount() - 9.0F) < EPS,
                "Aegis on cooldown must not absorb; expected 9.0, got " + duringCd.getAmount());

        // Environmental & self-inflicted damage are never mitigated by living-attacker defensive runes.
        LivingDamageEvent env = new LivingDamageEvent(player, player.damageSources().fellOutOfWorld(), 10.0F);
        MinecraftForge.EVENT_BUS.post(env);
        helper.assertTrue(Math.abs(env.getAmount() - 10.0F) < EPS, "Void damage must bypass defense");
        LivingDamageEvent self = new LivingDamageEvent(player, player.damageSources().indirectMagic(player, player), 10.0F);
        MinecraftForge.EVENT_BUS.post(self);
        helper.assertTrue(Math.abs(self.getAmount() - 10.0F) < EPS, "Self magic damage must bypass defense");

        // Direct registered handler invocation on ServerPlayer with Aegis still on cooldown: 4.0 → 3.6.
        // (An unplaced mock ServerPlayer has no PlayerList session; vanilla hurt() full-pipeline armor math
        // is already covered by Cow.hurt in execution_amplifies_only_weakened_targets.)
        LivingDamageEvent directHandler = new LivingDamageEvent(player, mobHit, 4.0F);
        CombatEventHandler.onLivingDamage(directHandler);
        helper.assertTrue(Math.abs(directHandler.getAmount() - 3.6F) < EPS,
                "Registered handler should mitigate cooldown hit to 3.6, got " + directHandler.getAmount());

        // Clearing cooldown restores Aegis readiness.
        AegisAbility.clearPlayer(player.getUUID());
        LivingDamageEvent afterClear = new LivingDamageEvent(player, mobHit, 10.0F);
        MinecraftForge.EVENT_BUS.post(afterClear);
        helper.assertTrue(Math.abs(afterClear.getAmount() - 4.5F) < EPS, "Aegis should be ready after clear");
        AegisAbility.clearPlayer(player.getUUID());
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void multiplayer_pvp_isolation_and_death_clone_after_chests(final GameTestHelper helper) {
        ServerPlayer alice = mockPlayerAt(helper);
        ServerPlayer bob = newServerPlayer(helper);
        PlayerRuneProfile aliceProfile = profileOf(helper, alice);
        PlayerRuneProfile bobProfile = profileOf(helper, bob);
        AegisAbility.clearPlayer(alice.getUUID());
        AegisAbility.clearPlayer(bob.getUUID());

        // PvP: Alice has Lifesteal + Execution; Bob has none. Bob at 6/20 HP (execute threshold).
        ResourceLocation exec2 = SkyllaRunes.id("execution", 2);
        ResourceLocation sg2 = SkyllaRunes.id("stoneguard", 2);
        ResourceLocation aegis3 = SkyllaRunes.id("aegis", 3);
        ProfileService.unlockRune(alice, SkyllaRunes.LIFESTEAL_ID, DiscoverySource.COMMAND);
        ProfileService.unlockRune(alice, exec2, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(alice, SkyllaRunes.LIFESTEAL_ID, true);
        ProfileService.setRuneActive(alice, exec2, true);
        alice.setHealth(10.0F);
        bob.setHealth(6.0F);

        LivingDamageEvent aliceHitsBob = new LivingDamageEvent(
                bob, alice.damageSources().playerAttack(alice), 4.0F);
        MinecraftForge.EVENT_BUS.post(aliceHitsBob);
        helper.assertTrue(Math.abs(aliceHitsBob.getAmount() - 5.0F) < EPS,
                "Alice's execute hit on Bob must be 5.0, got " + aliceHitsBob.getAmount());
        helper.assertTrue(Math.abs(alice.getHealth() - 10.5F) < EPS,
                "Alice's Lifesteal must heal Alice on PvP hit, got " + alice.getHealth());

        // Bob hits back: Bob has no runes, Alice has none active yet → full 4.0, Bob HP unchanged.
        LivingDamageEvent bobHitsAlice = new LivingDamageEvent(
                alice, bob.damageSources().playerAttack(bob), 4.0F);
        MinecraftForge.EVENT_BUS.post(bobHitsAlice);
        helper.assertTrue(Math.abs(bobHitsAlice.getAmount() - 4.0F) < EPS,
                "Rune-less Bob must deal unmodified 4.0");
        helper.assertTrue(Math.abs(bob.getHealth() - 6.0F) < EPS, "Bob must not steal Alice's Lifesteal");

        // Alice equips Stoneguard; Bob's rune-less hits are mitigated on Alice, not on Bob.
        ProfileService.unlockRune(alice, sg2, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(alice, sg2, true);
        LivingDamageEvent bobHitsGuardedAlice = new LivingDamageEvent(
                alice, bob.damageSources().playerAttack(bob), 4.0F);
        MinecraftForge.EVENT_BUS.post(bobHitsGuardedAlice);
        helper.assertTrue(Math.abs(bobHitsGuardedAlice.getAmount() - 3.6F) < EPS,
                "Alice's Stoneguard must reduce Bob's hit to 3.6");

        // Per-player chest rate limits & balances are fully isolated.
        aliceProfile.setCoins(10_000L);
        bobProfile.setCoins(500L);
        ChestService.clearAll();
        EconomyService.clearAll();
        ChestOpenResult aliceOpen = ChestService.openChest(alice, Skylla.id("worn"));
        helper.assertTrue(aliceOpen.changed(), "Alice's Worn chest open should succeed");
        helper.assertTrue(ChestService.openChest(alice, Skylla.id("worn")).status()
                == ChestOpenResult.Status.RATE_LIMITED, "Alice's second same-tick open must be rate-limited");
        ChestOpenResult bobOpen = ChestService.openChest(bob, Skylla.id("worn"));
        helper.assertTrue(bobOpen.changed(), "Bob must not share Alice's chest rate limit");
        helper.assertTrue(bobProfile.runicCoins() <= 500L && bobProfile.runicCoins() >= 400L,
                "Bob's balance must reflect only his own 100-coin chest: " + bobProfile.runicCoins());

        // Economy isolation: Alice sells a diamond; Bob's inventory & balance unaffected.
        long bobCoinsBeforeSale = bobProfile.runicCoins();
        bob.getInventory().clearContent();
        bob.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        alice.getInventory().clearContent();
        alice.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 1));
        SaleSummary aliceSale = EconomyService.sellSlot(alice, 0, true);
        helper.assertTrue(aliceSale.changed() && aliceSale.coinsCredited() == 25L, "Alice diamond sale failed");
        helper.assertTrue(bob.getInventory().getItem(0).getCount() == 5, "Bob's diamonds were touched");
        helper.assertTrue(bobProfile.runicCoins() == bobCoinsBeforeSale, "Bob's balance changed from Alice's sale");

        // Death clone: Alice's runes, activations, coins, and lifetime stats persist; Aegis CD resets on death.
        aliceProfile.setCoins(777L);
        // Bob's own Worn Chest roll above may legitimately award any tier-I rune (including Aegis I, 4/155),
        // so isolation must compare against Bob's owned set BEFORE Alice unlocks Aegis III — not assert Bob
        // never rolled Aegis I from his own chest (pre-existing ~2.58% flake).
        java.util.Set<ResourceLocation> bobOwnedBeforeAliceAegis = java.util.Set.copyOf(bobProfile.ownedRunes());
        ProfileService.unlockRune(alice, aegis3, DiscoverySource.CHEST);
        ProfileService.setRuneActive(alice, aegis3, true);
        LivingDamageEvent heavyOnAlice = new LivingDamageEvent(
                alice, bob.damageSources().playerAttack(bob), 10.0F);
        MinecraftForge.EVENT_BUS.post(heavyOnAlice);
        helper.assertTrue(AegisAbility.remainingCooldownTicks(alice) > 0L, "Aegis should be on cooldown before death");

        ServerPlayer respawnedAlice = newServerPlayer(helper);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(respawnedAlice, alice, true));
        PlayerRuneProfile clonedAlice = profileOf(helper, respawnedAlice);
        helper.assertTrue(clonedAlice.runicCoins() == 777L, "Alice's coins lost on death");
        helper.assertTrue(clonedAlice.isOwned(aegis3) && clonedAlice.isOwned(exec2)
                && clonedAlice.isExplicitlyActive(SkyllaRunes.LIFESTEAL_ID)
                && clonedAlice.isExplicitlyActive(aegis3), "Alice's runes/activations lost on death");
        helper.assertTrue(AegisAbility.remainingCooldownTicks(respawnedAlice) == 0L,
                "Aegis cooldown must reset on death");
        helper.assertTrue(bobProfile.runicCoins() == bobCoinsBeforeSale
                        && !bobProfile.isOwned(aegis3)
                        && bobProfile.ownedRunes().equals(bobOwnedBeforeAliceAegis),
                "Bob's profile must remain completely isolated after Alice's Aegis unlock & death");
        ChestService.clearAll();
        EconomyService.clearAll();
        AegisAbility.clearAll();
        helper.succeed();
    }

    // ------------------------------------------------------------------ v0.1.1 regression & feature tests

    @GameTest(template = TEMPLATE)
    public static void sealed_rune_binding_nbt_and_sell_protection(final GameTestHelper helper) {
        ItemStack tome = SealedRuneItem.forRune(SkyllaRunes.STONEGUARD_ID, 4);
        helper.assertTrue(tome.getItem() == SkyllaItems.SEALED_RUNE.get() && tome.getCount() == 4,
                "SealedRuneItem.forRune must create 4 bound tomes");
        helper.assertTrue(SealedRuneItem.boundRune(tome).orElseThrow().equals(SkyllaRunes.STONEGUARD_ID),
                "Bound rune NBT round-trip failed");
        helper.assertTrue(SealedRuneItem.forRune(SkyllaRunes.AEGIS_ID, 99).getCount() == 16,
                "Tome stack count must clamp to max stack size 16");
        helper.assertTrue(SealedRuneItem.forRune(SkyllaRunes.AEGIS_ID, 0).getCount() == 1,
                "Tome stack count must clamp minimum to 1");
        helper.assertTrue(tome.hasFoil(), "Bound Sealed Rune must have enchant glint");
        helper.assertTrue(SealedRuneItem.boundRune(new ItemStack(SkyllaItems.SEALED_RUNE.get())).isEmpty(),
                "Unbound tome must have no bound rune");

        // Default sale blacklist must protect Sealed Runes even if someone gives them a datapack value.
        helper.assertTrue(SkyllaConfig.sellBlacklist().contains("skylla:sealed_rune"),
                "skylla:sealed_rune must be in default sell blacklist");
        SaleQuote quote = ItemValueService.quoteWithRules(
                tome, 4, 500L, true, false, true, true, 1.0D);
        helper.assertTrue(!quote.sellable() && quote.result() == SaleResult.BLACKLISTED,
                "Blacklisted Sealed Rune must never be sellable");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void tome_decipher_unlock_and_duplicate_salvage(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        profile.setCoins(100L);

        ItemStack tome = SealedRuneItem.forRune(SkyllaRunes.STONEGUARD_ID, 1);
        helper.assertTrue(TomeService.decipher(player, tome) == DecipherResult.UNLOCKED,
                "First Stoneguard tome must unlock the rune");
        helper.assertTrue(profile.isOwned(SkyllaRunes.STONEGUARD_ID)
                        && profile.isDiscovered(SkyllaRunes.STONEGUARD_ID),
                "Deciphered rune must be discovered and owned");
        helper.assertTrue(profile.runicCoins() == 100L, "Unlocking from a tome must not change coin balance");

        // Duplicate Stoneguard (store price 600, default 35% = 210 >= min 25) salvages for exactly 210.
        long expectedSalvage = SkyllaConfig.tomeSalvageCoins(RuneMetadataService.storePrice(
                RuneRegistry.get(SkyllaRunes.STONEGUARD_ID).orElseThrow()));
        helper.assertTrue(expectedSalvage == 210L, "Expected Stoneguard salvage 210, got " + expectedSalvage);
        long earnedBefore = profile.totalCoinsEarned();
        helper.assertTrue(TomeService.decipher(player, tome) == DecipherResult.SALVAGED,
                "Second Stoneguard tome must salvage");
        helper.assertTrue(profile.runicCoins() == 310L,
                "Salvage must credit 210 coins (310 total), got " + profile.runicCoins());
        helper.assertTrue(profile.totalCoinsEarned() == earnedBefore + 210L,
                "Salvage must count toward lifetime earned coins");

        // Unbound & unknown-rune tomes are safe no-ops.
        helper.assertTrue(TomeService.decipher(player, new ItemStack(SkyllaItems.SEALED_RUNE.get()))
                == DecipherResult.UNBOUND, "Blank tome must report UNBOUND");
        helper.assertTrue(TomeService.decipher(player, SealedRuneItem.forRune(Skylla.id("removed_rune"), 1))
                == DecipherResult.UNKNOWN_RUNE, "Unknown rune tome must report UNKNOWN_RUNE");
        helper.assertTrue(profile.runicCoins() == 310L, "Rejected tomes must not mutate balance");

        // Full balance rejects salvage without consuming or overflowing.
        profile.setCoins(Long.MAX_VALUE);
        helper.assertTrue(TomeService.decipher(player, tome) == DecipherResult.BALANCE_FULL,
                "Salvage at Long.MAX_VALUE must be rejected as BALANCE_FULL");
        helper.assertTrue(profile.runicCoins() == Long.MAX_VALUE, "Balance must remain saturated at Long.MAX_VALUE");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void tome_use_consumes_only_on_success(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player).setCoins(0L);

        ItemStack held = SealedRuneItem.forRune(SkyllaRunes.EXECUTION_ID, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var first = TomeService.use(player, InteractionHand.MAIN_HAND, held);
        helper.assertTrue(first.getResult().consumesAction() && held.getCount() == 2,
                "Successful unlock must consume 1 tome in survival (3 -> 2)");

        var second = TomeService.use(player, InteractionHand.MAIN_HAND, held);
        helper.assertTrue(second.getResult().consumesAction() && held.getCount() == 1,
                "Successful salvage must consume 1 tome in survival (2 -> 1)");

        ItemStack blank = new ItemStack(SkyllaItems.SEALED_RUNE.get(), 2);
        var rejected = TomeService.use(player, InteractionHand.MAIN_HAND, blank);
        helper.assertTrue(!rejected.getResult().consumesAction() && blank.getCount() == 2,
                "Rejected blank tome must fail use without consuming any items");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_world_loot_rules_tables_and_seeded_rolls(final GameTestHelper helper) {
        var loadedRules = RuneLootService.rules();
        helper.assertTrue(loadedRules.size() == 7,
                "Expected 7 built-in world-loot rules, got " + loadedRules.size());

        // Every built-in loot table ID must exist in the live 1.20.1 server LootDataManager.
        var lootData = helper.getLevel().getServer().getLootData();
        int tableCount = 0;
        for (RuneLootRule rule : loadedRules) {
            helper.assertTrue(rule.enabled() && rule.chanceFraction() > 0.0D, "Built-in rule must be active: " + rule.id());
            for (ResourceLocation tableId : rule.lootTables()) {
                tableCount++;
                helper.assertTrue(lootData.getLootTable(tableId) != LootTable.EMPTY,
                        "Unknown vanilla loot table in " + rule.id() + ": " + tableId);
            }
            for (ResourceLocation runeId : rule.runeWeights().keySet()) {
                helper.assertTrue(RuneRegistry.contains(runeId), "Loot rule references unknown rune " + runeId);
            }
        }
        helper.assertTrue(tableCount == 28, "Expected 28 vanilla chest tables covered, got " + tableCount);

        // Multiplier clamping & NaN safety.
        RuneLootRule sample = loadedRules.get(0);
        helper.assertTrue(RuneLootService.effectiveChanceFraction(sample, Double.NaN) == 0.0D, "NaN multiplier = 0");
        helper.assertTrue(RuneLootService.effectiveChanceFraction(sample, 100.0D) == 1.0D, "Huge multiplier clamps to 1");
        helper.assertTrue(RuneLootService.effectiveChanceFraction(sample, -1.0D) == 0.0D, "Negative multiplier = 0");

        // Seeded roll with 100% test rule over only Stoneguard must always produce 2 bound Stoneguard tomes.
        RuneLootRule guaranteed = new RuneLootRule(
                Skylla.id("test_guaranteed"), true,
                java.util.Set.of(ResourceLocation.fromNamespaceAndPath("minecraft", "chests/simple_dungeon")),
                null, 1.0D, 2, 2,
                java.util.Map.of(SkyllaRunes.STONEGUARD_ID, 5, Skylla.id("unknown_rune"), 99));
        try {
            RuneLootService.installRulesForTesting(java.util.List.of(guaranteed));
            ItemStack rolled = RuneLootService.rollTomeForTable(
                    ResourceLocation.fromNamespaceAndPath("minecraft", "chests/simple_dungeon"),
                    RandomSource.create(7L));
            helper.assertTrue(rolled.getCount() == 2
                            && SealedRuneItem.boundRune(rolled).orElseThrow().equals(SkyllaRunes.STONEGUARD_ID),
                    "Guaranteed rule must skip unknown runes and roll 2 Stoneguard tomes");
            helper.assertTrue(RuneLootService.rollTomeForTable(
                    ResourceLocation.fromNamespaceAndPath("minecraft", "chests/end_city_treasure"),
                    RandomSource.create(7L)).isEmpty(), "Non-matching table must roll empty");
            helper.assertTrue(RuneLootService.rollWeightedRune(
                    java.util.Map.of(SkyllaRunes.AEGIS_ID, 10), id -> false, RandomSource.create(1L)).isEmpty(),
                    "All-ineligible weights must return Optional.empty()");
        } finally {
            RuneLootService.installRulesForTesting(loadedRules);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void combat_rejects_armor_stands_owned_pets_and_allies(final GameTestHelper helper) {
        ServerPlayer alice = mockPlayerAt(helper);
        ServerPlayer bob = newServerPlayer(helper);
        profileOf(helper, alice);

        Zombie zombie = new Zombie(helper.getLevel());
        helper.assertTrue(CombatEventHandler.isValidOffensiveTarget(alice, zombie), "Zombie must be a valid target");
        helper.assertTrue(CombatEventHandler.isValidOffensiveTarget(alice, bob),
                "Un-teamed opposing players must remain valid PvP targets");

        ArmorStand stand = new ArmorStand(helper.getLevel(), 0.0D, 0.0D, 0.0D);
        helper.assertTrue(!CombatEventHandler.isValidOffensiveTarget(alice, stand), "ArmorStand must be rejected");

        Wolf pet = new Wolf(EntityType.WOLF, helper.getLevel());
        pet.setOwnerUUID(alice.getUUID());
        helper.assertTrue(!CombatEventHandler.isValidOffensiveTarget(alice, pet), "Own tamed wolf must be rejected");

        // Full event pipeline: Lifesteal must NOT heal when hitting an ArmorStand.
        ProfileService.unlockRune(alice, SkyllaRunes.LIFESTEAL_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(alice, SkyllaRunes.LIFESTEAL_ID, true);
        alice.setHealth(10.0F);
        LivingDamageEvent hitStand = new LivingDamageEvent(stand, alice.damageSources().playerAttack(alice), 4.0F);
        MinecraftForge.EVENT_BUS.post(hitStand);
        helper.assertTrue(Math.abs(alice.getHealth() - 10.0F) < EPS, "Hitting an ArmorStand must not trigger Lifesteal");

        // Scoreboard teammates cannot be farmed for Lifesteal or Aegis cooldown burns.
        var scoreboard = helper.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("skylla_v011");
        try {
            scoreboard.addPlayerToTeam(alice.getScoreboardName(), team);
            scoreboard.addPlayerToTeam(bob.getScoreboardName(), team);
            helper.assertTrue(!CombatEventHandler.isValidOffensiveTarget(alice, bob),
                    "Scoreboard teammate must be rejected for offensive runes");
            LivingDamageEvent hitAlly = new LivingDamageEvent(bob, alice.damageSources().playerAttack(alice), 4.0F);
            MinecraftForge.EVENT_BUS.post(hitAlly);
            helper.assertTrue(Math.abs(alice.getHealth() - 10.0F) < EPS, "Hitting an ally must not heal via Lifesteal");

            AegisAbility.clearPlayer(bob.getUUID());
            ProfileService.unlockRune(bob, SkyllaRunes.AEGIS_ID, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(bob, SkyllaRunes.AEGIS_ID, true);
            LivingDamageEvent allyHitsAegis = new LivingDamageEvent(bob, alice.damageSources().playerAttack(alice), 10.0F);
            MinecraftForge.EVENT_BUS.post(allyHitsAegis);
            helper.assertTrue(AegisAbility.remainingCooldownTicks(bob) == 0L,
                    "Allied hits must never burn Aegis cooldown");
        } finally {
            scoreboard.removePlayerTeam(team);
            AegisAbility.clearPlayer(bob.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void discovery_per_rune_fallback_and_single_roll_per_kill(final GameTestHelper helper) {
        var savedRules = new java.util.ArrayList<>(DiscoveryService.rules());
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        try {
            // Two overlapping Aegis rules on Elder Guardian: only the first (sorted by ID) rolls once.
            DiscoveryRule a1 = new DiscoveryRule(Skylla.id("test/a_aegis"), DiscoverySource.ENTITY_KILL,
                    SkyllaRunes.AEGIS_ID, java.util.Set.of(EntityType.getKey(EntityType.ELDER_GUARDIAN)),
                    null, null, 1.0D);
            DiscoveryRule a2 = new DiscoveryRule(Skylla.id("test/b_aegis"), DiscoverySource.ENTITY_KILL,
                    SkyllaRunes.AEGIS_ID, java.util.Set.of(EntityType.getKey(EntityType.ELDER_GUARDIAN)),
                    null, null, 1.0D);
            DiscoveryService.installRulesForTesting(java.util.List.of(a2, a1));

            ElderGuardian guardian = new ElderGuardian(EntityType.ELDER_GUARDIAN, helper.getLevel());
            DiscoveryService.onEntityKilledByPlayer(player, guardian);
            helper.assertTrue(profile.isOwned(SkyllaRunes.AEGIS_ID), "100% Elder Guardian rule must unlock Aegis");
            helper.assertTrue(profile.discoveryProgress().getOrDefault(Skylla.id("test/a_aegis"), 0L) == 1L
                            && profile.discoveryProgress().getOrDefault(Skylla.id("test/b_aegis"), 0L) == 0L,
                    "At most one datapack rule per rune may roll per kill");
            helper.assertTrue(profile.discoveryProgress().getOrDefault(Skylla.id("fallback/boss_kills"), 0L) == 1L,
                    "Aegis datapack rule must NOT suppress Shura boss fallback progress");

            // Datapack rule targeting Lifesteal on zombies DOES suppress Lifesteal's undead fallback.
            DiscoveryRule ls = new DiscoveryRule(Skylla.id("test/ls_zombie"), DiscoverySource.ENTITY_KILL,
                    SkyllaRunes.LIFESTEAL_ID, java.util.Set.of(EntityType.getKey(EntityType.ZOMBIE)),
                    null, null, 0.0D);
            DiscoveryService.installRulesForTesting(java.util.List.of(ls));
            DiscoveryService.onEntityKilledByPlayer(player, new Zombie(helper.getLevel()));
            helper.assertTrue(profile.discoveryProgress().getOrDefault(Skylla.id("test/ls_zombie"), 0L) == 1L,
                    "Datapack Lifesteal rule must count zombie kill");
            helper.assertTrue(profile.discoveryProgress().getOrDefault(Skylla.id("fallback/undead_kills"), 0L) == 0L,
                    "Datapack Lifesteal rule must suppress Lifesteal undead fallback");
        } finally {
            DiscoveryService.installRulesForTesting(savedRules);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void profile_revision_persists_nbt_and_monotonic_clone(final GameTestHelper helper) {
        PlayerRuneProfile original = new PlayerRuneProfile();
        original.unlock(SkyllaRunes.LIFESTEAL_ID);
        original.addCoins(250L);
        long revBeforeSave = original.revision();
        helper.assertTrue(revBeforeSave > 0L, "Mutations must bump revision");

        CompoundTag nbt = original.saveNBT();
        PlayerRuneProfile loaded = new PlayerRuneProfile();
        loaded.loadNBT(nbt);
        helper.assertTrue(loaded.revision() == revBeforeSave,
                "Revision must survive NBT save/load: expected " + revBeforeSave + ", got " + loaded.revision());

        PlayerRuneProfile newer = new PlayerRuneProfile();
        newer.unlock(SkyllaRunes.AEGIS_ID);
        newer.addCoins(10L);
        newer.addCoins(10L);
        newer.addCoins(10L);
        newer.addCoins(10L); // revision > loaded.revision()
        long newerRev = newer.revision();
        helper.assertTrue(newerRev > loaded.revision(), "Test setup requires newer revision");
        loaded.copyFrom(newer);
        helper.assertTrue(loaded.revision() == newerRev + 1L,
                "copyFrom must adopt newer revision and touch once (" + (newerRev + 1L) + "), got " + loaded.revision());

        // Stale clone (e.g. older capability snapshot) must never rewind a higher revision.
        PlayerRuneProfile stale = new PlayerRuneProfile();
        stale.unlock(SkyllaRunes.STONEGUARD_ID);
        long targetRev = loaded.revision();
        loaded.copyFrom(stale);
        helper.assertTrue(loaded.revision() >= targetRev, "copyFrom must be monotonic (never decrease revision)");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void ability_tuning_sync_and_stat_lines_match_server(final GameTestHelper helper) {
        java.util.Map<ResourceLocation, RuneLevelSpec> customSpecs = new java.util.LinkedHashMap<>();
        customSpecs.put(SkyllaRunes.LIFESTEAL_ID, new RuneLevelSpec(1, 1.25D, 0.0D, 0, 0L, -1, -1, 0, 0));
        customSpecs.put(SkyllaRunes.id("shura", 5), new RuneLevelSpec(5, 100.0D, 7.5D, 0, 0L, -1, -1, 0, 0));
        customSpecs.put(SkyllaRunes.EXECUTION_ID, new RuneLevelSpec(1, 40.0D, 20.0D, 0, 0L, -1, -1, 0, 0));
        customSpecs.put(SkyllaRunes.id("bloodrush", 3), new RuneLevelSpec(3, 0.0D, 0.0D, 160, 0L, 2, 1, 0, 0));
        customSpecs.put(SkyllaRunes.AEGIS_ID, new RuneLevelSpec(1, 75.0D, 40.0D, 0, 200L, -1, -1, 0, 0));
        customSpecs.put(SkyllaRunes.STONEGUARD_ID, new RuneLevelSpec(1, 15.0D, 0.0D, 0, 0L, -1, -1, 0, 0));
        AbilityTuning custom = new AbilityTuning(
                false, customSpecs, java.util.Set.of(Skylla.id("execution")), 80.0D, true, 50, 10L);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            custom.encode(buf);
            AbilityTuning decoded = AbilityTuning.decode(buf);
            helper.assertTrue(decoded.equals(custom), "AbilityTuning wire round-trip mismatch");
        } finally {
            buf.release();
        }

        // Regression: Aegis stat line must be (trigger %, absorb %, cooldown s) — never swapped.
        RuneDefinition aegis = RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow();
        String aegisLine = aegis.ability().statLines(custom).get(0).getString();
        helper.assertTrue(aegisLine.contains("40.0%") && aegisLine.contains("75.0%") && aegisLine.contains("10.0s"),
                "Aegis stat line must reflect synced (trigger 40%, absorb 75%, 10s CD), got: " + aegisLine);
        helper.assertTrue(aegisLine.indexOf("40.0") < aegisLine.indexOf("75.0")
                        && aegisLine.indexOf("75.0") < aegisLine.indexOf("10.0s"),
                "Aegis stat arguments out of order: " + aegisLine);

        RuneDefinition execution = RuneRegistry.get(SkyllaRunes.EXECUTION_ID).orElseThrow();
        String execLine = execution.ability().statLines(custom).get(0).getString();
        helper.assertTrue(execLine.contains("40.0%") && execLine.contains("20.0%"),
                "Execution stat line must reflect synced tuning, got: " + execLine);
        helper.assertTrue(execution.ability().allowsProjectiles(custom),
                "allowsProjectiles(tuning) must reflect synced projectile policy");
        helper.assertTrue(!execution.ability().allowsProjectiles(AbilityTuning.fromServerConfig()),
                "Server default Execution must remain melee-only");

        RuneDefinition bloodrush = RuneRegistry.get(SkyllaRunes.id("bloodrush", 3)).orElseThrow();
        String brLine = bloodrush.ability().statLines(custom).get(0).getString();
        helper.assertTrue(brLine.contains("III") && brLine.contains("II") && brLine.contains("8.0s"),
                "Bloodrush stat line must show Speed III + Strength II (8.0s), got: " + brLine);

        helper.assertTrue(custom.tomeSalvageCoins(600L) == 300L, "50% of 600 = 300");
        helper.assertTrue(custom.tomeSalvageCoins(10L) == 10L, "Minimum salvage floor 10 respected");
        helper.assertTrue(custom.tomeSalvageCoins(Long.MAX_VALUE) == Long.MAX_VALUE / 2L,
                "50% of Long.MAX_VALUE must not overflow");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void rune_list_filter_search_sort_and_spoiler_safety(final GameTestHelper helper) {
        var all = RuneRegistry.all();
        // Spoiler safety: undiscovered Aegis cannot be found by searching its hidden name/rarity/ID,
        // but CAN be found by its public category or the ??? placeholder.
        helper.assertTrue(!RuneListFilter.matchesQuery(
                RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow(), "aegis", false, "???", "Bulwark"),
                "Undiscovered rune must not match its hidden name");
        helper.assertTrue(!RuneListFilter.matchesQuery(
                RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow(), "uncommon", false, "???", "Bulwark"),
                "Undiscovered rune must not match its hidden rarity");
        helper.assertTrue(RuneListFilter.matchesQuery(
                RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow(), "bulwark", false, "???", "Bulwark"),
                "Undiscovered rune must match its visible category");
        helper.assertTrue(RuneListFilter.matchesQuery(
                RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow(), "???", false, "???", "Bulwark"),
                "Undiscovered rune must match ??? query");
        helper.assertTrue(RuneListFilter.matchesQuery(
                RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow(), "aegis", true, "Aegis I", "Bulwark"),
                "Discovered rune must match its name case-insensitively");

        java.util.Set<ResourceLocation> owned = java.util.Set.of(SkyllaRunes.STONEGUARD_ID, SkyllaRunes.SHURA_ID);
        java.util.function.Function<RuneDefinition, String> nameFn =
                def -> net.minecraft.network.chat.Component.translatable(def.translationKey()).getString();
        java.util.function.Function<RuneDefinition, String> catFn =
                def -> net.minecraft.network.chat.Component.translatable(def.category().translationKey()).getString();
        java.util.function.ToLongFunction<RuneDefinition> priceFn = RuneMetadataService::storePrice;

        java.util.function.Predicate<RuneDefinition> ownedFn = def -> owned.contains(def.id());

        var byName = RuneListFilter.apply(all, "", d -> true, nameFn, catFn,
                RuneListFilter.SortMode.NAME, priceFn, ownedFn, d -> false, true);
        for (int i = 1; i < byName.size(); i++) {
            helper.assertTrue(nameFn.apply(byName.get(i - 1)).compareTo(nameFn.apply(byName.get(i))) < 0,
                    "NAME sort must be alphabetical: " + byName.stream().map(nameFn).toList());
        }

        var byPrice = RuneListFilter.apply(all, "", d -> true, nameFn, catFn,
                RuneListFilter.SortMode.PRICE, priceFn, ownedFn, d -> false, true);
        for (int i = 1; i < byPrice.size(); i++) {
            helper.assertTrue(priceFn.applyAsLong(byPrice.get(i - 1)) <= priceFn.applyAsLong(byPrice.get(i)),
                    "PRICE sort must be ascending");
        }
        long maxPrice = all.stream().mapToLong(priceFn).max().orElseThrow();
        helper.assertTrue(byPrice.get(0).id().equals(SkyllaRunes.LIFESTEAL_ID)
                && priceFn.applyAsLong(byPrice.get(byPrice.size() - 1)) == maxPrice,
                "Price sort endpoints should be Lifesteal I (500) -> max catalog price (" + maxPrice + ")");

        // Collection STATUS sort: owned first, active before inactive within owned.
        var collectionStatus = RuneListFilter.apply(all, "", d -> true, nameFn, catFn,
                RuneListFilter.SortMode.STATUS, priceFn, ownedFn,
                d -> d.id().equals(SkyllaRunes.STONEGUARD_ID), true);
        helper.assertTrue(collectionStatus.get(0).id().equals(SkyllaRunes.STONEGUARD_ID)
                && collectionStatus.get(1).id().equals(SkyllaRunes.SHURA_ID),
                "Collection STATUS sort must put active owned Stoneguard then owned Shura first, got "
                        + collectionStatus.stream().map(d -> d.id().getPath()).toList());

        // Store STATUS sort: all 118 unowned first, then the 2 owned at the end.
        var storeStatus = RuneListFilter.apply(all, "", d -> true, nameFn, catFn,
                RuneListFilter.SortMode.STATUS, priceFn, ownedFn, d -> false, false);
        for (int i = 0; i < storeStatus.size(); i++) {
            boolean expectOwned = i >= storeStatus.size() - owned.size();
            helper.assertTrue(ownedFn.test(storeStatus.get(i)) == expectOwned,
                    "Store STATUS sort must put all unowned before all owned, got "
                            + storeStatus.stream().map(d -> d.id().getPath()).toList());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void hud_status_math_and_client_rune_status_countdown(final GameTestHelper helper) {
        ClientRuneStatusCache.clear();
        helper.assertTrue(!ClientRuneStatusCache.isSynced()
                && ClientRuneStatusCache.remainingAegisCooldownTicks(500L) == 0L, "Unsynced cache must report 0 CD");
        ClientRuneStatusCache.accept(1000L, 400L);
        helper.assertTrue(ClientRuneStatusCache.isSynced(), "Cache must be synced after accept");
        helper.assertTrue(ClientRuneStatusCache.remainingAegisCooldownTicks(1000L) == 400L, "At sync: 400 ticks left");
        helper.assertTrue(ClientRuneStatusCache.remainingAegisCooldownTicks(1150L) == 250L, "After 150t: 250 ticks left");
        helper.assertTrue(ClientRuneStatusCache.remainingAegisCooldownTicks(1400L) == 0L, "At expiry: 0 ticks left");
        helper.assertTrue(ClientRuneStatusCache.remainingAegisCooldownTicks(9999L) == 0L, "Past expiry: 0 ticks left");
        helper.assertTrue(ClientRuneStatusCache.remainingAegisCooldownTicks(50L) == 400L,
                "Clock regression (dimension/world change) must clamp safely without underflow");
        ClientRuneStatusCache.clear();
        helper.assertTrue(!ClientRuneStatusCache.isSynced(), "clear() must reset sync state");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            S2CSyncRuneStatusPacket pkt = new S2CSyncRuneStatusPacket(12_345L, 400L);
            pkt.encode(buf);
            helper.assertTrue(S2CSyncRuneStatusPacket.decode(buf).equals(pkt), "Rune status packet round-trip failed");
        } finally {
            buf.release();
        }

        helper.assertTrue(HudStatusMath.formatSeconds(0L).equals("0.0s"), "0 ticks -> 0.0s");
        helper.assertTrue(HudStatusMath.formatSeconds(1L).equals("0.1s"), "1 tick -> 0.1s");
        helper.assertTrue(HudStatusMath.formatSeconds(30L).equals("1.5s"), "30 ticks -> 1.5s");
        helper.assertTrue(HudStatusMath.formatSeconds(199L).equals("10.0s"), "199 ticks -> 10.0s");
        helper.assertTrue(HudStatusMath.formatSeconds(201L).equals("11s"), "201 ticks -> 11s (ceil whole seconds)");
        helper.assertTrue(HudStatusMath.formatSeconds(400L).equals("20s"), "400 ticks -> 20s");

        MobEffectInstance speedSurge = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, true, true);
        MobEffectInstance strengthSurge = new MobEffectInstance(MobEffects.DAMAGE_BOOST, 85, 0, false, true, true);
        helper.assertTrue(HudStatusMath.surgeRemainingTicks(speedSurge, strengthSurge, 1, 0, 100) == 85,
                "Surge remaining must take max(speed, strength) = 85");
        MobEffectInstance beaconSpeed = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1, false, true, true);
        helper.assertTrue(!HudStatusMath.isBloodrushSurge(beaconSpeed, 1, 100),
                "Long beacon/potion Speed II (> surge window) must not show as Bloodrush");
        MobEffectInstance wrongAmp = new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 2, false, true, true);
        helper.assertTrue(!HudStatusMath.isBloodrushSurge(wrongAmp, 1, 100),
                "Different amplifier must not count as Bloodrush");
        helper.assertTrue(Math.abs(HudStatusMath.progressFraction(100L, 400L) - 0.25D) < 1.0E-9D,
                "100/400 progress = 0.25");
        helper.assertTrue(HudStatusMath.progressFraction(10L, 0L) == 0.0D, "Zero total duration = 0 progress");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void chest_bounded_long_uniformity_and_effective_cashback(final GameTestHelper helper) {
        RandomSource rng = RandomSource.create(0xB0A7_2026L);
        long pow2 = 1L << 33;
        long nonPow2 = (long) Integer.MAX_VALUE + 123_457L;
        long[] buckets = new long[3];
        int trials = 30_000;
        for (int i = 0; i < trials; i++) {
            long p = ChestService.nextLongBounded(rng, pow2);
            helper.assertTrue(p >= 0L && p < pow2, "Power-of-two bound out of range: " + p);
            long v = ChestService.nextLongBounded(rng, nonPow2);
            helper.assertTrue(v >= 0L && v < nonPow2, "Non-power-of-two bound out of range: " + v);
            buckets[(int) (v * 3L / nonPow2)]++;
        }
        // Expected 10,000 per bucket; sigma = sqrt(30000 * 1/3 * 2/3) ~ 81.6; +/-700 is >8.5 sigma.
        for (int b = 0; b < 3; b++) {
            helper.assertTrue(Math.abs(buckets[b] - 10_000L) <= 700L,
                    "nextLongBounded bucket " + b + " biased: " + java.util.Arrays.toString(buckets));
        }
        for (long invalid : new long[]{0L, -1L, Long.MIN_VALUE}) {
            boolean threw = false;
            try {
                ChestService.nextLongBounded(rng, invalid);
            } catch (IllegalArgumentException expected) {
                threw = true;
            }
            helper.assertTrue(threw, "nextLongBounded must reject bound " + invalid);
        }

        // Tier with a disabled/unknown rune (weight 50) + known Stoneguard (weight 30) + cb20 (weight 20):
        // effective total = 50, so cashbackProbabilities must report 20/50 = 40% (not 20/100 = 20%).
        ChestTier partial = new ChestTier(
                Skylla.id("test_partial"), 200L, true, 0xFFFFFF,
                java.util.Map.of(SkyllaRunes.STONEGUARD_ID, 30, Skylla.id("removed_rune"), 50),
                0, 20, 0, 50);
        var probs = ChestService.cashbackProbabilities(partial);
        helper.assertTrue(Math.abs(probs.get(1) - 40.0D) < 1.0E-9D,
                "cashbackProbabilities must use effective weight (40.0%), got " + probs);
        helper.assertTrue(Math.abs(probs.get(0) + probs.get(1) + probs.get(2) - 40.0D) < 1.0E-9D,
                "Cashback band shares must sum to 40.0%");

        var info = S2CSyncEconomyPacket.ChestTierInfo.fromTier(partial);
        helper.assertTrue(Math.abs(info.effectiveRuneChancePercent(id -> id.equals(SkyllaRunes.STONEGUARD_ID)) - 60.0D)
                < 1.0E-9D, "Client effectiveRuneChancePercent must report 60.0%");
        helper.assertTrue(info.effectiveTotalWeight(id -> id.equals(SkyllaRunes.STONEGUARD_ID)) == 50L,
                "Client effectiveTotalWeight must equal 50");
        helper.succeed();
    }

    // ==================================================================
    // v0.2.0 — Astral Constellation skill-tree UI, camera, HUD & protocol v6
    // ==================================================================

    @GameTest(template = TEMPLATE)
    public static void v2_skill_tree_default_layout_deterministic(final GameTestHelper helper) {
        SkillTreeGraph a = SkillTreeGraph.buildDefault();
        SkillTreeGraph b = SkillTreeGraph.buildDefault();
        helper.assertTrue(a.signature().equals(b.signature()), "Default skill-tree layout must be deterministic");
        helper.assertTrue(a.runeNodes().size() == RuneRegistry.size(), "Every registered rune must have a tree node");
        SkillTreeNode nexus = a.node(SkillTreeGraph.NEXUS_ID).orElseThrow();
        helper.assertTrue(nexus.x() == 0.0D && nexus.y() == 0.0D, "Runic Nexus must be pinned at (0,0)");

        // No node pair may overlap (icons + frames).
        java.util.List<SkillTreeNode> nodes = a.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            for (int j = i + 1; j < nodes.size(); j++) {
                SkillTreeNode n1 = nodes.get(i);
                SkillTreeNode n2 = nodes.get(j);
                double dist = Math.hypot(n1.x() - n2.x(), n1.y() - n2.y());
                helper.assertTrue(dist >= n1.radius() + n2.radius() + 8.0D,
                        "Nodes overlap: " + n1.id() + " and " + n2.id() + " dist=" + dist);
            }
        }
        // Every rune is connected back to the Nexus and prerequisite relation is a DAG.
        for (SkillTreeNode rune : a.runeNodes()) {
            helper.assertTrue(a.ancestorsOf(rune.id()).contains(SkillTreeGraph.NEXUS_ID),
                    rune.id() + " must trace ancestry back to the Runic Nexus");
            helper.assertTrue(!a.parentsOf(rune.id()).contains(rune.id()), "No self-parent edges allowed");
        }
        helper.assertTrue(a.repairedEdges() == 0, "Default layout needs no cycle repairs");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_skill_tree_cycle_and_collision_repair(final GameTestHelper helper) {
        java.util.List<RuneDefinition> synthetic = new java.util.ArrayList<>(RuneRegistry.all());
        for (int i = 0; i < 36; i++) {
            synthetic.add(RuneDefinition.builder(Skylla.id("stress_rune_" + i), RuneCategories.BULWARK, RuneRarity.RARE)
                    .build());
        }
        java.util.Map<ResourceLocation, SkillTreeGraph.TreeOverride> ov = new java.util.HashMap<>();
        // Self-loop + unknown parent + 3-cycle across categories.
        ov.put(SkyllaRunes.LIFESTEAL_ID, new SkillTreeGraph.TreeOverride(null, null,
                java.util.List.of(SkyllaRunes.LIFESTEAL_ID, Skylla.id("does_not_exist"))));
        ov.put(SkyllaRunes.SHURA_ID, new SkillTreeGraph.TreeOverride(null, null,
                java.util.List.of(SkyllaRunes.EXECUTION_ID)));
        ov.put(SkyllaRunes.EXECUTION_ID, new SkillTreeGraph.TreeOverride(null, null,
                java.util.List.of(SkyllaRunes.BLOODRUSH_ID)));
        ov.put(SkyllaRunes.BLOODRUSH_ID, new SkillTreeGraph.TreeOverride(null, null,
                java.util.List.of(SkyllaRunes.SHURA_ID)));
        // Force every stress rune onto the exact same coordinate (500, 500).
        for (int i = 0; i < 36; i++) {
            ov.put(Skylla.id("stress_rune_" + i), new SkillTreeGraph.TreeOverride(500, 500, java.util.List.of()));
        }

        SkillTreeGraph g = SkillTreeGraph.build(RuneCategories.all(), synthetic, ov::get);
        SkillTreeGraph g2 = SkillTreeGraph.build(RuneCategories.all(), synthetic, ov::get);
        helper.assertTrue(g.signature().equals(g2.signature()), "Collision/cycle repair must be deterministic");
        helper.assertTrue(g.repairedEdges() >= 1, "3-cycle must drop at least one back-edge");
        helper.assertTrue(!g.parentsOf(SkyllaRunes.LIFESTEAL_ID).contains(SkyllaRunes.LIFESTEAL_ID),
                "Self-loop must be stripped");
        for (SkillTreeNode n : g.runeNodes()) {
            helper.assertTrue(!g.parentsOf(n.id()).isEmpty(), n.id() + " must retain a valid prerequisite");
            helper.assertTrue(g.ancestorsOf(n.id()).contains(SkillTreeGraph.NEXUS_ID),
                    n.id() + " ancestors must terminate at Nexus without hanging");
        }
        java.util.List<SkillTreeNode> nodes = g.nodes();
        for (int i = 0; i < nodes.size(); i++) {
            for (int j = i + 1; j < nodes.size(); j++) {
                SkillTreeNode n1 = nodes.get(i);
                SkillTreeNode n2 = nodes.get(j);
                double dist = Math.hypot(n1.x() - n2.x(), n1.y() - n2.y());
                helper.assertTrue(dist > n1.radius() + n2.radius() - 0.5D,
                        "Coincident stress nodes failed to separate: " + n1.id() + "/" + n2.id() + " d=" + dist);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_skill_tree_navigation_and_culling(final GameTestHelper helper) {
        SkillTreeGraph g = SkillTreeGraph.buildDefault();
        SkillTreeNode nw = g.navigate(SkillTreeGraph.NEXUS_ID, -1.0D, -1.0D).orElseThrow();
        SkillTreeNode se = g.navigate(SkillTreeGraph.NEXUS_ID, 1.0D, 1.0D).orElseThrow();
        helper.assertTrue(nw.x() < 0.0D && nw.y() < 0.0D, "NW navigation must move into NW quadrant");
        helper.assertTrue(se.x() > 0.0D && se.y() > 0.0D, "SE navigation must move into SE quadrant");
        helper.assertTrue(g.navigate(SkillTreeGraph.NEXUS_ID, 0.0D, 0.0D).isEmpty(), "Zero vector navigates nowhere");

        SkillTreeNode rune = g.runeNodes().get(0);
        helper.assertTrue(g.hitTest(rune.x(), rune.y(), 0.0D).orElseThrow().id().equals(rune.id()),
                "Hit test at rune center must return that rune");
        helper.assertTrue(g.hitTest(10_000.0D, 10_000.0D, 0.0D).isEmpty(), "Far point hits nothing");
        helper.assertTrue(!rune.intersectsViewport(-100.0D, -100.0D, 100.0D, 100.0D, 0.0D),
                "Outer rune must be culled from tight central viewport");
        for (SkillTreeEdge e : g.edges()) {
            helper.assertTrue(Math.abs(e.pointX(0.0D) - e.x0()) < 1.0E-9D, "Bezier t=0 must equal start X");
            helper.assertTrue(Math.abs(e.pointX(1.0D) - e.x1()) < 1.0E-9D, "Bezier t=1 must equal end X");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_tree_camera_roundtrip_zoom_and_nan(final GameTestHelper helper) {
        TreeCamera cam = new TreeCamera();
        for (double z : new double[]{TreeCamera.MIN_ZOOM, 0.75D, 1.0D, TreeCamera.MAX_ZOOM}) {
            cam.snapTo(120.0D, -85.0D, z);
            double sx = cam.worldToScreenX(310.5D, 400.0D);
            double sy = cam.worldToScreenY(-140.25D, 250.0D);
            helper.assertTrue(Math.abs(cam.screenToWorldX(sx, 400.0D) - 310.5D) < 1.0E-6D, "X round-trip failed");
            helper.assertTrue(Math.abs(cam.screenToWorldY(sy, 250.0D) + 140.25D) < 1.0E-6D, "Y round-trip failed");

            // Anchored cursor zoom keeps world point beneath (412, 238) fixed in target space.
            double anchorWX = cam.targetX() + (412.0D - 400.0D) / cam.targetZoom();
            double anchorWY = cam.targetY() + (238.0D - 250.0D) / cam.targetZoom();
            cam.zoomAt(412.0D, 238.0D, 400.0D, 250.0D, 1.1D);
            double afterWX = cam.targetX() + (412.0D - 400.0D) / cam.targetZoom();
            double afterWY = cam.targetY() + (238.0D - 250.0D) / cam.targetZoom();
            if (cam.targetZoom() < TreeCamera.MAX_ZOOM - 1.0E-6D) {
                helper.assertTrue(Math.abs(afterWX - anchorWX) < 1.0E-5D && Math.abs(afterWY - anchorWY) < 1.0E-5D,
                        "Cursor-anchored zoom drifted");
            }
        }
        cam.snapTo(Double.NaN, Double.POSITIVE_INFINITY, -100.0D);
        helper.assertTrue(cam.x() == 0.0D && cam.y() == 0.0D && cam.zoom() == TreeCamera.MIN_ZOOM,
                "NaN/Inf camera inputs must sanitize safely");
        cam.zoomAt(100.0D, 100.0D, 400.0D, 250.0D, 1.0E12D);
        helper.assertTrue(cam.targetZoom() == TreeCamera.MAX_ZOOM, "Zoom must clamp to MAX_ZOOM");
        cam.snapFit(new SkillTreeGraph.Bounds(-400.0D, -300.0D, 400.0D, 300.0D), 800.0D, 500.0D, 40.0D);
        helper.assertTrue(800.0D * cam.zoom() <= 720.0D + 1.0E-6D && 600.0D * cam.zoom() <= 420.0D + 1.0E-6D,
                "Fit must keep full world bounds inside padded viewport");
        helper.assertTrue(Math.abs(Math.max(800.0D * cam.zoom() / 720.0D, 600.0D * cam.zoom() / 420.0D) - 1.0D) < 1.0E-6D,
                "Fit must fill the limiting viewport axis exactly");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_tree_camera_frame_rate_and_soft_bounds(final GameTestHelper helper) {
        TreeCamera fast = new TreeCamera();
        TreeCamera slow = new TreeCamera();
        fast.snapTo(0.0D, 0.0D, 1.0D);
        slow.snapTo(0.0D, 0.0D, 1.0D);
        fast.centerOn(450.0D, -300.0D);
        slow.centerOn(450.0D, -300.0D);
        for (int i = 0; i < 120; i++) fast.step(1.0D / 120.0D, false);
        for (int i = 0; i < 30; i++) slow.step(1.0D / 30.0D, false);
        helper.assertTrue(Math.abs(fast.x() - slow.x()) < 0.05D && Math.abs(fast.y() - slow.y()) < 0.05D,
                "Exponential smoothing must be frame-rate independent (30Hz vs 120Hz)");

        // Hard bound clamp during drag, then soft spring pulls back toward SOFT_RADIUS.
        fast.snapTo(0.0D, 0.0D, 1.0D);
        fast.beginDrag();
        fast.dragBy(-100_000.0D, 0.0D, 0.016D);
        fast.endDrag(false);
        helper.assertTrue(Math.hypot(fast.x(), fast.y()) <= TreeCamera.HARD_RADIUS + 1.0E-6D,
                "Drag beyond world edge must clamp to HARD_RADIUS");
        fast.centerOn(5000.0D, 0.0D);
        for (int i = 0; i < 240; i++) fast.step(1.0D / 60.0D, false);
        helper.assertTrue(fast.targetX() <= TreeCamera.SOFT_RADIUS * 1.01D + 1.0D,
                "Soft boundary spring must pull camera back toward constellation");

        TreeCamera reduced = new TreeCamera();
        reduced.snapTo(0.0D, 0.0D, 1.0D);
        reduced.centerOn(200.0D, 100.0D);
        reduced.step(1.0D / 60.0D, true);
        helper.assertTrue(reduced.x() == 200.0D && reduced.y() == 100.0D && reduced.isSettled(),
                "Reduced motion must snap instantly without inertia");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_minimap_and_starfield_lod(final GameTestHelper helper) {
        SkillTreeGraph.Bounds b = SkillTreeGraph.buildDefault().bounds();
        double scale = MinimapMath.scaleFor(b, 118, 84, 6);
        double mx = MinimapMath.worldToMapX(175.0D, b, 59.0D, scale);
        double my = MinimapMath.worldToMapY(-210.0D, b, 42.0D, scale);
        helper.assertTrue(Math.abs(MinimapMath.mapToWorldX(mx, b, 59.0D, scale) - 175.0D) < 1.0E-6D,
                "Minimap X round-trip failed");
        helper.assertTrue(Math.abs(MinimapMath.mapToWorldY(my, b, 42.0D, scale) + 210.0D) < 1.0E-6D,
                "Minimap Y round-trip failed");
        helper.assertTrue(MinimapMath.viewportWorldWidth(400, 2.0D) == 200.0D, "Viewport world width scales 1/zoom");

        for (double z : new double[]{0.30D, 0.5D, 1.0D, 2.4D}) {
            int minor = StarfieldMath.minorGridStep(z);
            helper.assertTrue(minor * z >= 18.0D - 1.0E-9D, "Grid pitch must be >= 18px at zoom " + z);
            helper.assertTrue(StarfieldMath.majorGridStep(z) == minor * 4, "Major grid must be 4x minor");
        }
        int h1 = StarfieldMath.hashCell(12, -7, 99L);
        helper.assertTrue(h1 == StarfieldMath.hashCell(12, -7, 99L), "Star hash must be deterministic");
        for (int i = -20; i < 20; i++) {
            float u = StarfieldMath.unit(i, -i, 5L);
            helper.assertTrue(u >= 0.0F && u < 1.0F, "Star unit() must be in [0, 1)");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_hud_layout_anchors_scales_and_tiny_windows(final GameTestHelper helper) {
        helper.assertTrue(HudLayoutMath.snapScale(0.1D) == 0.75D, "Scale must clamp up to 0.75");
        helper.assertTrue(HudLayoutMath.snapScale(99.0D) == 1.50D, "Scale must clamp down to 1.50");
        helper.assertTrue(HudLayoutMath.snapScale(1.13D) == 1.25D, "Scale must snap to 0.25 steps");
        helper.assertTrue(HudLayoutMath.Anchor.fromName("not_real") == HudLayoutMath.Anchor.BOTTOM_RIGHT,
                "Invalid anchor names fall back to BOTTOM_RIGHT");

        for (HudLayoutMath.Anchor anchor : HudLayoutMath.Anchor.values()) {
            for (boolean compact : new boolean[]{false, true}) {
                for (int[] size : new int[][]{{320, 240}, {427, 240}, {80, 60}}) {
                    HudLayoutMath.Placement p = HudLayoutMath.compute(
                            size[0], size[1], anchor, -9999, 9999, 1.25D, 2, compact);
                    helper.assertTrue(p.x() >= 0 && p.y() >= 0, "HUD must stay on-screen (top-left)");
                    helper.assertTrue(p.x() + p.width() <= size[0], "HUD must stay on-screen (right)");
                    int bottom = p.chipY(1) + p.height();
                    helper.assertTrue(bottom <= size[1], "HUD stack must stay on-screen (bottom)");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_coin_format_and_sell_confirmation(final GameTestHelper helper) {
        helper.assertTrue(CoinFormat.exact(-50L).equals("0"), "Negative balances clamp to 0");
        helper.assertTrue(CoinFormat.exact(1234567L).equals("1,234,567"), "Exact grouping failed");
        helper.assertTrue(CoinFormat.compact(9999L).equals("9,999"), "Below 10k stays exact");
        helper.assertTrue(CoinFormat.compact(10_000L).equals("10k"), "10k strips .0");
        helper.assertTrue(CoinFormat.compact(10_550L).equals("10.6k"), "10.55k rounds half-up to 10.6k");
        helper.assertTrue(CoinFormat.compact(1_500_000L).equals("1.5M"), "Millions format");
        helper.assertTrue(CoinFormat.compact(Long.MAX_VALUE).endsWith("B"), "Long.MAX_VALUE formats in B without overflow");
        helper.assertTrue(CoinFormat.signedDelta(250L).equals("+250"), "Positive delta");
        helper.assertTrue(CoinFormat.signedDelta(0L).equals("±0"), "Zero delta");
        helper.assertTrue(CoinFormat.signedDelta(Long.MIN_VALUE).equals("-9,223,372,036,854,775,808"),
                "Long.MIN_VALUE delta must not overflow");

        helper.assertTrue(!SellConfirmationPolicy.requiresConfirmation(0L, 3), "Zero payout never confirms");
        helper.assertTrue(!SellConfirmationPolicy.requiresConfirmation(500L, 0), "No enchanted items never confirms");
        helper.assertTrue(SellConfirmationPolicy.requiresConfirmation(500L, 1), "Enchanted + payout confirms");
        helper.assertTrue(SellConfirmationPolicy.isConfirmArmed(1000L, 2500L, 500L, 500L), "Armed within window");
        helper.assertTrue(!SellConfirmationPolicy.isConfirmArmed(1000L, 6000L, 500L, 500L), "Expires after window");
        helper.assertTrue(!SellConfirmationPolicy.isConfirmArmed(1000L, 2500L, 500L, 750L),
                "Inventory/payout change must disarm confirmation");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_economy_v7_tree_override_wire_roundtrip(final GameTestHelper helper) {
        helper.assertTrue(com.hardysaint.skylla.network.SkyllaNetwork.PROTOCOL_VERSION.equals("9"),
                "v0.3.1 must use network protocol 9");
        S2CSyncEconomyPacket.StoreListing listing = new S2CSyncEconomyPacket.StoreListing(
                SkyllaRunes.AEGIS_ID, 2200L, true, true, "rune.skylla.aegis.hint",
                true, 9999, -9999,
                java.util.List.of(SkyllaRunes.STONEGUARD_ID, SkyllaRunes.STONEGUARD_ID, SkillTreeGraph.NEXUS_ID));
        helper.assertTrue(listing.treeX() == SkillTreeGraph.MAX_COORD && listing.treeY() == -SkillTreeGraph.MAX_COORD,
                "Wire coords must clamp to ±MAX_COORD");
        helper.assertTrue(listing.treeParents().size() == 2, "Duplicate parents must deduplicate");

        S2CSyncEconomyPacket base = EconomyService.createEconomySyncPacket();
        java.util.List<S2CSyncEconomyPacket.StoreListing> listings = new java.util.ArrayList<>();
        for (S2CSyncEconomyPacket.StoreListing l : base.storeListings()) {
            listings.add(l.runeId().equals(SkyllaRunes.AEGIS_ID) ? listing : l);
        }
        S2CSyncEconomyPacket custom = new S2CSyncEconomyPacket(
                base.storeEnabled(), base.sellingEnabled(), base.chestsEnabled(), base.allowEnchanted(),
                base.allowDamaged(), base.scaleByDurability(), base.allowCreative(), base.payoutMultiplier(),
                listings, base.chestTiers(), base.itemValues(), base.blacklistedItems(),
                base.blacklistedTags(), base.tuning());

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            custom.encode(buf);
            S2CSyncEconomyPacket decoded = S2CSyncEconomyPacket.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0, "v7 wire decode must consume the entire buffer");
            ClientEconomySnapshot snap = ClientEconomySnapshot.fromPacket(decoded);
            SkillTreeGraph.TreeOverride ov = snap.treeOverride(SkyllaRunes.AEGIS_ID);
            helper.assertTrue(ov.hasPosition() && ov.x() == SkillTreeGraph.MAX_COORD && ov.y() == -SkillTreeGraph.MAX_COORD,
                    "Client snapshot must expose synced tree coordinates");
            helper.assertTrue(ov.parents().get(0).equals(SkyllaRunes.STONEGUARD_ID),
                    "Client snapshot must preserve parent ordering");
            SkillTreeGraph graph = SkillTreeGraph.build(RuneCategories.all(), RuneRegistry.all(), snap::treeOverride);
            helper.assertTrue(graph.parentsOf(SkyllaRunes.AEGIS_ID).contains(SkyllaRunes.STONEGUARD_ID),
                    "Graph built from synced snapshot must honor server parent override");
        } finally {
            buf.release();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v2_spoiler_safe_spotlight_filter(final GameTestHelper helper) {
        RuneDefinition lifesteal = RuneRegistry.get(SkyllaRunes.LIFESTEAL_ID).orElseThrow();
        for (String leak : new String[]{"lifesteal", "skylla:lifesteal", "uncommon", "Life Steal"}) {
            helper.assertTrue(!RuneListFilter.matchesQuery(lifesteal, leak, false, "???", "Vitality"),
                    "Undiscovered rune leaked via query '" + leak + "'");
        }
        helper.assertTrue(RuneListFilter.matchesQuery(lifesteal, "vitality", false, "???", "Vitality"),
                "Category search is public and must match undiscovered runes");
        helper.assertTrue(RuneListFilter.matchesQuery(lifesteal, "undis", false, "???", "Vitality"),
                "'undis' matches undiscovered status without leaking identity");
        helper.assertTrue(RuneListFilter.matchesQuery(lifesteal, "uncommon", true, "Lifesteal I", "Vitality"),
                "Discovered runes match their rarity");
        helper.succeed();
    }


    // ================================================================= v0.2.1: 120 runes, lineage & passives

    @GameTest(template = TEMPLATE)
    public static void v21_schema2_profile_and_sealed_tome_migration(final GameTestHelper helper) {
        CompoundTag v1 = new CompoundTag();
        v1.putLong("RunicCoins", 1234L);
        v1.putLong("Revision", 7L);
        net.minecraft.nbt.ListTag ids = new net.minecraft.nbt.ListTag();
        for (String path : new String[]{"lifesteal", "stoneguard", "execution", "bloodrush", "aegis", "shura"}) {
            ids.add(net.minecraft.nbt.StringTag.valueOf("skylla:" + path));
        }
        v1.put("OwnedRunes", ids.copy());
        v1.put("ActiveRunes", ids.copy());

        PlayerRuneProfile migrated = new PlayerRuneProfile();
        migrated.loadNBT(v1);
        helper.assertTrue(migrated.runicCoins() == 1234L, "Coins must survive v1 -> v2 migration");
        helper.assertTrue(migrated.isOwned(SkyllaRunes.LIFESTEAL_ID), "Lifesteal stays level I");
        helper.assertTrue(migrated.isOwned(SkyllaRunes.id("stoneguard", 2)), "Stoneguard -> II");
        helper.assertTrue(migrated.isOwned(SkyllaRunes.id("execution", 2)), "Execution -> II");
        helper.assertTrue(migrated.isOwned(SkyllaRunes.id("bloodrush", 3)), "Bloodrush -> III");
        helper.assertTrue(migrated.isOwned(SkyllaRunes.id("aegis", 3)), "Aegis -> III");
        helper.assertTrue(migrated.isOwned(SkyllaRunes.id("shura", 5)), "Shura -> V");
        helper.assertTrue(!migrated.isOwned(SkyllaRunes.SHURA_ID) && !migrated.isOwned(SkyllaRunes.AEGIS_ID),
                "Upgraded legacy IDs must no longer be owned as level I");
        helper.assertTrue(migrated.isDiscovered(SkyllaRunes.SHURA_ID)
                        && migrated.isDiscovered(SkyllaRunes.id("shura", 5)),
                "Discovery history must retain both base inscription and upgraded tier");
        helper.assertTrue(migrated.revision() == 8L, "Migration must bump saved revision once");
        helper.assertTrue(migrated.activeRunes().size() == 6 && migrated.isExplicitlyActive(SkyllaRunes.id("shura", 5)),
                "Migrated activations must track upgraded IDs");

        CompoundTag savedV2 = migrated.saveNBT();
        helper.assertTrue(savedV2.getInt("SchemaVersion") == 3, "saveNBT must stamp schema 3");
        helper.assertTrue(migrated.resonance() == 0L && migrated.loadoutPresets().isEmpty(),
                "Pre-v0.3.0 saves migrate with zero Resonance and no presets");
        PlayerRuneProfile reloaded = new PlayerRuneProfile();
        reloaded.loadNBT(savedV2);
        helper.assertTrue(reloaded.revision() == 8L && reloaded.ownedRunes().equals(migrated.ownedRunes()),
                "Re-saving/re-loading v2 NBT must be idempotent");

        // One active rune per family even at maxActiveRunes = 1: same-family upgrade swaps in place.
        PlayerRuneProfile swap = new PlayerRuneProfile();
        for (int lvl = 1; lvl <= 5; lvl++) {
            swap.unlock(SkyllaRunes.id("lifesteal", lvl));
        }
        helper.assertTrue(swap.setActive(SkyllaRunes.id("lifesteal", 2), true, 1) == ActivationResult.ACTIVATED,
                "First family activation should succeed");
        helper.assertTrue(swap.setActive(SkyllaRunes.id("lifesteal", 4), true, 1) == ActivationResult.ACTIVATED,
                "Same-family swap must succeed even when slot cap is full");
        helper.assertTrue(swap.activeRunes().size() == 1 && swap.isExplicitlyActive(SkyllaRunes.id("lifesteal", 4)),
                "Only Lifesteal IV may remain active");

        // Sealed tomes: pre-v0.2.1 NBT (no schema stamp) upgrades; new v2 level-I tomes keep level I.
        ItemStack legacyTome = new ItemStack(SkyllaItems.SEALED_RUNE.get(), 1);
        legacyTome.getOrCreateTag().putString(SealedRuneItem.TAG_RUNE, "skylla:shura");
        helper.assertTrue(SealedRuneItem.boundRune(legacyTome).orElseThrow().equals(SkyllaRunes.id("shura", 5)),
                "Legacy v1 Shura tome must resolve to Shura V");
        helper.assertTrue(legacyTome.getOrCreateTag().getInt(SealedRuneItem.TAG_SCHEMA) == 2,
                "Legacy tome migration must stamp schema 2 in place");
        ItemStack freshTome = SealedRuneItem.forRune(SkyllaRunes.SHURA_ID, 1);
        helper.assertTrue(SealedRuneItem.boundRune(freshTome).orElseThrow().equals(SkyllaRunes.SHURA_ID),
                "New v2 Shura I tome must NOT be upgraded to Shura V");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_equal_or_higher_tier_protection_and_progressive_reveal(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        profile.setCoins(100_000L);
        ProfileService.unlockRune(player, SkyllaRunes.id("lifesteal", 3), DiscoverySource.COMMAND);

        helper.assertTrue(profile.ownsEqualOrHigherTier(SkyllaRunes.LIFESTEAL_ID)
                        && profile.ownsEqualOrHigherTier(SkyllaRunes.id("lifesteal", 2))
                        && profile.ownsEqualOrHigherTier(SkyllaRunes.id("lifesteal", 3)),
                "Owning III must satisfy ownsEqualOrHigherTier for I..III");
        helper.assertTrue(!profile.ownsEqualOrHigherTier(SkyllaRunes.id("lifesteal", 4)),
                "Owning III must not satisfy IV");
        helper.assertTrue(profile.isDiscovered(SkyllaRunes.id("lifesteal", 4))
                        && !profile.isDiscovered(SkyllaRunes.id("lifesteal", 5)),
                "Unlocking III reveals IV only");

        long before = profile.runicCoins();
        helper.assertTrue(EconomyService.purchaseRune(player, SkyllaRunes.id("lifesteal", 2))
                        == PurchaseResult.HIGHER_TIER_OWNED, "Store must block buying lower tier II when III is owned");
        helper.assertTrue(profile.runicCoins() == before && !profile.isOwned(SkyllaRunes.id("lifesteal", 2)),
                "Blocked lower-tier purchase must not charge coins or grant level II");
        helper.assertTrue(EconomyService.purchaseRune(player, SkyllaRunes.id("shura", 5))
                        == PurchaseResult.NOT_PURCHASABLE, "Level V runes are discovery-only");

        long salvage = SkyllaConfig.tomeSalvageCoins(RuneMetadataService.storePrice(
                RuneRegistry.get(SkyllaRunes.LIFESTEAL_ID).orElseThrow()));
        DecipherResult lowerTome = TomeService.decipher(player, SealedRuneItem.forRune(SkyllaRunes.LIFESTEAL_ID, 1));
        helper.assertTrue(lowerTome == DecipherResult.SALVAGED && profile.runicCoins() == before + salvage,
                "Lower-tier tome must salvage instead of downgrading collection");
        helper.assertTrue(!profile.isOwned(SkyllaRunes.LIFESTEAL_ID), "Salvaged level-I tome must not add owned I");

        // Chest rolling a lower-tier rune converts to duplicate cashback (never unlocks level I/II).
        ChestTier single = new ChestTier(Skylla.id("test_lower"), 400L, true, 0xFFFFFF,
                java.util.Map.of(SkyllaRunes.id("lifesteal", 2), 1), 0, 0, 0, 40);
        ChestOutcome chestRoll = ChestService.rollOutcome(single, profile::ownsEqualOrHigherTier,
                RandomSource.create(42L)).orElseThrow();
        helper.assertTrue(!chestRoll.runeUnlocked() && chestRoll.duplicateRefund() && chestRoll.cashbackCoins() == 160L,
                "Lower-tier chest roll must refund 40% duplicate cashback, got " + chestRoll);

        // Reveal extends across V->VI->VII and caps at VII.
        ProfileService.unlockRune(player, SkyllaRunes.id("shura", 5), DiscoverySource.COMMAND);
        helper.assertTrue(profile.isDiscovered(SkyllaRunes.id("shura", 5))
                        && profile.isDiscovered(SkyllaRunes.id("shura", 6))
                        && !profile.isDiscovered(SkyllaRunes.id("shura", 7)),
                "Unlocking Shura V must reveal VI only");
        ProfileService.unlockRune(player, SkyllaRunes.id("shura", 6), DiscoverySource.COMMAND);
        helper.assertTrue(profile.isDiscovered(SkyllaRunes.id("shura", 7)),
                "Unlocking Shura VI must reveal VII");
        int discoveredAtApex = profile.discoveredRunes().size();
        ProfileService.unlockRune(player, SkyllaRunes.id("shura", 7), DiscoverySource.COMMAND);
        helper.assertTrue(profile.isDiscovered(SkyllaRunes.id("shura", 8)),
                "Unlocking Shura VII must reveal the new VIII Ascendant tier");
        helper.assertTrue(profile.discoveredRunes().size() > discoveredAtApex,
                "Unlocking Shura VII must reveal VIII (lineage continues to X)");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_global_dr_cap_and_undying_lethal_save(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        RuneCooldowns.clearPlayer(player.getUUID());
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        DamageSource mobHit = zombie.damageSources().mobAttack(zombie);
        try {
            // Stoneguard V (24%) + Aegis V (75%): sequential math would leave 1.9/10 (81% DR),
            // but the global 80% cap clamps the final amount to 2.0.
            ResourceLocation sg5 = SkyllaRunes.id("stoneguard", 5);
            ResourceLocation aegis5 = SkyllaRunes.id("aegis", 5);
            ProfileService.unlockRune(player, sg5, DiscoverySource.COMMAND);
            ProfileService.unlockRune(player, aegis5, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, sg5, true);
            ProfileService.setRuneActive(player, aegis5, true);
            player.setHealth(20.0F);
            LivingDamageEvent capped = new LivingDamageEvent(player, mobHit, 10.0F);
            CombatEventHandler.onLivingDamage(capped);
            helper.assertTrue(Math.abs(capped.getAmount() - 2.0F) < EPS,
                    "Global 80% DR cap must leave 2.0/10, got " + capped.getAmount());

            // Undying alone: non-lethal hit passes through; lethal hit is negated and restores 6 HP once.
            ProfileService.setRuneActive(player, sg5, false);
            ProfileService.setRuneActive(player, aegis5, false);
            RuneCooldowns.clearPlayer(player.getUUID());
            ResourceLocation undying3 = SkyllaRunes.id("undying", 3);
            ProfileService.unlockRune(player, undying3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, undying3, true);

            player.setHealth(10.0F);
            LivingDamageEvent nonLethal = new LivingDamageEvent(player, mobHit, 5.0F);
            CombatEventHandler.onLivingDamage(nonLethal);
            helper.assertTrue(Math.abs(nonLethal.getAmount() - 5.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("undying")) == 0L,
                    "Undying must not trigger on non-lethal damage");

            player.setHealth(3.0F);
            LivingDamageEvent lethal = new LivingDamageEvent(player, mobHit, 50.0F);
            CombatEventHandler.onLivingDamage(lethal);
            helper.assertTrue(lethal.getAmount() == 0.0F && Math.abs(player.getHealth() - 6.0F) < EPS,
                    "Undying III must negate lethal damage and restore 6 HP, got amt=" + lethal.getAmount()
                            + " hp=" + player.getHealth());
            helper.assertTrue(RuneCooldowns.remaining(player, Skylla.id("undying")) == 4800L,
                    "Undying III cooldown must be 4800 ticks");

            player.setHealth(3.0F);
            LivingDamageEvent lethalOnCd = new LivingDamageEvent(player, mobHit, 50.0F);
            CombatEventHandler.onLivingDamage(lethalOnCd);
            helper.assertTrue(Math.abs(lethalOnCd.getAmount() - 50.0F) < EPS,
                    "Undying on cooldown must not prevent a second lethal hit");
        } finally {
            RuneCooldowns.clearPlayer(player.getUUID());
            zombie.discard();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_family_cooldown_totals_survive_tier_swap_in_live_status(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        ResourceLocation aegisFamily = Skylla.id("aegis");
        RuneCooldowns.clearPlayer(player.getUUID());
        ClientRuneStatusCache.clear();
        try {
            long now = helper.getLevel().getGameTime();
            helper.assertTrue(RuneCooldowns.tryStart(player, aegisFamily, 280L), "Aegis V CD should start at 280t");
            helper.assertTrue(!RuneCooldowns.tryStart(player, aegisFamily, 520L),
                    "Swapping to Aegis I must not bypass family cooldown");

            var remaining = RuneCooldowns.activeCooldowns(player);
            var totals = RuneCooldowns.activeTotals(player);
            helper.assertTrue(remaining.get(aegisFamily) == 280L && totals.get(aegisFamily) == 280L,
                    "Active total must reflect the tier that triggered it (280), not current tier");
            ClientRuneStatusCache.accept(now, remaining, totals);
            AbilityTuning tuning = AbilityTuning.defaults();
            RuneLiveStatus.Entry entry = RuneLiveStatus.inspect(
                    SkyllaRunes.AEGIS_ID, tuning, true, now + 100L, e -> null, 20.0F, 20.0F);
            helper.assertTrue(entry != null && entry.remainingTicks() == 180L && entry.totalTicks() == 280L
                            && !entry.ready(), "HUD bar after Aegis V->I swap must show 180/280, got " + entry);
            helper.assertTrue(Math.abs(entry.fraction() - (180.0D / 280.0D)) < 1.0E-6D, "Cooldown fraction mismatch");

            // Berserker stance & surge/cooldown priority ordering.
            ResourceLocation berserker3 = SkyllaRunes.id("berserker", 3);
            var raging = RuneLiveStatus.collect(java.util.List.of(SkyllaRunes.AEGIS_ID, berserker3),
                    tuning, true, now + 100L, e -> null, 8.0F, 20.0F, true);
            helper.assertTrue(raging.size() == 2
                            && raging.get(0).kind() == RuneLiveStatus.Kind.STANCE
                            && raging.get(0).runeId().equals(berserker3)
                            && raging.get(1).kind() == RuneLiveStatus.Kind.COOLDOWN,
                    "Active Berserker stance must sort before active cooldowns: " + raging);
            var calm = RuneLiveStatus.collect(java.util.List.of(berserker3),
                    tuning, true, now + 100L, e -> null, 20.0F, 20.0F, true);
            helper.assertTrue(calm.isEmpty(), "Berserker at full HP has no HUD chip");

            var readyChips = RuneLiveStatus.collect(
                    java.util.List.of(Skylla.id("tempest"), Skylla.id("undying"), Skylla.id("soulbolt")),
                    tuning, true, now, e -> null, 20.0F, 20.0F, true);
            helper.assertTrue(readyChips.size() == 3 && readyChips.get(0).familyId().equals(Skylla.id("undying")),
                    "Ready defensive cooldowns (Undying) must lead ready offensive cooldowns");
        } finally {
            RuneCooldowns.clearPlayer(player.getUUID());
            ClientRuneStatusCache.clear();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_offensive_mechanics_opener_berserker_deadeye_spellblade_blight(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        DamageSource melee = player.damageSources().playerAttack(player);
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        DamageSource arrowSrc = player.damageSources().arrow(arrow, player);
        Cow cow = helper.spawn(EntityType.COW, 1, 1, 2);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
        cow.setHealth(100.0F);

        // Opener III: +45% at >=90% HP + Glowing (40t).
        ResourceLocation opener3 = SkyllaRunes.id("opener", 3);
        ProfileService.unlockRune(player, opener3, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, opener3, true);
        LivingDamageEvent fullHp = new LivingDamageEvent(cow, melee, 10.0F);
        CombatEventHandler.onLivingDamage(fullHp);
        helper.assertTrue(Math.abs(fullHp.getAmount() - 14.5F) < EPS && cow.hasEffect(MobEffects.GLOWING),
                "Opener III must amplify full-HP target to 14.5 and apply Glowing");
        cow.removeEffect(MobEffects.GLOWING);
        cow.setHealth(85.0F);
        LivingDamageEvent hurtTarget = new LivingDamageEvent(cow, melee, 10.0F);
        CombatEventHandler.onLivingDamage(hurtTarget);
        helper.assertTrue(Math.abs(hurtTarget.getAmount() - 10.0F) < EPS && !cow.hasEffect(MobEffects.GLOWING),
                "Opener III must not fire below 90% HP");
        ProfileService.setRuneActive(player, opener3, false);

        // Berserker III: +30% while attacker <=40% HP.
        ResourceLocation berserker3 = SkyllaRunes.id("berserker", 3);
        ProfileService.unlockRune(player, berserker3, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, berserker3, true);
        player.setHealth(12.0F);
        LivingDamageEvent healthySelf = new LivingDamageEvent(cow, melee, 10.0F);
        CombatEventHandler.onLivingDamage(healthySelf);
        helper.assertTrue(Math.abs(healthySelf.getAmount() - 10.0F) < EPS, "Berserker must not fire above 40% HP");
        player.setHealth(8.0F);
        LivingDamageEvent lowSelf = new LivingDamageEvent(cow, melee, 10.0F);
        CombatEventHandler.onLivingDamage(lowSelf);
        helper.assertTrue(Math.abs(lowSelf.getAmount() - 13.0F) < EPS, "Berserker III at 40% HP must deal 13.0");
        player.setHealth(20.0F);
        ProfileService.setRuneActive(player, berserker3, false);

        // Deadeye II: +25% on projectiles only (melee untouched).
        ResourceLocation deadeye2 = SkyllaRunes.id("deadeye", 2);
        ProfileService.unlockRune(player, deadeye2, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, deadeye2, true);
        LivingDamageEvent meleeEvt = new LivingDamageEvent(cow, melee, 10.0F);
        CombatEventHandler.onLivingDamage(meleeEvt);
        helper.assertTrue(Math.abs(meleeEvt.getAmount() - 10.0F) < EPS, "Deadeye must ignore direct melee");
        LivingDamageEvent arrowEvt = new LivingDamageEvent(cow, arrowSrc, 10.0F);
        CombatEventHandler.onLivingDamage(arrowEvt);
        helper.assertTrue(Math.abs(arrowEvt.getAmount() - 12.5F) < EPS, "Deadeye II arrow must deal 12.5");
        ProfileService.setRuneActive(player, deadeye2, false);

        // Spellblade III: max(2.0, 25% of target armor) as armor-piercing magic.
        ResourceLocation spellblade3 = SkyllaRunes.id("spellblade", 3);
        ProfileService.unlockRune(player, spellblade3, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, spellblade3, true);
        cow.setHealth(100.0F);
        cow.invulnerableTime = 0;
        CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
        helper.assertTrue(Math.abs(cow.getHealth() - 98.0F) < EPS,
                "Spellblade III vs 0 armor must deal 2.0 magic, hp=" + cow.getHealth());
        cow.getAttribute(Attributes.ARMOR).setBaseValue(20.0D);
        cow.invulnerableTime = 0;
        CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
        helper.assertTrue(Math.abs(cow.getHealth() - 93.0F) < EPS,
                "Spellblade III vs 20 armor must deal 5.0 armor-piercing magic, hp=" + cow.getHealth());
        cow.getAttribute(Attributes.ARMOR).setBaseValue(0.0D);
        ProfileService.setRuneActive(player, spellblade3, false);

        // Blight III: Weakness I + Glowing for 100 ticks.
        ResourceLocation blight3 = SkyllaRunes.id("blight", 3);
        ProfileService.unlockRune(player, blight3, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, blight3, true);
        CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
        MobEffectInstance weak = cow.getEffect(MobEffects.WEAKNESS);
        MobEffectInstance glow = cow.getEffect(MobEffects.GLOWING);
        helper.assertTrue(weak != null && weak.getAmplifier() == 0 && weak.getDuration() == 100,
                "Blight III must apply Weakness I (100t)");
        helper.assertTrue(glow != null && glow.getDuration() == 100, "Blight III must apply Glowing (100t)");

        arrow.discard();
        cow.discard();
        RuneCooldowns.clearPlayer(player.getUUID());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_storm_venom_and_soulbolt_mechanics(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        RuneCooldowns.clearPlayer(player.getUUID());
        DamageSource melee = player.damageSources().playerAttack(player);
        Cow primary = helper.spawn(EntityType.COW, 1, 1, 2);
        primary.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
        primary.setHealth(100.0F);
        try {
            // Frostbite IV: 3.0 magic + Slowness II + Weakness I (90t).
            ResourceLocation frost4 = SkyllaRunes.id("frostbite", 4);
            ProfileService.unlockRune(player, frost4, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, frost4, true);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, melee, 4.0F));
            helper.assertTrue(Math.abs(primary.getHealth() - 97.0F) < EPS, "Frostbite IV must deal 3.0 magic");
            MobEffectInstance slow = primary.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            MobEffectInstance weak = primary.getEffect(MobEffects.WEAKNESS);
            helper.assertTrue(slow != null && slow.getAmplifier() == 1 && slow.getDuration() == 90
                            && weak != null && weak.getAmplifier() == 0 && weak.getDuration() == 90,
                    "Frostbite IV must apply Slowness II + Weakness I (90t)");
            ProfileService.setRuneActive(player, frost4, false);

            // Venom III: Poison II on living, 4.0 magic on undead instead of poison.
            ResourceLocation venom3 = SkyllaRunes.id("venom", 3);
            ProfileService.unlockRune(player, venom3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, venom3, true);
            float cowBefore = primary.getHealth();
            primary.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, melee, 4.0F));
            MobEffectInstance poison = primary.getEffect(MobEffects.POISON);
            helper.assertTrue(Math.abs(primary.getHealth() - cowBefore) < EPS && poison != null
                            && poison.getAmplifier() == 1 && poison.getDuration() == 100,
                    "Venom III must poison living targets (Poison II, 100t) without magic burst");
            Zombie undead = helper.spawn(EntityType.ZOMBIE, 2, 1, 2);
            undead.getAttribute(Attributes.ARMOR).setBaseValue(0.0D);
            undead.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40.0D);
            undead.setHealth(40.0F);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(undead, melee, 4.0F));
            helper.assertTrue(Math.abs(undead.getHealth() - 36.0F) < EPS && !undead.hasEffect(MobEffects.POISON),
                    "Venom III must deal 4.0 magic to undead instead of poison, hp=" + undead.getHealth());
            undead.discard();
            ProfileService.setRuneActive(player, venom3, false);

            // Soulbolt III: 7.0 magic once per 140t cooldown.
            ResourceLocation soulbolt3 = SkyllaRunes.id("soulbolt", 3);
            ProfileService.unlockRune(player, soulbolt3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, soulbolt3, true);
            primary.setHealth(100.0F);
            primary.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, melee, 4.0F));
            helper.assertTrue(Math.abs(primary.getHealth() - 93.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("soulbolt")) == 140L,
                    "Soulbolt III must deal 7.0 magic and start 140t CD");
            primary.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, melee, 4.0F));
            helper.assertTrue(Math.abs(primary.getHealth() - 93.0F) < EPS, "Soulbolt must not fire while on CD");
            ProfileService.setRuneActive(player, soulbolt3, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            // Tempest V: chains 8.0 magic to up to 6 nearest extra targets within radius 6; primary & far excluded.
            ResourceLocation tempest5 = SkyllaRunes.id("tempest", 5);
            ProfileService.unlockRune(player, tempest5, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, tempest5, true);
            java.util.List<Cow> herd = new java.util.ArrayList<>();
            for (int i = 0; i < 7; i++) {
                Cow extra = new Cow(EntityType.COW, helper.getLevel());
                extra.moveTo(primary.getX() + 1.0D + i * 0.2D, primary.getY(), primary.getZ() + 1.0D);
                extra.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
                extra.setHealth(100.0F);
                helper.getLevel().addFreshEntity(extra);
                herd.add(extra);
            }
            Cow far = helper.spawn(EntityType.COW, 0, 1, 0);
            far.moveTo(primary.getX() + 40.0D, primary.getY(), primary.getZ());
            far.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
            far.setHealth(100.0F);
            primary.setHealth(100.0F);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, melee, 4.0F));
            int struck = 0;
            for (Cow extra : herd) {
                float hp = extra.getHealth();
                helper.assertTrue(Math.abs(hp - 92.0F) < EPS || Math.abs(hp - 100.0F) < EPS,
                        "Tempest target took unexpected damage: " + hp);
                if (Math.abs(hp - 92.0F) < EPS) {
                    struck++;
                }
            }
            helper.assertTrue(struck == 6, "Tempest V must strike exactly 6 extra targets, struck=" + struck);
            helper.assertTrue(Math.abs(primary.getHealth() - 100.0F) < EPS, "Tempest must not chain back to primary");
            helper.assertTrue(Math.abs(far.getHealth() - 100.0F) < EPS, "Tempest must not hit out-of-range target");
            helper.assertTrue(RuneCooldowns.remaining(player, Skylla.id("tempest")) == 80L, "Tempest V CD = 80t");
            for (Cow extra : herd) {
                extra.discard();
            }
            far.discard();
            ProfileService.setRuneActive(player, tempest5, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            // Sunder II: 3.0 magic + radial knockback on all nearby, 90t cooldown.
            ResourceLocation sunder2 = SkyllaRunes.id("sunder", 2);
            ProfileService.unlockRune(player, sunder2, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, sunder2, true);
            Cow near = new Cow(EntityType.COW, helper.getLevel());
            near.moveTo(primary.getX() + 2.0D, primary.getY(), primary.getZ());
            near.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
            near.setHealth(100.0F);
            helper.getLevel().addFreshEntity(near);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, melee, 4.0F));
            helper.assertTrue(Math.abs(near.getHealth() - 97.0F) < EPS && near.hurtMarked,
                    "Sunder II must deal 3.0 magic and knock back nearby targets, hp=" + near.getHealth());
            helper.assertTrue(RuneCooldowns.remaining(player, Skylla.id("sunder")) == 90L, "Sunder II CD = 90t");
            near.discard();
        } finally {
            primary.discard();
            RuneCooldowns.clearPlayer(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_retaliation_thorns_wither_and_tailwind(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        RuneCooldowns.clearPlayer(player.getUUID());
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0.0D);
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0D);
        zombie.setHealth(100.0F);
        DamageSource mobHit = zombie.damageSources().mobAttack(zombie);
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        DamageSource arrowSrc = zombie.damageSources().mobAttack(zombie);
        try {
            // Thorns III: 30% of incoming capped at 8.0; direct melee only.
            ResourceLocation thorns3 = SkyllaRunes.id("thorns", 3);
            ProfileService.unlockRune(player, thorns3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, thorns3, true);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobHit, 10.0F));
            helper.assertTrue(Math.abs(zombie.getHealth() - 97.0F) < EPS,
                    "Thorns III must reflect 3.0 on a 10.0 hit, hp=" + zombie.getHealth());
            zombie.invulnerableTime = 0; // separate synthetic hit; vanilla i-frames otherwise reduce 8.0 by prior 3.0
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobHit, 100.0F));
            helper.assertTrue(Math.abs(zombie.getHealth() - 89.0F) < EPS,
                    "Thorns III reflect must cap at 8.0, hp=" + zombie.getHealth());
            Arrow realArrow = new Arrow(EntityType.ARROW, helper.getLevel());
            realArrow.setOwner(zombie);
            DamageSource rangedSrc = zombie.damageSources().arrow(realArrow, zombie);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, rangedSrc, 10.0F));
            helper.assertTrue(Math.abs(zombie.getHealth() - 89.0F) < EPS, "Thorns must ignore reflected arrows");
            realArrow.discard();
            ProfileService.setRuneActive(player, thorns3, false);

            // Wither III: Wither II (100t) once per 120t cooldown; no refresh during cooldown.
            ResourceLocation wither3 = SkyllaRunes.id("wither", 3);
            ProfileService.unlockRune(player, wither3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, wither3, true);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobHit, 2.0F));
            MobEffectInstance wither = zombie.getEffect(MobEffects.WITHER);
            helper.assertTrue(wither != null && wither.getAmplifier() == 1 && wither.getDuration() == 100
                            && RuneCooldowns.remaining(player, Skylla.id("wither")) == 120L,
                    "Wither III must apply Wither II (100t) and start 120t CD");
            zombie.removeEffect(MobEffects.WITHER);
            zombie.addEffect(new MobEffectInstance(MobEffects.WITHER, 40, 1));
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobHit, 2.0F));
            helper.assertTrue(zombie.getEffect(MobEffects.WITHER).getDuration() == 40,
                    "Wither on cooldown must not re-apply/refresh attacker Wither");
            ProfileService.setRuneActive(player, wither3, false);

            // Tailwind III: shoves attacker away (0.4 KB) and starts 160t CD even for unconnected mock player.
            ResourceLocation tailwind3 = SkyllaRunes.id("tailwind", 3);
            ProfileService.unlockRune(player, tailwind3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, tailwind3, true);
            zombie.hasImpulse = false;
            zombie.setDeltaMovement(0.0D, 0.0D, 0.0D);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobHit, 2.0F));
            helper.assertTrue(RuneCooldowns.remaining(player, Skylla.id("tailwind")) == 160L
                            && zombie.hasImpulse && zombie.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D,
                    "Tailwind III must knock back attacker (hasImpulse + velocity) and start 160t CD");
        } finally {
            arrow.discard();
            zombie.discard();
            RuneCooldowns.clearPlayer(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_renewal_and_colossus_passive_ticker(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        RuneCooldowns.clearPlayer(player.getUUID());
        try {
            // Renewal III: 1.0 HP per 120t when out of combat >=5s.
            ResourceLocation renewal3 = SkyllaRunes.id("renewal", 3);
            ProfileService.unlockRune(player, renewal3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, renewal3, true);
            player.setHealth(10.0F);
            RunePassiveTicker.refreshPlayer(player);
            helper.assertTrue(Math.abs(player.getHealth() - 11.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("renewal")) == 120L,
                    "Renewal III must heal 1.0 HP and start 120t interval, hp=" + player.getHealth());
            RunePassiveTicker.refreshPlayer(player);
            helper.assertTrue(Math.abs(player.getHealth() - 11.0F) < EPS, "Renewal must not pulse during interval");

            RuneCooldowns.clearPlayer(player.getUUID());
            RuneCooldowns.markHurt(player);
            RunePassiveTicker.refreshPlayer(player);
            helper.assertTrue(Math.abs(player.getHealth() - 11.0F) < EPS,
                    "Renewal must stay locked out immediately after taking damage");
            player.setHealth(20.0F);
            ProfileService.setRuneActive(player, renewal3, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            // Colossus V: +10 max HP (heals the added pool) and +40% KB resist; cleanly removed on deactivate/logout.
            ResourceLocation colossus5 = SkyllaRunes.id("colossus", 5);
            ProfileService.unlockRune(player, colossus5, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, colossus5, true);
            RunePassiveTicker.refreshPlayer(player);
            helper.assertTrue(Math.abs(player.getMaxHealth() - 30.0F) < EPS && Math.abs(player.getHealth() - 30.0F) < EPS,
                    "Colossus V must grant +10 max HP and heal the new pool, max=" + player.getMaxHealth());
            helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) - 0.40D) < 1.0E-6D,
                    "Colossus V must grant 40% knockback resistance");

            ProfileService.setRuneActive(player, colossus5, false);
            RunePassiveTicker.refreshPlayer(player);
            helper.assertTrue(Math.abs(player.getMaxHealth() - 20.0F) < EPS
                            && Math.abs(player.getHealth() - 20.0F) < EPS
                            && Math.abs(player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) < 1.0E-6D,
                    "Deactivating Colossus must strip modifiers and clamp health to 20");

            ProfileService.setRuneActive(player, colossus5, true);
            RunePassiveTicker.refreshPlayer(player);
            RunePassiveTicker.clearAttributes(player);
            helper.assertTrue(player.getAttribute(Attributes.MAX_HEALTH).getModifier(
                            RunePassiveTicker.COLOSSUS_HEALTH_UUID) == null
                            && player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).getModifier(
                            RunePassiveTicker.COLOSSUS_KB_UUID) == null,
                    "clearAttributes must strip SKYLLA Colossus modifiers on logout");
        } finally {
            RunePassiveTicker.clearAttributes(player);
            RuneCooldowns.clearPlayer(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_skill_tree_129_nodes_and_loadout_phase_order(final GameTestHelper helper) {
        SkillTreeGraph graph = SkillTreeGraph.build(
                RuneCategories.all(), RuneRegistry.all(), id -> SkillTreeGraph.TreeOverride.NONE);
        helper.assertTrue(graph.nodes().size() == 373, "Tree must have 360 runes + 12 sigils + nexus = 373 nodes");
        helper.assertTrue(graph.runeNodes().size() == 360, "Tree must expose 360 rune nodes");
        helper.assertTrue(graph.repairedEdges() == 0, "Built-in constellation must have no repaired/cyclic edges");
        for (SkillTreeNode node : graph.runeNodes()) {
            helper.assertTrue(graph.ancestorsOf(node.id()).contains(SkillTreeGraph.NEXUS_ID),
                    node.id() + " must be reachable from the nexus");
        }

        java.util.Set<ResourceLocation> owned = new java.util.HashSet<>();
        for (String fam : new String[]{"opener", "execution", "berserker", "aegis", "stoneguard", "undying",
                "shura", "reaper", "bloodrush", "renewal", "colossus"}) {
            owned.add(SkyllaRunes.id(fam, 1));
            owned.add(SkyllaRunes.id(fam, 2));
        }
        // requireActivation=false -> highest owned tier (II) per family wins automatically.
        var effective = RuneLoadout.resolveEffective(owned, java.util.Set.of(), false, id -> true);
        helper.assertTrue(effective.size() == 11 && effective.stream().allMatch(id -> RuneCatalog.levelOf(id) == 2),
                "Without activation requirement, highest owned tier of each family must win");
        var offensive = RuneLoadout.forPhase(effective, RuneLoadout.Phase.OFFENSIVE_HIT);
        helper.assertTrue(offensive.indexOf(SkyllaRunes.id("opener", 2)) < offensive.indexOf(SkyllaRunes.id("execution", 2))
                        && offensive.indexOf(SkyllaRunes.id("execution", 2)) < offensive.indexOf(SkyllaRunes.id("berserker", 2)),
                "Offensive order must be Opener -> Execution -> Berserker");
        var defensive = RuneLoadout.forPhase(effective, RuneLoadout.Phase.DEFENSIVE);
        helper.assertTrue(defensive.indexOf(SkyllaRunes.id("aegis", 2)) < defensive.indexOf(SkyllaRunes.id("stoneguard", 2))
                        && defensive.indexOf(SkyllaRunes.id("stoneguard", 2)) < defensive.indexOf(SkyllaRunes.id("undying", 2)),
                "Defensive order must be Aegis -> Stoneguard -> ... -> Undying");
        var kill = RuneLoadout.forPhase(effective, RuneLoadout.Phase.KILL);
        helper.assertTrue(kill.equals(java.util.List.of(
                SkyllaRunes.id("shura", 2), SkyllaRunes.id("reaper", 2), SkyllaRunes.id("bloodrush", 2))),
                "Kill order must be Shura -> Reaper -> Bloodrush");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v21_discovery_fallback_excludes_superseded_tiers(final GameTestHelper helper) {
        // Warden boss-fallback: with no matching explicit rule, fallback rolls from unowned levels II..V
        // and skips any level <= highest owned tier in that family.
        var savedRules = new java.util.ArrayList<>(DiscoveryService.rules());
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        try {
            DiscoveryService.installRulesForTesting(java.util.List.of());
            ProfileService.unlockRune(player, SkyllaRunes.id("lifesteal", 4), DiscoverySource.COMMAND);
            for (int i = 0; i < 25; i++) {
                var warden = new net.minecraft.world.entity.monster.warden.Warden(
                        EntityType.WARDEN, helper.getLevel());
                DiscoveryService.onEntityKilledByPlayer(player, warden);
                warden.discard();
            }
            for (ResourceLocation ownedId : profile.ownedRunes()) {
                if (ownedId.equals(SkyllaRunes.id("lifesteal", 4))) {
                    continue;
                }
                int lvl = RuneCatalog.levelOf(ownedId);
                helper.assertTrue(lvl >= 2 && lvl <= 5, "Boss fallback granted out-of-band level: " + ownedId);
                helper.assertTrue(!ownedId.equals(SkyllaRunes.id("lifesteal", 2))
                                && !ownedId.equals(SkyllaRunes.id("lifesteal", 3)),
                        "Boss fallback must not grant tiers below already-owned Lifesteal IV");
            }
            helper.assertTrue(profile.discoveryProgress().getOrDefault(Skylla.id("fallback/boss_kills"), 0L) == 25L,
                    "All 25 rule-free Warden kills must track boss fallback progress");
            helper.assertTrue(profile.highestOwnedLevelInFamily(SkyllaRunes.LIFESTEAL_ID) >= 4,
                    "Family tier invariant broken");
        } finally {
            DiscoveryService.installRulesForTesting(savedRules);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ v0.2.2 performance & render-math regressions

    @GameTest(template = TEMPLATE)
    public static void v22_ui_anim_damp_frame_rate_and_64bit_precision(final GameTestHelper helper) {
        helper.assertTrue(UiAnimMath.clampDeltaSeconds(Double.NaN) == 0.0D
                        && UiAnimMath.clampDeltaSeconds(-1.0D) == 0.0D
                        && UiAnimMath.clampDeltaSeconds(12.5D) == UiAnimMath.MAX_FRAME_DT_SECONDS,
                "Delta seconds must clamp NaN/negatives to 0 and stalls to 0.1s");
        helper.assertTrue(UiAnimMath.deltaFromMillis(5_000L, 100L) == UiAnimMath.MAX_FRAME_DT_SECONDS
                        && UiAnimMath.deltaFromNanos(10L, 50L) == 0.0D,
                "Millisecond/nanosecond deltas must clamp stalls & clock regressions");

        float a30 = 0.0F, a240 = 0.0F;
        for (int i = 0; i < 15; i++) a30 = UiAnimMath.damp(a30, 1.0F, 12.0F, 1.0D / 30.0D);
        for (int i = 0; i < 120; i++) a240 = UiAnimMath.damp(a240, 1.0F, 12.0F, 1.0D / 240.0D);
        helper.assertTrue(Math.abs(a30 - a240) < 1.0E-4F,
                "Exponential damping must be frame-rate independent (30Hz=" + a30 + " vs 240Hz=" + a240 + ")");

        // Regression: >16.7M coins exceeds float 24-bit integer precision; double roll-up must snap exactly.
        long richBalance = 987_654_321L;
        double shown = 100.0D;
        for (int i = 0; i < 200; i++) shown = UiAnimMath.damp(shown, richBalance, 12.0D, 1.0D / 60.0D);
        helper.assertTrue(Math.round(shown) == richBalance,
                "64-bit coin roll-up must snap to exact balance, got " + Math.round(shown));
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_ui_anim_spring_no_overshoot_and_stall_safety(final GameTestHelper helper) {
        for (int hz : new int[]{30, 60, 240}) {
            UiAnimMath.Spring s = new UiAnimMath.Spring(0.0F);
            double dt = 1.0D / hz;
            for (int i = 0; i < hz * 2; i++) {
                float v = s.step(1.0F, 18.0F, dt);
                helper.assertTrue(v >= -EPS && v <= 1.0F + EPS,
                        "Critically damped spring overshot at " + hz + "Hz: " + v);
            }
            helper.assertTrue(s.isSettled(1.0F) && s.isSettled(),
                    "Spring must settle exactly at target within 2s at " + hz + "Hz");
        }

        // 10-second alt-tab stall is clamped to 0.1s on the first frame back (no cross-screen teleport).
        UiAnimMath.Spring stalled = new UiAnimMath.Spring(0.0F);
        float afterStall = stalled.step(1.0F, 18.0F, 10.0D);
        helper.assertTrue(afterStall > 0.50F && afterStall < 0.60F,
                "Stall-clamped first step must equal a single 0.1s step, got " + afterStall);
        UiAnimMath.Spring stiff = new UiAnimMath.Spring(0.0F);
        helper.assertTrue(stiff.step(1.0F, 1_000.0F, 0.1D) == 1.0F && stiff.isSettled(),
                "Extreme stiffness must snap unconditionally instead of exploding");

        for (float x : new float[]{-0.5F, 0.0F, 0.25F, 0.5F, 0.75F, 1.0F, 1.5F}) {
            float eo = UiAnimMath.easeOutCubic(x);
            float ei = UiAnimMath.easeInOutCubic(x);
            float ss = UiAnimMath.smoothStep(x);
            helper.assertTrue(eo >= 0.0F && eo <= 1.0F && ei >= 0.0F && ei <= 1.0F && ss >= 0.0F && ss <= 1.0F,
                    "Easings must stay clamped to [0, 1]");
        }
        float back = UiAnimMath.easeOutBack(0.65F);
        helper.assertTrue(back > 1.0F && back <= 1.12F, "easeOutBack must overshoot gently (~<=12%), got " + back);
        helper.assertTrue(UiAnimMath.staggerProgress(500L, 2, 40L, 100L) == 1.0F
                        && UiAnimMath.staggerProgress(20L, 1, 40L, 100L) == 0.0F,
                "Stagger progress must honor per-item delay");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_partial_tick_hud_and_cooldown_math(final GameTestHelper helper) {
        helper.assertTrue(UiAnimMath.smoothRemainingTicks(1L, 0.99F, false) > 0.0D,
                "Final active tick must stay > 0 before expiry");
        helper.assertTrue(UiAnimMath.smoothRemainingTicks(7L, 0.9F, true) == 7.0D,
                "Paused HUD timers must not interpolate downward");
        helper.assertTrue(UiAnimMath.smoothRemainingTicks(0L, 0.5F, false) == 0.0D, "Expired timer must read 0");

        helper.assertTrue(HudStatusMath.formatSecondsContinuous(200.0D).equals("10s"), "200 ticks -> 10s");
        helper.assertTrue(HudStatusMath.formatSecondsContinuous(199.9D).equals("10.0s"), "199.9 ticks -> 10.0s");
        helper.assertTrue(HudStatusMath.formatSecondsContinuous(0.4D).equals("0.1s"), "0.4 ticks -> 0.1s (never 0.0s)");
        helper.assertTrue(HudStatusMath.formatSecondsContinuous(0.0D).equals("0.0s")
                        && HudStatusMath.formatSecondsContinuous(Double.NaN).equals("0.0s"), "0/NaN -> 0.0s");
        helper.assertTrue(HudStatusMath.progressFractionContinuous(10.5D, 40L) > 0.26D
                        && HudStatusMath.progressFractionContinuous(10.5D, 40L) < 0.27D
                        && HudStatusMath.progressFractionContinuous(80.0D, 40L) == 1.0D,
                "Continuous progress fraction must interpolate & clamp to [0, 1]");

        double almostDone = ClientRuneStatusCache.computeRemainingPartial(1_000L, 40L, 1_039.999D);
        helper.assertTrue(almostDone > 0.0D && almostDone < 0.01D, "Sub-tick cooldown must stay > 0 until elapsed");
        helper.assertTrue(ClientRuneStatusCache.computeRemainingPartial(1_000L, 40L, 1_040.0D) == 0.0D,
                "Cooldown must hit exactly 0 once fully elapsed");
        helper.assertTrue(ClientRuneStatusCache.computeRemainingPartial(1_000L, 40L, 900.0D) == 40.0D,
                "World-clock regression must clamp to synced cooldown");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_atmosphere_math_lattice_and_envelopes(final GameTestHelper helper) {
        // 10 hours into a session, wrapped angles must retain full double precision in [-PI, PI).
        double tenHours = 36_000.0D;
        double ang = AtmosphereMath.wrappedAngle(tenHours, 0.22D, 1.3D);
        helper.assertTrue(ang >= -Math.PI && ang < Math.PI, "Wrapped angle escaped [-PI, PI): " + ang);

        int first = AtmosphereMath.firstCell(50.0D, -120.0D, 190);
        int last = AtmosphereMath.lastCell(900_000.0D, -120.0D, 190, first, 32);
        helper.assertTrue(last - first == 32, "lastCell must cap cell iteration at maxCells");
        helper.assertTrue(AtmosphereMath.firstCell(-1.0E300, 0.0D, 190) == -1_000_000,
                "firstCell must clamp extreme coordinates instead of overflowing int");

        int c1 = AtmosphereMath.nebulaColor(4, -7, 71L);
        helper.assertTrue(c1 == AtmosphereMath.nebulaColor(4, -7, 71L) && (c1 & 0xFF000000) == 0,
                "Nebula palette color must be deterministic RGB");

        for (double t : new double[]{-5.5D, 0.0D, 0.37D, 36_000.25D}) {
            double head = AtmosphereMath.cometHeadT(t, 0.30D, 0.143D);
            helper.assertTrue(head >= 0.0D && head < 1.0D, "cometHeadT must wrap into [0, 1)");
            float prev = 2.0F;
            for (int k = 0; k < 4; k++) {
                // trailIndex 0 is the head; larger trailIndex trails further behind toward the tail tip.
                float tail = (float) AtmosphereMath.cometTailT(head, k, 4, 0.085D);
                helper.assertTrue(tail >= 0.0F && tail <= 1.0F && tail <= head + EPS && tail <= prev + EPS,
                        "Comet tail samples must trail behind the head monotonically within [0, 1]");
                prev = tail;
            }
        }
        helper.assertTrue(AtmosphereMath.cometEnvelope(0.0D) == 0.0F
                        && AtmosphereMath.cometEnvelope(0.5D) == 1.0F
                        && AtmosphereMath.cometEnvelope(1.0D) == 0.0F,
                "Comets must fade smoothly at both path endpoints");
        helper.assertTrue(AtmosphereMath.pulseWaveAlpha(0.0F) == 0.0F
                        && AtmosphereMath.pulseWaveAlpha(0.30F) == 1.0F
                        && AtmosphereMath.pulseWaveAlpha(1.0F) == 0.0F,
                "Nexus pulse alpha must fade in and out without popping");
        helper.assertTrue(AtmosphereMath.pulseWaveRadius(0.0F, 100.0F, 1500.0F) == 100.0F
                        && AtmosphereMath.pulseWaveRadius(1.0F, 100.0F, 1500.0F) == 1500.0F,
                "Nexus pulse radius must span [inner, outer]");
        for (int salt : new int[]{Integer.MIN_VALUE, -1, 0, 1, Integer.MAX_VALUE}) {
            double ph = AtmosphereMath.saltPhase(salt);
            helper.assertTrue(ph >= 0.0D && ph < Math.PI * 2.0D, "saltPhase out of [0, 2PI)");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_shipped_rune_atlas_index_and_uv_gutters(final GameTestHelper helper) throws Exception {
        String rel = "assets/skylla/textures/gui/runes_atlas.index";
        java.io.InputStream in = SkyllaGameTests.class.getClassLoader().getResourceAsStream(rel);
        if (in == null) {
            for (java.nio.file.Path candidate : new java.nio.file.Path[]{
                    java.nio.file.Path.of("src/main/resources", rel),
                    java.nio.file.Path.of("../src/main/resources", rel)}) {
                if (java.nio.file.Files.isRegularFile(candidate)) {
                    in = java.nio.file.Files.newInputStream(candidate);
                    break;
                }
            }
        }
        helper.assertTrue(in != null, "Shipped runes_atlas.index must be readable on the test classpath");
        RuneAtlasMath.ParsedIndex parsed;
        try (java.io.InputStream stream = in) {
            parsed = RuneAtlasMath.parse(new java.io.BufferedReader(
                    new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)));
        }
        helper.assertTrue(parsed.width() == 576 && parsed.height() == 864 && parsed.cell() == 36
                        && parsed.pad() == 2 && parsed.iconSize() == 32 && parsed.cols() == 16,
                "Atlas header geometry mismatch: " + parsed);
        helper.assertTrue(parsed.slots().size() == 383,
                "Atlas must hold 360 runes + unknown + 12 categories + 10 chests = 383 slots, got " + parsed.slots().size());
        for (RuneDefinition def : RuneRegistry.all()) {
            RuneAtlasMath.Slot slot = parsed.slots().get(def.icon());
            helper.assertTrue(slot != null && slot.wellFormed(), "Missing/invalid atlas slot for " + def.icon());
            float wPx = slot.widthUv() * parsed.width();
            float hPx = slot.heightUv() * parsed.height();
            helper.assertTrue(Math.abs(wPx - 32.0F) < 0.01F && Math.abs(hPx - 32.0F) < 0.01F,
                    "Atlas slot for " + def.id() + " must sample exactly 32x32 px inside its 2px gutter");
            helper.assertTrue(Math.round(slot.u0() * parsed.width()) % parsed.cell() == 2
                            && Math.round(slot.v0() * parsed.height()) % parsed.cell() == 2,
                    "Atlas slot for " + def.id() + " must start inside the 2px padding gutter");
        }
        for (RuneCategory cat : RuneCategories.all()) {
            helper.assertTrue(parsed.slots().containsKey(Skylla.id("textures/gui/categories/" + cat.id().getPath() + ".png")),
                    "Missing category emblem in atlas: " + cat.id());
        }

        // Corrupt indexes must fail loudly instead of silently misaligning rune icons.
        String[] corrupt = {
                "skylla:textures/gui/runes/aegis.png\n",
                "# width=576 height=324 cell=36 pad=2 icon=32\nskylla:textures/gui/runes/aegis.png\nskylla:textures/gui/runes/aegis.png\n",
                "# width=36 height=36 cell=36 pad=2 icon=32\nskylla:a.png\nskylla:b.png\n",
                "# width=576 height=324 cell=36 pad=20 icon=32\nskylla:a.png\n"
        };
        for (String bad : corrupt) {
            boolean threw = false;
            try {
                RuneAtlasMath.parse(new java.io.BufferedReader(new java.io.StringReader(bad)));
            } catch (java.io.IOException expected) {
                threw = true;
            }
            helper.assertTrue(threw, "Corrupt atlas index must throw IOException: " + bad.replace('\n', '|'));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_loadout_cache_not_poisoned_by_mechanic_queries(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        try {
            ProfileService.unlockRune(player, SkyllaRunes.id("renewal", 5), DiscoverySource.COMMAND);
            ProfileService.unlockRune(player, SkyllaRunes.id("colossus", 5), DiscoverySource.COMMAND);
            ProfileService.unlockRune(player, SkyllaRunes.id("opener", 3), DiscoverySource.COMMAND);

            RuneLoadout.EffectiveLoadout first = RuneLoadout.forProfile(profile, false);
            RuneLoadout.EffectiveLoadout second = RuneLoadout.forProfile(profile, false);
            helper.assertTrue(first == second, "Unchanged profile loadout must be served from cache");

            // Regression: PASSIVE_ORDER lists RENEWAL before COLOSSUS; all().get(0) used to return Renewal!
            ResourceLocation colossus = first.firstOfMechanic(RuneLoadout.Phase.PASSIVE, RuneMechanic.COLOSSUS);
            helper.assertTrue(SkyllaRunes.id("colossus", 5).equals(colossus),
                    "firstOfMechanic(PASSIVE, COLOSSUS) must return Colossus V, got " + colossus);
            helper.assertTrue(first.firstOfMechanic(RuneLoadout.Phase.PASSIVE, RuneMechanic.AEGIS) == null,
                    "Aegis is DEFENSIVE, never PASSIVE");
            helper.assertTrue(first.forPhase(RuneLoadout.Phase.OFFENSIVE_HIT).contains(SkyllaRunes.id("opener", 3)),
                    "Mechanic queries must not strip offensive phases from the shared cache");
            helper.assertTrue(RuneLoadout.forProfile(profile, true).isEmpty(),
                    "requireActivation=true must not reuse the requireActivation=false cache entry");

            ProfileService.unlockRune(player, SkyllaRunes.id("lifesteal", 2), DiscoverySource.COMMAND);
            RuneLoadout.EffectiveLoadout mutated = RuneLoadout.forProfile(profile, false);
            helper.assertTrue(mutated != first && mutated.all().contains(SkyllaRunes.id("lifesteal", 2)),
                    "Profile revision bump must invalidate cached loadout");
        } finally {
            RuneLoadout.clearProfileCache();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_economy_sync_packet_memoized_and_invalidated(final GameTestHelper helper) {
        try {
            EconomyService.invalidateSyncPacketCache();
            S2CSyncEconomyPacket first = EconomyService.createEconomySyncPacket();
            S2CSyncEconomyPacket again = EconomyService.createEconomySyncPacket();
            helper.assertTrue(first == again,
                    "50 simultaneous logins must reuse one sync packet when config/datapacks are unchanged");
            helper.assertTrue(first.storeListings().size() == RuneRegistry.size() && first.chestTiers().size() == 10,
                    "Sync packet must carry all 360 rune listings and 10 chest tiers");
            long verBefore = SkyllaConfig.configVersion();
            helper.assertTrue(SkyllaConfig.configVersion() == verBefore,
                    "Reading configVersion on a stable loaded config must not churn version counters");

            EconomyService.invalidateSyncPacketCache();
            S2CSyncEconomyPacket rebuilt = EconomyService.createEconomySyncPacket();
            helper.assertTrue(rebuilt != first
                            && rebuilt.storeListings().size() == first.storeListings().size(),
                    "Explicit invalidation must rebuild an equivalent packet");
        } finally {
            EconomyService.invalidateSyncPacketCache();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v22_client_economy_derived_caches_and_edge_math(final GameTestHelper helper) {
        try {
            ClientEconomySnapshot.clearDerivedCaches();
            ClientEconomySnapshot snap = ClientEconomySnapshot.fromPacket(EconomyService.createEconomySyncPacket());
            ResourceLocation lifesteal = SkyllaRunes.id("lifesteal", 1);
            ClientEconomySnapshot.Listing viaNullable = snap.listingOrNull(lifesteal);
            helper.assertTrue(viaNullable != null && snap.listing(lifesteal).orElseThrow() == viaNullable
                            && viaNullable.price() == 500L,
                    "listingOrNull must return the canonical cached Listing instance");
            helper.assertTrue(snap.listingOrNull(Skylla.id("does_not_exist")) == null,
                    "Unknown rune must return null from listingOrNull");

            for (S2CSyncEconomyPacket.ChestTierInfo tier : snap.chestTiers()) {
                ClientEconomySnapshot.ChestTable t1 = snap.chestTable(tier);
                ClientEconomySnapshot.ChestTable t2 = snap.chestTable(tier);
                double chance = t1.runeChancePercent();
                helper.assertTrue(t1 == t2 && chance > 0.0D && chance <= 100.0D,
                        "ChestTable must be memoized with valid rune chance for " + tier.id());
            }
            ItemStack diamond = new ItemStack(Items.DIAMOND);
            helper.assertTrue(snap.isBlacklisted(diamond) == snap.isBlacklisted(diamond),
                    "Per-Item blacklist memo must agree with first evaluation");

            SkillTreeGraph graph = SkillTreeGraph.build(RuneCategories.all(), RuneRegistry.all(), snap::treeOverride);
            helper.assertTrue(graph.nodes().size() == 373 && graph.repairedEdges() == 0,
                    "Synced constellation graph must stay 373 nodes with 0 repaired edges");
            for (SkillTreeEdge edge : graph.edges()) {
                helper.assertTrue(Math.abs(edge.pointX(0.0D) - edge.x0()) < EPS
                                && Math.abs(edge.pointY(0.0D) - edge.y0()) < EPS
                                && Math.abs(edge.pointX(1.0D) - edge.x1()) < EPS
                                && Math.abs(edge.pointY(1.0D) - edge.y1()) < EPS,
                        "Bezier edge endpoints must match exact trimmed endpoints");
                double mx = edge.minX() - 1.0D, my = edge.minY() - 1.0D;
                double xx = edge.maxX() + 1.0D, xy = edge.maxY() + 1.0D;
                helper.assertTrue(edge.intersectsViewport(mx, my, xx, xy, 0.0D)
                                && !edge.intersectsViewport(xx + 50.0D, xy + 50.0D, xx + 90.0D, xy + 90.0D, 0.0D),
                        "Edge viewport culling must accept its own bounds and reject distant regions");
            }
        } finally {
            ClientEconomySnapshot.clearDerivedCaches();
        }
        helper.succeed();
    }


    @GameTest(template = TEMPLATE)
    public static void v23_hud_layout_orientation_minimal_and_overflow(final GameTestHelper helper) {
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(0, 4) == 0 && HudLayoutMath.hiddenStatusCount(0, 4) == 0,
                "Empty status set must produce 0 slots");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(4, 4) == 4 && HudLayoutMath.hiddenStatusCount(4, 4) == 0,
                "Exact capacity must not reserve an overflow slot");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(5, 4) == 3 && HudLayoutMath.hiddenStatusCount(5, 4) == 2,
                "5 statuses in 4 chips must show 3 statuses + '+2' overflow");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(5, 1) == 0 && HudLayoutMath.hiddenStatusCount(5, 1) == 5,
                "1-chip cap with overflow must collapse entirely into a single '+5' chip");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(10, 8) == 7 && HudLayoutMath.hiddenStatusCount(10, 8) == 3,
                "8-chip cap must reserve 1 slot for '+3'");
        helper.assertTrue(HudLayoutMath.clampMaxChips(-3) == 1 && HudLayoutMath.clampMaxChips(99) == HudLayoutMath.MAX_MAX_CHIPS
                        && HudLayoutMath.MAX_MAX_CHIPS == 16,
                "Max chips must clamp to [1, 16]");
        helper.assertTrue(HudLayoutMath.clampHudOpacityPercent(-10) == 0 && HudLayoutMath.clampHudOpacityPercent(140) == 100,
                "HUD opacity percent must clamp to [0, 100]");
        helper.assertTrue(HudLayoutMath.clampMenuOpacityPercent(0) == 35 && HudLayoutMath.clampMenuOpacityPercent(150) == 100,
                "Menu opacity percent must clamp to [35, 100]");
        helper.assertTrue(Math.abs(HudLayoutMath.opacityFactor(50) - 0.5F) < 1.0E-6F,
                "50% opacity factor must be 0.5");
        helper.assertTrue(HudLayoutMath.Anchor.fromName(null) == HudLayoutMath.Anchor.BOTTOM_RIGHT
                        && HudLayoutMath.Anchor.fromName(" top_left ") == HudLayoutMath.Anchor.TOP_LEFT
                        && HudLayoutMath.Anchor.fromName("garbage") == HudLayoutMath.Anchor.BOTTOM_RIGHT,
                "Corrupt/legacy TOML anchor strings must safely fall back to BOTTOM_RIGHT");
        helper.assertTrue(HudLayoutMath.Orientation.fromName("horizontal") == HudLayoutMath.Orientation.HORIZONTAL
                        && HudLayoutMath.Orientation.fromName(null) == HudLayoutMath.Orientation.VERTICAL
                        && HudLayoutMath.Orientation.HORIZONTAL.next() == HudLayoutMath.Orientation.VERTICAL,
                "Orientation parsing & cycling must round-trip");

        int[][] screens = {{854, 480}, {427, 240}, {320, 240}, {120, 90}, {80, 60}};
        double[] scales = {0.75D, 1.0D, 1.25D, 1.50D, Double.NaN};
        int[] counts = {1, 3, 8};
        for (HudLayoutMath.Anchor anchor : HudLayoutMath.Anchor.values()) {
            for (HudLayoutMath.Orientation orientation : HudLayoutMath.Orientation.values()) {
                for (double scale : scales) {
                    for (boolean compact : new boolean[]{false, true}) {
                        for (boolean minimal : new boolean[]{false, true}) {
                            for (int[] scr : screens) {
                                for (int count : counts) {
                                    for (int[] off : new int[][]{{0, 0}, {-9999, 9999}, {9999, -9999}}) {
                                        HudLayoutMath.Placement p = HudLayoutMath.compute(
                                                scr[0], scr[1], anchor, off[0], off[1], scale, count,
                                                compact, minimal, orientation);
                                        helper.assertTrue(p.width() >= 1 && p.height() >= 1,
                                                "Chip dimensions must stay >= 1px");
                                        for (int i = 0; i < count; i++) {
                                            int cx = p.chipX(i);
                                            int cy = p.chipY(i);
                                            helper.assertTrue(cx >= 0 && cy >= 0
                                                            && cx + p.width() <= scr[0] && cy + p.height() <= scr[1],
                                                    "Chip " + i + " out of bounds on " + scr[0] + "x" + scr[1]
                                                            + " anchor=" + anchor + " ori=" + orientation + " at "
                                                            + cx + "," + cy + " size " + p.width() + "x" + p.height());
                                            if (i > 0) {
                                                int px = p.chipX(i - 1);
                                                int py = p.chipY(i - 1);
                                                boolean overlap = cx < px + p.width() && px < cx + p.width()
                                                        && cy < py + p.height() && py < cy + p.height();
                                                helper.assertTrue(!overlap, "Adjacent chips must never overlap");
                                            }
                                        }
                                        if (!compact && orientation == HudLayoutMath.Orientation.HORIZONTAL && scr[0] == 854) {
                                            helper.assertTrue(p.horizontal() && p.stepY() == 0,
                                                    "Full-size horizontal mode must have zero Y step");
                                            helper.assertTrue(anchor.isRight() ? p.stepX() < 0 : p.stepX() > 0,
                                                    "Right-anchored rows must grow right-to-left so slot 0 stays pinned");
                                        }
                                        if (compact || orientation == HudLayoutMath.Orientation.VERTICAL) {
                                            helper.assertTrue(!p.horizontal() && p.stepX() == 0,
                                                    "Vertical/compact stacks must have zero X step");
                                        }
                                        if (anchor.isBottom() && scr[0] == 854 && scr[1] == 480 && count == 1
                                                && scale == 1.0D && off[0] == 0 && off[1] == 0) {
                                            helper.assertTrue(p.y() + p.height() == 480 - 44,
                                                    "Unshifted bottom HUD must sit flush above the 44px hotbar strip");
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v23_progress_bar_specular_alpha_never_exceeds_fill(final GameTestHelper helper) {
        int prev = -1;
        for (int alpha = 0; alpha <= 255; alpha++) {
            int sheen = HudStatusMath.specularAlpha(alpha);
            helper.assertTrue(sheen >= 0 && sheen <= alpha,
                    "Specular highlight alpha " + sheen + " must never exceed fill alpha " + alpha);
            helper.assertTrue(sheen >= prev, "Specular alpha must be monotonic non-decreasing");
            prev = sheen;
        }
        helper.assertTrue(HudStatusMath.specularAlpha(255) == 140 && HudStatusMath.specularAlpha(999) == 140,
                "Opaque fill keeps the original 140-alpha highlight");
        helper.assertTrue(HudStatusMath.specularAlpha(0) == 0 && HudStatusMath.specularAlpha(-20) == 0,
                "Transparent/negative fill produces no highlight");
        helper.assertTrue(HudStatusMath.specularAlpha(121) <= 121 && HudStatusMath.specularAlpha(121) < 140,
                "Regression: translucent 121-alpha fill must not flash a 140-alpha highlight");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v23_client_status_revision_and_kind_filters(final GameTestHelper helper) {
        ClientRuneStatusCache.clear();
        try {
            long rev0 = ClientRuneStatusCache.revision();
            long now = helper.getLevel().getGameTime();
            ResourceLocation aegis = Skylla.id("aegis");
            ResourceLocation tailwind = Skylla.id("tailwind");
            ClientRuneStatusCache.accept(now, java.util.Map.of(aegis, 200L), java.util.Map.of(aegis, 200L));
            long rev1 = ClientRuneStatusCache.revision();
            helper.assertTrue(rev1 > rev0, "accept() must bump revision");
            // Same game tick packet replaces Aegis with Tailwind — HUD memo key must observe it immediately.
            ClientRuneStatusCache.accept(now, java.util.Map.of(tailwind, 120L), java.util.Map.of(tailwind, 120L));
            long rev2 = ClientRuneStatusCache.revision();
            helper.assertTrue(rev2 > rev1
                            && ClientRuneStatusCache.remainingCooldownTicks(aegis, now) == 0L
                            && ClientRuneStatusCache.remainingCooldownTicks(tailwind, now) == 120L,
                    "Same-tick sync packet must invalidate HUD memoization via revision()");
            long rev3 = ClientRuneStatusCache.revision();
            ClientRuneStatusCache.clear();
            helper.assertTrue(ClientRuneStatusCache.revision() > rev3 && !ClientRuneStatusCache.isSynced(),
                    "clear() must bump revision and reset sync state");

            ClientRuneStatusCache.accept(now,
                    java.util.Map.of(aegis, 200L, tailwind, 120L),
                    java.util.Map.of(aegis, 200L, tailwind, 120L));
            AbilityTuning tuning = AbilityTuning.defaults();
            ResourceLocation berserker = SkyllaRunes.id("berserker", 3);
            ResourceLocation tailwind1 = SkyllaRunes.id("tailwind", 1);
            RuneLevelSpec twSpec = tuning.specFor(tailwind1);
            MobEffectInstance speedSurge = new MobEffectInstance(
                    MobEffects.MOVEMENT_SPEED, Math.max(2, twSpec.durationTicks() - 10), twSpec.amplifier());
            java.util.List<ResourceLocation> loadout = java.util.List.of(aegis, tailwind1, berserker);

            var none = RuneLiveStatus.collect(loadout, tuning, true, now,
                    e -> e == MobEffects.MOVEMENT_SPEED ? speedSurge : null, 6.0F, 20.0F, true, 0);
            helper.assertTrue(none.isEmpty(), "kindMask=0 must hide every chip");

            var surgesOnly = RuneLiveStatus.collect(loadout, tuning, true, now,
                    e -> e == MobEffects.MOVEMENT_SPEED ? speedSurge : null, 6.0F, 20.0F, true, 0b001);
            helper.assertTrue(surgesOnly.size() == 1 && surgesOnly.get(0).kind() == RuneLiveStatus.Kind.SURGE
                            && surgesOnly.get(0).familyId().equals(tailwind),
                    "Surge-only mask must show just the active Tailwind surge, got " + surgesOnly);

            var cdsOnly = RuneLiveStatus.collect(loadout, tuning, true, now,
                    e -> e == MobEffects.MOVEMENT_SPEED ? speedSurge : null, 6.0F, 20.0F, true, 0b010);
            helper.assertTrue(cdsOnly.size() == 2
                            && cdsOnly.stream().allMatch(en -> en.kind() == RuneLiveStatus.Kind.COOLDOWN)
                            && cdsOnly.stream().anyMatch(en -> en.familyId().equals(tailwind) && en.remainingTicks() == 120L),
                    "Disabling surges must let Tailwind fall through to its ticking cooldown: " + cdsOnly);

            var stancesOnly = RuneLiveStatus.collect(loadout, tuning, true, now,
                    e -> e == MobEffects.MOVEMENT_SPEED ? speedSurge : null, 6.0F, 20.0F, true, 0b100);
            helper.assertTrue(stancesOnly.size() == 1 && stancesOnly.get(0).kind() == RuneLiveStatus.Kind.STANCE,
                    "Stance-only mask must show just low-HP Berserker");

            // Default 7-arg overload remains identical to mask=0b111.
            var legacy = RuneLiveStatus.collect(loadout, tuning, true, now,
                    e -> e == MobEffects.MOVEMENT_SPEED ? speedSurge : null, 6.0F, 20.0F, true);
            var maskedAll = RuneLiveStatus.collect(loadout, tuning, true, now,
                    e -> e == MobEffects.MOVEMENT_SPEED ? speedSurge : null, 6.0F, 20.0F, true, 0b111);
            helper.assertTrue(legacy.equals(maskedAll), "7-arg collect must delegate to mask=0b111");
        } finally {
            ClientRuneStatusCache.clear();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v23_tree_camera_hard_bounds_target_and_fling(final GameTestHelper helper) {
        TreeCamera cam = new TreeCamera();
        cam.snapTo(0.0D, 0.0D, 1.0D);
        // Hold D (pan right) far past the hard boundary, then verify reverse input responds immediately.
        for (int i = 0; i < 600; i++) {
            cam.panKeyboard(-1200.0D, 0.0D, 0.1D);
            cam.step(0.1D, false);
        }
        double tr = Math.hypot(cam.targetX(), cam.targetY());
        double cr = Math.hypot(cam.x(), cam.y());
        helper.assertTrue(tr <= TreeCamera.HARD_RADIUS + 1.0E-6D && cr <= TreeCamera.HARD_RADIUS + 1.0E-6D,
                "Both camera position and target must stay inside HARD_RADIUS (target r=" + tr + ", pos r=" + cr + ")");
        double beforeX = cam.targetX();
        cam.panKeyboard(600.0D, 0.0D, 0.05D);
        helper.assertTrue(cam.targetX() < beforeX - 20.0D,
                "Reverse pan at the wall must move the target inward on the very first frame (no pan debt)");

        // Outward fling into the wall must cancel outward radial velocity instead of pinning in place.
        TreeCamera fling = new TreeCamera();
        fling.snapTo(TreeCamera.HARD_RADIUS - 2.0D, 0.0D, 1.0D);
        fling.beginDrag();
        fling.dragBy(-400.0D, 0.0D, 0.016D);
        fling.endDrag(true);
        // Frame 1 after release crosses HARD_RADIUS: sub-step wall projection cancels outward radial velocity
        // so soft spring + smoothing relax inward immediately (never exceeding HARD_RADIUS, never pinned).
        fling.step(0.016D, false);
        double wallR = Math.hypot(fling.x(), fling.y());
        helper.assertTrue(wallR <= TreeCamera.HARD_RADIUS + 1.0E-6D && wallR < TreeCamera.HARD_RADIUS,
                "Strong outward fling must stay inside HARD_RADIUS and relax inward on frame 1, got r=" + wallR);
        fling.step(0.016D, false);
        double afterWallR = Math.hypot(fling.x(), fling.y());
        helper.assertTrue(afterWallR < wallR - 1.0D,
                "Outward velocity must be cancelled at the wall so soft spring pulls inward on frame 2 (r=" + afterWallR + ")");
        double relaxR = afterWallR;
        for (int i = 0; i < 4; i++) {
            fling.step(0.016D, false);
            double nextR = Math.hypot(fling.x(), fling.y());
            helper.assertTrue(nextR < relaxR && nextR <= TreeCamera.HARD_RADIUS + 1.0E-6D,
                    "Post-wall fling must keep relaxing inward without pinning (prev=" + relaxR + ", next=" + nextR + ")");
            relaxR = nextR;
        }

        // Separate camera pinned at the wall: reverse keyboard pan must respond on frame 1.
        TreeCamera pinned = new TreeCamera();
        pinned.snapTo(TreeCamera.HARD_RADIUS - 2.0D, 0.0D, 1.0D);
        pinned.beginDrag();
        pinned.dragBy(-400.0D, 0.0D, 0.016D);
        pinned.endDrag(true);
        pinned.step(0.016D, false);
        double flingTargetX = pinned.targetX();
        pinned.panKeyboard(600.0D, 0.0D, 0.05D);
        helper.assertTrue(pinned.targetX() < flingTargetX - 20.0D,
                "Reverse pan immediately after hitting the wall with a fling must respond on frame 1");

        double prevR = afterWallR;
        for (int i = 0; i < 120; i++) {
            fling.step(0.05D, false);
            double r = Math.hypot(fling.x(), fling.y());
            helper.assertTrue(r <= TreeCamera.HARD_RADIUS + 1.0E-6D && r <= prevR + 1.0E-6D,
                    "Cancelled outward fling must spring monotonically inward, never drift outward ("
                            + prevR + " -> " + r + ")");
            prevR = r;
        }

        // Zooming far out near a screen corner must not leave targetX/targetY outside HARD_RADIUS after step.
        TreeCamera zoomCam = new TreeCamera();
        zoomCam.snapTo(1500.0D, 1500.0D, 2.0D);
        zoomCam.zoomAt(0.0D, 0.0D, 400.0D, 300.0D, 0.05D);
        zoomCam.step(0.016D, false);
        helper.assertTrue(Math.hypot(zoomCam.targetX(), zoomCam.targetY()) <= TreeCamera.HARD_RADIUS + 1.0E-6D,
                "Extreme zoom-out must clamp target inside HARD_RADIUS on the first step");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v23_menu_graph_cache_reuses_relaxed_dag_per_rules_snapshot(final GameTestHelper helper) {
        SkillTreeGraphCache.clear();
        try {
            int runeCount = RuneRegistry.size();
            helper.assertTrue(runeCount == 360, "Built-in catalog must be bootstrapped before graph cache test");
            long before = SkillTreeGraphCache.buildCount();
            int[] supplierCalls = {0, 0};
            java.util.function.Supplier<java.util.List<RuneCategory>> cats = () -> {
                supplierCalls[0]++;
                return RuneCategories.all();
            };
            java.util.function.Supplier<java.util.List<RuneDefinition>> runes = () -> {
                supplierCalls[1]++;
                return RuneRegistry.all();
            };

            ClientEconomySnapshot snapA = ClientEconomySnapshot.unsynced();
            SkillTreeGraph g1 = SkillTreeGraphCache.getOrBuild(
                    snapA, runeCount, 1L, cats, runes, snapA::treeOverride);
            helper.assertTrue(SkillTreeGraphCache.buildCount() == before + 1L
                            && supplierCalls[0] == 1 && supplierCalls[1] == 1,
                    "First open must relax the graph exactly once");
            SkillTreeNode nexus = g1.node(SkillTreeGraph.NEXUS_ID).orElse(null);
            helper.assertTrue(nexus != null && nexus.x() == 0.0D && nexus.y() == 0.0D
                            && g1.runeNodes().size() == runeCount && g1.edges().size() >= runeCount,
                    "Cached graph must contain the pinned Nexus, all 360 runes, and prerequisite edges");
            helper.assertTrue(g1.signature().equals(SkillTreeGraph.buildDefault().signature()),
                    "Unsynced cached layout must be identical to a direct deterministic buildDefault()");

            // Simulate 64 menu opens / window resizes against unchanged rules: zero rebuilds, zero supplier calls.
            for (int open = 0; open < 64; open++) {
                SkillTreeGraph again = SkillTreeGraphCache.getOrBuild(
                        snapA, runeCount, 1L, cats, runes, snapA::treeOverride);
                helper.assertTrue(again == g1, "Reopening with the same rules snapshot must reuse the graph instance");
            }
            helper.assertTrue(SkillTreeGraphCache.buildCount() == before + 1L
                            && supplierCalls[0] == 1 && supplierCalls[1] == 1,
                    "Cache hits must skip relaxation AND category/rune suppliers (no registry re-sort)");

            // Uncacheable null rules token builds fresh graphs without evicting or poisoning the memoized entry.
            SkillTreeGraph uncached = SkillTreeGraphCache.getOrBuild(
                    null, runeCount, 1L, cats, runes, snapA::treeOverride);
            helper.assertTrue(uncached != g1 && SkillTreeGraphCache.buildCount() == before + 2L,
                    "Null rules identity must build uncached");
            helper.assertTrue(SkillTreeGraphCache.getOrBuild(snapA, runeCount, 1L, cats, runes, snapA::treeOverride) == g1
                            && SkillTreeGraphCache.buildCount() == before + 2L,
                    "Uncached build must not evict the memoized rules snapshot");

            // Equal-content but distinct economy snapshot (e.g. login sync) rebuilds once, then stabilizes.
            ClientEconomySnapshot snapB = ClientEconomySnapshot.unsynced();
            SkillTreeGraph g2 = SkillTreeGraphCache.getOrBuild(
                    snapB, runeCount, 1L, cats, runes, snapB::treeOverride);
            helper.assertTrue(g2 != g1 && g2.signature().equals(g1.signature())
                            && SkillTreeGraphCache.buildCount() == before + 3L,
                    "Distinct rules snapshot identity must rebuild once with identical layout for equal rules");
            helper.assertTrue(SkillTreeGraphCache.getOrBuild(snapB, runeCount, 1L, cats, runes, snapB::treeOverride) == g2
                            && SkillTreeGraphCache.buildCount() == before + 3L,
                    "Replacement snapshot must become the new single-entry memo owner");

            // Datapack tree overrides actually change coordinates through the cache (no stale layout reuse).
            ResourceLocation aegis1 = SkyllaRunes.id("aegis", 1);
            SkillTreeGraph.TreeOverride moved = new SkillTreeGraph.TreeOverride(1234, -876, java.util.List.of());
            SkillTreeGraph g3 = SkillTreeGraphCache.getOrBuild(
                    snapB, runeCount, 2L, cats, runes,
                    id -> id.equals(aegis1) ? moved : SkillTreeGraph.TreeOverride.NONE);
            SkillTreeNode movedNode = g3.node(aegis1).orElse(null);
            helper.assertTrue(SkillTreeGraphCache.buildCount() == before + 4L && movedNode != null
                            && !g3.signature().equals(g2.signature()),
                    "Rules-version bump must rebuild when datapack tree overrides change");
            helper.assertTrue(movedNode != null
                            && Double.isFinite(movedNode.x()) && Double.isFinite(movedNode.y())
                            && Math.hypot(movedNode.x(), movedNode.y()) <= SkillTreeGraph.MAX_WORLD_RADIUS + 1.0E-6D,
                    "Relaxed moved node must remain finite and inside MAX_WORLD_RADIUS");

            // Registry-size key change and explicit clear() both invalidate.
            SkillTreeGraphCache.getOrBuild(snapB, runeCount + 1, 2L, cats, runes, snapB::treeOverride);
            helper.assertTrue(SkillTreeGraphCache.buildCount() == before + 5L,
                    "Rune-count change must invalidate the cached layout");
            SkillTreeGraphCache.clear();
            SkillTreeGraphCache.getOrBuild(snapB, runeCount + 1, 2L, cats, runes, snapB::treeOverride);
            helper.assertTrue(SkillTreeGraphCache.buildCount() == before + 6L,
                    "clear() (logout) must force a fresh layout on next open");
        } finally {
            SkillTreeGraphCache.clear();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v23_menu_overdraw_culling_lattice_cap_and_ambient_gate(final GameTestHelper helper) {
        // Nebula lattice span: tight for normal viewports, hard-capped for extreme windows / tiny cells, NaN-safe.
        helper.assertTrue(AtmosphereMath.latticeCellSpan(0.0D, 645.0D, 4) == 0
                        && AtmosphereMath.latticeCellSpan(-20.0D, 645.0D, 4) == 0
                        && AtmosphereMath.latticeCellSpan(Double.NaN, 645.0D, 4) == 0,
                "Empty/NaN viewport needs zero spare lattice cells");
        helper.assertTrue(AtmosphereMath.latticeCellSpan(800.0D, 645.0D, 4) == 3
                        && AtmosphereMath.latticeCellSpan(450.0D, 645.0D, 4) == 2,
                "Typical 800x450 canvas at far zoom checks only 4x3 lattice cells per layer");
        helper.assertTrue(AtmosphereMath.latticeCellSpan(100_000.0D, 1.0D, 4) == 4
                        && AtmosphereMath.latticeCellSpan(800.0D, Double.NaN, 4) == 4
                        && AtmosphereMath.latticeCellSpan(800.0D, 0.0D, 4) == 4
                        && AtmosphereMath.latticeCellSpan(800.0D, 645.0D, -2) == 0,
                "Lattice span must clamp degenerate pitches and hard caps without overflowing");
        int prevSpan = 0;
        for (int w = 0; w <= 12_000; w += 37) {
            int span = AtmosphereMath.latticeCellSpan(w, 645.0D, 4);
            helper.assertTrue(span >= prevSpan && span <= 4, "Lattice span must be monotonic within [0, cap]");
            prevSpan = span;
        }

        // Conservative glow culling: fully off-screen halos/pulse waves skip; rotated corners are never culled.
        helper.assertTrue(!AtmosphereMath.glowIntersectsRect(-2400.0F, -1800.0F, 1000.0F, true,
                        0.0F, 0.0F, 900.0F, 500.0F),
                "Off-screen Nexus pulse wave must be skipped before vertex emission");
        helper.assertTrue(AtmosphereMath.glowIntersectsRect(400.0F, 225.0F, 300.0F, true,
                        0.0F, 0.0F, 900.0F, 500.0F)
                        && AtmosphereMath.glowIntersectsRect(-24.0F, 100.0F, 50.0F, false,
                        0.0F, 0.0F, 900.0F, 500.0F)
                        && !AtmosphereMath.glowIntersectsRect(-26.0F, 100.0F, 50.0F, false,
                        0.0F, 0.0F, 900.0F, 500.0F),
                "Unrotated glow edge overlap uses exact half-diameter bounds");
        // At 45 degrees a 50px square centered 30px left of the viewport reaches +5.36px inside via its corner:
        // half-side (25px) would falsely cull it; circumscribed radius (d/sqrt(2) = 35.36px) must keep it.
        helper.assertTrue(!AtmosphereMath.circleIntersectsRect(-30.0F, 225.0F, 25.0F, 0.0F, 0.0F, 900.0F, 500.0F)
                        && AtmosphereMath.glowIntersectsRect(-30.0F, 225.0F, 50.0F, true,
                        0.0F, 0.0F, 900.0F, 500.0F),
                "Rotated glow culling must use circumscribed corner radius so visible corners are never dropped");
        helper.assertTrue(AtmosphereMath.glowIntersectsRect(905.0F, 505.0F, 20.0F, false,
                        900.0F, 500.0F, 0.0F, 0.0F)
                        && !AtmosphereMath.glowIntersectsRect(Float.NaN, 10.0F, 20.0F, true, 0.0F, 0.0F, 10.0F, 10.0F)
                        && !AtmosphereMath.glowIntersectsRect(5.0F, 5.0F, 0.0F, false, 0.0F, 0.0F, 10.0F, 10.0F),
                "Inverted rects normalize like GuiDraw.rect; NaN centers and zero diameters are rejected");

        // Full-window outer ambient pass gating (2 full-screen additive quads saved under Solid / >=90% panels).
        for (int opaquePct : new int[]{90, 92, 96, 100, 500}) {
            helper.assertTrue(!HudLayoutMath.outerGlowVisible(false, opaquePct),
                    "Outer ambient must be skipped under >=90% shell over opaque void (pct=" + opaquePct + ")");
            helper.assertTrue(HudLayoutMath.outerGlowVisible(true, opaquePct),
                    "Live-world backdrop keeps outer ambient visible at any panel opacity");
        }
        for (int glassPct : new int[]{-50, 35, 62, 89}) {
            helper.assertTrue(HudLayoutMath.outerGlowVisible(false, glassPct),
                    "Translucent glass panels (<90% after clamp) keep outer ambient visible (pct=" + glassPct + ")");
        }

        // Settings preview PREVIEW_IDS[3] invariant: bitCount(kindMask) always equals enabled-kind count <= 3.
        for (int bits = 0; bits < 8; bits++) {
            boolean s = (bits & 1) != 0;
            boolean c = (bits & 2) != 0;
            boolean t = (bits & 4) != 0;
            int mask = HudLayoutMath.kindMask(s, c, t);
            int enabled = (s ? 1 : 0) + (c ? 1 : 0) + (t ? 1 : 0);
            helper.assertTrue(mask == bits && Integer.bitCount(mask) == enabled && enabled <= 3,
                    "kindMask popcount must equal preview ID fill count for bits=" + bits);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v25_scissor_math_pose_bounds_intersection_and_nesting_balance(final GameTestHelper helper) {
        int[] out = new int[4];
        int w = 854;
        int h = 480;

        // Identity & inverted-corner normalization.
        helper.assertTrue(ScissorMath.bounds(16, 60, 838, 462, w, h, out)
                        && out[0] == 16 && out[1] == 60 && out[2] == 838 && out[3] == 462,
                "Identity scissor bounds must pass through unchanged");
        helper.assertTrue(ScissorMath.bounds(838, 462, 16, 60, w, h, out)
                        && out[0] == 16 && out[1] == 60 && out[2] == 838 && out[3] == 462,
                "Inverted scissor corners must normalize like GuiDraw.rect");

        // Entrance translations (view switch contentDy=5, popover slideDy=6, fractional HUD spring offsets)
        // round OUTWARD so no transformed edge pixel is ever clipped.
        helper.assertTrue(ScissorMath.transformedBounds(10, 20, 110, 70,
                        1.0D, 0.0D, 0.0D, 1.0D, 0.0D, 5.0D, w, h, out)
                        && out[0] == 10 && out[1] == 25 && out[2] == 110 && out[3] == 75,
                "Pose Y translation must shift scissor bounds exactly");
        double c = Math.cos(0.61D), sn = Math.sin(0.61D);
        for (double sc : new double[]{-1.25D, 0.75D, 1.0D, 1.5D, 2.0D}) {
            for (double rot : new double[]{0.0D, 0.61D, Math.PI / 4.0D, -1.2D}) {
                double rc = Math.cos(rot), rs = Math.sin(rot);
                // Column-major affine: rotation * scale + fractional translation.
                double m00 = rc * sc, m01 = rs * sc;
                double m10 = -rs * sc, m11 = rc * sc;
                double tx = 120.37D, ty = 95.63D;
                helper.assertTrue(ScissorMath.transformedBounds(-12.4D, -8.2D, 34.6D, 22.9D,
                                m00, m01, m10, m11, tx, ty, w, h, out),
                        "On-screen transformed rect must produce positive scissor area");
                double[] xs = {-12.4D, -12.4D, 34.6D, 34.6D};
                double[] ys = {-8.2D, 22.9D, 22.9D, -8.2D};
                for (int k = 0; k < 4; k++) {
                    double px = m00 * xs[k] + m10 * ys[k] + tx;
                    double py = m01 * xs[k] + m11 * ys[k] + ty;
                    helper.assertTrue(px >= out[0] && px <= out[2] && py >= out[1] && py <= out[3],
                            "Outward-rounded scissor AABB must contain every transformed corner");
                }
                double diagBound = Math.ceil(Math.hypot(47.0D, 31.1D) * Math.abs(sc)) + 2;
                helper.assertTrue(out[0] >= 0 && out[1] >= 0 && out[2] <= w && out[3] <= h
                                && out[2] - out[0] <= diagBound && out[3] - out[1] <= diagBound,
                        "Scissor AABB must stay tight (<= circumscribed diagonal + rounding) within window");
            }
        }
        // 45-degree square of half-side 10 has exact circumscribed half-extent 10*sqrt(2) ≈ 14.142 -> +/-15.
        double d45 = Math.PI / 4.0D;
        helper.assertTrue(ScissorMath.transformedBounds(-10, -10, 10, 10,
                        Math.cos(d45), Math.sin(d45), -Math.sin(d45), Math.cos(d45), 200, 200, w, h, out)
                        && out[0] == 185 && out[1] == 185 && out[2] == 215 && out[3] == 215,
                "45-degree rotated square scissor AABB must use outward floor/ceil around +/-10*sqrt(2)");
        helper.assertTrue(Math.abs(c) < 1.0D && Math.abs(sn) < 1.0D, "sanity");

        // Window clamping: partial overlap clamps to [0,w]x[0,h]; fully off-screen & minimized windows skip.
        helper.assertTrue(ScissorMath.bounds(-20, -10, 25, 30, w, h, out)
                        && out[0] == 0 && out[1] == 0 && out[2] == 25 && out[3] == 30,
                "Partially off-screen scissor must clamp to window origin");
        helper.assertTrue(!ScissorMath.bounds(-50, 10, -1, 30, w, h, out)
                        && !ScissorMath.bounds(10, h + 1, 30, h + 40, w, h, out)
                        && !ScissorMath.bounds(w + 5, 10, w + 40, 30, w, h, out),
                "Fully off-screen scissors must be skipped without touching GL state");
        helper.assertTrue(ScissorMath.bounds(-100, -100, w + 100, h + 100, w, h, out)
                        && out[0] == 0 && out[1] == 0 && out[2] == w && out[3] == h,
                "Oversized scissor must clamp to full GUI window");
        helper.assertTrue(!ScissorMath.bounds(10, 10, 50, 50, 0, h, out)
                        && out[0] == 0 && out[2] == 0
                        && !ScissorMath.bounds(10, 10, 50, 50, w, -1, out)
                        && !ScissorMath.bounds(10, 10, 10, 50, w, h, out),
                "Minimized windows and zero-area rects must never enable a 0x0 GL scissor");

        // Non-finite inputs & int extremes: reject NaN/Infinity (including 0*Infinity -> NaN corner), no overflow.
        helper.assertTrue(!ScissorMath.bounds(Double.NaN, 10, 50, 50, w, h, out)
                        && !ScissorMath.bounds(10, 10, Double.POSITIVE_INFINITY, 50, w, h, out)
                        && !ScissorMath.transformedBounds(10, 10, 50, 50,
                        0.0D, 0.0D, 0.0D, 1.0D, Double.POSITIVE_INFINITY, 0.0D, w, h, out)
                        && !ScissorMath.transformedBounds(10, 10, 50, 50,
                        1.0D, Double.NaN, 0.0D, 1.0D, 0.0D, 0.0D, w, h, out)
                        && !ScissorMath.transformedBounds(10, 10, 50, 50,
                        1.0E308, 0.0D, 0.0D, 1.0D, 1.0E308, 0.0D, w, h, out),
                "Non-finite coordinates, matrix terms, or overflowed corners must be rejected safely");
        helper.assertTrue(ScissorMath.bounds(Integer.MIN_VALUE, Integer.MIN_VALUE,
                        Integer.MAX_VALUE, Integer.MAX_VALUE, w, h, out)
                        && out[0] == 0 && out[1] == 0 && out[2] == w && out[3] == h,
                "Extreme int rectangles must clamp without int overflow");

        // Intersection: child (minimap) intersects canvas; parent snapshot remains untouched; disjoint -> empty.
        int[] canvas = {16, 60, 838, 462};
        int[] child = {720, 370, 834, 458};
        helper.assertTrue(ScissorMath.intersectInPlace(child, canvas[0], canvas[1], canvas[2], canvas[3])
                        && child[0] == 720 && child[1] == 370 && child[2] == 834 && child[3] == 458
                        && canvas[0] == 16 && canvas[1] == 60 && canvas[2] == 838 && canvas[3] == 462,
                "Nested minimap intersection must not mutate parent scissor");
        int[] disjoint = {520, 30, 838, 200};
        helper.assertTrue(!ScissorMath.intersectInPlace(disjoint, 720, 370, 834, 458)
                        && disjoint[2] >= disjoint[0] && disjoint[3] >= disjoint[1],
                "Disjoint popover-vs-minimap intersection must report empty with normalized coordinates");

        // Vanilla 1.20.1 ScissorStack model: push(rect) intersects with peek(); pop() restores new peek()
        // or disables GL scissor when empty. Strict 1:1 push/pop survives thousands of nested canvas->minimap
        // frames with depth 0 & scissor OFF after every frame; the old re-enable-parent exit left child active.
        java.util.ArrayDeque<int[]> vanillaStack = new java.util.ArrayDeque<>();
        int[] activeGl = null;
        for (int frame = 0; frame < 2_000; frame++) {
            int dy = frame % 6; // view-switch entrance translation varying per frame
            int[] outer = {16, 60 + dy, 838, 462 + dy};
            int[] inner = {720, 370 + dy, 834, 458 + dy};
            vanillaStack.push(outer.clone());
            activeGl = outer.clone();
            int[] effInner = inner.clone();
            helper.assertTrue(ScissorMath.intersectInPlace(effInner, outer[0], outer[1], outer[2], outer[3]),
                    "Minimap must intersect canvas on every frame");
            vanillaStack.push(effInner);
            activeGl = effInner.clone();
            // Child exit: ONE pop restores exact parent (canvas), not parent-intersected-with-child.
            vanillaStack.pop();
            activeGl = vanillaStack.peek();
            helper.assertTrue(activeGl != null && java.util.Arrays.equals(activeGl, outer),
                    "Child scissor pop must restore exact canvas rect on frame " + frame);
            // Root exit: ONE pop empties stack & disables GL scissor so world clear/render is never clipped.
            vanillaStack.pop();
            activeGl = vanillaStack.peek();
            helper.assertTrue(activeGl == null && vanillaStack.isEmpty(),
                    "Root scissor pop must disable GL scissor after every frame (frame " + frame + ")");
        }
        helper.assertTrue(activeGl == null && vanillaStack.isEmpty(), "Scissor stack must end completely empty");

        // Document the exact pre-v0.2.5 failure mode this guards against: re-pushing parent on nested exit
        // intersects parent with the child top (minimap), so the single root pop leaves minimap scissor ON.
        vanillaStack.push(new int[]{16, 60, 838, 462});
        vanillaStack.push(new int[]{720, 370, 834, 458});
        int[] buggyRestore = {16, 60, 838, 462};
        ScissorMath.intersectInPlace(buggyRestore, 720, 370, 834, 458);
        vanillaStack.push(buggyRestore);
        vanillaStack.pop(); // old root 'disableScissor()' popped only one entry
        int[] leaked = vanillaStack.peek();
        helper.assertTrue(leaked != null && java.util.Arrays.equals(leaked, new int[]{720, 370, 834, 458}),
                "Regression model must reproduce old leaked-minimap-scissor failure when parent is re-pushed");
        vanillaStack.clear();
        helper.succeed();
    }

    // ============================================================ v0.3.0: Constellation Ascension

    @GameTest(template = TEMPLATE)
    public static void v30_rarities_categories_and_ascended_lineage_specs(final GameTestHelper helper) {
        RuneRarity[] ordered = RuneRarity.values();
        helper.assertTrue(ordered.length == 11, "v0.3.1 must define 11 rarities (through X Eternal)");
        for (int i = 0; i < ordered.length; i++) {
            helper.assertTrue(ordered[i].sortOrder() == i, ordered[i] + " sortOrder must equal ordinal");
            helper.assertTrue(RuneRarity.fromSortOrder(i) == ordered[i], "fromSortOrder roundtrip failed at " + i);
            helper.assertTrue(ordered[i].isKeystone() == (i >= RuneRarity.MYTHICAL.sortOrder())
                            && ordered[i].isAscended() == (i >= RuneRarity.RELIC.sortOrder()),
                    ordered[i] + " keystone/ascended flags mismatch");
        }
        helper.assertTrue(RuneRarity.fromSortOrder(-99) == RuneRarity.COMMON
                        && RuneRarity.fromSortOrder(99) == RuneRarity.ETERNAL,
                "fromSortOrder must clamp out-of-range orders");
        helper.assertTrue(RuneLevelSpec.MAX_LEVEL == 10 && RuneLevelSpec.runeRarityForLevel(6) == RuneRarity.RELIC
                        && RuneLevelSpec.runeRarityForLevel(7) == RuneRarity.TRANSCENDENT
                        && RuneLevelSpec.runeRarityForLevel(8) == RuneRarity.ASCENDANT
                        && RuneLevelSpec.runeRarityForLevel(9) == RuneRarity.SOVEREIGN
                        && RuneLevelSpec.runeRarityForLevel(10) == RuneRarity.ETERNAL
                        && RuneLevelSpec.runeRarityForLevel(99) == RuneRarity.ETERNAL,
                "Level->rarity mapping must cover VI Relic through X Eternal");
        helper.assertTrue(RuneCatalog.roman(6).equals("VI") && RuneCatalog.roman(7).equals("VII")
                        && RuneCatalog.roman(8).equals("VIII") && RuneCatalog.roman(9).equals("IX")
                        && RuneCatalog.roman(10).equals("X"),
                "Roman numerals VI-X required");

        String[][] newBranches = {
                {"ember", "cinderwake", "wildfire", "phoenix"},
                {"chronos", "timewarp", "rewind", "tempo"},
                {"void", "singularity", "nullveil", "eclipse"},
                {"tide", "leviathan", "undertow", "springtide"}};
        for (String[] branch : newBranches) {
            ResourceLocation catId = Skylla.id(branch[0]);
            helper.assertTrue(RuneCategories.get(catId).isPresent(), "Missing new category " + catId);
            for (int f = 1; f <= 3; f++) {
                RuneFamily fam = RuneCatalog.family(Skylla.id(branch[f])).orElseThrow();
                helper.assertTrue(fam.category().id().equals(catId), fam.id() + " must sit in " + catId);
                long base = fam.baseStorePrice();
                helper.assertTrue(fam.defaultStorePrice(6) > fam.defaultStorePrice(5)
                                && fam.defaultStorePrice(7) > fam.defaultStorePrice(6)
                                && fam.defaultStorePrice(7) >= base,
                        fam.id() + " VI/VII reference prices must rise strictly above V and base");
            }
        }
        AbilityTuning tuning = AbilityTuning.fromServerConfig();
        for (RuneDefinition def : RuneRegistry.all()) {
            var lines = def.ability().statLines(tuning);
            helper.assertTrue(!lines.isEmpty(), def.id() + " must expose at least one stat line");
            for (var line : lines) {
                String text = line.getString();
                helper.assertTrue(!text.isBlank() && !text.contains("{0") && !text.contains("%s"),
                        def.id() + " stat line has unresolved placeholders: " + text);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_schema3_resonance_counters_and_nbt_migration(final GameTestHelper helper) {
        helper.assertTrue(PlayerRuneProfile.SCHEMA_VERSION == 3, "Profile schema must be 3");
        CompoundTag v2 = new CompoundTag();
        v2.putInt("SchemaVersion", 2);
        v2.putLong("RunicCoins", 777L);
        net.minecraft.nbt.ListTag ids = new net.minecraft.nbt.ListTag();
        ids.add(net.minecraft.nbt.StringTag.valueOf("skylla:aegis_4"));
        v2.put("DiscoveredRunes", ids.copy());
        v2.put("OwnedRunes", ids.copy());
        PlayerRuneProfile p = new PlayerRuneProfile();
        p.loadNBT(v2);
        helper.assertTrue(p.runicCoins() == 777L && p.isOwned(SkyllaRunes.id("aegis", 4))
                        && p.resonance() == 0L && p.totalResonanceEarned() == 0L && p.loadoutPresets().isEmpty(),
                "Schema-2 NBT must migrate cleanly into schema 3 defaults");

        helper.assertTrue(p.addResonance(-50L) == 0L && p.addResonance(0L) == 0L && p.resonance() == 0L,
                "Non-positive Resonance grants must be no-ops");
        helper.assertTrue(p.addResonance(80L) == 80L && p.addResonance(40L) == 40L
                        && p.resonance() == 120L && p.totalResonanceEarned() == 120L,
                "Resonance credit & lifetime earned counter mismatch");
        helper.assertTrue(!p.trySpendResonance(-1L) && !p.trySpendResonance(121L) && p.trySpendResonance(0L),
                "Overdraft/negative Resonance spend must fail; zero spend is a safe no-op");
        helper.assertTrue(p.trySpendResonance(45L) && p.resonance() == 75L
                        && p.totalResonanceSpent() == 45L && p.totalResonanceEarned() == 120L,
                "Resonance spend counters mismatch");

        p.setResonance(Long.MAX_VALUE - 10L);
        helper.assertTrue(p.addResonance(100L) == 10L && p.resonance() == Long.MAX_VALUE
                        && p.addResonance(100L) == 0L && p.totalResonanceEarned() == 130L,
                "Resonance balance must saturate without overflow (admin set leaves lifetime earned intact)");
        helper.assertTrue(p.setResonance(-900L) && p.resonance() == 0L && !p.setResonance(-1L),
                "setResonance must clamp negatives to zero and report no-op when unchanged");

        p.setResonance(60L);
        p.unlock(SkyllaRunes.LIFESTEAL_ID);
        p.setActive(SkyllaRunes.LIFESTEAL_ID, true, -1);
        helper.assertTrue(p.saveLoadoutPreset(2, "Raid Tank") && p.loadoutPresets().containsKey(2),
                "Saving a non-empty active set into slot 2 must succeed");
        CompoundTag saved = p.saveNBT();
        helper.assertTrue(saved.getInt("SchemaVersion") == 3, "Saved NBT must stamp schema 3");
        PlayerRuneProfile reloaded = new PlayerRuneProfile();
        reloaded.loadNBT(saved);
        helper.assertTrue(reloaded.resonance() == 60L
                        && reloaded.totalResonanceEarned() == p.totalResonanceEarned()
                        && reloaded.totalResonanceSpent() == p.totalResonanceSpent()
                        && reloaded.loadoutPreset(2).orElseThrow().name().equals("Raid Tank"),
                "Schema-3 NBT roundtrip lost Resonance counters or presets");
        PlayerRuneProfile clone = new PlayerRuneProfile();
        clone.copyFrom(reloaded);
        helper.assertTrue(clone.resonance() == 60L && clone.loadoutPresets().equals(reloaded.loadoutPresets())
                        && clone.revision() >= reloaded.revision(),
                "Death clone copyFrom must preserve Resonance & loadout presets");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v31_apex_tiers_are_strictly_stronger_than_vii(final GameTestHelper helper) {
        // Every family must expose I-X, and each new tier must beat the one below it on the axis that
        // actually matters for its mechanic: power up, cooldown down (or a gated threshold up).
        for (RuneFamily family : RuneCatalog.families()) {
            helper.assertTrue(family.levels().size() == 10,
                    family.id() + " must ship ten levels (I-X)");
            RuneLevelSpec vii = family.spec(7);
            RuneLevelSpec x = family.spec(10);
            helper.assertTrue(family.defaultStorePrice(10) > family.defaultStorePrice(7),
                    family.id() + " X must cost more than VII");
            // Power may saturate at a mechanic's own ceiling (Shura is already 100% at VII), but it must
            // never regress, and a saturated family must be strictly better on some other axis.
            boolean improved = false;
            if (vii.power() > 0.0D) {
                helper.assertTrue(x.power() >= vii.power(),
                        family.id() + " X must never lose power vs VII (" + vii.power() + " -> " + x.power() + ")");
                improved |= x.power() > vii.power();
            }
            if (vii.secondary() > 0.0D) {
                boolean better = RuneTierCurve.secondaryFallsWithTier(family.mechanic())
                        ? x.secondary() < vii.secondary()
                        : x.secondary() > vii.secondary();
                helper.assertTrue(better, family.id() + " X secondary must improve in its own direction");
                improved = true;
            }
            if (vii.durationTicks() > 0) {
                improved |= x.durationTicks() > vii.durationTicks();
            }
            if (vii.amplifier() >= 0) {
                improved |= x.amplifier() > vii.amplifier();
            }
            if (vii.cooldownTicks() > 0L) {
                improved |= x.cooldownTicks() < vii.cooldownTicks();
            }
            helper.assertTrue(improved, family.id() + " X must be strictly better than VII on some axis");
            if (vii.cooldownTicks() > 0L) {
                helper.assertTrue(x.cooldownTicks() < vii.cooldownTicks(),
                        family.id() + " X must cycle faster than VII");
                helper.assertTrue(x.cooldownTicks() >= RuneTierCurve.cooldownFloor(family.mechanic()),
                        family.id() + " X cooldown must respect its mechanic floor");
            }
            helper.assertTrue(x.durationTicks() >= vii.durationTicks(),
                    family.id() + " X duration must never shrink below VII");
            // Monotonic across VIII, IX, X: no tier may be a downgrade of its predecessor.
            for (int lvl = 8; lvl <= 10; lvl++) {
                RuneLevelSpec below = family.spec(lvl - 1);
                RuneLevelSpec here = family.spec(lvl);
                if (below.power() > 0.0D) {
                    helper.assertTrue(here.power() >= below.power(),
                            family.id() + " level " + lvl + " must not lose power vs " + (lvl - 1));
                }
                if (below.cooldownTicks() > 0L) {
                    helper.assertTrue(here.cooldownTicks() <= below.cooldownTicks(),
                            family.id() + " level " + lvl + " must not slow down vs " + (lvl - 1));
                }
            }
        }
        // Sanity on a known family: Lifesteal X must heal far more than Lifesteal VII.
        RuneFamily lifesteal = RuneCatalog.family(SkyllaRunes.LIFESTEAL_ID).orElseThrow();
        helper.assertTrue(lifesteal.spec(10).power() >= lifesteal.spec(7).power() * 1.5D,
                "Lifesteal X must be at least 50% stronger than VII");
        // The "much better" promise, measured on the two flagship mechanics.
        RuneFamily aegisStrength = RuneCatalog.family(SkyllaRunes.AEGIS_ID).orElseThrow();
        helper.assertTrue(aegisStrength.spec(10).power() > aegisStrength.spec(7).power()
                        && aegisStrength.spec(10).cooldownTicks() < aegisStrength.spec(7).cooldownTicks(),
                "Aegis X must absorb more and cool down faster than VII");
        // Renewal is the descending-stat family: the lockout must shrink as the tier climbs.
        RuneFamily renewal = RuneCatalog.family(Skylla.id("renewal")).orElseThrow();
        helper.assertTrue(renewal.spec(10).secondary() < renewal.spec(7).secondary()
                        && renewal.spec(10).power() > renewal.spec(7).power(),
                "Renewal X must heal more and lock out for less time than VII");
        // AEGIS absorb saturates at its own engine ceiling rather than running away.
        RuneFamily aegis = RuneCatalog.family(SkyllaRunes.AEGIS_ID).orElseThrow();
        helper.assertTrue(aegis.spec(10).power() <= RuneTierCurve.ABSORB_CEILING,
                "Aegis X must stay inside the absorb ceiling");
        // Price ordering stays strict across the whole lineage so store sorting never inverts.
        for (RuneFamily family : RuneCatalog.families()) {
            long prev = -1L;
            for (int lvl = 1; lvl <= 10; lvl++) {
                long price = family.defaultStorePrice(lvl);
                helper.assertTrue(price > prev, family.id() + " price must strictly rise at level " + lvl);
                prev = price;
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_ascension_quote_math_and_all_status_branches(final GameTestHelper helper) {
        var rules = com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT;
        helper.assertTrue(rules.resonanceCost(6, 1500L) == 55L && rules.resonanceCost(7, 1500L) == 135L,
                "Default Resonance costs for base=1500 must be 55 (VI) / 135 (VII)");
        helper.assertTrue(rules.resonanceCost(8, 1500L) == 465L && rules.resonanceCost(9, 1500L) == 1515L
                        && rules.resonanceCost(10, 1500L) == 5015L,
                "v0.3.1 apex Resonance costs must be 465 (VIII) / 1515 (IX) / 5015 (X)");
        helper.assertTrue(rules.coinCost(6, 100L) == 1500L, "Coin floor 1500 must apply to cheap prerequisites");
        helper.assertTrue(rules.coinCost(6, 10_000L) == 3500L, "35% of 10000 = 3500");
        helper.assertTrue(rules.coinCost(6, 4_300L) == 1525L, "35% of 4300 = 1505 -> rounded up to 1525");
        helper.assertTrue(rules.coinCost(8, 10_000L) == 60_000L && rules.coinCost(9, 10_000L) == 250_000L
                        && rules.coinCost(10, 10_000L) == 1_000_000L,
                "Apex coin floors must be 60k (VIII) / 250k (IX) / 1M (X)");
        helper.assertTrue(rules.coinCost(10, 4_000_000L) == 6_000_000L,
                "X Eternal must scale to 150% of the prerequisite reference price");
        helper.assertTrue(rules.coinCost(6, Long.MAX_VALUE) >= 1500L && rules.coinCost(6, -50L) == 1500L,
                "Coin cost must be overflow-safe and clamp negative prices");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.roundTo25(0L) == 0L
                        && com.hardysaint.skylla.rune.ascension.AscensionMath.roundTo25(25L) == 25L
                        && com.hardysaint.skylla.rune.ascension.AscensionMath.roundTo25(26L) == 50L
                        && com.hardysaint.skylla.rune.ascension.AscensionMath.roundTo25(Long.MAX_VALUE) == Long.MAX_VALUE,
                "roundTo25 must round up without overflowing Long.MAX_VALUE");
        helper.assertTrue(rules.chestResonance(3200L) == 96L && rules.chestResonance(7500L) == 225L
                        && rules.chestResonance(10L) == 1L && rules.chestResonance(0L) == 0L,
                "Chest Resonance 3% (min 1 on positive price) mismatch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(4) == 0L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(5) == 10L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(6) == 25L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(7) == 60L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(8) == 150L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(9) == 375L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(10) == 900L,
                "Keystone Resonance rebates must be V=10, VI=25, VII=60, VIII=150, IX=375, X=900");
        long[] expectedSalvage = {0L, 4L, 6L, 10L, 16L, 30L, 50L, 90L, 240L, 650L, 1_750L};
        for (int lvl = 1; lvl <= 10; lvl++) {
            helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionRules.tomeSalvageResonance(lvl, 35)
                            == expectedSalvage[lvl], "Tome salvage Resonance mismatch at level " + lvl);
        }
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionRules.tomeSalvageResonance(5, 0) == 0L
                        && com.hardysaint.skylla.rune.ascension.AscensionRules.tomeSalvageResonance(1, 1) == 1L,
                "Zero salvage% yields 0 Resonance; tiny positive salvage% floors to 1");

        var clamped = com.hardysaint.skylla.rune.ascension.AscensionRules.clamped(
                true, -5, 9_999_999, 99_999_999, -7, 0, 0, 999, -10L, 400);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            clamped.encode(buf);
            var wire = com.hardysaint.skylla.rune.ascension.AscensionRules.decode(buf);
            helper.assertTrue(wire.equals(clamped) && wire.relicResonanceBase() == 0
                            && wire.transcendentResonanceBase() == 1_000_000
                            && wire.ascendantResonanceBase() == 5_000_000
                            && wire.sovereignResonanceBase() == 0
                            && wire.eternalResonanceBase() == 0
                            && wire.familyPriceDivisor() == 1
                            && wire.coinPercentOfPrereq() == 500 && wire.minCoins() == 0L
                            && wire.chestResonancePercent() == 100,
                    "AscensionRules clamping / wire roundtrip mismatch: " + wire);
        } finally {
            buf.release();
        }

        var M = com.hardysaint.skylla.rune.ascension.AscensionMath.class;
        var S = com.hardysaint.skylla.rune.ascension.AscensionMath.Status.class;
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                false, true, true, 6, false, false, true, 10_000L, 500L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.UNKNOWN_RUNE, "UNKNOWN_RUNE branch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, false, true, 6, false, false, true, 10_000L, 500L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.DISABLED, "DISABLED branch");
        for (int bad : new int[]{0, 1, 4, 5, 11}) {
            helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                    true, true, true, bad, false, false, true, 10_000L, 500L, 1500L, 55L).status()
                    == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INVALID_TIER,
                    "INVALID_TIER branch for target level " + bad);
        }
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, false, 6, false, false, true, 10_000L, 500L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.RUNE_DISABLED, "RUNE_DISABLED branch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 6, true, true, true, 10_000L, 500L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.ALREADY_OWNED, "ALREADY_OWNED branch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 6, false, true, true, 10_000L, 500L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.HIGHER_TIER_OWNED, "HIGHER_TIER_OWNED branch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 6, false, false, false, 10_000L, 500L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.MISSING_PREREQUISITE, "MISSING_PREREQ branch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 6, false, false, true, 1000L, 10L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INSUFFICIENT_BOTH, "INSUFFICIENT_BOTH branch");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 6, false, false, true, 1000L, 55L, 1500L, 55L).status()
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INSUFFICIENT_COINS, "INSUFFICIENT_COINS branch");
        var shortRes = com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 7, false, false, true, 2000L, 100L, 1500L, 135L);
        helper.assertTrue(shortRes.status() == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INSUFFICIENT_RESONANCE
                        && shortRes.missingResonance() == 35L && shortRes.missingCoins() == 0L && !shortRes.canAscend(),
                "INSUFFICIENT_RESONANCE missing amount mismatch");
        var ready = com.hardysaint.skylla.rune.ascension.AscensionMath.evaluate(
                true, true, true, 6, false, false, true, -5L, -9L, -100L, -50L);
        helper.assertTrue(ready.canAscend() && ready.coinCost() == 0L && ready.resonanceCost() == 0L,
                "Negative balances/costs clamp to zero safely");
        helper.assertTrue(M != null && S != null, "Ascension math types loaded");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_ascension_service_atomic_commit_and_keystone_rebate(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile profile = profileOf(helper, player);
        ResourceLocation v5 = SkyllaRunes.id("shura", 5);
        ResourceLocation v6 = SkyllaRunes.id("shura", 6);
        ResourceLocation v7 = SkyllaRunes.id("shura", 7);
        RuneDefinition def6 = RuneRegistry.get(v6).orElseThrow();
        RuneDefinition def7 = RuneRegistry.get(v7).orElseThrow();

        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, Skylla.id("missing"))
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.UNKNOWN_RUNE, "Unknown target");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, v6)
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.MISSING_PREREQUISITE,
                "Cannot ascend VI without owning V");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, SkyllaRunes.id("shura", 4))
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INVALID_TIER, "IV is not ascendable");

        ProfileService.unlockRune(player, v5, DiscoverySource.COMMAND);
        helper.assertTrue(profile.resonance() == 10L && profile.isDiscovered(v6),
                "First-own Shura V must grant +10 Resonance and reveal VI");
        var blocked = com.hardysaint.skylla.rune.ascension.AscensionService.quoteForServer(profile, def6);
        helper.assertTrue(blocked.status() == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INSUFFICIENT_BOTH,
                "Unfunded ascension must report INSUFFICIENT_BOTH");
        long coinsBefore = profile.runicCoins();
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, v6)
                        == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INSUFFICIENT_BOTH
                        && profile.runicCoins() == coinsBefore && profile.resonance() == 10L && !profile.isOwned(v6),
                "Failed ascension must never debit either currency");

        var q6 = com.hardysaint.skylla.rune.ascension.AscensionService.quoteForServer(profile, def6);
        profile.setCoins(q6.coinCost());
        profile.setResonance(q6.resonanceCost());
        long spentResBefore = profile.totalResonanceSpent();
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.quoteForServer(profile, def6).canAscend(),
                "Exact funding must make V->VI quote READY");
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, v6)
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.ASCENDED, "V->VI ascension must commit");
        helper.assertTrue(profile.runicCoins() == 0L && profile.totalResonanceSpent() == spentResBefore + q6.resonanceCost()
                        && profile.resonance() == 25L,
                "V->VI must spend exact Resonance then credit +25 Relic rebate, got " + profile.resonance());
        helper.assertTrue(profile.isOwned(v5) && profile.isOwned(v6) && profile.isDiscovered(v7),
                "Ascension must keep V, grant VI, and reveal VII");
        long coinsAfter6 = profile.runicCoins();
        long resAfter6 = profile.resonance();
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, v6)
                        == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.ALREADY_OWNED
                        && profile.runicCoins() == coinsAfter6 && profile.resonance() == resAfter6,
                "Re-ascending owned VI must be rejected without side effects");

        var q7 = com.hardysaint.skylla.rune.ascension.AscensionService.quoteForServer(profile, def7);
        profile.setCoins(q7.coinCost());
        profile.setResonance(q7.resonanceCost());
        helper.assertTrue(com.hardysaint.skylla.rune.ascension.AscensionService.ascend(player, v7)
                == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.ASCENDED, "VI->VII ascension must commit");
        helper.assertTrue(profile.isOwned(v6) && profile.isOwned(v7) && profile.runicCoins() == 0L
                        && profile.resonance() == 60L,
                "VI->VII must keep VI, spend exact cost, and credit +60 Transcendent rebate");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_keystone_rebates_chest_resonance_and_tome_salvage(final GameTestHelper helper) {
        ServerPlayer tomePlayer = mockPlayerAt(helper);
        PlayerRuneProfile tp = profileOf(helper, tomePlayer);
        ResourceLocation aegis5 = SkyllaRunes.id("aegis", 5);
        helper.assertTrue(TomeService.decipher(tomePlayer, SealedRuneItem.forRune(aegis5, 1)) == DecipherResult.UNLOCKED
                        && tp.resonance() == 10L,
                "First-own Mythical V tome must grant exactly +10 keystone Resonance");
        long coinsBeforeDup = tp.runicCoins();
        long salvageCoins = SkyllaConfig.tomeSalvageCoins(RuneMetadataService.storePrice(
                RuneRegistry.get(aegis5).orElseThrow()));
        long salvageRes = SkyllaConfig.tomeSalvageResonance(5);
        helper.assertTrue(TomeService.decipher(tomePlayer, SealedRuneItem.forRune(aegis5, 1)) == DecipherResult.SALVAGED
                        && tp.runicCoins() == coinsBeforeDup + salvageCoins
                        && tp.resonance() == 10L + salvageRes,
                "Duplicate V tome must pay coins + salvage Resonance (30) without repeating keystone rebate");
        long resBeforeLower = tp.resonance();
        helper.assertTrue(TomeService.decipher(tomePlayer, SealedRuneItem.forRune(SkyllaRunes.AEGIS_ID, 1))
                        == DecipherResult.SALVAGED
                        && tp.resonance() == resBeforeLower + SkyllaConfig.tomeSalvageResonance(1)
                        && !tp.isOwned(SkyllaRunes.AEGIS_ID),
                "Lower-tier tome below owned V salvages without downgrading or adding keystone rebate");

        // Transcendent Vault rolls V..VII runes (256/286) against 10/10/10 cashback bands: retry funded fresh
        // opens until a rune unlocks, verifying every non-unlock cashback band pays 0 Resonance along the way.
        ServerPlayer chestPlayer = mockPlayerAt(helper);
        PlayerRuneProfile cp = profileOf(helper, chestPlayer);
        ResourceLocation vaultId = Skylla.id("transcendent");
        ChestOpenResult opened = null;
        for (int attempt = 0; attempt < 64; attempt++) {
            ChestService.clearPlayer(chestPlayer.getUUID());
            cp.setCoins(20_000L);
            long resBeforeRoll = cp.resonance();
            opened = ChestService.openChest(chestPlayer, vaultId);
            helper.assertTrue(opened.status() == ChestOpenResult.Status.OPENED && opened.outcome() != null,
                    "Funded Transcendent Vault open must resolve: " + opened);
            if (opened.outcome().runeUnlocked()) {
                break;
            }
            helper.assertTrue(!opened.outcome().duplicateRefund()
                            && cp.resonance() == resBeforeRoll
                            && cp.runicCoins() == 12_500L + opened.outcome().cashbackCoins(),
                    "Empty Transcendent Vault cashback must refund its band and grant 0 Resonance: " + opened);
            opened = null;
        }
        helper.assertTrue(opened != null && opened.outcome().runeUnlocked() && opened.outcome().runeId() != null,
                "Transcendent Vault must unlock a rune within 64 funded rolls");
        int lvl = RuneCatalog.levelOf(opened.outcome().runeId());
        long expectedRes = com.hardysaint.skylla.rune.ascension.AscensionRules.keystoneUnlockBonus(lvl)
                + SkyllaConfig.chestResonance(7500L);
        helper.assertTrue(lvl >= 5 && cp.resonance() == expectedRes && cp.runicCoins() == 12_500L,
                "Transcendent Vault rune unlock must charge 7500 and grant keystone(" + lvl + ") + 225 Res = "
                        + expectedRes + ", got " + cp.resonance());

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var pkt = com.hardysaint.skylla.network.packet.S2CChestOpenedPacket.fromOutcome(
                    Skylla.id("transcendent"), opened.outcome(), expectedRes);
            pkt.encode(buf);
            var dec = com.hardysaint.skylla.network.packet.S2CChestOpenedPacket.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0 && dec.resonanceGranted() == expectedRes
                            && dec.runeId().equals(opened.outcome().runeId()) && dec.runeUnlocked(),
                    "S2CChestOpenedPacket v8 roundtrip lost resonanceGranted");
            buf.clear();
            var compat = new com.hardysaint.skylla.network.packet.S2CChestOpenedPacket(
                    Skylla.id("worn"), false, null, 50L, 50, false);
            compat.encode(buf);
            helper.assertTrue(com.hardysaint.skylla.network.packet.S2CChestOpenedPacket.decode(buf).resonanceGranted() == 0L,
                    "6-arg chest packet compat constructor must default resonanceGranted to 0");
        } finally {
            buf.release();
        }
        ChestService.clearPlayer(chestPlayer.getUUID());
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_loadout_preset_math_slots_and_zero_cap(final GameTestHelper helper) {
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(1)
                        && com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(3)
                        && !com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(0)
                        && !com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(4),
                "Valid preset slots are 1..3");
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutPreset.sanitizeName("A".repeat(40)).length() == 24
                        && com.hardysaint.skylla.rune.LoadoutPreset.sanitizeName("  Bossing Set  ").equals("Bossing Set")
                        && com.hardysaint.skylla.rune.LoadoutPreset.sanitizeName("   ").isEmpty()
                        && com.hardysaint.skylla.rune.LoadoutPreset.sanitizeName(null).isEmpty(),
                "Preset name sanitization must trim, cap at 24 chars, keep case, and allow blank");

        ResourceLocation life2 = SkyllaRunes.id("lifesteal", 2);
        ResourceLocation life4 = SkyllaRunes.id("lifesteal", 4);
        ResourceLocation aegis3 = SkyllaRunes.id("aegis", 3);
        ResourceLocation shura5 = SkyllaRunes.id("shura", 5);
        ResourceLocation unowned = SkyllaRunes.id("tempest", 3);
        java.util.Set<ResourceLocation> owned = java.util.Set.of(life2, life4, aegis3, shura5);
        var sanitized = com.hardysaint.skylla.rune.LoadoutPreset.sanitizeRunes(
                java.util.List.of(life2, life2, aegis3, life4));
        helper.assertTrue(sanitized.size() == 3 && sanitized.contains(life2) && sanitized.contains(life4),
                "Preset rune sanitize must deduplicate while keeping distinct tiers for conflict resolution");
        var resolved = com.hardysaint.skylla.rune.LoadoutMath.resolvePreset(
                java.util.List.of(life2, life4, aegis3, shura5, unowned), owned, id -> true, -1);
        helper.assertTrue(resolved.size() == 3 && resolved.contains(life4) && !resolved.contains(life2)
                        && !resolved.contains(unowned),
                "Preset resolution must drop unowned runes and keep highest owned tier per family");
        var capped = com.hardysaint.skylla.rune.LoadoutMath.resolvePreset(
                java.util.List.of(life4, aegis3, shura5), owned, id -> true, 2);
        helper.assertTrue(capped.size() == 2 && capped.contains(shura5) && capped.contains(life4),
                "Cap=2 must retain the two highest-level runes (V & IV)");
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutMath.resolvePreset(
                java.util.List.of(life4), owned, id -> false, -1).isEmpty(), "Disabled runes are unusable");

        var preset = new com.hardysaint.skylla.rune.LoadoutPreset(1, "Bossing Set",
                java.util.List.of(life4, aegis3));
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutMath.evaluateApply(
                true, 1, preset, owned, id -> true) == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.APPLIED,
                "APPLIED branch");
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutMath.evaluateApply(
                true, 2, preset, owned, id -> true) == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.INVALID_SLOT,
                "Mismatched slot is INVALID_SLOT");
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutMath.evaluateApply(
                false, 1, preset, owned, id -> true) == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.ACTIVATION_NOT_REQUIRED,
                "ACTIVATION_NOT_REQUIRED branch");
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutMath.evaluateApply(
                true, 1, new com.hardysaint.skylla.rune.LoadoutPreset(1, "", java.util.List.of()), owned, id -> true)
                == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.EMPTY_PRESET, "EMPTY_PRESET branch");
        helper.assertTrue(com.hardysaint.skylla.rune.LoadoutMath.evaluateApply(
                true, 1, preset, java.util.Set.of(), id -> true)
                == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.NO_USABLE_RUNES, "NO_USABLE_RUNES branch");

        ServerPlayer player = mockPlayerAt(helper);
        PlayerRuneProfile p = profileOf(helper, player);
        for (ResourceLocation id : owned) {
            p.unlock(id);
        }
        p.setActive(life4, true, -1);
        p.setActive(aegis3, true, -1);
        helper.assertTrue(ProfileService.saveLoadoutPreset(player, 1, "Bossing Set")
                        && p.loadoutPreset(1).orElseThrow().name().equals("Bossing Set"),
                "Server preset save must keep mixed-case name");
        p.setActive(aegis3, false, -1);
        p.setActive(shura5, true, -1);
        helper.assertTrue(ProfileService.applyLoadoutPreset(player, 1)
                        == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.APPLIED
                        && p.activeRunes().equals(java.util.Set.of(life4, aegis3)),
                "Applying Set 1 must restore exact attunement");
        java.util.Set<ResourceLocation> beforeZeroCap = p.activeRunes();
        helper.assertTrue(p.applyLoadoutPreset(1, true, 0, id -> true)
                        == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.NO_USABLE_RUNES
                        && p.activeRunes().equals(beforeZeroCap),
                "Zero active-rune cap must return NO_USABLE_RUNES without wiping current attunement");
        helper.assertTrue(ProfileService.applyLoadoutPreset(player, 3)
                        == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.INVALID_SLOT
                        && ProfileService.applyLoadoutPreset(player, 2)
                        == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.INVALID_SLOT
                        && ProfileService.clearLoadoutPreset(player, 1) && p.loadoutPreset(1).isEmpty()
                        && !ProfileService.clearLoadoutPreset(player, 1),
                "Slot validation & idempotent clear mismatch");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_protocol8_profile_and_c2s_packets_roundtrip(final GameTestHelper helper) {
        var good = new com.hardysaint.skylla.rune.LoadoutPreset(
                2, "PvP", java.util.List.of(SkyllaRunes.AEGIS_ID, SkyllaRunes.LIFESTEAL_ID));
        var emptySlot1 = new com.hardysaint.skylla.rune.LoadoutPreset(1, "", java.util.List.of());
        var pkt = new com.hardysaint.skylla.network.packet.S2CSyncProfilePacket(
                9L, 500L, 900L, 400L,
                java.util.Set.of(SkyllaRunes.AEGIS_ID), java.util.Set.of(SkyllaRunes.AEGIS_ID),
                java.util.Set.of(SkyllaRunes.AEGIS_ID), java.util.Map.of(), 75L,
                java.util.List.of(emptySlot1, good));
        helper.assertTrue(pkt.loadoutPresets().size() == 1 && pkt.loadoutPresets().get(0).slot() == 2,
                "Canonical profile packet must drop empty presets before counting");

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            pkt.encode(buf);
            var decoded = com.hardysaint.skylla.network.packet.S2CSyncProfilePacket.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0 && decoded.resonance() == 75L
                            && decoded.loadoutPresets().equals(java.util.List.of(good)),
                    "Profile sync v8 wire roundtrip mismatch");
            buf.clear();
            // Raw LoadoutPreset.decode must preserve an invalid slot so canonical packet sanitization filters it.
            var badSlot = new com.hardysaint.skylla.rune.LoadoutPreset(0, "Bad", java.util.List.of(SkyllaRunes.AEGIS_ID));
            badSlot.encode(buf);
            var rawBad = com.hardysaint.skylla.rune.LoadoutPreset.decode(buf);
            helper.assertTrue(rawBad.slot() == 0 && !com.hardysaint.skylla.rune.LoadoutPreset.isValidSlot(rawBad.slot()),
                    "LoadoutPreset.decode must not silently coerce slot 0 into slot 1");
            var filtered = new com.hardysaint.skylla.network.packet.S2CSyncProfilePacket(
                    1L, 0L, 0L, 0L, java.util.Set.of(), java.util.Set.of(), java.util.Set.of(),
                    java.util.Map.of(), 0L, java.util.List.of(rawBad));
            helper.assertTrue(filtered.loadoutPresets().isEmpty(), "Invalid raw slot must be filtered by canonical ctor");

            buf.clear();
            var ascend = new com.hardysaint.skylla.network.packet.C2SAscendRunePacket(SkyllaRunes.id("shura", 6));
            ascend.encode(buf);
            helper.assertTrue(com.hardysaint.skylla.network.packet.C2SAscendRunePacket.decode(buf).equals(ascend),
                    "C2SAscendRunePacket roundtrip failed");
            helper.assertTrue(com.hardysaint.skylla.network.packet.C2SAscendRunePacket.passRateLimit(null, 100)
                            && !com.hardysaint.skylla.network.packet.C2SAscendRunePacket.passRateLimit(100, 103)
                            && com.hardysaint.skylla.network.packet.C2SAscendRunePacket.passRateLimit(100, 99)
                            && com.hardysaint.skylla.network.packet.C2SAscendRunePacket.passRateLimit(100, 104),
                    "Ascend 4-tick rate limit must reject spam and allow clock regressions / elapsed interval");

            buf.clear();
            var save = new com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket(
                    3, com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.Action.SAVE, "Bossing Set");
            save.encode(buf);
            var saveDec = com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.decode(buf);
            helper.assertTrue(saveDec.equals(save) && saveDec.name().equals("Bossing Set"),
                    "C2SLoadoutPresetPacket must preserve custom name case");
            helper.assertTrue(new com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket(
                    1, null, "x").action() == com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.Action.APPLY
                            && com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.Action.byOrdinal(-1)
                            == com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.Action.APPLY
                            && com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.Action.byOrdinal(99)
                            == com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.Action.APPLY,
                    "Invalid/null preset actions must fall back to APPLY safely");
            helper.assertTrue(com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.passRateLimit(null, 50)
                            && !com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.passRateLimit(50, 52)
                            && com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.passRateLimit(50, 53)
                            && com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.passRateLimit(50, 10),
                    "Preset packet 3-tick rate limit mismatch");
        } finally {
            com.hardysaint.skylla.network.packet.C2SAscendRunePacket.clearAll();
            com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket.clearAll();
            buf.release();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_gauge_codec_status_packet_and_proc_pulse_wire(final GameTestHelper helper) {
        long packed = com.hardysaint.skylla.rune.ability.RuneGaugeMath.pack(3, 5, 80L);
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(packed) == 3
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(packed) == 5
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(packed) == 80,
                "3x21-bit gauge pack/unpack mismatch");
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneGaugeMath.pack(0, 5, 80L) == 0L
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.pack(-2, 5, 80L) == 0L,
                "Non-positive gauge value must pack to 0");
        long maxed = com.hardysaint.skylla.rune.ability.RuneGaugeMath.pack(
                Integer.MAX_VALUE, Integer.MAX_VALUE, Long.MAX_VALUE);
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(maxed)
                        == com.hardysaint.skylla.rune.ability.RuneGaugeMath.MAX_FIELD
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(maxed)
                        == com.hardysaint.skylla.rune.ability.RuneGaugeMath.MAX_FIELD
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.windowTicks(maxed)
                        == com.hardysaint.skylla.rune.ability.RuneGaugeMath.MAX_FIELD
                        && maxed > 0L,
                "21-bit fields must clamp and never set the sign bit");
        long tempo = com.hardysaint.skylla.rune.ability.RuneGaugeMath.tempo(7, 5, 65L);
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(tempo) == 7
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.remainingWindow(tempo, 20L) == 45
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.remainingWindow(tempo, -5L) == 65
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.remainingWindow(tempo, 65L) == 0,
                "Tempo gauge must keep max >= stacks and count down window safely");
        long bank = com.hardysaint.skylla.rune.ability.RuneGaugeMath.rewind(9.0F, 30L);
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneGaugeMath.value(bank) == 45
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.maxValue(bank)
                        == com.hardysaint.skylla.rune.ability.RuneGaugeMath.HEARTS_X10_TAG
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatHearts(45).equals("4.5\u2665")
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatHearts(60).equals("6\u2665")
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatHearts(-3).equals("0\u2665")
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.heartsToTenths(Float.NaN) == 0
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.rewind(0.0F, 30L) == 0L,
                "Rewind hearts x10 encoding / formatting mismatch");
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatStacks(3, 5, false).equals("\u00d73/5")
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatStacks(9, 5, true).equals("5/5")
                        && com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatStacks(2, 0, false).equals("\u00d72"),
                "Tempo stack label formatting mismatch");

        ResourceLocation tempoFam = Skylla.id("tempo");
        ResourceLocation rewindFam = Skylla.id("rewind");
        ResourceLocation aegisFam = Skylla.id("aegis");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var status = new com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket(
                    1_000L,
                    java.util.Map.of(aegisFam, 200L),
                    java.util.Map.of(aegisFam, 240L),
                    java.util.Map.of(tempoFam, packed, rewindFam, bank));
            status.encode(buf);
            var wire = com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0 && wire.gauges().get(tempoFam) == packed
                            && wire.gauges().get(rewindFam) == bank
                            && wire.cooldowns().get(aegisFam) == 200L && wire.totalCooldowns().get(aegisFam) == 240L,
                    "Status v8 packet must preserve >MAX_TICKS packed gauges & cooldown totals");
            var sanitized = new com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket(
                    1_000L, java.util.Map.of(aegisFam, 9_999_999L, tempoFam, 0L),
                    java.util.Map.of(aegisFam, 240L),
                    java.util.Map.of(tempoFam, -packed, rewindFam, 0L));
            helper.assertTrue(sanitized.cooldowns().get(aegisFam) == 1_440_000L && !sanitized.cooldowns().containsKey(tempoFam)
                            && sanitized.gauges().isEmpty(),
                    "Tick maps clamp to MAX_TICKS & drop zero; zero-value gauges must be dropped");
            helper.assertTrue(new com.hardysaint.skylla.network.packet.S2CSyncRuneStatusPacket(
                    10L, java.util.Map.of(), java.util.Map.of()).gauges().isEmpty(), "3-arg status compat has no gauges");

            buf.clear();
            var procPkt = new com.hardysaint.skylla.network.packet.S2CRuneProcPacket(tempoFam, 99, 1_050L);
            helper.assertTrue(procPkt.raritySortOrder() == 7, "Proc packet clamps rarity order to 7");
            procPkt.encode(buf);
            var procDec = com.hardysaint.skylla.network.packet.S2CRuneProcPacket.decode(buf);
            helper.assertTrue(procDec.equals(procPkt) && procDec.serverGameTime() == 1_050L, "Proc packet roundtrip failed");
        } finally {
            buf.release();
        }
        helper.assertTrue(com.hardysaint.skylla.network.RuneProcService.shouldEmit(Long.MIN_VALUE, 10L, 10L)
                        && !com.hardysaint.skylla.network.RuneProcService.shouldEmit(100L, 109L, 10L)
                        && com.hardysaint.skylla.network.RuneProcService.shouldEmit(100L, 110L, 10L)
                        && com.hardysaint.skylla.network.RuneProcService.shouldEmit(100L, 5L, 10L),
                "RuneProcService.shouldEmit window / rollback rules mismatch");
        com.hardysaint.skylla.network.RuneProcService.clearAll();

        try {
            ClientRuneStatusCache.clear();
            ClientRuneStatusCache.accept(1_000L, java.util.Map.of(aegisFam, 200L), java.util.Map.of(aegisFam, 240L),
                    java.util.Map.of(tempoFam, packed, rewindFam, bank));
            helper.assertTrue(ClientRuneStatusCache.gaugeValue(tempoFam, 1_020L) == 3
                            && ClientRuneStatusCache.gaugeWindowRemaining(tempoFam, 1_020L) == 60L
                            && Math.abs(ClientRuneStatusCache.gaugeWindowPartial(tempoFam, 1_020.5D) - 59.5D) < 1.0E-6D
                            && ClientRuneStatusCache.gaugePacked(tempoFam, 1_080L) == 0L
                            && ClientRuneStatusCache.gaugeWindowRemaining(tempoFam, 900L) == 80L,
                    "Client gauge cache countdown / expiry / rollback mismatch");
            ClientRuneStatusCache.acceptProc(tempoFam, 7, 1_050L);
            ClientRuneStatusCache.acceptProc(tempoFam, 3, 1_040L);
            helper.assertTrue(ClientRuneStatusCache.recentProcTick(tempoFam) == 1_050L
                            && ClientRuneStatusCache.recentProcRarityOrder(tempoFam) == 7
                            && ClientRuneStatusCache.recentProcTick(rewindFam) == -1L
                            && ClientRuneStatusCache.recentProcRarityOrder(null) == -1,
                    "Client proc pulse cache must keep newest/highest pulse and report -1 when absent");
        } finally {
            ClientRuneStatusCache.clear();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_tempo_tracker_and_rewind_bank_math(final GameTestHelper helper) {
        var s1 = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(null, 4, 60L, 1_000L);
        helper.assertTrue(s1.activeStacksBefore() == 0 && s1.stacksAfter() == 1 && s1.next().maxStacks() == 4
                        && s1.next().expiresAtTick() == 1_060L,
                "First Tempo hit must gain 0 bonus stacks and build to 1/4");
        var s2 = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(s1.next(), 4, 60L, 1_010L);
        var s3 = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(s2.next(), 4, 60L, 1_020L);
        var s4 = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(s3.next(), 4, 60L, 1_030L);
        var s5 = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(s4.next(), 4, 60L, 1_040L);
        helper.assertTrue(s2.activeStacksBefore() == 1 && s4.stacksAfter() == 4
                        && s5.activeStacksBefore() == 4 && s5.stacksAfter() == 4 && s5.next().expiresAtTick() == 1_100L,
                "Tempo must cap at maxStacks and refresh its window on each hit");
        var expired = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(s4.next(), 4, 60L, 1_090L);
        helper.assertTrue(expired.activeStacksBefore() == 0 && expired.stacksAfter() == 1,
                "Tempo stacks reset after the rhythm window expires");
        var overflow = com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(null, 3, 100L, Long.MAX_VALUE - 10L);
        helper.assertTrue(overflow.next().expiresAtTick() == Long.MAX_VALUE
                        && com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(null, 0, 60L, 10L).stacksAfter() == 0
                        && com.hardysaint.skylla.rune.ability.RuneTempoTracker.step(null, 3, 0L, 10L).stacksAfter() == 0,
                "Tempo step must be overflow-safe and reject non-positive caps/windows");
        helper.assertTrue(Math.abs(RuneMath.tempoBonusPercent(3, 4, 1.0D) - 3.0D) < 1.0E-9D
                        && Math.abs(RuneMath.tempoBonusPercent(9, 4, 2.5D) - 10.0D) < 1.0E-9D
                        && RuneMath.tempoBonusPercent(0, 4, 2.5D) == 0.0D
                        && RuneMath.tempoBonusPercent(2, 4, Double.NaN) == 0.0D,
                "RuneMath.tempoBonusPercent bounds mismatch");

        ResourceLocation rewindFam = Skylla.id("rewind");
        var b1 = new com.hardysaint.skylla.rune.ability.RuneRewindTracker.PendingRefund(rewindFam, 4.0F, 500L);
        helper.assertTrue(Math.abs(com.hardysaint.skylla.rune.ability.RuneRewindTracker.mergeBank(
                b1, 3.0F, 20.0F, 0.5D, 100L) - 7.0F) < EPS, "Bank merge accumulates");
        helper.assertTrue(Math.abs(com.hardysaint.skylla.rune.ability.RuneRewindTracker.mergeBank(
                b1, 99.0F, 20.0F, 0.5D, 100L) - 10.0F) < EPS, "Bank merge caps at 50% max HP");
        helper.assertTrue(Math.abs(com.hardysaint.skylla.rune.ability.RuneRewindTracker.mergeBank(
                b1, 3.0F, 20.0F, 0.5D, 500L) - 3.0F) < EPS, "Matured bank does not carry over");
        helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneRewindTracker.mergeBank(
                b1, Float.NaN, 20.0F, 0.5D, 100L) == 0.0F, "NaN bank amount rejected");
        helper.assertTrue(Math.abs(RuneMath.rewindRefund(8.0F, 20.0F, 45.0D, 0.5D) - 3.6F) < EPS
                        && Math.abs(RuneMath.rewindRefund(50.0F, 20.0F, 65.0D, 0.5D) - 10.0F) < EPS
                        && RuneMath.rewindRefund(-4.0F, 20.0F, 45.0D, 0.5D) == 0.0F,
                "RuneMath.rewindRefund percentage & cap mismatch");

        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        RuneFamily fam = RuneCatalog.family(rewindFam).orElseThrow();
        try {
            player.setHealth(10.0F);
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneRewindTracker.schedule(player, fam, 4.0F, 10L),
                    "Rewind schedule must accept positive refund on living player");
            var step = com.hardysaint.skylla.rune.ability.RuneTempoTracker.onMeleeHit(
                    player, Skylla.id("tempo"), 3, 40L);
            helper.assertTrue(step.stacksAfter() == 1
                            && com.hardysaint.skylla.rune.ability.RuneTempoTracker.activeState(player).stacks() == 1,
                    "Server Tempo tracker must expose active state for gauge sync");
            RunePassiveTicker.refreshPlayer(player);
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneRewindTracker.pollDue(player) == 0.0F
                            && Math.abs(player.getHealth() - 10.0F) < EPS
                            && com.hardysaint.skylla.rune.ability.RuneRewindTracker.pending(player) != null
                            && com.hardysaint.skylla.rune.ability.RuneRewindTracker.pending(player).amount() > 0.0F,
                    "Rewind must retain bank without healing before maturation tick");
        } finally {
            com.hardysaint.skylla.rune.ability.RuneRewindTracker.clearPlayer(player.getUUID());
            com.hardysaint.skylla.rune.ability.RuneTempoTracker.clearPlayer(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_new_offensive_math_and_ember_tide_combat(final GameTestHelper helper) {
        helper.assertTrue(Math.abs(RuneMath.leviathanDamage(20.0F, 1.5D, 4.0D) - 0.3F) < EPS
                        && Math.abs(RuneMath.leviathanDamage(500.0F, 1.5D, 4.0D) - 4.0F) < EPS
                        && RuneMath.leviathanDamage(Float.NaN, 1.5D, 4.0D) == 0.0F
                        && RuneMath.leviathanDamage(100.0F, -2.0D, 4.0D) == 0.0F,
                "Leviathan %max-HP damage must scale on titans and respect flat HP cap");
        helper.assertTrue(Math.abs(RuneMath.cinderwakeBonus(false, 3.0D, 2.0D) - 3.0F) < EPS
                        && Math.abs(RuneMath.cinderwakeBonus(true, 3.0D, 2.0D) - 5.0F) < EPS
                        && RuneMath.cinderwakeBonus(true, Double.NaN, 2.0D) == 2.0F,
                "Cinderwake kindled bonus math mismatch");
        helper.assertTrue(RuneMath.wouldBeAtOrBelowHealthPercent(18.0F, 4.0F, 20.0F, 16.0F, 35.0D)
                        && !RuneMath.wouldBeAtOrBelowHealthPercent(20.0F, 4.0F, 20.0F, 10.0F, 35.0D)
                        && RuneMath.wouldBeAtOrBelowHealthPercent(10.0F, 0.0F, 20.0F, 12.0F, 35.0D)
                        && !RuneMath.wouldBeAtOrBelowHealthPercent(0.0F, 10.0F, 20.0F, 1.0F, 35.0D),
                "Phoenix health+absorption threshold math mismatch");

        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        DamageSource melee = player.damageSources().playerAttack(player);
        Cow cow = helper.spawn(EntityType.COW, 1, 1, 2);
        Cow bystander = null;
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0D);
        cow.setHealth(200.0F);
        try {
            ResourceLocation cinder1 = SkyllaRunes.id("cinderwake", 1);
            ProfileService.unlockRune(player, cinder1, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, cinder1, true);
            cow.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
            helper.assertTrue(cow.getRemainingFireTicks() >= 60 && Math.abs(cow.getHealth() - 198.5F) < EPS,
                    "Cinderwake I must ignite (>=60t) and deal 1.5 bonus magic, hp=" + cow.getHealth());
            cow.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
            helper.assertTrue(Math.abs(cow.getHealth() - 196.0F) < EPS,
                    "Cinderwake I vs burning target must add +1.0 kindled bonus (2.5 total), hp=" + cow.getHealth());
            helper.assertTrue(ProfileService.setRuneActive(player, cinder1, false)
                    == com.hardysaint.skylla.data.ActivationResult.DEACTIVATED, "Cinderwake I must deactivate");
            cow.clearFire();
            helper.assertTrue(cow.getRemainingFireTicks() == 0, "clearFire must leave primary cow non-burning");
            RuneCooldowns.clearPlayer(player.getUUID());

            ResourceLocation wild1 = SkyllaRunes.id("wildfire", 1);
            ProfileService.unlockRune(player, wild1, DiscoverySource.COMMAND);
            helper.assertTrue(ProfileService.setRuneActive(player, wild1, true)
                    == com.hardysaint.skylla.data.ActivationResult.ACTIVATED, "Wildfire I must activate");
            var wildLoadout = com.hardysaint.skylla.rune.RuneLoadout.forProfile(
                    profileOf(helper, player), true).forPhase(
                    com.hardysaint.skylla.rune.RuneLoadout.Phase.OFFENSIVE_HIT);
            helper.assertTrue(wildLoadout.equals(java.util.List.of(wild1)),
                    "Offensive loadout before Wildfire test must be [wildfire] only, got " + wildLoadout);
            bystander = helper.spawn(EntityType.COW, 2, 1, 2);
            bystander.setHealth(10.0F);
            cow.setHealth(200.0F);
            cow.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
            // Freshly spawned, never-ticked entities start remainingFireTicks at -1 in 1.20.1 (not burning = <= 0).
            helper.assertTrue(bystander.getRemainingFireTicks() <= 0 && Math.abs(bystander.getHealth() - 10.0F) < EPS,
                    "Non-burning primary must not splash bystander (bystanderFire=" + bystander.getRemainingFireTicks()
                            + ", bystanderHp=" + bystander.getHealth() + ", cowFire=" + cow.getRemainingFireTicks() + ")");
            helper.assertTrue(RuneCooldowns.isReady(player, Skylla.id("wildfire")),
                    "Wildfire must not start cooldown against a non-burning primary target (cowFire="
                            + cow.getRemainingFireTicks() + ", cd=" + RuneCooldowns.remaining(player, Skylla.id("wildfire"))
                            + ", active=" + wildLoadout + ")");
            cow.setSecondsOnFire(5);
            cow.invulnerableTime = 0;
            bystander.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 4.0F));
            helper.assertTrue(bystander.getRemainingFireTicks() >= 60 && Math.abs(bystander.getHealth() - 8.0F) < EPS
                            && Math.abs(cow.getHealth() - 199.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("wildfire")) == 120L,
                    "Wildfire I must ignite bystander (2.0 magic), scorch primary (+1.0), and start 120t CD");
            bystander.discard();
            bystander = null;
            cow.clearFire();
            ProfileService.setRuneActive(player, wild1, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            ResourceLocation lev1 = SkyllaRunes.id("leviathan", 1);
            ProfileService.unlockRune(player, lev1, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, lev1, true);
            cow.setHealth(200.0F);
            cow.invulnerableTime = 0;
            LivingDamageEvent levHit = new LivingDamageEvent(cow, melee, 5.0F);
            CombatEventHandler.onLivingDamage(levHit);
            helper.assertTrue(Math.abs(levHit.getAmount() - 5.0F) < EPS && Math.abs(cow.getHealth() - 197.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("leviathan")) == 100L,
                    "Leviathan I must deal 3.0 capped magic without changing base hit");
            cow.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(cow, melee, 5.0F));
            helper.assertTrue(Math.abs(cow.getHealth() - 197.0F) < EPS, "Leviathan must respect its cooldown");
            ProfileService.setRuneActive(player, lev1, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            ResourceLocation tempo3 = SkyllaRunes.id("tempo", 3);
            ProfileService.unlockRune(player, tempo3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, tempo3, true);
            float[] expectedMult = {10.0F, 10.1F, 10.2F, 10.3F, 10.4F, 10.4F};
            for (int i = 0; i < expectedMult.length; i++) {
                LivingDamageEvent hit = new LivingDamageEvent(cow, melee, 10.0F);
                CombatEventHandler.onLivingDamage(hit);
                helper.assertTrue(Math.abs(hit.getAmount() - expectedMult[i]) < EPS,
                        "Tempo III hit " + i + " expected " + expectedMult[i] + ", got " + hit.getAmount());
            }
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneTempoTracker.activeStacks(player) == 4,
                    "Tempo III must cap at 4 active stacks");
            ProfileService.setRuneActive(player, tempo3, false);
        } finally {
            cow.discard();
            if (bystander != null) {
                bystander.discard();
            }
            RuneCooldowns.clearPlayer(player.getUUID());
            com.hardysaint.skylla.rune.ability.RuneTempoTracker.clearPlayer(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_void_and_chronos_defensive_combat(final GameTestHelper helper) {
        ServerPlayer player = mockPlayerAt(helper);
        profileOf(helper, player);
        // Use a real non-player LivingEntity as attacker: unconnected headless ServerPlayers ignore addEffect.
        Cow mob = helper.spawn(EntityType.COW, 2, 1, 2);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0D);
        mob.setHealth(20.0F);
        DamageSource mobMelee = mob.damageSources().mobAttack(mob);
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        DamageSource mobArrow = player.damageSources().arrow(arrow, mob);
        Cow primary = null;
        Cow near = null;
        try {
            ResourceLocation null1 = SkyllaRunes.id("nullveil", 1);
            ProfileService.unlockRune(player, null1, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, null1, true);
            LivingDamageEvent direct = new LivingDamageEvent(player, mobMelee, 10.0F);
            CombatEventHandler.onLivingDamage(direct);
            helper.assertTrue(Math.abs(direct.getAmount() - 10.0F) < EPS
                            && RuneCooldowns.isReady(player, Skylla.id("nullveil")),
                    "Nullveil must ignore direct melee");
            LivingDamageEvent shot = new LivingDamageEvent(player, mobArrow, 10.0F);
            CombatEventHandler.onLivingDamage(shot);
            helper.assertTrue(Math.abs(shot.getAmount() - 8.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("nullveil")) == 200L,
                    "Nullveil I must reduce arrow damage to 8.0 and start 200t CD");
            LivingDamageEvent shotDuringCd = new LivingDamageEvent(player, mobArrow, 10.0F);
            CombatEventHandler.onLivingDamage(shotDuringCd);
            helper.assertTrue(Math.abs(shotDuringCd.getAmount() - 10.0F) < EPS, "Nullveil must respect cooldown");
            ProfileService.setRuneActive(player, null1, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            ResourceLocation time3 = SkyllaRunes.id("timewarp", 3);
            ProfileService.unlockRune(player, time3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, time3, true);
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobMelee, 3.0F));
            MobEffectInstance slow = mob.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            MobEffectInstance weak = mob.getEffect(MobEffects.WEAKNESS);
            helper.assertTrue(slow != null && slow.getAmplifier() == 2 && slow.getDuration() == 80
                            && weak != null && weak.getAmplifier() == 0 && weak.getDuration() == 80
                            && RuneCooldowns.remaining(player, Skylla.id("timewarp")) == 160L,
                    "Timewarp III must apply Slowness III + Weakness I (80t) and start 160t CD");
            mob.removeAllEffects();
            ProfileService.setRuneActive(player, time3, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            ResourceLocation under3 = SkyllaRunes.id("undertow", 3);
            ProfileService.unlockRune(player, under3, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, under3, true);
            mob.setHealth(20.0F);
            mob.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobArrow, 3.0F));
            helper.assertTrue(Math.abs(mob.getHealth() - 20.0F) < EPS
                            && RuneCooldowns.isReady(player, Skylla.id("undertow")),
                    "Undertow must ignore projectiles");
            mob.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(player, mobMelee, 3.0F));
            helper.assertTrue(Math.abs(mob.getHealth() - 19.0F) < EPS
                            && RuneCooldowns.remaining(player, Skylla.id("undertow")) == 160L,
                    "Undertow III must deal 1.0 thorns to direct melee attacker and start 160t CD, hp=" + mob.getHealth());
            mob.removeAllEffects();
            ProfileService.setRuneActive(player, under3, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            mob.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 0));
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
            mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 200, 1));
            var picked = com.hardysaint.skylla.rune.ability.RuneEffects.selectHarmfulEffects(mob, 1);
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneEffects.hasHarmfulEffect(mob)
                            && picked.equals(java.util.List.of(MobEffects.MOVEMENT_SLOWDOWN)),
                    "Springtide selection must pick strongest harmful effect first (Slowness III)");
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneEffects.purgeHarmfulEffects(mob, 1) == 1
                            && !mob.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && mob.hasEffect(MobEffects.POISON)
                            && mob.hasEffect(MobEffects.DAMAGE_BOOST),
                    "Purging 1 harmful effect must keep Poison & beneficial Strength");
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneEffects.purgeHarmfulEffects(mob, 5) == 1
                            && !com.hardysaint.skylla.rune.ability.RuneEffects.hasHarmfulEffect(mob)
                            && mob.hasEffect(MobEffects.DAMAGE_BOOST),
                    "Second purge clears remaining Poison only");
            mob.removeAllEffects();
            helper.assertTrue(com.hardysaint.skylla.rune.ability.RuneEffects.romanEffectLevel(0).equals("I")
                            && com.hardysaint.skylla.rune.ability.RuneEffects.romanEffectLevel(2).equals("III"),
                    "Effect amplifier->roman conversion mismatch");
            MobEffectInstance infinite = new MobEffectInstance(MobEffects.POISON, -1, 0);
            helper.assertTrue(!com.hardysaint.skylla.rune.ability.RuneEffects.shouldApplyOrRefresh(infinite, 0, 500)
                            && com.hardysaint.skylla.rune.ability.RuneEffects.shouldApplyOrRefresh(infinite, 1, 10)
                            && !com.hardysaint.skylla.rune.ability.RuneEffects.shouldApplyOrRefresh(
                                    new MobEffectInstance(MobEffects.POISON, 200, 1), 0, 500)
                            && com.hardysaint.skylla.rune.ability.RuneEffects.shouldApplyOrRefresh(
                                    new MobEffectInstance(MobEffects.POISON, 50, 0), 0, 100)
                            && !com.hardysaint.skylla.rune.ability.RuneEffects.shouldApplyOrRefresh(null, -1, 100),
                    "shouldApplyOrRefresh must never shorten/refresh infinite or downgrade stronger effects");

            primary = helper.spawn(EntityType.COW, 1, 1, 2);
            near = helper.spawn(EntityType.COW, 2, 1, 3);
            primary.setHealth(10.0F);
            near.setHealth(10.0F);
            DamageSource selfMelee = player.damageSources().playerAttack(player);
            ResourceLocation sing1 = SkyllaRunes.id("singularity", 1);
            ProfileService.unlockRune(player, sing1, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, sing1, true);
            primary.invulnerableTime = 0;
            near.invulnerableTime = 0;
            CombatEventHandler.onLivingDamage(new LivingDamageEvent(primary, selfMelee, 2.0F));
            helper.assertTrue(Math.abs(near.getHealth() - 8.0F) < EPS && near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                            && RuneCooldowns.remaining(player, Skylla.id("singularity")) == 140L,
                    "Singularity I must deal 2.0 magic + slow to nearby foe and start 140t CD, nearHp=" + near.getHealth());
            ProfileService.setRuneActive(player, sing1, false);
            RuneCooldowns.clearPlayer(player.getUUID());

            ResourceLocation ecl1 = SkyllaRunes.id("eclipse", 1);
            ProfileService.unlockRune(player, ecl1, DiscoverySource.COMMAND);
            ProfileService.setRuneActive(player, ecl1, true);
            near.setHealth(10.0F);
            near.invulnerableTime = 0;
            primary.setHealth(0.5F);
            primary.invulnerableTime = 0;
            primary.hurt(selfMelee, 5.0F);
            helper.assertTrue(!primary.isAlive() && Math.abs(near.getHealth() - 7.5F) < EPS
                            && near.hasEffect(MobEffects.DARKNESS)
                            && RuneCooldowns.remaining(player, Skylla.id("eclipse")) == 80L,
                    "Eclipse I kill detonation must deal 2.5 magic + Darkness and start 80t CD, nearHp=" + near.getHealth());
            ProfileService.setRuneActive(player, ecl1, false);
        } finally {
            mob.discard();
            arrow.discard();
            if (primary != null) {
                primary.discard();
            }
            if (near != null) {
                near.discard();
            }
            RuneCooldowns.clearPlayer(player.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_live_status_stacks_bank_and_proc_flash_math(final GameTestHelper helper) {
        ResourceLocation tempo3 = SkyllaRunes.id("tempo", 3);
        ResourceLocation rewind3 = SkyllaRunes.id("rewind", 3);
        ResourceLocation tempoFam = Skylla.id("tempo");
        ResourceLocation rewindFam = Skylla.id("rewind");
        ResourceLocation aegisFam = Skylla.id("aegis");
        long now = 5_000L;
        long tempoPack = com.hardysaint.skylla.rune.ability.RuneGaugeMath.tempo(3, 4, 60L);
        long bankPack = com.hardysaint.skylla.rune.ability.RuneGaugeMath.rewind(4.4F, 30L);
        AbilityTuning tuning = AbilityTuning.fromServerConfig();
        try {
            ClientRuneStatusCache.clear();
            ClientRuneStatusCache.accept(now, java.util.Map.of(rewindFam, 200L), java.util.Map.of(rewindFam, 200L),
                    java.util.Map.of(tempoFam, tempoPack, rewindFam, bankPack));
            var entries = RuneLiveStatus.collect(
                    java.util.List.of(tempo3, rewind3), tuning, true, now + 10L,
                    eff -> null, 20.0F, 20.0F, false, 0b111);
            helper.assertTrue(entries.size() == 2, "Tempo & Rewind must each yield one live chip, got " + entries);
            var st = entries.stream().filter(e -> e.kind() == RuneLiveStatus.Kind.STACKS).findFirst().orElseThrow();
            var bk = entries.stream().filter(e -> e.kind() == RuneLiveStatus.Kind.BANK).findFirst().orElseThrow();
            helper.assertTrue(st.runeId().equals(tempo3) && st.value() == 3 && st.maxValue() == 4
                            && st.remainingTicks() == 50L && st.priorityGroup() == 0,
                    "Tempo STACKS chip must show 3/4 stacks & 50t window");
            helper.assertTrue(bk.runeId().equals(rewind3) && bk.value() == 22 && bk.remainingTicks() == 20L,
                    "Maturing Rewind BANK chip (2.2 hearts, 20t) must take precedence over its cooldown chip");
            helper.assertTrue(RuneLiveStatus.collect(java.util.List.of(tempo3), tuning,
                    true, now + 10L, eff -> null, 20.0F, 20.0F, false, 0b110).isEmpty(),
                    "Tempo III (SURGE kind) must obey the SURGE visibility bit");
            helper.assertTrue(RuneLiveStatus.collect(java.util.List.of(rewind3), tuning,
                    true, now + 10L, eff -> null, 20.0F, 20.0F, false, 0b101).isEmpty(),
                    "With COOLDOWN bit off, both BANK & COOLDOWN chips are suppressed");
            var cdOnly = RuneLiveStatus.collect(java.util.List.of(rewind3), tuning,
                    true, now + 10L, eff -> null, 20.0F, 20.0F, false, 0b010);
            helper.assertTrue(cdOnly.size() == 1 && cdOnly.get(0).kind() == RuneLiveStatus.Kind.BANK,
                    "COOLDOWN bit alone shows the maturing BANK chip");

            // Once the bank expires, Rewind falls back to its ticking cooldown chip.
            ClientRuneStatusCache.accept(now, java.util.Map.of(rewindFam, 200L, aegisFam, 240L),
                    java.util.Map.of(rewindFam, 200L, aegisFam, 240L), java.util.Map.of(tempoFam, tempoPack));
            var afterBank = RuneLiveStatus.collect(java.util.List.of(rewind3), tuning,
                    true, now + 10L, eff -> null, 20.0F, 20.0F, false, 0b111);
            helper.assertTrue(afterBank.size() == 1 && afterBank.get(0).kind() == RuneLiveStatus.Kind.COOLDOWN
                            && afterBank.get(0).remainingTicks() == 190L,
                    "Expired bank must fall back to Rewind cooldown chip");
            ClientRuneStatusCache.clear();
            var idleInspect = RuneLiveStatus.inspect(tempo3, tuning, true, now, eff -> null, 20.0F, 20.0F);
            helper.assertTrue(idleInspect != null && idleInspect.kind() == RuneLiveStatus.Kind.STACKS
                            && idleInspect.value() == 0 && idleInspect.maxValue() == 4,
                    "Idle synced Inspector shows Tempo max stack capacity (0/4)");
            ClientRuneStatusCache.accept(now, java.util.Map.of(), java.util.Map.of(),
                    java.util.Map.of(tempoFam, tempoPack));
            var liveInspect = RuneLiveStatus.inspect(tempo3, tuning, true, now + 10L, eff -> null, 20.0F, 20.0F);
            helper.assertTrue(liveInspect != null && liveInspect.kind() == RuneLiveStatus.Kind.STACKS
                            && liveInspect.value() == 3 && liveInspect.maxValue() == 4,
                    "Live Inspector must surface 3/4 Tempo stacks");
        } finally {
            ClientRuneStatusCache.clear();
        }

        long win = com.hardysaint.skylla.network.packet.S2CRuneProcPacket.PULSE_WINDOW_TICKS;
        helper.assertTrue(HudStatusMath.procFlashStrength(-1L, 100.0D, win) == 0.0D
                        && HudStatusMath.procFlashStrength(100L, Double.NaN, win) == 0.0D
                        && HudStatusMath.procFlashStrength(100L, 100.0D + win, win) == 0.0D
                        && HudStatusMath.procFlashStrength(100L, 50.0D, win) == 0.0D
                        && Math.abs(HudStatusMath.procFlashStrength(100L, 99.0D, win) - 1.0D) < 1.0E-9D
                        && Math.abs(HudStatusMath.procFlashStrength(100L, 108.0D, win) - 1.0D) < 1.0E-9D,
                "Proc flash must hold 1.0 through the first quarter window and reject stale/future/NaN ages");
        double mid = HudStatusMath.procFlashStrength(100L, 100.0D + win * 0.625D, win);
        helper.assertTrue(Math.abs(mid - 0.25D) < 1.0E-9D, "Mid-fade quadratic strength should be 0.25, got " + mid);
        helper.assertTrue(Math.abs(HudLayoutMath.procScaleBump(1.0D, false) - 1.08F) < 1.0E-6F
                        && Math.abs(HudLayoutMath.procScaleBump(9.0D, false) - 1.08F) < 1.0E-6F
                        && HudLayoutMath.procScaleBump(1.0D, true) == 1.0F
                        && HudLayoutMath.procScaleBump(Double.NaN, false) == 1.0F
                        && HudLayoutMath.procScaleBump(-1.0D, false) == 1.0F,
                "procScaleBump must clamp to [1.0, 1.08] and disable under reduced motion");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_hud_16_chip_cap_summary_and_wallet_layout(final GameTestHelper helper) {
        helper.assertTrue(HudLayoutMath.MAX_MAX_CHIPS == 16, "v0.3.0 HUD chip cap must extend to 16");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(20, 1) == 0 && HudLayoutMath.hiddenStatusCount(20, 1) == 20,
                "maxChips=1 with multiple statuses collapses into a single summary chip");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(20, 6) == 5 && HudLayoutMath.hiddenStatusCount(20, 6) == 15,
                "maxChips=6 shows 5 chips + (+15) overflow");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(20, 99) == 15 && HudLayoutMath.hiddenStatusCount(20, 99) == 5,
                "maxChips above 16 clamps to 16 (15 chips + +5)");
        helper.assertTrue(HudLayoutMath.visibleStatusSlots(12, 16) == 12 && HudLayoutMath.hiddenStatusCount(12, 16) == 0,
                "Up to 16 statuses render without an overflow chip");

        helper.assertTrue(!HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.OFF, true, true, 1000L, 1000L, 6000L),
                "Wallet OFF stays hidden even when details are held");
        helper.assertTrue(!HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ALWAYS, false, false, 1000L, Long.MIN_VALUE, 6000L),
                "Wallet never renders before any balance is known");
        helper.assertTrue(HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ALWAYS, false, true, 1000L, Long.MIN_VALUE, 6000L)
                        && HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ON_CHANGE, true, true, 90_000L, Long.MIN_VALUE, 6000L)
                        && HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ON_CHANGE, false, true, 7000L, 1000L, 6000L)
                        && !HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ON_CHANGE, false, true, 7001L, 1000L, 6000L)
                        && HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ON_CHANGE, false, true, 500L, 1000L, 6000L)
                        && !HudLayoutMath.walletVisible(HudLayoutMath.WalletMode.ON_CHANGE, false, true, 500L, Long.MIN_VALUE, 6000L),
                "Wallet ON_CHANGE / ALWAYS / hold-details / rollback policy mismatch");

        int[][] screens = {{854, 480}, {427, 240}, {320, 240}, {120, 90}, {80, 60}};
        double[] scales = {0.75D, 1.0D, 1.5D};
        for (int[] sc : screens) {
            for (HudLayoutMath.Anchor anchor : HudLayoutMath.Anchor.values()) {
                for (HudLayoutMath.Orientation or : HudLayoutMath.Orientation.values()) {
                    for (boolean compact : new boolean[]{false, true}) {
                        if (compact && or == HudLayoutMath.Orientation.HORIZONTAL) {
                            continue;
                        }
                        for (double scale : scales) {
                            var pl = HudLayoutMath.compute(sc[0], sc[1], anchor, 0, 0, scale, 6, compact, false, or);
                            int[] wr = HudLayoutMath.walletRect(pl, 6, anchor, sc[0], sc[1], 96);
                            helper.assertTrue(wr != null && wr.length == 4 && wr[2] > 0 && wr[3] > 0
                                            && wr[0] >= 0 && wr[1] >= 0
                                            && wr[0] + wr[2] <= sc[0] && wr[1] + wr[3] <= sc[1],
                                    "Wallet pill escaped " + sc[0] + "x" + sc[1] + " at " + anchor + "/" + or
                                            + " compact=" + compact + " scale=" + scale + ": " + java.util.Arrays.toString(wr));
                        }
                    }
                }
            }
        }
        helper.assertTrue(HudLayoutMath.walletRect(null, 1, HudLayoutMath.Anchor.BOTTOM_RIGHT, 200, 100, 80) == null
                        && HudLayoutMath.walletRect(
                                HudLayoutMath.compute(30, 20, HudLayoutMath.Anchor.BOTTOM_RIGHT, 0, 0, 1.0D, 1, true),
                                1, HudLayoutMath.Anchor.BOTTOM_RIGHT, 30, 20, 80) == null,
                "Wallet layout rejects null placement & sub-minimum screens");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_organic_constellation_web_and_tier_lens(final GameTestHelper helper) {
        SkillTreeGraph g = SkillTreeGraph.buildDefault();
        helper.assertTrue(g.nodes().size() == 373 && g.runeNodes().size() == 360 && g.repairedEdges() == 0,
                "Organic constellation must hold 360 runes + 12 sigils + Nexus with no cycle repairs");
        long ascEdges = g.edges().stream().filter(e -> e.style() == SkillTreeEdge.Style.ASCENSION).count();
        long convEdges = g.edges().stream().filter(e -> e.style() == SkillTreeEdge.Style.CONVERGENCE).count();
        helper.assertTrue(ascEdges >= 36L && convEdges >= 12L,
                "Expected >=36 ascension web edges & >=12 convergence webs, got " + ascEdges + "/" + convEdges);
        double maxR = 0.0D;
        int midRadius = com.hardysaint.skylla.rune.tree.OrganicTreeLayout.nodeRadiusForLevel(4, 7);
        for (SkillTreeNode n : g.runeNodes()) {
            maxR = Math.max(maxR, Math.hypot(n.x(), n.y()));
            helper.assertTrue(Double.isFinite(n.x()) && Double.isFinite(n.y())
                            && Math.abs(n.x()) <= SkillTreeGraph.MAX_COORD && Math.abs(n.y()) <= SkillTreeGraph.MAX_COORD
                            && g.ancestorsOf(n.id()).contains(SkillTreeGraph.NEXUS_ID),
                    n.id() + " must stay in-bounds with finite coordinates & trace to Nexus");
            if (RuneCatalog.levelOf(n.runeId()) >= 6) {
                helper.assertTrue(n.radius() > midRadius, "Ascended VI/VII nodes must exceed mid-lineage radius");
            }
        }
        helper.assertTrue(maxR > 1_500.0D && maxR <= SkillTreeGraph.MAX_WORLD_RADIUS,
                "Giant organic canopy radius must exceed 1500 within MAX_WORLD_RADIUS, got " + maxR);
        for (SkillTreeEdge e : g.edges()) {
            if (e.style() == SkillTreeEdge.Style.ASCENSION || e.style() == SkillTreeEdge.Style.CONVERGENCE) {
                helper.assertTrue(Math.hypot(e.x1() - e.x0(), e.y1() - e.y0()) > 0.5D,
                        "Web edge " + e.fromId() + " -> " + e.toId() + " collapsed to zero length");
            }
        }

        var f = com.hardysaint.skylla.rune.tree.TreeViewFilter.ALL;
        java.util.Set<com.hardysaint.skylla.rune.tree.TreeViewFilter> seen = new java.util.LinkedHashSet<>();
        for (int i = 0; i < 6; i++) {
            seen.add(f);
            for (int lvl = 1; lvl <= 10; lvl++) {
                helper.assertTrue(f.matchesLevel(lvl) == (lvl >= f.minLevel()),
                        f + " matchesLevel(" + lvl + ") mismatch");
            }
            f = f.next();
        }
        helper.assertTrue(seen.size() == 6 && f == com.hardysaint.skylla.rune.tree.TreeViewFilter.ALL
                        && com.hardysaint.skylla.rune.tree.TreeViewFilter.byOrdinal(-1)
                        == com.hardysaint.skylla.rune.tree.TreeViewFilter.ALL
                        && com.hardysaint.skylla.rune.tree.TreeViewFilter.byOrdinal(99)
                        == com.hardysaint.skylla.rune.tree.TreeViewFilter.ALL,
                "Tier lens must cycle ALL->V+->VI+->VII->VIII+->IX+->ALL with safe byOrdinal fallback");

        for (int k = 0; k < 6; k++) {
            for (double j1 : new double[]{-1.0D, 0.0D, 1.0D}) {
                double r0 = com.hardysaint.skylla.rune.tree.OrganicTreeLayout.tierRadius(k, 180.0D, 260.0D, j1);
                for (double j2 : new double[]{-1.0D, 0.0D, 1.0D}) {
                    double r1 = com.hardysaint.skylla.rune.tree.OrganicTreeLayout.tierRadius(k + 1, 180.0D, 260.0D, j2);
                    helper.assertTrue(Double.isFinite(r1) && r1 > r0,
                            "tierRadius must strictly increase for any jitter: " + r0 + " -> " + r1);
                }
            }
        }
        for (int i = 0; i < 64; i++) {
            double n = com.hardysaint.skylla.rune.tree.OrganicTreeLayout.signedNoise("fam_" + (i % 9), i);
            helper.assertTrue(n >= -1.0D && n <= 1.0D && Double.isFinite(n), "signedNoise out of [-1, 1]: " + n);
            helper.assertTrue(com.hardysaint.skylla.rune.tree.OrganicTreeLayout.nodeRadiusForLevel(i + 1, 7) > 0,
                    "Node radius must stay positive");
        }
        double c0 = com.hardysaint.skylla.rune.tree.OrganicTreeLayout.categoryAngle(0, 12);
        double c11 = com.hardysaint.skylla.rune.tree.OrganicTreeLayout.categoryAngle(11, 12);
        helper.assertTrue(Double.isFinite(c0) && Double.isFinite(c11)
                        && Math.abs(c11 - c0) < com.hardysaint.skylla.rune.tree.OrganicTreeLayout.TAU,
                "12 category angles must span less than one full turn between first & last");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_datapack_discovery_advancements_and_entities_resolve(final GameTestHelper helper) {
        var rules = DiscoveryService.rules();
        helper.assertTrue(rules.size() == 86, "Expected 86 discovery rules, got " + rules.size());
        var server = helper.getLevel().getServer();
        java.util.Set<ResourceLocation> killLevelOne = new java.util.HashSet<>();
        java.util.Set<ResourceLocation> advLevelOne = new java.util.HashSet<>();
        int vanillaAdvChecked = 0;
        int bossKeystones = 0;
        for (DiscoveryRule r : rules) {
            RuneDefinition def = RuneRegistry.get(r.runeId()).orElse(null);
            helper.assertTrue(def != null && r.chanceFraction() > 0.0D, "Invalid discovery rule target " + r);
            for (ResourceLocation ent : r.entityIds()) {
                helper.assertTrue(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(ent),
                        r.id() + " references unknown entity type " + ent);
            }
            if (r.entityTag() != null) {
                var tagKey = net.minecraft.tags.TagKey.create(
                        net.minecraft.core.registries.Registries.ENTITY_TYPE, r.entityTag());
                var tag = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getTag(tagKey);
                helper.assertTrue(tag.isPresent() && tag.get().size() > 0,
                        r.id() + " references missing/empty entity tag " + r.entityTag());
            }
            if (r.source() == DiscoverySource.ADVANCEMENT) {
                helper.assertTrue(r.advancementId() != null, r.id() + " missing advancementId");
                if ("minecraft".equals(r.advancementId().getNamespace())) {
                    vanillaAdvChecked++;
                    helper.assertTrue(server.getAdvancements().getAdvancement(r.advancementId()) != null,
                            r.id() + " references nonexistent 1.20.1 advancement " + r.advancementId());
                }
                if (def.level() == 1) {
                    advLevelOne.add(def.familyId());
                }
            } else if (r.source() == DiscoverySource.ENTITY_KILL) {
                if (def.level() == 1) {
                    killLevelOne.add(def.familyId());
                }
                if (def.level() >= 5) {
                    bossKeystones++;
                }
            }
        }
        helper.assertTrue(vanillaAdvChecked == 36,
                "All 36 built-in family advancements must resolve on 1.20.1 server, got " + vanillaAdvChecked);
        java.util.Set<ResourceLocation> fallbackOnly = java.util.Set.of(Skylla.id("lifesteal"), Skylla.id("shura"));
        for (RuneFamily fam : RuneCatalog.families()) {
            helper.assertTrue(advLevelOne.contains(fam.id()), fam.id() + " must have a level-I advancement rule");
            helper.assertTrue(fallbackOnly.contains(fam.id()) || killLevelOne.contains(fam.id()),
                    fam.id() + " must have a level-I kill rule (or undead/boss fallback for " + fallbackOnly + ")");
        }
        helper.assertTrue(killLevelOne.size() == 34 && !killLevelOne.contains(Skylla.id("lifesteal"))
                        && !killLevelOne.contains(Skylla.id("shura")),
                "Expected 34 explicit level-I family kill hunts + 2 fallback families, got " + killLevelOne.size());
        helper.assertTrue(bossKeystones == 16, "Expected 12 Mythical V + 4 Relic VI boss rules, got " + bossKeystones);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void v30_client_previews_match_synced_rules(final GameTestHelper helper) {
        ClientEconomySnapshot econ = ClientEconomySnapshot.fromPacket(EconomyService.createEconomySyncPacket());
        ResourceLocation v5 = SkyllaRunes.id("shura", 5);
        ResourceLocation v6 = SkyllaRunes.id("shura", 6);
        ResourceLocation v7 = SkyllaRunes.id("shura", 7);
        ResourceLocation v8 = SkyllaRunes.id("shura", 8);
        ResourceLocation v10 = SkyllaRunes.id("shura", 10);
        RuneDefinition d4 = RuneRegistry.get(SkyllaRunes.id("shura", 4)).orElseThrow();
        RuneDefinition d5 = RuneRegistry.get(v5).orElseThrow();
        RuneDefinition d6 = RuneRegistry.get(v6).orElseThrow();
        RuneDefinition d7 = RuneRegistry.get(v7).orElseThrow();

        ClientRuneSnapshot owns5 = new ClientRuneSnapshot(
                1L, 100_000L, 100_000L, 0L,
                java.util.Set.of(v5, v6), java.util.Set.of(v5), java.util.Set.of(v5),
                java.util.Map.of(), 500L, java.util.Map.of());
        var prev6 = com.hardysaint.skylla.client.AscensionPreview.of(d5, owns5, econ);
        helper.assertTrue(prev6 != null && prev6.target().id().equals(v6) && prev6.prerequisite().id().equals(v5)
                        && prev6.quote().canAscend(),
                "Client AscensionPreview V->VI must be READY against synced economy & tuning");
        helper.assertTrue(com.hardysaint.skylla.client.AscensionPreview.of(d4, owns5, econ) == null
                        && com.hardysaint.skylla.client.AscensionPreview.of(null, owns5, econ) == null,
                "AscensionPreview must not apply to I-IV selections");
        // v0.3.1: VII is now ascendable to VIII, and only X (the true apex) has no next step.
        RuneDefinition d10 = RuneRegistry.get(v10).orElseThrow();
        var prev8 = com.hardysaint.skylla.client.AscensionPreview.of(d7, owns5, econ);
        helper.assertTrue(prev8 != null && prev8.target().id().equals(v8),
                "AscensionPreview VII->VIII must render for a VII selection");
        helper.assertTrue(com.hardysaint.skylla.client.AscensionPreview.of(d10, owns5, econ) == null,
                "AscensionPreview must be null at X Eternal (apex)");
        ClientRuneSnapshot broke = new ClientRuneSnapshot(
                1L, 0L, 0L, 0L, java.util.Set.of(v5, v6), java.util.Set.of(v5), java.util.Set.of(),
                java.util.Map.of(), 0L, java.util.Map.of());
        var prevBlocked = com.hardysaint.skylla.client.AscensionPreview.of(d5, broke, econ);
        helper.assertTrue(prevBlocked != null && !prevBlocked.quote().canAscend()
                        && prevBlocked.quote().status()
                        == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.INSUFFICIENT_BOTH,
                "Broke client preview must show INSUFFICIENT_BOTH");
        ClientRuneSnapshot owns6 = new ClientRuneSnapshot(
                2L, 100_000L, 100_000L, 0L,
                java.util.Set.of(v5, v6, v7), java.util.Set.of(v5, v6), java.util.Set.of(v6),
                java.util.Map.of(), 500L, java.util.Map.of());
        var prev7 = com.hardysaint.skylla.client.AscensionPreview.of(d6, owns6, econ);
        helper.assertTrue(prev7 != null && prev7.target().id().equals(v7) && prev7.quote().canAscend(),
                "Client AscensionPreview VI->VII must target Transcendent VII");

        AbilityTuning baseTuning = AbilityTuning.fromServerConfig();
        AbilityTuning capTwo = new AbilityTuning(
                true, baseTuning.specs(), java.util.Set.of(), 80.0D, true, 35, 25L,
                com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT, 2);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        S2CSyncEconomyPacket capPacket;
        try {
            capTwo.encode(buf);
            AbilityTuning capDecoded = AbilityTuning.decode(buf);
            helper.assertTrue(buf.readableBytes() == 0 && capDecoded.equals(capTwo) && capDecoded.maxActiveRunes() == 2,
                    "9-component AbilityTuning wire roundtrip lost maxActiveRunes=2");
            buf.clear();
            AbilityTuning capZero = new AbilityTuning(
                    true, java.util.Map.of(), java.util.Set.of(), 80.0D, true, 35, 25L,
                    com.hardysaint.skylla.rune.ascension.AscensionRules.DEFAULT, 0);
            capZero.encode(buf);
            helper.assertTrue(AbilityTuning.decode(buf).maxActiveRunes() == 0, "maxActiveRunes=0 must survive wire");
            buf.clear();
            AbilityTuning legacy7 = new AbilityTuning(
                    true, java.util.Map.of(), java.util.Set.of(), 80.0D, true, 35, 25L);
            legacy7.encode(buf);
            helper.assertTrue(AbilityTuning.decode(buf).maxActiveRunes() == -1, "7-arg tuning compat defaults cap to -1");

            S2CSyncEconomyPacket base = EconomyService.createEconomySyncPacket();
            capPacket = new S2CSyncEconomyPacket(
                    base.storeEnabled(), base.sellingEnabled(), base.chestsEnabled(), base.allowEnchanted(),
                    base.allowDamaged(), base.scaleByDurability(), base.allowCreative(), base.payoutMultiplier(),
                    base.storeListings(), base.chestTiers(), base.itemValues(), base.blacklistedItems(),
                    base.blacklistedTags(), capTwo);
            buf.clear();
            capPacket.encode(buf);
            capPacket = S2CSyncEconomyPacket.decode(buf);
        } finally {
            buf.release();
        }
        ClientEconomySnapshot cappedEcon = ClientEconomySnapshot.fromPacket(capPacket);
        ResourceLocation life4 = SkyllaRunes.id("lifesteal", 4);
        ResourceLocation aegis3 = SkyllaRunes.id("aegis", 3);
        ResourceLocation unowned = SkyllaRunes.id("tempest", 1);
        var preset = new com.hardysaint.skylla.rune.LoadoutPreset(
                1, "Raid", java.util.List.of(v5, life4, aegis3, unowned));
        ClientRuneSnapshot withPreset = new ClientRuneSnapshot(
                3L, 0L, 0L, 0L,
                java.util.Set.of(v5, life4, aegis3), java.util.Set.of(v5, life4, aegis3),
                java.util.Set.of(aegis3), java.util.Map.of(), 0L, java.util.Map.of(1, preset));
        var diff = com.hardysaint.skylla.client.LoadoutPreview.inspect(1, withPreset, cappedEcon);
        helper.assertTrue(diff.saved() && diff.maxActiveRunes() == 2 && diff.storedCount() == 4 && diff.capped()
                        && diff.resolved().equals(java.util.List.of(life4, v5))
                        && diff.added().equals(java.util.List.of(life4, v5))
                        && diff.removed().equals(java.util.List.of(aegis3))
                        && diff.unavailable().equals(java.util.List.of(unowned)),
                "LoadoutPreview diff must use synced cap=2 & classify added/removed/unavailable: " + diff);
        ClientRuneSnapshot already = new ClientRuneSnapshot(
                4L, 0L, 0L, 0L, withPreset.discoveredRunes(), withPreset.ownedRunes(),
                java.util.Set.of(v5, life4), java.util.Map.of(), 0L, java.util.Map.of(1, preset));
        helper.assertTrue(com.hardysaint.skylla.client.LoadoutPreview.inspect(1, already, cappedEcon).alreadyActive(),
                "LoadoutPreview must detect an already-matching attunement");
        helper.succeed();
    }
}
