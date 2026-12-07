package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneListFilter;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * v0.2.0 Rune Store: responsive rune card grid with affordability bars, spoiler-free search/sort,
 * category chips, and the shared inspector docked on the right (overlay sheet on narrow windows).
 */
public final class StoreView implements MenuView {
    private static final int CARD_H = 48;
    private static final int CARD_GAP = 4;
    private static final int MIN_CARD_W = 124;

    private record CategoryChip(@Nullable ResourceLocation categoryId, RuneMenuButton button) {
    }

    /** Pre-formatted per-card text & constants built once per filter/profile/economy change. */
    private record StoreCard(
            RuneDefinition def,
            Component name,
            Component category,
            String subline,
            long price,
            boolean owned,
            boolean superseded,
            boolean enabled,
            int nameColor,
            int subColorOwnedState,
            int accentOwnedState) {
    }

    private static final String DISABLED_PLAIN = Component.translatable("gui.skylla.status.disabled").getString();
    private static final String OWNED_PLAIN = "✔ " + Component.translatable("gui.skylla.store.owned").getString();
    private static final String SUPERSEDED_PLAIN = "▲ " + Component.translatable("gui.skylla.store.superseded").getString();
    private static final String FREE_PLAIN = Component.translatable("gui.skylla.store.free").getString();

    private final RuneMenuScreen host;
    private Rect area = new Rect(0, 0, 0, 0);
    private Rect gridRect = new Rect(0, 0, 0, 0);
    private int cols = 1;
    private int cardW = MIN_CARD_W;
    private int toolbarH = 22;

    @Nullable
    private EditBox searchBox;
    private RuneMenuButton sortButton;
    private final List<CategoryChip> chips = new ArrayList<>();
    @Nullable
    private RuneInspectorPanel inspector;
    private boolean inspectorOpen;
    private boolean inspectorOverlay;

    private List<RuneDefinition> visible = List.of();
    private List<StoreCard> cards = List.of();
    private boolean filterDirty = true;
    @Nullable
    private String builtQuery;
    @Nullable
    private ResourceLocation builtCategory;
    @Nullable
    private RuneListFilter.SortMode builtSort;
    private long builtRevision = Long.MIN_VALUE;
    @Nullable
    private ClientEconomySnapshot builtEconomy;

    @Nullable
    private ClientEconomySnapshot candidatesEconomy;
    private final java.util.Map<ResourceLocation, List<RuneDefinition>> candidatesCache = new java.util.HashMap<>();
    @Nullable
    private List<RuneDefinition> allCandidates;

    private double scroll;
    private double scrollTarget;
    private boolean scrollbarDragging;
    @Nullable
    private ResourceLocation tooltipRuneId;
    @Nullable
    private com.hardysaint.skylla.rune.ability.AbilityTuning tooltipTuning;
    private List<Component> cachedTooltip = List.of();

    public StoreView(final RuneMenuScreen host) {
        this.host = host;
    }

    @Override
    public void init(final RuneMenuScreen hostScreen, final Rect contentArea) {
        this.area = contentArea;
        inspectorOpen = host.selectedRuneId() != null;
        scrollbarDragging = false;
        buildToolbar();
        layoutContent();
    }

