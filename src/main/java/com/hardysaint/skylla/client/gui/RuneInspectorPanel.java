package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.hardysaint.skylla.client.AscensionPreview;
import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.ClientLang;
import com.hardysaint.skylla.client.ClientRuneStatusCache;
import com.hardysaint.skylla.client.HudStatusMath;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneCatalog;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneRarity;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
import com.hardysaint.skylla.rune.ascension.AscensionMath;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import com.hardysaint.skylla.rune.tree.SkillTreeNode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared right-hand inspector for the Constellation tree (docked on wide windows, modal sheet on narrow)
 * and Rune Store. Pre-measures wrapped text blocks whenever selection/revision/width changes so the
 * per-frame render loop only blits cached {@link FormattedCharSequence} lines.
 */
public final class RuneInspectorPanel {
    public interface Host {
        Font uiFont();

        RuneUiStateCache uiState();

        void registerInspectorButton(RuneMenuButton button);

        void inspectorPrimary(@Nullable RuneDefinition def, boolean storeMode);

        void inspectorSecondary(@Nullable RuneDefinition def, boolean storeMode);

        default void inspectorAscend(@Nullable RuneDefinition def, boolean storeMode) {
        }

        void inspectorNavigate(ResourceLocation nodeId);

        void inspectorClose();

        void playUiClick(float pitch);
    }

    private sealed interface Block permits TextBlock, HeaderBlock, BarBlock, RuneRowBlock, LiveStatusBlock, LevelTrackBlock {
        int height();
    }

    public record TierPip(
            ResourceLocation runeId, String roman, int color, boolean current, boolean revealed) {
    }

    private record LevelTrackBlock(String title, List<TierPip> tiers, int cellW) implements Block {
        static final int CELL_W = 26;
        static final int MIN_CELL_W = 20;

        static int cellWidthFor(final int contentW, final int tierCount) {
            int count = Math.max(1, tierCount);
            return Math.max(MIN_CELL_W, Math.min(CELL_W, contentW / count));
        }

        int pipWidth() {
            return cellW - 2;
        }

        int centerX(final int baseX, final int index) {
            return baseX + index * cellW + cellW / 2;
        }

        @Override
        public int height() {
            return 32;
        }
    }

    private record TextBlock(List<FormattedCharSequence> lines, int color, int gapAfter) implements Block {
        @Override
        public int height() {
            return lines.size() * 11 + gapAfter;
        }
    }

    private record HeaderBlock(
            @Nullable ResourceLocation icon,
            boolean customNexus,
            Component titleComponent,
            int titleColor,
            String line2,
            int line2Color,
            String line3,
            int statusBadge,
            int badgeColor) implements Block {
        HeaderBlock(
                @Nullable final ResourceLocation icon,
                final boolean customNexus,
                final String title,
                final int titleColor,
                final String line2,
                final int line2Color,
                final String line3,
                final int statusBadge,
                final int badgeColor) {
            this(icon, customNexus, Component.literal(title).withStyle(ChatFormatting.BOLD),
                    titleColor, line2, line2Color, line3, statusBadge, badgeColor);
        }

        @Override
        public int height() {
            return 46;
        }
    }

    private record BarBlock(String label, String value, double fraction, int color, @Nullable ResourceLocation navId)
            implements Block {
        @Override
        public int height() {
            return 22;
        }
    }

    private record RuneRowBlock(
            ResourceLocation runeId, ResourceLocation icon, String name, int nameColor,
            int dotColor, @Nullable String rightTag, int rightColor) implements Block {
        @Override
        public int height() {
            return 21;
        }
    }

    private record LiveStatusBlock(ResourceLocation runeId) implements Block {
        @Override
        public int height() {
            return 24;
        }
    }

    private final Host host;
    private Rect bounds = new Rect(0, 0, 0, 0);
    private boolean enabled = true;
    private boolean overlay;
    private boolean storeMode;
    @Nullable
    private ResourceLocation selectionId;
    @Nullable
    private RuneDefinition runeDef;

    private RuneMenuButton closeButton;
    private RuneMenuButton primaryButton;
    @Nullable
    private RuneMenuButton secondaryButton;

    private static final Component SURGE_TITLE = Component.translatable("gui.skylla.inspector.surge");
    private static final Component STANCE_TITLE = Component.translatable("gui.skylla.inspector.stance");
    private static final Component STACKS_TITLE = Component.translatable("gui.skylla.inspector.stacks");
    private static final Component BANK_TITLE = Component.translatable("gui.skylla.inspector.bank");
    private static final Component COOLDOWN_TITLE = Component.translatable("gui.skylla.inspector.cooldown");

    private static final Component LBL_FOCUS = Component.translatable("gui.skylla.inspector.focus");
    private static final Component LBL_SYNCING = Component.translatable("gui.skylla.syncing");
    private static final Component LBL_FOCUS_BRANCH = Component.translatable("gui.skylla.inspector.focus_branch");
    private static final Component LBL_DISABLED = Component.translatable("gui.skylla.status.disabled");
    private static final Component LBL_ALWAYS_ACTIVE = Component.translatable("gui.skylla.status.always_active");
    private static final Component LBL_DEACTIVATE = Component.translatable("gui.skylla.action.deactivate");
    private static final Component LBL_ACTIVATE = Component.translatable("gui.skylla.action.activate");
    private static final Component LBL_UNDISCOVERED = Component.translatable("gui.skylla.status.undiscovered");
    private static final Component LBL_STORE_DISABLED = Component.translatable("gui.skylla.store.disabled");
    private static final Component LBL_OWNED = Component.translatable("gui.skylla.store.owned");
    private static final Component LBL_SUPERSEDED = Component.translatable("gui.skylla.store.superseded");
    private static final Component LBL_UNAVAILABLE = Component.translatable("gui.skylla.store.unavailable");
    private static final Component LBL_NOT_OWNED = Component.translatable("gui.skylla.status.not_owned");
    private static final Component LBL_VIEW_IN_STORE = Component.translatable("gui.skylla.inspector.view_in_store");
    private static final Component LBL_CLAIM_FREE = Component.translatable("gui.skylla.store.claim_free");

    private List<Block> blocks = List.of();
    private final List<Integer> blockY = new ArrayList<>();
    private double scroll;
    private double scrollTarget;
    private double maxScroll;
    private final UiAnimMath.Spring openSpring = new UiAnimMath.Spring(0.0F);
    private final UiAnimMath.Spring switchSpring = new UiAnimMath.Spring(0.0F);
    private float liveBarFraction;
    @Nullable
    private ResourceLocation liveBarRuneId;
    private int accentArgb = RuneTheme.ACCENT_PURPLE;
    private int contentTop;
    private int contentBottom;
    private int contentW;

