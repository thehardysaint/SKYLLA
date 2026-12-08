package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.client.ClientLang;
import com.hardysaint.skylla.client.HudLayoutMath;
import com.hardysaint.skylla.client.SkyllaHudOverlay;
import com.hardysaint.skylla.client.UiAnimMath;
import com.hardysaint.skylla.client.UiClock;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRegistry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Tabbed Preferences popover (HUD / Interface). Every control writes {@code skylla-client.toml}
 * immediately and previews live: the HUD tab includes a 1:1 draggable corner preview over split
 * bright-sky / dark-cave mock terrain, while Interface changes apply directly to the open menu shell.
 *
 * <p>Rows scroll in whole 19px steps so child {@link RuneMenuButton} hitboxes always sit strictly inside
 * the list viewport (zero scissor bleed over tabs/preview/footer). {@link #reattach()} re-registers
 * persistent buttons after {@code Screen.init()} clears widgets on window resize (v0.2.3 bug fix).</p>
 */
public final class SettingsPopover {
    private static final int ROW_H = 15;
    private static final int ROW_STEP = 19;

    private enum Tab {
        HUD("gui.skylla.settings.tab.hud"),
        INTERFACE("gui.skylla.settings.tab.interface");

        final Component label;

        Tab(final String key) {
            this.label = Component.translatable(key);
        }
    }

    private interface Row {
        Tab tab();

        Component label();

        @Nullable
        List<Component> tip();

        List<RuneMenuButton> controls();

        /** Draws row label / centered stepper value inside the list viewport. */
        void renderLabel(GuiGraphics g, Font font, int x, int y, int w, int color, int accentColor);

        /** Optional wheel adjustment when hovering anywhere on the row (steppers). */
        default boolean onScroll(final double delta) {
            return false;
        }
    }

    private final class ToggleRow implements Row {
        final Tab tab;
        final Component label;
        final List<Component> tip;
        final BooleanSupplier getter;
        final Consumer<Boolean> setter;
        final RuneMenuButton button;
        final BooleanSupplier enabledWhen;

        ToggleRow(final Tab tab, final String labelKey, final String tipKey,
                  final BooleanSupplier getter, final Consumer<Boolean> setter) {
            this(tab, labelKey, tipKey, getter, setter, () -> true);
        }

        ToggleRow(final Tab tab, final String labelKey, final String tipKey,
                  final BooleanSupplier getter, final Consumer<Boolean> setter,
                  final BooleanSupplier enabledWhen) {
            this.tab = tab;
            this.label = Component.translatable(labelKey);
            this.tip = List.of(Component.translatable(labelKey), Component.translatable(tipKey));
            this.getter = getter;
            this.setter = setter;
            this.enabledWhen = enabledWhen;
            this.button = new RuneMenuButton(0, 0, 34, ROW_H, Component.empty(), RuneTheme.STATUS_ACTIVE, () -> {
                setter.accept(!getter.getAsBoolean());
            }).tooltip(() -> tip);
        }

        @Override public Tab tab() { return tab; }
        @Override public Component label() { return label; }
        @Override public List<Component> tip() { return tip; }
        @Override public List<RuneMenuButton> controls() { return List.of(button); }

        @Override
        public void renderLabel(final GuiGraphics g, final Font font, final int x, final int y, final int w,
                                final int color, final int accentColor) {
            int c = enabledWhen.getAsBoolean() ? color : RuneTheme.TEXT_LOCKED;
            GuiDraw.drawTrimmed(g, font, label, x, y + 4, button.getX() - x - 5, c);
        }
    }

    private final class CycleRow implements Row {
        final Tab tab;
        final Component label;
        final List<Component> tip;
        final Supplier<Component> text;
        final RuneMenuButton button;
        Component lastText = Component.empty();

        CycleRow(final Tab tab, final String labelKey, final String tipKey,
                 final Supplier<Component> text, final Runnable onCycle) {
            this.tab = tab;
            this.label = Component.translatable(labelKey);
            this.tip = List.of(Component.translatable(labelKey), Component.translatable(tipKey));
            this.text = text;
            this.button = new RuneMenuButton(0, 0, 88, ROW_H, Component.empty(), RuneTheme.ACCENT_PURPLE, onCycle)
                    .tooltip(() -> tip);
        }

        @Override public Tab tab() { return tab; }
        @Override public Component label() { return label; }
        @Override public List<Component> tip() { return tip; }
        @Override public List<RuneMenuButton> controls() { return List.of(button); }

        @Override
        public void renderLabel(final GuiGraphics g, final Font font, final int x, final int y, final int w,
                                final int color, final int accentColor) {
            GuiDraw.drawTrimmed(g, font, label, x, y + 4, button.getX() - x - 5, color);
        }
    }

    private final class StepperRow implements Row {
        final Tab tab;
        final Component label;
        final List<Component> tip;
        final IntSupplier getter;
        final int min;
        final int max;
        final int step;
        final IntConsumer setter;
        final IntFunction<String> formatter;
        final RuneMenuButton minus;
        final RuneMenuButton plus;
        final List<RuneMenuButton> buttons;
        int lastVal = Integer.MIN_VALUE;
        String valueText = "";

        StepperRow(final Tab tab, final String labelKey, final String tipKey,
                   final IntSupplier getter, final int min, final int max, final int step,
                   final String suffix, final IntConsumer setter) {
            this(tab, labelKey, tipKey, getter, min, max, step, suffix, setter, v -> v + suffix);
        }

        StepperRow(final Tab tab, final String labelKey, final String tipKey,
                   final IntSupplier getter, final int min, final int max, final int step,
                   final String suffix, final IntConsumer setter, final IntFunction<String> formatter) {
            this.tab = tab;
            this.label = Component.translatable(labelKey);
            this.tip = List.of(Component.translatable(labelKey), Component.translatable(tipKey));
            this.getter = getter;
            this.min = min;
            this.max = max;
            this.step = step;
            this.setter = setter;
            this.formatter = formatter;
            this.minus = new RuneMenuButton(0, 0, 16, ROW_H, Component.literal("-"), RuneTheme.ACCENT_PURPLE,
                    () -> adjust(-1)).tooltip(() -> tip);
            this.plus = new RuneMenuButton(0, 0, 16, ROW_H, Component.literal("+"), RuneTheme.ACCENT_PURPLE,
                    () -> adjust(1)).tooltip(() -> tip);
            this.buttons = List.of(minus, plus);
        }

        void adjust(final int dir) {
            int fine = Screen.hasShiftDown() ? 1 : step;
            int next = Math.max(min, Math.min(max, getter.getAsInt() + dir * fine));
            setter.accept(next);
        }

        @Override public Tab tab() { return tab; }
        @Override public Component label() { return label; }
        @Override public List<Component> tip() { return tip; }
        @Override public List<RuneMenuButton> controls() { return buttons; }

        @Override
        public boolean onScroll(final double delta) {
            if (delta == 0.0D) {
                return false;
            }
            adjust(delta > 0.0D ? 1 : -1);
            return true;
        }

        @Override
        public void renderLabel(final GuiGraphics g, final Font font, final int x, final int y, final int w,
                                final int color, final int accentColor) {
            int val = getter.getAsInt();
            if (val != lastVal) {
                lastVal = val;
                valueText = formatter.apply(val);
                minus.active = val > min;
                plus.active = val < max;
            }
            int valueW = 36;
            GuiDraw.drawTrimmed(g, font, label, x, y + 4, Math.max(8, minus.getX() - x - valueW - 3), color);
            int tw = font.width(valueText);
            int vx = minus.getX() - 2 - tw;
            if (vx >= x + 4) {
                g.drawString(font, valueText, vx, y + 4, accentColor, false);
            }
        }
    }

    private final class PresetRow implements Row {
        final Tab tab;
        final List<RuneMenuButton> buttons;

        PresetRow(final Tab tab, final String tipKey, final IntConsumer apply, final String... keys) {
            this.tab = tab;
            List<RuneMenuButton> list = new ArrayList<>(keys.length);
            List<Component> tip = List.of(Component.translatable(tipKey));
            for (int i = 0; i < keys.length; i++) {
                final int idx = i;
                list.add(new RuneMenuButton(0, 0, 40, ROW_H, Component.translatable(keys[i]),
                        RuneTheme.BORDER_GLOW, () -> apply.accept(idx)).tooltip(() -> tip));
            }
            this.buttons = List.copyOf(list);
        }

        @Override public Tab tab() { return tab; }
        @Override public Component label() { return Component.empty(); }
        @Override public List<Component> tip() { return null; }
        @Override public List<RuneMenuButton> controls() { return buttons; }

        @Override
        public void renderLabel(final GuiGraphics g, final Font font, final int x, final int y, final int w,
                                final int color, final int accentColor) {
        }
    }

    private static final ResourceLocation ID_BLOODRUSH = Skylla.id("bloodrush");
    private static final ResourceLocation ID_AEGIS = Skylla.id("aegis");
    private static final ResourceLocation ID_BERSERKER = Skylla.id("berserker");
    private static final ResourceLocation[] PREVIEW_IDS = new ResourceLocation[3];
    private static final Component TITLE = Component.translatable("gui.skylla.settings.title");
    private static final Component POSITION_LABEL = Component.translatable("gui.skylla.settings.position");
    private static final List<Component> POSITION_TIP = List.of(
            Component.translatable("gui.skylla.settings.position"),
            Component.translatable("gui.skylla.settings.tip.position"));
    private static final Component YES_LABEL = Component.translatable("state.skylla.yes");
    private static final Component NO_LABEL = Component.translatable("state.skylla.no");
    private static final Component LIVE_HINT = Component.translatable("gui.skylla.settings.live_hint");
    private static final List<Component> PREVIEW_TIP = List.of(
            Component.translatable("gui.skylla.settings.preview"),
            Component.translatable("gui.skylla.settings.tip.preview"));
    private static final Component[] ANCHOR_LABELS;
    private static final Component[] ORIENTATION_LABELS;
    private static final Component[] SKIN_LABELS;
    private static final Component[] WALLET_LABELS;
    private static final ResourceLocation ID_AEGIS_ASCENDED = Skylla.id("aegis_6");
    private static final ResourceLocation ID_TEMPO_PREVIEW = Skylla.id("tempo_3");

    static {
        HudLayoutMath.Anchor[] anchors = HudLayoutMath.Anchor.values();
        ANCHOR_LABELS = new Component[anchors.length];
        for (HudLayoutMath.Anchor a : anchors) {
            ANCHOR_LABELS[a.ordinal()] = Component.translatable(a.translationKey());
        }
        HudLayoutMath.Orientation[] ors = HudLayoutMath.Orientation.values();
        ORIENTATION_LABELS = new Component[ors.length];
        for (HudLayoutMath.Orientation o : ors) {
            ORIENTATION_LABELS[o.ordinal()] = Component.translatable(o.translationKey());
        }
        HudLayoutMath.Skin[] skins = HudLayoutMath.Skin.values();
        SKIN_LABELS = new Component[skins.length];
        for (HudLayoutMath.Skin sk : skins) {
            SKIN_LABELS[sk.ordinal()] = Component.translatable(sk.translationKey());
        }
        HudLayoutMath.WalletMode[] modes = HudLayoutMath.WalletMode.values();
        WALLET_LABELS = new Component[modes.length];
        for (HudLayoutMath.WalletMode m : modes) {
            WALLET_LABELS[m.ordinal()] = Component.translatable(m.translationKey());
        }
    }

    private final RuneMenuScreen host;
    private final List<RuneMenuButton> allButtons = new ArrayList<>();
    private final RuneMenuButton hudTabButton;
    private final RuneMenuButton uiTabButton;
    private final RuneMenuButton resetAllButton;
    private final List<RuneMenuButton> nudgeButtons = new ArrayList<>();
    private final RuneMenuButton resetPosButton;
    private final List<Row> hudRows = new ArrayList<>();
    private final List<Row> uiRows = new ArrayList<>();

    private Tab activeTab = Tab.HUD;
    private Rect bounds = new Rect(0, 0, 0, 0);
    private Rect previewRect = new Rect(0, 0, 0, 0);
    private int listX;
    private int listW;
    private int listTop;
    private int visibleRows = 1;
    private int scrollRow;
    private boolean visible;
    private boolean attached;

    private final UiAnimMath.Spring openSpring = new UiAnimMath.Spring(0.0F);
    private int lastSlideDy;

    // Preview drag state
    private boolean draggingPreview;
    private double lastDragX;
    private double lastDragY;
    private long lastPreviewClickMs;
    private int lastFooterX = Integer.MIN_VALUE;
    private int lastFooterY = Integer.MIN_VALUE;
    private String cachedOffsetText = "";

    @Nullable
    private Row hoveredRow;

    public SettingsPopover(final RuneMenuScreen host) {
        this.host = host;
        hudTabButton = register(new RuneMenuButton(0, 0, 60, 14, Tab.HUD.label, RuneTheme.ACCENT_PURPLE,
                () -> setTab(Tab.HUD)));
        uiTabButton = register(new RuneMenuButton(0, 0, 60, 14, Tab.INTERFACE.label, RuneTheme.ACCENT_PURPLE,
                () -> setTab(Tab.INTERFACE)));
        resetAllButton = register(new RuneMenuButton(0, 0, 58, 13,
                Component.translatable("gui.skylla.settings.reset_all"), RuneTheme.WARNING, () -> {
            SkyllaClientConfig.resetAllPreferences();
            scrollRow = 0;
        }).tooltip(Component.translatable("gui.skylla.settings.tip.reset_all")));

        // Position row controls (registered once via addRow(nudgeRow) below)
        int[] dx = {-1, 1, 0, 0};
        int[] dy = {0, 0, -1, 1};
        String[] arrows = {"◀", "▶", "▲", "▼"};
        for (int i = 0; i < 4; i++) {
            final int nx = dx[i];
            final int ny = dy[i];
            nudgeButtons.add(new RuneMenuButton(0, 0, 15, ROW_H, Component.literal(arrows[i]),
                    RuneTheme.BORDER_LIGHT, () -> {
                        int step = Screen.hasShiftDown() ? HudLayoutMath.NUDGE_STEP_FAST : HudLayoutMath.NUDGE_STEP;
                        SkyllaClientConfig.nudgeHudOffset(nx * step, ny * step);
                    }).tooltip(() -> POSITION_TIP));
        }
        resetPosButton = new RuneMenuButton(0, 0, 36, ROW_H,
                Component.translatable("gui.skylla.settings.reset_offsets"), RuneTheme.BORDER_GLOW,
                SkyllaClientConfig::resetHudPosition).tooltip(() -> POSITION_TIP);
        List<RuneMenuButton> posControls = new ArrayList<>(nudgeButtons);
        posControls.add(resetPosButton);
        Row nudgeRow = new Row() {
            @Override public Tab tab() { return Tab.HUD; }
            @Override public Component label() { return POSITION_LABEL; }
            @Override public List<Component> tip() { return POSITION_TIP; }
            @Override public List<RuneMenuButton> controls() { return posControls; }
            @Override
            public void renderLabel(final GuiGraphics g, final Font font, final int x, final int y, final int w,
                                    final int color, final int accentColor) {
                GuiDraw.drawTrimmed(g, font, POSITION_LABEL, x, y + 4, nudgeButtons.get(0).getX() - x - 4, color);
            }
            @Override
            public boolean onScroll(final double delta) {
                if (delta == 0.0D) return false;
                int step = Screen.hasShiftDown() ? HudLayoutMath.NUDGE_STEP_FAST : HudLayoutMath.NUDGE_STEP;
                SkyllaClientConfig.nudgeHudOffset(0, delta > 0.0D ? -step : step);
                return true;
            }
        };

        // HUD rows
        addRow(new PresetRow(Tab.HUD, "gui.skylla.settings.tip.presets_hud", SkyllaClientConfig::applyHudPreset,
                "gui.skylla.settings.preset.classic", "gui.skylla.settings.preset.glass",
                "gui.skylla.settings.preset.minimal", "gui.skylla.settings.preset.ascendant"));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_enabled", "gui.skylla.settings.tip.hud",
                SkyllaClientConfig::hudEnabled, SkyllaClientConfig::setHudEnabled));
        addRow(new CycleRow(Tab.HUD, "gui.skylla.settings.anchor", "gui.skylla.settings.tip.anchor",
                () -> ANCHOR_LABELS[SkyllaClientConfig.hudAnchor().ordinal()], SkyllaClientConfig::cycleHudAnchor));
        addRow(new CycleRow(Tab.HUD, "gui.skylla.settings.skin", "gui.skylla.settings.tip.skin",
                () -> SKIN_LABELS[SkyllaClientConfig.hudSkin().ordinal()], SkyllaClientConfig::cycleHudSkin));
        addRow(new CycleRow(Tab.HUD, "gui.skylla.settings.wallet", "gui.skylla.settings.tip.wallet",
                () -> WALLET_LABELS[SkyllaClientConfig.hudWalletMode().ordinal()], SkyllaClientConfig::cycleHudWalletMode));
        addRow(new CycleRow(Tab.HUD, "gui.skylla.settings.orientation", "gui.skylla.settings.tip.orientation",
                () -> ORIENTATION_LABELS[SkyllaClientConfig.hudOrientation().ordinal()], () -> {
                    if (SkyllaClientConfig.hudCompact()) {
                        SkyllaClientConfig.setHudCompact(false);
                    }
                    SkyllaClientConfig.cycleHudOrientation();
                }));
        addRow(new StepperRow(Tab.HUD, "gui.skylla.settings.scale", "gui.skylla.settings.tip.scale",
                () -> (int) Math.round(SkyllaClientConfig.hudScale() * 100.0D), 75, 150, 25, "",
                v -> SkyllaClientConfig.setHudScale(v / 100.0D),
                v -> String.format(Locale.ROOT, "%.2fx", v / 100.0D)));
        addRow(new StepperRow(Tab.HUD, "gui.skylla.settings.hud_opacity", "gui.skylla.settings.tip.hud_opacity",
                SkyllaClientConfig::hudBackgroundOpacity, 0, 100, 10, "%", SkyllaClientConfig::setHudBackgroundOpacity));
        addRow(new StepperRow(Tab.HUD, "gui.skylla.settings.max_chips", "gui.skylla.settings.tip.max_chips",
                SkyllaClientConfig::hudMaxChips, HudLayoutMath.MIN_MAX_CHIPS, HudLayoutMath.MAX_MAX_CHIPS, 1, "",
                SkyllaClientConfig::setHudMaxChips));
        addRow(nudgeRow);
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_compact", "gui.skylla.settings.tip.compact",
                SkyllaClientConfig::hudCompact, SkyllaClientConfig::setHudCompact));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_timers", "gui.skylla.settings.tip.timers",
                SkyllaClientConfig::hudShowTimers, SkyllaClientConfig::setHudShowTimers,
                () -> !SkyllaClientConfig.hudCompact()));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_progress", "gui.skylla.settings.tip.progress",
                SkyllaClientConfig::hudShowProgress, SkyllaClientConfig::setHudShowProgress));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_shadow", "gui.skylla.settings.tip.shadow",
                SkyllaClientConfig::hudTextShadow, SkyllaClientConfig::setHudTextShadow));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_proc_flashes", "gui.skylla.settings.tip.proc_flashes",
                SkyllaClientConfig::hudProcFlashes, SkyllaClientConfig::setHudProcFlashes));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_rarity_rims", "gui.skylla.settings.tip.rarity_rims",
                SkyllaClientConfig::hudRarityRims, SkyllaClientConfig::setHudRarityRims));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_ready_cooldowns", "gui.skylla.settings.tip.ready",
                SkyllaClientConfig::hudShowReadyCooldowns, SkyllaClientConfig::setHudShowReadyCooldowns,
                SkyllaClientConfig::hudShowCooldowns));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_surges", "gui.skylla.settings.tip.surges",
                SkyllaClientConfig::hudShowSurges, SkyllaClientConfig::setHudShowSurges));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_cooldowns", "gui.skylla.settings.tip.cooldowns",
                SkyllaClientConfig::hudShowCooldowns, SkyllaClientConfig::setHudShowCooldowns));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_stances", "gui.skylla.settings.tip.stances",
                SkyllaClientConfig::hudShowStances, SkyllaClientConfig::setHudShowStances));
        addRow(new ToggleRow(Tab.HUD, "gui.skylla.settings.hud_hide_debug", "gui.skylla.settings.tip.hide_debug",
                SkyllaClientConfig::hudHideInDebug, SkyllaClientConfig::setHudHideInDebug));


        // Interface rows
        addRow(new PresetRow(Tab.INTERFACE, "gui.skylla.settings.tip.presets_ui", SkyllaClientConfig::applyInterfacePreset,
                "gui.skylla.settings.preset.solid", "gui.skylla.settings.preset.glass", "gui.skylla.settings.preset.lite"));
        addRow(new StepperRow(Tab.INTERFACE, "gui.skylla.settings.menu_opacity", "gui.skylla.settings.tip.menu_opacity",
                SkyllaClientConfig::menuOpacity, HudLayoutMath.MIN_MENU_OPACITY_PERCENT,
                HudLayoutMath.MAX_MENU_OPACITY_PERCENT, 5, "%", SkyllaClientConfig::setMenuOpacity));
        addRow(new ToggleRow(Tab.INTERFACE, "gui.skylla.settings.transparent_backdrop", "gui.skylla.settings.tip.backdrop",
                SkyllaClientConfig::transparentBackdrop, SkyllaClientConfig::setTransparentBackdrop));
        addRow(new ToggleRow(Tab.INTERFACE, "gui.skylla.settings.atmosphere_fx", "gui.skylla.settings.tip.atmosphere",
                SkyllaClientConfig::atmosphereFx, SkyllaClientConfig::setAtmosphereFx));
        addRow(new ToggleRow(Tab.INTERFACE, "gui.skylla.settings.tree_vignette", "gui.skylla.settings.tip.vignette",
                SkyllaClientConfig::treeVignette, SkyllaClientConfig::setTreeVignette));
        addRow(new ToggleRow(Tab.INTERFACE, "gui.skylla.settings.reduced_motion", "gui.skylla.settings.tip.motion",
                SkyllaClientConfig::reducedMotion, SkyllaClientConfig::setReducedMotion));
        addRow(new ToggleRow(Tab.INTERFACE, "gui.skylla.settings.remember_camera", "gui.skylla.settings.tip.camera",
                SkyllaClientConfig::rememberCamera, SkyllaClientConfig::setRememberCamera));
        addRow(new ToggleRow(Tab.INTERFACE, "gui.skylla.settings.tree_labels", "gui.skylla.settings.tip.labels",
                SkyllaClientConfig::treeLabels, SkyllaClientConfig::setTreeLabels));
    }

    private void addRow(final Row row) {
        (row.tab() == Tab.HUD ? hudRows : uiRows).add(row);
        for (RuneMenuButton b : row.controls()) {
            register(b);
        }
    }

    private RuneMenuButton register(final RuneMenuButton b) {
        allButtons.add(b);
        return b;
    }

    /** Re-registers persistent popover widgets after {@code RuneMenuScreen.init()} cleared screen widgets. */
    public void reattach() {
        for (RuneMenuButton b : allButtons) {
            host.addShellWidget(b);
        }
        attached = true;
    }

    private void setTab(final Tab tab) {
        if (activeTab != tab) {
            activeTab = tab;
            scrollRow = 0;
            draggingPreview = false;
            layoutTabContent();
            syncControlPositions(lastSlideDy);
        }
    }

    private List<Row> activeRows() {
        return activeTab == Tab.HUD ? hudRows : uiRows;
    }

    public void setVisible(final boolean value) {
        if (value && !visible) {
            openSpring.snap(SkyllaClientConfig.reducedMotion() ? 1.0F : 0.0F);
        }
        if (!value) {
            if (draggingPreview || visible) {
                SkyllaClientConfig.flushPendingSave();
            }
            draggingPreview = false;
        }
        this.visible = value;
        if (!value) {
            for (RuneMenuButton b : allButtons) {
                b.visible = false;
            }
        }
    }

    public void layout(final Rect newBounds) {
        this.bounds = newBounds;
        listX = bounds.x() + 7;
        listW = bounds.w() - 14;
        int tabsY = bounds.y() + 19;
        int tabW = (listW - 3) / 2;
        hudTabButton.setBounds(listX, tabsY, tabW, 14);
        uiTabButton.setBounds(listX + tabW + 3, tabsY, listW - tabW - 3, 14);

        resetAllButton.setBounds(bounds.right() - 7 - 56, bounds.bottom() - 15, 56, 13);
        layoutTabContent();
        lastSlideDy = Integer.MIN_VALUE;
        syncControlPositions(0);
    }

    private void layoutTabContent() {
        int contentTop = bounds.y() + 19 + 18;
        if (activeTab == Tab.HUD && bounds.h() >= 170) {
            int ph = bounds.h() >= 220 ? 60 : 46;
            previewRect = new Rect(listX, contentTop, listW, ph);
            listTop = previewRect.bottom() + 4;
        } else {
            previewRect = new Rect(0, 0, 0, 0);
            // Reserve 13px above the Interface list for the live-preview hint strip.
            listTop = contentTop + (activeTab == Tab.INTERFACE ? 13 : 0);
        }
        int availListH = Math.max(ROW_STEP, bounds.bottom() - 18 - listTop);
        visibleRows = Math.max(1, availListH / ROW_STEP);
        clampScroll();
    }

    private void clampScroll() {
        int max = Math.max(0, activeRows().size() - visibleRows);
        scrollRow = Math.max(0, Math.min(max, scrollRow));
    }

    private void syncControlPositions(final int slideDy) {
        hudTabButton.visible = visible;
        uiTabButton.visible = visible;
        resetAllButton.visible = visible;
        hudTabButton.setSelected(activeTab == Tab.HUD);
        uiTabButton.setSelected(activeTab == Tab.INTERFACE);
        // Tab & footer buttons stay pinned to the panel during its 6px entrance slide.
        int baseTabsY = bounds.y() + 19;
        hudTabButton.setY(baseTabsY + slideDy);
        uiTabButton.setY(baseTabsY + slideDy);
        resetAllButton.setY(bounds.bottom() - 15 + slideDy);

        for (RuneMenuButton b : allButtons) {
            if (b != hudTabButton && b != uiTabButton && b != resetAllButton) {
                b.visible = false;
            }
        }
        if (!visible) {
            return;
        }
        List<Row> act = activeRows();
        for (int slot = 0; slot < visibleRows && scrollRow + slot < act.size(); slot++) {
            Row row = act.get(scrollRow + slot);
            int y = listTop + slot * ROW_STEP + slideDy;
            List<RuneMenuButton> ctrls = row.controls();
            if (row instanceof ToggleRow tr) {
                boolean on = tr.getter.getAsBoolean();
                tr.button.setMessage(on ? YES_LABEL : NO_LABEL);
                tr.button.setSelected(on);
                tr.button.setAccent(on ? RuneTheme.STATUS_ACTIVE : RuneTheme.BORDER_LIGHT);
                tr.button.active = tr.enabledWhen.getAsBoolean();
                tr.button.setBounds(listX + listW - 34, y, 34, ROW_H);
                tr.button.visible = true;
            } else if (row instanceof CycleRow cr) {
                Component txt = cr.text.get();
                if (!txt.equals(cr.lastText)) {
                    cr.lastText = txt;
                    cr.button.setMessage(txt);
                }
                int bw = Math.min(104, Math.max(60, listW - 62));
                cr.button.setBounds(listX + listW - bw, y, bw, ROW_H);
                cr.button.visible = true;
            } else if (row instanceof StepperRow sr) {
                int rx = listX + listW;
                sr.plus.setBounds(rx - 16, y, 16, ROW_H);
                sr.minus.setBounds(rx - 35, y, 16, ROW_H);
                sr.plus.visible = true;
                sr.minus.visible = true;
            } else if (row instanceof PresetRow pr) {
                int n = pr.buttons.size();
                int gap = 3;
                int bw = (listW - gap * (n - 1)) / n;
                for (int i = 0; i < n; i++) {
                    int bx = listX + i * (bw + gap);
                    int w = i == n - 1 ? listX + listW - bx : bw;
                    pr.buttons.get(i).setBounds(bx, y, Math.max(12, w), ROW_H);
                    pr.buttons.get(i).visible = true;
                }
            } else if (!ctrls.isEmpty()) {
                // Position row: Reset button (36px) + 4 arrow keys (15px each, 1px gap)
                int totalW = 36 + 3 + 4 * 16 - 1;
                int startX = listX + listW - totalW;
                for (int i = 0; i < 4; i++) {
                    nudgeButtons.get(i).setBounds(startX + i * 16, y, 15, ROW_H);
                    nudgeButtons.get(i).visible = true;
                }
                resetPosButton.setBounds(startX + 64 + 3, y, 36, ROW_H);
                resetPosButton.visible = true;
            }
        }
    }

    public void refreshLabels() {
        // Labels are resolved live in syncControlPositions/renderLabel; retained for caller compatibility.
    }

    public void render(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (bounds.isEmpty()) {
            return;
        }
        if (!attached) {
            reattach();
        }
        float open = openSpring.step(1.0F, 18.0F, UiClock.dt());
        float af = Math.max(0.0F, Math.min(1.0F, open));
        int slideDy = openSpring.isSettled() ? 0 : Math.round((1.0F - UiAnimMath.easeOutCubic(af)) * 6.0F);
        lastSlideDy = slideDy;
        syncControlPositions(slideDy);

        GuiDraw.rect(g, bounds.x() - 3, bounds.y() - 3 + slideDy, bounds.right() + 3, bounds.bottom() + 3 + slideDy,
                RuneTheme.scaleAlpha(0x7705040B, af));
        g.pose().pushPose();
        g.pose().translate(0.0F, slideDy, 0.0F);
        try {
            RuneTheme.drawPanel(g, bounds.x(), bounds.y(), bounds.w(), bounds.h(),
                    RuneTheme.PANEL_BG, RuneTheme.BORDER_LIGHT, af);
            GuiDraw.rect(g, bounds.x() + 1, bounds.y() + 1, bounds.right() - 1, bounds.y() + 17,
                    RuneTheme.scaleAlpha(RuneTheme.surface(RuneTheme.HEADER_BG), af));
            Font font = host.uiFont();
            GuiDraw.drawTrimmed(g, font, TITLE, bounds.x() + 8, bounds.y() + 5, bounds.w() - 16,
                    RuneTheme.scaleAlpha(RuneTheme.TEXT_PRIMARY, af));
            GuiDraw.rect(g, listX, listTop - 2, listX + listW, listTop - 1,
                    RuneTheme.scaleAlpha(RuneTheme.rim(RuneTheme.DIVIDER), af));

            int secondary = RuneTheme.scaleAlpha(RuneTheme.TEXT_SECONDARY, af);
            int accentCol = RuneTheme.scaleAlpha(RuneTheme.ACCENT_PURPLE, af);
            hoveredRow = null;

            if (activeTab == Tab.HUD && !previewRect.isEmpty()) {
                renderPreview(g, font, mouseX, mouseY - slideDy);
            } else if (activeTab == Tab.INTERFACE) {
                GuiDraw.drawTrimmed(g, font, LIVE_HINT, listX, listTop - 10, listW,
                        RuneTheme.scaleAlpha(RuneTheme.TEXT_MUTED, af));
            }

            List<Row> act = activeRows();
            int listBottom = listTop + visibleRows * ROW_STEP;
            GuiDraw.withScissor(g, listX - 1, listTop, listX + listW + 1, listBottom, () -> {
                for (int slot = 0; slot < visibleRows && scrollRow + slot < act.size(); slot++) {
                    Row row = act.get(scrollRow + slot);
                    int ry = listTop + slot * ROW_STEP;
                    if ((slot & 1) == 1 && !(row instanceof PresetRow)) {
                        GuiDraw.rect(g, listX - 2, ry - 1, listX + listW + 2, ry + ROW_H + 1,
                                RuneTheme.withAlphaF(0xFFFFFFFF, 0.035F * af));
                    }
                    row.renderLabel(g, font, listX, ry, listW, secondary, accentCol);
                    if (row.tip() != null && mouseY >= ry && mouseY < ry + ROW_H
                            && mouseX >= listX && mouseX < listX + listW) {
                        hoveredRow = row;
                    }
                }
            });

            // Scrollbar when rows overflow
            if (act.size() > visibleRows) {
                int trackX = bounds.right() - 4;
                int trackH = listBottom - listTop;
                GuiDraw.rect(g, trackX, listTop, trackX + 1, listBottom,
                        RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, 0.5F * af));
                int thumbH = Math.max(8, Math.round(trackH * (visibleRows / (float) act.size())));
                int maxScroll = act.size() - visibleRows;
                int thumbY = listTop + Math.round((trackH - thumbH) * (scrollRow / (float) maxScroll));
                GuiDraw.rect(g, trackX - 1, thumbY, trackX + 2, thumbY + thumbH,
                        RuneTheme.scaleAlpha(RuneTheme.BORDER_LIGHT, af));
            }

            // Footer: HUD offset readout or config filename hint
            GuiDraw.rect(g, listX, bounds.bottom() - 18, listX + listW, bounds.bottom() - 17,
                    RuneTheme.scaleAlpha(RuneTheme.rim(RuneTheme.DIVIDER), af));
            String footerText = "skylla-client.toml";
            if (activeTab == Tab.HUD) {
                int ox = SkyllaClientConfig.hudOffsetX();
                int oy = SkyllaClientConfig.hudOffsetY();
                if (ox != lastFooterX || oy != lastFooterY) {
                    lastFooterX = ox;
                    lastFooterY = oy;
                    cachedOffsetText = String.format(Locale.ROOT, "X %+d  Y %+d", ox, oy);
                }
                footerText = cachedOffsetText;
            }
            GuiDraw.drawTrimmed(g, font, footerText, listX, bounds.bottom() - 12,
                    resetAllButton.getX() - listX - 5, RuneTheme.scaleAlpha(RuneTheme.TEXT_MUTED, af), false);
        } finally {
            g.pose().popPose();
        }
    }

    private void renderPreview(final GuiGraphics g, final Font font, final int mouseX, final int mouseY) {
        int px = previewRect.x();
        int py = previewRect.y();
        int pw = previewRect.w();
        int ph = previewRect.h();
        previewRectX = px;
        previewRectY = py;
        previewRectStaticW = pw;
        previewRectStaticH = ph + 30;
        GuiDraw.withScissor(g, px, py, px + pw, py + ph, () -> {
            // Split bright-sky (left) / dark-cave (right) mock world so transparency & shadows are judged on both.
            int midX = px + pw / 2;
            GuiDraw.verticalGradient(g, px, py, midX, py + ph, 0xFF7D95B5, 0xFF5B6E88);
            GuiDraw.verticalGradient(g, midX, py, px + pw, py + ph, 0xFF1B2029, 0xFF0E1118);
            GuiDraw.rect(g, midX, py, midX + 1, py + ph, 0x33405060);
            // Mock hotbar strip at bottom-center.
            int hbW = Math.min(76, pw - 16);
            int hbX = px + (pw - hbW) / 2;
            int hbY = py + ph - 8;
            GuiDraw.rect(g, hbX, hbY, hbX + hbW, hbY + 7, 0xB3141218);
            GuiDraw.outline(g, hbX, hbY, hbW, 7, 0xAA55505F);

            if (!SkyllaClientConfig.hudEnabled()) {
                String off = ClientLang.tr("gui.skylla.settings.preview_disabled");
                g.drawString(font, off, px + (pw - font.width(off)) / 2, py + (ph - 8) / 2, 0xFFFFFFFF, true);
                return;
            }

            boolean compact = SkyllaClientConfig.hudCompact();
            boolean showTimers = SkyllaClientConfig.hudShowTimers();
            int baseH = compact ? HudLayoutMath.COMPACT_CHIP_SIZE : HudLayoutMath.BASE_CHIP_H;
            boolean horiz = !compact && SkyllaClientConfig.hudOrientation().isHorizontal();
            int totalStatuses = Integer.bitCount(SkyllaClientConfig.hudKindMask());
            if (totalStatuses == 0) {
                String none = ClientLang.tr("gui.skylla.settings.preview_empty");
                g.drawString(font, none, px + (pw - font.width(none)) / 2, py + (ph - 8) / 2, 0xFFFFFFFF, true);
                return;
            }
            int vis = HudLayoutMath.visibleStatusSlots(totalStatuses, SkyllaClientConfig.hudMaxChips());
            int hidden = HudLayoutMath.hiddenStatusCount(totalStatuses, SkyllaClientConfig.hudMaxChips());
            int count = vis + (hidden > 0 ? 1 : 0);
            int shown = Math.min(2, Math.max(1, vis));
            float fitScale = Math.min((float) SkyllaClientConfig.hudScale(),
                    horiz ? Math.min((ph - 12.0F) / baseH, (pw - 14.0F) / (float) plWidth(count, compact, !showTimers))
                          : (ph - 12.0F) / (baseH * (float) shown + HudLayoutMath.CHIP_GAP * (shown - 1)));
            fitScale = Math.max(0.45F, Math.min(1.50F, fitScale));
            double effScale = (float) SkyllaClientConfig.hudScale() == fitScale
                    ? fitScale : Math.round(fitScale * 20.0F) / 20.0F;

            HudLayoutMath.Placement pl = HudLayoutMath.compute(
                    pw, ph + 30,
                    SkyllaClientConfig.hudAnchor(),
                    Math.round(SkyllaClientConfig.hudOffsetX() * 0.20F),
                    Math.round(SkyllaClientConfig.hudOffsetY() * 0.20F),
                    effScale, count, compact, !showTimers, SkyllaClientConfig.hudOrientation());
            // Shift bottom-anchored preview chips just above the mock hotbar.
            int shiftY = SkyllaClientConfig.hudAnchor().isBottom()
                    ? (hbY - 3) - (pl.y() + pl.totalHeight(count)) : 0;
            SkyllaHudOverlay.ChipStyle style = SkyllaHudOverlay.ChipStyle.fromConfig();

            int idCount = 0;
            boolean sampleStacks = style.rarityRims() || style.procFlashes() || style.skin() != HudLayoutMath.Skin.ABYSSAL;
            if (SkyllaClientConfig.hudShowSurges()) PREVIEW_IDS[idCount++] = sampleStacks ? ID_TEMPO_PREVIEW : ID_BLOODRUSH;
            if (SkyllaClientConfig.hudShowCooldowns()) {
                PREVIEW_IDS[idCount++] = style.rarityRims() || style.skin() == HudLayoutMath.Skin.RELIC
                        ? ID_AEGIS_ASCENDED : ID_AEGIS;
            }
            if (SkyllaClientConfig.hudShowStances()) PREVIEW_IDS[idCount++] = ID_BERSERKER;
            // Shift bottom-anchored rows up further when the wallet micro-pill is visible so nothing overlaps.
            boolean previewWallet = SkyllaClientConfig.hudWalletMode() != HudLayoutMath.WalletMode.OFF;
            if (previewWallet && SkyllaClientConfig.hudAnchor().isBottom()) {
                shiftY -= Math.max(8, Math.round((HudLayoutMath.WALLET_H + 3) * pl.scale()));
            }
            for (int i = 0; i < count; i++) {
                if (hidden > 0 && i == count - 1) {
                    SkyllaHudOverlay.drawChip(g, font, null, "+" + hidden,
                            px + pl.chipX(i), py + pl.chipY(i) + shiftY, pl.scale(), compact, !showTimers,
                            RuneTheme.TEXT_SECONDARY, 1.0D, 1.0F, 0.0F,
                            null, 0.0F, 0, null, 0, style);
                    continue;
                }
                ResourceLocation rid = PREVIEW_IDS[i];
                RuneDefinition def = RuneRegistry.get(rid).orElse(null);
                if (def == null) continue;
                ResourceLocation icon = RuneUiStateCache.checkedIcon(def.icon());
                String label;
                int col;
                double frac;
                String badge = null;
                int badgeCol = 0;
                if (rid == ID_TEMPO_PREVIEW) {
                    label = "3.2s";
                    col = RuneTheme.opaque(def.accentColor());
                    frac = 0.53D;
                    badge = com.hardysaint.skylla.rune.ability.RuneGaugeMath.formatStacks(3, 5, compact);
                    badgeCol = RuneTheme.ACCENT_RELIC;
                } else if (rid == ID_BLOODRUSH) {
                    label = "6.4s";
                    col = RuneTheme.opaque(def.accentColor());
                    frac = 0.64D;
                } else if (rid == ID_AEGIS || rid == ID_AEGIS_ASCENDED) {
                    boolean ready = SkyllaClientConfig.hudShowReadyCooldowns();
                    label = ready ? SkyllaHudOverlay.readyLabel(compact) : "24.8s";
                    col = ready ? RuneTheme.STATUS_ACTIVE : RuneTheme.COIN_GOLD;
                    frac = ready ? 1.0D : 0.55D;
                } else {
                    label = SkyllaHudOverlay.rageLabel(compact);
                    col = 0xFFFF6B4A;
                    frac = 1.0D;
                }
                int rarityCol = style.rarityRims() ? RuneTheme.opaque(def.rarity().accentColor()) : 0;
                boolean sampleProc = style.procFlashes() && i == 0 && !SkyllaClientConfig.reducedMotion();
                float procPulse = sampleProc
                        ? 0.5F + 0.5F * (float) Math.sin(net.minecraft.Util.getMillis() * 0.004D) : 0.0F;
                SkyllaHudOverlay.drawChip(g, font, icon, label,
                        px + pl.chipX(i), py + pl.chipY(i) + shiftY, pl.scale(), compact, !showTimers,
                        col, frac, 1.0F, 0.0F, col, procPulse, rarityCol, badge, badgeCol, style);
            }
            if (previewWallet) {
                drawPreviewWallet(g, font, pl, count, shiftY, style);
            }
            if (previewRect.contains(mouseX, mouseY) && !draggingPreview) {
                GuiDraw.outline(g, px, py, pw, ph, RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, 170));
            }
        });
        GuiDraw.outline(g, px, py, pw, ph, RuneTheme.rim(RuneTheme.BORDER_MID));
    }

    private void drawPreviewWallet(
            final GuiGraphics g, final Font font, final HudLayoutMath.Placement pl,
            final int chipCount, final int shiftY, final SkyllaHudOverlay.ChipStyle style) {
        int[] wr = HudLayoutMath.walletRect(pl, Math.max(1, chipCount), SkyllaClientConfig.hudAnchor(),
                previewRectStaticW, previewRectStaticH, 74);
        if (wr == null) return;
        int x = previewRectX + wr[0];
        int y = previewRectY + wr[1] + shiftY;
        int w = wr[2];
        int h = wr[3];
        float chrome = style.chromeAlpha();
        if (chrome > 0.02F) {
            int edge = style.rarityRims()
                    ? RuneTheme.scaleAlpha(RuneTheme.mixRgb(RuneTheme.COIN_GOLD, RuneTheme.RESONANCE_AQUA, 0.45F), Math.max(0.35F, chrome))
                    : RuneTheme.scaleAlpha(RuneTheme.BORDER_MID, chrome);
            GuiDraw.rect(g, x, y, x + w, y + h, edge);
            GuiDraw.rect(g, x + 1, y + 1, x + w - 1, y + h - 1,
                    RuneTheme.scaleAlpha(style.skin() == HudLayoutMath.Skin.PRISM ? 0xD8182030 : 0xEA15111E, chrome));
        }
        int ty = y + Math.max(2, (h - 8) / 2);
        int tx = x + 4;
        g.drawString(font, "◆", tx, ty, RuneTheme.COIN_GOLD, false);
        tx += 9;
        g.drawString(font, CoinFormat.compact(12_480L), tx, ty, RuneTheme.TEXT_PRIMARY, style.textShadow());
        tx += font.width(CoinFormat.compact(12_480L)) + 3;
        if (tx + 10 < x + w - 4) {
            g.drawString(font, "+150", tx, ty, RuneTheme.STATUS_ACTIVE, style.textShadow());
            tx += font.width("+150") + 5;
        }
        if (tx + 16 < x + w - 4) {
            g.drawString(font, "✦", tx, ty, RuneTheme.RESONANCE_AQUA, false);
            tx += 9;
            g.drawString(font, CoinFormat.compact(240L), tx, ty, RuneTheme.RESONANCE_AQUA, style.textShadow());
        }
    }

    private int previewRectX;
    private int previewRectY;
    private int previewRectStaticW;
    private int previewRectStaticH;

    public void renderTooltips(final GuiGraphics g, final int mouseX, final int mouseY) {
        Font font = host.uiFont();
        for (RuneMenuButton b : allButtons) {
            if (b.visible) {
                b.renderTooltipIfHovered(g, font, mouseX, mouseY);
                if (GuiDraw.inside(mouseX, mouseY, b.getX(), b.getY(), b.getWidth(), b.getHeight())) {
                    return;
                }
            }
        }
        if (activeTab == Tab.HUD && !previewRect.isEmpty()
                && previewRect.contains(mouseX, mouseY - lastSlideDy)) {
            g.renderComponentTooltip(font, PREVIEW_TIP, mouseX, mouseY);
        } else if (hoveredRow != null && hoveredRow.tip() != null) {
            g.renderComponentTooltip(font, hoveredRow.tip(), mouseX, mouseY);
        }
    }

    private static int plWidth(final int count, final boolean compact, final boolean minimal) {
        int w = compact ? HudLayoutMath.COMPACT_CHIP_SIZE : minimal ? HudLayoutMath.MINIMAL_CHIP_W : HudLayoutMath.BASE_CHIP_W;
        return w * Math.max(1, count) + HudLayoutMath.CHIP_GAP * Math.max(0, count - 1);
    }

    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return visible && bounds.contains(mouseX, mouseY - lastSlideDy);
    }

    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (!visible || button != 0 || activeTab != Tab.HUD || previewRect.isEmpty()) {
            return false;
        }
        if (previewRect.contains(mouseX, mouseY - lastSlideDy)) {
            long now = net.minecraft.Util.getMillis();
            if (now - lastPreviewClickMs < 280L) {
                SkyllaClientConfig.resetHudPosition();
                lastPreviewClickMs = 0L;
                return true;
            }
            lastPreviewClickMs = now;
            draggingPreview = true;
            lastDragX = mouseX;
            lastDragY = mouseY;
            return true;
        }
        return false;
    }

    public boolean mouseDragged(
            final double mouseX, final double mouseY, final int button, final double dragX, final double dragY) {
        if (!visible || !draggingPreview || button != 0) {
            return false;
        }
        double step = Screen.hasShiftDown() ? 2.0D : 5.0D;
        int nx = (int) Math.round((mouseX - lastDragX) * step);
        int ny = (int) Math.round((mouseY - lastDragY) * step);
        if (nx != 0 || ny != 0) {
            SkyllaClientConfig.nudgeHudOffset(nx, ny);
            lastDragX = mouseX;
            lastDragY = mouseY;
        }
        return true;
    }

    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (draggingPreview && button == 0) {
            draggingPreview = false;
            SkyllaClientConfig.flushPendingSave();
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (!visible) {
            return true;
        }
        double localY = mouseY - lastSlideDy;
        List<Row> act = activeRows();
        int listBottom = listTop + visibleRows * ROW_STEP;
        if (mouseX >= listX && mouseX < listX + listW && localY >= listTop && localY < listBottom) {
            int slot = ((int) localY - listTop) / ROW_STEP;
            int idx = scrollRow + slot;
            if (idx >= 0 && idx < act.size()) {
                Row row = act.get(idx);
                boolean overStepperButton = row instanceof StepperRow sr
                        && (GuiDraw.inside(mouseX, mouseY, sr.minus.getX(), sr.minus.getY(), 16, ROW_H)
                        || GuiDraw.inside(mouseX, mouseY, sr.plus.getX(), sr.plus.getY(), 16, ROW_H));
                if (!overStepperButton && row.onScroll(delta)) {
                    host.playUiClick(0.9F);
                    return true;
                }
            }
        }
        if (act.size() > visibleRows && delta != 0.0D) {
            scrollRow += delta < 0.0D ? 1 : -1;
            clampScroll();
            syncControlPositions(lastSlideDy);
        }
        return true;
    }
}
