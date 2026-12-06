package com.hardysaint.skylla.gametest;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.ActivationResult;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.discovery.DiscoverySource;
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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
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
        helper.assertTrue(RuneRegistry.size() == 2, "v0.0.1 must ship exactly Lifesteal and Shura");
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
}