    private long builtRevision = Long.MIN_VALUE;
    @Nullable
    private ClientEconomySnapshot builtEconomy;
    @Nullable
    private ResourceLocation builtSelection;
    private int builtWidth = -1;
    private boolean builtStoreMode;

    // Action-button memo: avoids recreating Components & invalidating RuneMenuButton text caches every frame.
    private long actionRevision = Long.MIN_VALUE;
    @Nullable
    private ClientEconomySnapshot actionEconomy;
    private long actionCoins = Long.MIN_VALUE;
    private boolean actionEnabled;
    private long needMorePrice = Long.MIN_VALUE;
    private long needMoreCoins = Long.MIN_VALUE;
    @Nullable
    private Component cachedNeedMore;
    private long buyForPrice = Long.MIN_VALUE;
    @Nullable
    private Component cachedBuyFor;

    public RuneInspectorPanel(final Host host) {
        this.host = host;
        closeButton = new RuneMenuButton(0, 0, 14, 14, Component.literal("×"),
                RuneTheme.ACCENT_PURPLE, () -> {
                    host.playUiClick(0.8F);
                    host.inspectorClose();
                }).tooltip(Component.translatable("gui.skylla.inspector.close"));
        primaryButton = new RuneMenuButton(0, 0, 40, 18, Component.empty(),
                RuneTheme.ACCENT_PURPLE, () -> host.inspectorPrimary(runeDef, storeMode));
        host.registerInspectorButton(closeButton);
        host.registerInspectorButton(primaryButton);
    }

    /** Reattaches cached buttons to the screen widget lists after a view rebuild or window resize. */
    public void reattach(final RuneMenuScreen screen) {
        screen.ensureViewWidget(closeButton);
        screen.ensureViewWidget(primaryButton);
        if (secondaryButton != null) {
            screen.ensureViewWidget(secondaryButton);
        }
    }

    public void setVisible(final boolean visible) {
        if (visible && !this.enabled) {
            openSpring.snap(0.0F);
        }
        this.enabled = visible;
        closeButton.visible = visible;
        primaryButton.visible = visible;
        if (secondaryButton != null) {
            secondaryButton.visible = visible;
        }
    }

    public void layout(
            final Rect newBounds,
            final boolean overlayMode,
            final boolean store,
            @Nullable final ResourceLocation selectedNodeId) {
        boolean wasEnabled = this.enabled;
        if (!java.util.Objects.equals(this.selectionId, selectedNodeId) && wasEnabled) {
            switchSpring.snap(1.0F);
            scrollTarget = 0.0D;
            scroll = 0.0D;
            liveBarRuneId = null;
        } else if (!wasEnabled) {
            openSpring.snap(0.0F);
        }
        this.enabled = true;
        this.bounds = newBounds;
        this.overlay = overlayMode;
        this.storeMode = store;
        this.selectionId = selectedNodeId;
        this.runeDef = resolveRune(selectedNodeId);
        int rgb = runeDef != null ? runeDef.accentColor()
                : selectionId != null && SkillTreeGraph.NEXUS_ID.equals(selectionId)
                ? RuneTheme.ACCENT_PURPLE
                : RuneTheme.BORDER_GLOW;
        accentArgb = RuneTheme.opaque(rgb);

        closeButton.setBounds(bounds.right() - 18, bounds.y() + 4, 14, 14);
        int actionH = 18;
        int pad = 8;
        int actionY = bounds.bottom() - pad - actionH;
        boolean hasSecondary = runeDef != null && (!storeMode
                || AscensionPreview.of(runeDef, ClientProfileCache.get(), ClientEconomyCache.get()) != null);
        if (hasSecondary) {
            if (secondaryButton == null) {
                secondaryButton = new RuneMenuButton(0, 0, 40, 14, Component.empty(),
                        RuneTheme.BORDER_GLOW, this::onSecondaryClicked).quietClick();
                secondaryButton.tooltip(() -> {
                    if (runeDef == null) {
                        return List.of();
                    }
                    ClientRuneSnapshot snap = ClientProfileCache.get();
                    AscensionPreview.Preview live = AscensionPreview.of(
                            runeDef, snap, ClientEconomyCache.get());
                    return live != null ? buildAscensionTooltip(live, snap) : List.of(LBL_FOCUS);
                });
                host.registerInspectorButton(secondaryButton);
            }
            secondaryButton.visible = true;
            int halfW = Math.max(20, (bounds.w() - pad * 2 - 4) / 2);
            primaryButton.setBounds(bounds.x() + pad, actionY, halfW, actionH);
            secondaryButton.setBounds(bounds.x() + pad + halfW + 4, actionY,
                    Math.max(20, bounds.w() - pad * 2 - halfW - 4), actionH);
        } else {
            if (secondaryButton != null) {
                secondaryButton.visible = false;
            }
            primaryButton.setBounds(bounds.x() + pad, actionY, Math.max(20, bounds.w() - pad * 2), actionH);
        }

        contentTop = bounds.y() + 20;
        contentBottom = actionY - 5;
        contentW = Math.max(24, bounds.w() - pad * 2);
        rebuildIfNeeded();
    }

    @Nullable
    private static RuneDefinition resolveRune(@Nullable final ResourceLocation id) {
        return id == null ? null : RuneRegistry.get(id).orElse(null);
    }

    public boolean isShowingRune(@Nullable final ResourceLocation id) {
        return id != null && id.equals(selectionId);
    }

    private void rebuildIfNeeded() {
        ClientRuneSnapshot profile = ClientProfileCache.get();
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        if (profile.revision() == builtRevision && economy == builtEconomy
                && java.util.Objects.equals(selectionId, builtSelection)
                && contentW == builtWidth && storeMode == builtStoreMode) {
            updateActionButtons(profile, economy);
            return;
        }
        builtRevision = profile.revision();
        builtEconomy = economy;
        builtSelection = selectionId;
        builtWidth = contentW;
        builtStoreMode = storeMode;
        actionRevision = Long.MIN_VALUE;
        actionEconomy = null;

        List<Block> next = new ArrayList<>();
        Font font = host.uiFont();
        RuneUiStateCache states = host.uiState();
        if (profile.revision() < 0L) {
            addText(next, font, Component.translatable("gui.skylla.syncing"), RuneTheme.TEXT_MUTED, 4);
        } else if (runeDef != null) {
            buildRuneBlocks(next, font, runeDef, profile, economy, states);
        } else if (selectionId != null && SkillTreeGraph.NEXUS_ID.equals(selectionId)) {
            buildNexusBlocks(next, font, profile, economy);
        } else if (selectionId != null && selectionId.getPath().startsWith("tree/category/")) {
            ResourceLocation catId = PlatformCompat.id(
                    selectionId.getNamespace(), selectionId.getPath().substring("tree/category/".length()));
            RuneCategories.get(catId).ifPresent(cat -> buildCategoryBlocks(next, font, cat, profile, economy, states));
        } else {
            addText(next, font, Component.translatable("gui.skylla.tree.inspector_prompt"),
                    RuneTheme.TEXT_MUTED, 4);
        }

        blocks = List.copyOf(next);
        blockY.clear();
        int y = 0;
        for (Block b : blocks) {
            blockY.add(y);
            y += b.height();
        }
        maxScroll = Math.max(0.0D, y - (contentBottom - contentTop));
        scrollTarget = Mth.clamp(scrollTarget, 0.0D, maxScroll);
        scroll = Mth.clamp(scroll, 0.0D, maxScroll);
        updateActionButtons(profile, economy);
    }

