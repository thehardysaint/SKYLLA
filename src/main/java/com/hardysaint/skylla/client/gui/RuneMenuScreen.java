package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaConfig;
import com.hardysaint.skylla.economy.SaleQuote;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.network.packet.C2SOpenChestPacket;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSellItemsPacket;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.network.packet.S2CChestOpenedPacket;
import com.hardysaint.skylla.network.packet.S2CSyncEconomyPacket;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SKYLLA Rune Menu (opened with {@code L}, rebindable in Controls).
 *
 * <p>Four fully functional views:</p>
 * <ul>
 *   <li><b>Collection</b> — deciphered/owned runes, silhouettes for undiscovered runes, activation toggles</li>
 *   <li><b>Store</b> — server-priced Rune Store purchases (synced prices, atomic server validation)</li>
 *   <li><b>Chests</b> — server-resolved Rune Chest tiers with exact odds, duplicate refunds, and reveal banner</li>
 *   <li><b>Sell</b> — sell main-inventory items for Runic Coins with server-synced quotes and protections</li>
 * </ul>
 */
public final class RuneMenuScreen extends Screen {
    private static final int MAX_PANEL_W = 356;
    private static final int MAX_PANEL_H = 236;
    private static final int HEADER_H = 27;
    private static final int VIEW_BAR_H = 20;
    private static final int SUB_TABS_H = 20;
    private static final int ROW_H = 22;
    private static final int CHEST_ROW_H = 30;
    private static final int ACTION_H = 18;
    private static final int SLOT_STEP = 18;
    private static final double SCROLL_STEP = 14.0D;
    private static final int CHEST_OPEN_CLIENT_COOLDOWN_TICKS = 6;

    public enum View {
        COLLECTION("gui.skylla.view.collection"),
        STORE("gui.skylla.view.store"),
        CHESTS("gui.skylla.view.chests"),
        SELL("gui.skylla.view.sell");

        private final String translationKey;

        View(final String translationKey) {
            this.translationKey = translationKey;
        }
    }

    private record CategoryTab(@Nullable ResourceLocation categoryId, RuneMenuButton button) {
    }

    private View view = View.COLLECTION;
    private final List<RuneMenuButton> viewButtons = new ArrayList<>();
    private final List<CategoryTab> categoryTabs = new ArrayList<>();
    private List<RuneDefinition> visibleRunes = List.of();
    private List<S2CSyncEconomyPacket.ChestTierInfo> visibleChests = List.of();

    @Nullable
    private ResourceLocation selectedCategory;
    @Nullable
    private ResourceLocation selectedRune;
    @Nullable
    private ResourceLocation selectedChestTier;
    private int selectedSlot = -1;
    private int chestOpenCooldownTicks;

    @Nullable
    private RuneMenuButton actionButton;
    @Nullable
    private RuneMenuButton sellOneButton;
    @Nullable
    private RuneMenuButton sellStackButton;
    @Nullable
    private RuneMenuButton sellAllButton;

    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int contentTop;
    private int contentBottom;
    private int listX;
    private int listTop;
    private int listW;
    private int listH;
    private int scrollbarX;
    private int detailX;
    private int detailW;
    private int gridX;
    private int gridY;
    private int coinBoxX;
    private int coinBoxW;
    private int subTabsH = SUB_TABS_H;

    private double scrollOffset;
    private boolean draggingScrollbar;
    @Nullable
    private ClientEconomySnapshot lastSeenEconomy;

    public RuneMenuScreen() {
        this(View.COLLECTION);
    }

    public RuneMenuScreen(final View initialView) {
        super(Component.translatable("screen.skylla.rune_menu"));
        this.view = initialView;
        List<RuneDefinition> all = RuneRegistry.all();
        this.selectedRune = all.isEmpty() ? null : all.get(0).id();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        panelW = Math.min(MAX_PANEL_W, this.width - 12);
        panelH = Math.min(MAX_PANEL_H, this.height - 12);
        left = (this.width - panelW) / 2;
        top = (this.height - panelH) / 2;

        contentTop = top + HEADER_H + VIEW_BAR_H + 3;
        contentBottom = top + panelH - 8;

        listX = left + 8;
        listW = Math.max(108, Math.min(142, (panelW - 36) / 2));
        scrollbarX = listX + listW + 3;
        detailX = scrollbarX + 8;
        detailW = (left + panelW - 8) - detailX;

        gridX = left + 8;
        gridY = contentTop + 2;

        rebuildWidgetsForView();
    }

    @Override
    public void tick() {
        super.tick();
        if (chestOpenCooldownTicks > 0) {
            chestOpenCooldownTicks--;
        }
        ClientEconomySnapshot current = ClientEconomyCache.get();
        if (current != lastSeenEconomy) {
            lastSeenEconomy = current;
            if (view != View.SELL) {
                // Datapack /reload or config reload changed store listings; rebuild tabs off the render path.
                rebuildWidgetsForView();
            }
        }
    }

    private void rebuildWidgetsForView() {
        this.clearWidgets();
        viewButtons.clear();
        categoryTabs.clear();
        actionButton = null;
        sellOneButton = null;
        sellStackButton = null;
        sellAllButton = null;

        addRenderableWidget(new RuneMenuButton(
                left + panelW - 18, top + 6, 13, 14,
                Component.literal("×"), RuneTheme.ACCENT_PURPLE, this::onClose));

        int totalW = panelW - 16;
        int viewCount = View.values().length;
        int gap = 3;
        int viewTabW = (totalW - gap * (viewCount - 1)) / viewCount;
        int viewY = top + HEADER_H + 1;
        int vx = left + 8;
        for (View candidate : View.values()) {
            RuneMenuButton btn = addRenderableWidget(new RuneMenuButton(
                    vx, viewY, viewTabW, 16,
                    Component.translatable(candidate.translationKey),
                    candidate == View.SELL || candidate == View.CHESTS ? RuneTheme.COIN_GOLD : RuneTheme.ACCENT_PURPLE,
                    () -> switchView(candidate)));
            viewButtons.add(btn);
            vx += viewTabW + gap;
        }

        if (view == View.CHESTS) {
            listTop = contentTop + 2;
            listH = Math.max(CHEST_ROW_H, contentBottom - listTop);
            refreshVisibleChests();
            actionButton = addRenderableWidget(new RuneMenuButton(
                    detailX, contentBottom - ACTION_H, detailW, ACTION_H,
                    Component.empty(),
                    RuneTheme.COIN_GOLD,
                    this::onActionPressed));
        } else if (view == View.SELL) {
            int sellDetailX = gridX + 9 * SLOT_STEP + 8;
            int sellDetailW = (left + panelW - 8) - sellDetailX;
            detailX = sellDetailX;
            detailW = sellDetailW;

            sellAllButton = addRenderableWidget(new RuneMenuButton(
                    detailX, contentBottom - ACTION_H, detailW, ACTION_H,
                    Component.translatable("gui.skylla.sell.all"),
                    RuneTheme.COIN_GOLD,
                    () -> sendSell(C2SSellItemsPacket.Mode.SELL_ALL_VALUABLES, -1)));

            int pairY = contentBottom - ACTION_H - 52;
            int pairW = (detailW - 4) / 2;
            sellOneButton = addRenderableWidget(new RuneMenuButton(
                    detailX, pairY, pairW, 16,
                    Component.translatable("gui.skylla.sell.one"),
                    RuneTheme.COIN_GOLD,
                    () -> sendSell(C2SSellItemsPacket.Mode.SELL_ONE, selectedSlot)));
            sellStackButton = addRenderableWidget(new RuneMenuButton(
                    detailX + pairW + 4, pairY, detailW - pairW - 4, 16,
                    Component.translatable("gui.skylla.sell.stack"),
                    RuneTheme.COIN_GOLD,
                    () -> sendSell(C2SSellItemsPacket.Mode.SELL_STACK, selectedSlot)));
        } else {
            subTabsH = categoryTabRowCount() * 20;
            listTop = contentTop + subTabsH;
            listH = Math.max(ROW_H, contentBottom - listTop);
            rebuildCategoryTabs();
            refreshVisibleRunes();

            actionButton = addRenderableWidget(new RuneMenuButton(
                    detailX, contentBottom - ACTION_H, detailW, ACTION_H,
                    Component.empty(),
                    view == View.STORE ? RuneTheme.COIN_GOLD : RuneTheme.ACCENT_PURPLE,
                    this::onActionPressed));
        }
        lastSeenEconomy = ClientEconomyCache.get();
        updateViewHighlights();
        updateTabHighlights();
    }

    private void switchView(final View target) {
        if (this.view == target) {
            return;
        }
        this.view = target;
        this.selectedCategory = null;
        this.scrollOffset = 0.0D;
        this.draggingScrollbar = false;
        rebuildWidgetsForView();
    }

    private void updateViewHighlights() {
        View[] views = View.values();
        for (int i = 0; i < viewButtons.size() && i < views.length; i++) {
            viewButtons.get(i).setSelected(view == views[i]);
        }
    }