    private void buildToolbar() {
        chips.clear();
        boolean twoRows = area.w() < 640;
        toolbarH = twoRows ? 41 : 22;
        int y0 = area.y();

        sortButton = host.addViewWidget(new RuneMenuButton(
                area.right() - 72, y0, 72, 17, sortLabel(), RuneTheme.COIN_GOLD, () -> {
                    host.cycleSortMode();
                    sortButton.setMessage(sortLabel());
                    filterDirty = true;
                    scrollTarget = 0.0D;
                    scroll = 0.0D;
                }).tooltip(Component.translatable("gui.skylla.sort.tooltip")));

        int searchW = Math.max(60, Math.min(176, area.right() - 78 - area.x()));
        EditBox box = new EditBox(host.uiFont(), area.x() + 5, y0 + 4, Math.max(36, searchW - 18), 11,
                Component.translatable("gui.skylla.search.placeholder"));
        box.setBordered(false);
        box.setHint(Component.translatable("gui.skylla.search.placeholder"));
        box.setMaxLength(64);
        box.setTextColor(RuneTheme.TEXT_PRIMARY);
        box.setTextColorUneditable(RuneTheme.TEXT_MUTED);
        box.setValue(host.searchQuery());
        box.setResponder(v -> {
            host.setSearchQuery(v);
            filterDirty = true;
            scrollTarget = 0.0D;
            scroll = 0.0D;
        });
        searchBox = host.addViewWidget(box);

        ClientEconomySnapshot economy = host.economy();
        List<RuneCategory> cats = RuneCategories.all().stream()
                .filter(c -> !storeCandidates(c.id(), economy).isEmpty())
                .toList();
        int chipY = twoRows ? y0 + 21 : y0;
        int chipX = twoRows ? area.x() : area.x() + searchW + 6;
        int chipRight = twoRows ? area.right() : sortButton.getX() - 4;
        int count = cats.size() + 1;
        int avail = Math.max(40, chipRight - chipX);
        int perRow = Math.max(1, Math.min(count, (avail + 3) / 27));
        int chipRows = (count + perRow - 1) / perRow;
        toolbarH += (chipRows - 1) * 20;
        for (int i = 0; i < count; i++) {
            int row = i / perRow;
            int col = i % perRow;
            int rowCount = Math.min(perRow, count - row * perRow);
            int chipW = Math.max(24, Math.min(74, (avail - 3 * (rowCount - 1)) / Math.max(1, rowCount)));
            ResourceLocation catId = i == 0 ? null : cats.get(i - 1).id();
            int accent = i == 0 ? RuneTheme.COIN_GOLD : cats.get(i - 1).accentColor();
            Component fullName = i == 0 ? Component.translatable("gui.skylla.filter.all_short")
                    : Component.translatable(cats.get(i - 1).translationKey());
            Component label = chipW < 40 && i > 0 ? Component.literal("") : fullName;
            RuneMenuButton btn = host.addViewWidget(new RuneMenuButton(
                    chipX + col * (chipW + 3), chipY + row * 20, chipW, 17, label, accent,
                    () -> selectCategory(catId)));
            if (i > 0) {
                btn.icon(com.hardysaint.skylla.client.gui.RuneTheme.categoryIcon(catId));
            }
            btn.tooltip(fullName);
            btn.setSelected(java.util.Objects.equals(host.selectedCategory(), catId));
            chips.add(new CategoryChip(catId, btn));
        }
    }

    private Component sortLabel() {
        return Component.translatable("gui.skylla.sort.label",
                Component.translatable(host.sortMode().translationKey()));
    }

    private List<RuneDefinition> storeCandidates(
            @Nullable final ResourceLocation catId, final ClientEconomySnapshot economy) {
        if (candidatesEconomy != economy) {
            candidatesEconomy = economy;
            candidatesCache.clear();
            allCandidates = null;
        }
        if (catId == null) {
            if (allCandidates == null) {
                allCandidates = filterPurchasable(RuneRegistry.all(), economy);
            }
            return allCandidates;
        }
        return candidatesCache.computeIfAbsent(catId,
                id -> filterPurchasable(RuneRegistry.byCategory(id), economy));
    }

    private static List<RuneDefinition> filterPurchasable(
            final List<RuneDefinition> base, final ClientEconomySnapshot economy) {
        List<RuneDefinition> out = new ArrayList<>();
        for (RuneDefinition def : base) {
            ClientEconomySnapshot.Listing l = economy.listingOrNull(def.id());
            if (l != null && l.purchasable() && l.enabled()) {
                out.add(def);
            }
        }
        return List.copyOf(out);
    }