    private void addText(
            final List<Block> out, final Font font, final Component text, final int color, final int gap) {
        out.add(new TextBlock(GuiDraw.wrapCached(font, text, contentW), color, gap));
    }

    private void buildRuneBlocks(
            final List<Block> out,
            final Font font,
            final RuneDefinition def,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy,
            final RuneUiStateCache states) {
        RuneUiStateCache.RuneVisual vis = states.get(def.id());
        boolean revealed = storeMode || (vis != null && vis.discovered());
        boolean owned = vis != null && vis.owned();
        boolean active = vis != null && vis.active();
        boolean disabled = vis != null && vis.disabled();

        int stateBadge = disabled ? RuneTheme.STATUS_LOCKED
                : active ? RuneTheme.STATUS_ACTIVE
                : owned ? RuneTheme.STATUS_OWNED
                : revealed ? RuneTheme.STATUS_DISCOVERED : RuneTheme.STATUS_LOCKED;
        out.add(new HeaderBlock(
                revealed && vis != null ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON,
                false,
                revealed ? Component.translatable(def.translationKey()).getString() : "???",
                revealed ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED,
                revealed ? Component.translatable(def.rarity().translationKey()).getString() : "???",
                revealed ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_MUTED,
                Component.translatable(def.category().translationKey()).getString(),
                stateBadge, stateBadge));

        Component stateLine = Component.translatable(!revealed ? "gui.skylla.status.undiscovered"
                : disabled ? "gui.skylla.status.disabled"
                : active ? "state.skylla.active"
                : owned ? "state.skylla.inactive" : "state.skylla.discovered_only");
        addText(out, font, stateLine, stateBadge, 5);

        if (!revealed) {
            addText(out, font, Component.translatable("rune.skylla.unknown.desc"), RuneTheme.TEXT_SECONDARY, 5);
            String hintKey = economy.synced()
                    ? economy.discoveryHintKey(def.id(), def.defaultDiscoveryHintKey())
                    : def.defaultDiscoveryHintKey();
            addText(out, font, Component.translatable("gui.skylla.discovery_hint",
                    Component.translatable(hintKey)).withStyle(ChatFormatting.ITALIC), RuneTheme.TEXT_MUTED, 5);
            if (economy.synced() && economy.isPurchasable(def.id())) {
                addText(out, font, Component.translatable("gui.skylla.tree.sealed_in_store"),
                        RuneTheme.COIN_GOLD, 4);
            }
            return;
        }

        AbilityTuning tuning = economy.displayTuning();

        var familyOpt = com.hardysaint.skylla.rune.RuneCatalog.familyOfRune(def.id());
        if (familyOpt.isPresent()) {
            var family = familyOpt.get();
            List<TierPip> pips = new ArrayList<>();
            for (RuneDefinition tierDef : RuneRegistry.byFamily(family.id())) {
                RuneUiStateCache.RuneVisual tv = states.get(tierDef.id());
                boolean tierRevealed = storeMode || (tv != null && tv.discovered());
                int pipColor = tv == null ? RuneTheme.TEXT_LOCKED
                        : tv.disabled() ? RuneTheme.STATUS_LOCKED
                        : tv.active() ? RuneTheme.STATUS_ACTIVE
                        : tv.owned() ? RuneTheme.opaque(tierDef.accentColor())
                        : tierRevealed ? RuneTheme.opaque(tierDef.rarity().accentColor())
                        : RuneTheme.STATUS_LOCKED;
                pips.add(new TierPip(tierDef.id(), tierDef.romanLevel(), pipColor,
                        tierDef.id().equals(def.id()), tierRevealed));
            }
            String familyTitle = Component.translatable("gui.skylla.inspector.lineage",
                    Component.translatable(family.familyNameKey())).getString();
            out.add(new LevelTrackBlock(familyTitle, List.copyOf(pips),
                    LevelTrackBlock.cellWidthFor(contentW, pips.size())));
        }

        addText(out, font, Component.translatable(def.descriptionKey()), RuneTheme.TEXT_PRIMARY, 6);
        if (def.ability() != null) {
            addText(out, font, Component.translatable("gui.skylla.inspector.stats_header"),
                    RuneTheme.ACCENT_PURPLE, 2);
            for (Component stat : def.ability().statLines(tuning)) {
                addText(out, font, Component.literal("▸ ").withStyle(ChatFormatting.DARK_GRAY)
                        .append(stat), RuneTheme.STATUS_ACTIVE, 2);
            }
            if (def.ability().isOffensive()) {
                addText(out, font, Component.translatable(def.ability().allowsProjectiles(tuning)
                        ? "gui.skylla.projectiles.yes" : "gui.skylla.projectiles.no"), RuneTheme.TEXT_MUTED, 4);
            }
        }

        if (familyOpt.isPresent()
                && familyOpt.get().mechanic().liveKind() != com.hardysaint.skylla.rune.RuneMechanic.LiveKind.NONE
                && (active || owned)) {
            out.add(new LiveStatusBlock(def.id()));
        }

        // Preview the next tier's power once revealed (unlocking tier N reveals tier N+1).
        if (def.level() < com.hardysaint.skylla.rune.RuneLevelSpec.MAX_LEVEL) {
            ResourceLocation nextId = com.hardysaint.skylla.rune.RuneCatalog.runeId(def.familyId(), def.level() + 1);
            RuneDefinition nextDef = RuneRegistry.get(nextId).orElse(null);
            RuneUiStateCache.RuneVisual nextVis = states.get(nextId);
            boolean nextRevealed = nextDef != null && nextDef.ability() != null
                    && (storeMode || (nextVis != null && nextVis.discovered()));
            if (nextRevealed) {
                List<Component> nextStats = nextDef.ability().statLines(tuning);
                if (!nextStats.isEmpty()) {
                    addText(out, font, Component.translatable("gui.skylla.inspector.next_tier",
                            Component.translatable(nextDef.translationKey()), nextStats.get(0))
                            .withStyle(ChatFormatting.ITALIC), RuneTheme.ACCENT_PURPLE, 5);
                }
            }
        }

        AscensionPreview.Preview ascend = AscensionPreview.of(def, profile, economy);
        if (ascend != null) {
            RuneDefinition target = ascend.target();
            AscensionMath.Quote q = ascend.quote();
            int targetCol = RuneTheme.opaque(target.rarity().accentColor());
            addText(out, font, Component.translatable("gui.skylla.ascend.header",
                    Component.translatable(target.translationKey())).withStyle(ChatFormatting.BOLD), targetCol, 2);
            if (q.status() == AscensionMath.Status.ALREADY_OWNED
                    || q.status() == AscensionMath.Status.HIGHER_TIER_OWNED) {
                addText(out, font, Component.translatable("gui.skylla.ascend.complete",
                        target.romanLevel()), RuneTheme.STATUS_ACTIVE, 5);
            } else {
                double resFrac = q.resonanceCost() > 0L
                        ? Math.min(1.0D, profile.resonance() / (double) q.resonanceCost()) : 1.0D;
                out.add(new BarBlock(ClientLang.tr("gui.skylla.resonance.short"),
                        q.resonanceCost() + " / " + CoinFormat.compact(profile.resonance()), resFrac,
                        q.missingResonance() > 0L ? RuneTheme.DANGER : RuneTheme.RESONANCE_AQUA, null));
                double coinFrac = q.coinCost() > 0L
                        ? Math.min(1.0D, profile.runicCoins() / (double) q.coinCost()) : 1.0D;
                out.add(new BarBlock(ClientLang.tr("gui.skylla.coins.short"),
                        CoinFormat.compact(q.coinCost()), coinFrac,
                        q.missingCoins() > 0L ? RuneTheme.DANGER : RuneTheme.COIN_GOLD, null));
                addText(out, font, Component.translatable("gui.skylla.ascend.keep_prereq"),
                        RuneTheme.TEXT_MUTED, 2);
                Component targetName = Component.translatable(target.translationKey())
                        .withStyle(target.rarity().chatFormatting());
                addText(out, font, com.hardysaint.skylla.rune.ascension.AscensionService.describe(
                        target, q, targetName),
                        q.canAscend() ? RuneTheme.STATUS_ACTIVE : RuneTheme.WARNING, 5);
            }
        } else if (def.level() >= RuneLevelSpec.MAX_LEVEL) {
            addText(out, font, Component.translatable("gui.skylla.ascend.apex")
                    .withStyle(ChatFormatting.ITALIC), RuneTheme.ACCENT_ETERNAL, 5);
        }

        if (!owned && profile.ownsEqualOrHigherTier(def.id())) {
            addText(out, font, Component.translatable("message.skylla.store.higher_tier_owned",
                    Component.translatable(def.translationKey())), RuneTheme.STATUS_OWNED, 4);
        } else if (!owned) {
            var listing = economy.listing(def.id()).orElse(null);
            if (listing != null && listing.purchasable() && economy.storeEnabled()) {
                addText(out, font, listing.price() == 0L
                        ? Component.translatable("gui.skylla.store.free")
                        : Component.translatable("gui.skylla.store.price_line", CoinFormat.exact(listing.price())),
                        RuneTheme.COIN_GOLD, 2);
                if (profile.runicCoins() >= listing.price()) {
                    addText(out, font, Component.translatable("gui.skylla.store.balance_after",
                            CoinFormat.exact(profile.runicCoins() - listing.price())), RuneTheme.TEXT_SECONDARY, 5);
                } else {
                    addText(out, font, Component.translatable("gui.skylla.store.missing",
                            CoinFormat.exact(listing.price() - profile.runicCoins())), RuneTheme.DANGER, 5);
                }
            }
            if (!storeMode) {
                String hintKey = economy.synced()
                        ? economy.discoveryHintKey(def.id(), def.defaultDiscoveryHintKey())
                        : def.defaultDiscoveryHintKey();
                addText(out, font, Component.translatable("gui.skylla.discovery_hint",
                        Component.translatable(hintKey)).withStyle(ChatFormatting.ITALIC), RuneTheme.TEXT_MUTED, 5);
            }
        }

        addText(out, font, Component.translatable(def.loreKey())
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), RuneTheme.TEXT_MUTED, 2);
    }

    private void buildNexusBlocks(
            final List<Block> out,
            final Font font,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy) {
        int total = Math.max(1, RuneRegistry.size());
        out.add(new HeaderBlock(null, true,
                Component.translatable("gui.skylla.tree.nexus").getString(),
                RuneTheme.ACCENT_PURPLE,
                Component.translatable("gui.skylla.tree.nexus.sub").getString(),
                RuneTheme.TEXT_SECONDARY,
                Component.translatable("gui.skylla.collection_progress",
                        profile.ownedRunes().size(), total, profile.activeRunes().size()).getString(),
                RuneTheme.STATUS_ACTIVE, RuneTheme.ACCENT_PURPLE));

        out.add(new BarBlock(Component.translatable("gui.skylla.inspector.owned").getString(),
                profile.ownedRunes().size() + "/" + total,
                profile.ownedRunes().size() / (double) total, RuneTheme.STATUS_OWNED, null));
        int discovered = profile.discoveredRunes().size();
        out.add(new BarBlock(Component.translatable("gui.skylla.inspector.discovered").getString(),
                discovered + "/" + total, discovered / (double) total, RuneTheme.STATUS_DISCOVERED, null));
        double activeFrac = economy.requireActivation()
                ? Math.min(1.0D, profile.activeRunes().size() / (double) total)
                : profile.ownedRunes().size() / (double) total;
        out.add(new BarBlock(Component.translatable("gui.skylla.inspector.active").getString(),
                String.valueOf(profile.activeRunes().size()), activeFrac, RuneTheme.STATUS_ACTIVE, null));

        addText(out, font, Component.translatable("gui.skylla.tooltip.coins",
                CoinFormat.exact(profile.runicCoins())), RuneTheme.COIN_GOLD, 2);
        addText(out, font, Component.translatable("gui.skylla.tooltip.coins_earned",
                CoinFormat.exact(profile.totalCoinsEarned())), RuneTheme.TEXT_SECONDARY, 2);
        addText(out, font, Component.translatable("gui.skylla.tooltip.coins_spent",
                CoinFormat.exact(profile.totalCoinsSpent())), RuneTheme.TEXT_SECONDARY, 6);
        addText(out, font, Component.translatable("gui.skylla.tooltip.resonance",
                CoinFormat.exact(profile.resonance())).withStyle(ChatFormatting.BOLD),
                RuneTheme.RESONANCE_AQUA, 2);
        addText(out, font, Component.translatable("gui.skylla.tooltip.resonance_hint"),
                RuneTheme.TEXT_MUTED, 6);
        int keystonesOwned = 0;
        int keystonesTotal = 0;
        for (RuneDefinition def : RuneRegistry.all()) {
            if (def.rarity().isKeystone()) {
                keystonesTotal++;
                if (profile.isOwned(def.id())) keystonesOwned++;
            }
        }
        if (keystonesTotal > 0) {
            out.add(new BarBlock(ClientLang.tr("gui.skylla.inspector.keystones"),
                    keystonesOwned + "/" + keystonesTotal, keystonesOwned / (double) keystonesTotal,
                    RuneTheme.ACCENT_RELIC, null));
        }

        addText(out, font, Component.translatable("gui.skylla.inspector.branches"), RuneTheme.ACCENT_PURPLE, 3);
        for (RuneCategory cat : RuneCategories.all()) {
            List<RuneDefinition> branch = RuneRegistry.byCategory(cat.id());
            if (branch.isEmpty()) {
                continue;
            }
            long owned = branch.stream().filter(d -> profile.isOwned(d.id())).count();
            out.add(new BarBlock(Component.translatable(cat.translationKey()).getString(),
                    owned + "/" + branch.size(), owned / (double) branch.size(),
                    RuneTheme.opaque(cat.accentColor()), SkillTreeGraph.hubId(cat.id())));
        }
    }

    private void buildCategoryBlocks(
            final List<Block> out,
            final Font font,
            final RuneCategory cat,
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy,
            final RuneUiStateCache states) {
        List<RuneDefinition> branch = RuneRegistry.byCategory(cat.id());
        long owned = branch.stream().filter(d -> profile.isOwned(d.id())).count();
        ResourceLocation emblem = RuneTheme.categoryIcon(cat.id());
        boolean hasEmblem = RuneIconAtlas.contains(emblem)
                || Minecraft.getInstance().getResourceManager().getResource(emblem).isPresent();
        out.add(new HeaderBlock(hasEmblem ? emblem : null, false,
                Component.translatable(cat.translationKey()).getString(),
                RuneTheme.opaque(cat.accentColor()),
                Component.translatable("gui.skylla.inspector.branch_progress", owned, branch.size()).getString(),
                RuneTheme.TEXT_SECONDARY,
                "",
                RuneTheme.opaque(cat.accentColor()), RuneTheme.opaque(cat.accentColor())));
        addText(out, font, Component.translatable(cat.descriptionKey()), RuneTheme.TEXT_SECONDARY, 6);
        out.add(new BarBlock(Component.translatable("gui.skylla.inspector.owned").getString(),
                owned + "/" + branch.size(), owned / (double) Math.max(1, branch.size()),
                RuneTheme.opaque(cat.accentColor()), null));
        addText(out, font, Component.empty(), RuneTheme.TEXT_MUTED, 2);
        for (RuneDefinition def : branch) {
            RuneUiStateCache.RuneVisual vis = states.get(def.id());
            boolean discovered = vis != null && vis.discovered();
            String right = vis != null && vis.active()
                    ? Component.translatable("state.skylla.active").getString()
                    : vis != null && vis.owned() ? "✔" : null;
            out.add(new RuneRowBlock(
                    def.id(),
                    discovered && vis != null ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON,
                    discovered ? Component.translatable(def.translationKey()).getString() : "???",
                    discovered ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED,
                    vis != null ? vis.statusColor() : RuneTheme.STATUS_LOCKED,
                    right,
                    vis != null && vis.active() ? RuneTheme.STATUS_ACTIVE : RuneTheme.STATUS_OWNED));
        }
    }

    private void updateActionButtons(final ClientRuneSnapshot profile, final ClientEconomySnapshot economy) {
        long rev = profile.revision();
        long coins = profile.runicCoins();
        if (rev == actionRevision && economy == actionEconomy && coins == actionCoins && enabled == actionEnabled) {
            return;
        }
        actionRevision = rev;
        actionEconomy = economy;
        actionCoins = coins;
        actionEnabled = enabled;

        if (!enabled) {
            closeButton.visible = false;
            primaryButton.visible = false;
            if (secondaryButton != null) {
                secondaryButton.visible = false;
            }
            return;
        }
        primaryButton.active = false;
        primaryButton.visible = runeDef != null || selectionId != null;
        boolean buying = runeDef != null && !profile.isOwned(runeDef.id());
        primaryButton.setAccent(buying ? RuneTheme.COIN_GOLD
                : runeDef != null && profile.isExplicitlyActive(runeDef.id()) ? RuneTheme.DANGER : RuneTheme.ACCENT_PURPLE);

        AscensionPreview.Preview ascend = runeDef == null ? null
                : AscensionPreview.of(runeDef, profile, economy);
        if (secondaryButton != null && secondaryButton.visible) {
            if (ascend != null) {
                AscensionMath.Quote q = ascend.quote();
                int accent = ascend.target().rarity() == RuneRarity.TRANSCENDENT
                        ? RuneTheme.ACCENT_TRANSCENDENT : RuneTheme.ACCENT_RELIC;
                secondaryButton.setAccent(accent);
                secondaryButton.setMessage(Component.translatable("gui.skylla.ascend.button_short",
                        ascend.target().romanLevel()));
                secondaryButton.active = q.canAscend();
            } else {
                secondaryButton.setAccent(RuneTheme.BORDER_GLOW);
                secondaryButton.active = true;
                secondaryButton.setMessage(LBL_FOCUS);
            }
        }

        if (rev < 0L) {
            setPrimaryLabel(LBL_SYNCING);
            return;
        }
        if (runeDef == null) {
            setPrimaryLabel(LBL_FOCUS_BRANCH);
            primaryButton.active = selectionId != null;
            return;
        }

        RuneUiStateCache.RuneVisual vis = host.uiState().get(runeDef.id());
        boolean owned = profile.isOwned(runeDef.id());
        boolean disabled = vis != null && vis.disabled();

        if (owned && !storeMode) {
            if (disabled) {
                setPrimaryLabel(LBL_DISABLED);
            } else if (!economy.requireActivation()) {
                setPrimaryLabel(LBL_ALWAYS_ACTIVE);
            } else if (profile.isExplicitlyActive(runeDef.id())) {
                setPrimaryLabel(LBL_DEACTIVATE);
                primaryButton.active = true;
            } else {
                setPrimaryLabel(LBL_ACTIVATE);
                primaryButton.active = true;
            }
            return;
        }

        if (!economy.synced()) {
            setPrimaryLabel(LBL_SYNCING);
        } else if (!economy.storeEnabled()) {
            setPrimaryLabel(!profile.isDiscovered(runeDef.id()) && !storeMode
                    ? LBL_UNDISCOVERED : LBL_STORE_DISABLED);
        } else if (owned) {
            setPrimaryLabel(LBL_OWNED);
        } else if (profile.ownsEqualOrHigherTier(runeDef.id())) {
            setPrimaryLabel(LBL_SUPERSEDED);
        } else if (storeMode && disabled) {
            setPrimaryLabel(LBL_DISABLED);
        } else {
            var listing = economy.listingOrNull(runeDef.id());
            if (listing == null || !listing.purchasable()) {
                setPrimaryLabel(storeMode ? LBL_UNAVAILABLE : LBL_NOT_OWNED);
            } else if (!listing.enabled()) {
                setPrimaryLabel(LBL_DISABLED);
            } else if (!storeMode && !profile.isDiscovered(runeDef.id())) {
                // Spoiler-safe: inspect full name & stats in the Store before buying an undiscovered rune.
                setPrimaryLabel(LBL_VIEW_IN_STORE);
                primaryButton.active = true;
            } else if (coins < listing.price()) {
                long price = listing.price();
                if (cachedNeedMore == null || needMorePrice != price || needMoreCoins != coins) {
                    needMorePrice = price;
                    needMoreCoins = coins;
                    cachedNeedMore = Component.translatable("gui.skylla.store.need_more",
                            CoinFormat.compact(price - coins));
                }
                setPrimaryLabel(cachedNeedMore);
            } else {
                long price = listing.price();
                if (price == 0L) {
                    setPrimaryLabel(LBL_CLAIM_FREE);
                } else {
                    if (cachedBuyFor == null || buyForPrice != price) {
                        buyForPrice = price;
                        cachedBuyFor = Component.translatable("gui.skylla.store.buy_for", CoinFormat.exact(price));
                    }
                    setPrimaryLabel(cachedBuyFor);
                }
                primaryButton.active = true;
            }
        }
    }

    private void onSecondaryClicked() {
        if (runeDef == null) {
            return;
        }
        AscensionPreview.Preview ascend = AscensionPreview.of(
                runeDef, ClientProfileCache.get(), ClientEconomyCache.get());
        if (ascend != null) {
            host.inspectorAscend(runeDef, storeMode);
        } else {
            host.inspectorSecondary(runeDef, storeMode);
        }
    }

    private static List<Component> buildAscensionTooltip(
            final AscensionPreview.Preview ascend, final ClientRuneSnapshot profile) {
        AscensionMath.Quote q = ascend.quote();
        RuneDefinition target = ascend.target();
        Component targetName = Component.translatable(target.translationKey())
                .withStyle(target.rarity().chatFormatting(), ChatFormatting.BOLD);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.skylla.ascend.tip_title", targetName)
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("gui.skylla.ascend.cost_res",
                q.resonanceCost(), profile.resonance()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("gui.skylla.ascend.cost_coins",
                CoinFormat.exact(q.coinCost()), CoinFormat.exact(profile.runicCoins()))
                .withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("gui.skylla.ascend.keep_prereq").withStyle(ChatFormatting.DARK_GRAY));
        lines.add(com.hardysaint.skylla.rune.ascension.AscensionService.describe(target, q, targetName)
                .copy().withStyle(q.canAscend() ? ChatFormatting.GREEN : ChatFormatting.RED));
        return List.copyOf(lines);
    }

    private void setPrimaryLabel(final Component label) {
        if (primaryButton.getMessage() != label) {
            primaryButton.setMessage(label);
        }
    }

    public void render(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (!enabled || bounds.isEmpty()) {
            return;
        }
        rebuildIfNeeded();
        double dt = UiClock.dt();
        boolean reduced = SkyllaClientConfig.reducedMotion();
        float openT = openSpring.step(1.0F, 14.0F, dt);
        float switchT = switchSpring.step(0.0F, 16.0F, dt);
        scroll = reduced ? scrollTarget : UiAnimMath.damp((float) scroll, (float) scrollTarget, 22.0F, dt);
        if (Math.abs(scrollTarget - scroll) < 0.05D) {
            scroll = scrollTarget;
        }
        float slideY = reduced ? 0.0F : (1.0F - UiAnimMath.easeOutCubic(openT)) * 8.0F
                + UiAnimMath.easeOutCubic(switchT) * 5.0F;
        int contentAlpha = Math.round(255.0F * openT * (1.0F - 0.65F * switchT));

        if (overlay) {
            GuiDraw.rect(g, bounds.x() - 4, bounds.y() - 4, bounds.right() + 4, bounds.bottom() + 4,
                    RuneTheme.scaleAlpha(0x6605040A, openT));
        }
        RuneTheme.drawPanel(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(),
                RuneTheme.PANEL_BG, RuneTheme.mixRgb(RuneTheme.BORDER_MID, accentArgb, 0.35F));
        GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 1, bounds.right() - 1, bounds.y() + 18, RuneTheme.surface(RuneTheme.HEADER_BG));
        GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 18, bounds.right() - 1, bounds.y() + 19, RuneTheme.DIVIDER);
        // Accent hairline grows across the header divider as the inspector opens / switches selection.
        float accentW = (bounds.w() - 2) * (0.35F + 0.65F * (1.0F - switchT));
        GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 18, bounds.x() + 1 + accentW, bounds.y() + 19,
                RuneTheme.withAlpha(accentArgb, 210));

        Component headerKey = Component.translatable(runeDef != null
                ? (storeMode ? "gui.skylla.inspector.title_store" : "gui.skylla.inspector.title_rune")
                : selectionId != null && SkillTreeGraph.NEXUS_ID.equals(selectionId)
                ? "gui.skylla.inspector.title_nexus" : "gui.skylla.inspector.title_branch");
        GuiDraw.drawTrimmed(g, host.uiFont(), headerKey, bounds.x() + 8, bounds.y() + 6,
                bounds.w() - 30, RuneTheme.TEXT_SECONDARY);

        Font font = host.uiFont();
        int clipX = bounds.x() + 1;
        int clipW = bounds.w() - 2;
        GuiDraw.withScissor(g, clipX, contentTop, clipX + clipW, contentBottom, () -> {
            g.pose().pushPose();
            g.pose().translate(0.0F, slideY, 0.0F);
            try {
                int baseX = bounds.x() + 8;
                for (int i = 0; i < blocks.size(); i++) {
                    Block block = blocks.get(i);
                    float y = contentTop + blockY.get(i) - (float) scroll;
                    if (y + block.height() <= contentTop - 2 || y >= contentBottom + 2) {
                        continue;
                    }
                    renderBlock(g, font, block, baseX, Math.round(y), contentW, mouseX, mouseY, contentAlpha);
                }
            } finally {
                g.pose().popPose();
            }
        });

        if (maxScroll > 0.0D && contentBottom > contentTop) {
            int barX = bounds.right() - 4;
            int trackH = contentBottom - contentTop;
            GuiDraw.rect(g, barX, contentTop, barX + 2, contentBottom, RuneTheme.DIVIDER);
            int contentH = (int) Math.round(maxScroll + trackH);
            int thumbH = Math.max(12, (int) ((long) trackH * trackH / Math.max(1, contentH)));
            int travel = Math.max(1, trackH - thumbH);
            int thumbY = contentTop + (int) Math.round((scroll / maxScroll) * travel);
            GuiDraw.rect(g, barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }
    }

    private void renderBlock(
            final GuiGraphics g,
            final Font font,
            final Block block,
            final int x,
            final int y,
            final int w,
            final int mouseX,
            final int mouseY,
            final int alpha) {
        float af = alpha / 255.0F;
        if (block instanceof TextBlock tb) {
            int cy = y;
            int col = RuneTheme.scaleAlpha(tb.color(), af);
            for (FormattedCharSequence line : tb.lines()) {
                g.drawString(font, line, x, cy, col, false);
                cy += 11;
            }
        } else if (block instanceof HeaderBlock hb) {
            GuiDraw.rect(g, x, y, x + 38, y + 38, RuneTheme.scaleAlpha(RuneTheme.PANEL_INNER, af));
            GuiDraw.outline(g, x, y, 38, 38, RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, af));
            if (hb.customNexus()) {
                GuiDraw.sprite(g, RuneTheme.TEX_NEXUS_SIGIL, x + 3, y + 3, 32, 32, 64, 64,
                        RuneTheme.scaleAlpha(0xFFFFFFFF, af));
            } else if (hb.icon() != null) {
                RuneIconAtlas.drawTinted(g, hb.icon(), x + 3, y + 3, 32.0F, RuneTheme.scaleAlpha(0xFFFFFFFF, af));
            } else {
                GuiDraw.octagonOutline(g, x + 19, y + 19, 13.0F, 2.0F, RuneTheme.scaleAlpha(hb.badgeColor(), af));
            }
            int tx = x + 43;
            int tw = Math.max(10, w - 43);
            GuiDraw.drawTrimmed(g, font, hb.titleComponent(), tx, y + 2, tw,
                    RuneTheme.scaleAlpha(hb.titleColor(), af));
            GuiDraw.drawTrimmed(g, font, hb.line2(), tx, y + 14, tw, RuneTheme.scaleAlpha(hb.line2Color(), af), false);
            if (!hb.line3().isEmpty()) {
                GuiDraw.drawTrimmed(g, font, hb.line3(), tx, y + 25, tw,
                        RuneTheme.scaleAlpha(RuneTheme.TEXT_MUTED, af), false);
            }
            GuiDraw.rect(g, x, y + 42, x + w, y + 43, RuneTheme.scaleAlpha(RuneTheme.DIVIDER, af));
            GuiDraw.rect(g, x, y + 42, x + 3, y + 43, RuneTheme.scaleAlpha(hb.badgeColor(), af));
        } else if (block instanceof BarBlock bb) {
            boolean hover = bb.navId() != null && GuiDraw.inside(mouseX, mouseY, x, y, w, 20);
            if (hover) {
                GuiDraw.rect(g, x - 2, y, x + w + 2, y + 20, RuneTheme.scaleAlpha(RuneTheme.ROW_HOVER, af));
            }
            GuiDraw.drawTrimmed(g, font, bb.label(), x, y + 1, w - 34,
                    RuneTheme.scaleAlpha(RuneTheme.TEXT_SECONDARY, af), false);
            String val = bb.value();
            int col = RuneTheme.scaleAlpha(bb.color(), af);
            g.drawString(font, val, x + w - font.width(val), y + 1, col, false);
            GuiDraw.progressBarF(g, x, y + 13, w, 4, bb.fraction() * openSpring.value(), col,
                    RuneTheme.scaleAlpha(RuneTheme.PANEL_INNER, af));
        } else if (block instanceof RuneRowBlock rb) {
            boolean hover = GuiDraw.inside(mouseX, mouseY, x, y, w, 20);
            GuiDraw.rect(g, x - 2, y, x + w + 2, y + 20,
                    RuneTheme.scaleAlpha(hover ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG, af));
            RuneIconAtlas.drawTinted(g, rb.icon(), x, y + 2, 16.0F, RuneTheme.scaleAlpha(0xFFFFFFFF, af));
            int rightW = rb.rightTag() != null ? font.width(rb.rightTag()) + 6 : 10;
            GuiDraw.drawTrimmed(g, font, rb.name(), x + 20, y + 6,
                    w - 20 - rightW, RuneTheme.scaleAlpha(rb.nameColor(), af), false);
            GuiDraw.rect(g, x + w - 6, y + 8, x + w - 2, y + 12, RuneTheme.scaleAlpha(rb.dotColor(), af));
            if (rb.rightTag() != null && w > 110) {
                g.drawString(font, rb.rightTag(), x + w - 10 - font.width(rb.rightTag()), y + 6,
                        RuneTheme.scaleAlpha(rb.rightColor(), af), false);
            }
        } else if (block instanceof LiveStatusBlock lb) {
            renderLiveStatus(g, font, lb.runeId(), x, y, w, af);
        } else if (block instanceof LevelTrackBlock lt) {
            g.drawString(font, lt.title(), x, y + 1, RuneTheme.scaleAlpha(RuneTheme.TEXT_MUTED, af), false);
            int pw = lt.pipWidth();
            int half = pw / 2;
            for (int i = 0; i < lt.tiers().size(); i++) {
                TierPip pip = lt.tiers().get(i);
                int cx = lt.centerX(x, i);
                int cy = y + 21;
                boolean hover = GuiDraw.inside(mouseX, mouseY, cx - half, cy - 9, pw, 18);
                boolean ascendedPip = i >= 5;
                if (ascendedPip && pip.revealed()) {
                    GuiDraw.rect(g, cx - half + 1, cy - 8, cx + half - 1, cy + 8,
                            RuneTheme.scaleAlpha(RuneTheme.withAlpha(pip.color(), 28), af));
                }
                GuiDraw.rect(g, cx - half, cy - 9, cx + half, cy + 9, RuneTheme.scaleAlpha(
                        pip.current() ? RuneTheme.ROW_SELECTED : hover ? RuneTheme.ROW_HOVER : RuneTheme.PANEL_INNER, af));
                GuiDraw.outline(g, cx - half, cy - 9, pw, 18, RuneTheme.scaleAlpha(
                        pip.current() ? RuneTheme.TEXT_PRIMARY : RuneTheme.withAlpha(pip.color(), 170), af));
                String token = pip.revealed() ? pip.roman() : "?";
                g.drawString(font, token, cx - font.width(token) / 2, cy - 4,
                        RuneTheme.scaleAlpha(pip.color(), af), false);
            }
        }
    }

    private void renderLiveStatus(
            final GuiGraphics g, final Font font, final ResourceLocation runeId,
            final int x, final int y, final int w, final float alphaScale) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        AbilityTuning tuning = economy.displayTuning();
        long now = mc.level.getGameTime();
        float pt = mc.isPaused() ? 0.0F : mc.getFrameTime();
        com.hardysaint.skylla.client.RuneLiveStatus.Entry entry = com.hardysaint.skylla.client.RuneLiveStatus.inspect(
                runeId, tuning, ClientRuneStatusCache.isSynced(), now, mc.player::getEffect,
                mc.player.getHealth(), mc.player.getMaxHealth());
        if (entry == null) {
            return;
        }
        Component title;
        String label;
        int col;
        double smoothRem = UiAnimMath.smoothRemainingTicks(entry.remainingTicks(), pt, mc.isPaused());
        if ((entry.kind() == com.hardysaint.skylla.client.RuneLiveStatus.Kind.STACKS
                || entry.kind() == com.hardysaint.skylla.client.RuneLiveStatus.Kind.BANK)
                && ClientRuneStatusCache.isSynced()) {
            double partial = ClientRuneStatusCache.gaugeWindowPartial(entry.familyId(),
                    now + (mc.isPaused() ? 0.0D : pt));
            smoothRem = entry.remainingTicks() > 0L ? partial : 0.0D;
        }
        switch (entry.kind()) {
            case STACKS -> {
                title = STACKS_TITLE;
                label = com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatStacks(
                        entry.value(), entry.maxValue(), false)
                        + (smoothRem > 0.0D ? " · " + HudStatusMath.formatSecondsContinuous(smoothRem) : "");
                col = entry.value() > 0 ? RuneTheme.ACCENT_TRANSCENDENT : RuneTheme.TEXT_MUTED;
            }
            case BANK -> {
                title = BANK_TITLE;
                label = com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatHearts(entry.value())
                        + (smoothRem > 0.0D ? " · " + HudStatusMath.formatSecondsContinuous(smoothRem) : "");
                col = RuneTheme.RESONANCE_AQUA;
            }
            case SURGE -> {
                title = SURGE_TITLE;
                label = entry.remainingTicks() > 0L ? HudStatusMath.formatSecondsContinuous(smoothRem) : ClientLang.tr("gui.skylla.inspector.surge_idle");
                col = 0xFFFF7A52;
            }
            case STANCE -> {
                title = STANCE_TITLE;
                label = entry.remainingTicks() > 0L ? ClientLang.tr("state.skylla.active") : ClientLang.tr("gui.skylla.inspector.surge_idle");
                col = entry.remainingTicks() > 0L ? 0xFFFF6B4A : RuneTheme.TEXT_MUTED;
            }
            default -> {
                title = COOLDOWN_TITLE;
                if (entry.kind() == com.hardysaint.skylla.client.RuneLiveStatus.Kind.COOLDOWN) {
                    double partialRem = ClientRuneStatusCache.remainingCooldownPartial(
                            entry.familyId(), now + (mc.isPaused() ? 0.0D : pt));
                    if (entry.remainingTicks() > 0L && partialRem > 0.0D) {
                        smoothRem = partialRem;
                    }
                }
                boolean liveReady = entry.ready()
                        || (entry.kind() == com.hardysaint.skylla.client.RuneLiveStatus.Kind.COOLDOWN && smoothRem <= 0.0D);
                label = liveReady ? ClientLang.tr("gui.skylla.hud.ready") : HudStatusMath.formatSecondsContinuous(smoothRem);
                col = liveReady ? RuneTheme.STATUS_ACTIVE : RuneTheme.COIN_GOLD;
            }
        }
        double targetFrac = entry.kind() == com.hardysaint.skylla.client.RuneLiveStatus.Kind.STANCE
                ? entry.fraction()
                : (entry.ready() || smoothRem <= 0.0D) && entry.kind() == com.hardysaint.skylla.client.RuneLiveStatus.Kind.COOLDOWN
                        ? 1.0D
                        : HudStatusMath.progressFractionContinuous(smoothRem, entry.totalTicks());
        if (entry.ready()) {
            targetFrac = 1.0D;
        }
        if (!runeId.equals(liveBarRuneId)) {
            liveBarRuneId = runeId;
            liveBarFraction = (float) targetFrac;
        } else {
            liveBarFraction = UiAnimMath.damp(liveBarFraction, (float) targetFrac, 30.0F, UiClock.rawDt());
        }
        int scaledCol = RuneTheme.scaleAlpha(col, alphaScale);
        g.drawString(font, title, x, y + 2, RuneTheme.scaleAlpha(RuneTheme.TEXT_MUTED, alphaScale), false);
        g.drawString(font, label, x + w - font.width(label), y + 2, scaledCol, false);
        GuiDraw.progressBarF(g, x, y + 14, w, 4, liveBarFraction, scaledCol,
                RuneTheme.scaleAlpha(RuneTheme.PANEL_INNER, alphaScale));
    }

    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (!enabled || !GuiDraw.inside(mouseX, mouseY, bounds.x(), contentTop, bounds.w(), contentBottom - contentTop)) {
            return false;
        }
        if (maxScroll > 0.0D) {
            scrollTarget = Mth.clamp(scrollTarget - delta * 16.0D, 0.0D, maxScroll);
            if (SkyllaClientConfig.reducedMotion()) {
                scroll = scrollTarget;
            }
        }
        return true;
    }

    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (!enabled || button != 0
                || !GuiDraw.inside(mouseX, mouseY, bounds.x(), contentTop, bounds.w(), contentBottom - contentTop)) {
            return false;
        }
        int baseX = bounds.x() + 8;
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            int y = contentTop + blockY.get(i) - (int) scroll;
            if (!GuiDraw.inside(mouseX, mouseY, baseX, y, contentW, block.height())) {
                continue;
            }
            if (block instanceof RuneRowBlock rb) {
                host.playUiClick(0.9F);
                host.inspectorNavigate(rb.runeId());
                return true;
            }
            if (block instanceof BarBlock bb && bb.navId() != null) {
                host.playUiClick(0.9F);
                host.inspectorNavigate(bb.navId());
                return true;
            }
            if (block instanceof LevelTrackBlock lt) {
                int pw = lt.pipWidth();
                int half = pw / 2;
                for (int t = 0; t < lt.tiers().size(); t++) {
                    int cx = lt.centerX(baseX, t);
                    if (GuiDraw.inside(mouseX, mouseY, cx - half, y + 12, pw, 18)) {
                        host.playUiClick(0.95F);
                        host.inspectorNavigate(lt.tiers().get(t).runeId());
                        return true;
                    }
                }
                return true;
            }
        }
        return GuiDraw.inside(mouseX, mouseY, bounds.x(), bounds.y(), bounds.w(), bounds.h());
    }

    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return enabled && bounds.contains(mouseX, mouseY);
    }

    @Nullable
    public SkillTreeNode.Kind selectionKind() {
        if (runeDef != null) {
            return SkillTreeNode.Kind.RUNE;
        }
        if (selectionId != null && SkillTreeGraph.NEXUS_ID.equals(selectionId)) {
            return SkillTreeNode.Kind.NEXUS;
        }
        return selectionId != null ? SkillTreeNode.Kind.CATEGORY : null;
    }
}