    private int categoryTabRowCount() {
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        int count = 1 + (int) RuneCategories.all().stream()
                .filter(cat -> !candidatesForCategory(cat.id(), economy).isEmpty())
                .count();
        int totalW = panelW - 16;
        int perRow = Math.max(1, (totalW + 4) / 60);
        return Math.max(1, (count + perRow - 1) / perRow);
    }

    private void rebuildCategoryTabs() {
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        List<RuneCategory> categories = RuneCategories.all().stream()
                .filter(cat -> !candidatesForCategory(cat.id(), economy).isEmpty())
                .toList();
        int count = categories.size() + 1;
        int totalW = panelW - 16;
        int gap = 4;
        int perRow = Math.max(1, (totalW + gap) / 60);
        int rows = Math.max(1, (count + perRow - 1) / perRow);
        int idx = 0;

        for (int row = 0; row < rows; row++) {
            int inRow = Math.min(perRow, count - idx);
            int tabW = (totalW - gap * (inRow - 1)) / inRow;
            int y = contentTop + row * 20;
            int x = left + 8;
            for (int col = 0; col < inRow; col++, idx++) {
                if (idx == 0) {
                    Component full = Component.translatable("gui.skylla.filter.all",
                            candidatesForCategory(null, economy).size());
                    Component label = this.font.width(full) <= tabW - 8
                            ? full : Component.translatable("gui.skylla.filter.all_short");
                    RuneMenuButton allButton = addRenderableWidget(new RuneMenuButton(
                            x, y, tabW, 16, label, RuneTheme.ACCENT_PURPLE, () -> selectCategory(null)));
                    categoryTabs.add(new CategoryTab(null, allButton));
                } else {
                    RuneCategory category = categories.get(idx - 1);
                    int runeCount = candidatesForCategory(category.id(), economy).size();
                    Component name = Component.translatable(category.translationKey());
                    Component full = Component.translatable("gui.skylla.filter.category", name, runeCount);
                    Component label = this.font.width(full) <= tabW - 8 ? full : name;
                    RuneMenuButton tab = addRenderableWidget(new RuneMenuButton(
                            x, y, tabW, 16, label, category.accentColor(),
                            () -> selectCategory(category.id())));
                    categoryTabs.add(new CategoryTab(category.id(), tab));
                }
                x += tabW + gap;
            }
        }
    }

    private List<RuneDefinition> candidatesForCategory(
            @Nullable final ResourceLocation categoryId,
            final ClientEconomySnapshot economy) {
        List<RuneDefinition> base = categoryId == null
                ? RuneRegistry.all()
                : RuneRegistry.byCategory(categoryId);
        if (view != View.STORE) {
            return base;
        }
        return base.stream()
                .filter(def -> economy.synced()
                        ? economy.listing(def.id()).map(ClientEconomySnapshot.Listing::purchasable).orElse(false)
                        : RuneMetadataService.isStorePurchasable(def))
                .toList();
    }

    private void selectCategory(@Nullable final ResourceLocation categoryId) {
        this.selectedCategory = categoryId;
        this.scrollOffset = 0.0D;
        refreshVisibleRunes();
        updateTabHighlights();
    }

    private void updateTabHighlights() {
        for (CategoryTab tab : categoryTabs) {
            boolean selected = tab.categoryId() == null
                    ? selectedCategory == null
                    : tab.categoryId().equals(selectedCategory);
            tab.button().setSelected(selected);
        }
    }

    private void refreshVisibleRunes() {
        visibleRunes = candidatesForCategory(selectedCategory, ClientEconomyCache.get());
        if (visibleRunes.isEmpty()) {
            selectedRune = null;
        } else if (selectedRune == null || visibleRunes.stream().noneMatch(d -> d.id().equals(selectedRune))) {
            selectedRune = visibleRunes.get(0).id();
        }
        scrollOffset = Mth.clamp(scrollOffset, 0.0D, maxScroll());
    }

    @Nullable
    private RuneDefinition selectedDefinition() {
        return selectedRune == null ? null : RuneRegistry.get(selectedRune).orElse(null);
    }

    private void refreshVisibleChests() {
        ClientEconomySnapshot economy = ClientEconomyCache.get();
        visibleChests = economy.synced() ? economy.chestTiers() : List.of();
        if (visibleChests.isEmpty()) {
            selectedChestTier = null;
        } else if (selectedChestTier == null || visibleChests.stream().noneMatch(t -> t.id().equals(selectedChestTier))) {
            selectedChestTier = visibleChests.get(0).id();
        }
        scrollOffset = Mth.clamp(scrollOffset, 0.0D, maxScroll());
    }

    @Nullable
    private S2CSyncEconomyPacket.ChestTierInfo selectedChest() {
        if (selectedChestTier == null) {
            return null;
        }
        for (S2CSyncEconomyPacket.ChestTierInfo tier : visibleChests) {
            if (tier.id().equals(selectedChestTier)) {
                return tier;
            }
        }
        return null;
    }

    private int listRowHeight() {
        return view == View.CHESTS ? CHEST_ROW_H : ROW_H;
    }

    private int listEntryCount() {
        return view == View.CHESTS ? visibleChests.size() : visibleRunes.size();
    }

    private double maxScroll() {
        return Math.max(0.0D, listEntryCount() * (double) listRowHeight() - listH);
    }

    private void onActionPressed() {
        if (view == View.CHESTS) {
            S2CSyncEconomyPacket.ChestTierInfo tier = selectedChest();
            if (tier != null && chestOpenCooldownTicks == 0) {
                SkyllaNetwork.CHANNEL.sendToServer(new C2SOpenChestPacket(tier.id()));
                chestOpenCooldownTicks = CHEST_OPEN_CLIENT_COOLDOWN_TICKS;
            }
            return;
        }
        RuneDefinition def = selectedDefinition();
        if (def == null) {
            return;
        }
        ClientRuneSnapshot snapshot = ClientProfileCache.get();
        if (view == View.STORE) {
            SkyllaNetwork.CHANNEL.sendToServer(new C2SPurchaseRunePacket(def.id()));
            return;
        }
        if (snapshot.revision() < 0L || !snapshot.isOwned(def.id()) || !SkyllaConfig.requireActivation()) {
            return;
        }
        boolean nextActive = !snapshot.isExplicitlyActive(def.id());
        SkyllaNetwork.CHANNEL.sendToServer(new C2SSetRuneActivePacket(def.id(), nextActive));
    }

    private void sendSell(final C2SSellItemsPacket.Mode mode, final int slot) {
        if (mode != C2SSellItemsPacket.Mode.SELL_ALL_VALUABLES && slot < 0) {
            return;
        }
        SkyllaNetwork.CHANNEL.sendToServer(new C2SSellItemsPacket(mode, slot));
    }

    private boolean isRuneKnownDisabled(final RuneDefinition def, final ClientEconomySnapshot economy) {
        if (economy.synced()) {
            return !economy.isRuneEnabled(def.id());
        }
        return Minecraft.getInstance().hasSingleplayerServer() && !RuneMetadataService.isEnabled(def);
    }