    private void selectCategory(@Nullable final ResourceLocation catId) {
        host.selectCategory(catId);
        for (CategoryChip chip : chips) {
            chip.button().setSelected(java.util.Objects.equals(chip.categoryId(), catId));
        }
        filterDirty = true;
        scrollTarget = 0.0D;
        scroll = 0.0D;
    }

    private void layoutContent() {
        int y = area.y() + toolbarH + 3;
        int h = Math.max(24, area.bottom() - y);
        if (inspectorOpen && host.economy().storeEnabled()) {
            if (inspector == null) {
                inspector = new RuneInspectorPanel(host);
            } else {
                inspector.reattach(host);
            }
            inspector.setVisible(true);
            if (area.w() >= 450) {
                inspectorOverlay = false;
                int iw = Math.max(200, Math.min(244, (int) (area.w() * 0.32)));
                gridRect = new Rect(area.x(), y, area.w() - iw - 4, h);
                inspector.layout(new Rect(area.right() - iw, y, iw, h), false, true, host.selectedRuneId());
            } else {
                inspectorOverlay = true;
                gridRect = new Rect(area.x(), y, area.w(), h);
                int iw = Math.max(120, Math.min(232, area.w() - 16));
                inspector.layout(new Rect(area.right() - iw, y, iw, Math.min(h, 300)), true, true, host.selectedRuneId());
            }
        } else {
            inspectorOverlay = false;
            gridRect = new Rect(area.x(), y, area.w(), h);
            if (inspector != null) {
                inspector.setVisible(false);
            }
        }
        int usable = Math.max(40, gridRect.w() - 6);
        cols = Math.max(1, (usable + CARD_GAP) / (MIN_CARD_W + CARD_GAP));
        cardW = Math.max(40, (usable - CARD_GAP * (cols - 1)) / cols);
        refreshVisible();
    }

    private void refreshVisible() {
        ClientEconomySnapshot economy = host.economy();
        ClientRuneSnapshot profile = host.profile();
        String query = host.searchQuery();
        ResourceLocation cat = host.selectedCategory();
        RuneListFilter.SortMode sort = host.sortMode();
        if (!filterDirty && economy == builtEconomy && profile.revision() == builtRevision
                && sort == builtSort && java.util.Objects.equals(cat, builtCategory)
                && java.util.Objects.equals(query, builtQuery)) {
            return;
        }
        filterDirty = false;
        builtEconomy = economy;
        builtRevision = profile.revision();
        builtSort = sort;
        builtCategory = cat;
        builtQuery = query;
        visible = RuneListFilter.apply(
                storeCandidates(cat, economy),
                query,
                def -> true,
                def -> Component.translatable(def.translationKey()).getString(),
                def -> host.uiState().categoryPlainName(def.category().id()),
                sort,
                def -> economy.storePrice(def.id()),
                def -> profile.ownsEqualOrHigherTier(def.id()),
                def -> profile.isEffectivelyActive(def.id(), economy.requireActivation()),
                false);
        List<StoreCard> built = new ArrayList<>(visible.size());
        for (RuneDefinition def : visible) {
            ClientEconomySnapshot.Listing listing = economy.listingOrNull(def.id());
            boolean owned = profile.isOwned(def.id());
            boolean superseded = !owned && profile.ownsEqualOrHigherTier(def.id());
            boolean enabled = listing == null || listing.enabled();
            long price = listing != null ? listing.price() : 0L;
            String sub = !enabled ? DISABLED_PLAIN
                    : owned ? OWNED_PLAIN
                    : superseded ? SUPERSEDED_PLAIN
                    : price == 0L ? FREE_PLAIN : CoinFormat.compact(price) + " Coins";
            int subColState = !enabled ? RuneTheme.TEXT_LOCKED
                    : owned ? RuneTheme.STATUS_ACTIVE
                    : superseded ? RuneTheme.STATUS_OWNED : -1;
            int accentState = !enabled ? RuneTheme.STATUS_LOCKED
                    : owned ? RuneTheme.STATUS_ACTIVE
                    : superseded ? RuneTheme.STATUS_OWNED : RuneTheme.opaque(def.rarity().accentColor());
            built.add(new StoreCard(
                    def,
                    Component.translatable(def.translationKey()),
                    Component.translatable(def.category().translationKey()),
                    sub, price, owned, superseded, enabled,
                    enabled ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED,
                    subColState, accentState));
        }
        cards = List.copyOf(built);
        if (!visible.isEmpty() && (host.selectedRuneId() == null
                || visible.stream().noneMatch(d -> d.id().equals(host.selectedRuneId())))) {
            host.selectRune(visible.get(0).id());
        }
        scrollTarget = Mth.clamp(scrollTarget, 0.0D, maxScroll());
        if (SkyllaClientConfig.reducedMotion()) {
            scroll = scrollTarget;
        }
    }

