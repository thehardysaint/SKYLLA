package com.hardysaint.skylla.command;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.chest.ChestOpenResult;
import com.hardysaint.skylla.chest.ChestOutcome;
import com.hardysaint.skylla.chest.ChestService;
import com.hardysaint.skylla.chest.ChestTier;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.data.ActivationResult;
import com.hardysaint.skylla.data.PlayerRuneProfile;
import com.hardysaint.skylla.data.ProfileService;
import com.hardysaint.skylla.discovery.DiscoveryResult;
import com.hardysaint.skylla.discovery.DiscoverySource;
import com.hardysaint.skylla.discovery.TomeService;
import com.hardysaint.skylla.item.SealedRuneItem;
import com.hardysaint.skylla.economy.CoinReason;
import com.hardysaint.skylla.economy.EconomyService;
import com.hardysaint.skylla.economy.ItemValueService;
import com.hardysaint.skylla.economy.PurchaseResult;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.economy.SaleSummary;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * Server-executed {@code /skylla} commands.
 *
 * <ul>
 *   <li>{@code /skylla} / {@code /skylla profile [player]} — profile & balance summary</li>
 *   <li>{@code /skylla rune list|info|activate|deactivate|toggle} — player rune management</li>
 *   <li>{@code /skylla rune unlock|discover|revoke <rune> [player]} — op/test discovery tools (permission 2)</li>
 *   <li>{@code /skylla coins get|give|take|set ...} — balance tools (mutations require permission 2)</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Skylla.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SkyllaCommand {
    private static final SuggestionProvider<CommandSourceStack> SUGGEST_VISIBLE_RUNES = (ctx, builder) -> {
        ServerPlayer viewer = ctx.getSource().getPlayer();
        boolean privileged = ctx.getSource().hasPermission(2);
        PlayerRuneProfile profile = viewer == null ? null : ProfileService.get(viewer).orElse(null);
        return SharedSuggestionProvider.suggestResource(RuneRegistry.all().stream()
                .filter(def -> privileged || (profile != null && profile.isDiscovered(def.id())))
                .map(RuneDefinition::id), builder);
    };

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_OWNED_RUNES = (ctx, builder) -> {
        ServerPlayer viewer = ctx.getSource().getPlayer();
        if (viewer == null) {
            return SUGGEST_VISIBLE_RUNES.getSuggestions(ctx, builder);
        }
        return SharedSuggestionProvider.suggestResource(ProfileService.get(viewer)
                .map(profile -> profile.ownedRunes().stream())
                .orElseGet(java.util.stream.Stream::empty), builder);
    };

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_PURCHASABLE_RUNES = (ctx, builder) -> {
        ServerPlayer viewer = ctx.getSource().getPlayer();
        PlayerRuneProfile profile = viewer == null ? null : ProfileService.get(viewer).orElse(null);
        return SharedSuggestionProvider.suggestResource(RuneRegistry.all().stream()
                .filter(RuneMetadataService::isStorePurchasable)
                .filter(RuneMetadataService::isEnabled)
                .filter(def -> profile == null || !profile.ownsEqualOrHigherTier(def.id()))
                .map(RuneDefinition::id), builder);
    };

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_ALL_RUNES = (ctx, builder) ->
            SharedSuggestionProvider.suggestResource(
                    RuneRegistry.all().stream().map(RuneDefinition::id), builder);

    private SkyllaCommand() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(final RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("skylla")
                .executes(ctx -> showProfile(ctx, ctx.getSource().getPlayerOrException()));

        root.then(Commands.literal("profile")
                .executes(ctx -> showProfile(ctx, ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> showProfile(ctx, EntityArgument.getPlayer(ctx, "player")))));

        var rune = Commands.literal("rune");
        rune.then(Commands.literal("list").executes(SkyllaCommand::listRunes));
        rune.then(Commands.literal("info")
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_VISIBLE_RUNES)
                        .executes(ctx -> showRuneInfo(ctx, ResourceLocationArgument.getId(ctx, "rune")))));
        rune.then(Commands.literal("activate")
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_OWNED_RUNES)
                        .executes(ctx -> setActive(ctx, ResourceLocationArgument.getId(ctx, "rune"), true))));
        rune.then(Commands.literal("deactivate")
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_OWNED_RUNES)
                        .executes(ctx -> setActive(ctx, ResourceLocationArgument.getId(ctx, "rune"), false))));
        rune.then(Commands.literal("toggle")
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_OWNED_RUNES)
                        .executes(ctx -> toggleActive(ctx, ResourceLocationArgument.getId(ctx, "rune")))));
        rune.then(Commands.literal("buy")
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_PURCHASABLE_RUNES)
                        .executes(ctx -> buyRune(ctx, ResourceLocationArgument.getId(ctx, "rune")))));

        rune.then(Commands.literal("unlock")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_ALL_RUNES)
                        .executes(ctx -> grant(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                ctx.getSource().getPlayerOrException(), true))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> grant(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                        EntityArgument.getPlayer(ctx, "player"), true)))));
        rune.then(Commands.literal("discover")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_ALL_RUNES)
                        .executes(ctx -> grant(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                ctx.getSource().getPlayerOrException(), false))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> grant(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                        EntityArgument.getPlayer(ctx, "player"), false)))));
        rune.then(Commands.literal("revoke")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_ALL_RUNES)
                        .executes(ctx -> revoke(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> revoke(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                        EntityArgument.getPlayer(ctx, "player"))))));
        rune.then(Commands.literal("ascend")
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_ALL_RUNES)
                        .executes(ctx -> ascendRune(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .requires(src -> src.hasPermission(2))
                                .executes(ctx -> ascendRune(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                        EntityArgument.getPlayer(ctx, "player"))))));
        root.then(rune);

        var loadout = Commands.literal("loadout");
        loadout.then(Commands.literal("save")
                .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> reportLoadoutSaved(ctx, ProfileService.saveLoadoutPreset(
                                ctx.getSource().getPlayerOrException(),
                                IntegerArgumentType.getInteger(ctx, "slot"), "")))));
        loadout.then(Commands.literal("apply")
                .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> ProfileService.applyLoadoutPreset(
                                ctx.getSource().getPlayerOrException(),
                                IntegerArgumentType.getInteger(ctx, "slot"))
                                == com.hardysaint.skylla.rune.LoadoutMath.ApplyStatus.APPLIED ? 1 : 0)));
        loadout.then(Commands.literal("clear")
                .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                        .executes(ctx -> reportLoadoutSaved(ctx, ProfileService.clearLoadoutPreset(
                                ctx.getSource().getPlayerOrException(),
                                IntegerArgumentType.getInteger(ctx, "slot"))))));
        root.then(loadout);

        var resonance = Commands.literal("resonance");
        resonance.then(Commands.literal("get")
                .executes(ctx -> showResonance(ctx, ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> showResonance(ctx, EntityArgument.getPlayer(ctx, "player")))));
        resonance.then(Commands.literal("give")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                        .executes(ctx -> giveResonance(ctx, ctx.getSource().getPlayerOrException(),
                                LongArgumentType.getLong(ctx, "amount")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> giveResonance(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount"))))));
        resonance.then(Commands.literal("take")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                        .executes(ctx -> takeResonance(ctx, ctx.getSource().getPlayerOrException(),
                                LongArgumentType.getLong(ctx, "amount")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> takeResonance(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount"))))));
        resonance.then(Commands.literal("set")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                        .executes(ctx -> setResonance(ctx, ctx.getSource().getPlayerOrException(),
                                LongArgumentType.getLong(ctx, "amount")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> setResonance(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount"))))));
        root.then(resonance);

        var coins = Commands.literal("coins");
        coins.then(Commands.literal("get")
                .executes(ctx -> showCoins(ctx, ctx.getSource().getPlayerOrException()))
                .then(Commands.argument("player", EntityArgument.player())
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> showCoins(ctx, EntityArgument.getPlayer(ctx, "player")))));
        coins.then(Commands.literal("give")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                        .executes(ctx -> giveCoins(ctx, ctx.getSource().getPlayerOrException(),
                                LongArgumentType.getLong(ctx, "amount")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> giveCoins(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount"))))));
        coins.then(Commands.literal("take")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                        .executes(ctx -> takeCoins(ctx, ctx.getSource().getPlayerOrException(),
                                LongArgumentType.getLong(ctx, "amount")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> takeCoins(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount"))))));
        coins.then(Commands.literal("set")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(0L))
                        .executes(ctx -> setCoins(ctx, ctx.getSource().getPlayerOrException(),
                                LongArgumentType.getLong(ctx, "amount")))
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(ctx -> setCoins(ctx, EntityArgument.getPlayer(ctx, "player"),
                                        LongArgumentType.getLong(ctx, "amount"))))));
        root.then(coins);

        var sell = Commands.literal("sell");
        sell.then(Commands.literal("hand").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            return reportSale(ctx, EconomyService.sellSlot(player, player.getInventory().selected, true));
        }));
        sell.then(Commands.literal("all").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            return reportSale(ctx, EconomyService.sellAllValuables(player));
        }));
        root.then(sell);

        root.then(Commands.literal("value").executes(SkyllaCommand::inspectHeldValue));

        var chest = Commands.literal("chest");
        chest.then(Commands.literal("list").executes(SkyllaCommand::listChests));
        chest.then(Commands.literal("open")
                .then(Commands.argument("tier", ResourceLocationArgument.id())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                ChestService.allTiers().stream().filter(ChestTier::enabled).map(ChestTier::id), builder))
                        .executes(ctx -> openChest(ctx, ResourceLocationArgument.getId(ctx, "tier")))));
        root.then(chest);

        var tome = Commands.literal("tome");
        tome.then(Commands.literal("decipher").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            ItemStack held = player.getMainHandItem();
            if (!(held.getItem() instanceof SealedRuneItem)) {
                ctx.getSource().sendFailure(Component.translatable("message.skylla.tome.not_holding"));
                return 0;
            }
            return TomeService.use(player, InteractionHand.MAIN_HAND, held).getResult().consumesAction() ? 1 : 0;
        }));
        tome.then(Commands.literal("give")
                .requires(src -> src.hasPermission(2))
                .then(Commands.argument("rune", ResourceLocationArgument.id())
                        .suggests(SUGGEST_ALL_RUNES)
                        .executes(ctx -> giveTome(ctx, ResourceLocationArgument.getId(ctx, "rune"), 1,
                                ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                .executes(ctx -> giveTome(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                        IntegerArgumentType.getInteger(ctx, "count"),
                                        ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> giveTome(ctx, ResourceLocationArgument.getId(ctx, "rune"),
                                                IntegerArgumentType.getInteger(ctx, "count"),
                                                EntityArgument.getPlayer(ctx, "player")))))));
        root.then(tome);

        dispatcher.register(root);
    }

    private static int showProfile(final CommandContext<CommandSourceStack> ctx, final ServerPlayer target) {
        PlayerRuneProfile profile = ProfileService.get(target).orElse(null);
        if (profile == null) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.no_profile"));
            return 0;
        }
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.translatable("message.skylla.profile.header", target.getDisplayName())
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        src.sendSuccess(() -> Component.translatable("message.skylla.profile.coins", profile.runicCoins())
                .withStyle(ChatFormatting.GOLD), false);
        src.sendSuccess(() -> Component.translatable("message.skylla.profile.resonance",
                profile.resonance(), profile.totalResonanceEarned()).withStyle(ChatFormatting.AQUA), false);
        src.sendSuccess(() -> Component.translatable("message.skylla.profile.runes",
                profile.ownedRunes().size(), RuneRegistry.size(),
                profile.discoveredRunes().size(), profile.activeRunes().size())
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int listRunes(final CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (profile == null) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.no_profile"));
            return 0;
        }
        boolean privileged = ctx.getSource().hasPermission(2);
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.translatable("message.skylla.rune_list.header")
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        int hidden = 0;
        for (RuneDefinition def : RuneRegistry.all()) {
            if (!privileged && !profile.isDiscovered(def.id())) {
                hidden++;
                continue;
            }
            String stateKey = profile.isEffectivelyActive(def.id(), SkyllaConfig.requireActivation())
                    ? "state.skylla.active"
                    : profile.isOwned(def.id()) ? "state.skylla.inactive" : "state.skylla.discovered_only";
            src.sendSuccess(() -> Component.literal("- ")
                    .append(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()))
                    .append(Component.literal(" [" + def.id() + "] ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(stateKey).withStyle(ChatFormatting.GRAY)), false);
        }
        if (hidden > 0) {
            int hiddenCount = hidden;
            src.sendSuccess(() -> Component.translatable("message.skylla.rune_list.hidden", hiddenCount)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), false);
        }
        return 1;
    }

    private static int showRuneInfo(final CommandContext<CommandSourceStack> ctx, final ResourceLocation runeId)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        if (profile == null || def == null) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.unknown_rune", String.valueOf(runeId)));
            return 0;
        }
        boolean privileged = ctx.getSource().hasPermission(2);
        if (!privileged && !profile.isDiscovered(runeId)) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.rune_not_discovered"));
            return 0;
        }

        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.translatable(def.translationKey())
                .withStyle(def.rarity().chatFormatting(), ChatFormatting.BOLD), false);
        src.sendSuccess(() -> Component.translatable("message.skylla.rune_info.meta",
                Component.translatable(def.rarity().translationKey()),
                Component.translatable(def.category().translationKey())).withStyle(ChatFormatting.GRAY), false);
        com.hardysaint.skylla.rune.RuneCatalog.familyOfRune(runeId).ifPresent(family ->
                src.sendSuccess(() -> Component.translatable("message.skylla.rune_info.lineage",
                        Component.translatable(family.familyNameKey()), def.romanLevel())
                        .withStyle(ChatFormatting.GRAY), false));
        src.sendSuccess(() -> Component.translatable(def.descriptionKey()).withStyle(ChatFormatting.WHITE), false);
        if (def.ability() != null) {
            for (Component stat : def.ability().statLines()) {
                src.sendSuccess(() -> stat.copy().withStyle(ChatFormatting.GREEN), false);
            }
        }
        if (RuneMetadataService.isStorePurchasable(def)) {
            long price = RuneMetadataService.storePrice(def);
            src.sendSuccess(() -> Component.translatable("message.skylla.rune_info.price", price)
                    .withStyle(ChatFormatting.GOLD), false);
        }
        src.sendSuccess(() -> Component.translatable("message.skylla.rune_info.status",
                yesNo(profile.isDiscovered(runeId)),
                yesNo(profile.isOwned(runeId)),
                yesNo(profile.isEffectivelyActive(runeId, SkyllaConfig.requireActivation())))
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int setActive(final CommandContext<CommandSourceStack> ctx, final ResourceLocation runeId, final boolean active)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ActivationResult result = ProfileService.setRuneActive(player, runeId, active);
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        Component runeName = def != null
                ? Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting())
                : Component.literal(String.valueOf(runeId));
        // ProfileService shows an actionbar cue; mirror it to chat so command users keep a log entry.
        if (result.changed()) {
            ctx.getSource().sendSuccess(() -> Component.translatable(result.translationKey(), runeName)
                    .withStyle(ChatFormatting.LIGHT_PURPLE), false);
            return 1;
        }
        ctx.getSource().sendFailure(Component.translatable(result.translationKey(), runeName));
        return 0;
    }

    private static int toggleActive(final CommandContext<CommandSourceStack> ctx, final ResourceLocation runeId)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PlayerRuneProfile profile = ProfileService.get(player).orElse(null);
        if (profile == null) {
            return 0;
        }
        boolean next = !profile.isExplicitlyActive(runeId);
        return setActive(ctx, runeId, next);
    }

    private static int grant(
            final CommandContext<CommandSourceStack> ctx,
            final ResourceLocation runeId,
            final ServerPlayer target,
            final boolean ownership) {
        DiscoveryResult result = ownership
                ? ProfileService.unlockRune(target, runeId, DiscoverySource.COMMAND)
                : ProfileService.discoverRune(target, runeId, DiscoverySource.COMMAND);
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        Component runeName = def != null
                ? Component.translatable(def.translationKey())
                : Component.literal(String.valueOf(runeId));
        if (!result.changed()) {
            ctx.getSource().sendFailure(Component.translatable(result.translationKey(), runeName));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.command.granted",
                runeName, target.getDisplayName()), true);
        return 1;
    }

    private static int revoke(
            final CommandContext<CommandSourceStack> ctx,
            final ResourceLocation runeId,
            final ServerPlayer target) {
        if (!ProfileService.revokeRune(target, runeId)) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.command.not_owned", String.valueOf(runeId)));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.command.revoked",
                String.valueOf(runeId), target.getDisplayName()), true);
        return 1;
    }

    private static int showCoins(final CommandContext<CommandSourceStack> ctx, final ServerPlayer target) {
        return ProfileService.get(target).map(profile -> {
            ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.coins.balance",
                    target.getDisplayName(), profile.runicCoins()).withStyle(ChatFormatting.GOLD), false);
            return 1;
        }).orElse(0);
    }

    private static int giveCoins(final CommandContext<CommandSourceStack> ctx, final ServerPlayer target, final long amount) {
        long credited = ProfileService.addCoins(target, amount, CoinReason.COMMAND);
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.coins.given",
                credited, target.getDisplayName()), true);
        return credited > 0L ? 1 : 0;
    }

    private static int takeCoins(final CommandContext<CommandSourceStack> ctx, final ServerPlayer target, final long amount) {
        if (!ProfileService.trySpendCoins(target, amount, CoinReason.COMMAND)) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.coins.insufficient"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.coins.taken",
                amount, target.getDisplayName()), true);
        return 1;
    }

    private static int setCoins(final CommandContext<CommandSourceStack> ctx, final ServerPlayer target, final long amount) {
        ProfileService.setCoins(target, amount);
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.coins.set",
                target.getDisplayName(), Math.max(0L, amount)), true);
        return 1;
    }

    private static int ascendRune(
            final CommandContext<CommandSourceStack> ctx,
            final ResourceLocation runeId,
            final ServerPlayer target) {
        com.hardysaint.skylla.rune.ascension.AscensionMath.Status status =
                com.hardysaint.skylla.rune.ascension.AscensionService.ascend(target, runeId);
        return status == com.hardysaint.skylla.rune.ascension.AscensionMath.Status.ASCENDED ? 1 : 0;
    }

    private static int reportLoadoutSaved(final CommandContext<CommandSourceStack> ctx, final boolean changed) {
        return changed ? 1 : 0;
    }

    private static int showResonance(final CommandContext<CommandSourceStack> ctx, final ServerPlayer target) {
        return ProfileService.get(target).map(profile -> {
            ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.resonance.balance",
                    target.getDisplayName(), profile.resonance()).withStyle(ChatFormatting.AQUA), false);
            return 1;
        }).orElse(0);
    }

    private static int giveResonance(
            final CommandContext<CommandSourceStack> ctx, final ServerPlayer target, final long amount) {
        long credited = ProfileService.addResonance(target, amount);
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.resonance.given",
                credited, target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        return credited > 0L ? 1 : 0;
    }

    private static int takeResonance(
            final CommandContext<CommandSourceStack> ctx, final ServerPlayer target, final long amount) {
        if (!ProfileService.trySpendResonance(target, amount)) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.resonance.insufficient"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.resonance.taken",
                amount, target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    private static int setResonance(
            final CommandContext<CommandSourceStack> ctx, final ServerPlayer target, final long amount) {
        ProfileService.setResonance(target, amount);
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.resonance.set",
                target.getDisplayName(), Math.max(0L, amount)).withStyle(ChatFormatting.AQUA), true);
        return 1;
    }

    private static int buyRune(final CommandContext<CommandSourceStack> ctx, final ResourceLocation runeId)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        PurchaseResult result = EconomyService.purchaseRune(player, runeId);
        if (result.changed()) {
            // EconomyService already sent the detailed purchase receipt.
            return 1;
        }
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        Component runeName = def != null
                ? Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting())
                : Component.literal(String.valueOf(runeId));
        ctx.getSource().sendFailure(result.takesRuneName()
                ? Component.translatable(result.translationKey(), runeName)
                : Component.translatable(result.translationKey()));
        return 0;
    }

    private static int reportSale(final CommandContext<CommandSourceStack> ctx, final SaleSummary summary) {
        if (summary.changed()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.sell.sold",
                    summary.itemsSold(), summary.stacksSold(), summary.coinsCredited())
                    .withStyle(ChatFormatting.GOLD), false);
            return summary.itemsSold();
        }
        ctx.getSource().sendFailure(Component.translatable(summary.result().translationKey()));
        return 0;
    }

    private static int inspectHeldValue(final CommandContext<CommandSourceStack> ctx)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack held = player.getMainHandItem();
        CommandSourceStack src = ctx.getSource();
        if (held.isEmpty()) {
            src.sendFailure(Component.translatable("message.skylla.sell.empty"));
            return 0;
        }
        SaleQuote quote = ItemValueService.quote(held, held.getCount());
        src.sendSuccess(() -> Component.translatable("message.skylla.value.header", held.getHoverName())
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        if (quote.sellable()) {
            src.sendSuccess(() -> Component.translatable("message.skylla.value.detail",
                    quote.baseUnitValue(), quote.unitPayout(), held.getCount(), quote.stackPayout())
                    .withStyle(ChatFormatting.GOLD), false);
            return 1;
        }
        src.sendSuccess(() -> Component.translatable("message.skylla.value.unsellable",
                Component.translatable(quote.result().translationKey()).withStyle(ChatFormatting.RED))
                .withStyle(ChatFormatting.GRAY), false);
        return 0;
    }

    private static int listChests(final CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        src.sendSuccess(() -> Component.translatable("message.skylla.chest.list_header")
                .withStyle(ChatFormatting.LIGHT_PURPLE), false);
        for (ChestTier tier : ChestService.allTiers()) {
            src.sendSuccess(() -> Component.literal("- ")
                    .append(Component.translatable(tier.translationKey())
                            .withStyle(style -> style.withColor(tier.accentColor())))
                    .append(Component.literal(" [" + tier.id() + "] ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("message.skylla.chest.list_entry",
                            tier.price(), formatNumber(ChestService.effectiveTotalWeight(tier) <= 0L
                                    ? 0.0D
                                    : ChestService.eligibleRuneWeights(tier).values().stream().mapToLong(i -> i).sum()
                                    * 100.0D / ChestService.effectiveTotalWeight(tier)))
                            .withStyle(ChatFormatting.GOLD)), false);
        }
        return ChestService.allTiers().size();
    }

    private static int openChest(final CommandContext<CommandSourceStack> ctx, final ResourceLocation tierId)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ChestOpenResult result = ChestService.openChest(player, tierId);
        if (!result.changed()) {
            ctx.getSource().sendFailure(Component.translatable(result.status().translationKey()));
            return 0;
        }
        ChestOutcome outcome = result.outcome();
        if (outcome != null && outcome.runeUnlocked() && outcome.runeId() != null) {
            // ChestService already sends message.skylla.chest.won_rune to the player when announceUnlocks
            // is enabled; only echo here when announcements are muted so chat never prints it twice.
            if (!SkyllaConfig.announceUnlocks()) {
                RuneDefinition def = RuneRegistry.get(outcome.runeId()).orElse(null);
                ChestTier tier = ChestService.getTier(tierId).orElse(null);
                if (def != null && tier != null) {
                    ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.chest.won_rune",
                            Component.translatable(tier.translationKey()),
                            Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting())), false);
                }
            }
            return 1;
        }
        if (outcome != null) {
            ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.chest.cashback_receipt",
                    outcome.cashbackCoins(), outcome.cashbackPercent()).withStyle(ChatFormatting.GOLD), false);
        }
        return 1;
    }

    private static int giveTome(
            final CommandContext<CommandSourceStack> ctx,
            final ResourceLocation runeId,
            final int count,
            final ServerPlayer target) {
        if (!RuneRegistry.contains(runeId)) {
            ctx.getSource().sendFailure(Component.translatable("message.skylla.unknown_rune", String.valueOf(runeId)));
            return 0;
        }
        int remaining = count;
        while (remaining > 0) {
            int batch = Math.min(16, remaining);
            ItemStack stack = SealedRuneItem.forRune(runeId, batch);
            remaining -= batch;
            boolean fullyAdded = target.getInventory().add(stack);
            if (!fullyAdded || !stack.isEmpty()) {
                target.drop(stack, false);
            }
        }
        target.getInventory().setChanged();
        if (target.connection != null) {
            target.containerMenu.broadcastChanges();
        }
        RuneDefinition def = RuneRegistry.get(runeId).orElse(null);
        Component runeName = def != null
                ? Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting())
                : Component.literal(runeId.toString());
        ctx.getSource().sendSuccess(() -> Component.translatable("message.skylla.tome.given",
                count, runeName, target.getDisplayName()), true);
        return count;
    }

    private static Component yesNo(final boolean value) {
        return Component.translatable(value ? "state.skylla.yes" : "state.skylla.no")
                .withStyle(value ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static String formatNumber(final double value) {
        if (value == Math.rint(value)) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
