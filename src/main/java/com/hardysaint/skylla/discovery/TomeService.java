package com.hardysaint.skylla.discovery;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerProfileCapability;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.item.SealedRuneItem;
import com.hardysaint.skylla.item.SkyllaItems;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.ItemStack;

/**
 * Server-authoritative Sealed Rune deciphering. Never consumes a tome unless an unlock or positive
 * salvage payout is actually applied (disabled runes, muted salvage, and full balances are safe no-ops).
 */
public final class TomeService {
    private TomeService() {
    }

    public static InteractionResultHolder<ItemStack> use(
            final ServerPlayer player,
            final InteractionHand hand,
            final ItemStack stack) {
        DecipherResult result = decipher(player, stack);
        if (result.changed()) {
            if (!player.isCreative()) {
                stack.shrink(1);
                player.getInventory().setChanged();
                if (player.connection != null) {
                    player.containerMenu.broadcastChanges();
                }
            }
            player.awardStat(Stats.ITEM_USED.get(SkyllaItems.SEALED_RUNE.get()));
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    /** Resolves and applies a Sealed Rune without mutating the stack (caller shrinks on changed()). */
    public static DecipherResult decipher(final ServerPlayer player, final ItemStack stack) {
        if (!(stack.getItem() instanceof SealedRuneItem) || stack.isEmpty()) {
            return DecipherResult.UNBOUND;
        }
        ResourceLocation runeId = SealedRuneItem.boundRune(stack).orElse(null);
        if (runeId == null) {
            sendRejection(player, DecipherResult.UNBOUND, null);
            return DecipherResult.UNBOUND;
        }
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        if (def == null) {
            sendRejection(player, DecipherResult.UNKNOWN_RUNE, null);
            return DecipherResult.UNKNOWN_RUNE;
        }
        if (!RuneMetadataService.isEnabled(def)) {
            sendRejection(player, DecipherResult.RUNE_DISABLED, def);
            return DecipherResult.RUNE_DISABLED;
        }
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (profile == null) {
            sendRejection(player, DecipherResult.NO_PROFILE, def);
            return DecipherResult.NO_PROFILE;
        }

        Component runeName = Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting());
        if (profile.ownsEqualOrHigherTier(runeId)) {
            long salvage = SkyllaConfig.tomeAllowDuplicateSalvage()
                    ? SkyllaConfig.tomeSalvageCoins(RuneMetadataService.storePrice(def))
                    : 0L;
            if (salvage <= 0L) {
                sendRejection(player, DecipherResult.SALVAGE_DISABLED, def);
                return DecipherResult.SALVAGE_DISABLED;
            }
            if (profile.runicCoins() == Long.MAX_VALUE) {
                sendRejection(player, DecipherResult.BALANCE_FULL, def);
                return DecipherResult.BALANCE_FULL;
            }
            // Credit coins + Resonance in ONE profile mutation/sync via the capability.
            PlayerRuneProfile mutable = PlayerProfileCapability.get(player).orElse(profile);
            long credited = mutable.addCoins(salvage);
            if (credited <= 0L) {
                sendRejection(player, DecipherResult.BALANCE_FULL, def);
                return DecipherResult.BALANCE_FULL;
            }
            long resonance = SkyllaConfig.tomeSalvageResonance(def.level());
            long resCredited = resonance > 0L ? mutable.addResonance(resonance) : 0L;
            ProfileService.sync(player, mutable);
            if (player.connection != null) {
                if (resCredited > 0L) {
                    player.displayClientMessage(Component.translatable(
                                    "message.skylla.tome.salvaged_res_bar", credited, resCredited)
                            .withStyle(ChatFormatting.AQUA), true);
                    if (SkyllaConfig.announceUnlocks()) {
                        player.sendSystemMessage(Component.translatable("message.skylla.tome.salvaged_res",
                                runeName, credited, resCredited).withStyle(ChatFormatting.GRAY));
                    }
                } else {
                    player.displayClientMessage(Component.translatable("message.skylla.tome.salvaged_bar", credited)
                            .withStyle(ChatFormatting.GOLD), true);
                    if (SkyllaConfig.announceUnlocks()) {
                        player.sendSystemMessage(Component.translatable("message.skylla.tome.salvaged",
                                runeName, credited).withStyle(ChatFormatting.GRAY));
                    }
                }
            }
            playSalvageEffects(player);
            return DecipherResult.SALVAGED;
        }

        DiscoveryResult unlocked = ProfileService.unlockRune(player, runeId, DiscoverySource.EXPLORATION);
        if (!unlocked.changed()) {
            sendRejection(player, DecipherResult.RUNE_DISABLED, def);
            return DecipherResult.RUNE_DISABLED;
        }
        if (player.connection != null) {
            player.displayClientMessage(Component.translatable("message.skylla.tome.deciphered_bar", runeName)
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
        playDecipherEffects(player);
        return DecipherResult.UNLOCKED;
    }

    private static void sendRejection(
            final ServerPlayer player,
            final DecipherResult result,
            final RuneDefinition def) {
        if (player.connection == null) {
            return;
        }
        Component message = result.takesRuneName() && def != null
                ? Component.translatable(result.translationKey(),
                        Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()))
                : Component.translatable(result.translationKey());
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }

    private static void playDecipherEffects(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        double x = player.getX();
        double y = player.getY() + 1.0D;
        double z = player.getZ();
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7F, 1.1F);
        level.sendParticles(ParticleTypes.ENCHANT, x, y, z, 26, 0.45D, 0.6D, 0.45D, 0.6D);
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 10, 0.3D, 0.45D, 0.3D, 0.02D);
    }

    private static void playSalvageEffects(final ServerPlayer player) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        level.playSound(null, player.blockPosition(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.25F);
        level.sendParticles(ParticleTypes.WAX_OFF,
                player.getX(), player.getY() + 1.0D, player.getZ(),
                10, 0.3D, 0.4D, 0.3D, 0.02D);
    }
}
