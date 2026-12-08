package com.hardysaint.skylla.rune.ascension;

import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneFamily;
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

import javax.annotation.Nullable;

/**
 * v0.3.0 server-authoritative Rune Ascension: upgrades an owned Mythical V keystone to Relic VI, or
 * Relic VI to Transcendent VII, by atomically spending Resonance + Runic Coins. Clients never submit
 * prices — both costs are re-quoted from server config &amp; datapack metadata on every request.
 */
public final class AscensionService {
    private AscensionService() {
    }

    /**
     * Pure quote shared by server validation and client Inspector previews. Caller supplies the already
     * resolved prerequisite price ({@code RuneMetadataService.storePrice} on server, synced listing on client).
     */
    public static AscensionMath.Quote quote(
            @Nullable final RuneDefinition targetDef,
            final long prereqEffectivePrice,
            final long baseFamilyPrice,
            final boolean targetEnabled,
            final boolean ownsTarget,
            final boolean ownsHigher,
            final boolean ownsPrereq,
            final long balanceCoins,
            final long balanceResonance,
            final AscensionRules rules) {
        return AscensionMath.quote(
                targetDef,
                prereqEffectivePrice,
                baseFamilyPrice,
                targetEnabled,
                ownsTarget,
                ownsHigher,
                ownsPrereq,
                balanceCoins,
                balanceResonance,
                rules);
    }

    /** Authoritative server quote for a player profile &amp; registered target rune. */
    public static AscensionMath.Quote quoteForServer(
            final PlayerRuneProfile profile, @Nullable final RuneDefinition targetDef) {
        if (profile == null || targetDef == null) {
            return AscensionMath.evaluate(false, true, false, 0,
                    false, false, false, 0L, 0L, 0L, 0L);
        }
        RuneFamily family = RuneCatalog.family(targetDef.familyId()).orElse(null);
        int level = targetDef.level() > 0 ? targetDef.level() : RuneCatalog.levelOf(targetDef.id());
        ResourceLocation prereqId = RuneCatalog.runeId(targetDef.familyId(), Math.max(1, level - 1));
        RuneDefinition prereqDef = RuneRegistry.get(prereqId).orElse(null);
        long prereqPrice = prereqDef != null ? RuneMetadataService.storePrice(prereqDef)
                : family != null ? family.defaultStorePrice(Math.max(1, level - 1)) : 0L;
        long basePrice = family != null ? family.baseStorePrice() : 500L;
        return quote(
                targetDef,
                prereqPrice,
                basePrice,
                RuneMetadataService.isEnabled(targetDef),
                profile.isOwned(targetDef.id()),
                profile.ownsEqualOrHigherTier(targetDef.id()) && !profile.isOwned(targetDef.id()),
                profile.isOwned(prereqId),
                profile.runicCoins(),
                profile.resonance(),
                SkyllaConfig.ascensionRules());
    }

    public static AscensionMath.Status ascend(final ServerPlayer player, final ResourceLocation runeId) {
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        RuneDefinition targetDef = runeId == null ? null : RuneRegistry.get(runeId).orElse(null);
        if (profile == null || targetDef == null) {
            return AscensionMath.Status.UNKNOWN_RUNE;
        }
        AscensionMath.Quote quote = quoteForServer(profile, targetDef);
        if (!quote.canAscend()) {
            sendFeedback(player, targetDef, quote);
            return quote.status();
        }

        // Atomic dual-currency debit on the server thread; defensive coin rollback if resonance changes.
        if (!profile.trySpendCoins(quote.coinCost())) {
            AscensionMath.Quote requoted = quoteForServer(profile, targetDef);
            sendFeedback(player, targetDef, requoted);
            return requoted.status();
        }
        if (!profile.trySpendResonance(quote.resonanceCost())) {
            profile.addCoins(quote.coinCost());
            AscensionMath.Quote requoted = quoteForServer(profile, targetDef);
            sendFeedback(player, targetDef, requoted);
            return requoted.status();
        }

        profile.unlock(targetDef.id());
        ProfileService.grantKeystoneResonance(profile, targetDef);
        ProfileService.revealNextTier(profile, targetDef);
        if (SkyllaConfig.autoActivateOnUnlock() && SkyllaConfig.requireActivation()) {
            profile.setActive(targetDef.id(), true, SkyllaConfig.maxActiveRunes());
        }
        com.hardysaint.skylla.rune.ability.RunePassiveTicker.refreshPlayer(player);
        ProfileService.sync(player, profile);
        playAscensionEffects(player, targetDef);
        sendFeedback(player, targetDef, quote);
        return AscensionMath.Status.ASCENDED;
    }

    private static void sendFeedback(
            final ServerPlayer player,
            final RuneDefinition def,
            final AscensionMath.Quote quote) {
        if (player.connection == null) {
            return;
        }
        Component runeName = Component.translatable(def.translationKey())
                .withStyle(def.rarity().chatFormatting(), ChatFormatting.BOLD);
        if (quote.status() == AscensionMath.Status.READY) {
            // READY is passed after a successful commit; report ASCENDED.
            player.displayClientMessage(Component.translatable(
                            "message.skylla.ascend.success_bar", runeName,
                            quote.resonanceCost(), quote.coinCost())
                    .withStyle(ChatFormatting.AQUA), true);
            if (SkyllaConfig.announceUnlocks()) {
                player.sendSystemMessage(Component.translatable(
                                "message.skylla.ascend.success", runeName,
                                quote.resonanceCost(), quote.coinCost())
                        .withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        ChatFormatting color = switch (quote.status()) {
            case INSUFFICIENT_COINS, INSUFFICIENT_RESONANCE, INSUFFICIENT_BOTH -> ChatFormatting.GOLD;
            default -> ChatFormatting.RED;
        };
        player.displayClientMessage(describe(def, quote, runeName).copy().withStyle(color), true);
    }

    /** Exact-arity status component shared by server feedback and client Inspector previews. */
    public static Component describe(
            final RuneDefinition def, final AscensionMath.Quote quote, final Component runeName) {
        return switch (quote.status()) {
            case READY, ASCENDED -> Component.translatable("message.skylla.ascend.success",
                    runeName, quote.resonanceCost(), quote.coinCost());
            case INSUFFICIENT_RESONANCE -> Component.translatable("message.skylla.ascend.need_resonance",
                    runeName, quote.missingResonance());
            case INSUFFICIENT_COINS -> Component.translatable("message.skylla.ascend.need_coins",
                    runeName, quote.missingCoins());
            case INSUFFICIENT_BOTH -> Component.translatable("message.skylla.ascend.need_both",
                    runeName, quote.missingResonance(), quote.missingCoins());
            default -> Component.translatable(quote.status().translationKey(), runeName);
        };
    }

    private static void playAscensionEffects(final ServerPlayer player, final RuneDefinition def) {
        if (!SkyllaConfig.showAbilityEffects() || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        double x = player.getX();
        double y = player.getY() + 1.0D;
        double z = player.getZ();
        boolean transcendent = def.level() >= com.hardysaint.skylla.rune.RuneLevelSpec.MAX_LEVEL;
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, transcendent ? 36 : 24, 0.45D, 0.6D, 0.45D, 0.06D);
        level.sendParticles(ParticleTypes.ENCHANT, x, y, z, 28, 0.4D, 0.5D, 0.4D, 0.6D);
        level.sendParticles(transcendent ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME,
                x, y, z, 16, 0.35D, 0.4D, 0.35D, 0.03D);
        level.playSound(null, player.blockPosition(),
                transcendent ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP,
                SoundSource.PLAYERS, 0.8F, transcendent ? 1.25F : 1.4F);
    }
}
