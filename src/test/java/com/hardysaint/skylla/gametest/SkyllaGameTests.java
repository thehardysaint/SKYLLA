package com.hardysaint.skylla.gametest;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.chest.ChestOpenResult;
import com.hardysaint.skylla.chest.ChestOutcome;
import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.chest.ChestTier;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.ActivationResult;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.discovery.DiscoverySource;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.economy.PurchaseResult;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleResult;
import com.hardysaint.skylla.economy.SaleSummary;
import com.hardysaint.skylla.network.packet.C2SOpenChestPacket;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRarity;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.SkyllaRunes;
import com.hardysaint.skylla.rune.ability.RuneMath;
import com.hardysaint.skylla.rune.ability.ShuraAbility;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraftforge.common.MinecraftForge;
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
        helper.assertTrue(Math.abs(SkyllaConfig.lifestealHealingPerHit() - 0.5F) < EPS,
                "Default Lifesteal heal should be 0.5 HP, got " + SkyllaConfig.lifestealHealingPerHit());
        helper.assertTrue(Math.abs(SkyllaConfig.shuraActivationChancePercent() - 2.0D) < 1.0E-6D,
                "Default Shura chance should be 2.0%, got " + SkyllaConfig.shuraActivationChancePercent());
        helper.assertTrue(SkyllaConfig.requireActivation(), "requireActivation should default to true");
        helper.assertTrue(!SkyllaConfig.autoActivateOnUnlock(), "autoActivateOnUnlock should default to false");
        helper.assertTrue(SkyllaConfig.maxActiveRunes() == -1, "maxActiveRunes should default to unlimited (-1)");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void mythical_rarity_and_rune_registry(final GameTestHelper helper) {
        helper.assertTrue(RuneRegistry.size() == 2, "SKYLLA currently ships exactly Lifesteal and Shura");
        RuneDefinition lifesteal = RuneRegistry.get(SkyllaRunes.LIFESTEAL_ID).orElseThrow();
        RuneDefinition shura = RuneRegistry.get(SkyllaRunes.SHURA_ID).orElseThrow();

        helper.assertTrue(lifesteal.rarity() == RuneRarity.MYTHICAL, "Lifesteal must be Mythical");
        helper.assertTrue(shura.rarity() == RuneRarity.MYTHICAL, "Shura must be Mythical");
        helper.assertTrue(RuneRarity.MYTHICAL.sortOrder() > RuneRarity.LEGENDARY.sortOrder(),
                "Mythical must sort above Legendary");
        helper.assertTrue(lifesteal.category().id().equals(RuneCategories.VITALITY.id()),
                "Lifesteal must belong to Vitality");
        helper.assertTrue(shura.category().id().equals(RuneCategories.SOUL.id()),
                "Shura must belong to Soul");
        helper.assertTrue(RuneRegistry.byCategory(RuneCategories.VITALITY.id()).size() == 1, "Vitality count mismatch");
        helper.assertTrue(RuneRegistry.byCategory(RuneCategories.SOUL.id()).size() == 1, "Soul count mismatch");
        helper.assertTrue(RuneMetadataService.isEnabled(lifesteal) && RuneMetadataService.isEnabled(shura),
                "Both Mythical runes should be enabled by default");
        helper.assertTrue(RuneMetadataService.storePrice(lifesteal) == 500L, "Lifesteal default store price must be 500");
        helper.assertTrue(RuneMetadataService.storePrice(shura) == 1500L, "Shura default store price must be 1500");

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
        ShuraAbility shura = new ShuraAbility();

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
            helper.assertTrue(decoded.storeListings().size() == 2, "Expected 2 store listings");

            C2SPurchaseRunePacket buy = new C2SPurchaseRunePacket(SkyllaRunes.LIFESTEAL_ID);
            buy.encode(buf);
            helper.assertTrue(C2SPurchaseRunePacket.decode(buf).equals(buy), "Purchase packet round-trip failed");

            C2SSellItemsPacket sell = new C2SSellItemsPacket(C2SSellItemsPacket.Mode.SELL_STACK, 9);
            sell.encode(buf);
            helper.assertTrue(C2SSellItemsPacket.decode(buf).equals(sell), "Sell packet round-trip failed");

            java.util.Map<ResourceLocation, ClientEconomySnapshot.Listing> listings = new java.util.LinkedHashMap<>();
            for (S2CSyncEconomyPacket.StoreListing l : decoded.storeListings()) {
                listings.put(l.runeId(), new ClientEconomySnapshot.Listing(
                        l.price(), l.purchasable(), l.enabled(), l.discoveryHintKey()));
            }
            ClientEconomySnapshot clientView = new ClientEconomySnapshot(
                    true, decoded.storeEnabled(), decoded.sellingEnabled(), decoded.chestsEnabled(),
                    decoded.allowEnchanted(), decoded.allowDamaged(), decoded.scaleByDurability(), decoded.allowCreative(),
                    decoded.payoutMultiplier(), listings, decoded.chestTiers(), decoded.itemValues(),
                    decoded.blacklistedItems(), decoded.blacklistedTags());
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
        helper.assertTrue(tiers.size() == 5, "Expected 5 built-in datapack chest tiers, got " + tiers.size());

        long[] expectedPrices = {100L, 250L, 550L, 1000L, 1800L};
        String[] expectedNames = {"worn", "runic", "arcane", "exalted", "mythical"};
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
        // worn: lifesteal=12, shura=3, cb0=45, cb20=25, cb50=15 -> total 100.
        RandomSource rng = RandomSource.create(0x5B17_1A5EL ^ 0x1234L);
        int lifestealWins = 0;
        int shuraWins = 0;
        int cb0 = 0;
        int cb20 = 0;
        int cb50 = 0;
        int trials = 20_000;
        for (int i = 0; i < trials; i++) {
            ChestOutcome outcome = ChestService.rollOutcome(worn, id -> false, rng).orElseThrow();
            if (outcome.runeUnlocked()) {
                helper.assertTrue(outcome.cashbackCoins() == 0L, "Rune win must not also pay cashback");
                if (SkyllaRunes.LIFESTEAL_ID.equals(outcome.runeId())) {
                    lifestealWins++;
                } else if (SkyllaRunes.SHURA_ID.equals(outcome.runeId())) {
                    shuraWins++;
                } else {
                    helper.assertTrue(false, "Unexpected rune from Worn chest: " + outcome.runeId());
                }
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
        // 1% absolute tolerance around expected counts (12%, 3%, 45%, 25%, 15% of 20,000).
        helper.assertTrue(Math.abs(lifestealWins - 2400) <= 200, "Lifesteal rate off: " + lifestealWins);
        helper.assertTrue(Math.abs(shuraWins - 600) <= 200, "Shura rate off: " + shuraWins);
        helper.assertTrue(Math.abs(cb0 - 9000) <= 200, "0% cashback rate off: " + cb0);
        helper.assertTrue(Math.abs(cb20 - 5000) <= 200, "20% cashback rate off: " + cb20);
        helper.assertTrue(Math.abs(cb50 - 3000) <= 200, "50% cashback rate off: " + cb50);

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
            boolean bothOwnedBefore = profile.isOwned(SkyllaRunes.LIFESTEAL_ID)
                    && profile.isOwned(SkyllaRunes.SHURA_ID);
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
                        "Mythical open with both runes owned must refund exactly 900 coins");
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
        helper.assertTrue(runeUnlocks >= 1 && runeUnlocks <= 2, "Mythical unlocks must be 1 or 2, got " + runeUnlocks);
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
                    && runeDecoded.cashbackPercent() == -1, "Rune reveal packet round-trip failed");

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
            S2CChestOpenedPacket guarded = S2CChestOpenedPacket.decode(buf);
            helper.assertTrue(!guarded.runeUnlocked() && guarded.runeId() == null,
                    "Malformed reveal packet must degrade safely");

            S2CSyncEconomyPacket sync = EconomyService.createEconomySyncPacket();
            sync.encode(buf);
            S2CSyncEconomyPacket syncDecoded = S2CSyncEconomyPacket.decode(buf);
            helper.assertTrue(syncDecoded.chestsEnabled(), "chestsEnabled flag lost on wire");
            helper.assertTrue(syncDecoded.chestTiers().size() == 5, "Expected 5 synced chest tiers");
            S2CSyncEconomyPacket.ChestTierInfo syncedArcane = syncDecoded.chestTiers().stream()
                    .filter(t -> t.id().equals(arcaneId)).findFirst().orElseThrow();
            helper.assertTrue(syncedArcane.price() == 550L && Math.abs(syncedArcane.runeChancePercent() - 50.0D) < 1.0E-6D,
                    "Synced Arcane price/odds mismatch");
            helper.assertTrue(syncedArcane.icon().equals(Skylla.id("textures/gui/chests/arcane.png")),
                    "Synced chest icon path mismatch");
        } finally {
            buf.release();
        }
        helper.succeed();
    }
}