    private void updateDynamicButtons(final ClientRuneSnapshot snapshot, final ClientEconomySnapshot economy) {
        if (view == View.SELL) {
            updateSellButtons(snapshot, economy);
            return;
        }
        if (actionButton == null) {
            return;
        }
        RuneDefinition def = selectedDefinition();
        if (view == View.STORE) {
            updateStoreButton(actionButton, def, snapshot, economy);
            return;
        }
        if (view == View.CHESTS) {
            updateChestButton(actionButton, selectedChest(), snapshot, economy);
            return;
        }
        if (snapshot.revision() < 0L) {
            actionButton.setMessage(Component.translatable("gui.skylla.syncing"));
            actionButton.active = false;
        } else if (def == null) {
            actionButton.setMessage(Component.empty());
            actionButton.active = false;
        } else if (!snapshot.isDiscovered(def.id())) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.undiscovered"));
            actionButton.active = false;
        } else if (!snapshot.isOwned(def.id())) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.not_owned"));
            actionButton.active = false;
        } else if (isRuneKnownDisabled(def, economy)) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.disabled"));
            actionButton.active = false;
        } else if (!SkyllaConfig.requireActivation()) {
            actionButton.setMessage(Component.translatable("gui.skylla.status.always_active"));
            actionButton.active = false;
        } else if (snapshot.isExplicitlyActive(def.id())) {
            actionButton.setMessage(Component.translatable("gui.skylla.action.deactivate"));
            actionButton.active = true;
        } else {
            actionButton.setMessage(Component.translatable("gui.skylla.action.activate"));
            actionButton.active = true;
        }
    }

    private void updateStoreButton(
            final RuneMenuButton button,
            @Nullable final RuneDefinition def,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy) {
        if (!economy.synced() || snapshot.revision() < 0L) {
            button.setMessage(Component.translatable("gui.skylla.syncing"));
            button.active = false;
        } else if (!economy.storeEnabled()) {
            button.setMessage(Component.translatable("gui.skylla.store.disabled"));
            button.active = false;
        } else if (def == null) {
            button.setMessage(Component.empty());
            button.active = false;
        } else if (snapshot.isOwned(def.id())) {
            button.setMessage(Component.translatable("gui.skylla.store.owned"));
            button.active = false;
        } else {
            var listing = economy.listing(def.id()).orElse(null);
            if (listing == null || !listing.purchasable()) {
                button.setMessage(Component.translatable("gui.skylla.store.unavailable"));
                button.active = false;
            } else if (!listing.enabled()) {
                button.setMessage(Component.translatable("gui.skylla.status.disabled"));
                button.active = false;
            } else if (snapshot.runicCoins() < listing.price()) {
                button.setMessage(Component.translatable("gui.skylla.store.need_more",
                        formatCoins(listing.price() - snapshot.runicCoins())));
                button.active = false;
            } else {
                button.setMessage(listing.price() == 0L
                        ? Component.translatable("gui.skylla.store.claim_free")
                        : Component.translatable("gui.skylla.store.buy_for", formatCoins(listing.price())));
                button.active = true;
            }
        }
    }

    private static long effectiveTierTotalWeight(
            final S2CSyncEconomyPacket.ChestTierInfo tier,
            final ClientEconomySnapshot economy) {
        long sum = (long) tier.cashback0Weight() + tier.cashback20Weight() + tier.cashback50Weight();
        for (var entry : tier.runeWeights().entrySet()) {
            if (entry.getValue() > 0 && RuneRegistry.contains(entry.getKey()) && economy.isRuneEnabled(entry.getKey())) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    private void updateChestButton(
            final RuneMenuButton button,
            @Nullable final S2CSyncEconomyPacket.ChestTierInfo tier,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy) {
        if (!economy.synced() || snapshot.revision() < 0L) {
            button.setMessage(Component.translatable("gui.skylla.syncing"));
            button.active = false;
        } else if (!economy.chestsEnabled()) {
            button.setMessage(Component.translatable("gui.skylla.chest.disabled"));
            button.active = false;
        } else if (tier == null) {
            button.setMessage(Component.empty());
            button.active = false;
        } else if (!tier.enabled()) {
            button.setMessage(Component.translatable("gui.skylla.status.disabled"));
            button.active = false;
        } else if (effectiveTierTotalWeight(tier, economy) <= 0L) {
            button.setMessage(Component.translatable("gui.skylla.chest.empty_table"));
            button.active = false;
        } else if (snapshot.runicCoins() < tier.price()) {
            button.setMessage(Component.translatable("gui.skylla.store.need_more",
                    formatCoins(tier.price() - snapshot.runicCoins())));
            button.active = false;
        } else if (chestOpenCooldownTicks > 0) {
            button.setMessage(Component.translatable("gui.skylla.chest.opening"));
            button.active = false;
        } else {
            button.setMessage(tier.price() == 0L
                    ? Component.translatable("gui.skylla.chest.open_free")
                    : Component.translatable("gui.skylla.chest.open_for", formatCoins(tier.price())));
            button.active = true;
        }
    }

    private boolean canPlayerSell(final ClientEconomySnapshot economy) {
        Minecraft mc = Minecraft.getInstance();
        if (!economy.synced() || !economy.sellingEnabled() || mc.player == null) {
            return false;
        }
        return !(mc.player.isSpectator() || (mc.player.isCreative() && !economy.allowCreative()));
    }

    private long totalSellablePayout(final ClientEconomySnapshot economy) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return 0L;
        }
        long total = 0L;
        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            SaleQuote quote = economy.quote(stack, stack.getCount());
            if (quote.sellable()) {
                total = saturatingPreviewAdd(total, quote.stackPayout());
            }
        }
        return total;
    }

    private static long saturatingPreviewAdd(final long a, final long b) {
        return b > 0L && a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    private void updateSellButtons(final ClientRuneSnapshot snapshot, final ClientEconomySnapshot economy) {
        if (sellOneButton == null || sellStackButton == null || sellAllButton == null) {
            return;
        }
        boolean canSell = canPlayerSell(economy);
        Minecraft mc = Minecraft.getInstance();
        SaleQuote selectedQuote = null;
        if (canSell && mc.player != null && selectedSlot >= 0 && selectedSlot < mc.player.getInventory().items.size()) {
            ItemStack stack = mc.player.getInventory().getItem(selectedSlot);
            selectedQuote = economy.quote(stack, stack.getCount());
        }
        boolean hasSelected = selectedQuote != null && selectedQuote.sellable();
        sellOneButton.active = hasSelected;
        sellStackButton.active = hasSelected;

        long totalPayout = canSell ? totalSellablePayout(economy) : 0L;
        sellAllButton.active = canSell && totalPayout > 0L;
        if (!economy.synced()) {
            sellAllButton.setMessage(Component.translatable("gui.skylla.syncing"));
        } else if (!economy.sellingEnabled()) {
            sellAllButton.setMessage(Component.translatable("gui.skylla.sell.disabled"));
        } else {
            sellAllButton.setMessage(Component.translatable("gui.skylla.sell.all_for", formatCoins(totalPayout)));
        }
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        this.renderBackground(g);
        RuneTheme.drawPanel(g, left, top, panelW, panelH);

        ClientRuneSnapshot snapshot = ClientProfileCache.get();
        ClientEconomySnapshot economy = ClientEconomyCache.get();

        renderHeader(g, snapshot);
        updateDynamicButtons(snapshot, economy);
        super.render(g, mouseX, mouseY, partialTick);

        switch (view) {
            case COLLECTION -> {
                renderRuneList(g, snapshot, economy, mouseX, mouseY);
                g.fill(detailX - 4, listTop, detailX - 3, contentBottom, RuneTheme.DIVIDER);
                renderCollectionDetails(g, snapshot, economy);
            }
            case STORE -> {
                renderStoreList(g, snapshot, economy, mouseX, mouseY);
                g.fill(detailX - 4, listTop, detailX - 3, contentBottom, RuneTheme.DIVIDER);
                renderStoreDetails(g, snapshot, economy);
            }
            case CHESTS -> {
                renderChestList(g, snapshot, economy, mouseX, mouseY);
                g.fill(detailX - 4, listTop, detailX - 3, contentBottom, RuneTheme.DIVIDER);
                renderChestDetails(g, snapshot, economy);
            }
            case SELL -> {
                renderSellGrid(g, economy, mouseX, mouseY);
                g.fill(detailX - 4, contentTop, detailX - 3, contentBottom, RuneTheme.DIVIDER);
                renderSellDetails(g, economy);
            }
        }
        renderViewTooltips(g, snapshot, economy, mouseX, mouseY);
    }

    private void renderHeader(final GuiGraphics g, final ClientRuneSnapshot snapshot) {
        g.fill(left + 2, top + 2, left + panelW - 2, top + HEADER_H, RuneTheme.HEADER_BG);
        g.fill(left + 2, top + HEADER_H, left + panelW - 2, top + HEADER_H + 1, RuneTheme.BORDER_MID);

        g.drawString(this.font, Component.literal("SKYLLA").withStyle(ChatFormatting.BOLD),
                left + 10, top + 5, RuneTheme.ACCENT_PURPLE, true);

        Component subtitle = switch (view) {
            case COLLECTION -> Component.translatable("gui.skylla.collection_progress",
                    snapshot.ownedRunes().size(), RuneRegistry.size(), snapshot.activeRunes().size());
            case STORE -> Component.translatable("gui.skylla.store.subtitle");
            case CHESTS -> Component.translatable("gui.skylla.chest.subtitle");
            case SELL -> Component.translatable("gui.skylla.sell.subtitle");
        };
        g.drawString(this.font, subtitle, left + 10, top + 16, RuneTheme.TEXT_MUTED, false);

        Component coinsText = Component.literal(formatCoins(snapshot.runicCoins()));
        int textW = this.font.width(coinsText);
        coinBoxW = textW + 14;
        coinBoxX = left + panelW - 22 - coinBoxW;
        int coinY = top + 7;
        g.fill(coinBoxX - 2, coinY - 2, coinBoxX + coinBoxW, coinY + 10, RuneTheme.PANEL_INNER);
        g.fill(coinBoxX + 1, coinY + 1, coinBoxX + 5, coinY + 7, RuneTheme.COIN_GOLD);
        g.fill(coinBoxX + 2, coinY + 2, coinBoxX + 4, coinY + 6, 0xFF8A5A1D);
        g.drawString(this.font, coinsText, coinBoxX + 8, coinY, RuneTheme.COIN_GOLD, false);
    }

    // ------------------------------------------------------------------ Collection & Store lists

    private void renderRuneList(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        g.fill(listX, listTop, listX + listW, listTop + listH, RuneTheme.PANEL_INNER);
        int hoveredIndex = isInsideList(mouseX, mouseY) ? rowIndexAt(mouseY) : -1;

        g.enableScissor(listX, listTop, listX + listW, listTop + listH);
        if (visibleRunes.isEmpty()) {
            g.drawString(this.font, Component.translatable("gui.skylla.empty_category"),
                    listX + 4, listTop + 6, RuneTheme.TEXT_MUTED, false);
        }
        for (int i = 0; i < visibleRunes.size(); i++) {
            int rowY = listTop + i * ROW_H - (int) scrollOffset;
            if (rowY + ROW_H <= listTop || rowY >= listTop + listH) {
                continue;
            }
            RuneDefinition def = visibleRunes.get(i);
            boolean discovered = snapshot.isDiscovered(def.id());
            boolean selected = def.id().equals(selectedRune);
            boolean disabled = isRuneKnownDisabled(def, economy);

            drawRowBackground(g, rowY, selected, i == hoveredIndex,
                    discovered ? def.accentColor() : def.category().accentColor());
            RuneTheme.drawRuneIcon16(g, discovered ? def.icon() : RuneTheme.UNKNOWN_RUNE_ICON, listX + 4, rowY + 3);

            Component name = discovered
                    ? Component.translatable(def.translationKey())
                    : Component.translatable("gui.skylla.unknown_name");
            int nameColor = disabled ? RuneTheme.TEXT_LOCKED
                    : discovered ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED;
            drawTrimmed(g, name, listX + 23, rowY + 7, listW - 34, nameColor);

            int statusColor = disabled ? RuneTheme.STATUS_LOCKED : statusColor(snapshot, def.id());
            g.fill(listX + listW - 8, rowY + 9, listX + listW - 4, rowY + 13, statusColor);
        }
        g.disableScissor();
        renderScrollbar(g);
    }

    private void renderStoreList(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        g.fill(listX, listTop, listX + listW, listTop + listH, RuneTheme.PANEL_INNER);
        int hoveredIndex = isInsideList(mouseX, mouseY) ? rowIndexAt(mouseY) : -1;

        g.enableScissor(listX, listTop, listX + listW, listTop + listH);
        if (!economy.synced()) {
            g.drawString(this.font, Component.translatable("gui.skylla.syncing"),
                    listX + 6, listTop + 6, RuneTheme.TEXT_MUTED, false);
        } else if (visibleRunes.isEmpty()) {
            g.drawString(this.font, Component.translatable("gui.skylla.store.empty"),
                    listX + 4, listTop + 6, RuneTheme.TEXT_MUTED, false);
        }
        for (int i = 0; i < visibleRunes.size(); i++) {
            int rowY = listTop + i * ROW_H - (int) scrollOffset;
            if (rowY + ROW_H <= listTop || rowY >= listTop + listH) {
                continue;
            }
            RuneDefinition def = visibleRunes.get(i);
            boolean selected = def.id().equals(selectedRune);
            drawRowBackground(g, rowY, selected, i == hoveredIndex, def.accentColor());
            RuneTheme.drawRuneIcon16(g, def.icon(), listX + 4, rowY + 3);

            var listing = economy.listing(def.id()).orElse(null);
            boolean owned = snapshot.isOwned(def.id());
            boolean enabled = listing == null || listing.enabled();
            int nameColor = enabled ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED;
            drawTrimmed(g, Component.translatable(def.translationKey()), listX + 22, rowY + 3, listW - 26, nameColor);

            Component priceLabel;
            int priceColor;
            if (owned) {
                priceLabel = Component.translatable("gui.skylla.store.owned");
                priceColor = RuneTheme.STATUS_ACTIVE;
            } else if (!enabled) {
                priceLabel = Component.translatable("gui.skylla.status.disabled");
                priceColor = RuneTheme.TEXT_LOCKED;
            } else {
                long price = listing != null ? listing.price() : RuneMetadataService.storePrice(def);
                priceLabel = Component.literal(price == 0L
                        ? Component.translatable("gui.skylla.store.free").getString()
                        : formatCoins(price));
                priceColor = snapshot.runicCoins() >= price ? RuneTheme.COIN_GOLD : 0xFFE07A7A;
            }
            g.drawString(this.font, priceLabel, listX + 22, rowY + 12, priceColor, false);
        }
        g.disableScissor();
        renderScrollbar(g);
    }

    private void renderChestList(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        g.fill(listX, listTop, listX + listW, listTop + listH, RuneTheme.PANEL_INNER);
        int hoveredIndex = isInsideList(mouseX, mouseY) ? rowIndexAt(mouseY) : -1;

        g.enableScissor(listX, listTop, listX + listW, listTop + listH);
        if (!economy.synced()) {
            g.drawString(this.font, Component.translatable("gui.skylla.syncing"),
                    listX + 6, listTop + 6, RuneTheme.TEXT_MUTED, false);
        } else if (visibleChests.isEmpty()) {
            g.drawString(this.font, Component.translatable("gui.skylla.chest.empty"),
                    listX + 4, listTop + 6, RuneTheme.TEXT_MUTED, false);
        }
        for (int i = 0; i < visibleChests.size(); i++) {
            int rowY = listTop + i * CHEST_ROW_H - (int) scrollOffset;
            if (rowY + CHEST_ROW_H <= listTop || rowY >= listTop + listH) {
                continue;
            }
            S2CSyncEconomyPacket.ChestTierInfo tier = visibleChests.get(i);
            boolean selected = tier.id().equals(selectedChestTier);
            drawRowBackground(g, rowY, selected, i == hoveredIndex, tier.accentColor());
            RuneTheme.drawRuneIcon16(g, resolveChestIcon(tier.icon()), listX + 4, rowY + 7);

            int nameColor = tier.enabled() ? RuneTheme.opaque(tier.accentColor()) : RuneTheme.TEXT_LOCKED;
            drawTrimmed(g, Component.translatable(tier.translationKey()),
                    listX + 23, rowY + 4, listW - 26, nameColor);

            long total = effectiveTierTotalWeight(tier, economy);
            long runeSum = 0L;
            for (var entry : tier.runeWeights().entrySet()) {
                if (entry.getValue() > 0 && RuneRegistry.contains(entry.getKey()) && economy.isRuneEnabled(entry.getKey())) {
                    runeSum += entry.getValue();
                }
            }
            double runeChance = total <= 0L ? 0.0D : runeSum * 100.0D / total;
            Component price = Component.literal(formatCoins(tier.price()));
            int priceColor = !tier.enabled() ? RuneTheme.TEXT_LOCKED
                    : snapshot.runicCoins() >= tier.price() ? RuneTheme.COIN_GOLD : 0xFFE07A7A;
            int priceW = this.font.width(price);
            drawTrimmed(g, price, listX + 23, rowY + 19, Math.max(24, listW - 28), priceColor);

            Component chanceLabel = Component.translatable("gui.skylla.chest.rune_chance_short",
                    String.format(Locale.ROOT, "%.0f%%", runeChance));
            int chanceW = this.font.width(chanceLabel);
            int chanceX = listX + listW - 4 - chanceW;
            if (chanceX >= listX + 23 + Math.min(priceW, listW - 28) + 4) {
                g.drawString(this.font, chanceLabel, chanceX, rowY + 19,
                        tier.enabled() ? RuneTheme.TEXT_SECONDARY : RuneTheme.TEXT_LOCKED, false);
            }
        }
        g.disableScissor();
        renderScrollbar(g);
    }

    private static ResourceLocation resolveChestIcon(final ResourceLocation preferred) {
        return Minecraft.getInstance().getResourceManager().getResource(preferred).isPresent()
                ? preferred : RuneTheme.UNKNOWN_RUNE_ICON;
    }

    private void drawRowBackground(
            final GuiGraphics g,
            final int rowY,
            final boolean selected,
            final boolean hovered,
            final int accentRgb) {
        int rh = listRowHeight();
        int bg = selected ? RuneTheme.ROW_SELECTED : hovered ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;
        g.fill(listX + 1, rowY + 1, listX + listW - 1, rowY + rh - 1, bg);
        if (selected) {
            g.fill(listX + 1, rowY + 1, listX + 3, rowY + rh - 1, RuneTheme.opaque(accentRgb));
        }
    }

    private void renderScrollbar(final GuiGraphics g) {
        g.fill(scrollbarX, listTop, scrollbarX + 2, listTop + listH, RuneTheme.DIVIDER);
        double max = maxScroll();
        if (max > 0.0D) {
            int thumbH = Math.max(12, (int) ((long) listH * listH / Math.max(1L, (long) listEntryCount() * listRowHeight())));
            int travel = Math.max(1, listH - thumbH);
            int thumbY = listTop + (int) Math.round((scrollOffset / max) * travel);
            g.fill(scrollbarX - 1, thumbY, scrollbarX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }
    }

    private int statusColor(final ClientRuneSnapshot snapshot, final ResourceLocation id) {
        if (snapshot.isEffectivelyActive(id, SkyllaConfig.requireActivation())) {
            return RuneTheme.STATUS_ACTIVE;
        }
        if (snapshot.isOwned(id)) {
            return RuneTheme.STATUS_OWNED;
        }
        if (snapshot.isDiscovered(id)) {
            return RuneTheme.STATUS_DISCOVERED;
        }
        return RuneTheme.STATUS_LOCKED;
    }

    // ------------------------------------------------------------------ Collection details

    private void renderCollectionDetails(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy) {
        RuneDefinition def = selectedDefinition();
        if (def == null) {
            g.drawString(this.font, Component.translatable("gui.skylla.no_selection"),
                    detailX + 2, listTop + 6, RuneTheme.TEXT_MUTED, false);
            return;
        }

        boolean discovered = snapshot.isDiscovered(def.id());
        boolean owned = snapshot.isOwned(def.id());
        boolean active = snapshot.isEffectivelyActive(def.id(), SkyllaConfig.requireActivation());
        int maxTextBottom = (actionButton != null ? actionButton.getY() : contentBottom) - 4;

        int y = drawRuneIdentityHeader(g, def, discovered, listTop);
        Component statusLine = discovered
                ? Component.translatable(isRuneKnownDisabled(def, economy) ? "gui.skylla.status.disabled"
                        : active ? "state.skylla.active"
                        : owned ? "state.skylla.inactive" : "state.skylla.discovered_only")
                : Component.translatable("gui.skylla.status.undiscovered");
        int stateColor = !discovered || isRuneKnownDisabled(def, economy)
                ? RuneTheme.TEXT_LOCKED : statusColor(snapshot, def.id());
        y = drawWrapped(g, statusLine, detailX + 1, y, detailW - 2, maxTextBottom, stateColor);
        y += 3;

        if (!discovered) {
            y = drawWrapped(g, Component.translatable("rune.skylla.unknown.desc"),
                    detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_SECONDARY);
            y += 4;
            String hintKey = economy.synced()
                    ? economy.discoveryHintKey(def.id(), def.defaultDiscoveryHintKey())
                    : def.defaultDiscoveryHintKey();
            Component hint = Component.translatable("gui.skylla.discovery_hint",
                    Component.translatable(hintKey)).withStyle(ChatFormatting.ITALIC);
            y = drawWrapped(g, hint, detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_MUTED);
            if (economy.synced() && economy.isPurchasable(def.id()) && y + font.lineHeight <= maxTextBottom) {
                drawWrapped(g, Component.translatable("gui.skylla.store.available_in_store",
                        formatCoins(economy.storePrice(def.id()))),
                        detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.COIN_GOLD);
            }
            return;
        }
        drawRuneDescriptionAndStats(g, def, y, maxTextBottom);
    }

    /** Draws 32x32 icon + name/rarity/category + divider; returns first Y below the divider. */
    private int drawRuneIdentityHeader(
            final GuiGraphics g,
            final RuneDefinition def,
            final boolean revealed,
            final int startY) {
        RuneTheme.drawRuneIcon32(g, revealed ? def.icon() : RuneTheme.UNKNOWN_RUNE_ICON, detailX + 1, startY + 1);
        g.renderOutline(detailX, startY, 34, 34, RuneTheme.BORDER_MID);

        int textX = detailX + 39;
        int textW = Math.max(20, detailW - 39);
        Component title = revealed
                ? Component.translatable(def.translationKey())
                : Component.translatable("gui.skylla.unknown_name");
        int titleColor = revealed ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED;
        drawTrimmed(g, title, textX, startY + 1, textW, titleColor);
        drawTrimmed(g, revealed ? Component.translatable(def.rarity().translationKey()) : Component.literal("???"),
                textX, startY + 12, textW,
                revealed ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_MUTED);
        drawTrimmed(g, Component.translatable(def.category().translationKey()),
                textX, startY + 23, textW, RuneTheme.TEXT_SECONDARY);

        int dividerY = startY + 37;
        g.fill(detailX, dividerY, detailX + detailW, dividerY + 1, RuneTheme.DIVIDER);
        return dividerY + 5;
    }

    private int drawRuneDescriptionAndStats(
            final GuiGraphics g,
            final RuneDefinition def,
            final int startY,
            final int maxTextBottom) {
        int y = drawWrapped(g, Component.translatable(def.descriptionKey()),
                detailX + 1, startY, detailW - 2, maxTextBottom, RuneTheme.TEXT_PRIMARY);
        y += 4;

        if (def.ability() != null) {
            for (Component stat : def.ability().statLines()) {
                if (y + font.lineHeight > maxTextBottom) {
                    break;
                }
                y = drawWrapped(g, stat, detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.STATUS_ACTIVE);
            }
            if (y + font.lineHeight <= maxTextBottom && def.ability().isOffensive()) {
                Component projectileNote = Component.translatable(def.ability().allowsProjectiles()
                        ? "gui.skylla.projectiles.yes" : "gui.skylla.projectiles.no");
                y = drawWrapped(g, projectileNote, detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_MUTED);
            }
        }
        return y;
    }

    // ------------------------------------------------------------------ Store details

    private void renderStoreDetails(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy) {
        if (!economy.storeEnabled()) {
            drawWrapped(g, Component.translatable("gui.skylla.store.disabled_long"),
                    detailX + 2, listTop + 6, detailW - 4, contentBottom, RuneTheme.TEXT_MUTED);
            return;
        }
        RuneDefinition def = selectedDefinition();
        if (def == null) {
            drawWrapped(g, Component.translatable("gui.skylla.store.select_prompt"),
                    detailX + 2, listTop + 6, detailW - 4, contentBottom, RuneTheme.TEXT_MUTED);
            return;
        }

        int maxTextBottom = (actionButton != null ? actionButton.getY() : contentBottom) - 4;
        int y = drawRuneIdentityHeader(g, def, true, listTop);
        y = drawRuneDescriptionAndStats(g, def, y, maxTextBottom - 24);

        var listing = economy.listing(def.id()).orElse(null);
        if (listing != null && y + font.lineHeight <= maxTextBottom) {
            Component priceLine = listing.price() == 0L
                    ? Component.translatable("gui.skylla.store.free")
                    : Component.translatable("gui.skylla.store.price_line", formatCoins(listing.price()));
            y = drawWrapped(g, priceLine, detailX + 1, y + 2, detailW - 2, maxTextBottom, RuneTheme.COIN_GOLD);

            if (snapshot.isOwned(def.id())) {
                drawWrapped(g, Component.translatable("gui.skylla.store.already_in_collection"),
                        detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.STATUS_ACTIVE);
            } else if (snapshot.runicCoins() >= listing.price()) {
                drawWrapped(g, Component.translatable("gui.skylla.store.balance_after",
                        formatCoins(snapshot.runicCoins() - listing.price())),
                        detailX + 1, y, detailW - 2, maxTextBottom, RuneTheme.TEXT_SECONDARY);
            } else {
                drawWrapped(g, Component.translatable("gui.skylla.store.missing",
                        formatCoins(listing.price() - snapshot.runicCoins())),
                        detailX + 1, y, detailW - 2, maxTextBottom, 0xFFE07A7A);
            }
        }
    }

    // ------------------------------------------------------------------ Chest details

    private void renderChestDetails(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy) {
        if (!economy.synced()) {
            drawWrapped(g, Component.translatable("gui.skylla.syncing"),
                    detailX + 2, listTop + 6, detailW - 4, contentBottom, RuneTheme.TEXT_MUTED);
            return;
        }
        if (!economy.chestsEnabled()) {
            drawWrapped(g, Component.translatable("gui.skylla.chest.disabled_long"),
                    detailX + 2, listTop + 6, detailW - 4, contentBottom, RuneTheme.TEXT_MUTED);
            return;
        }
        S2CSyncEconomyPacket.ChestTierInfo tier = selectedChest();
        if (tier == null) {
            drawWrapped(g, Component.translatable("gui.skylla.chest.select_prompt"),
                    detailX + 2, listTop + 6, detailW - 4, contentBottom, RuneTheme.TEXT_MUTED);
            return;
        }

        ClientEconomyCache.ChestReveal freshReveal = ClientEconomyCache.lastChestReveal();
        // Reserve space above the Open button for the latest reveal banner when present.
        int revealReserve = freshReveal != null ? 34 : 0;
        int maxTextBottom = (actionButton != null ? actionButton.getY() : contentBottom) - 4 - revealReserve;

        // Identity header: 32x32 chest medallion + name / price / balance.
        RuneTheme.drawRuneIcon32(g, resolveChestIcon(tier.icon()), detailX + 1, listTop + 1);
        g.renderOutline(detailX, listTop, 34, 34, RuneTheme.opaque(tier.accentColor()));
        int textX = detailX + 39;
        int textW = Math.max(20, detailW - 39);
        drawTrimmed(g, Component.translatable(tier.translationKey()),
                textX, listTop + 1, textW, tier.enabled() ? RuneTheme.opaque(tier.accentColor()) : RuneTheme.TEXT_LOCKED);
        drawTrimmed(g, Component.translatable("gui.skylla.chest.price_line", formatCoins(tier.price())),
                textX, listTop + 12, textW, RuneTheme.COIN_GOLD);
        Component balanceNote = snapshot.runicCoins() >= tier.price()
                ? Component.translatable("gui.skylla.store.balance_after", formatCoins(snapshot.runicCoins() - tier.price()))
                : Component.translatable("gui.skylla.store.missing", formatCoins(tier.price() - snapshot.runicCoins()));
        drawTrimmed(g, balanceNote, textX, listTop + 23, textW,
                snapshot.runicCoins() >= tier.price() ? RuneTheme.TEXT_SECONDARY : 0xFFE07A7A);

        int dividerY = listTop + 37;
        g.fill(detailX, dividerY, detailX + detailW, dividerY + 1, RuneTheme.DIVIDER);
        int y = drawWrapped(g, Component.translatable(tier.descriptionKey()),
                detailX + 1, dividerY + 4, detailW - 2, maxTextBottom, RuneTheme.TEXT_SECONDARY);
        y += 2;

        // Exact server-synced drop table (filtered to enabled runes on the client too).
        long total = effectiveTierTotalWeight(tier, economy);
        if (total > 0L && y + font.lineHeight <= maxTextBottom) {
            for (var entry : tier.runeWeights().entrySet()) {
                RuneDefinition rune = RuneRegistry.get(entry.getKey()).orElse(null);
                if (rune == null || entry.getValue() <= 0 || !economy.isRuneEnabled(entry.getKey())
                        || y + font.lineHeight > maxTextBottom) {
                    continue;
                }
                boolean owned = snapshot.isOwned(rune.id());
                RuneTheme.drawRuneIcon16(g, rune.icon(), detailX + 1, y - 3);
                Component line = Component.translatable("gui.skylla.chest.odds_rune",
                        Component.translatable(rune.translationKey()),
                        formatPercent(entry.getValue() * 100.0D / total));
                g.drawString(this.font, line, detailX + 18, y,
                        RuneTheme.opaque(rune.rarity().accentColor()), false);
                if (owned) {
                    g.drawString(this.font, Component.translatable("gui.skylla.chest.owned_tag"),
                            detailX + detailW - 30, y, RuneTheme.STATUS_OWNED, false);
                }
                y += font.lineHeight + 2;
            }

            int[] weights = {tier.cashback0Weight(), tier.cashback20Weight(), tier.cashback50Weight()};
            int[] percents = {0, 20, 50};
            for (int i = 0; i < weights.length; i++) {
                if (weights[i] <= 0 || y + font.lineHeight > maxTextBottom) {
                    continue;
                }
                Component cb = Component.translatable("gui.skylla.chest.odds_cashback",
                        percents[i], formatCoins(tier.price() * percents[i] / 100L),
                        formatPercent(weights[i] * 100.0D / total));
                g.drawString(this.font, cb, detailX + 1, y,
                        i == 0 ? RuneTheme.TEXT_MUTED : RuneTheme.COIN_GOLD, false);
                y += font.lineHeight + 2;
            }
            if (y + font.lineHeight <= maxTextBottom) {
                g.drawString(this.font, Component.translatable("gui.skylla.chest.duplicate_rule",
                        tier.duplicateCashbackPercent(),
                        formatCoins(tier.price() * tier.duplicateCashbackPercent() / 100L)),
                        detailX + 1, y, RuneTheme.TEXT_MUTED, false);
            }
        }

        if (freshReveal != null) {
            renderChestReveal(g, freshReveal.packet(), actionButton != null ? actionButton.getY() - 31 : contentBottom - 49);
        }
    }

    private void renderChestReveal(final GuiGraphics g, final S2CChestOpenedPacket reveal, final int y) {
        int h = 28;
        int accent = reveal.runeUnlocked() ? RuneTheme.STATUS_ACTIVE
                : reveal.cashbackCoins() > 0L ? RuneTheme.COIN_GOLD : RuneTheme.BORDER_MID;
        g.fill(detailX, y, detailX + detailW, y + h, RuneTheme.BORDER_DARK);
        g.fill(detailX + 1, y + 1, detailX + detailW - 1, y + h - 1, RuneTheme.PANEL_INNER);
        g.fill(detailX + 1, y + 1, detailX + 3, y + h - 1, accent);

        if (reveal.runeUnlocked() && reveal.runeId() != null) {
            RuneDefinition rune = RuneRegistry.get(reveal.runeId()).orElse(null);
            ResourceLocation icon = rune != null ? rune.icon() : RuneTheme.UNKNOWN_RUNE_ICON;
            RuneTheme.drawRuneIcon16(g, icon, detailX + 5, y + 6);
            g.drawString(this.font, Component.translatable("gui.skylla.chest.reveal_rune"),
                    detailX + 24, y + 4, RuneTheme.STATUS_ACTIVE, false);
            Component runeName = rune != null
                    ? Component.translatable(rune.translationKey()) : Component.literal(reveal.runeId().toString());
            int nameColor = rune != null ? RuneTheme.opaque(rune.rarity().accentColor()) : RuneTheme.TEXT_PRIMARY;
            drawTrimmed(g, runeName, detailX + 24, y + 16, detailW - 27, nameColor);
        } else if (reveal.duplicateRefund()) {
            g.drawString(this.font, Component.translatable("gui.skylla.chest.reveal_duplicate",
                    reveal.cashbackPercent()), detailX + 6, y + 4, RuneTheme.COIN_GOLD, false);
            drawTrimmed(g, Component.translatable("gui.skylla.chest.reveal_coins", formatCoins(reveal.cashbackCoins())),
                    detailX + 6, y + 16, detailW - 9, RuneTheme.TEXT_PRIMARY);
        } else if (reveal.cashbackPercent() > 0) {
            g.drawString(this.font, Component.translatable("gui.skylla.chest.reveal_cashback",
                    reveal.cashbackPercent()), detailX + 6, y + 4, RuneTheme.COIN_GOLD, false);
            drawTrimmed(g, Component.translatable("gui.skylla.chest.reveal_coins", formatCoins(reveal.cashbackCoins())),
                    detailX + 6, y + 16, detailW - 9, RuneTheme.TEXT_PRIMARY);
        } else {
            g.drawString(this.font, Component.translatable("gui.skylla.chest.reveal_empty"),
                    detailX + 6, y + 4, RuneTheme.TEXT_MUTED, false);
            drawTrimmed(g, Component.translatable("gui.skylla.chest.reveal_empty_sub"),
                    detailX + 6, y + 16, detailW - 9, RuneTheme.TEXT_SECONDARY);
        }
    }

    private static String formatPercent(final double value) {
        return String.format(Locale.ROOT, "%.1f%%", value);
    }

    // ------------------------------------------------------------------ Sell view

    /** Maps (row, col) in the 9x4 grid to vanilla main-inventory index (9..35 top, 0..8 hotbar). */
    private static int gridSlotIndex(final int row, final int col) {
        return row < 3 ? 9 + row * 9 + col : col;
    }

    private static int slotCellY(final int gridOriginY, final int row) {
        return gridOriginY + row * SLOT_STEP + (row == 3 ? 4 : 0);
    }

    private int hoveredGridSlot(final double mouseX, final double mouseY) {
        for (int row = 0; row < 4; row++) {
            int cy = slotCellY(gridY, row);
            if (mouseY < cy || mouseY >= cy + SLOT_STEP) {
                continue;
            }
            for (int col = 0; col < 9; col++) {
                int cx = gridX + col * SLOT_STEP;
                if (mouseX >= cx && mouseX < cx + SLOT_STEP) {
                    return gridSlotIndex(row, col);
                }
            }
        }
        return -1;
    }

    private void renderSellGrid(
            final GuiGraphics g,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int hoveredSlot = hoveredGridSlot(mouseX, mouseY);

        for (int row = 0; row < 4; row++) {
            int cy = slotCellY(gridY, row);
            for (int col = 0; col < 9; col++) {
                int cx = gridX + col * SLOT_STEP;
                int slot = gridSlotIndex(row, col);
                ItemStack stack = mc.player != null ? mc.player.getInventory().getItem(slot) : ItemStack.EMPTY;
                boolean selected = slot == selectedSlot;
                boolean hovered = slot == hoveredSlot;
                boolean sellable = !stack.isEmpty() && economy.quote(stack, stack.getCount()).sellable();

                int border = selected ? RuneTheme.COIN_GOLD
                        : hovered ? RuneTheme.BORDER_LIGHT : RuneTheme.BORDER_MID;
                int bg = hovered || selected ? RuneTheme.ROW_HOVER : 0xFF17141F;
                g.fill(cx, cy, cx + SLOT_STEP, cy + SLOT_STEP, border);
                g.fill(cx + 1, cy + 1, cx + SLOT_STEP - 1, cy + SLOT_STEP - 1, bg);

                if (!stack.isEmpty()) {
                    g.renderItem(stack, cx + 1, cy + 1);
                    g.renderItemDecorations(this.font, stack, cx + 1, cy + 1);
                    if (!sellable) {
                        // Dark veil makes protected/unsellable items visually distinct from sellable loot.
                        g.fill(cx + 1, cy + 1, cx + SLOT_STEP - 1, cy + SLOT_STEP - 1, 0x99100D16);
                    } else {
                        g.fill(cx + SLOT_STEP - 4, cy + 2, cx + SLOT_STEP - 2, cy + 4, RuneTheme.COIN_GOLD);
                    }
                }
                if (selected) {
                    g.renderOutline(cx, cy, SLOT_STEP, SLOT_STEP, RuneTheme.COIN_GOLD);
                }
            }
        }

        int hintY = slotCellY(gridY, 3) + SLOT_STEP + 6;
        drawWrapped(g, Component.translatable("gui.skylla.sell.hint_click"),
                gridX + 1, hintY, 9 * SLOT_STEP - 2, contentBottom, RuneTheme.TEXT_SECONDARY);
        drawWrapped(g, Component.translatable("gui.skylla.sell.hint_shift"),
                gridX + 1, hintY + 20, 9 * SLOT_STEP - 2, contentBottom, RuneTheme.TEXT_MUTED);

        if (economy.synced()) {
            Component rule = !economy.allowEnchanted()
                    ? Component.translatable("gui.skylla.sell.rule_enchanted")
                    : Component.translatable("gui.skylla.sell.rule_enchanted_allowed");
            drawWrapped(g, rule, gridX + 1, hintY + 40, 9 * SLOT_STEP - 2, contentBottom, RuneTheme.TEXT_MUTED);
            if (economy.scaleByDurability() && economy.allowDamaged()) {
                drawWrapped(g, Component.translatable("gui.skylla.sell.rule_durability"),
                        gridX + 1, hintY + 50, 9 * SLOT_STEP - 2, contentBottom, RuneTheme.TEXT_MUTED);
            }
        }
    }

    private void renderSellDetails(final GuiGraphics g, final ClientEconomySnapshot economy) {
        Minecraft mc = Minecraft.getInstance();
        int startY = contentTop + 2;
        int pairTop = (sellOneButton != null ? sellOneButton.getY() : contentBottom - 70) - 4;

        if (!economy.synced()) {
            drawWrapped(g, Component.translatable("gui.skylla.syncing"),
                    detailX + 1, startY + 4, detailW - 2, pairTop, RuneTheme.TEXT_MUTED);
        } else if (!economy.sellingEnabled()) {
            drawWrapped(g, Component.translatable("gui.skylla.sell.disabled_long"),
                    detailX + 1, startY + 4, detailW - 2, pairTop, RuneTheme.TEXT_MUTED);
        } else if (mc.player != null && (mc.player.isCreative() && !economy.allowCreative() || mc.player.isSpectator())) {
            drawWrapped(g, Component.translatable("message.skylla.sell.creative_blocked"),
                    detailX + 1, startY + 4, detailW - 2, pairTop, 0xFFE07A7A);
        } else if (mc.player != null && selectedSlot >= 0 && selectedSlot < mc.player.getInventory().items.size()) {
            ItemStack stack = mc.player.getInventory().getItem(selectedSlot);
            if (stack.isEmpty()) {
                drawWrapped(g, Component.translatable("gui.skylla.sell.select_prompt"),
                        detailX + 1, startY + 4, detailW - 2, pairTop, RuneTheme.TEXT_MUTED);
            } else {
                g.fill(detailX, startY, detailX + 34, startY + 34, RuneTheme.PANEL_INNER);
                g.pose().pushPose();
                g.pose().translate(detailX + 1, startY + 1, 0.0F);
                g.pose().scale(2.0F, 2.0F, 1.0F);
                g.renderItem(stack, 0, 0);
                g.pose().popPose();
                g.renderOutline(detailX, startY, 34, 34, RuneTheme.BORDER_MID);

                int y = drawWrapped(g, stack.getHoverName(), detailX + 38, startY + 1,
                        detailW - 39, startY + 34, RuneTheme.TEXT_PRIMARY);
                drawWrapped(g, Component.translatable("gui.skylla.sell.count", stack.getCount()),
                        detailX + 38, y, detailW - 39, startY + 34, RuneTheme.TEXT_MUTED);

                int quoteY = startY + 38;
                SaleQuote quote = economy.quote(stack, stack.getCount());
                if (quote.sellable()) {
                    quoteY = drawWrapped(g, Component.translatable("gui.skylla.sell.unit_value",
                                    formatCoins(quote.unitPayout())),
                            detailX + 1, quoteY, detailW - 2, pairTop, RuneTheme.COIN_GOLD);
                    quoteY = drawWrapped(g, Component.translatable("gui.skylla.sell.stack_value",
                                    formatCoins(quote.stackPayout()), quote.evaluatedCount()),
                            detailX + 1, quoteY, detailW - 2, pairTop, RuneTheme.COIN_GOLD);
                    if (quote.durabilityFactor() < 0.999D) {
                        int percent = (int) Math.round(quote.durabilityFactor() * 100.0D);
                        drawWrapped(g, Component.translatable("gui.skylla.sell.durability_scaled", percent),
                                detailX + 1, quoteY, detailW - 2, pairTop, RuneTheme.TEXT_MUTED);
                    }
                } else {
                    drawWrapped(g, Component.translatable(quote.result().translationKey()),
                            detailX + 1, quoteY, detailW - 2, pairTop, 0xFFE07A7A);
                }
            }
        } else {
            drawWrapped(g, Component.translatable("gui.skylla.sell.select_prompt"),
                    detailX + 1, startY + 4, detailW - 2, pairTop, RuneTheme.TEXT_MUTED);
        }

        if (sellAllButton != null) {
            int summaryY = sellAllButton.getY() - 30;
            g.fill(detailX, summaryY - 3, detailX + detailW, summaryY - 2, RuneTheme.DIVIDER);
            long total = canPlayerSell(economy) ? totalSellablePayout(economy) : 0L;
            int items = countSellableItems(economy);
            g.drawString(this.font, Component.translatable("gui.skylla.sell.summary_items", items),
                    detailX + 1, summaryY + 1, RuneTheme.TEXT_SECONDARY, false);
            g.drawString(this.font, Component.translatable("gui.skylla.sell.summary_coins", formatCoins(total)),
                    detailX + 1, summaryY + 12, RuneTheme.COIN_GOLD, false);
        }
    }

    private int countSellableItems(final ClientEconomySnapshot economy) {
        Minecraft mc = Minecraft.getInstance();
        if (!canPlayerSell(economy) || mc.player == null) {
            return 0;
        }
        int total = 0;
        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty()) {
                SaleQuote quote = economy.quote(stack, stack.getCount());
                if (quote.sellable()) {
                    total += quote.evaluatedCount();
                }
            }
        }
        return total;
    }

    // ------------------------------------------------------------------ Tooltips

    private void renderViewTooltips(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        if (mouseX >= coinBoxX - 2 && mouseX < coinBoxX + coinBoxW && mouseY >= top + 5 && mouseY <= top + 19) {
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatable("gui.skylla.tooltip.coins", formatCoins(snapshot.runicCoins()))
                            .withStyle(ChatFormatting.GOLD),
                    Component.translatable("gui.skylla.tooltip.coins_earned", formatCoins(snapshot.totalCoinsEarned()))
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("gui.skylla.tooltip.coins_spent", formatCoins(snapshot.totalCoinsSpent()))
                            .withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
            return;
        }

        if (view == View.SELL) {
            renderSellTooltip(g, economy, mouseX, mouseY);
            return;
        }
        if (view == View.CHESTS) {
            renderChestTooltip(g, snapshot, economy, mouseX, mouseY);
            return;
        }

        for (CategoryTab tab : categoryTabs) {
            RuneMenuButton btn = tab.button();
            if (mouseX >= btn.getX() && mouseX < btn.getX() + btn.getWidth()
                    && mouseY >= btn.getY() && mouseY < btn.getY() + btn.getHeight()) {
                if (tab.categoryId() == null) {
                    g.renderComponentTooltip(this.font, List.of(
                            Component.translatable("gui.skylla.filter.all",
                                    candidatesForCategory(null, economy).size()).withStyle(ChatFormatting.LIGHT_PURPLE)
                    ), mouseX, mouseY);
                    return;
                }
                RuneCategory cat = RuneCategories.get(tab.categoryId()).orElse(null);
                if (cat != null) {
                    g.renderComponentTooltip(this.font, List.of(
                            Component.translatable("gui.skylla.filter.category",
                                    Component.translatable(cat.translationKey()),
                                    candidatesForCategory(cat.id(), economy).size())
                                    .withStyle(style -> style.withColor(cat.accentColor())),
                            Component.translatable(cat.translationKey() + ".desc").withStyle(ChatFormatting.GRAY)
                    ), mouseX, mouseY);
                    return;
                }
            }
        }

        RuneDefinition selected = selectedDefinition();
        boolean revealed = view == View.STORE || (selected != null && snapshot.isDiscovered(selected.id()));
        if (selected != null && revealed
                && mouseX >= detailX && mouseX < detailX + 34
                && mouseY >= listTop && mouseY < listTop + 34) {
            g.renderComponentTooltip(this.font, List.of(
                    Component.translatable(selected.translationKey()).withStyle(selected.rarity().chatFormatting()),
                    Component.translatable(selected.loreKey()).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC)
            ), mouseX, mouseY);
            return;
        }

        if (!isInsideList(mouseX, mouseY)) {
            return;
        }
        int idx = rowIndexAt(mouseY);
        if (idx < 0 || idx >= visibleRunes.size()) {
            return;
        }
        RuneDefinition def = visibleRunes.get(idx);
        List<Component> tooltip = new ArrayList<>();
        if (view == View.STORE || snapshot.isDiscovered(def.id())) {
            tooltip.add(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()));
            tooltip.add(Component.translatable("message.skylla.rune_info.meta",
                            Component.translatable(def.rarity().translationKey()),
                            Component.translatable(def.category().translationKey()))
                    .withStyle(ChatFormatting.GRAY));
            if (view == View.STORE) {
                long price = economy.synced() ? economy.storePrice(def.id()) : RuneMetadataService.storePrice(def);
                tooltip.add(Component.translatable("gui.skylla.store.price_line", formatCoins(price))
                        .withStyle(ChatFormatting.GOLD));
            } else {
                Component state = Component.translatable(
                        snapshot.isEffectivelyActive(def.id(), SkyllaConfig.requireActivation()) ? "state.skylla.active"
                                : snapshot.isOwned(def.id()) ? "state.skylla.inactive" : "state.skylla.discovered_only");
                tooltip.add(state.copy().withStyle(ChatFormatting.AQUA));
            }
        } else {
            tooltip.add(Component.translatable("rune.skylla.unknown").withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("rune.skylla.unknown.desc")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        g.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
    }

    private void renderChestTooltip(
            final GuiGraphics g,
            final ClientRuneSnapshot snapshot,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        if (!isInsideList(mouseX, mouseY)) {
            return;
        }
        int idx = rowIndexAt(mouseY);
        if (idx < 0 || idx >= visibleChests.size()) {
            return;
        }
        S2CSyncEconomyPacket.ChestTierInfo tier = visibleChests.get(idx);
        long total = effectiveTierTotalWeight(tier, economy);
        long runeSum = 0L;
        for (var entry : tier.runeWeights().entrySet()) {
            if (entry.getValue() > 0 && RuneRegistry.contains(entry.getKey()) && economy.isRuneEnabled(entry.getKey())) {
                runeSum += entry.getValue();
            }
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(tier.translationKey())
                .withStyle(style -> style.withColor(tier.accentColor())));
        lines.add(Component.translatable("gui.skylla.chest.tooltip_odds",
                total <= 0L ? "0.0%" : formatPercent(runeSum * 100.0D / total))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("gui.skylla.chest.price_line", formatCoins(tier.price()))
                .withStyle(ChatFormatting.GOLD));
        if (tier.duplicateCashbackPercent() > 0) {
            lines.add(Component.translatable("gui.skylla.chest.duplicate_rule",
                    tier.duplicateCashbackPercent(),
                    formatCoins(tier.price() * tier.duplicateCashbackPercent() / 100L))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    private void renderSellTooltip(
            final GuiGraphics g,
            final ClientEconomySnapshot economy,
            final int mouseX,
            final int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        int slot = hoveredGridSlot(mouseX, mouseY);
        if (slot < 0) {
            return;
        }
        ItemStack stack = mc.player.getInventory().getItem(slot);
        if (stack.isEmpty()) {
            return;
        }
        List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(this.minecraft, stack));
        lines.add(Component.empty());
        if (!economy.synced()) {
            lines.add(Component.translatable("gui.skylla.syncing").withStyle(ChatFormatting.GRAY));
        } else {
            SaleQuote quote = economy.quote(stack, stack.getCount());
            if (quote.sellable()) {
                lines.add(Component.translatable("gui.skylla.sell.tooltip_unit_stack",
                                formatCoins(quote.unitPayout()), formatCoins(quote.stackPayout()))
                        .withStyle(ChatFormatting.GOLD));
                if (canPlayerSell(economy)) {
                    lines.add(Component.translatable("gui.skylla.sell.hint_shift").withStyle(ChatFormatting.DARK_GRAY));
                }
            } else {
                lines.add(Component.translatable(quote.result().translationKey()).withStyle(ChatFormatting.RED));
            }
        }
        g.renderTooltip(this.font, lines, stack.getTooltipImage(), stack, mouseX, mouseY);
    }

    // ------------------------------------------------------------------ Text & math helpers

    private void drawTrimmed(
            final GuiGraphics g,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int color) {
        if (this.font.width(text) > maxW) {
            String trimmed = this.font.plainSubstrByWidth(text.getString(), Math.max(4, maxW - 6)) + "…";
            g.drawString(this.font, trimmed, x, y, color, false);
        } else {
            g.drawString(this.font, text, x, y, color, false);
        }
    }

    private int drawWrapped(
            final GuiGraphics g,
            final Component text,
            final int x,
            final int y,
            final int maxW,
            final int maxBottom,
            final int color) {
        List<FormattedCharSequence> lines = this.font.split(text, Math.max(10, maxW));
        int cursorY = y;
        for (FormattedCharSequence line : lines) {
            if (cursorY + this.font.lineHeight > maxBottom) {
                break;
            }
            g.drawString(this.font, line, x, cursorY, color, false);
            cursorY += this.font.lineHeight + 1;
        }
        return cursorY;
    }

    private boolean isInsideList(final double mouseX, final double mouseY) {
        return mouseX >= listX && mouseX < listX + listW && mouseY >= listTop && mouseY < listTop + listH;
    }

    private int rowIndexAt(final double mouseY) {
        return (int) Math.floor((mouseY - listTop + scrollOffset) / listRowHeight());
    }

    // ------------------------------------------------------------------ Input

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (view == View.SELL) {
            int slot = hoveredGridSlot(mouseX, mouseY);
            if (slot >= 0) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    selectedSlot = slot;
                    if (canPlayerSell(ClientEconomyCache.get())) {
                        sendSell(C2SSellItemsPacket.Mode.SELL_ONE, slot);
                    }
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    if (hasShiftDown() && canPlayerSell(ClientEconomyCache.get())) {
                        selectedSlot = slot;
                        sendSell(C2SSellItemsPacket.Mode.SELL_STACK, slot);
                    } else if (selectedSlot != slot) {
                        selectedSlot = slot;
                        playClickSound(0.6F);
                    }
                }
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (mouseX >= scrollbarX - 2 && mouseX <= scrollbarX + 4 && mouseY >= listTop && mouseY < listTop + listH) {
                if (maxScroll() > 0.0D) {
                    draggingScrollbar = true;
                    updateScrollFromMouse(mouseY);
                }
                return true;
            }
            if (isInsideList(mouseX, mouseY)) {
                int idx = rowIndexAt(mouseY);
                if (view == View.CHESTS) {
                    if (idx >= 0 && idx < visibleChests.size()) {
                        ResourceLocation id = visibleChests.get(idx).id();
                        if (!id.equals(selectedChestTier)) {
                            selectedChestTier = id;
                            playClickSound(0.7F);
                        }
                    }
                    return true;
                }
                if (idx >= 0 && idx < visibleRunes.size()) {
                    RuneDefinition def = visibleRunes.get(idx);
                    if (!def.id().equals(selectedRune)) {
                        selectedRune = def.id();
                        playClickSound(0.7F);
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static void playClickSound(final float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    @Override
    public boolean mouseDragged(
            final double mouseX,
            final double mouseY,
            final int button,
            final double dragX,
            final double dragY) {
        if (draggingScrollbar && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateScrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (draggingScrollbar && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollFromMouse(final double mouseY) {
        int contentH = listEntryCount() * listRowHeight();
        int thumbH = Math.max(12, (int) ((long) listH * listH / Math.max(1L, contentH)));
        int travel = Math.max(1, listH - thumbH);
        double ratio = Mth.clamp((mouseY - listTop - thumbH / 2.0D) / travel, 0.0D, 1.0D);
        scrollOffset = ratio * maxScroll();
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (view != View.SELL && mouseY >= listTop && mouseY < listTop + listH
                && mouseX >= listX && mouseX < left + panelW - 6) {
            if (maxScroll() > 0.0D) {
                scrollOffset = Mth.clamp(scrollOffset - delta * SCROLL_STEP, 0.0D, maxScroll());
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (SkyllaKeyBindings.OPEN_MENU.matches(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        if (view == View.CHESTS && !visibleChests.isEmpty()
                && (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP)) {
            int current = 0;
            for (int i = 0; i < visibleChests.size(); i++) {
                if (visibleChests.get(i).id().equals(selectedChestTier)) {
                    current = i;
                    break;
                }
            }
            int next = Mth.clamp(current + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, visibleChests.size() - 1);
            selectedChestTier = visibleChests.get(next).id();
            ensureRowVisible(next);
            return true;
        }
        if ((view == View.COLLECTION || view == View.STORE) && !visibleRunes.isEmpty()
                && (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP)) {
            int current = 0;
            for (int i = 0; i < visibleRunes.size(); i++) {
                if (visibleRunes.get(i).id().equals(selectedRune)) {
                    current = i;
                    break;
                }
            }
            int next = Mth.clamp(current + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, visibleRunes.size() - 1);
            selectedRune = visibleRunes.get(next).id();
            ensureRowVisible(next);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void ensureRowVisible(final int index) {
        int rh = listRowHeight();
        double rowTop = index * (double) rh;
        if (rowTop < scrollOffset) {
            scrollOffset = rowTop;
        } else if (rowTop + rh > scrollOffset + listH) {
            scrollOffset = Math.min(maxScroll(), rowTop + rh - listH);
        }
    }

    private static String formatCoins(final long value) {
        return String.format(Locale.ROOT, "%,d", Math.max(0L, value));
    }

}
