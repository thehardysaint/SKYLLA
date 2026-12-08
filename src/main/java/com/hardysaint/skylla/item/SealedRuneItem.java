package com.hardysaint.skylla.item;

import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.discovery.TomeService;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Ancient inscribed tablet carrying one bound rune in NBT ({@code SkyllaRune}). Right-clicking on a
 * server deciphers it into permanent rune ownership, or salvages an already-owned rune into Runic Coins.
 *
 * <p>Tooltips are spoiler-safe: undiscovered runes display as {@code ???} with their category color
 * until the local player has discovered them (or holds F3+H advanced tooltips).</p>
 */
public final class SealedRuneItem extends Item {
    public static final String TAG_RUNE = "SkyllaRune";
    public static final String TAG_SCHEMA = "SkyllaRuneSchema";
    public static final int CURRENT_SCHEMA = 2;

    public SealedRuneItem(final Properties properties) {
        super(properties);
    }

    public static ItemStack forRune(final ResourceLocation runeId, final int count) {
        ItemStack stack = new ItemStack(SkyllaItems.SEALED_RUNE.get(), Math.max(1, Math.min(16, count)));
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString(TAG_RUNE, runeId.toString());
        tag.putInt(TAG_SCHEMA, CURRENT_SCHEMA);
        return stack;
    }

    public static Optional<ResourceLocation> boundRune(final ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_RUNE, Tag.TAG_STRING)) {
            return Optional.empty();
        }
        ResourceLocation parsed = ResourceLocation.tryParse(tag.getString(TAG_RUNE));
        if (parsed == null) {
            return Optional.empty();
        }
        // Tomes created before v0.2.1 carry no schema tag and used the old single-tier IDs; upgrade them
        // once in place to the matching leveled tier (new v2 level-I tomes are explicitly stamped 2).
        if (!tag.contains(TAG_SCHEMA, Tag.TAG_INT) || tag.getInt(TAG_SCHEMA) < CURRENT_SCHEMA) {
            ResourceLocation upgraded = RuneCatalog.upgradeLegacyV1(parsed);
            if (upgraded != null) {
                parsed = upgraded;
            }
            tag.putString(TAG_RUNE, parsed.toString());
            tag.putInt(TAG_SCHEMA, CURRENT_SCHEMA);
        }
        return Optional.of(parsed);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            final Level level,
            final Player player,
            final InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            return TomeService.use(serverPlayer, hand, stack);
        }
        return InteractionResultHolder.success(stack);
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return boundRune(stack).isPresent() || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(
            final ItemStack stack,
            @Nullable final Level level,
            final List<Component> tooltip,
            final TooltipFlag flag) {
        ResourceLocation runeId = boundRune(stack).orElse(null);
        if (runeId == null) {
            tooltip.add(Component.translatable("item.skylla.sealed_rune.unbound")
                    .withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
            super.appendHoverText(stack, level, tooltip, flag);
            return;
        }

        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        ClientView view = clientView(runeId);
        if (def == null) {
            tooltip.add(Component.translatable("item.skylla.sealed_rune.invalid", runeId.toString())
                    .withStyle(ChatFormatting.RED));
        } else {
            boolean revealed = flag.isAdvanced() || view.discovered();
            if (revealed) {
                tooltip.add(Component.translatable("item.skylla.sealed_rune.bound",
                        Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()))
                        .withStyle(ChatFormatting.GRAY));
                tooltip.add(Component.translatable("message.skylla.rune_info.meta",
                                Component.translatable(def.rarity().translationKey()),
                                Component.translatable(def.category().translationKey()))
                        .withStyle(ChatFormatting.DARK_GRAY));
            } else {
                tooltip.add(Component.translatable("item.skylla.sealed_rune.sealed")
                        .withStyle(style -> style.withColor(def.category().accentColor()).withItalic(true)));
            }

            if (view.synced() && !view.enabled()) {
                tooltip.add(Component.translatable("gui.skylla.status.disabled").withStyle(ChatFormatting.RED));
            } else if (view.owned()) {
                String coinsText = String.format(Locale.ROOT, "%,d", view.salvageCoins());
                if (view.salvageResonance() > 0L) {
                    tooltip.add(Component.translatable("item.skylla.sealed_rune.salvage_hint_res",
                            coinsText, view.salvageResonance()).withStyle(ChatFormatting.AQUA));
                } else {
                    tooltip.add(Component.translatable("item.skylla.sealed_rune.salvage_hint", coinsText)
                            .withStyle(ChatFormatting.GOLD));
                }
            } else {
                tooltip.add(Component.translatable("item.skylla.sealed_rune.decipher_hint")
                        .withStyle(ChatFormatting.AQUA));
            }
            tooltip.add(Component.translatable("item.skylla.sealed_rune.lore")
                    .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            if (flag.isAdvanced()) {
                tooltip.add(Component.literal("Bound rune: " + runeId).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }

    private record ClientView(
            boolean synced,
            boolean discovered,
            boolean owned,
            boolean enabled,
            long salvageCoins,
            long salvageResonance) {
    }

    /**
     * Client-only tooltip state resolved behind DistExecutor. ClientProfileCache/ClientEconomyCache hold
     * no client-only Minecraft types, so the target class can never pull in rendering code.
     */
    private static ClientView clientView(final ResourceLocation runeId) {
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        long defaultSalvage = def != null ? SkyllaConfig.tomeSalvageCoins(RuneMetadataService.storePrice(def)) : 0L;
        long defaultSalvageRes = def != null ? SkyllaConfig.tomeSalvageResonance(def.level()) : 0L;
        ClientView resolved = DistExecutor.unsafeCallWhenOn(Dist.CLIENT, () -> () -> {
            var profile = ClientProfileCache.get();
            var economy = ClientEconomyCache.get();
            long price = economy.synced()
                    ? economy.storePrice(runeId)
                    : def != null ? RuneMetadataService.storePrice(def) : 0L;
            return new ClientView(
                    economy.synced(),
                    profile.isDiscovered(runeId),
                    profile.ownsEqualOrHigherTier(runeId),
                    economy.isRuneEnabled(runeId),
                    economy.displayTuning().tomeSalvageCoins(price),
                    def != null ? economy.displayTuning().tomeSalvageResonance(def.level()) : 0L);
        });
        return resolved != null ? resolved
                : new ClientView(false, true, false, true, defaultSalvage, defaultSalvageRes);
    }
}
