package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomyCache;
import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientProfileCache;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.client.HudLayoutMath;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.client.keybind.SkyllaKeyBindings;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.network.SkyllaNetwork;
import com.hardysaint.skylla.client.AscensionPreview;
import com.hardysaint.skylla.network.packet.C2SAscendRunePacket;
import com.hardysaint.skylla.network.packet.C2SLoadoutPresetPacket;
import com.hardysaint.skylla.network.packet.C2SPurchaseRunePacket;
import com.hardysaint.skylla.network.packet.C2SSetRuneActivePacket;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneListFilter;
import com.hardysaint.skylla.rune.LoadoutPreset;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * SKYLLA v0.2.0 full-window Astral Constellation Rune Menu.
 *
 * <p>Adaptive shell hosting four views ({@link View#COLLECTION} skill tree/list, {@link View#STORE},
 * {@link View#CHESTS}, {@link View#SELL}), animated Runic Coin balance pill, in-menu Preferences popover,
 * and non-blocking toasts. Narrow GUI scales automatically collapse the header/nav into compact strips
 * without overlapping interactive regions.</p>
 */
public class RuneMenuScreen extends Screen implements RuneInspectorPanel.Host {
    public enum View {
        COLLECTION("gui.skylla.view.collection", RuneTheme.ACCENT_PURPLE),
        STORE("gui.skylla.view.store", RuneTheme.COIN_GOLD),
        CHESTS("gui.skylla.view.chests", RuneTheme.ACCENT_MYTHICAL),
        SELL("gui.skylla.view.sell", RuneTheme.STATUS_ACTIVE);

        private final String translationKey;
        private final int accent;

        View(final String translationKey, final int accent) {
            this.translationKey = translationKey;
            this.accent = accent;
        }

        public String translationKey() {
            return translationKey;
        }

        public int accent() {
            return accent;
        }

        public View next() {
            View[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        public View previous() {
            View[] all = values();
            return all[(ordinal() + all.length - 1) % all.length];
        }
    }

    private static final long TOAST_DURATION_MS = 2_800L;
    private static final long COIN_DELTA_MS = 2_400L;
    private static final Component TITLE_BOLD = Component.translatable("gui.skylla.title").withStyle(ChatFormatting.BOLD);

    private static final MenuView EMPTY_VIEW = new MenuView() {
        @Override
        public void init(final RuneMenuScreen host, final Rect area) {
        }

        @Override
        public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        }
    };

    private final RuneUiStateCache uiState = new RuneUiStateCache();
    private final Map<View, MenuView> viewCache = new EnumMap<>(View.class);
    private final List<GuiEventListener> viewWidgets = new ArrayList<>();
    private final Map<View, RuneMenuButton> navButtons = new EnumMap<>(View.class);

    private View activeView = View.COLLECTION;
    @Nullable
    private ResourceLocation selectedRuneId;
    @Nullable
    private ResourceLocation selectedCategory;
    private RuneListFilter.SortMode sortMode = RuneListFilter.SortMode.DEFAULT;
    private String searchQuery = "";

    private boolean compactHeader;
    private boolean bottomNav;
    private Rect shellRect = new Rect(0, 0, 0, 0);
    private Rect contentRect = new Rect(0, 0, 0, 0);
    private Rect coinPillRect = new Rect(0, 0, 0, 0);
    private Rect resonancePillRect = new Rect(0, 0, 0, 0);
    private Rect activePillRect = new Rect(0, 0, 0, 0);

    @Nullable
    private RuneMenuButton closeButton;
    @Nullable
    private RuneMenuButton settingsButton;
    @Nullable
    private RuneMenuButton shortcutButton;
    @Nullable
    private SettingsPopover settingsPopover;
    private boolean settingsOpen;
    @Nullable
    private RuneMenuButton loadoutsButton;
    @Nullable
    private LoadoutPresetPopover loadoutPopover;
    private boolean loadoutsOpen;
    @Nullable
    private Component lastKeybindLabel;

    private boolean needsViewRebuild;
    @Nullable
    private ClientEconomySnapshot lastBuiltEconomy;
    @Nullable
    private EditBox pendingFocusBox;

    private long lastSeenCoins = Long.MIN_VALUE;
    private long coinDelta;
    private long coinDeltaAtMs;
    private double displayedCoins;
    private String cachedBalance = "0";
    private long cachedBalanceValue = Long.MIN_VALUE;
    private String cachedDeltaStr = "";

    private long lastSeenResonance = Long.MIN_VALUE;
    private long resonanceDelta;
    private long resonanceDeltaAtMs;
    private double displayedResonance;
    private String cachedResBalance = "0";
    private long cachedResBalanceValue = Long.MIN_VALUE;
    private String cachedResDeltaStr = "";
    private long tipResonance = Long.MIN_VALUE;
    private List<Component> cachedResTip = List.of();

    private Component cachedSubtitle = Component.empty();
    private boolean cachedSubtitleEmpty = true;
    private View subtitleView;
    private long subtitleRevision = Long.MIN_VALUE;
    private String cachedFooterLine = "";
    private boolean cachedFooterNarrow;

    private int cachedActiveCount = -1;
    private boolean cachedActiveCompact;
    private String cachedActiveLabel = "";

    private long tipCoins = Long.MIN_VALUE;
    private long tipEarned = Long.MIN_VALUE;
    private long tipSpent = Long.MIN_VALUE;
    private List<Component> cachedCoinTip = List.of();
    private long tipActiveRevision = Long.MIN_VALUE;
    private int tipActiveSize = -1;
    private List<Component> cachedActiveTip = List.of();

    private int previousAccent = RuneTheme.ACCENT_PURPLE;
    private final UiAnimMath.Spring viewSwitchSpring = new UiAnimMath.Spring(0.0F);
    private final UiAnimMath.Spring toastSpring = new UiAnimMath.Spring(0.0F);
    private final Map<AbstractWidget, Integer> viewWidgetBaseY = new java.util.IdentityHashMap<>();
    private int lastContentDy;

    @Nullable
    private Component toastText;
    private int toastColor = RuneTheme.TEXT_PRIMARY;
    private long toastAtMs;

    public RuneMenuScreen() {
        super(Component.translatable("gui.skylla.title"));
    }

    // --------------------------------------------------------------- Host accessors

    public Font uiFont() {
        return this.font;
    }

    @Override
    public RuneUiStateCache uiState() {
        return uiState;
    }

    public ClientRuneSnapshot profile() {
        return ClientProfileCache.get();
    }

    public ClientEconomySnapshot economy() {
        return ClientEconomyCache.get();
    }

    @Nullable
    public ResourceLocation selectedRuneId() {
        return selectedRuneId;
    }

    @Nullable
    public ResourceLocation selectedCategory() {
        return selectedCategory;
    }

    public RuneListFilter.SortMode sortMode() {
        return sortMode;
    }

    public String searchQuery() {
        return searchQuery;
    }

    public void setSearchQuery(final String value) {
        this.searchQuery = value == null ? "" : value;
    }

    public void selectCategory(@Nullable final ResourceLocation categoryId) {
        this.selectedCategory = categoryId;
        playUiClick(0.75F);
    }

    public void cycleSortMode() {
        this.sortMode = sortMode.next();
        playUiClick(0.85F);
    }

    public void selectRune(@Nullable final ResourceLocation runeId) {
        this.selectedRuneId = runeId;
    }

    public void setFocusedWidget(@Nullable final GuiEventListener widget) {
        this.setFocused(widget);
    }

    // --------------------------------------------------------------- Widget routing

    /** Registers a widget owned by the active view (removed when switching/rebuilding views). */
    public <T extends GuiEventListener & Renderable & NarratableEntry> T addViewWidget(final T widget) {
        viewWidgets.add(widget);
        return addRenderableWidget(widget);
    }

    /** Idempotently reattaches a cached view widget after window resize or view switch. */
    public <T extends GuiEventListener & Renderable & NarratableEntry> T ensureViewWidget(final T widget) {
        if (!viewWidgets.contains(widget)) {
            viewWidgets.add(widget);
            addRenderableWidget(widget);
        }
        return widget;
    }

    /** Registers a persistent shell widget (survives view rebuilds, cleared on window resize). */
    public <T extends GuiEventListener & Renderable & NarratableEntry> T addShellWidget(final T widget) {
        return addRenderableWidget(widget);
    }

    @Override
    public void registerInspectorButton(final RuneMenuButton button) {
        addViewWidget(button);
    }

    // --------------------------------------------------------------- Lifecycle & layout

    @Override
    protected void init() {
        super.init();
        clearWidgets();
        viewWidgets.clear();
        viewWidgetBaseY.clear();
        lastContentDy = 0;
        navButtons.clear();
        needsViewRebuild = false;

        boolean tiny = this.width < 280 || this.height < 200;
        compactHeader = this.width < 360 || this.height < 190;
        bottomNav = this.width < 430 || this.height < 220;

        // Full-bleed shell: nearly full window, small frame on generous windows.
        int marginX = this.width >= 440 ? Math.min(10, this.width / 40) : 2;
        int marginY = this.height >= 260 ? Math.min(8, this.height / 36) : 2;
        shellRect = new Rect(marginX, marginY,
                Math.max(0, this.width - marginX * 2), Math.max(0, this.height - marginY * 2));

        int headerH = compactHeader ? 34 : 46;
        int navH = bottomNav ? 20 : 0;
        int footerH = this.height >= 175 && !tiny ? 15 : 0;

        contentRect = new Rect(
                shellRect.x() + 6,
                shellRect.y() + headerH + 3,
                Math.max(0, shellRect.w() - 12),
                Math.max(0, shellRect.h() - headerH - 3 - navH - footerH - 3));

        previousAccent = activeView.accent();
        viewSwitchSpring.snap(1.0F);
        displayedCoins = profile().runicCoins();
        displayedResonance = profile().resonance();
        buildShellWidgets(headerH, navH);
        rebuildActiveViewNow(false);
        trackCoinDelta();
    }

    private void buildShellWidgets(final int headerH, final int navH) {
        int right = shellRect.right() - 5;
        int topY = shellRect.y() + 5;

        closeButton = addShellWidget(new RuneMenuButton(right - 16, topY, 16, 16, Component.literal("×"),
                RuneTheme.DANGER, this::onClose).tooltip(Component.translatable("gui.skylla.close.tip")));
        settingsButton = addShellWidget(new RuneMenuButton(right - 35, topY, 16, 16, Component.literal("⚙"),
                RuneTheme.ACCENT_PURPLE, this::toggleSettings)
                .tooltip(Component.translatable("gui.skylla.settings.open")));
        shortcutButton = addShellWidget(new RuneMenuButton(right - 54, topY, 16, 16, Component.empty(),
                RuneTheme.BORDER_LIGHT, this::onClose));
        loadoutsButton = addShellWidget(new RuneMenuButton(right - 73, topY, 16, 16, Component.literal("▦"),
                RuneTheme.STATUS_ACTIVE, this::toggleLoadouts)
                .tooltip(Component.translatable("gui.skylla.loadout.open_tip")));
        lastKeybindLabel = null;
        syncShortcutButton();

        if (!bottomNav) {
            int navY = shellRect.y() + (compactHeader ? 19 : 25);
            int navX = shellRect.x() + 6;
            int navW = Math.max(48, Math.min(104, (shellRect.w() - 18) / 4 - 3));
            for (int i = 0; i < View.values().length; i++) {
                View v = View.values()[i];
                RuneMenuButton btn = addShellWidget(new RuneMenuButton(
                        navX + i * (navW + 3), navY, navW, 17,
                        Component.translatable(v.translationKey()), v.accent(), () -> switchView(v)));
                navButtons.put(v, btn);
            }
        } else {
            int navY = shellRect.bottom() - (this.height >= 175 ? 15 : 0) - 19;
            int avail = shellRect.w() - 12;
            int navW = Math.max(30, (avail - 9) / 4);
            for (int i = 0; i < View.values().length; i++) {
                View v = View.values()[i];
                int x = shellRect.x() + 6 + i * (navW + 3);
                int w = i == 3 ? Math.max(20, shellRect.right() - 6 - x) : navW;
                RuneMenuButton btn = addShellWidget(new RuneMenuButton(
                        x, navY, w, 17, Component.translatable(v.translationKey()), v.accent(), () -> switchView(v)));
                navButtons.put(v, btn);
            }
        }

        int pillAnchorX = loadoutsButton.getX();
        if (compactHeader) {
            // Second header line holds coins, Resonance & active summary left of the top-right icon buttons.
            int avail = Math.max(0, pillAnchorX - shellRect.x() - 14);
            layoutPillRow(shellRect.x() + 6, topY + 1, avail, true);
        } else {
            int pillsW = Math.min(218, pillAnchorX - shellRect.x() - 128);
            if (pillsW >= 54) {
                layoutPillRow(pillAnchorX - 5 - pillsW, topY + 1, pillsW, false);
            } else {
                coinPillRect = new Rect(0, 0, 0, 0);
                resonancePillRect = new Rect(0, 0, 0, 0);
                activePillRect = new Rect(0, 0, 0, 0);
            }
        }

        if (settingsPopover == null) {
            settingsPopover = new SettingsPopover(this);
        }
        // init() cleared all screen widgets; persistent popover buttons must be re-registered on resize.
        settingsPopover.reattach();
        int popW = Math.min(272, Math.max(150, shellRect.w() - 10));
        int availPopH = Math.max(110, shellRect.h() - 22);
        int popH = Math.min(availPopH, 244);
        int popX = Math.max(shellRect.x() + 3, Math.min(shellRect.right() - popW - 3, settingsButton.getX() + 16 - popW));
        int popY = Math.min(shellRect.bottom() - popH - 2, topY + 19);
        settingsPopover.layout(new Rect(popX, Math.max(shellRect.y() + 2, popY), popW, popH));
        settingsPopover.setVisible(settingsOpen);

        if (loadoutPopover == null) {
            loadoutPopover = new LoadoutPresetPopover(this);
        }
        loadoutPopover.reattach();
        int lw = Math.min(252, Math.max(164, shellRect.w() - 10));
        int lh = Math.min(availPopH, LoadoutPresetPopover.preferredHeight());
        int lx = Math.max(shellRect.x() + 3,
                Math.min(shellRect.right() - lw - 3, loadoutsButton.getX() + 16 - lw));
        int ly = Math.min(shellRect.bottom() - lh - 2, topY + 19);
        loadoutPopover.layout(new Rect(lx, Math.max(shellRect.y() + 2, ly), lw, lh));
        loadoutPopover.setVisible(loadoutsOpen);
        updateNavSelection();
    }

    /**
     * Pure pill-row partition: coins always first; Resonance joins at >=100px; active joins at >=156px.
     * Every gap is 3–4px and every rect stays strictly inside [x, x + availW].
     */
    private void layoutPillRow(final int x, final int y, final int availW, final boolean compact) {
        if (availW < 50) {
            coinPillRect = new Rect(0, 0, 0, 0);
            resonancePillRect = new Rect(0, 0, 0, 0);
            activePillRect = new Rect(0, 0, 0, 0);
            return;
        }
        int gap = 3;
        if (availW >= 156) {
            int coinW = Math.max(56, (int) (availW * (compact ? 0.38D : 0.42D)));
            int resW = Math.max(44, (int) (availW * (compact ? 0.28D : 0.27D)));
            int actW = availW - coinW - resW - gap * 2;
            if (actW < 42) {
                actW = 42;
                coinW = availW - resW - actW - gap * 2;
            }
            coinPillRect = new Rect(x, y, coinW, 15);
            resonancePillRect = new Rect(coinPillRect.right() + gap, y, resW, 15);
            activePillRect = new Rect(resonancePillRect.right() + gap, y,
                    Math.max(20, x + availW - (resonancePillRect.right() + gap)), 15);
        } else if (availW >= 100) {
            int coinW = Math.max(52, (availW - gap) * 56 / 100);
            coinPillRect = new Rect(x, y, coinW, 15);
            resonancePillRect = new Rect(coinPillRect.right() + gap, y,
                    Math.max(40, x + availW - (coinPillRect.right() + gap)), 15);
            activePillRect = new Rect(0, 0, 0, 0);
        } else {
            coinPillRect = new Rect(x, y, availW, 15);
            resonancePillRect = new Rect(0, 0, 0, 0);
            activePillRect = new Rect(0, 0, 0, 0);
        }
    }

    private int leftmostPillX() {
        int left = loadoutsButton != null ? loadoutsButton.getX() : shellRect.right();
        if (!coinPillRect.isEmpty()) left = Math.min(left, coinPillRect.x());
        if (!resonancePillRect.isEmpty()) left = Math.min(left, resonancePillRect.x());
        if (!activePillRect.isEmpty()) left = Math.min(left, activePillRect.x());
        return left;
    }

    private void updateNavSelection() {
        for (Map.Entry<View, RuneMenuButton> e : navButtons.entrySet()) {
            e.getValue().setSelected(e.getKey() == activeView);
        }
        if (settingsButton != null) {
            settingsButton.setSelected(settingsOpen);
        }
        if (loadoutsButton != null) {
            loadoutsButton.setSelected(loadoutsOpen);
        }
    }

    private void setLoadoutsOpen(final boolean open) {
        loadoutsOpen = open;
        if (open && settingsOpen) {
            settingsOpen = false;
            SkyllaClientConfig.flushPendingSave();
            if (settingsPopover != null) settingsPopover.setVisible(false);
        }
        if (loadoutPopover != null) {
            loadoutPopover.setVisible(open);
        }
        updateNavSelection();
    }

    private void toggleLoadouts() {
        setLoadoutsOpen(!loadoutsOpen);
        playUiClick(loadoutsOpen ? 1.05F : 0.75F);
    }

    public void switchView(final View target) {
        if (activeView == target && !needsViewRebuild) {
            return;
        }
        boolean keepSearch = activeView == View.COLLECTION && target == View.STORE
                || activeView == View.STORE && target == View.COLLECTION;
        if (!keepSearch) {
            searchQuery = "";
        }
        previousAccent = activeView.accent();
        viewSwitchSpring.snap(SkyllaClientConfig.reducedMotion() ? 1.0F : 0.0F);
        activeView = target;
        updateNavSelection();
        playUiClick(0.8F);
        rebuildActiveViewNow(true);
    }

    /** Defers active-view widget replacement until the next tick/render boundary (safe during click dispatch). */
    public void requestRebuildActiveView() {
        needsViewRebuild = true;
    }

    private void rebuildActiveViewNow(final boolean restoreFocus) {
        boolean hadSearchFocus = restoreFocus && isSearchFocused();
        removeViewWidgets();
        needsViewRebuild = false;

        MenuView view = viewCache.computeIfAbsent(activeView, v -> switch (v) {
            case COLLECTION -> new SkillTreeView(this);
            case STORE -> new StoreView(this);
            case CHESTS -> new ChestsView(this);
            case SELL -> new SellView(this);
        });
        view.init(this, contentRect);
        lastBuiltEconomy = economy();
        if (hadSearchFocus && pendingFocusBox != null) {
            pendingFocusBox.setFocused(true);
            setFocused(pendingFocusBox);
            pendingFocusBox.moveCursorToEnd();
        }
        pendingFocusBox = null;
        uiState.update(profile(), economy());
        cachedSubtitle = view.headerSubtitle();
        cachedSubtitleEmpty = cachedSubtitle.getString().isEmpty();
        subtitleView = activeView;
        subtitleRevision = profile().revision();
        cachedFooterNarrow = this.width < 380;
        cachedFooterLine = buildFooterLine(view.footerHints(), cachedFooterNarrow);
    }

    private static String buildFooterLine(final List<Component> hints, final boolean narrow) {
        if (narrow) {
            return hints.isEmpty() ? "" : hints.get(0).getString();
        }
        StringBuilder sb = new StringBuilder();
        for (Component h : hints) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(h.getString());
        }
        return sb.toString();
    }

    private void removeViewWidgets() {
        if (viewWidgets.isEmpty()) {
            return;
        }
        GuiEventListener focused = getFocused();
        if (focused != null && viewWidgets.contains(focused)) {
            focused.setFocused(false);
            setFocused(null);
        }
        for (GuiEventListener widget : viewWidgets) {
            removeWidget(widget);
        }
        viewWidgets.clear();
        viewWidgetBaseY.clear();
        lastContentDy = 0;
    }

    @Override
    public void tick() {
        if (economy() != lastBuiltEconomy) {
            // Server economy/datapack sync arrived while the menu is open: refresh synced layout & listings.
            rebuildActiveViewNow(true);
        } else if (needsViewRebuild) {
            rebuildActiveViewNow(true);
        }
        uiState.update(profile(), economy());
        trackCoinDelta();
        trackResonanceDelta();
        activeMenuView().tick();
    }

    private MenuView activeMenuView() {
        MenuView v = viewCache.get(activeView);
        return v != null ? v : EMPTY_VIEW;
    }

    private void trackCoinDelta() {
        long coins = profile().runicCoins();
        if (lastSeenCoins == Long.MIN_VALUE) {
            lastSeenCoins = coins;
            return;
        }
        if (coins != lastSeenCoins) {
            long diff = coins - lastSeenCoins;
            // Saturate delta safely if both signs overflow.
            if ((coins ^ lastSeenCoins) < 0 && (diff ^ coins) < 0) {
                diff = coins > lastSeenCoins ? Long.MAX_VALUE : Long.MIN_VALUE;
            }
            coinDelta = diff;
            cachedDeltaStr = CoinFormat.signedDelta(diff);
            coinDeltaAtMs = Util.getMillis();
            lastSeenCoins = coins;
            if (diff != 0L) {
                playUiClick(diff > 0L ? 1.35F : 0.7F);
            }
        }
    }

    private void trackResonanceDelta() {
        long res = profile().resonance();
        if (lastSeenResonance == Long.MIN_VALUE) {
            lastSeenResonance = res;
            return;
        }
        if (res != lastSeenResonance) {
            long diff = res - lastSeenResonance;
            resonanceDelta = diff;
            cachedResDeltaStr = CoinFormat.signedDelta(diff);
            resonanceDeltaAtMs = Util.getMillis();
            lastSeenResonance = res;
        }
    }

    /** Sends an intent-only preset apply (Ctrl+1..3 shortcut or popover). */
    public void quickApplyPreset(final int slot) {
        if (loadoutPopover != null && !loadoutsOpen) {
            setLoadoutsOpen(true);
        }
        if (loadoutsOpen && loadoutPopover != null && LoadoutPreset.isValidSlot(slot)) {
            loadoutPopover.request(slot, C2SLoadoutPresetPacket.Action.APPLY);
        }
    }

    // --------------------------------------------------------------- Actions

    @Override
    public void inspectorPrimary(@Nullable final RuneDefinition def, final boolean storeMode) {
        if (def == null) {
            return;
        }
        ClientEconomySnapshot economy = economy();
        ClientRuneSnapshot profile = profile();
        if (storeMode) {
            buyRune(def);
            return;
        }
        if (profile.isOwned(def.id())) {
            activateSelected(def);
        } else if (!profile.isDiscovered(def.id())) {
            // Undiscovered rune purchasable in store: open Store to reveal its full inscription first.
            selectRune(def.id());
            switchView(View.STORE);
        } else if (economy.isPurchasable(def.id()) && profile.runicCoins() >= economy.storePrice(def.id())) {
            buyRune(def);
        }
    }

    @Override
    public void inspectorSecondary(@Nullable final RuneDefinition def, final boolean storeMode) {
        if (def != null && activeView == View.COLLECTION) {
            MenuView v = viewCache.get(View.COLLECTION);
            if (v instanceof SkillTreeView tree) {
                tree.focusTreeNode(def.id());
            }
        }
    }

    @Override
    public void inspectorAscend(@Nullable final RuneDefinition def, final boolean storeMode) {
        if (def == null) {
            return;
        }
        ClientRuneSnapshot profile = profile();
        ClientEconomySnapshot economy = economy();
        AscensionPreview.Preview preview = AscensionPreview.of(def, profile, economy);
        if (preview == null) {
            return;
        }
        Component targetName = Component.translatable(preview.target().translationKey());
        int col = preview.target().rarity() == com.hardysaint.skylla.rune.RuneRarity.TRANSCENDENT
                ? RuneTheme.ACCENT_TRANSCENDENT : RuneTheme.ACCENT_RELIC;
        if (!economy.synced()) {
            showToast(Component.translatable("gui.skylla.syncing"), RuneTheme.TEXT_MUTED);
            return;
        }
        if (!preview.quote().canAscend()) {
            showToast(com.hardysaint.skylla.rune.ascension.AscensionService.describe(
                    preview.target(), preview.quote(), targetName), RuneTheme.WARNING);
            playUiClick(0.65F);
            return;
        }
        SkyllaNetwork.CHANNEL.sendToServer(new C2SAscendRunePacket(preview.target().id()));
        showToast(Component.translatable("gui.skylla.ascend.sent", targetName), col);
        playUiClick(1.4F);
    }

    @Override
    public void inspectorNavigate(final ResourceLocation nodeId) {
        if (activeView == View.COLLECTION) {
            MenuView v = viewCache.get(View.COLLECTION);
            if (v instanceof SkillTreeView tree) {
                tree.selectAndFocus(nodeId, true);
            }
        } else if (RuneRegistry.contains(nodeId)) {
            selectRune(nodeId);
        }
    }

    @Override
    public void inspectorClose() {
        if (activeView == View.COLLECTION && viewCache.get(View.COLLECTION) instanceof SkillTreeView tree) {
            tree.closeInspector();
        } else if (activeView == View.STORE && viewCache.get(View.STORE) instanceof StoreView store) {
            store.closeInspector();
        }
        playUiClick(0.7F);
    }

    public void activateSelected(final RuneDefinition def) {
        ClientEconomySnapshot economy = economy();
        ClientRuneSnapshot profile = profile();
        Component name = Component.translatable(def.translationKey());
        if (!economy.isRuneEnabled(def.id())) {
            showToast(Component.translatable("message.skylla.activation.rune_disabled", name), RuneTheme.DANGER);
            return;
        }
        if (!profile.isOwned(def.id())) {
            showToast(Component.translatable("message.skylla.activation.not_owned", name), RuneTheme.WARNING);
            return;
        }
        if (!economy.requireActivation()) {
            showToast(Component.translatable("message.skylla.activation.activation_not_required"), RuneTheme.TEXT_SECONDARY);
            return;
        }
        boolean next = !profile.isExplicitlyActive(def.id());
        SkyllaNetwork.CHANNEL.sendToServer(new C2SSetRuneActivePacket(def.id(), next));
        playUiClick(next ? 1.1F : 0.75F);
        showToast(Component.translatable(next ? "gui.skylla.toast.activating" : "gui.skylla.toast.deactivating", name),
                next ? RuneTheme.STATUS_ACTIVE : RuneTheme.TEXT_SECONDARY);
    }

    public void buyRune(final RuneDefinition def) {
        ClientEconomySnapshot economy = economy();
        ClientRuneSnapshot profile = profile();
        Component name = Component.translatable(def.translationKey());
        if (!economy.storeEnabled()) {
            showToast(Component.translatable("gui.skylla.store.disabled"), RuneTheme.DANGER);
            return;
        }
        if (profile.isOwned(def.id())) {
            showToast(Component.translatable("gui.skylla.store.already_in_collection"), RuneTheme.TEXT_SECONDARY);
            return;
        }
        var listing = economy.listingOrNull(def.id());
        if (listing == null || !listing.purchasable()) {
            showToast(Component.translatable("message.skylla.store.not_purchasable", name), RuneTheme.WARNING);
            return;
        }
        if (!listing.enabled()) {
            showToast(Component.translatable("gui.skylla.status.disabled"), RuneTheme.DANGER);
            return;
        }
        if (profile.runicCoins() < listing.price()) {
            showToast(Component.translatable("gui.skylla.store.missing",
                    CoinFormat.exact(listing.price() - profile.runicCoins())), RuneTheme.DANGER);
            return;
        }
        SkyllaNetwork.CHANNEL.sendToServer(new C2SPurchaseRunePacket(def.id()));
        playUiClick(1.25F);
    }

    /** Jumps from any view (e.g. Chest reveal) directly to a node on the constellation canvas. */
    public void focusTreeNode(final ResourceLocation nodeId, final boolean openInspector) {
        if (RuneRegistry.contains(nodeId)) {
            selectedRuneId = nodeId;
        }
        searchQuery = "";
        if (activeView != View.COLLECTION) {
            previousAccent = activeView.accent();
            viewSwitchSpring.snap(SkyllaClientConfig.reducedMotion() ? 1.0F : 0.0F);
        }
        activeView = View.COLLECTION;
        updateNavSelection();
        rebuildActiveViewNow(false);
        if (viewCache.get(View.COLLECTION) instanceof SkillTreeView tree) {
            tree.focusTreeNode(nodeId);
            tree.selectAndFocus(nodeId, openInspector);
        }
    }

    private void toggleSettings() {
        settingsOpen = !settingsOpen;
        if (settingsOpen && loadoutsOpen) {
            loadoutsOpen = false;
            if (loadoutPopover != null) loadoutPopover.setVisible(false);
        }
        if (settingsPopover != null) {
            settingsPopover.setVisible(settingsOpen);
        }
        updateNavSelection();
        playUiClick(settingsOpen ? 1.0F : 0.75F);
    }

    public void showToast(final Component message, final int color) {
        this.toastText = message;
        this.toastColor = color;
        this.toastAtMs = Util.getMillis();
        this.toastSpring.snap(SkyllaClientConfig.reducedMotion() ? 1.0F : 0.0F);
    }

    @Override
    public void playUiClick(final float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    // --------------------------------------------------------------- Rendering

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        UiClock.ensureActiveForScreen();
        try {
            renderFrame(g, mouseX, mouseY, partialTick);
        } finally {
            // Hard fail-safe: never let any view/popover path leave global GL scissor clipping world clear.
            GuiDraw.unwindScissor(g);
        }
    }

    private void renderFrame(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        if (needsViewRebuild) {
            rebuildActiveViewNow(true);
        }
        uiState.update(profile(), economy());
        trackCoinDelta();
        trackResonanceDelta();
        boolean reduced = SkyllaClientConfig.reducedMotion();
        double dt = UiClock.dt();
        float t = UiClock.timeSec();
        if (reduced) {
            viewSwitchSpring.snap(1.0F);
            displayedCoins = profile().runicCoins();
            displayedResonance = profile().resonance();
        } else {
            viewSwitchSpring.step(1.0F, 14.0F, dt);
            displayedCoins = UiAnimMath.damp(displayedCoins, profile().runicCoins(), 12.0F, UiClock.rawDt());
            if (Math.abs(displayedCoins - profile().runicCoins()) < 0.5D) {
                displayedCoins = profile().runicCoins();
            }
            displayedResonance = UiAnimMath.damp(displayedResonance, profile().resonance(), 14.0F, UiClock.rawDt());
            if (Math.abs(displayedResonance - profile().resonance()) < 0.5D) {
                displayedResonance = profile().resonance();
            }
        }

        boolean liveBackdrop = SkyllaClientConfig.transparentBackdrop()
                && this.minecraft != null && this.minecraft.level != null;
        if (liveBackdrop) {
            // Live world stays visible behind the menu under a light abyssal-violet tint.
            GuiDraw.verticalGradient(g, 0, 0, this.width, this.height, 0x4606040D, 0x780A0716);
        } else {
            GuiDraw.verticalGradient(g, 0, 0, this.width, this.height, 0xFF07060D, 0xFF0D0A16);
        }
        // Skip two full-window additive passes when a near-opaque shell over the void hides them completely.
        if (SkyllaClientConfig.atmosphereFx()
                && HudLayoutMath.outerGlowVisible(liveBackdrop, SkyllaClientConfig.menuOpacity())) {
            renderOuterAmbient(g, t);
        }
        if (subtitleView != activeView || subtitleRevision != profile().revision()) {
            cachedSubtitle = activeMenuView().headerSubtitle();
            cachedSubtitleEmpty = cachedSubtitle.getString().isEmpty();
            subtitleView = activeView;
            subtitleRevision = profile().revision();
        }
        renderShell(g);
        renderHeader(g, mouseX, mouseY);

        // Suppress hover on view widgets covered by an overlay sheet or the settings popover.
        int effMouseX = mouseX;
        int effMouseY = mouseY;
        boolean coveredBySettings = settingsOpen && settingsPopover != null && settingsPopover.capturesMouse(mouseX, mouseY);
        boolean coveredByLoadouts = loadoutsOpen && loadoutPopover != null && loadoutPopover.capturesMouse(mouseX, mouseY);
        if (coveredBySettings || coveredByLoadouts) {
            effMouseX = -1;
            effMouseY = -1;
        }

        // View-switch settle: content & its widgets rise together by <=5px; hitboxes track exact drawn Y.
        int contentDy = viewSwitchSpring.isSettled() ? 0
                : Math.round((1.0F - UiAnimMath.easeOutCubic(Mth.clamp(viewSwitchSpring.value(), 0.0F, 1.0F))) * 5.0F);
        if (contentDy != 0 || lastContentDy != 0) {
            for (GuiEventListener w : viewWidgets) {
                if (w instanceof AbstractWidget aw) {
                    Integer baseY = viewWidgetBaseY.computeIfAbsent(aw, k -> k.getY() - lastContentDy);
                    aw.setY(baseY + contentDy);
                }
            }
            lastContentDy = contentDy;
        }
        if (contentDy != 0) {
            g.pose().pushPose();
            g.pose().translate(0.0F, contentDy, 0.0F);
            try {
                activeMenuView().render(g, effMouseX, effMouseY - contentDy, partialTick);
            } finally {
                g.pose().popPose();
            }
        } else {
            activeMenuView().render(g, effMouseX, effMouseY, partialTick);
        }
        renderFooter(g);

        // Draw popover surface BEFORE vanilla widgets so its toggle buttons render naturally on top.
        if (settingsOpen && settingsPopover != null) {
            GuiDraw.rect(g, shellRect.x() + 1, shellRect.y() + 22, shellRect.right() - 1, shellRect.bottom() - 1, 0x4405040B);
            settingsPopover.render(g, mouseX, mouseY);
        } else if (loadoutsOpen && loadoutPopover != null) {
            GuiDraw.rect(g, shellRect.x() + 1, shellRect.y() + 22, shellRect.right() - 1, shellRect.bottom() - 1, 0x4405040B);
            loadoutPopover.render(g, mouseX, mouseY);
        }

        // Vanilla widgets (search boxes, view buttons, shell nav, popover toggles). Popover toggles need
        // real mouse coordinates for hover feedback even while underlying view hover is suppressed.
        if (settingsOpen || loadoutsOpen) {
            super.render(g, mouseX, mouseY, partialTick);
        } else {
            super.render(g, effMouseX, effMouseY, partialTick);
        }

        renderToast(g);
        if (!settingsOpen && !loadoutsOpen) {
            activeMenuView().renderForeground(g, mouseX, mouseY, partialTick);
            renderHeaderTooltips(g, mouseX, mouseY);
            for (RuneMenuButton nav : navButtons.values()) {
                nav.renderTooltipIfHovered(g, font, mouseX, mouseY);
            }
            if (closeButton != null) closeButton.renderTooltipIfHovered(g, font, mouseX, mouseY);
            if (settingsButton != null) settingsButton.renderTooltipIfHovered(g, font, mouseX, mouseY);
            if (loadoutsButton != null) loadoutsButton.renderTooltipIfHovered(g, font, mouseX, mouseY);
            if (shortcutButton != null) shortcutButton.renderTooltipIfHovered(g, font, mouseX, mouseY);
        } else if (settingsOpen && settingsPopover != null) {
            settingsPopover.renderTooltips(g, mouseX, mouseY);
        } else if (loadoutPopover != null) {
            loadoutPopover.renderTooltips(g, mouseX, mouseY);
            if (loadoutsButton != null) loadoutsButton.renderTooltipIfHovered(g, font, mouseX, mouseY);
        }
    }

    private void renderOuterAmbient(final GuiGraphics g, final float t) {
        if (this.width < 80 || this.height < 80) {
            return;
        }
        float driftX = GuiDraw.fastSin(t * 0.21D) * this.width * 0.03F;
        float driftY = GuiDraw.fastCos(t * 0.17D) * this.height * 0.03F;
        GuiDraw.softGlowAdditive(g, this.width * 0.22F + driftX, this.height * 0.18F + driftY,
                this.width * 0.7F, 0x1A291B4D);
        GuiDraw.softGlowAdditive(g, this.width * 0.84F - driftX, this.height * 0.82F - driftY,
                this.width * 0.6F, 0x16332A1E);
    }

    private void renderShell(final GuiGraphics g) {
        RuneTheme.drawPanel(g, shellRect.x(), shellRect.y(), shellRect.w(), shellRect.h());
        int headerBottom = contentRect.y() - 2;
        GuiDraw.rect(g, shellRect.x() + 1, shellRect.y() + 1, shellRect.right() - 1, headerBottom, RuneTheme.surface(RuneTheme.HEADER_BG));
        GuiDraw.rect(g, shellRect.x() + 1, headerBottom - 1, shellRect.right() - 1, headerBottom, RuneTheme.DIVIDER);
        float switchT = UiAnimMath.easeOutCubic(Math.max(0.0F, Math.min(1.0F, viewSwitchSpring.value())));
        int accent = RuneTheme.mixRgb(previousAccent, activeView.accent(), switchT);
        if (!bottomNav) {
            GuiDraw.rect(g, shellRect.x() + 2, headerBottom - 2, shellRect.right() - 2, headerBottom - 1,
                    RuneTheme.withAlpha(accent, 90));
            // Luminous accent sweep glides across the header seam on each view switch.
            float sweepW = (shellRect.w() - 4) * switchT;
            GuiDraw.rect(g, shellRect.x() + 2, headerBottom - 2, shellRect.x() + 2 + sweepW, headerBottom - 1, accent);
        }
        if (bottomNav && this.height >= 175) {
            int navTop = shellRect.bottom() - 36;
            GuiDraw.rect(g, shellRect.x() + 1, navTop, shellRect.right() - 1, shellRect.bottom() - 1, RuneTheme.surface(RuneTheme.FOOTER_BG));
            GuiDraw.rect(g, shellRect.x() + 1, navTop, shellRect.right() - 1, navTop + 1, accent);
        }
    }

    private void renderHeader(final GuiGraphics g, final int mouseX, final int mouseY) {
        int x = shellRect.x() + 7;
        int y = shellRect.y() + (compactHeader ? 20 : 5);

        if (!compactHeader) {
            // Astral diamond crest.
            int cx = x + 6;
            int cy = y + 7;
            GuiDraw.rect(g, cx - 1, cy - 6, cx + 1, cy + 6, RuneTheme.ACCENT_PURPLE);
            GuiDraw.rect(g, cx - 6, cy - 1, cx + 6, cy + 1, RuneTheme.ACCENT_PURPLE);
            GuiDraw.rect(g, cx - 2, cy - 2, cx + 2, cy + 2, RuneTheme.TEXT_PRIMARY);
            g.drawString(font, TITLE_BOLD, x + 16, y + 2, RuneTheme.TEXT_PRIMARY, false);
            int titleEnd = x + 16 + font.width(TITLE_BOLD) + 8;
            Component sub = cachedSubtitle;
            int maxSub = Math.max(0, leftmostPillX() - titleEnd - 8);
            if (maxSub > 30 && !cachedSubtitleEmpty) {
                GuiDraw.drawTrimmed(g, font, sub, titleEnd, y + 2, maxSub, RuneTheme.TEXT_MUTED);
            }
        }

        ClientRuneSnapshot profile = profile();
        if (!coinPillRect.isEmpty()) {
            boolean hovered = coinPillRect.contains(mouseX, mouseY);
            GuiDraw.rect(g, coinPillRect.x(), coinPillRect.y(), coinPillRect.right(), coinPillRect.bottom(),
                    hovered ? 0xFF2B2231 : 0xFF211A2B);
            GuiDraw.outline(g, coinPillRect.x(), coinPillRect.y(), coinPillRect.w(), coinPillRect.h(),
                    hovered ? RuneTheme.COIN_GOLD : 0xFF5A452A);
            // Gold octagonal coin pip.
            int py = coinPillRect.y() + 7;
            GuiDraw.rect(g, coinPillRect.x() + 5, py - 2, coinPillRect.x() + 9, py + 2, RuneTheme.COIN_GOLD);
            GuiDraw.rect(g, coinPillRect.x() + 6, py - 3, coinPillRect.x() + 8, py + 3, RuneTheme.COIN_BRIGHT);

            long shownCoins = Math.round(displayedCoins);
            if (shownCoins == profile.runicCoins()) {
                shownCoins = profile.runicCoins();
            }
            if (cachedBalanceValue != shownCoins) {
                cachedBalanceValue = shownCoins;
                cachedBalance = CoinFormat.compact(shownCoins);
            }
            String balance = cachedBalance;
            long deltaAge = Util.getMillis() - coinDeltaAtMs;
            boolean showDelta = coinDelta != 0L && deltaAge >= 0L && deltaAge <= COIN_DELTA_MS;
            if (showDelta) {
                // Soft gold/crimson pulse behind the pill on coin gain/spend.
                float pulse = 1.0F - (float) deltaAge / (float) COIN_DELTA_MS;
                GuiDraw.softGlowAdditive(g, coinPillRect.centerX(), coinPillRect.centerY(),
                        coinPillRect.w() * 1.6F,
                        RuneTheme.withAlphaF(coinDelta > 0L ? RuneTheme.COIN_GOLD : RuneTheme.DANGER,
                                SkyllaClientConfig.reducedMotion() ? 0.0F : 0.25F * pulse));
            }
            int textX = coinPillRect.x() + 12;
            int textW = coinPillRect.w() - 14;
            if (showDelta && coinPillRect.w() >= 82) {
                String deltaStr = cachedDeltaStr;
                int dw = Math.min(textW / 2, font.width(deltaStr) + 2);
                float fade = deltaAge > COIN_DELTA_MS - 500L ? (COIN_DELTA_MS - deltaAge) / 500.0F : 1.0F;
                GuiDraw.drawTrimmed(g, font, balance, textX, py - 4, textW - dw - 2, RuneTheme.TEXT_PRIMARY, false);
                GuiDraw.drawTrimmed(g, font, deltaStr, coinPillRect.right() - 2 - dw, py - 4,
                        dw, RuneTheme.withAlphaF(coinDelta > 0L ? RuneTheme.STATUS_ACTIVE : RuneTheme.DANGER, fade), false);
            } else {
                GuiDraw.drawTrimmed(g, font, balance, textX, py - 4, textW, RuneTheme.TEXT_PRIMARY, false);
            }
        }

        if (!resonancePillRect.isEmpty()) {
            boolean hovered = resonancePillRect.contains(mouseX, mouseY);
            GuiDraw.rect(g, resonancePillRect.x(), resonancePillRect.y(),
                    resonancePillRect.right(), resonancePillRect.bottom(),
                    hovered ? 0xFF1C2E38 : 0xFF16242E);
            GuiDraw.outline(g, resonancePillRect.x(), resonancePillRect.y(),
                    resonancePillRect.w(), resonancePillRect.h(),
                    hovered ? RuneTheme.RESONANCE_AQUA : 0xFF2F5A6A);
            // Aqua Resonance crystal pip (diamond).
            int cx = resonancePillRect.x() + 7;
            int cy = resonancePillRect.y() + 7;
            GuiDraw.rect(g, cx - 1, cy - 3, cx + 1, cy + 3, RuneTheme.RESONANCE_AQUA);
            GuiDraw.rect(g, cx - 2, cy - 1, cx + 2, cy + 1, RuneTheme.ACCENT_TRANSCENDENT);
            long age = Util.getMillis() - resonanceDeltaAtMs;
            boolean showDelta = resonanceDelta != 0L && age >= 0L && age <= COIN_DELTA_MS;
            if (showDelta && !SkyllaClientConfig.reducedMotion()) {
                float pulse = 1.0F - (float) age / (float) COIN_DELTA_MS;
                GuiDraw.softGlowAdditive(g, resonancePillRect.centerX(), cy,
                        resonancePillRect.w() * 1.6F,
                        RuneTheme.withAlphaF(resonanceDelta > 0L ? RuneTheme.RESONANCE_AQUA : RuneTheme.WARNING,
                                0.25F * pulse));
            }
            long shown = Math.round(displayedResonance);
            if (cachedResBalanceValue != shown) {
                cachedResBalanceValue = shown;
                cachedResBalance = CoinFormat.compact(shown);
            }
            int tx = resonancePillRect.x() + 12;
            int tw = resonancePillRect.w() - 14;
            if (showDelta && resonancePillRect.w() >= 66) {
                int dw = Math.min(tw / 2, font.width(cachedResDeltaStr) + 2);
                float fade = age > COIN_DELTA_MS - 500L ? (COIN_DELTA_MS - age) / 500.0F : 1.0F;
                GuiDraw.drawTrimmed(g, font, cachedResBalance, tx, cy - 4, tw - dw - 2,
                        RuneTheme.RESONANCE_AQUA, false);
                GuiDraw.drawTrimmed(g, font, cachedResDeltaStr, resonancePillRect.right() - 2 - dw, cy - 4,
                        dw, RuneTheme.withAlphaF(resonanceDelta > 0L ? RuneTheme.STATUS_ACTIVE : RuneTheme.WARNING, fade),
                        false);
            } else {
                GuiDraw.drawTrimmed(g, font, cachedResBalance, tx, cy - 4, tw, RuneTheme.RESONANCE_AQUA, false);
            }
        }

        if (!activePillRect.isEmpty()) {
            int activeCount = profile.activeRunes().size();
            if (activeCount != cachedActiveCount || compactHeader != cachedActiveCompact) {
                cachedActiveCount = activeCount;
                cachedActiveCompact = compactHeader;
                cachedActiveLabel = compactHeader
                        ? activeCount + " " + com.hardysaint.skylla.client.ClientLang.tr("state.skylla.active")
                        : Component.translatable("gui.skylla.header.active_pill", activeCount).getString();
            }
            boolean hovered = activePillRect.contains(mouseX, mouseY);
            GuiDraw.rect(g, activePillRect.x(), activePillRect.y(), activePillRect.right(), activePillRect.bottom(),
                    hovered ? RuneTheme.ROW_HOVER : 0xFF1A2024);
            GuiDraw.outline(g, activePillRect.x(), activePillRect.y(), activePillRect.w(), activePillRect.h(),
                    activeCount > 0 ? 0xFF335A40 : RuneTheme.BORDER_MID);
            GuiDraw.rect(g, activePillRect.x() + 5, activePillRect.y() + 6, activePillRect.x() + 8, activePillRect.y() + 9,
                    activeCount > 0 ? RuneTheme.STATUS_ACTIVE : RuneTheme.TEXT_LOCKED);
            boolean chevron = activePillRect.w() >= 56;
            GuiDraw.drawTrimmed(g, font, cachedActiveLabel, activePillRect.x() + 11,
                    activePillRect.y() + 4, activePillRect.w() - (chevron ? 23 : 13),
                    activeCount > 0 ? RuneTheme.STATUS_ACTIVE : RuneTheme.TEXT_MUTED, false);
            if (chevron) {
                g.drawString(font, "▾", activePillRect.right() - 9, activePillRect.y() + 4,
                        hovered ? RuneTheme.TEXT_PRIMARY : RuneTheme.TEXT_MUTED, false);
            }
        }
    }

    private void renderHeaderTooltips(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (coinPillRect.contains(mouseX, mouseY)) {
            ClientRuneSnapshot p = profile();
            if (p.runicCoins() != tipCoins || p.totalCoinsEarned() != tipEarned || p.totalCoinsSpent() != tipSpent) {
                tipCoins = p.runicCoins();
                tipEarned = p.totalCoinsEarned();
                tipSpent = p.totalCoinsSpent();
                cachedCoinTip = List.of(
                        Component.translatable("gui.skylla.tooltip.coins", CoinFormat.exact(tipCoins))
                                .withStyle(ChatFormatting.GOLD),
                        Component.translatable("gui.skylla.tooltip.coins_earned", CoinFormat.exact(tipEarned))
                                .withStyle(ChatFormatting.GRAY),
                        Component.translatable("gui.skylla.tooltip.coins_spent", CoinFormat.exact(tipSpent))
                                .withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, cachedCoinTip, mouseX, mouseY);
        } else if (resonancePillRect.contains(mouseX, mouseY)) {
            ClientRuneSnapshot p = profile();
            if (p.resonance() != tipResonance || p.revision() < 0L && !cachedResTip.isEmpty()) {
                tipResonance = p.resonance();
                cachedResTip = List.of(
                        Component.translatable("gui.skylla.tooltip.resonance", CoinFormat.exact(tipResonance))
                                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                        Component.translatable("gui.skylla.tooltip.resonance_hint")
                                .withStyle(ChatFormatting.GRAY),
                        Component.translatable("gui.skylla.tooltip.resonance_click")
                                .withStyle(ChatFormatting.DARK_GRAY));
            }
            if (!cachedResTip.isEmpty()) {
                g.renderComponentTooltip(font, cachedResTip, mouseX, mouseY);
            }
        } else if (activePillRect.contains(mouseX, mouseY)) {
            ClientRuneSnapshot p = profile();
            if (p.revision() != tipActiveRevision || p.activeRunes().size() != tipActiveSize) {
                tipActiveRevision = p.revision();
                tipActiveSize = p.activeRunes().size();
                List<Component> lines = new ArrayList<>();
                lines.add(Component.translatable("gui.skylla.tooltip.active_header", tipActiveSize)
                        .withStyle(ChatFormatting.GREEN));
                p.activeRunes().stream()
                        .sorted(RuneLoadout::compareIds)
                        .forEach(id -> RuneRegistry.get(id).ifPresent(def -> lines.add(
                                Component.literal("• ").append(Component.translatable(def.translationKey()))
                                        .withStyle(ChatFormatting.GRAY))));
                if (p.activeRunes().isEmpty()) {
                    lines.add(Component.translatable("gui.skylla.tooltip.no_active").withStyle(ChatFormatting.DARK_GRAY));
                }
                int cap = economy().displayTuning().maxActiveRunes();
                if (cap >= 0) {
                    lines.add(Component.translatable("gui.skylla.tooltip.active_cap", tipActiveSize, cap)
                            .withStyle(ChatFormatting.DARK_AQUA));
                }
                lines.add(Component.translatable("gui.skylla.tooltip.active_presets")
                        .withStyle(ChatFormatting.DARK_GRAY));
                cachedActiveTip = List.copyOf(lines);
            }
            g.renderComponentTooltip(font, cachedActiveTip, mouseX, mouseY);
        }
    }

    private void renderFooter(final GuiGraphics g) {
        if (this.height < 175) {
            return;
        }
        int y = shellRect.bottom() - 11;
        GuiDraw.rect(g, shellRect.x() + 2, y - 3, shellRect.right() - 2, shellRect.bottom() - 1, RuneTheme.surface(RuneTheme.FOOTER_BG));
        boolean narrow = this.width < 380;
        if (narrow != cachedFooterNarrow) {
            cachedFooterNarrow = narrow;
            cachedFooterLine = buildFooterLine(activeMenuView().footerHints(), narrow);
        }
        GuiDraw.drawTrimmed(g, font, cachedFooterLine, shellRect.x() + 7, y,
                shellRect.w() - 14, RuneTheme.TEXT_MUTED, false);
    }

    private void renderToast(final GuiGraphics g) {
        if (toastText == null) {
            return;
        }
        long age = Util.getMillis() - toastAtMs;
        if (age < 0L || age > TOAST_DURATION_MS) {
            toastText = null;
            return;
        }
        int tw = Math.min(shellRect.w() - 16, font.width(toastText) + 18);
        if (tw < 40) {
            return;
        }
        float enter = toastSpring.step(1.0F, 18.0F, UiClock.dt());
        float exit = age > TOAST_DURATION_MS - 400L ? (TOAST_DURATION_MS - age) / 400.0F : 1.0F;
        float af = Math.max(0.0F, Math.min(1.0F, enter)) * exit;
        float ty = contentRect.y() + 3.0F - (1.0F - UiAnimMath.easeOutCubic(enter)) * 8.0F;
        float tx = shellRect.centerX() - tw * 0.5F;

        GuiDraw.softGlow(g, tx + tw * 0.5F, ty + 8.0F, tw * 1.35F,
                RuneTheme.withAlphaF(toastColor, 0.16F * af));
        GuiDraw.rect(g, tx, ty, tx + tw, ty + 16, RuneTheme.withAlphaF(0x161120, 0.94F * af));
        GuiDraw.outline(g, tx, ty, tw, 16, RuneTheme.withAlphaF(toastColor, 0.92F * af));
        GuiDraw.rect(g, tx + 1, ty + 2, tx + 3, ty + 14, RuneTheme.withAlphaF(toastColor, af));
        GuiDraw.drawTrimmed(g, font, toastText, (int) tx + 8, Math.round(ty) + 4, tw - 16,
                RuneTheme.withAlphaF(toastColor, af));
    }

    // --------------------------------------------------------------- Input & focus

    /** True when a search field currently has keyboard focus (prevents L keybind from closing the menu). */
    public boolean isTextInputFocused() {
        GuiEventListener focused = getFocused();
        return focused instanceof EditBox box && box.isFocused();
    }

    private boolean isSearchFocused() {
        return switch (activeView) {
            case COLLECTION -> viewCache.get(View.COLLECTION) instanceof SkillTreeView t && t.isSearchFocused();
            case STORE -> viewCache.get(View.STORE) instanceof StoreView s && s.isSearchFocused();
            default -> isTextInputFocused();
        };
    }

    private void focusSearchShortcut() {
        if (activeView == View.COLLECTION && viewCache.get(View.COLLECTION) instanceof SkillTreeView t) {
            t.focusSearch();
        } else if (activeView == View.STORE && viewCache.get(View.STORE) instanceof StoreView s) {
            s.focusSearch();
        } else {
            switchView(View.COLLECTION);
            if (viewCache.get(View.COLLECTION) instanceof SkillTreeView t) {
                t.focusSearch();
            }
        }
    }

    private boolean clearActiveSearch() {
        if (activeView == View.COLLECTION && viewCache.get(View.COLLECTION) instanceof SkillTreeView t) {
            return t.clearSearchIfNonEmpty();
        }
        if (activeView == View.STORE && viewCache.get(View.STORE) instanceof StoreView s) {
            return s.clearSearchIfNonEmpty();
        }
        return false;
    }

    private boolean isInspectorOverlayOpen() {
        if (activeView == View.COLLECTION && viewCache.get(View.COLLECTION) instanceof SkillTreeView t) {
            return t.isInspectorOpen();
        }
        if (activeView == View.STORE && viewCache.get(View.STORE) instanceof StoreView s) {
            return s.isInspectorOpen();
        }
        return false;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (settingsOpen) {
            if (settingsButton != null && GuiDraw.inside(mouseX, mouseY, settingsButton.getX(),
                    settingsButton.getY(), settingsButton.getWidth(), settingsButton.getHeight())) {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            if (settingsPopover != null && settingsPopover.capturesMouse(mouseX, mouseY)) {
                if (settingsPopover.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
                super.mouseClicked(mouseX, mouseY, button);
                return true;
            }
            toggleSettings();
            return true;
        }
        if (loadoutsOpen) {
            if (loadoutsButton != null && GuiDraw.inside(mouseX, mouseY, loadoutsButton.getX(),
                    loadoutsButton.getY(), loadoutsButton.getWidth(), loadoutsButton.getHeight())) {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            if (loadoutPopover != null && loadoutPopover.capturesMouse(mouseX, mouseY)) {
                if (loadoutPopover.mouseClicked(mouseX, mouseY, button)) {
                    super.mouseClicked(mouseX, mouseY, button);
                    return true;
                }
            }
            setLoadoutsOpen(false);
            return true;
        }
        // Widgets (search boxes, zoom/Fit buttons, inspector actions, Open/Sell buttons, nav) take priority;
        // only unconsumed clicks fall through to canvas panning/node selection, card grids, or item slots.
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (activeMenuView().mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (resonancePillRect.contains(mouseX, mouseY) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            focusTreeNode(SkillTreeGraph.NEXUS_ID, true);
            return true;
        }
        if (activePillRect.contains(mouseX, mouseY)) {
            boolean chevronZone = activePillRect.w() >= 56 && mouseX >= activePillRect.right() - 13;
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && chevronZone)) {
                toggleLoadouts();
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                focusTreeNode(SkillTreeGraph.NEXUS_ID, true);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (settingsOpen && settingsPopover != null && settingsPopover.mouseReleased(mouseX, mouseY, button)) {
            return true;
        }
        if (loadoutsOpen && loadoutPopover != null && loadoutPopover.mouseReleased(mouseX, mouseY, button)) {
            return true;
        }
        if (!settingsOpen && !loadoutsOpen && activeMenuView().mouseReleased(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(
            final double mouseX, final double mouseY, final int button, final double dragX, final double dragY) {
        if (settingsOpen) {
            return settingsPopover != null && settingsPopover.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (loadoutsOpen) {
            return loadoutPopover != null && loadoutPopover.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (activeMenuView().mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (settingsOpen) {
            return settingsPopover == null || settingsPopover.mouseScrolled(mouseX, mouseY, delta);
        }
        if (loadoutsOpen) {
            return loadoutPopover == null || loadoutPopover.mouseScrolled(mouseX, mouseY, delta);
        }
        if (activeMenuView().mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (loadoutsOpen) {
                setLoadoutsOpen(false);
                return true;
            }
            if (settingsOpen) {
                toggleSettings();
                return true;
            }
            if (isSearchFocused()) {
                if (!clearActiveSearch() && getFocused() != null) {
                    getFocused().setFocused(false);
                    setFocused(null);
                }
                return true;
            }
            if (!searchQuery.isEmpty() && clearActiveSearch()) {
                return true;
            }
            if (isInspectorOverlayOpen()) {
                inspectorClose();
                return true;
            }
            onClose();
            return true;
        }

        if (!isTextInputFocused()) {
            // OPEN_MENU uses KeyConflictContext.IN_GAME (inactive while a Screen is open), so handle
            // toggle-to-close directly here — otherwise rebinding or pressing L inside the menu did nothing.
            if (!SkyllaKeyBindings.OPEN_MENU.isUnbound()
                    && SkyllaKeyBindings.OPEN_MENU.matches(keyCode, scanCode)) {
                onClose();
                return true;
            }
            if (this.minecraft != null && !this.minecraft.options.keyInventory.isUnbound()
                    && this.minecraft.options.keyInventory.matches(keyCode, scanCode)) {
                onClose();
                return true;
            }
        }

        if (!isTextInputFocused() && !settingsOpen) {
            if (keyCode == GLFW.GLFW_KEY_P && !hasControlDown() && !hasAltDown()) {
                toggleLoadouts();
                return true;
            }
            if (hasControlDown() && keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_3) {
                quickApplyPreset(keyCode - GLFW.GLFW_KEY_0);
                return true;
            }
            if (loadoutsOpen) {
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_SLASH || (keyCode == GLFW.GLFW_KEY_F && hasControlDown())) {
                focusSearchShortcut();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_TAB && !hasAltDown()) {
                switchView(hasShiftDown() ? activeView.previous() : activeView.next());
                return true;
            }
            if (keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F4) {
                switchView(View.values()[keyCode - GLFW.GLFW_KEY_F1]);
                return true;
            }
        }

        if (!settingsOpen && !loadoutsOpen && activeMenuView().keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        syncShortcutButton();
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        // Commit any coalesced wheel / HUD-preview drag edits before returning to gameplay.
        SkyllaClientConfig.flushPendingSave();
        super.onClose();
    }

    private void syncShortcutButton() {
        if (shortcutButton == null) {
            return;
        }
        Component keyLabel = SkyllaKeyBindings.OPEN_MENU.getTranslatedKeyMessage();
        if (!keyLabel.equals(lastKeybindLabel)) {
            lastKeybindLabel = keyLabel;
            String plain = keyLabel.getString();
            shortcutButton.setMessage(Component.literal(plain.length() > 2 ? plain.substring(0, 1) : plain));
            shortcutButton.tooltip(Component.translatable("gui.skylla.keybind_tip", keyLabel));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}