package com.hardysaint.skylla.client.gui;

import com.hardysaint.skylla.client.ClientEconomySnapshot;
import com.hardysaint.skylla.client.ClientRuneSnapshot;
import com.hardysaint.skylla.config.SkyllaClientConfig;
import com.hardysaint.skylla.economy.CoinFormat;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneListFilter;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.tree.MinimapMath;
import com.hardysaint.skylla.rune.tree.SkillTreeEdge;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import com.hardysaint.skylla.rune.tree.SkillTreeNode;
import com.hardysaint.skylla.rune.tree.StarfieldMath;
import com.hardysaint.skylla.rune.tree.TreeCamera;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * v0.2.0 flagship view: an infinite pan/zoom astral constellation skill tree with an accessible
 * list-mode fallback.
 *
 * <p>Performance discipline:</p>
 * <ul>
 *   <li>Graph layout, edge visuals, search spotlight, and ancestor chains are recomputed only when their
 *       inputs change (economy sync, profile revision, selection, query) — never per frame.</li>
 *   <li>Edges, star knots, and nodes outside the visible world rectangle are culled in O(1).</li>
 *   <li>Bezier segment count adapts to on-screen length; grid LOD prevents sub-pixel moiré at low zoom.</li>
 *   <li>Labels always render at native GUI scale so text stays crisp at every zoom level.</li>
 * </ul>
 */
public final class SkillTreeView implements MenuView {
    private static final int MINIMAP_W = 118;
    private static final int MINIMAP_H = 84;
    private static final int ROW_H = 24;
    private static final double CLICK_DRAG_THRESHOLD_SQ = 16.0D;
    private static final long DOUBLE_CLICK_MS = 320L;

    private static boolean sessionCameraValid;
    private static double sessionCamX;
    private static double sessionCamY;
    private static double sessionCamZoom = 1.0D;

    private record EdgeVisual(int lineColor, int flowColor, boolean flowing, boolean onPath, boolean dimmed) {
    }

    private record CategoryChip(@Nullable ResourceLocation categoryId, RuneMenuButton button) {
    }

    private final RuneMenuScreen host;
    private final TreeCamera camera = new TreeCamera();
    private Rect area = new Rect(0, 0, 0, 0);
    private Rect viewport = new Rect(0, 0, 0, 0);
    private Rect minimap = new Rect(0, 0, 0, 0);
    private boolean listMode;
    private int toolbarH = 22;

    private SkillTreeGraph graph = SkillTreeGraph.buildDefault();
    private String graphKey = "";
    private boolean cameraInitialized;
    private List<EdgeVisual> edgeVisuals = List.of();
    private final Set<ResourceLocation> knownCategoryIcons = new LinkedHashSet<>();

    @Nullable
    private RuneInspectorPanel inspector;
    private boolean inspectorOpen;
    private boolean inspectorOverlay;
    @Nullable
    private ResourceLocation selectedNodeId;
    @Nullable
    private ResourceLocation hoveredNodeId;
    private Set<ResourceLocation> pathHighlight = Set.of();

    private Set<ResourceLocation> matchSet = Set.of();
    private Set<ResourceLocation> matchPath = Set.of();
    private List<ResourceLocation> orderedMatches = List.of();
    private boolean filterActive;
    private String filterKey = "";
    private int matchCycleIndex;

    @Nullable
    private EditBox searchBox;
    private RuneMenuButton treeModeButton;
    private RuneMenuButton listModeButton;
    @Nullable
    private RuneMenuButton sortButton;
    @Nullable
    private RuneMenuButton nextMatchButton;
    private final List<CategoryChip> categoryChips = new ArrayList<>();

    @Nullable
    private RuneMenuButton zoomInButton;
    @Nullable
    private RuneMenuButton zoomOutButton;
    @Nullable
    private RuneMenuButton zoomResetButton;
    @Nullable
    private RuneMenuButton fitButton;
    @Nullable
    private RuneMenuButton centerActiveButton;

    private boolean pressArmed;
    private int pressButton;
    private double pressX;
    private double pressY;
    private boolean panDragging;
    private boolean minimapDragging;
    private long lastDragMs;
    private long lastClickMs;
    @Nullable
    private ResourceLocation lastClickNode;
    private long lastTickMs;

    // List-mode scroll state
    private List<RuneDefinition> visibleList = List.of();
    private double listScroll;
    private boolean listScrollbarDragging;
    private Rect listRect = new Rect(0, 0, 0, 0);

    public SkillTreeView(final RuneMenuScreen host) {
        this.host = host;
    }

    public static void clearSessionCamera() {
        sessionCameraValid = false;
    }

    @Override
    public void init(final RuneMenuScreen hostScreen, final Rect contentArea) {
        this.area = contentArea;
        this.pressArmed = false;
        this.panDragging = false;
        this.minimapDragging = false;
        this.listScrollbarDragging = false;
        lastTickMs = Util.getMillis();

        ensureGraph();
        rebuildToolbar();

        if (!cameraInitialized) {
            cameraInitialized = true;
            if (SkyllaClientConfig.rememberCamera() && sessionCameraValid) {
                camera.snapTo(sessionCamX, sessionCamY, sessionCamZoom);
            } else {
                fitAll(true);
            }
        }
        layoutContent();
    }

    private void rebuildToolbar() {
        categoryChips.clear();
        boolean twoRows = area.w() < (listMode ? 720 : 650);
        toolbarH = twoRows ? 41 : 22;
        int y0 = area.y();

        int modeW = 62;
        int modeX = area.right() - modeW;
        treeModeButton = host.addViewWidget(new RuneMenuButton(
                modeX, y0, 30, 17, Component.translatable("gui.skylla.tree.mode_tree"),
                RuneTheme.ACCENT_PURPLE, () -> setListMode(false))
                .tooltip(Component.translatable("gui.skylla.tree.mode_tree.tip")));
        listModeButton = host.addViewWidget(new RuneMenuButton(
                modeX + 32, y0, 30, 17, Component.translatable("gui.skylla.tree.mode_list"),
                RuneTheme.ACCENT_PURPLE, () -> setListMode(true))
                .tooltip(Component.translatable("gui.skylla.tree.mode_list.tip")));
        treeModeButton.setSelected(!listMode);
        listModeButton.setSelected(listMode);

        int sortW = listMode ? 64 : 0;
        int nextW = 22;
        int searchRight = modeX - 6 - sortW - nextW;
        int searchX = area.x();
        int searchW = Math.max(72, Math.min(176, searchRight - searchX));
        if (searchRight - searchX < 72) {
            searchW = Math.max(48, searchRight - searchX);
        }

        EditBox box = new EditBox(host.uiFont(), searchX + 5, y0 + 4, Math.max(32, searchW - 22), 11,
                Component.translatable("gui.skylla.search.placeholder"));
        box.setBordered(false);
        box.setHint(Component.translatable("gui.skylla.search.placeholder"));
        box.setMaxLength(64);
        box.setTextColor(RuneTheme.TEXT_PRIMARY);
        box.setTextColorUneditable(RuneTheme.TEXT_MUTED);
        box.setValue(host.searchQuery());
        box.setResponder(value -> {
            host.setSearchQuery(value);
            matchCycleIndex = 0;
            invalidateFilter();
        });
        searchBox = host.addViewWidget(box);

        nextMatchButton = host.addViewWidget(new RuneMenuButton(
                searchX + searchW + 2, y0 + 1, 18, 16, Component.literal("↵"),
                RuneTheme.ACCENT_PURPLE, this::cycleToNextMatch)
                .tooltip(Component.translatable("gui.skylla.tree.next_match")));
        nextMatchButton.visible = !host.searchQuery().isBlank();

        if (listMode) {
            sortButton = host.addViewWidget(new RuneMenuButton(
                    searchX + searchW + 22, y0, 60, 17, sortLabel(),
                    RuneTheme.ACCENT_PURPLE, () -> {
                        host.cycleSortMode();
                        if (sortButton != null) {
                            sortButton.setMessage(sortLabel());
                        }
                        invalidateFilter();
                    }));
        } else {
            sortButton = null;
        }

        int chipY = twoRows ? y0 + 21 : y0;
        int chipX = twoRows ? area.x() : searchX + searchW + nextW + (listMode ? 66 : 2);
        int chipRight = twoRows ? area.right() : modeX - 4;
        List<RuneCategory> cats = RuneCategories.all().stream()
                .filter(c -> !RuneRegistry.byCategory(c.id()).isEmpty())
                .toList();
        int count = cats.size() + 1;
        int avail = Math.max(40, chipRight - chipX);
        int gap = 3;
        int perRow = Math.max(1, Math.min(count, (avail + gap) / (24 + gap)));
        int chipRows = (count + perRow - 1) / perRow;
        toolbarH += (chipRows - 1) * 20;
        for (int i = 0; i < count; i++) {
            int row = i / perRow;
            int col = i % perRow;
            int rowCount = Math.min(perRow, count - row * perRow);
            int chipW = Math.max(24, Math.min(74, (avail - gap * (rowCount - 1)) / Math.max(1, rowCount)));
            ResourceLocation catId = i == 0 ? null : cats.get(i - 1).id();
            int accent = i == 0 ? RuneTheme.ACCENT_PURPLE : cats.get(i - 1).accentColor();
            Component fullName = i == 0 ? Component.translatable("gui.skylla.filter.all_short")
                    : Component.translatable(cats.get(i - 1).translationKey());
            Component label = chipW < 40 && i > 0 ? Component.literal("") : fullName;
            final ResourceLocation captured = catId;
            RuneMenuButton btn = host.addViewWidget(new RuneMenuButton(
                    chipX + col * (chipW + gap), chipY + row * 20, chipW, 17, label, accent,
                    () -> selectCategoryFilter(captured)));
            if (i > 0) {
                btn.icon(RuneTheme.categoryIcon(catId));
            }
            btn.tooltip(fullName);
            btn.setSelected(java.util.Objects.equals(host.selectedCategory(), catId));
            categoryChips.add(new CategoryChip(catId, btn));
        }
    }

    private Component sortLabel() {
        return Component.translatable("gui.skylla.sort.label",
                Component.translatable(host.sortMode().translationKey()));
    }

    private void setListMode(final boolean value) {
        if (listMode == value) {
            return;
        }
        listMode = value;
        host.requestRebuildActiveView();
    }

