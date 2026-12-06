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
import com.hardysaint.skylla.discovery.DiscoveryService;
import com.hardysaint.skylla.discovery.DiscoverySource;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.economy.PurchaseResult;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleResult;
import com.hardysaint.skylla.economy.SaleSummary;
import com.hardysaint.skylla.event.CombatEventHandler;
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
import com.hardysaint.skylla.rune.ability.AegisAbility;
import com.hardysaint.skylla.rune.ability.BloodrushAbility;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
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
        helper.assertTrue(RuneRegistry.size() == 6, "v0.1.0 must ship 6 runes across 4 categories");
        RuneDefinition lifesteal = RuneRegistry.get(SkyllaRunes.LIFESTEAL_ID).orElseThrow();
        RuneDefinition shura = RuneRegistry.get(SkyllaRunes.SHURA_ID).orElseThrow();
        RuneDefinition execution = RuneRegistry.get(SkyllaRunes.EXECUTION_ID).orElseThrow();
        RuneDefinition bloodrush = RuneRegistry.get(SkyllaRunes.BLOODRUSH_ID).orElseThrow();
        RuneDefinition aegis = RuneRegistry.get(SkyllaRunes.AEGIS_ID).orElseThrow();
        RuneDefinition stoneguard = RuneRegistry.get(SkyllaRunes.STONEGUARD_ID).orElseThrow();

        helper.assertTrue(lifesteal.rarity() == RuneRarity.MYTHICAL, "Lifesteal must be Mythical");
        helper.assertTrue(shura.rarity() == RuneRarity.MYTHICAL, "Shura must be Mythical");
        helper.assertTrue(execution.rarity() == RuneRarity.RARE, "Execution must be Rare");
        helper.assertTrue(bloodrush.rarity() == RuneRarity.EPIC, "Bloodrush must be Epic");
        helper.assertTrue(aegis.rarity() == RuneRarity.LEGENDARY, "Aegis must be Legendary");
        helper.assertTrue(stoneguard.rarity() == RuneRarity.UNCOMMON, "Stoneguard must be Uncommon");
        helper.assertTrue(RuneRarity.MYTHICAL.sortOrder() > RuneRarity.LEGENDARY.sortOrder(),
                "Mythical must sort above Legendary");
        helper.assertTrue(lifesteal.category().id().equals(RuneCategories.VITALITY.id()),
                "Lifesteal must belong to Vitality");
        helper.assertTrue(shura.category().id().equals(RuneCategories.SOUL.id()),
                "Shura must belong to Soul");
        helper.assertTrue(RuneRegistry.byCategory(RuneCategories.VITALITY.id()).size() == 1, "Vitality count mismatch");
        helper.assertTrue(RuneRegistry.byCategory(RuneCategories.SOUL.id()).size() == 1, "Soul count mismatch");
        helper.assertTrue(RuneRegistry.byCategory(RuneCategories.FURY.id()).size() == 2, "Fury must hold 2 runes");
        helper.assertTrue(RuneRegistry.byCategory(RuneCategories.BULWARK.id()).size() == 2, "Bulwark must hold 2 runes");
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
            helper.assertTrue(decoded.storeListings().size() == 6, "Expected 6 store listings");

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
        // Expected counts for 20,000 rolls; wide tolerances are >8 sigma even if Map.copyOf salt reorders buckets.
        helper.assertTrue(Math.abs(wins.getOrDefault(SkyllaRunes.STONEGUARD_ID, 0) - 2400) <= 250,
                "Stoneguard rate off: " + wins);
        helper.assertTrue(Math.abs(wins.getOrDefault(SkyllaRunes.EXECUTION_ID, 0) - 1600) <= 250,
                "Execution rate off: " + wins);
        helper.assertTrue(Math.abs(wins.getOrDefault(SkyllaRunes.LIFESTEAL_ID, 0) - 800) <= 200,
                "Lifesteal rate off: " + wins);
        helper.assertTrue(Math.abs(wins.getOrDefault(SkyllaRunes.BLOODRUSH_ID, 0) - 600) <= 200,
                "Bloodrush rate off: " + wins);
        helper.assertTrue(Math.abs(wins.getOrDefault(SkyllaRunes.SHURA_ID, 0) - 200) <= 150,
                "Shura rate off: " + wins);
        helper.assertTrue(Math.abs(cb0 - 8000) <= 250, "0% cashback rate off: " + cb0);
        helper.assertTrue(Math.abs(cb20 - 4000) <= 250, "20% cashback rate off: " + cb20);
        helper.assertTrue(Math.abs(cb50 - 2400) <= 250, "50% cashback rate off: " + cb50);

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
                    .runeWeights().keySet().stream().allMatch(profile::isOwned);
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
            helper.assertTrue(syncedArcane.price() == 550L && Math.abs(syncedArcane.runeChancePercent() - 60.0D) < 1.0E-6D,
                    "Synced Arcane price/odds mismatch");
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
        ProfileService.unlockRune(player, SkyllaRunes.EXECUTION_ID, DiscoverySource.COMMAND);
        DamageSource attack = player.damageSources().playerAttack(player);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, 1, 1, 2);

        // Inactive: even at 10% HP no bonus damage.
        zombie.setHealth(2.0F);
        LivingDamageEvent inactiveEvt = new LivingDamageEvent(zombie, attack, 4.0F);
        MinecraftForge.EVENT_BUS.post(inactiveEvt);
        helper.assertTrue(Math.abs(inactiveEvt.getAmount() - 4.0F) < EPS, "Inactive Execution modified damage");

        ProfileService.setRuneActive(player, SkyllaRunes.EXECUTION_ID, true);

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
        helper.assertTrue(DiscoveryService.rules().size() == 10,
                "Expected 10 datapack discovery rules, got " + DiscoveryService.rules().size());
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
        int ticks = SkyllaConfig.bloodrushDurationTicks();
        helper.assertTrue(ticks == 100, "Default Bloodrush duration must be 100 ticks");
        helper.assertTrue(BloodrushAbility.applyOrRefresh(surgeTarget, MobEffects.MOVEMENT_SPEED,
                SkyllaConfig.bloodrushSpeedAmplifier(), ticks), "Initial Speed II should apply");
        helper.assertTrue(BloodrushAbility.applyOrRefresh(surgeTarget, MobEffects.DAMAGE_BOOST,
                SkyllaConfig.bloodrushStrengthAmplifier(), ticks), "Initial Strength I should apply");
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
        helper.assertTrue(SkyllaConfig.stoneguardDamageReductionPercent() <= 80.0D, "Stoneguard hard cap 80%");
        helper.assertTrue(SkyllaConfig.aegisAbsorbPercent() <= 90.0D, "Aegis hard cap 90%");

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
        ProfileService.unlockRune(player, SkyllaRunes.STONEGUARD_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, SkyllaRunes.STONEGUARD_ID, true);
        LivingDamageEvent sgOnly = new LivingDamageEvent(player, mobHit, 10.0F);
        MinecraftForge.EVENT_BUS.post(sgOnly);
        helper.assertTrue(Math.abs(sgOnly.getAmount() - 9.0F) < EPS,
                "Stoneguard alone should yield 9.0, got " + sgOnly.getAmount());

        // Add Aegis: light hit (4.0 < 5.0) only gets Stoneguard (3.6) and does NOT consume Aegis cooldown.
        ProfileService.unlockRune(player, SkyllaRunes.AEGIS_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(player, SkyllaRunes.AEGIS_ID, true);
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
        ProfileService.unlockRune(alice, SkyllaRunes.LIFESTEAL_ID, DiscoverySource.COMMAND);
        ProfileService.unlockRune(alice, SkyllaRunes.EXECUTION_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(alice, SkyllaRunes.LIFESTEAL_ID, true);
        ProfileService.setRuneActive(alice, SkyllaRunes.EXECUTION_ID, true);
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
        ProfileService.unlockRune(alice, SkyllaRunes.STONEGUARD_ID, DiscoverySource.COMMAND);
        ProfileService.setRuneActive(alice, SkyllaRunes.STONEGUARD_ID, true);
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
        ProfileService.unlockRune(alice, SkyllaRunes.AEGIS_ID, DiscoverySource.CHEST);
        ProfileService.setRuneActive(alice, SkyllaRunes.AEGIS_ID, true);
        LivingDamageEvent heavyOnAlice = new LivingDamageEvent(
                alice, bob.damageSources().playerAttack(bob), 10.0F);
        MinecraftForge.EVENT_BUS.post(heavyOnAlice);
        helper.assertTrue(AegisAbility.remainingCooldownTicks(alice) > 0L, "Aegis should be on cooldown before death");

        ServerPlayer respawnedAlice = newServerPlayer(helper);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(respawnedAlice, alice, true));
        PlayerRuneProfile clonedAlice = profileOf(helper, respawnedAlice);
        helper.assertTrue(clonedAlice.runicCoins() == 777L, "Alice's coins lost on death");
        helper.assertTrue(clonedAlice.isOwned(SkyllaRunes.AEGIS_ID) && clonedAlice.isOwned(SkyllaRunes.EXECUTION_ID)
                && clonedAlice.isExplicitlyActive(SkyllaRunes.LIFESTEAL_ID)
                && clonedAlice.isExplicitlyActive(SkyllaRunes.AEGIS_ID), "Alice's runes/activations lost on death");
        helper.assertTrue(AegisAbility.remainingCooldownTicks(respawnedAlice) == 0L,
                "Aegis cooldown must reset on death");
        helper.assertTrue(bobProfile.runicCoins() == bobCoinsBeforeSale && !bobProfile.isOwned(SkyllaRunes.AEGIS_ID),
                "Bob's profile must remain completely isolated after Alice's death");
        ChestService.clearAll();
        EconomyService.clearAll();
        AegisAbility.clearAll();
        helper.succeed();
    }
}