    private int rowCount() {
        return (visible.size() + cols - 1) / Math.max(1, cols);
    }

    private double maxScroll() {
        return Math.max(0.0D, rowCount() * (double) (CARD_H + CARD_GAP) - gridRect.h());
    }

    public boolean isSearchFocused() {
        return searchBox != null && searchBox.isFocused();
    }

    public void focusSearch() {
        if (searchBox != null) {
            searchBox.setFocused(true);
            host.setFocusedWidget(searchBox);
        }
    }

    public boolean clearSearchIfNonEmpty() {
        if (!host.searchQuery().isEmpty()) {
            host.setSearchQuery("");
            if (searchBox != null) searchBox.setValue("");
            filterDirty = true;
            return true;
        }
        return false;
    }

    public boolean isInspectorOpen() {
        return inspectorOpen;
    }

    public void closeInspector() {
        inspectorOpen = false;
        if (inspector != null) inspector.setVisible(false);
        layoutContent();
    }

    @Override
    public void tick() {
        if (searchBox != null) searchBox.tick();
        refreshVisible();
    }

    @Override
    public Component headerSubtitle() {
        return Component.translatable("gui.skylla.store.subtitle");
    }

    @Override
    public List<Component> footerHints() {
        return List.of(
                Component.translatable("gui.skylla.store.hint"),
                Component.translatable("gui.skylla.hint_search"));
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        refreshVisible();
        if (searchBox != null) {
            int w = sortButton.getX() - 4 - area.x();
            RuneTheme.drawInset(g, area.x(), searchBox.getY() - 3, Math.min(w, searchBox.getWidth() + 14), 17,
                    searchBox.isFocused(), RuneTheme.PANEL_INNER);
            if (!host.searchQuery().isEmpty()) {
                int cx = area.x() + Math.min(w, searchBox.getWidth() + 14) - 11;
                g.drawString(host.uiFont(), "×", cx, searchBox.getY(),
                        GuiDraw.inside(mouseX, mouseY, cx - 2, searchBox.getY() - 2, 11, 15)
                                ? RuneTheme.TEXT_PRIMARY : RuneTheme.TEXT_MUTED, false);
            }
        }

        ClientEconomySnapshot economy = host.economy();
        Font font = host.uiFont();
        if (!economy.storeEnabled() && economy.synced()) {
            RuneTheme.drawInset(g, gridRect.x(), gridRect.y(), gridRect.w(), gridRect.h(), false, RuneTheme.PANEL_INNER);
            GuiDraw.drawWrapped(g, font, Component.translatable("gui.skylla.store.disabled_long"),
                    gridRect.x() + 12, gridRect.y() + 14, gridRect.w() - 24, gridRect.bottom() - 8, RuneTheme.TEXT_MUTED);
            return;
        }

        scrollTarget = Mth.clamp(scrollTarget, 0.0D, maxScroll());
        if (scrollbarDragging || SkyllaClientConfig.reducedMotion()) {
            scroll = scrollTarget;
        } else {
            scroll = UiAnimMath.damp((float) scroll, (float) scrollTarget, 22.0F, UiClock.rawDt());
            if (Math.abs(scrollTarget - scroll) < 0.05D) scroll = scrollTarget;
        }
        RuneTheme.drawInset(g, gridRect.x(), gridRect.y(), gridRect.w(), gridRect.h(), false, 0xFF100D18);
        int barSpace = maxScroll() > 0.0D ? 6 : 2;
        int hoveredIndex = cardIndexAt(mouseX, mouseY, barSpace);
        RuneUiStateCache states = host.uiState();
        ClientRuneSnapshot profile = host.profile();

        GuiDraw.withScissor(g, gridRect.x() + 1, gridRect.y() + 1, gridRect.right() - 1, gridRect.bottom() - 1, () -> {
            if (!economy.synced()) {
                g.drawString(font, Component.translatable("gui.skylla.syncing"),
                        gridRect.x() + 8, gridRect.y() + 8, RuneTheme.TEXT_MUTED, false);
            } else if (visible.isEmpty()) {
                GuiDraw.drawWrapped(g, font, Component.translatable(host.searchQuery().isBlank()
                                ? "gui.skylla.store.empty" : "gui.skylla.no_matches"),
                        gridRect.x() + 8, gridRect.y() + 8, gridRect.w() - 16, gridRect.bottom() - 6, RuneTheme.TEXT_MUTED);
            }
            for (int i = 0; i < cards.size(); i++) {
                int col = i % cols;
                int row = i / cols;
                int cx = gridRect.x() + 2 + col * (cardW + CARD_GAP);
                int cy = gridRect.y() + 2 + row * (CARD_H + CARD_GAP) - (int) scroll;
                if (cy + CARD_H <= gridRect.y() || cy >= gridRect.bottom()) {
                    continue;
                }
                renderCard(g, font, cards.get(i), states, profile,
                        cx, cy, cardW, CARD_H, i == hoveredIndex);
            }
        });

        if (maxScroll() > 0.0D) {
            int barX = gridRect.right() - 4;
            int contentH = rowCount() * (CARD_H + CARD_GAP);
            GuiDraw.rect(g, barX, gridRect.y(), barX + 2, gridRect.bottom(), RuneTheme.DIVIDER);
            int thumbH = Math.max(14, (int) ((long) gridRect.h() * gridRect.h() / Math.max(1, contentH)));
            int travel = Math.max(1, gridRect.h() - thumbH);
            int thumbY = gridRect.y() + (int) Math.round((scroll / maxScroll()) * travel);
            GuiDraw.rect(g, barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }

        if (inspectorOpen && inspector != null) {
            if (inspectorOverlay) {
                GuiDraw.rect(g, gridRect.x(), gridRect.y(), gridRect.right(), gridRect.bottom(), 0x5506050B);
            }
            inspector.render(g, mouseX, mouseY);
        }
    }

    private void renderCard(
            final GuiGraphics g, final Font font, final StoreCard card,
            final RuneUiStateCache states, final ClientRuneSnapshot profile,
            final int x, final int y, final int w, final int h, final boolean hovered) {
        RuneDefinition def = card.def();
        boolean selected = def.id().equals(host.selectedRuneId());
        boolean owned = card.owned();
        boolean superseded = card.superseded();
        long price = card.price();
        int accent = card.accentOwnedState();

        int bg = selected ? RuneTheme.ROW_SELECTED : hovered ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;
        GuiDraw.rect(g, x, y, x + w, y + h,
                selected ? RuneTheme.BORDER_GLOW : hovered ? RuneTheme.BORDER_LIGHT : RuneTheme.BORDER_MID);
        GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + h - 1, bg);
        GuiDraw.rect(g, x + 1, y + 1, x + 3, y + h - 1, accent);

        RuneUiStateCache.RuneVisual vis = states.get(def.id());
        RuneIconAtlas.draw(g, vis != null ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON, x + 5, y + 8, 32.0F);
        int tx = x + 41;
        int tw = Math.max(16, w - 45);
        GuiDraw.drawTrimmed(g, font, card.name(), tx, y + 5, tw, card.nameColor());

        int subCol = card.subColorOwnedState() >= 0 ? card.subColorOwnedState()
                : profile.runicCoins() >= price ? RuneTheme.COIN_GOLD : RuneTheme.DANGER;
        GuiDraw.drawTrimmed(g, font, card.subline(), tx, y + 17, tw, subCol, false);
        GuiDraw.drawTrimmed(g, font, card.category(), tx, y + 28, tw, RuneTheme.TEXT_MUTED);

        // Affordability progress track along the card bottom.
        double frac = owned || superseded || price <= 0L ? 1.0D
                : Math.min(1.0D, profile.runicCoins() / (double) price);
        GuiDraw.progressBarF(g, x + 4, y + h - 4, w - 8, 2, frac,
                owned ? RuneTheme.STATUS_ACTIVE
                        : superseded ? RuneTheme.STATUS_OWNED
                        : profile.runicCoins() >= price ? RuneTheme.COIN_GOLD : RuneTheme.BORDER_LIGHT,
                RuneTheme.PANEL_INNER);
    }