    private void selectCategoryFilter(@Nullable final ResourceLocation catId) {
        host.selectCategory(catId);
        for (CategoryChip chip : categoryChips) {
            chip.button().setSelected(java.util.Objects.equals(chip.categoryId(), catId));
        }
        matchCycleIndex = 0;
        invalidateFilter();
        if (!listMode) {
            if (catId == null) {
                fitAll(false);
            } else {
                focusCategory(catId);
            }
        }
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
            if (searchBox != null) {
                searchBox.setValue("");
            }
            invalidateFilter();
            return true;
        }
        return false;
    }

    public boolean isInspectorOpen() {
        return inspectorOpen;
    }

    public void closeInspector() {
        inspectorOpen = false;
        if (inspector != null) {
            inspector.setVisible(false);
        }
        layoutContent();
    }

    /** Smoothly centers the constellation camera on a node without changing selection. */
    public void focusTreeNode(final ResourceLocation nodeId) {
        graph.node(nodeId).ifPresent(n -> {
            if (!viewport.isEmpty()) {
                camera.focusNode(n.x(), n.y(), Math.max(0.90D, camera.targetZoom()));
            }
        });
    }

    public void selectAndFocus(final ResourceLocation nodeId, final boolean openInspectorPanel) {
        selectedNodeId = nodeId;
        updatePathHighlight();
        inspectorOpen = openInspectorPanel;
        if (inspector != null && !openInspectorPanel) {
            inspector.setVisible(false);
        }
        layoutContent();
        graph.node(nodeId).ifPresent(n -> {
            ensureNodeOnScreen(n);
            if (openInspectorPanel && n.kind() == SkillTreeNode.Kind.RUNE && n.runeId() != null) {
                host.selectRune(n.runeId());
            }
        });
    }

    private void ensureGraph() {
        ClientEconomySnapshot economy = host.economy();
        StringBuilder key = new StringBuilder();
        key.append(economy.synced()).append('|').append(RuneRegistry.size()).append('|');
        for (RuneDefinition def : RuneRegistry.all()) {
            SkillTreeGraph.TreeOverride ov = economy.treeOverride(def.id());
            key.append(def.id()).append(':').append(ov.x()).append(',').append(ov.y())
                    .append(',').append(ov.parents()).append(';');
        }
        String newKey = key.toString();
        if (!newKey.equals(graphKey)) {
            graphKey = newKey;
            graph = SkillTreeGraph.build(RuneCategories.all(), RuneRegistry.all(), economy::treeOverride);
            knownCategoryIcons.clear();
            var rm = Minecraft.getInstance().getResourceManager();
            for (RuneCategory cat : RuneCategories.all()) {
                ResourceLocation icon = RuneTheme.categoryIcon(cat.id());
                if (rm.getResource(icon).isPresent()) {
                    knownCategoryIcons.add(cat.id());
                }
            }
            edgeVisuals = List.of();
            filterKey = "";
        }
    }

    private void layoutContent() {
        int contentY = area.y() + toolbarH + 2;
        int contentH = Math.max(20, area.bottom() - contentY);
        if (listMode) {
            viewport = new Rect(area.x(), contentY, area.w(), contentH);
            inspectorOverlay = false;
            if (inspectorOpen) {
                ensureInspector();
                int listW = area.w() >= 430 ? Math.max(150, Math.min(250, area.w() - 236)) : area.w();
                if (area.w() >= 430) {
                    listRect = new Rect(area.x(), contentY, listW, contentH);
                    Rect inspRect = new Rect(listRect.right() + 4, contentY,
                            area.right() - listRect.right() - 4, contentH);
                    inspector.layout(inspRect, false, false, selectedNodeId);
                } else {
                    listRect = new Rect(area.x(), contentY, area.w(), contentH);
                    inspectorOverlay = true;
                    int iw = Math.max(120, Math.min(230, area.w() - 16));
                    inspector.layout(new Rect(area.right() - iw, contentY, iw, contentH), true, false, selectedNodeId);
                }
            } else {
                listRect = new Rect(area.x(), contentY, area.w(), contentH);
                if (inspector != null) {
                    inspector.setVisible(false);
                }
            }
            return;
        }

        if (inspectorOpen) {
            ensureInspector();
            if (area.w() >= 480) {
                inspectorOverlay = false;
                int inspW = Math.max(204, Math.min(248, (int) (area.w() * 0.32)));
                viewport = new Rect(area.x(), contentY, area.w() - inspW - 4, contentH);
                Rect inspRect = new Rect(area.right() - inspW, contentY, inspW, contentH);
                inspector.layout(inspRect, false, false, selectedNodeId);
            } else {
                inspectorOverlay = true;
                viewport = new Rect(area.x(), contentY, area.w(), contentH);
                int iw = Math.max(120, Math.min(232, area.w() - 20));
                int ih = Math.max(80, Math.min(contentH, 300));
                Rect inspRect = new Rect(area.right() - iw - 2, contentY + 1, iw, ih);
                inspector.layout(inspRect, true, false, selectedNodeId);
            }
        } else {
            inspectorOverlay = false;
            viewport = new Rect(area.x(), contentY, area.w(), contentH);
            if (inspector != null) {
                inspector.setVisible(false);
            }
        }

        int mmW = Math.min(MINIMAP_W, Math.max(64, viewport.w() / 3));
        int mmH = Math.min(MINIMAP_H, Math.max(44, viewport.h() / 3));
        minimap = new Rect(viewport.right() - mmW - 8, viewport.bottom() - mmH - 8, mmW, mmH);
        layoutCanvasButtons();
    }

    private void ensureInspector() {
        if (inspector == null) {
            inspector = new RuneInspectorPanel(host);
        } else {
            inspector.reattach(host);
        }
        inspector.setVisible(true);
    }

    private void layoutCanvasButtons() {
        boolean canvasMode = !listMode && !viewport.isEmpty();
        if (!canvasMode) {
            hideCanvasButtons();
            return;
        }
        int y = viewport.bottom() - 22;
        int x = viewport.x() + 6;
        if (zoomOutButton == null) {
            zoomOutButton = host.addViewWidget(new RuneMenuButton(0, 0, 18, 17, Component.literal("-"),
                    RuneTheme.ACCENT_PURPLE, () -> zoomCenter(1.0D / TreeCamera.BUTTON_ZOOM_FACTOR))
                    .tooltip(Component.translatable("gui.skylla.tree.zoom_out")));
            zoomResetButton = host.addViewWidget(new RuneMenuButton(0, 0, 38, 17, Component.literal("100%"),
                    RuneTheme.ACCENT_PURPLE, () -> {
                        double vpCx = viewport.centerX();
                        double vpCy = viewport.centerY();
                        camera.zoomAt(vpCx, vpCy, vpCx, vpCy, 1.0D / camera.targetZoom());
                    }).tooltip(Component.translatable("gui.skylla.tree.zoom_reset")));
            zoomInButton = host.addViewWidget(new RuneMenuButton(0, 0, 18, 17, Component.literal("+"),
                    RuneTheme.ACCENT_PURPLE, () -> zoomCenter(TreeCamera.BUTTON_ZOOM_FACTOR))
                    .tooltip(Component.translatable("gui.skylla.tree.zoom_in")));
            fitButton = host.addViewWidget(new RuneMenuButton(0, 0, 42, 17,
                    Component.translatable("gui.skylla.tree.fit"), RuneTheme.ACCENT_PURPLE, () -> fitAll(false))
                    .tooltip(Component.translatable("gui.skylla.tree.fit.tip")));
            centerActiveButton = host.addViewWidget(new RuneMenuButton(0, 0, 48, 17,
                    Component.translatable("gui.skylla.tree.center_active"), RuneTheme.STATUS_ACTIVE,
                    this::centerOnActive).tooltip(Component.translatable("gui.skylla.tree.center_active.tip")));
        } else {
            host.ensureViewWidget(zoomOutButton);
            host.ensureViewWidget(zoomResetButton);
            host.ensureViewWidget(zoomInButton);
            host.ensureViewWidget(fitButton);
            host.ensureViewWidget(centerActiveButton);
        }
        zoomOutButton.setBounds(x, y, 18, 17);
        zoomResetButton.setBounds(x + 20, y, 38, 17);
        zoomInButton.setBounds(x + 60, y, 18, 17);
        fitButton.setBounds(x + 82, y, 42, 17);
        centerActiveButton.setBounds(x + 127, y, 48, 17);
        boolean compact = viewport.w() < 240 || viewport.h() < 110;
        fitButton.visible = !compact;
        centerActiveButton.visible = !compact && !host.profile().activeRunes().isEmpty();
        zoomOutButton.visible = true;
        zoomInButton.visible = true;
        zoomResetButton.visible = true;
    }

    private void hideCanvasButtons() {
        if (zoomInButton != null) zoomInButton.visible = false;
        if (zoomOutButton != null) zoomOutButton.visible = false;
        if (zoomResetButton != null) zoomResetButton.visible = false;
        if (fitButton != null) fitButton.visible = false;
        if (centerActiveButton != null) centerActiveButton.visible = false;
    }

    private void zoomCenter(final double factor) {
        camera.zoomAt(viewport.centerX(), viewport.centerY(), viewport.centerX(), viewport.centerY(), factor);
    }

    private void fitAll(final boolean snap) {
        if (viewport.w() < 10 || viewport.h() < 10) {
            return;
        }
        // Reserve bottom-right minimap space so fitted nodes never hide beneath the minimap.
        double effectiveH = showMinimap() ? Math.max(40.0D, viewport.h() - minimap.h() * 0.65D) : viewport.h();
        if (snap) {
            camera.snapFit(graph.bounds(), viewport.w(), effectiveH, 36.0D);
        } else {
            camera.fit(graph.bounds(), viewport.w(), effectiveH, 36.0D);
        }
    }

    private void focusCategory(final ResourceLocation categoryId) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        boolean any = false;
        for (SkillTreeNode n : graph.nodes()) {
            if (categoryId.equals(n.categoryId())) {
                minX = Math.min(minX, n.x() - n.radius());
                minY = Math.min(minY, n.y() - n.radius());
                maxX = Math.max(maxX, n.x() + n.radius());
                maxY = Math.max(maxY, n.y() + n.radius());
                any = true;
            }
        }
        if (any && !viewport.isEmpty()) {
            // Include the path back toward the Nexus for context.
            minX = Math.min(minX, 0.0D);
            minY = Math.min(minY, 0.0D);
            maxX = Math.max(maxX, 0.0D);
            maxY = Math.max(maxY, 0.0D);
            camera.fit(new SkillTreeGraph.Bounds(minX, minY, maxX, maxY), viewport.w(), viewport.h(), 44.0D);
        }
    }

    private void centerOnActive() {
        Set<ResourceLocation> active = host.profile().activeRunes();
        ResourceLocation currentSel = host.selectedRuneId();
        ResourceLocation target = currentSel != null && active.contains(currentSel) ? currentSel
                : active.stream().sorted(Comparator.comparing(ResourceLocation::toString)).findFirst().orElse(null);
        if (target == null) {
            camera.centerOn(0.0D, 0.0D);
            return;
        }
        graph.node(target).ifPresent(n -> {
            selectAndFocus(n.id(), true);
            camera.focusNode(n.x(), n.y(), Math.max(0.85D, camera.targetZoom()));
        });
    }

    private void ensureNodeOnScreen(final SkillTreeNode node) {
        if (viewport.isEmpty()) {
            return;
        }
        double sx = camera.worldToScreenX(node.x(), viewport.centerX());
        double sy = camera.worldToScreenY(node.y(), viewport.centerY());
        double pad = Math.min(60.0D, Math.min(viewport.w(), viewport.h()) * 0.25D);
        if (sx < viewport.x() + pad || sx > viewport.right() - pad
                || sy < viewport.y() + pad || sy > viewport.bottom() - pad) {
            camera.centerOn(node.x(), node.y());
        }
    }

    private void updatePathHighlight() {
        ResourceLocation focus = hoveredNodeId != null ? hoveredNodeId : selectedNodeId;
        pathHighlight = focus == null ? Set.of() : graph.ancestorsOf(focus);
    }

    private void invalidateFilter() {
        filterKey = "";
        if (nextMatchButton != null) {
            nextMatchButton.visible = !host.searchQuery().isBlank();
        }
    }

    private void refreshDerivedState() {
        ensureGraph();
        ClientRuneSnapshot profile = host.profile();
        ClientEconomySnapshot economy = host.economy();
        String key = host.searchQuery() + "|" + host.selectedCategory() + "|" + host.sortMode() + "|"
                + profile.revision() + "|" + System.identityHashCode(economy) + "|"
                + (hoveredNodeId != null ? hoveredNodeId : selectedNodeId) + "|" + graphKey + "|" + listMode;
        if (key.equals(filterKey)) {
            return;
        }
        filterKey = key;

        RuneUiStateCache states = host.uiState();
        String query = host.searchQuery();
        ResourceLocation catFilter = host.selectedCategory();
        filterActive = !query.isBlank() || catFilter != null;
        Set<ResourceLocation> matches = new LinkedHashSet<>();
        Set<ResourceLocation> paths = new LinkedHashSet<>();
        List<RuneDefinition> candidates = new ArrayList<>();
        for (RuneDefinition def : RuneRegistry.all()) {
            if (catFilter != null && !def.category().id().equals(catFilter)) {
                continue;
            }
            RuneUiStateCache.RuneVisual vis = states.get(def.id());
            boolean revealed = vis != null && vis.discovered();
            if (RuneListFilter.matchesQuery(def, query, revealed,
                    revealed ? vis.searchName() : "???",
                    Component.translatable(def.category().translationKey()).getString())) {
                candidates.add(def);
                matches.add(def.id());
                paths.addAll(graph.ancestorsOf(def.id()));
            }
        }
        matchSet = Set.copyOf(matches);
        matchPath = Set.copyOf(paths);
        List<ResourceLocation> ordered = candidates.stream().map(RuneDefinition::id).toList();
        orderedMatches = ordered;
        if (nextMatchButton != null) {
            nextMatchButton.visible = !query.isBlank();
        }

        // List mode uses full RuneListFilter sorting pipeline.
        visibleList = RuneListFilter.apply(
                candidates, "", def -> states.get(def.id()) != null && states.get(def.id()).discovered(),
                def -> states.get(def.id()) != null ? states.get(def.id()).searchName() : "???",
                def -> Component.translatable(def.category().translationKey()).getString(),
                host.sortMode(),
                def -> states.get(def.id()) != null ? states.get(def.id()).storePrice() : 0L,
                def -> profile.isOwned(def.id()),
                def -> profile.isEffectivelyActive(def.id(), economy.requireActivation()),
                true);
        listScroll = Mth.clamp(listScroll, 0.0D, maxListScroll());

        // Precompute edge colors/flow for this revision + path highlight.
        Map<ResourceLocation, Boolean> catHasActive = new HashMap<>();
        Map<ResourceLocation, Boolean> catHasOwned = new HashMap<>();
        for (SkillTreeNode n : graph.runeNodes()) {
            RuneUiStateCache.RuneVisual vis = states.get(n.id());
            if (vis != null && n.categoryId() != null) {
                if (vis.active()) catHasActive.put(n.categoryId(), true);
                if (vis.owned()) catHasOwned.put(n.categoryId(), true);
            }
        }
        List<EdgeVisual> ev = new ArrayList<>(graph.edges().size());
        for (SkillTreeEdge edge : graph.edges()) {
            SkillTreeNode child = graph.node(edge.toId()).orElse(null);
            SkillTreeNode parent = graph.node(edge.fromId()).orElse(null);
            boolean onPath = pathHighlight.contains(edge.toId())
                    && (edge.style() == SkillTreeEdge.Style.ASCENSION || pathHighlight.contains(edge.fromId()));
            boolean dimmed = filterActive && !matchPath.contains(edge.toId());
            int base;
            int flow = 0;
            boolean flowing = false;
            if (edge.style() == SkillTreeEdge.Style.ASCENSION) {
                boolean aOwned = parent != null && parent.runeId() != null && profile.isOwned(parent.runeId());
                boolean bOwned = child != null && child.runeId() != null && profile.isOwned(child.runeId());
                int blend = parent != null && child != null
                        ? RuneTheme.mixRgb(parent.accentColor(), child.accentColor(), 0.5F)
                        : RuneTheme.ACCENT_PURPLE;
                base = RuneTheme.withAlpha(blend, aOwned && bOwned ? 165 : 62);
            } else if (edge.style() == SkillTreeEdge.Style.TRUNK) {
                ResourceLocation catId = child != null ? child.categoryId() : null;
                boolean act = catId != null && Boolean.TRUE.equals(catHasActive.get(catId));
                boolean own = catId != null && Boolean.TRUE.equals(catHasOwned.get(catId));
                int rgb = act ? RuneTheme.STATUS_ACTIVE
                        : own ? (child != null ? child.accentColor() : RuneTheme.ACCENT_PURPLE)
                        : RuneTheme.STATUS_LOCKED;
                base = RuneTheme.withAlpha(rgb, act ? 210 : own ? 160 : 95);
                flowing = act;
                flow = RuneTheme.STATUS_ACTIVE;
            } else {
                RuneUiStateCache.RuneVisual vis = child != null && child.runeId() != null
                        ? states.get(child.runeId()) : null;
                boolean act = vis != null && vis.active();
                boolean own = vis != null && vis.owned();
                int rgb = vis != null && vis.disabled() ? RuneTheme.STATUS_LOCKED
                        : act ? RuneTheme.STATUS_ACTIVE
                        : own ? (child != null ? child.accentColor() : RuneTheme.STATUS_OWNED)
                        : vis != null && vis.discovered() ? RuneTheme.STATUS_DISCOVERED : RuneTheme.STATUS_LOCKED;
                base = RuneTheme.withAlpha(rgb, act ? 220 : own ? 175 : vis != null && vis.discovered() ? 115 : 80);
                flowing = act;
                flow = RuneTheme.STATUS_ACTIVE;
            }
            if (onPath && !dimmed) {
                base = RuneTheme.withAlpha(base, 255);
            }
            ev.add(new EdgeVisual(base, flow, flowing, onPath, dimmed));
        }
        edgeVisuals = List.copyOf(ev);
    }

    private void cycleToNextMatch() {
        if (orderedMatches.isEmpty()) {
            host.showToast(Component.translatable("gui.skylla.no_matches"), RuneTheme.TEXT_MUTED);
            return;
        }
        ResourceLocation id = orderedMatches.get(matchCycleIndex % orderedMatches.size());
        matchCycleIndex = (matchCycleIndex + 1) % orderedMatches.size();
        selectAndFocus(id, true);
        graph.node(id).ifPresent(n -> camera.focusNode(n.x(), n.y(), Math.max(0.95D, camera.targetZoom())));
    }

    @Override
    public void tick() {
        long now = Util.getMillis();
        double dt = lastTickMs == 0L ? 1.0D / 60.0D : (now - lastTickMs) / 1000.0D;
        lastTickMs = now;
        if (searchBox != null) {
            searchBox.tick();
        }
        if (!listMode && !viewport.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            if (!isSearchFocused() && !(inspectorOpen && inspectorOverlay)) {
                long win = mc.getWindow().getWindow();
                double kx = 0.0D, ky = 0.0D;
                if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_A)) kx += 1.0D;
                if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_D)) kx -= 1.0D;
                if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_W)) ky += 1.0D;
                if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_S)) ky -= 1.0D;
                if (kx != 0.0D || ky != 0.0D) {
                    camera.panKeyboard(kx * 340.0D, ky * 340.0D, dt);
                }
            }
            camera.step(dt, SkyllaClientConfig.reducedMotion());
            if (SkyllaClientConfig.rememberCamera()) {
                sessionCamX = camera.x();
                sessionCamY = camera.y();
                sessionCamZoom = camera.zoom();
                sessionCameraValid = true;
            }
            if (zoomResetButton != null) {
                zoomResetButton.setMessage(Component.literal(
                        Math.round(camera.zoom() * 100.0D) + "%"));
            }
        }
        refreshDerivedState();
        if (centerActiveButton != null) {
            centerActiveButton.visible = !listMode && viewport.w() >= 240 && viewport.h() >= 110
                    && !host.profile().activeRunes().isEmpty();
        }
    }

    @Override
    public Component headerSubtitle() {
        ClientRuneSnapshot p = host.profile();
        return Component.translatable("gui.skylla.collection_progress",
                p.ownedRunes().size(), RuneRegistry.size(), p.activeRunes().size());
    }

    @Override
    public List<Component> footerHints() {
        if (listMode) {
            return List.of(
                    Component.translatable("gui.skylla.tree.hint_list"),
                    Component.translatable("gui.skylla.hint_search"));
        }
        return List.of(
                Component.translatable("gui.skylla.tree.hint_pan"),
                Component.translatable("gui.skylla.tree.hint_zoom"),
                Component.translatable("gui.skylla.tree.hint_keys"),
                Component.translatable("gui.skylla.hint_search"));
    }

    @Override
    public void render(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        refreshDerivedState();
        renderToolbarBackground(g, mouseX, mouseY);
        if (listMode) {
            renderListMode(g, mouseX, mouseY);
        } else {
            renderCanvas(g, mouseX, mouseY);
        }
        if (inspectorOpen && inspector != null) {
            if (inspectorOverlay) {
                g.fill(viewport.x(), viewport.y(), viewport.right(), viewport.bottom(), 0x5506050B);
            }
            inspector.render(g, mouseX, mouseY);
        }
    }

    private void renderToolbarBackground(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (searchBox != null) {
            int w = nextMatchButton != null ? nextMatchButton.getX() - 2 - area.x() : 120;
            RuneTheme.drawInset(g, area.x(), searchBox.getY() - 3, w, 17,
                    searchBox.isFocused(), RuneTheme.PANEL_INNER);
            if (!host.searchQuery().isEmpty()) {
                int cx = area.x() + w - 12;
                boolean hov = GuiDraw.inside(mouseX, mouseY, cx - 2, searchBox.getY() - 2, 11, 15);
                g.drawString(host.uiFont(), "×", cx, searchBox.getY(),
                        hov ? RuneTheme.TEXT_PRIMARY : RuneTheme.TEXT_MUTED, false);
            }
        }
    }

    // ------------------------------------------------------------------ Canvas rendering

    private void renderCanvas(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (viewport.isEmpty()) {
            return;
        }
        boolean reduced = SkyllaClientConfig.reducedMotion();
        float timeSec = reduced ? 0.0F : (Util.getMillis() % 1_000_000L) / 1000.0F;
        double vpCx = viewport.centerX();
        double vpCy = viewport.centerY();
        double zoom = camera.zoom();
        double worldMinX = camera.screenToWorldX(viewport.x(), vpCx);
        double worldMaxX = camera.screenToWorldX(viewport.right(), vpCx);
        double worldMinY = camera.screenToWorldY(viewport.y(), vpCy);
        double worldMaxY = camera.screenToWorldY(viewport.bottom(), vpCy);

        g.fillGradient(viewport.x(), viewport.y(), viewport.right(), viewport.bottom(), 0xFF0C0A16, 0xFF07060D);
        GuiDraw.withScissor(g, viewport.x(), viewport.y(), viewport.right(), viewport.bottom(), () -> {
            renderStarfield(g, timeSec, reduced);
            renderGrid(g, vpCx, vpCy, zoom);
            renderNebulasAndOrbits(g, vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec);
            g.flush();
            renderEdges(g, vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec, reduced);
            g.flush();
            renderNodes(g, vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec, reduced, mouseX, mouseY);
            g.flush();
            renderCanvasLabels(g, vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY);
        });

        g.renderOutline(viewport.x(), viewport.y(), viewport.w(), viewport.h(), RuneTheme.BORDER_MID);

        // Breadcrumb pill (top-left inside canvas).
        renderBreadcrumb(g);
        if (filterActive) {
            String countText = Component.translatable("gui.skylla.tree.matches",
                    orderedMatches.size(), RuneRegistry.size()).getString();
            int tw = host.uiFont().width(countText) + 10;
            int bx = viewport.right() - tw - 6;
            int by = viewport.y() + 5;
            g.fill(bx, by, bx + tw, by + 13, 0xD01B1628);
            g.renderOutline(bx, by, tw, 13, orderedMatches.isEmpty() ? RuneTheme.DANGER : RuneTheme.BORDER_GLOW);
            g.drawString(host.uiFont(), countText, bx + 5, by + 3,
                    orderedMatches.isEmpty() ? RuneTheme.DANGER : RuneTheme.ACCENT_PURPLE, false);
        }
        if (showMinimap()) {
            renderMinimap(g, mouseX, mouseY);
        }
        if (panDragging) {
            // Subtle border glow while panning.
            g.renderOutline(viewport.x(), viewport.y(), viewport.w(), viewport.h(), RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, 140));
        }
    }

    private void renderStarfield(final GuiGraphics g, final float timeSec, final boolean reduced) {
        double[] parallax = {0.22D, 0.48D};
        int[] cellSizes = {110, 72};
        int[] alphas = {95, 150};
        for (int layer = 0; layer < 2; layer++) {
            int cell = cellSizes[layer];
            double par = parallax[layer];
            double offsetX = -camera.x() * camera.zoom() * par + viewport.centerX();
            double offsetY = -camera.y() * camera.zoom() * par + viewport.centerY();
            int baseCellX = (int) Math.floor((viewport.x() - offsetX) / cell);
            int baseCellY = (int) Math.floor((viewport.y() - offsetY) / cell);
            int cols = viewport.w() / cell + 2;
            int rows = viewport.h() / cell + 2;
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int cx = baseCellX + c;
                    int cy = baseCellY + r;
                    float u1 = StarfieldMath.unit(cx, cy, 101L + layer);
                    float u2 = StarfieldMath.unit(cx, cy, 707L + layer);
                    // Derive screen position from integer lattice cell so stars never jitter:
                    float sx = (float) (offsetX + (cx * (double) cell) + u1 * (cell - 6));
                    float sy = (float) (offsetY + (cy * (double) cell) + u2 * (cell - 6));
                    if (sx < viewport.x() || sx >= viewport.right() || sy < viewport.y() || sy >= viewport.bottom()) {
                        continue;
                    }
                    float bright = StarfieldMath.unit(cx, cy, 313L + layer);
                    float twinkle = reduced ? 1.0F
                            : 0.72F + 0.28F * (float) Math.sin(timeSec * (0.8F + bright * 1.4F) + bright * 12.0F);
                    int alpha = (int) (alphas[layer] * (0.35F + 0.65F * bright) * twinkle);
                    int tint = bright > 0.86F ? 0xFFE6D8FF : bright > 0.72F ? 0xFFBFD8FF : 0xFFCFC8E0;
                    int size = bright > 0.9F && layer == 1 ? 2 : 1;
                    g.fill(Math.round(sx), Math.round(sy), Math.round(sx) + size, Math.round(sy) + size,
                            RuneTheme.withAlpha(tint, alpha));
                }
            }
        }
    }

    private void renderGrid(final GuiGraphics g, final double vpCx, final double vpCy, final double zoom) {
        int minor = StarfieldMath.minorGridStep(zoom);
        int major = StarfieldMath.majorGridStep(zoom);
        double startWX = camera.screenToWorldX(viewport.x(), vpCx);
        double endWX = camera.screenToWorldX(viewport.right(), vpCx);
        double startWY = camera.screenToWorldY(viewport.y(), vpCy);
        double endWY = camera.screenToWorldY(viewport.bottom(), vpCy);

        int i0 = (int) Math.floor(startWX / minor);
        int i1 = (int) Math.ceil(endWX / minor);
        int j0 = (int) Math.floor(startWY / minor);
        int j1 = (int) Math.ceil(endWY / minor);
        for (int i = i0; i <= i1; i++) {
            int sx = (int) Math.round(camera.worldToScreenX(i * (double) minor, vpCx));
            int color = i == 0 ? RuneTheme.GRID_AXIS
                    : (i * minor) % major == 0 ? RuneTheme.GRID_MAJOR : RuneTheme.GRID_MINOR;
            g.fill(sx, viewport.y(), sx + 1, viewport.bottom(), color);
        }
        for (int j = j0; j <= j1; j++) {
            int sy = (int) Math.round(camera.worldToScreenY(j * (double) minor, vpCy));
            int color = j == 0 ? RuneTheme.GRID_AXIS
                    : (j * minor) % major == 0 ? RuneTheme.GRID_MAJOR : RuneTheme.GRID_MINOR;
            g.fill(viewport.x(), sy, viewport.right(), sy + 1, color);
        }
    }

    private void renderNebulasAndOrbits(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY, final float timeSec) {
        for (SkillTreeNode hub : graph.nodes()) {
            if (hub.kind() != SkillTreeNode.Kind.CATEGORY
                    || !hub.intersectsViewport(minX, minY, maxX, maxY, 260.0D)) {
                continue;
            }
            float sx = (float) camera.worldToScreenX(hub.x(), vpCx);
            float sy = (float) camera.worldToScreenY(hub.y(), vpCy);
            boolean dim = filterActive && !matchPath.contains(hub.id());
            GuiDraw.softGlow(g, sx, sy, (float) (520.0D * zoom),
                    RuneTheme.withAlpha(hub.accentColor(), dim ? 8 : 20));
        }
        float nx = (float) camera.worldToScreenX(0.0D, vpCx);
        float ny = (float) camera.worldToScreenY(0.0D, vpCy);
        GuiDraw.softGlow(g, nx, ny, (float) (260.0D * zoom), RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, 26));

        if (zoom >= 0.16D) {
            int ringCount = 2 + com.hardysaint.skylla.rune.RuneLevelSpec.MAX_LEVEL;
            for (int k = 0; k < ringCount; k++) {
                double r = k == 0 ? SkillTreeGraph.HUB_RADIUS
                        : SkillTreeGraph.FIRST_RUNE_RADIUS + (k - 1) * SkillTreeGraph.RUNE_RADIUS_STEP;
                float sr = (float) (r * zoom);
                if (sr < 12.0F || sr > 6000.0F) {
                    continue;
                }
                int segs = Math.max(24, Math.min(128, (int) (Math.PI * 2.0D * sr / 22.0D)));
                int ringColor = k == ringCount - 1 ? 0x282F5A48 : 0x1E4A3D68;
                GuiDraw.arc(g, nx, ny, sr, 0.0D, Math.PI * 2.0D, segs, 1.0F, ringColor);
            }
        }
    }

    private void renderEdges(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY,
            final float timeSec, final boolean reduced) {
        float zf = (float) zoom;
        List<SkillTreeEdge> edges = graph.edges();
        for (int i = 0; i < edges.size() && i < edgeVisuals.size(); i++) {
            SkillTreeEdge edge = edges.get(i);
            if (!edge.intersectsViewport(minX, minY, maxX, maxY, 20.0D)) {
                continue;
            }
            EdgeVisual vis = edgeVisuals.get(i);
            float x0 = (float) camera.worldToScreenX(edge.x0(), vpCx);
            float y0 = (float) camera.worldToScreenY(edge.y0(), vpCy);
            float cx = (float) camera.worldToScreenX(edge.ctrlX(), vpCx);
            float cy = (float) camera.worldToScreenY(edge.ctrlY(), vpCy);
            float x1 = (float) camera.worldToScreenX(edge.x1(), vpCx);
            float y1 = (float) camera.worldToScreenY(edge.y1(), vpCy);

            boolean dashed = edge.style() == SkillTreeEdge.Style.ASCENSION
                    || (!vis.flowing() && (vis.lineColor() & 0xFFFFFF) == (RuneTheme.STATUS_LOCKED & 0xFFFFFF));
            int color = vis.dimmed() ? RuneTheme.withAlpha(vis.lineColor(), 28) : vis.lineColor();
            float thick = Math.max(1.0F, Math.min(3.2F, (vis.flowing() ? 2.2F : vis.onPath() ? 2.0F : 1.35F) * zf));
            if (thick > 1.6F && !dashed) {
                GuiDraw.bezier(g, x0, y0, cx, cy, x1, y1, thick + 2.0F,
                        RuneTheme.withAlpha(RuneTheme.BORDER_DARK, vis.dimmed() ? 60 : 170), false, 0.0F);
            }
            GuiDraw.bezier(g, x0, y0, cx, cy, x1, y1, thick, color, dashed, timeSec * 6.0F);

            if (vis.flowing() && !reduced && !vis.dimmed() && zoom >= 0.35D) {
                for (int p = 0; p < 2; p++) {
                    double t = (timeSec * 0.32D + p * 0.5D + (i % 5) * 0.11D) % 1.0D;
                    float px = (float) camera.worldToScreenX(edge.pointX(t), vpCx);
                    float py = (float) camera.worldToScreenY(edge.pointY(t), vpCy);
                    float size = Math.max(5.0F, Math.min(12.0F, 8.5F * zf));
                    GuiDraw.glow(g, RuneTheme.TEX_SPARKLE, 16, px, py, size, RuneTheme.withAlpha(vis.flowColor(), 225));
                }
            }
        }

        for (SkillTreeGraph.StarKnot knot : graph.starKnots()) {
            if (!knot.intersectsViewport(minX, minY, maxX, maxY)) {
                continue;
            }
            boolean dim = filterActive;
            float sx = (float) camera.worldToScreenX(knot.x(), vpCx);
            float sy = (float) camera.worldToScreenY(knot.y(), vpCy);
            float size = Math.max(3.5F, Math.min(8.0F, (knot.ascension() ? 6.5F : 5.5F) * zf));
            int alpha = dim ? 35 : knot.ascension() ? 130 : 175;
            GuiDraw.glow(g, RuneTheme.TEX_SPARKLE, 16, sx, sy, size, RuneTheme.withAlpha(knot.accentColor(), alpha));
        }
    }

    @Nullable
    private SkillTreeNode nodeUnderMouse(final double mouseX, final double mouseY) {
        if (!viewport.contains(mouseX, mouseY) || (inspectorOpen && inspectorOverlay && inspector != null
                && inspector.capturesMouse(mouseX, mouseY)) || isMouseOverCanvasChrome(mouseX, mouseY)) {
            return null;
        }
        double wx = camera.screenToWorldX(mouseX, viewport.centerX());
        double wy = camera.screenToWorldY(mouseY, viewport.centerY());
        double slackWorld = 3.0D / Math.max(0.1D, camera.zoom());
        return graph.hitTest(wx, wy, slackWorld).orElse(null);
    }

    private boolean showMinimap() {
        return !listMode && viewport.w() >= 260 && viewport.h() >= 140;
    }

    private boolean isMouseOverCanvasChrome(final double mouseX, final double mouseY) {
        if (showMinimap() && minimap.contains(mouseX, mouseY)) {
            return true;
        }
        return mouseY >= viewport.bottom() - 25 && mouseX <= viewport.x() + 184;
    }

    private void renderNodes(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY,
            final float timeSec, final boolean reduced, final int mouseX, final int mouseY) {
        SkillTreeNode under = nodeUnderMouse(mouseX, mouseY);
        ResourceLocation newHover = under != null ? under.id() : null;
        if (!java.util.Objects.equals(newHover, hoveredNodeId)) {
            hoveredNodeId = newHover;
            updatePathHighlight();
            filterKey = "";
        }

        RuneUiStateCache states = host.uiState();
        float zf = (float) zoom;
        for (SkillTreeNode node : graph.nodes()) {
            if (!node.intersectsViewport(minX, minY, maxX, maxY, 36.0D)) {
                continue;
            }
            float sx = (float) camera.worldToScreenX(node.x(), vpCx);
            float sy = (float) camera.worldToScreenY(node.y(), vpCy);
            float sr = (float) (node.radius() * zoom);
            boolean hovered = node.id().equals(hoveredNodeId);
            boolean selected = node.id().equals(selectedNodeId);
            boolean matched = matchSet.contains(node.id());
            boolean onMatchPath = matchPath.contains(node.id());
            boolean dimmed = filterActive && !matched && !(node.kind() != SkillTreeNode.Kind.RUNE && onMatchPath);

            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                renderNexusNode(g, sx, sy, sr, hovered, selected, dimmed, timeSec, reduced);
            } else if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
                renderCategoryNode(g, node, sx, sy, sr, hovered, selected, dimmed);
            } else if (node.runeId() != null) {
                RuneDefinition def = RuneRegistry.get(node.runeId()).orElse(null);
                RuneUiStateCache.RuneVisual vis = states.get(node.runeId());
                if (def != null && vis != null) {
                    renderRuneNode(g, node, def, vis, sx, sy, sr, zf, hovered, selected, matched, dimmed, timeSec, reduced);
                }
            }
        }
    }

    private void renderNexusNode(
            final GuiGraphics g, final float sx, final float sy, final float sr,
            final boolean hovered, final boolean selected, final boolean dimmed,
            final float timeSec, final boolean reduced) {
        float pulse = reduced ? 0.5F : 0.5F + 0.5F * (float) Math.sin(timeSec * 2.0F);
        GuiDraw.softGlow(g, sx, sy, sr * 3.8F, RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, dimmed ? 24 : 55 + (int) (25 * pulse)));
        float d = sr * 2.1F;
        g.pose().pushPose();
        g.pose().translate(sx - d * 0.5F, sy - d * 0.5F, 0.0F);
        float scale = d / 64.0F;
        g.pose().scale(scale, scale, 1.0F);
        g.blit(RuneTheme.TEX_NEXUS_SIGIL, 0, 0, 0.0F, 0.0F, 64, 64, 64, 64);
        g.pose().popPose();
        if (!reduced && sr >= 10.0F) {
            double rot = timeSec * 0.25D;
            for (int k = 0; k < 8; k++) {
                double a0 = rot + k * Math.PI / 4.0D;
                GuiDraw.arc(g, sx, sy, sr + 4.5F, a0, a0 + 0.42D, 3, 1.2F,
                        RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, 150));
            }
        }
        if (hovered || selected) {
            GuiDraw.octagonOutline(g, sx, sy, sr + (selected ? 3.0F : 1.5F), 1.4F,
                    selected ? RuneTheme.TEXT_PRIMARY : RuneTheme.ACCENT_PURPLE);
        }
    }

    private void renderCategoryNode(
            final GuiGraphics g, final SkillTreeNode node, final float sx, final float sy, final float sr,
            final boolean hovered, final boolean selected, final boolean dimmed) {
        int accent = node.accentColor();
        GuiDraw.softGlow(g, sx, sy, sr * 3.2F, RuneTheme.withAlpha(accent, dimmed ? 14 : hovered || selected ? 75 : 42));
        GuiDraw.glow(g, RuneTheme.TEX_OCT_DISC, 64, sx, sy, sr * 2.0F,
                RuneTheme.withAlpha(0x151120, 235));
        ResourceLocation catId = node.categoryId();
        if (catId != null && knownCategoryIcons.contains(catId) && sr >= 6.0F) {
            float iconSize = Math.max(8.0F, sr * 1.35F);
            RuneTheme.drawRuneIconScaled(g, RuneTheme.categoryIcon(catId),
                    sx - iconSize * 0.5F, sy - iconSize * 0.5F, iconSize);
        } else {
            GuiDraw.octagonOutline(g, sx, sy, sr * 0.5F, Math.max(1.0F, sr * 0.14F), RuneTheme.opaque(accent));
        }
        if (dimmed) {
            GuiDraw.octagonFill(g, sx, sy, sr, 0xA8080710);
        }
        g.flush();
        int ringColor = dimmed ? RuneTheme.withAlpha(accent, 90)
                : hovered || selected ? RuneTheme.TEXT_PRIMARY : RuneTheme.opaque(accent);
        GuiDraw.octagonOutline(g, sx, sy, sr, Math.max(1.0F, Math.min(2.5F, sr * 0.10F)), ringColor);
        if (selected) {
            GuiDraw.octagonOutline(g, sx, sy, sr + 3.0F, 1.0F, RuneTheme.withAlpha(accent, 180));
        }
    }

    private void renderRuneNode(
            final GuiGraphics g,
            final SkillTreeNode node,
            final RuneDefinition def,
            final RuneUiStateCache.RuneVisual vis,
            final float sx, final float sy, final float sr, final float zf,
            final boolean hovered, final boolean selected, final boolean matched, final boolean dimmed,
            final float timeSec, final boolean reduced) {
        boolean revealed = vis.discovered();
        int accent = vis.disabled() ? RuneTheme.STATUS_LOCKED
                : vis.active() ? RuneTheme.STATUS_ACTIVE
                : vis.owned() ? RuneTheme.opaque(def.accentColor())
                : revealed ? RuneTheme.opaque(def.rarity().accentColor())
                : RuneTheme.STATUS_LOCKED;

        float pulse = reduced ? 0.5F : 0.5F + 0.5F * (float) Math.sin(timeSec * 2.6F + node.id().hashCode());
        if (!dimmed && (vis.active() || hovered || selected || (filterActive && matched))) {
            int glowAlpha = vis.active() ? 95 + (int) (35 * pulse)
                    : filterActive && matched ? 85 + (int) (45 * pulse)
                    : hovered || selected ? 85 : 40;
            GuiDraw.softGlow(g, sx, sy, sr * 3.4F, RuneTheme.withAlpha(
                    filterActive && matched && !vis.active() ? RuneTheme.ACCENT_PURPLE : accent, glowAlpha));
        } else if (vis.owned() && !dimmed) {
            GuiDraw.softGlow(g, sx, sy, sr * 2.8F, RuneTheme.withAlpha(accent, 36));
        }

        float discD = sr * 2.02F;
        GuiDraw.glow(g, RuneTheme.TEX_OCT_DISC, 64, sx, sy, discD, 0xE614101F);

        float iconSize = Math.max(zf < 0.25F ? 2.5F : 4.0F, (node.radius() * 2.0F - 5.0F) * zf);
        ResourceLocation icon = revealed ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON;
        RuneTheme.drawRuneIconScaled(g, icon, sx - iconSize * 0.5F, sy - iconSize * 0.5F, iconSize);
        g.flush();

        if (dimmed) {
            GuiDraw.octagonFill(g, sx, sy, sr - 1.0F, 0xB0080711);
        } else if (vis.disabled()) {
            GuiDraw.octagonFill(g, sx, sy, sr - 1.0F, 0x800A0810);
        }

        int ringColor = dimmed ? RuneTheme.withAlpha(accent, 85) : accent;
        if (sr >= 7.0F) {
            GuiDraw.glow(g, RuneTheme.TEX_OCT_RING, 64, sx, sy, discD, ringColor);
        } else {
            GuiDraw.octagonOutline(g, sx, sy, sr, 1.0F, ringColor);
        }

        if (vis.active() && !dimmed && sr >= 9.0F) {
            float orbitR = sr + 3.5F;
            if (reduced) {
                GuiDraw.octagonOutline(g, sx, sy, orbitR, 1.0F, RuneTheme.withAlpha(RuneTheme.STATUS_ACTIVE, 150));
            } else {
                double rot = timeSec * 0.55D;
                for (int k = 0; k < 4; k++) {
                    double a0 = rot + k * Math.PI / 2.0D;
                    GuiDraw.arc(g, sx, sy, orbitR, a0, a0 + 0.65D, 4, 1.2F,
                            RuneTheme.withAlpha(RuneTheme.STATUS_ACTIVE, 190));
                }
            }
        }

        if (filterActive && matched && sr >= 8.0F) {
            GuiDraw.octagonOutline(g, sx, sy, sr + 5.5F + pulse * 1.5F, 1.2F,
                    RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, reduced ? 220 : 130 + (int) (110 * pulse)));
        }
        if (hovered || selected) {
            GuiDraw.octagonOutline(g, sx, sy, sr + 2.0F, selected ? 1.8F : 1.2F,
                    selected ? RuneTheme.TEXT_PRIMARY : RuneTheme.withAlpha(RuneTheme.TEXT_PRIMARY, 200));
        }

        // Status pip at lower-right for owned/active (screen-space crisp dot).
        if (!dimmed && vis.owned() && sr >= 9.0F) {
            int px = Math.round(sx + sr * 0.72F);
            int py = Math.round(sy + sr * 0.72F);
            int pipCol = vis.active() ? RuneTheme.STATUS_ACTIVE : RuneTheme.STATUS_OWNED;
            g.fill(px - 2, py - 2, px + 3, py + 3, RuneTheme.BORDER_DARK);
            g.fill(px - 1, py - 1, px + 2, py + 2, pipCol);
        }
    }

    private void renderCanvasLabels(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY) {
        Font font = host.uiFont();
        RuneUiStateCache states = host.uiState();
        boolean overview = zoom < 0.28D;
        boolean showAll = SkyllaClientConfig.treeLabels() && zoom >= 0.52D;
        for (SkillTreeNode node : graph.nodes()) {
            boolean isHub = node.kind() != SkillTreeNode.Kind.RUNE;
            if (!isHub && !node.intersectsViewport(minX, minY, maxX, maxY, 40.0D)) {
                continue;
            }
            boolean hovered = node.id().equals(hoveredNodeId);
            boolean selected = node.id().equals(selectedNodeId);
            boolean matched = filterActive && matchSet.contains(node.id());
            RuneUiStateCache.RuneVisual runeVis = node.runeId() != null ? states.get(node.runeId()) : null;
            boolean ownedOrActive = runeVis != null && (runeVis.owned() || runeVis.active()) && zoom >= 0.34D;
            boolean highlighted = hovered || selected || matched || ownedOrActive;
            if (isHub) {
                if (node.kind() == SkillTreeNode.Kind.CATEGORY && filterActive && !matchPath.contains(node.id())) {
                    continue;
                }
            } else if (!showAll && !highlighted) {
                continue;
            }
            if (overview && node.kind() == SkillTreeNode.Kind.RUNE && !(hovered || selected || matched)) {
                continue;
            }
            float sx = (float) camera.worldToScreenX(node.x(), vpCx);
            float sy = (float) camera.worldToScreenY(node.y(), vpCy);
            float sr = (float) (node.radius() * zoom);
            if (overview && node.kind() == SkillTreeNode.Kind.CATEGORY) {
                // Project category titles out to the constellation rim so 8 spokes never bunch up at center.
                double ang = Math.atan2(node.y(), node.x());
                double rimR = SkillTreeGraph.FIRST_RUNE_RADIUS
                        + (com.hardysaint.skylla.rune.RuneLevelSpec.MAX_LEVEL - 1) * SkillTreeGraph.RUNE_RADIUS_STEP
                        + 110.0D;
                sx = (float) camera.worldToScreenX(Math.cos(ang) * rimR, vpCx);
                sy = (float) camera.worldToScreenY(Math.sin(ang) * rimR, vpCy);
                sr = 6.0F;
            }
            String label;
            int color;
            String sub = null;
            int subColor = RuneTheme.TEXT_MUTED;
            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                ClientRuneSnapshot p = host.profile();
                label = Component.translatable("gui.skylla.tree.nexus").getString();
                color = RuneTheme.ACCENT_PURPLE;
                sub = p.ownedRunes().size() + "/" + RuneRegistry.size()
                        + (p.activeRunes().isEmpty() ? "" : " · " + p.activeRunes().size() + " ⚡");
                subColor = RuneTheme.STATUS_ACTIVE;
            } else if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
                RuneCategory cat = node.categoryId() != null ? RuneCategories.get(node.categoryId()).orElse(null) : null;
                if (cat == null) {
                    continue;
                }
                label = Component.translatable(cat.translationKey()).getString();
                color = RuneTheme.opaque(cat.accentColor());
            } else {
                RuneUiStateCache.RuneVisual vis = states.get(node.id());
                if (vis == null) {
                    continue;
                }
                label = vis.discovered() ? vis.name().getString() : "???";
                color = vis.disabled() ? RuneTheme.TEXT_LOCKED
                        : vis.discovered() ? RuneTheme.opaque(defRarityColor(node.id())) : RuneTheme.TEXT_LOCKED;
                if (filterActive && !matched && !hovered && !selected) {
                    color = RuneTheme.TEXT_LOCKED;
                }
                if (zoom >= 0.82D && !vis.owned() && vis.purchasable() && host.economy().storeEnabled()) {
                    sub = vis.storePrice() == 0L
                            ? Component.translatable("gui.skylla.store.free").getString()
                            : CoinFormat.compact(vis.storePrice()) + "c";
                    subColor = host.profile().runicCoins() >= vis.storePrice() ? RuneTheme.COIN_GOLD : RuneTheme.DANGER;
                } else if (vis.active()) {
                    sub = Component.translatable("state.skylla.active").getString();
                    subColor = RuneTheme.STATUS_ACTIVE;
                }
            }

            int w = font.width(label);
            int lx = Math.round(sx) - w / 2;
            int ly = Math.round(sy + sr + (node.kind() == SkillTreeNode.Kind.RUNE ? 5 : 4));
            if (sub != null) {
                g.fill(lx - 3, ly - 2, lx + w + 3, ly + 20, 0xB0080711);
            } else {
                g.fill(lx - 2, ly - 1, lx + w + 2, ly + 9, 0x90080711);
            }
            g.drawString(font, label, lx, ly, color, false);
            if (sub != null) {
                int sw = font.width(sub);
                g.drawString(font, sub, Math.round(sx) - sw / 2, ly + 10, subColor, false);
            }
        }
    }

    private static int defRarityColor(final ResourceLocation id) {
        return RuneRegistry.get(id).map(d -> d.rarity().accentColor()).orElse(0xB4ACC4);
    }

    private void renderBreadcrumb(final GuiGraphics g) {
        SkillTreeNode node = selectedNodeId == null ? null : graph.node(selectedNodeId).orElse(null);
        if (node == null) {
            return;
        }
        RuneUiStateCache states = host.uiState();
        Component crumb;
        if (node.kind() == SkillTreeNode.Kind.NEXUS) {
            crumb = Component.translatable("gui.skylla.tree.nexus");
        } else if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
            RuneCategory cat = node.categoryId() != null ? RuneCategories.get(node.categoryId()).orElse(null) : null;
            crumb = Component.translatable("gui.skylla.tree.crumb_cat",
                    Component.translatable("gui.skylla.tree.nexus"),
                    cat != null ? Component.translatable(cat.translationKey()) : Component.literal("?"));
        } else {
            RuneDefinition def = node.runeId() != null ? RuneRegistry.get(node.runeId()).orElse(null) : null;
            RuneUiStateCache.RuneVisual vis = node.runeId() != null ? states.get(node.runeId()) : null;
            Component runeName = vis != null && vis.discovered() && def != null
                    ? Component.translatable(def.translationKey()) : Component.translatable("gui.skylla.unknown_name");
            Component catName = def != null ? Component.translatable(def.category().translationKey()) : Component.literal("?");
            crumb = Component.translatable("gui.skylla.tree.crumb_rune",
                    Component.translatable("gui.skylla.tree.nexus"), catName, runeName);
        }
        String text = crumb.getString();
        int tw = Math.min(viewport.w() - 12, host.uiFont().width(text) + 10);
        if (tw < 30 || viewport.h() < 60) {
            return;
        }
        int bx = viewport.x() + 5;
        int by = viewport.y() + 5;
        g.fill(bx, by, bx + tw, by + 13, 0xC8141120);
        GuiDraw.drawTrimmed(g, host.uiFont(), crumb, bx + 5, by + 3, tw - 8, RuneTheme.TEXT_SECONDARY);
    }

    private void renderMinimap(final GuiGraphics g, final int mouseX, final int mouseY) {
        SkillTreeGraph.Bounds b = graph.bounds();
        double scale = MinimapMath.scaleFor(b, minimap.w(), minimap.h(), 6);
        double mcx = minimap.centerX();
        double mcy = minimap.centerY();
        boolean hovered = minimap.contains(mouseX, mouseY);
        g.fill(minimap.x(), minimap.y(), minimap.right(), minimap.bottom(), 0xD90D0B15);
        g.renderOutline(minimap.x(), minimap.y(), minimap.w(), minimap.h(),
                hovered ? RuneTheme.BORDER_GLOW : RuneTheme.BORDER_MID);

        GuiDraw.withScissor(g, minimap.x() + 1, minimap.y() + 1, minimap.right() - 1, minimap.bottom() - 1, () -> {
            for (SkillTreeEdge edge : graph.edges()) {
                int x0 = (int) Math.round(MinimapMath.worldToMapX(edge.x0(), b, mcx, scale));
                int y0 = (int) Math.round(MinimapMath.worldToMapY(edge.y0(), b, mcy, scale));
                int x1 = (int) Math.round(MinimapMath.worldToMapX(edge.x1(), b, mcx, scale));
                int y1 = (int) Math.round(MinimapMath.worldToMapY(edge.y1(), b, mcy, scale));
                GuiDraw.thickLine(g, x0, y0, x1, y1, 1.0F, 0x703A324E);
            }
            RuneUiStateCache states = host.uiState();
            for (SkillTreeNode node : graph.nodes()) {
                int nx = (int) Math.round(MinimapMath.worldToMapX(node.x(), b, mcx, scale));
                int ny = (int) Math.round(MinimapMath.worldToMapY(node.y(), b, mcy, scale));
                int col = node.kind() == SkillTreeNode.Kind.NEXUS ? RuneTheme.TEXT_PRIMARY
                        : node.kind() == SkillTreeNode.Kind.RUNE && states.get(node.id()) != null
                        ? states.get(node.id()).statusColor() : RuneTheme.opaque(node.accentColor());
                int sz = node.kind() == SkillTreeNode.Kind.RUNE && node.keystone() ? 3 : 2;
                g.fill(nx - sz / 2, ny - sz / 2, nx - sz / 2 + sz, ny - sz / 2 + sz, col);
            }
            // Camera viewport rectangle.
            double vw = MinimapMath.viewportWorldWidth(viewport.w(), camera.zoom());
            double vh = MinimapMath.viewportWorldHeight(viewport.h(), camera.zoom());
            int rx0 = (int) Math.round(MinimapMath.worldToMapX(camera.x() - vw * 0.5D, b, mcx, scale));
            int ry0 = (int) Math.round(MinimapMath.worldToMapY(camera.y() - vh * 0.5D, b, mcy, scale));
            int rx1 = (int) Math.round(MinimapMath.worldToMapX(camera.x() + vw * 0.5D, b, mcx, scale));
            int ry1 = (int) Math.round(MinimapMath.worldToMapY(camera.y() + vh * 0.5D, b, mcy, scale));
            int x0 = Math.max(minimap.x() + 1, Math.min(minimap.right() - 2, Math.min(rx0, rx1)));
            int y0 = Math.max(minimap.y() + 1, Math.min(minimap.bottom() - 2, Math.min(ry0, ry1)));
            int x1 = Math.max(minimap.x() + 2, Math.min(minimap.right() - 1, Math.max(rx0, rx1)));
            int y1 = Math.max(minimap.y() + 2, Math.min(minimap.bottom() - 1, Math.max(ry0, ry1)));
            if (x1 > x0 && y1 > y0) {
                g.renderOutline(x0, y0, x1 - x0, y1 - y0, RuneTheme.withAlpha(RuneTheme.TEXT_PRIMARY, 210));
            }
        });
    }

    // ------------------------------------------------------------------ List mode fallback

    private double maxListScroll() {
        return Math.max(0.0D, visibleList.size() * (double) ROW_H - listRect.h());
    }

    private void renderListMode(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (listRect.isEmpty()) {
            return;
        }
        RuneTheme.drawInset(g, listRect.x(), listRect.y(), listRect.w(), listRect.h(), false, RuneTheme.PANEL_INNER);
        int barSpace = maxListScroll() > 0.0D ? 6 : 2;
        int rowW = listRect.w() - barSpace - 2;
        int hoveredIdx = GuiDraw.inside(mouseX, mouseY, listRect.x(), listRect.y(), listRect.w(), listRect.h())
                ? (int) Math.floor((mouseY - listRect.y() + listScroll) / ROW_H) : -1;
        Font font = host.uiFont();
        RuneUiStateCache states = host.uiState();

        GuiDraw.withScissor(g, listRect.x() + 1, listRect.y() + 1, listRect.right() - 1, listRect.bottom() - 1, () -> {
            if (visibleList.isEmpty()) {
                GuiDraw.drawTrimmed(g, font, Component.translatable(host.searchQuery().isBlank()
                                ? "gui.skylla.empty_category" : "gui.skylla.no_matches"),
                        listRect.x() + 8, listRect.y() + 8, listRect.w() - 16, RuneTheme.TEXT_MUTED);
            }
            for (int i = 0; i < visibleList.size(); i++) {
                int ry = listRect.y() + 1 + i * ROW_H - (int) listScroll;
                if (ry + ROW_H <= listRect.y() || ry >= listRect.bottom()) {
                    continue;
                }
                RuneDefinition def = visibleList.get(i);
                RuneUiStateCache.RuneVisual vis = states.get(def.id());
                if (vis == null) {
                    continue;
                }
                boolean sel = def.id().equals(selectedNodeId);
                int bg = sel ? RuneTheme.ROW_SELECTED : i == hoveredIdx ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;
                g.fill(listRect.x() + 2, ry, listRect.x() + 2 + rowW, ry + ROW_H - 1, bg);
                if (sel) {
                    g.fill(listRect.x() + 2, ry, listRect.x() + 4, ry + ROW_H - 1, vis.statusColor());
                }
                RuneTheme.drawRuneIcon16(g, vis.discovered() ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON,
                        listRect.x() + 6, ry + 3);
                int rx = listRect.x() + 26;
                int rw = rowW - 34;
                boolean wide = rowW >= 230;
                int nameColor = vis.disabled() ? RuneTheme.TEXT_LOCKED
                        : vis.discovered() ? RuneTheme.opaque(def.rarity().accentColor()) : RuneTheme.TEXT_LOCKED;
                String status = Component.translatable(vis.disabled() ? "gui.skylla.status.disabled"
                        : vis.active() ? "state.skylla.active"
                        : vis.owned() ? "state.skylla.inactive"
                        : vis.discovered() ? "state.skylla.discovered_only" : "gui.skylla.status.undiscovered").getString();
                if (wide) {
                    int statusW = font.width(status) + 16;
                    int leftW = Math.max(30, rw - statusW);
                    GuiDraw.drawTrimmed(g, font, vis.name(), rx, ry + 3, leftW, nameColor);
                    String sub = !vis.owned() && vis.purchasable()
                            ? CoinFormat.compact(vis.storePrice()) + "c · " + Component.translatable(def.category().translationKey()).getString()
                            : Component.translatable(vis.discovered() ? def.rarity().translationKey() : def.category().translationKey()).getString();
                    GuiDraw.drawTrimmed(g, font, Component.literal(sub), rx, ry + 13, leftW,
                            !vis.owned() && vis.purchasable() ? RuneTheme.COIN_GOLD : RuneTheme.TEXT_MUTED);
                    g.drawString(font, status, listRect.x() + 2 + rowW - 14 - font.width(status), ry + 8,
                            vis.statusColor(), false);
                } else {
                    GuiDraw.drawTrimmed(g, font, vis.name(), rx, ry + 3, rw - 8, nameColor);
                    GuiDraw.drawTrimmed(g, font, Component.literal(status), rx, ry + 13, rw - 8, vis.statusColor());
                }
                g.fill(listRect.x() + 2 + rowW - 8, ry + 10, listRect.x() + 2 + rowW - 4, ry + 14, vis.statusColor());
            }
        });

        if (maxListScroll() > 0.0D) {
            int barX = listRect.right() - 4;
            int contentH = visibleList.size() * ROW_H;
            g.fill(barX, listRect.y(), barX + 2, listRect.bottom(), RuneTheme.DIVIDER);
            int thumbH = Math.max(14, (int) ((long) listRect.h() * listRect.h() / Math.max(1, contentH)));
            int travel = Math.max(1, listRect.h() - thumbH);
            int thumbY = listRect.y() + (int) Math.round((listScroll / maxListScroll()) * travel);
            g.fill(barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
        }
    }

    // ------------------------------------------------------------------ Foreground tooltips

    @Override
    public void renderForeground(final GuiGraphics g, final int mouseX, final int mouseY, final float partialTick) {
        if (listMode) {
            renderListTooltip(g, mouseX, mouseY);
            return;
        }
        SkillTreeNode node = nodeUnderMouse(mouseX, mouseY);
        if (node == null || panDragging) {
            return;
        }
        Font font = host.uiFont();
        RuneUiStateCache states = host.uiState();
        ClientEconomySnapshot economy = host.economy();
        List<Component> lines = new ArrayList<>();
        if (node.kind() == SkillTreeNode.Kind.NEXUS) {
            ClientRuneSnapshot p = host.profile();
            lines.add(Component.translatable("gui.skylla.tree.nexus").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            lines.add(Component.translatable("gui.skylla.collection_progress",
                    p.ownedRunes().size(), RuneRegistry.size(), p.activeRunes().size()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("gui.skylla.tree.nexus.tip").withStyle(ChatFormatting.DARK_GRAY));
        } else if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
            RuneCategory cat = node.categoryId() != null ? RuneCategories.get(node.categoryId()).orElse(null) : null;
            if (cat == null) {
                return;
            }
            List<RuneDefinition> branch = RuneRegistry.byCategory(cat.id());
            long owned = branch.stream().filter(d -> host.profile().isOwned(d.id())).count();
            lines.add(Component.translatable("gui.skylla.tree.category_owned",
                    Component.translatable(cat.translationKey()), owned, branch.size())
                    .withStyle(s -> s.withColor(cat.accentColor())));
            lines.add(Component.translatable(cat.descriptionKey()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("gui.skylla.tree.category.tip").withStyle(ChatFormatting.DARK_GRAY));
        } else if (node.runeId() != null) {
            RuneDefinition def = RuneRegistry.get(node.runeId()).orElse(null);
            RuneUiStateCache.RuneVisual vis = states.get(node.runeId());
            if (def == null || vis == null) {
                return;
            }
            if (!vis.discovered()) {
                lines.add(Component.translatable("rune.skylla.unknown").withStyle(ChatFormatting.DARK_GRAY));
                lines.add(Component.translatable("message.skylla.rune_info.meta",
                        Component.literal("???"), Component.translatable(def.category().translationKey()))
                        .withStyle(ChatFormatting.GRAY));
                if (vis.purchasable() && economy.storeEnabled()) {
                    lines.add(Component.translatable("gui.skylla.tree.sealed_in_store").withStyle(ChatFormatting.GOLD));
                }
                lines.add(Component.translatable("gui.skylla.tree.click_inspect").withStyle(ChatFormatting.DARK_GRAY));
            } else {
                lines.add(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting(), ChatFormatting.BOLD));
                lines.add(Component.translatable("message.skylla.rune_info.meta",
                        Component.translatable(def.rarity().translationKey()),
                        Component.translatable(def.category().translationKey())).withStyle(ChatFormatting.GRAY));
                Component state = Component.translatable(vis.disabled() ? "gui.skylla.status.disabled"
                        : vis.active() ? "state.skylla.active"
                        : vis.owned() ? "state.skylla.inactive" : "state.skylla.discovered_only");
                lines.add(state.copy().withStyle(s -> s.withColor(vis.statusColor() & 0xFFFFFF)));
                if (def.ability() != null && !def.ability().statLines(economy.displayTuning()).isEmpty()) {
                    lines.add(def.ability().statLines(economy.displayTuning()).get(0).copy().withStyle(ChatFormatting.GREEN));
                }
                if (!vis.owned() && vis.purchasable() && economy.storeEnabled()) {
                    lines.add(Component.translatable("gui.skylla.store.price_line", CoinFormat.exact(vis.storePrice()))
                            .withStyle(ChatFormatting.GOLD));
                }
                lines.add(Component.translatable("gui.skylla.tree.click_inspect").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private void renderListTooltip(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (!listRect.contains(mouseX, mouseY) || (inspectorOpen && inspectorOverlay)) {
            return;
        }
        int idx = (int) Math.floor((mouseY - listRect.y() + listScroll) / ROW_H);
        if (idx < 0 || idx >= visibleList.size()) {
            return;
        }
        RuneDefinition def = visibleList.get(idx);
        RuneUiStateCache.RuneVisual vis = host.uiState().get(def.id());
        if (vis == null) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        if (vis.discovered()) {
            lines.add(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()));
            lines.add(Component.translatable(def.descriptionKey()).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("rune.skylla.unknown").withStyle(ChatFormatting.DARK_GRAY));
            lines.add(Component.translatable("rune.skylla.unknown.desc").withStyle(ChatFormatting.GRAY));
        }
        g.renderComponentTooltip(host.uiFont(), lines, mouseX, mouseY);
    }

    // ------------------------------------------------------------------ Input

    @Override
    public boolean capturesMouse(final double mouseX, final double mouseY) {
        return (inspectorOpen && inspectorOverlay && inspector != null && inspector.capturesMouse(mouseX, mouseY));
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (searchBox != null && !host.searchQuery().isEmpty()) {
            int clearX = (nextMatchButton != null ? nextMatchButton.getX() : area.x() + 120) - 14;
            if (GuiDraw.inside(mouseX, mouseY, clearX, searchBox.getY() - 3, 13, 16)) {
                clearSearchIfNonEmpty();
                host.playUiClick(0.8F);
                return true;
            }
        }
        if (inspectorOpen && inspector != null) {
            if (inspector.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
            if (inspectorOverlay && inspector.capturesMouse(mouseX, mouseY)) {
                return true;
            }
        }
        if (listMode) {
            return handleListClick(mouseX, mouseY, button);
        }
        if (!viewport.contains(mouseX, mouseY)) {
            return false;
        }

        if (showMinimap() && minimap.contains(mouseX, mouseY) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            minimapDragging = true;
            jumpFromMinimap(mouseX, mouseY);
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            camera.beginDrag();
            panDragging = true;
            pressArmed = false;
            lastDragMs = Util.getMillis();
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pressArmed = true;
            pressButton = button;
            pressX = mouseX;
            pressY = mouseY;
            panDragging = false;
            camera.beginDrag();
            lastDragMs = Util.getMillis();
            return true;
        }
        return false;
    }

    private boolean handleListClick(final double mouseX, final double mouseY, final int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || !listRect.contains(mouseX, mouseY)) {
            return false;
        }
        if (maxListScroll() > 0.0D && mouseX >= listRect.right() - 7) {
            listScrollbarDragging = true;
            updateListScrollFromMouse(mouseY);
            return true;
        }
        int idx = (int) Math.floor((mouseY - listRect.y() + listScroll) / ROW_H);
        if (idx >= 0 && idx < visibleList.size()) {
            ResourceLocation id = visibleList.get(idx).id();
            host.playUiClick(0.8F);
            selectAndFocus(id, true);
        }
        return true;
    }

    private void updateListScrollFromMouse(final double mouseY) {
        int contentH = visibleList.size() * ROW_H;
        int thumbH = Math.max(14, (int) ((long) listRect.h() * listRect.h() / Math.max(1, contentH)));
        int travel = Math.max(1, listRect.h() - thumbH);
        double ratio = Mth.clamp((mouseY - listRect.y() - thumbH / 2.0D) / travel, 0.0D, 1.0D);
        listScroll = ratio * maxListScroll();
    }

    private void jumpFromMinimap(final double mouseX, final double mouseY) {
        SkillTreeGraph.Bounds b = graph.bounds();
        double scale = MinimapMath.scaleFor(b, minimap.w(), minimap.h(), 6);
        double wx = MinimapMath.mapToWorldX(mouseX, b, minimap.centerX(), scale);
        double wy = MinimapMath.mapToWorldY(mouseY, b, minimap.centerY(), scale);
        camera.centerOn(wx, wy);
    }

    @Override
    public boolean mouseDragged(
            final double mouseX, final double mouseY, final int button,
            final double dragX, final double dragY) {
        if (minimapDragging) {
            jumpFromMinimap(mouseX, mouseY);
            return true;
        }
        if (listScrollbarDragging) {
            updateListScrollFromMouse(mouseY);
            return true;
        }
        if (listMode) {
            return false;
        }
        if (panDragging || pressArmed) {
            double movedSq = (mouseX - pressX) * (mouseX - pressX) + (mouseY - pressY) * (mouseY - pressY);
            if (!panDragging && movedSq >= CLICK_DRAG_THRESHOLD_SQ) {
                panDragging = true;
                if (searchBox != null) {
                    searchBox.setFocused(false);
                }
            }
            if (panDragging) {
                long now = Util.getMillis();
                double dt = Math.max(1.0D / 240.0D, (now - lastDragMs) / 1000.0D);
                lastDragMs = now;
                camera.dragBy(dragX, dragY, dt);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (minimapDragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            minimapDragging = false;
            return true;
        }
        if (listScrollbarDragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            listScrollbarDragging = false;
            return true;
        }
        if (panDragging && (button == pressButton || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE)) {
            panDragging = false;
            pressArmed = false;
            camera.endDrag(!SkyllaClientConfig.reducedMotion());
            return true;
        }
        if (pressArmed && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            pressArmed = false;
            camera.endDrag(false);
            SkillTreeNode hit = nodeUnderMouse(mouseX, mouseY);
            long now = Util.getMillis();
            if (hit != null) {
                host.playUiClick(0.85F);
                boolean doubleClick = hit.id().equals(lastClickNode) && now - lastClickMs <= DOUBLE_CLICK_MS;
                selectAndFocus(hit.id(), true);
                if (doubleClick) {
                    camera.focusNode(hit.x(), hit.y(), Math.max(1.15D, camera.targetZoom()));
                    lastClickNode = null;
                    lastClickMs = 0L;
                } else {
                    lastClickNode = hit.id();
                    lastClickMs = now;
                }
            } else if (!isMouseOverCanvasChrome(mouseX, mouseY)) {
                boolean doubleClick = lastClickNode == null && now - lastClickMs <= DOUBLE_CLICK_MS;
                if (doubleClick) {
                    camera.zoomAt(mouseX, mouseY, viewport.centerX(), viewport.centerY(), 1.35D);
                    lastClickMs = 0L;
                } else {
                    lastClickNode = null;
                    lastClickMs = now;
                    if (inspectorOpen && inspectorOverlay) {
                        closeInspector();
                    }
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double delta) {
        if (inspectorOpen && inspector != null && inspector.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        if (listMode) {
            if (listRect.contains(mouseX, mouseY)) {
                listScroll = Mth.clamp(listScroll - delta * 18.0D, 0.0D, maxListScroll());
                return true;
            }
            return false;
        }
        if (!viewport.contains(mouseX, mouseY) || (inspectorOpen && inspectorOverlay)) {
            return false;
        }
        if (Math.abs(delta) < 1.0E-4D) {
            return true;
        }
        double factor = Math.pow(TreeCamera.WHEEL_ZOOM_FACTOR, Mth.clamp(delta, -3.0D, 3.0D));
        camera.zoomAt(mouseX, mouseY, viewport.centerX(), viewport.centerY(), factor);
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (isSearchFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (!host.searchQuery().isBlank()) {
                    cycleToNextMatch();
                } else {
                    searchBox.setFocused(false);
                }
                return true;
            }
            if (keyCode != GLFW.GLFW_KEY_DOWN && keyCode != GLFW.GLFW_KEY_UP && keyCode != GLFW.GLFW_KEY_TAB) {
                return false; // Let Screen route text editing keys to the focused EditBox.
            }
        }

        if (listMode) {
            return handleListKey(keyCode);
        }

        double dx = 0.0D, dy = 0.0D;
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> dx = -1.0D;
            case GLFW.GLFW_KEY_RIGHT -> dx = 1.0D;
            case GLFW.GLFW_KEY_UP -> dy = -1.0D;
            case GLFW.GLFW_KEY_DOWN -> dy = 1.0D;
            case GLFW.GLFW_KEY_F -> {
                if (Screen.hasControlDown()) {
                    return false;
                }
                if (host.selectedCategory() != null) {
                    focusCategory(host.selectedCategory());
                } else {
                    fitAll(false);
                }
                return true;
            }
            case GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_KP_0 -> {
                selectAndFocus(SkillTreeGraph.NEXUS_ID, inspectorOpen);
                camera.centerOn(0.0D, 0.0D);
                camera.zoomAt(viewport.centerX(), viewport.centerY(), viewport.centerX(), viewport.centerY(),
                        1.0D / camera.targetZoom());
                return true;
            }
            case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> {
                zoomCenter(TreeCamera.BUTTON_ZOOM_FACTOR);
                return true;
            }
            case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> {
                zoomCenter(1.0D / TreeCamera.BUTTON_ZOOM_FACTOR);
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (selectedNodeId != null) {
                    selectAndFocus(selectedNodeId, true);
                    return true;
                }
                return false;
            }
            case GLFW.GLFW_KEY_SPACE -> {
                if (selectedNodeId != null) {
                    RuneDefinition def = RuneRegistry.get(selectedNodeId).orElse(null);
                    if (def != null && host.profile().isOwned(def.id())) {
                        host.activateSelected(def);
                        return true;
                    }
                }
                return false;
            }
            default -> {
            }
        }
        if (dx != 0.0D || dy != 0.0D) {
            ResourceLocation from = selectedNodeId != null ? selectedNodeId : SkillTreeGraph.NEXUS_ID;
            graph.navigate(from, dx, dy).ifPresent(target -> {
                host.playUiClick(0.75F);
                selectAndFocus(target.id(), inspectorOpen && !inspectorOverlay);
            });
            return true;
        }
        return false;
    }

    private boolean handleListKey(final int keyCode) {
        if (visibleList.isEmpty()) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (selectedNodeId != null) {
                selectAndFocus(selectedNodeId, true);
                return true;
            }
            return false;
        }
        if (keyCode != GLFW.GLFW_KEY_UP && keyCode != GLFW.GLFW_KEY_DOWN) {
            return false;
        }
        int current = 0;
        for (int i = 0; i < visibleList.size(); i++) {
            if (visibleList.get(i).id().equals(selectedNodeId)) {
                current = i;
                break;
            }
        }
        int next = Mth.clamp(current + (keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1), 0, visibleList.size() - 1);
        ResourceLocation id = visibleList.get(next).id();
        selectAndFocus(id, inspectorOpen);
        double top = next * (double) ROW_H;
        if (top < listScroll) {
            listScroll = top;
        } else if (top + ROW_H > listScroll + listRect.h()) {
            listScroll = Math.min(maxListScroll(), top + ROW_H - listRect.h());
        }
        return true;
    }
}
