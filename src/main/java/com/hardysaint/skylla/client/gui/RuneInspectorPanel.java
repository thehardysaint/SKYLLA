package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.ClientRuneStatusCache;
import com.hardysaint.skylla.client.HudStatusMath;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.ability.AbilityTuning;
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

    private record LevelTrackBlock(String title, List<TierPip> tiers) implements Block {
        static final int CELL_W = 28;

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
            String title,
            int titleColor,
            String line2,
            int line2Color,
            String line3,
            int statusBadge,
            int badgeColor) implements Block {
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

    private List<Block> blocks = List.of();
    private final List<Integer> blockY = new ArrayList<>();
    private double scroll;
    private double maxScroll;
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
        this.enabled = true;
        this.bounds = newBounds;
        this.overlay = overlayMode;
        this.storeMode = store;
        this.selectionId = selectedNodeId;
        this.runeDef = resolveRune(selectedNodeId);

        closeButton.setBounds(bounds.right() - 18, bounds.y() + 4, 14, 14);
        int actionH = 18;
        int pad = 8;
        int actionY = bounds.bottom() - pad - actionH;
        boolean hasSecondary = runeDef != null && !storeMode;
        if (hasSecondary) {
            if (secondaryButton == null) {
                secondaryButton = new RuneMenuButton(0, 0, 40, 14, Component.empty(),
                        RuneTheme.BORDER_GLOW, () -> host.inspectorSecondary(runeDef, storeMode)).quietClick();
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
            ResourceLocation catId = ResourceLocation.fromNamespaceAndPath(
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
            out.add(new LevelTrackBlock(familyTitle, List.copyOf(pips)));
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
        boolean hasEmblem = Minecraft.getInstance().getResourceManager().getResource(emblem).isPresent();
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
        if (!enabled) {
            closeButton.visible = false;
            primaryButton.visible = false;
            if (secondaryButton != null) {
                secondaryButton.visible = false;
            }
            return;
        }
        primaryButton.active = false;
        primaryButton.setMessage(Component.empty());
        primaryButton.visible = runeDef != null || selectionId != null;
        boolean buying = runeDef != null && !profile.isOwned(runeDef.id());
        primaryButton.setAccent(buying ? RuneTheme.COIN_GOLD
                : runeDef != null && profile.isExplicitlyActive(runeDef.id()) ? RuneTheme.DANGER : RuneTheme.ACCENT_PURPLE);

        if (secondaryButton != null && secondaryButton.visible) {
            secondaryButton.active = true;
            secondaryButton.setMessage(Component.translatable("gui.skylla.inspector.focus"));
        }

        if (profile.revision() < 0L) {
            primaryButton.setMessage(Component.translatable("gui.skylla.syncing"));
            return;
        }
        if (runeDef == null) {
            primaryButton.setMessage(Component.translatable("gui.skylla.inspector.focus_branch"));
            primaryButton.active = selectionId != null;
            return;
        }

        RuneUiStateCache.RuneVisual vis = host.uiState().get(runeDef.id());
        boolean owned = profile.isOwned(runeDef.id());
        boolean disabled = vis != null && vis.disabled();

        if (owned && !storeMode) {
            if (disabled) {
                primaryButton.setMessage(Component.translatable("gui.skylla.status.disabled"));
            } else if (!economy.requireActivation()) {
                primaryButton.setMessage(Component.translatable("gui.skylla.status.always_active"));
            } else if (profile.isExplicitlyActive(runeDef.id())) {
                primaryButton.setMessage(Component.translatable("gui.skylla.action.deactivate"));
                primaryButton.active = true;
            } else {
                primaryButton.setMessage(Component.translatable("gui.skylla.action.activate"));
                primaryButton.active = true;
            }
            return;
        }

        if (!economy.synced()) {
            primaryButton.setMessage(Component.translatable("gui.skylla.syncing"));
        } else if (!economy.storeEnabled()) {
            primaryButton.setMessage(Component.translatable(!profile.isDiscovered(runeDef.id()) && !storeMode
                    ? "gui.skylla.status.undiscovered" : "gui.skylla.store.disabled"));
        } else if (owned) {
            primaryButton.setMessage(Component.translatable("gui.skylla.store.owned"));
        } else if (profile.ownsEqualOrHigherTier(runeDef.id())) {
            primaryButton.setMessage(Component.translatable("gui.skylla.store.superseded"));
        } else if (storeMode && disabled) {
            primaryButton.setMessage(Component.translatable("gui.skylla.status.disabled"));
        } else {
            var listing = economy.listing(runeDef.id()).orElse(null);
            if (listing == null || !listing.purchasable()) {
                primaryButton.setMessage(Component.translatable(storeMode
                        ? "gui.skylla.store.unavailable" : "gui.skylla.status.not_owned"));
            } else if (!listing.enabled()) {
                primaryButton.setMessage(Component.translatable("gui.skylla.status.disabled"));
            } else if (!storeMode && !profile.isDiscovered(runeDef.id())) {
                // Spoiler-safe: inspect full name & stats in the Store before buying an undiscovered rune.
                primaryButton.setMessage(Component.translatable("gui.skylla.inspector.view_in_store"));
                primaryButton.active = true;
            } else if (profile.runicCoins() < listing.price()) {
                primaryButton.setMessage(Component.translatable("gui.skylla.store.need_more",
                        CoinFormat.compact(listing.price() - profile.runicCoins())));
            } else {
                primaryButton.setMessage(listing.price() == 0L
                        ? Component.translatable("gui.skylla.store.claim_free")
                        : Component.translatable("gui.skylla.store.buy_for", CoinFormat.exact(listing.price())));
                primaryButton.active = true;
            }
        }
    }

    public void render(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (!enabled || bounds.isEmpty()) {
            return;
        }
        rebuildIfNeeded();
        if (overlay) {
            g.fill(bounds.x() - 4, bounds.y() - 4, bounds.right() + 4, bounds.bottom() + 4, 0x6605040A);
        }
        RuneTheme.drawPanel(g, bounds.x(), bounds.y(), bounds.w(), bounds.h());
        g.fill(bounds.x() + 1, bounds.y() + 1, bounds.right() - 1, bounds.y() + 18, RuneTheme.HEADER_BG);
        g.fill(bounds.x() + 1, bounds.y() + 18, bounds.right() - 1, bounds.y() + 19, RuneTheme.DIVIDER);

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
            int baseX = bounds.x() + 8;
            for (int i = 0; i < blocks.size(); i++) {
                Block block = blocks.get(i);
                int y = contentTop + blockY.get(i) - (int) scroll;
                if (y + block.height() <= contentTop || y >= contentBottom) {
                    continue;
                }
                renderBlock(g, font, block, baseX, y, contentW, mouseX, mouseY);
            }
        });

        if (maxScroll > 0.0D && contentBottom > contentTop) {
            int barX = bounds.right() - 4;
            int trackH = contentBottom - contentTop;
            g.fill(barX, contentTop, barX + 2, contentBottom, RuneTheme.DIVIDER);
            int contentH = (int) Math.round(maxScroll + trackH);
            int thumbH = Math.max(12, (int) ((long) trackH * trackH / Math.max(1, contentH)));
            int travel = Math.max(1, trackH - thumbH);
            int thumbY = contentTop + (int) Math.round((scroll / maxScroll) * travel);
            g.fill(barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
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
            final int mouseY) {
        if (block instanceof TextBlock tb) {
            int cy = y;
            for (FormattedCharSequence line : tb.lines()) {
                g.drawString(font, line, x, cy, tb.color(), false);
                cy += 11;
            }
        } else if (block instanceof HeaderBlock hb) {
            g.fill(x, y, x + 38, y + 38, RuneTheme.PANEL_INNER);
            g.renderOutline(x, y, 38, 38, RuneTheme.BORDER_MID);
            if (hb.customNexus()) {
                g.blit(RuneTheme.TEX_NEXUS_SIGIL, x + 3, y + 3, 32, 32, 0.0F, 0.0F, 64, 64, 64, 64);
            } else if (hb.icon() != null) {
                RuneTheme.drawRuneIcon32(g, hb.icon(), x + 3, y + 3);
            } else {
                GuiDraw.octagonOutline(g, x + 19, y + 19, 13.0F, 2.0F, hb.badgeColor());
            }
            int tx = x + 43;
            int tw = Math.max(10, w - 43);
            GuiDraw.drawTrimmed(g, font, Component.literal(hb.title()).withStyle(ChatFormatting.BOLD),
                    tx, y + 2, tw, hb.titleColor());
            GuiDraw.drawTrimmed(g, font, Component.literal(hb.line2()), tx, y + 14, tw, hb.line2Color());
            if (!hb.line3().isEmpty()) {
                GuiDraw.drawTrimmed(g, font, Component.literal(hb.line3()), tx, y + 25, tw, RuneTheme.TEXT_MUTED);
            }
            g.fill(x, y + 42, x + w, y + 43, RuneTheme.DIVIDER);
            g.fill(x, y + 42, x + 3, y + 43, hb.badgeColor());
        } else if (block instanceof BarBlock bb) {
            boolean hover = bb.navId() != null && GuiDraw.inside(mouseX, mouseY, x, y, w, 20);
            if (hover) {
                g.fill(x - 2, y, x + w + 2, y + 20, RuneTheme.ROW_HOVER);
            }
            GuiDraw.drawTrimmed(g, font, Component.literal(bb.label()), x, y + 1, w - 34, RuneTheme.TEXT_SECONDARY);
            String val = bb.value();
            g.drawString(font, val, x + w - font.width(val), y + 1, bb.color(), false);
            GuiDraw.progressBar(g, x, y + 13, w, 4, bb.fraction(), bb.color(), RuneTheme.PANEL_INNER);
        } else if (block instanceof RuneRowBlock rb) {
            boolean hover = GuiDraw.inside(mouseX, mouseY, x, y, w, 20);
            g.fill(x - 2, y, x + w + 2, y + 20, hover ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG);
            RuneTheme.drawRuneIcon16(g, rb.icon(), x, y + 2);
            int rightW = rb.rightTag() != null ? font.width(rb.rightTag()) + 6 : 10;
            GuiDraw.drawTrimmed(g, font, Component.literal(rb.name()), x + 20, y + 6,
                    w - 20 - rightW, rb.nameColor());
            g.fill(x + w - 6, y + 8, x + w - 2, y + 12, rb.dotColor());
            if (rb.rightTag() != null && w > 110) {
                g.drawString(font, rb.rightTag(), x + w - 10 - font.width(rb.rightTag()), y + 6, rb.rightColor(), false);
            }
        } else if (block instanceof LiveStatusBlock lb) {
            renderLiveStatus(g, font, lb.runeId(), x, y, w);
        } else if (block instanceof LevelTrackBlock lt) {
            g.drawString(font, lt.title(), x, y + 1, RuneTheme.TEXT_MUTED, false);
            for (int i = 0; i < lt.tiers().size(); i++) {
                TierPip pip = lt.tiers().get(i);
                int cx = x + i * LevelTrackBlock.CELL_W + 10;
                int cy = y + 21;
                boolean hover = GuiDraw.inside(mouseX, mouseY, cx - 12, cy - 9, 24, 18);
                g.fill(cx - 12, cy - 9, cx + 12, cy + 9,
                        pip.current() ? RuneTheme.ROW_SELECTED : hover ? RuneTheme.ROW_HOVER : RuneTheme.PANEL_INNER);
                g.renderOutline(cx - 12, cy - 9, 24, 18,
                        pip.current() ? RuneTheme.TEXT_PRIMARY : RuneTheme.withAlpha(pip.color(), 170));
                String token = pip.revealed() ? pip.roman() : "?";
                g.drawString(font, token, cx - font.width(token) / 2, cy - 4, pip.color(), false);
            }
        }
    }

    private void renderLiveStatus(
            final GuiGraphics g, final Font font, final ResourceLocation runeId, final int x, final int y, final int w) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        AbilityTuning tuning = economy.displayTuning();
        long now = mc.level.getGameTime();
        com.hardysaint.skylla.client.RuneLiveStatus.Entry entry = com.hardysaint.skylla.client.RuneLiveStatus.inspect(
                runeId, tuning, ClientRuneStatusCache.isSynced(), now, mc.player::getEffect,
                mc.player.getHealth(), mc.player.getMaxHealth());
        if (entry == null) {
            return;
        }
        String titleKey;
        String label;
        int col;
        switch (entry.kind()) {
            case SURGE -> {
                titleKey = "gui.skylla.inspector.surge";
                label = entry.remainingTicks() > 0L
                        ? HudStatusMath.formatSeconds(entry.remainingTicks())
                        : Component.translatable("gui.skylla.inspector.surge_idle").getString();
                col = 0xFFFF7A52;
            }
            case STANCE -> {
                titleKey = "gui.skylla.inspector.stance";
                label = Component.translatable(entry.remainingTicks() > 0L
                        ? "state.skylla.active" : "gui.skylla.inspector.surge_idle").getString();
                col = entry.remainingTicks() > 0L ? 0xFFFF6B4A : RuneTheme.TEXT_MUTED;
            }
            default -> {
                titleKey = "gui.skylla.inspector.cooldown";
                label = entry.ready() ? Component.translatable("gui.skylla.hud.ready").getString()
                        : HudStatusMath.formatSeconds(entry.remainingTicks());
                col = entry.ready() ? RuneTheme.STATUS_ACTIVE : RuneTheme.COIN_GOLD;
            }
        }
        g.drawString(font, Component.translatable(titleKey), x, y + 2, RuneTheme.TEXT_MUTED, false);
        g.drawString(font, label, x + w - font.width(label), y + 2, col, false);
        GuiDraw.progressBar(g, x, y + 14, w, 4, entry.fraction(), col, RuneTheme.PANEL_INNER);
    }

    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (!enabled || !GuiDraw.inside(mouseX, mouseY, bounds.x(), contentTop, bounds.w(), contentBottom - contentTop)) {
            return false;
        }
        if (maxScroll > 0.0D) {
            scroll = Mth.clamp(scroll - delta * 14.0D, 0.0D, maxScroll);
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
                for (int i = 0; i < lt.tiers().size(); i++) {
                    int cx = baseX + i * LevelTrackBlock.CELL_W + 10;
                    if (GuiDraw.inside(mouseX, mouseY, cx - 12, y + 12, 24, 18)) {
                        host.playUiClick(0.95F);
                        host.inspectorNavigate(lt.tiers().get(i).runeId());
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