    private int cardIndexAt(final double mx, final double my, final int barSpace) {
        if (!GuiDraw.inside(mx, my, gridRect.x(), gridRect.y(), gridRect.w() - barSpace, gridRect.h())) {
            return -1;
        }
        int col = (int) ((mx - gridRect.x() - 2) / (cardW + CARD_GAP));
        int row = (int) ((my - gridRect.y() - 2 + scroll) / (CARD_H + CARD_GAP));
        if (col < 0 || col >= cols || row < 0) {
            return -1;
        }
        double localX = (mx - gridRect.x() - 2) - col * (cardW + CARD_GAP);
        double localY = (my - gridRect.y() - 2 + scroll) - row * (CARD_H + CARD_GAP);
        if (localX >= cardW || localY >= CARD_H) {
            return -1;
        }
        int idx = row * cols + col;
        return idx < visible.size() ? idx : -1;
    }

    @Override
    public void renderForeground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        if (inspectorOpen && inspectorOverlay && inspector != null && inspector.capturesMouse(mouseX, mouseY)) {
            return;
        }
        int idx = cardIndexAt(mouseX, mouseY, maxScroll() > 0.0D ? 6 : 2);
        if (idx < 0 || idx >= visible.size()) {
            return;
        }
        RuneDefinition def = visible.get(idx);
        com.hardysaint.skylla.rune.ability.AbilityTuning tuning = host.economy().displayTuning();
        if (!def.id().equals(tooltipRuneId) || tuning != tooltipTuning) {
            tooltipRuneId = def.id();
            tooltipTuning = tuning;
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting(), ChatFormatting.BOLD));
            lines.add(Component.translatable("message.skylla.rune_info.meta",
                    Component.translatable(def.rarity().translationKey()),
                    Component.translatable(def.category().translationKey())).withStyle(ChatFormatting.GRAY));
            for (Component stat : def.ability() != null ? def.ability().statLines(tuning) : List.<Component>of()) {
                lines.add(stat.copy().withStyle(ChatFormatting.GREEN));
            }
            cachedTooltip = List.copyOf(lines);
        }
        g.renderComponentTooltip(host.uiFont(), cachedTooltip, mouseX, mouseY);
    }

    @Override
    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return inspectorOpen && inspectorOverlay && inspector != null && inspector.capturesMouse(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (searchBox != null && !host.searchQuery().isEmpty()) {
            int cx = area.x() + searchBox.getWidth() + 3;
            if (GuiDraw.inside(mouseX, mouseY, cx, searchBox.getY() - 3, 12, 16)) {
                clearSearchIfNonEmpty();
                host.playUiClick(0.8F);
                return true;
            }
        }
        if (inspectorOpen && inspector != null && inspector.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (inspectorOpen && inspectorOverlay && inspector != null && inspector.capturesMouse(mouseX, mouseY)) {
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || !host.economy().storeEnabled()) {
            return false;
        }
        if (maxScroll() > 0.0D && GuiDraw.inside(mouseX, mouseY, gridRect.right() - 7, gridRect.y(), 7, gridRect.h())) {
            scrollbarDragging = true;
            updateScrollFromMouse(mouseY);
            return true;
        }
        int idx = cardIndexAt(mouseX, mouseY, maxScroll() > 0.0D ? 6 : 2);
        if (idx >= 0) {
            RuneDefinition def = visible.get(idx);
            host.playUiClick(0.85F);
            host.selectRune(def.id());
            inspectorOpen = true;
            layoutContent();
            return true;
        }
        if (gridRect.contains(mouseX, mouseY) && inspectorOpen && inspectorOverlay) {
            closeInspector();
            return true;
        }
        return false;
    }

    private void updateScrollFromMouse(final double mouseY) {
        int contentH = rowCount() * (CARD_H + CARD_GAP);
        int thumbH = Math.max(14, (int) ((long) gridRect.h() * gridRect.h() / Math.max(1, contentH)));
        int travel = Math.max(1, gridRect.h() - thumbH);
        double ratio = Mth.clamp((mouseY - gridRect.y() - thumbH / 2.0D) / travel, 0.0D, 1.0D);
        scrollTarget = ratio * maxScroll();
        scroll = scrollTarget;
    }

    @Override
    public boolean mouseDragged(
            final double mouseX, final double mouseY, final int button, final double dragX, final double dragY) {
        if (scrollbarDragging) {
            updateScrollFromMouse(mouseY);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (scrollbarDragging) {
            scrollbarDragging = false;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (inspectorOpen && inspector != null && inspector.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        if (gridRect.contains(mouseX, mouseY) && !(inspectorOpen && inspectorOverlay)) {
            scrollTarget = Mth.clamp(scrollTarget - delta * 26.0D, 0.0D, maxScroll());
            if (SkyllaClientConfig.reducedMotion()) scroll = scrollTarget;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (isSearchFocused() && keyCode != GLFW.GLFW_KEY_DOWN && keyCode != GLFW.GLFW_KEY_UP) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchBox.setFocused(false);
                return true;
            }
            return false;
        }
        if (visible.isEmpty()) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (host.selectedRuneId() != null) {
                RuneRegistry.get(host.selectedRuneId()).ifPresent(host::buyRune);
                return true;
            }
            return false;
        }
        int step = switch (keyCode) {
            case GLFW.GLFW_KEY_UP -> -cols;
            case GLFW.GLFW_KEY_DOWN -> cols;
            case GLFW.GLFW_KEY_LEFT -> -1;
            case GLFW.GLFW_KEY_RIGHT -> 1;
            default -> 0;
        };
        if (step == 0) {
            return false;
        }
        int cur = 0;
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).id().equals(host.selectedRuneId())) {
                cur = i;
                break;
            }
        }
        int next = Mth.clamp(cur + step, 0, visible.size() - 1);
        host.selectRune(visible.get(next).id());
        inspectorOpen = true;
        layoutContent();
        int rowTop = (next / cols) * (CARD_H + CARD_GAP);
        if (rowTop < scrollTarget) {
            scrollTarget = rowTop;
        } else if (rowTop + CARD_H > scrollTarget + gridRect.h()) {
            scrollTarget = Math.min(maxScroll(), rowTop + CARD_H - gridRect.h());
        }
        if (SkyllaClientConfig.reducedMotion()) scroll = scrollTarget;
        return true;
    }
}
