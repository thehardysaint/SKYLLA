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
import com.hardysaint.skylla.rune.RuneLevelSpec;
import com.hardysaint.skylla.rune.RuneListFilter;
import com.hardysaint.skylla.rune.RuneLoadout;
import com.hardysaint.skylla.rune.RuneRarity;
import com.hardysaint.skylla.rune.RuneMetadataService;
import com.hardysaint.skylla.rune.RuneRegistry;
import com.hardysaint.skylla.rune.tree.AtmosphereMath;
import com.hardysaint.skylla.rune.tree.MinimapMath;
import com.hardysaint.skylla.rune.tree.OrganicTreeLayout;
import com.hardysaint.skylla.rune.tree.SkillTreeEdge;
import com.hardysaint.skylla.rune.tree.SkillTreeGraph;
import com.hardysaint.skylla.rune.tree.SkillTreeGraphCache;
import com.hardysaint.skylla.rune.tree.SkillTreeNode;
import com.hardysaint.skylla.rune.tree.StarfieldMath;
import com.hardysaint.skylla.rune.tree.TreeCamera;
import com.hardysaint.skylla.rune.tree.TreeViewFilter;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Flagship view: an infinite pan/zoom Abyssal Constellation skill tree with an accessible list-mode fallback.
 *
 * <p>v0.2.2 performance &amp; rendering architecture:</p>
 * <ul>
 *   <li><b>Split derived keys:</b> expensive search/sort/filter work keys only on
 *       (query, category, sort, profile revision, economy, graph epoch, list mode). Hover/selection
 *       updates ONLY ancestor-path booleans &amp; edge alphas — hovering never re-sorts 360 runes.</li>
 *   <li><b>Render-dt camera:</b> pan, inertia, zoom, WASD glide, and per-node hover/selection springs
 *       step on the render clock ({@link UiClock}) at native refresh rate instead of 20 Hz ticks.</li>
 *   <li><b>Painter's-order batching:</b> {@code GuiGraphics} shares ONE {@code BufferBuilder} across all
 *       non-fixed render types in 1.20.1, so switching render types draws immediately. Every canvas layer
 *       is therefore emitted grouped by render type in strict back-to-front order — zero per-node flushes
 *       and ~14 draw calls total for all 129 nodes, edges, nebulas, halos, coronae, and labels.</li>
 *   <li><b>Single-bind atlas:</b> all 360 rune icons + 12 category emblems render in ONE quad batch.</li>
 * </ul>
 */
public final class SkillTreeView implements MenuView {
    private static final int MINIMAP_W = 118;
    private static final int MINIMAP_H = 84;
    private static final int ROW_H = 24;
    private static final double CLICK_DRAG_THRESHOLD_SQ = 16.0D;
    private static final long DOUBLE_CLICK_MS = 320L;
    private static final int[] STAR_CELL_SIZES = {110, 72};
    private static final int[] STAR_ALPHAS = {95, 155};
    /** At most (span+1)^2 = 25 nebula cells per parallax layer even on extreme windows / far zoom. */
    private static final int NEBULA_MAX_CELL_SPAN = 4;

    // Visible-node flag bits
    private static final int F_HOVERED = 1;
    private static final int F_SELECTED = 1 << 1;
    private static final int F_MATCHED = 1 << 2;
    private static final int F_DIMMED = 1 << 3;
    private static final int F_ACTIVE = 1 << 4;
    private static final int F_OWNED = 1 << 5;
    private static final int F_REVEALED = 1 << 6;
    private static final int F_DISABLED = 1 << 7;
    private static final int F_MYTHICAL = 1 << 8;
    private static final int F_RELIC = 1 << 9;
    private static final int F_TRANSCENDENT = 1 << 10;
    private static final int F_ASCENDANT = 1 << 11;
    private static final int F_SOVEREIGN = 1 << 12;
    private static final int F_ETERNAL_TIER = 1 << 13;
    private static final int F_ASCENDED = F_RELIC | F_TRANSCENDENT;
    private static final int F_APEX = F_ASCENDANT | F_SOVEREIGN | F_ETERNAL_TIER;
    private static final int F_ASCENDED_OR_APEX = F_ASCENDED | F_APEX;
    /** Below this on-screen radius runes render as crisp star points instead of sub-pixel sprites. */
    private static final float SPRITE_LOD_MIN_RADIUS = 3.0F;


    private static boolean sessionCameraValid;
    private static double sessionCamX;
    private static double sessionCamY;
    private static double sessionCamZoom = 1.0D;
    private static TreeViewFilter sessionTierFilter = TreeViewFilter.ALL;

    private record CategoryChip(@Nullable ResourceLocation categoryId, RuneMenuButton button) {
    }

    private final RuneMenuScreen host;
    private final TreeCamera camera = new TreeCamera();
    private Rect area = new Rect(0, 0, 0, 0);
    private Rect viewport = new Rect(0, 0, 0, 0);
    private Rect minimap = new Rect(0, 0, 0, 0);
    private boolean listMode;
    private int toolbarH = 22;

    // Populated by ensureGraph() at the start of init(); never eagerly built-then-discarded in a field init.
    private SkillTreeGraph graph;
    @Nullable
    private ClientEconomySnapshot graphEconomy;
    private int graphRegistrySize = -1;
    private long graphRulesVersion = Long.MIN_VALUE;
    private long graphEpoch;
    private boolean cameraInitialized;
    private final Set<ResourceLocation> knownCategoryIcons = new LinkedHashSet<>();

    // Parallel per-edge visuals (no per-hover record churn)
    private int[] baseEdgeColors = new int[0];
    private int[] edgeColors = new int[0];
    private int[] edgeFlowColors = new int[0];
    private boolean[] edgeFlowing = new boolean[0];
    private boolean[] edgeOnPath = new boolean[0];
    private boolean[] edgeDimmed = new boolean[0];

    @Nullable
    private RuneInspectorPanel inspector;
    private boolean inspectorOpen;
    private boolean inspectorOverlay;
    @Nullable
    private ResourceLocation selectedNodeId;
    @Nullable
    private ResourceLocation hoveredNodeId;
    private Set<ResourceLocation> pathHighlight = Set.of();

    // Filter key (recomputed ONLY when filter inputs change — never on hover)
    private boolean filterDirty = true;
    @Nullable
    private String builtQuery;
    @Nullable
    private ResourceLocation builtCategory;
    @Nullable
    private RuneListFilter.SortMode builtSort;
    private long builtRevision = Long.MIN_VALUE;
    // Economy/rules changes are already covered by builtGraphEpoch (ensureGraph() runs first).
    private long builtGraphEpoch = -1L;
    private boolean builtListMode;
    private TreeViewFilter tierFilter = sessionTierFilter;
    private TreeViewFilter builtTierFilter = null;
    private final Map<ResourceLocation, Double> categoryCrownRadius = new HashMap<>();
    private int canvasChromeRight;

    // Path key (cheap: updates pathHighlight + edge onPath flags only)
    @Nullable
    private ResourceLocation builtHover;
    @Nullable
    private ResourceLocation builtSelection;
    private Set<ResourceLocation> builtMatchPath = Set.of();
    private long builtPathRevision = Long.MIN_VALUE;

    private Set<ResourceLocation> matchSet = Set.of();
    private Set<ResourceLocation> matchPath = Set.of();
    private List<ResourceLocation> orderedMatches = List.of();
    private boolean filterActive;
    private int matchCycleIndex;
    private String matchCountText = "";
    private String nexusSubText = "";

    // Per-node springs & selection pulse
    private final Map<ResourceLocation, UiAnimMath.Spring> nodeSprings = new HashMap<>();
    @Nullable
    private ResourceLocation lastPulseSelection;
    @Nullable
    private ResourceLocation pulseNodeId;
    private double pulseStartSec;
    private int lastZoomPercent = -1;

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
    @Nullable
    private RuneMenuButton tierFilterButton;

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

    // List-mode scroll state
    private List<RuneDefinition> visibleList = List.of();
    private double listScroll;
    private double listScrollTarget;
    private boolean listScrollbarDragging;
    private Rect listRect = new Rect(0, 0, 0, 0);

    // Minimap projection cache keyed by (graphEpoch, minimap rect)
    private long mmGraphEpoch = -1L;
    @Nullable
    private Rect mmRect;
    private int[] mmEdgeXY = new int[0];
    private int[] mmNodeXY = new int[0];
    private int[] mmNodeSize = new int[0];

    // Breadcrumb & tooltip caches
    @Nullable
    private ResourceLocation crumbNodeId;
    private long crumbRevision = Long.MIN_VALUE;
    private Component cachedCrumb = Component.empty();
    @Nullable
    private ResourceLocation tipNodeId;
    private long tipRevision = Long.MIN_VALUE;
    @Nullable
    private ClientEconomySnapshot tipEconomy;
    private boolean tipListMode;
    private List<Component> cachedTooltip = List.of();

    // Reused render-thread scratch buffers for visible nodes & text labels (zero per-frame allocation)
    private SkillTreeNode[] visNodes = new SkillTreeNode[320];
    private float[] visSx = new float[320];
    private float[] visSy = new float[320];
    private float[] visSr = new float[320];
    private float[] visScale = new float[320];
    private double[] visPhase = new double[320];
    private int[] visAccent = new int[320];
    private int[] visFlags = new int[320];
    private ResourceLocation[] visIcons = new ResourceLocation[320];
    private int visCount;

    private String[] labelMain = new String[320];
    private String[] labelSub = new String[320];
    private int[] labelX = new int[320];
    private int[] labelY = new int[320];
    private int[] labelW = new int[320];
    private int[] labelColor = new int[320];
    private int[] labelSubColor = new int[320];
    private int labelCount;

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

        ensureGraph();
        rebuildToolbar();
        // Viewport & minimap rects must exist before initial fit: previously fitAll(true) ran against an
        // empty viewport and silently returned, opening frame 1 unfitted and caching that as the session camera.
        layoutContent();

        if (!cameraInitialized) {
            cameraInitialized = true;
            if (SkyllaClientConfig.rememberCamera() && sessionCameraValid) {
                camera.snapTo(sessionCamX, sessionCamY, sessionCamZoom);
            } else {
                fitAll(true);
            }
        }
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
        // Active categories already have hubs in the built graph — O(1) lookup instead of sorting all runes per chip.
        List<RuneCategory> cats = RuneCategories.all().stream()
                .filter(c -> graph.node(SkillTreeGraph.hubId(c.id())).isPresent())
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
            Component label = chipW < 40 && i > 0 ? Component.empty() : fullName;
            final ResourceLocation captured = catId;
            RuneMenuButton btn = host.addViewWidget(new RuneMenuButton(
                    chipX + col * (chipW + gap), chipY + row * 20, chipW, 17, label, accent,
                    () -> selectCategoryFilter(captured)));
            if (i > 0) {
                btn.icon(RuneTheme.categoryIcon(catId));
            }
            btn.tooltip(fullName);
            btn.setSelected(Objects.equals(host.selectedCategory(), catId));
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
            chip.button().setSelected(Objects.equals(chip.categoryId(), catId));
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
        inspectorOpen = openInspectorPanel;
        if (inspector != null && !openInspectorPanel) {
            inspector.setVisible(false);
        }
        layoutContent();
        refreshDerivedState();
        graph.node(nodeId).ifPresent(n -> {
            ensureNodeOnScreen(n);
            if (openInspectorPanel && n.kind() == SkillTreeNode.Kind.RUNE && n.runeId() != null) {
                host.selectRune(n.runeId());
            }
        });
    }

    /** Graph layout depends ONLY on the immutable economy snapshot & registry/metadata versions — O(1) check. */
    private void ensureGraph() {
        ClientEconomySnapshot economy = host.economy();
        int regSize = RuneRegistry.size();
        long rulesVersion = RuneMetadataService.overridesVersion();
        if (graph != null && economy == graphEconomy && regSize == graphRegistrySize
                && rulesVersion == graphRulesVersion) {
            return;
        }
        graphEconomy = economy;
        graphRegistrySize = regSize;
        graphRulesVersion = rulesVersion;
        graphEpoch++;
        // Reuses the relaxed DAG across menu opens / resizes; suppliers only run on an actual rules change.
        graph = SkillTreeGraphCache.getOrBuild(economy, regSize, rulesVersion,
                RuneCategories::all, RuneRegistry::all, economy::treeOverride);
        knownCategoryIcons.clear();
        var rm = Minecraft.getInstance().getResourceManager();
        for (RuneCategory cat : RuneCategories.all()) {
            ResourceLocation icon = RuneTheme.categoryIcon(cat.id());
            if (RuneIconAtlas.contains(icon) || rm.getResource(icon).isPresent()) {
                knownCategoryIcons.add(cat.id());
            }
        }
        categoryCrownRadius.clear();
        for (SkillTreeNode n0 : graph.nodes()) {
            if (n0.categoryId() != null) {
                double r = Math.hypot(n0.x(), n0.y()) + n0.radius();
                categoryCrownRadius.merge(n0.categoryId(), r, Math::max);
            }
        }
        int n = graph.nodes().size();
        if (visNodes.length < n) {
            visNodes = new SkillTreeNode[n];
            visSx = new float[n];
            visSy = new float[n];
            visSr = new float[n];
            visScale = new float[n];
            visPhase = new double[n];
            visAccent = new int[n];
            visFlags = new int[n];
            visIcons = new ResourceLocation[n];
            labelMain = new String[n];
            labelSub = new String[n];
            labelX = new int[n];
            labelY = new int[n];
            labelW = new int[n];
            labelColor = new int[n];
            labelSubColor = new int[n];
        }
        int e = graph.edges().size();
        baseEdgeColors = new int[e];
        edgeColors = new int[e];
        edgeFlowColors = new int[e];
        edgeFlowing = new boolean[e];
        edgeOnPath = new boolean[e];
        edgeDimmed = new boolean[e];
        nodeSprings.clear();
        mmGraphEpoch = -1L;
        invalidateFilter();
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
            tierFilterButton = host.addViewWidget(new RuneMenuButton(0, 0, 44, 17,
                    tierFilterLabel(), RuneTheme.ACCENT_RELIC, this::cycleTierFilter)
                    .tooltip(Component.translatable("gui.skylla.tree.tier.tip")));
        } else {
            host.ensureViewWidget(zoomOutButton);
            host.ensureViewWidget(zoomResetButton);
            host.ensureViewWidget(zoomInButton);
            host.ensureViewWidget(fitButton);
            host.ensureViewWidget(centerActiveButton);
            host.ensureViewWidget(tierFilterButton);
        }
        boolean compact = viewport.w() < 240 || viewport.h() < 110;
        fitButton.visible = !compact;
        centerActiveButton.visible = !compact && !host.profile().activeRunes().isEmpty();
        zoomOutButton.visible = true;
        zoomInButton.visible = true;
        zoomResetButton.visible = true;
        int cx = x;
        zoomOutButton.setBounds(cx, y, 18, 17);
        zoomResetButton.setBounds(cx + 20, y, 38, 17);
        zoomInButton.setBounds(cx + 60, y, 18, 17);
        cx += 80;
        if (fitButton.visible) {
            fitButton.setBounds(cx, y, 42, 17);
            cx += 45;
        }
        if (centerActiveButton.visible) {
            centerActiveButton.setBounds(cx, y, 48, 17);
            cx += 51;
        }
        if (tierFilterButton != null) {
            int tw = tierFilter == TreeViewFilter.ALL ? 44 : 38;
            tierFilterButton.visible = viewport.w() >= 190 || !fitButton.visible;
            if (tierFilterButton.visible && cx + tw + 4 <= minimapLeftBound()) {
                tierFilterButton.setBounds(cx, y, tw, 17);
                tierFilterButton.setMessage(tierFilterLabel());
                cx += tw + 3;
            } else {
                tierFilterButton.visible = false;
            }
        }
        canvasChromeRight = cx;
    }

    private int minimapLeftBound() {
        return showMinimap() && minimap.y() < viewport.bottom() - 18 ? minimap.x() - 3 : viewport.right() - 4;
    }

    private Component tierFilterLabel() {
        return switch (tierFilter) {
            case ALL -> Component.translatable("gui.skylla.tree.tier.all");
            case KEYSTONES -> Component.translatable("gui.skylla.tree.tier.keystones");
            case ASCENDED -> Component.translatable("gui.skylla.tree.tier.ascended");
            case TRANSCENDENT -> Component.translatable("gui.skylla.tree.tier.transcendent");
            case ASCENDANT -> Component.translatable("gui.skylla.tree.tier.ascendant");
            case ETERNAL -> Component.translatable("gui.skylla.tree.tier.eternal");
        };
    }

    private void cycleTierFilter() {
        tierFilter = tierFilter.next();
        sessionTierFilter = tierFilter;
        matchCycleIndex = 0;
        invalidateFilter();
        layoutCanvasButtons();
    }

    private void hideCanvasButtons() {
        canvasChromeRight = viewport.x();
        if (zoomInButton != null) zoomInButton.visible = false;
        if (zoomOutButton != null) zoomOutButton.visible = false;
        if (zoomResetButton != null) zoomResetButton.visible = false;
        if (fitButton != null) fitButton.visible = false;
        if (centerActiveButton != null) centerActiveButton.visible = false;
        if (tierFilterButton != null) tierFilterButton.visible = false;
    }

    private void zoomCenter(final double factor) {
        camera.zoomAt(viewport.centerX(), viewport.centerY(), viewport.centerX(), viewport.centerY(), factor);
    }

    private void fitAll(final boolean snap) {
        if (viewport.w() < 10 || viewport.h() < 10) {
            return;
        }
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
                : active.stream().min(RuneLoadout::compareIds).orElse(null);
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

    private void invalidateFilter() {
        filterDirty = true;
        if (nextMatchButton != null) {
            nextMatchButton.visible = !host.searchQuery().isBlank();
        }
    }

    /** Splits expensive filter/sort work from cheap hover/selection path updates. */
    private void refreshDerivedState() {
        ensureGraph();
        ClientRuneSnapshot profile = host.profile();
        ClientEconomySnapshot economy = host.economy();
        String query = host.searchQuery();
        ResourceLocation catFilter = host.selectedCategory();
        RuneListFilter.SortMode sort = host.sortMode();

        if (filterDirty || builtRevision != profile.revision() || builtGraphEpoch != graphEpoch || builtListMode != listMode
                || builtSort != sort || builtTierFilter != tierFilter || !Objects.equals(builtQuery, query)
                || !Objects.equals(builtCategory, catFilter)) {
            filterDirty = false;
            builtQuery = query;
            builtCategory = catFilter;
            builtSort = sort;
            builtRevision = profile.revision();
            builtGraphEpoch = graphEpoch;
            builtListMode = listMode;
            builtTierFilter = tierFilter;
            rebuildFilterState(profile, economy, query, catFilter, sort);
        }

        if (!Objects.equals(builtHover, hoveredNodeId)
                || !Objects.equals(builtSelection, selectedNodeId)
                || builtMatchPath != matchPath
                || builtPathRevision != profile.revision()) {
            builtHover = hoveredNodeId;
            builtSelection = selectedNodeId;
            builtMatchPath = matchPath;
            builtPathRevision = profile.revision();
            ResourceLocation focus = hoveredNodeId != null ? hoveredNodeId : selectedNodeId;
            pathHighlight = focus == null ? Set.of() : graph.ancestorsOf(focus);
            List<SkillTreeEdge> edges = graph.edges();
            for (int i = 0; i < edges.size(); i++) {
                SkillTreeEdge edge = edges.get(i);
                boolean webEdge = edge.style() == SkillTreeEdge.Style.ASCENSION
                        || edge.style() == SkillTreeEdge.Style.CONVERGENCE;
                boolean onPath = pathHighlight.contains(edge.toId())
                        && (webEdge || pathHighlight.contains(edge.fromId()));
                edgeOnPath[i] = onPath;
                int base = baseEdgeColors[i];
                edgeColors[i] = onPath && !edgeDimmed[i]
                        ? RuneTheme.withAlpha(base, 255)
                        : edgeDimmed[i] ? RuneTheme.withAlpha(base, 26) : base;
            }
        }

        if (!Objects.equals(lastPulseSelection, selectedNodeId)) {
            lastPulseSelection = selectedNodeId;
            if (selectedNodeId != null) {
                pulseNodeId = selectedNodeId;
                pulseStartSec = UiClock.timeSecDouble();
            }
        }
    }

    private void rebuildFilterState(
            final ClientRuneSnapshot profile,
            final ClientEconomySnapshot economy,
            final String query,
            @Nullable final ResourceLocation catFilter,
            final RuneListFilter.SortMode sort) {
        RuneUiStateCache states = host.uiState();
        filterActive = !query.isBlank() || catFilter != null || tierFilter != TreeViewFilter.ALL;
        Set<ResourceLocation> matches = new LinkedHashSet<>();
        Set<ResourceLocation> paths = new LinkedHashSet<>();
        List<RuneDefinition> candidates = new ArrayList<>();
        for (RuneDefinition def : RuneRegistry.all()) {
            if (catFilter != null && !def.category().id().equals(catFilter)) {
                continue;
            }
            if (!tierFilter.matchesLevel(def.level())) {
                continue;
            }
            RuneUiStateCache.RuneVisual vis = states.get(def.id());
            boolean revealed = vis != null && vis.discovered();
            if (RuneListFilter.matchesQuery(def, query, revealed,
                    revealed ? vis.searchName() : "???",
                    states.categoryPlainName(def.category().id()))) {
                candidates.add(def);
                matches.add(def.id());
                if (filterActive) {
                    paths.addAll(graph.ancestorsOf(def.id()));
                }
            }
        }
        matchSet = Set.copyOf(matches);
        matchPath = Set.copyOf(paths);
        orderedMatches = candidates.stream().map(RuneDefinition::id).toList();
        if (nextMatchButton != null) {
            nextMatchButton.visible = !query.isBlank();
        }
        matchCountText = filterActive
                ? Component.translatable("gui.skylla.tree.matches", orderedMatches.size(), RuneRegistry.size()).getString()
                : "";
        nexusSubText = profile.ownedRunes().size() + "/" + RuneRegistry.size()
                + (profile.activeRunes().isEmpty() ? "" : " · " + profile.activeRunes().size() + " ⚡");

        if (listMode) {
            visibleList = RuneListFilter.apply(
                    candidates, "", def -> states.get(def.id()) != null && states.get(def.id()).discovered(),
                    def -> states.get(def.id()) != null ? states.get(def.id()).searchName() : "???",
                    def -> states.categoryPlainName(def.category().id()),
                    sort,
                    def -> states.get(def.id()) != null ? states.get(def.id()).storePrice() : 0L,
                    def -> profile.isOwned(def.id()),
                    def -> profile.isEffectivelyActive(def.id(), economy.requireActivation()),
                    true);
        } else {
            visibleList = List.of();
        }
        listScrollTarget = Mth.clamp(listScrollTarget, 0.0D, maxListScroll());
        if (SkyllaClientConfig.reducedMotion()) {
            listScroll = listScrollTarget;
        }

        Map<ResourceLocation, Boolean> catHasActive = new HashMap<>();
        Map<ResourceLocation, Boolean> catHasOwned = new HashMap<>();
        for (SkillTreeNode n : graph.runeNodes()) {
            RuneUiStateCache.RuneVisual vis = states.get(n.id());
            if (vis != null && n.categoryId() != null) {
                if (vis.active()) catHasActive.put(n.categoryId(), Boolean.TRUE);
                if (vis.owned()) catHasOwned.put(n.categoryId(), Boolean.TRUE);
            }
        }
        List<SkillTreeEdge> edges = graph.edges();
        for (int i = 0; i < edges.size(); i++) {
            SkillTreeEdge edge = edges.get(i);
            SkillTreeNode child = graph.node(edge.toId()).orElse(null);
            SkillTreeNode parent = graph.node(edge.fromId()).orElse(null);
            boolean webEdge = edge.style() == SkillTreeEdge.Style.ASCENSION
                    || edge.style() == SkillTreeEdge.Style.CONVERGENCE;
            edgeDimmed[i] = filterActive && (webEdge
                    ? !(matchSet.contains(edge.fromId()) && matchSet.contains(edge.toId()))
                    : !matchPath.contains(edge.toId()));
            int base;
            int flow = 0;
            boolean flowing = false;
            if (webEdge) {
                boolean aOwned = parent != null && parent.runeId() != null && profile.isOwned(parent.runeId());
                boolean bOwned = child != null && child.runeId() != null && profile.isOwned(child.runeId());
                int blend = parent != null && child != null
                        ? RuneTheme.mixRgb(parent.accentColor(), child.accentColor(), 0.5F)
                        : RuneTheme.ACCENT_PURPLE;
                if (edge.style() == SkillTreeEdge.Style.CONVERGENCE) {
                    blend = RuneTheme.mixRgb(blend, RuneTheme.ACCENT_TRANSCENDENT, 0.35F);
                }
                base = RuneTheme.withAlpha(blend, aOwned && bOwned ? 175 : aOwned || bOwned ? 95 : 52);
                flowing = aOwned && bOwned;
                flow = blend;
            } else if (edge.style() == SkillTreeEdge.Style.TRUNK) {
                ResourceLocation catId = child != null ? child.categoryId() : null;
                boolean act = catId != null && Boolean.TRUE.equals(catHasActive.get(catId));
                boolean own = catId != null && Boolean.TRUE.equals(catHasOwned.get(catId));
                int rgb = act ? RuneTheme.STATUS_ACTIVE
                        : own ? (child != null ? child.accentColor() : RuneTheme.ACCENT_PURPLE)
                        : RuneTheme.STATUS_LOCKED;
                base = RuneTheme.withAlpha(rgb, act ? 210 : own ? 160 : 95);
                flowing = act || own;
                flow = act ? RuneTheme.STATUS_ACTIVE : rgb;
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
                flowing = act || own;
                flow = act ? RuneTheme.STATUS_ACTIVE : (child != null ? RuneTheme.opaque(child.accentColor()) : RuneTheme.STATUS_OWNED);
            }
            baseEdgeColors[i] = base;
            edgeFlowing[i] = flowing;
            edgeFlowColors[i] = flow;
        }
        // Force path pass to refresh edgeColors/edgeOnPath against the new base arrays.
        builtMatchPath = Set.of();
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
        if (searchBox != null) {
            searchBox.tick();
        }
        refreshDerivedState();
        if (centerActiveButton != null) {
            boolean want = !listMode && viewport.w() >= 240 && viewport.h() >= 110
                    && !host.profile().activeRunes().isEmpty();
            if (centerActiveButton.visible != want) {
                layoutCanvasButtons();
            }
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
        // Resolve hover BEFORE derived state so ancestor-path edges light up on the very same frame.
        if (!listMode && !viewport.isEmpty()) {
            SkillTreeNode under = panDragging ? null : nodeUnderMouse(mouseX, mouseY);
            hoveredNodeId = under != null ? under.id() : null;
        } else {
            hoveredNodeId = null;
        }
        refreshDerivedState();
        renderToolbarBackground(g, mouseX, mouseY);
        if (listMode) {
            renderListMode(g, mouseX, mouseY);
        } else {
            renderCanvas(g, mouseX, mouseY);
        }
        if (inspectorOpen && inspector != null) {
            if (inspectorOverlay) {
                GuiDraw.rect(g, viewport.x(), viewport.y(), viewport.right(), viewport.bottom(), 0x5506050B);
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

    private void stepCameraOnRenderClock() {
        if (viewport.isEmpty()) {
            return;
        }
        boolean reduced = SkyllaClientConfig.reducedMotion();
        double rawDt = UiClock.rawDt();
        if (!isSearchFocused() && !(inspectorOpen && inspectorOverlay)) {
            long win = Minecraft.getInstance().getWindow().getWindow();
            double kx = 0.0D, ky = 0.0D;
            if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_A)) kx += 1.0D;
            if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_D)) kx -= 1.0D;
            if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_W)) ky += 1.0D;
            if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_S)) ky -= 1.0D;
            if (kx != 0.0D || ky != 0.0D) {
                double norm = (kx != 0.0D && ky != 0.0D) ? 0.70710678D : 1.0D;
                camera.panKeyboard(kx * 340.0D * norm, ky * 340.0D * norm, rawDt);
            }
        }
        camera.step(rawDt, reduced);
        if (SkyllaClientConfig.rememberCamera()) {
            sessionCamX = camera.x();
            sessionCamY = camera.y();
            sessionCamZoom = camera.zoom();
            sessionCameraValid = true;
        }
        int pct = (int) Math.round(camera.zoom() * 100.0D);
        if (zoomResetButton != null && pct != lastZoomPercent) {
            lastZoomPercent = pct;
            zoomResetButton.setMessage(Component.literal(pct + "%"));
        }
    }

    private void renderCanvas(final GuiGraphics g, final int mouseX, final int mouseY) {
        if (viewport.isEmpty()) {
            return;
        }
        stepCameraOnRenderClock();
        boolean reduced = SkyllaClientConfig.reducedMotion();
        double timeSec = UiClock.timeSecDouble();
        double dt = UiClock.dt();
        double vpCx = viewport.centerX();
        double vpCy = viewport.centerY();
        double zoom = camera.zoom();
        double worldMinX = camera.screenToWorldX(viewport.x(), vpCx);
        double worldMaxX = camera.screenToWorldX(viewport.right(), vpCx);
        double worldMinY = camera.screenToWorldY(viewport.y(), vpCy);
        double worldMaxY = camera.screenToWorldY(viewport.bottom(), vpCy);

        // Gather visible nodes & advance their springs ONCE per frame.
        collectVisibleNodes(vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec, reduced, dt);

        boolean fx = SkyllaClientConfig.atmosphereFx();
        // Deep-space floor honors adjustable menu opacity (live world can show through the constellation).
        GuiDraw.rect(g, viewport.x(), viewport.y(), viewport.right(), viewport.bottom(), RuneTheme.surface(RuneTheme.CANVAS_BG));
        GuiDraw.withScissor(g, viewport.x(), viewport.y(), viewport.right(), viewport.bottom(), () -> {
            if (fx) {
                // Pass A: deep-space eldritch nebula veils (1 draw call: additive nebula_veil)
                renderNebulaVeils(g, vpCx, vpCy, zoom, timeSec, reduced);
            }
            // Pass B: solid starfield lattice + LOD grid + tier orbit rings (1 draw call: SOLID)
            renderStarfield(g, vpCx, vpCy, zoom, timeSec, reduced);
            renderGridAndOrbits(g, vpCx, vpCy, zoom);
            // Pass C: ambient spoke glows (FX) + active/owned/hover node bloom (1 draw call: additive soft_glow)
            renderNodeGlows(g, vpCx, vpCy, zoom, timeSec, fx);
            if (fx) {
                // Pass D: Nexus counter-rotating rune halos & ley-line pulse waves behind edges (1 draw call: halo_rune)
                renderNexusBackHalos(g, vpCx, vpCy, zoom, timeSec, reduced);
                // Pass E: parallax star dust, star knots, and comet flows along owned/active edges (1 draw call: star_dust)
                renderDustAndComets(g, vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec, reduced);
            }
            // Pass F: miter-joined bezier edges + dark underlays (1 draw call: SOLID)
            renderEdges(g, vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec);
            // Pass G: octagonal medallion discs + Nexus sigil (2 draw calls: oct_disc, nexus_sigil)
            renderNodeDiscs(g);
            // Pass H: ALL rune & category icons from the single atlas (1 draw call: runes_atlas.png)
            renderNodeIcons(g);
            // Pass I: octagonal rarity rings (1 draw call: oct_ring)
            renderNodeRings(g, zoom);
            // Pass J: Mythical-V coronae (1 draw call: corona_spikes) + rune halos (1: halo_rune) + reticles (1: rune_reticle)
            renderCoronaeAndReticles(g, vpCx, vpCy, zoom, timeSec, reduced, fx);
            // Pass K: crisp vector accents — small rings, active arcs, match pulses, pips (1 draw call: SOLID)
            renderVectorAccents(g, vpCx, vpCy, zoom, timeSec, reduced);
            if (SkyllaClientConfig.treeVignette()) {
                // Pass L: cinematic edge vignette over world geometry, below labels (1 draw call: vignette)
                GuiDraw.sprite(g, RuneTheme.TEX_VIGNETTE, viewport.x(), viewport.y(), viewport.w(), viewport.h(),
                        128, 128, RuneTheme.withAlpha(0xFFFFFFFF, 175));
            }
            // Pass M: label backplates (SOLID) then ALL label strings consecutively (1–2 font draw calls)
            prepareLabels(vpCx, vpCy, zoom, worldMinX, worldMinY, worldMaxX, worldMaxY, timeSec);
            renderLabelBackplates(g);
            renderChromeBackplates(g, mouseX, mouseY);
            renderLabelText(g);
            renderChromeText(g);
        });

        GuiDraw.outline(g, viewport.x(), viewport.y(), viewport.w(), viewport.h(), RuneTheme.BORDER_MID);
        if (panDragging) {
            GuiDraw.outline(g, viewport.x(), viewport.y(), viewport.w(), viewport.h(),
                    RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, 150));
        }
    }

    private void collectVisibleNodes(
            final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY,
            final double timeSec, final boolean reduced, final double dt) {
        visCount = 0;
        RuneUiStateCache states = host.uiState();
        float zf = (float) zoom;
        for (SkillTreeNode node : graph.nodes()) {
            if (!node.intersectsViewport(minX, minY, maxX, maxY, 60.0D)) {
                continue;
            }
            boolean hovered = node.id().equals(hoveredNodeId);
            boolean selected = node.id().equals(selectedNodeId);
            boolean matched = matchSet.contains(node.id());
            boolean onMatchPath = matchPath.contains(node.id());
            boolean dimmed = filterActive && !matched && !(node.kind() != SkillTreeNode.Kind.RUNE && onMatchPath);

            UiAnimMath.Spring spring = nodeSprings.computeIfAbsent(node.id(), k -> new UiAnimMath.Spring(0.0F));
            float target = selected ? 1.0F : hovered ? 0.85F : 0.0F;
            float s = reduced ? target : spring.step(target, 15.0F, dt);

            int idx = visCount++;
            visNodes[idx] = node;
            visSx[idx] = (float) camera.worldToScreenX(node.x(), vpCx);
            visSy[idx] = (float) camera.worldToScreenY(node.y(), vpCy);
            visSr[idx] = node.radius() * zf;
            visScale[idx] = 1.0F + 0.09F * s;
            visPhase[idx] = AtmosphereMath.saltPhase(node.id().hashCode());

            int flags = (hovered ? F_HOVERED : 0) | (selected ? F_SELECTED : 0)
                    | (matched ? F_MATCHED : 0) | (dimmed ? F_DIMMED : 0);
            int accent = RuneTheme.opaque(node.accentColor());
            ResourceLocation icon = null;
            if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
                if (node.categoryId() != null && knownCategoryIcons.contains(node.categoryId())) {
                    icon = RuneTheme.categoryIcon(node.categoryId());
                }
            } else if (node.runeId() != null) {
                RuneDefinition def = RuneRegistry.get(node.runeId()).orElse(null);
                RuneUiStateCache.RuneVisual vis = states.get(node.runeId());
                if (def != null && vis != null) {
                    if (vis.active()) flags |= F_ACTIVE;
                    if (vis.owned()) flags |= F_OWNED;
                    if (vis.discovered()) flags |= F_REVEALED;
                    if (vis.disabled()) flags |= F_DISABLED;
                    if (def.rarity() == RuneRarity.MYTHICAL) flags |= F_MYTHICAL;
                    else if (def.rarity() == RuneRarity.RELIC) flags |= F_RELIC;
                    else if (def.rarity() == RuneRarity.TRANSCENDENT) flags |= F_TRANSCENDENT;
                    else if (def.rarity() == RuneRarity.ASCENDANT) flags |= F_ASCENDANT;
                    else if (def.rarity() == RuneRarity.SOVEREIGN) flags |= F_SOVEREIGN;
                    else if (def.rarity() == RuneRarity.ETERNAL) flags |= F_ETERNAL_TIER;
                    accent = vis.disabled() ? RuneTheme.STATUS_LOCKED
                            : vis.active() ? RuneTheme.STATUS_ACTIVE
                            : vis.owned() ? RuneTheme.opaque(def.accentColor())
                            : vis.discovered() ? RuneTheme.opaque(def.rarity().accentColor())
                            : RuneTheme.STATUS_LOCKED;
                    icon = vis.discovered() ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON;
                }
            }
            visFlags[idx] = flags;
            visAccent[idx] = accent;
            visIcons[idx] = icon;
        }
    }

    /** Pass A: two parallax planes of rotating, tinted eldritch nebula veils on a world lattice. */
    private void renderNebulaVeils(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double timeSec, final boolean reduced) {
        float dimFactor = filterActive ? 0.45F : 1.0F;
        for (int layer = 0; layer < 2; layer++) {
            float depth = AtmosphereMath.PARALLAX_DEPTHS[layer];
            double offX = AtmosphereMath.parallaxOffset(camera.x(), zoom, depth, vpCx);
            double offY = AtmosphereMath.parallaxOffset(camera.y(), zoom, depth, vpCy);
            float cellPx = (float) (AtmosphereMath.NEBULA_CELL * (0.45D + 0.55D * zoom));
            int c0 = AtmosphereMath.firstCell(viewport.x(), offX, AtmosphereMath.NEBULA_CELL);
            int c1 = AtmosphereMath.lastCell(viewport.right(), offX, AtmosphereMath.NEBULA_CELL, c0,
                    AtmosphereMath.latticeCellSpan(viewport.w(), cellPx, NEBULA_MAX_CELL_SPAN));
            int r0 = AtmosphereMath.firstCell(viewport.y(), offY, AtmosphereMath.NEBULA_CELL);
            int r1 = AtmosphereMath.lastCell(viewport.bottom(), offY, AtmosphereMath.NEBULA_CELL, r0,
                    AtmosphereMath.latticeCellSpan(viewport.h(), cellPx, NEBULA_MAX_CELL_SPAN));
            for (int cy = r0; cy <= r1; cy++) {
                for (int cx = c0; cx <= c1; cx++) {
                    float ux = StarfieldMath.unit(cx, cy, 911L + layer * 37L);
                    float uy = StarfieldMath.unit(cx, cy, 577L + layer * 53L);
                    float driftPhase = StarfieldMath.unit(cx, cy, 233L) * 6.2831853F;
                    float sx = AtmosphereMath.nebulaCenter(cx, offX, ux,
                            reduced ? 0.0D : Math.cos(timeSec * 0.03D + driftPhase), 24.0F);
                    float sy = AtmosphereMath.nebulaCenter(cy, offY, uy,
                            reduced ? 0.0D : Math.sin(timeSec * 0.025D + driftPhase), 24.0F);
                    float diameter = cellPx * (1.15F + 0.55F * StarfieldMath.unit(cx, cy, 419L));
                    if (sx + diameter * 0.5F < viewport.x() || sx - diameter * 0.5F > viewport.right()
                            || sy + diameter * 0.5F < viewport.y() || sy - diameter * 0.5F > viewport.bottom()) {
                        continue;
                    }
                    int rgb = AtmosphereMath.nebulaColor(cx, cy, 71L + layer * 13L);
                    float breath = reduced ? 0.6F : AtmosphereMath.breath(timeSec, 0.18D + 0.07D * layer, driftPhase);
                    int alpha = Math.round((layer == 0 ? 46 : 30) * (0.7F + 0.3F * breath) * dimFactor);
                    double angle = reduced ? driftPhase : AtmosphereMath.wrappedAngle(timeSec, layer == 0 ? 0.018D : -0.026D, driftPhase);
                    GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_NEBULA_VEIL, sx, sy, diameter, angle,
                            RuneTheme.withAlpha(rgb, alpha));
                }
            }
        }
    }

    /** Pass B1: crisp background star lattice at two parallax depths, sub-pixel twinkle, zero allocations. */
    private void renderStarfield(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double timeSec, final boolean reduced) {
        for (int layer = 0; layer < 2; layer++) {
            int cell = STAR_CELL_SIZES[layer];
            float depth = AtmosphereMath.PARALLAX_DEPTHS[layer + 1];
            double offsetX = AtmosphereMath.parallaxOffset(camera.x(), zoom, depth, vpCx);
            double offsetY = AtmosphereMath.parallaxOffset(camera.y(), zoom, depth, vpCy);
            int baseCellX = AtmosphereMath.firstCell(viewport.x(), offsetX, cell);
            int baseCellY = AtmosphereMath.firstCell(viewport.y(), offsetY, cell);
            int cols = Math.min(40, viewport.w() / cell + 2);
            int rows = Math.min(40, viewport.h() / cell + 2);
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int cx = baseCellX + c;
                    int cy = baseCellY + r;
                    float u1 = StarfieldMath.unit(cx, cy, 101L + layer);
                    float u2 = StarfieldMath.unit(cx, cy, 707L + layer);
                    float sx = (float) (offsetX + (cx * (double) cell) + u1 * (cell - 6));
                    float sy = (float) (offsetY + (cy * (double) cell) + u2 * (cell - 6));
                    if (sx < viewport.x() || sx >= viewport.right() || sy < viewport.y() || sy >= viewport.bottom()) {
                        continue;
                    }
                    float bright = StarfieldMath.unit(cx, cy, 313L + layer);
                    float twinkle = reduced ? 1.0F
                            : 0.72F + 0.28F * GuiDraw.fastSin(timeSec * (0.8F + bright * 1.4F) + bright * 12.0F);
                    int alpha = (int) (STAR_ALPHAS[layer] * (0.35F + 0.65F * bright) * twinkle);
                    int tint = bright > 0.86F ? 0xFFE6D8FF : bright > 0.72F ? 0xFFBFD8FF : 0xFFCFC8E0;
                    float size = bright > 0.9F && layer == 1 ? 1.6F : 1.0F;
                    GuiDraw.rect(g, sx, sy, sx + size, sy + size, RuneTheme.withAlpha(tint, alpha));
                }
            }
        }
    }

    /** Pass B2: sub-pixel LOD grid + concentric tier orbit rings around the Nexus. */
    private void renderGridAndOrbits(final GuiGraphics g, final double vpCx, final double vpCy, final double zoom) {
        int minor = StarfieldMath.minorGridStep(zoom);
        int major = StarfieldMath.majorGridStep(zoom);
        double minorPx = minor * zoom;
        // Fade minor grid smoothly at far zoom so panning never pops or moirés.
        float lodFade = Mth.clamp((float) ((minorPx - 7.0D) / 9.0D), 0.0F, 1.0F);
        double startWX = camera.screenToWorldX(viewport.x(), vpCx);
        double endWX = camera.screenToWorldX(viewport.right(), vpCx);
        double startWY = camera.screenToWorldY(viewport.y(), vpCy);
        double endWY = camera.screenToWorldY(viewport.bottom(), vpCy);
        int i0 = (int) Math.floor(startWX / minor);
        int i1 = Math.min(i0 + 256, (int) Math.ceil(endWX / minor));
        int j0 = (int) Math.floor(startWY / minor);
        int j1 = Math.min(j0 + 256, (int) Math.ceil(endWY / minor));
        for (int i = i0; i <= i1; i++) {
            boolean isMajor = (i * minor) % major == 0;
            if (!isMajor && lodFade <= 0.01F) {
                continue;
            }
            float sx = (float) camera.worldToScreenX(i * (double) minor, vpCx);
            int color = i == 0 ? RuneTheme.GRID_AXIS
                    : isMajor ? RuneTheme.GRID_MAJOR : RuneTheme.scaleAlpha(RuneTheme.GRID_MINOR, lodFade);
            GuiDraw.rect(g, sx, viewport.y(), sx + 1.0F, viewport.bottom(), color);
        }
        for (int j = j0; j <= j1; j++) {
            boolean isMajor = (j * minor) % major == 0;
            if (!isMajor && lodFade <= 0.01F) {
                continue;
            }
            float sy = (float) camera.worldToScreenY(j * (double) minor, vpCy);
            int color = j == 0 ? RuneTheme.GRID_AXIS
                    : isMajor ? RuneTheme.GRID_MAJOR : RuneTheme.scaleAlpha(RuneTheme.GRID_MINOR, lodFade);
            GuiDraw.rect(g, viewport.x(), sy, viewport.right(), sy + 1.0F, color);
        }

        float nx = (float) camera.worldToScreenX(0.0D, vpCx);
        float ny = (float) camera.worldToScreenY(0.0D, vpCy);
        if (zoom >= 0.10D) {
            int ringCount = 2 + RuneLevelSpec.MAX_LEVEL;
            for (int k = 0; k < ringCount; k++) {
                double r = k == 0 ? SkillTreeGraph.HUB_RADIUS
                        : OrganicTreeLayout.tierRadius(k - 1, SkillTreeGraph.FIRST_RUNE_RADIUS,
                                SkillTreeGraph.RUNE_RADIUS_STEP, 0.0D);
                float sr = (float) (r * zoom);
                if (sr < 14.0F || sr > 8000.0F) {
                    continue;
                }
                int segs = Math.max(24, Math.min(63, (int) (Math.PI * 2.0D * sr / 26.0D)));
                int ringColor = switch (k) {
                    case 8 -> 0x2E9BF6FF; // Transcendent VII firmament
                    case 7 -> 0x2CFF8A5C; // Relic VI bough shell
                    case 6 -> 0x2AF45B9A; // Mythical V crown
                    default -> k == 0 ? 0x28A97BFF : 0x1E4A3D68;
                };
                if (filterActive) {
                    ringColor = RuneTheme.scaleAlpha(ringColor, 0.5F);
                }
                GuiDraw.arc(g, nx, ny, sr, 0.0D, Math.PI * 2.0D, segs, 1.0F, ringColor);
            }
        }
    }

    /** Pass C: soft radial glows (FX category veils + always-on Nexus aura & active/owned/hover/match bloom). */
    private void renderNodeGlows(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double timeSec, final boolean fx) {
        if (fx) {
            for (SkillTreeNode hub : graph.nodes()) {
                if (hub.kind() != SkillTreeNode.Kind.CATEGORY) {
                    continue;
                }
                float sx = (float) camera.worldToScreenX(hub.x(), vpCx);
                float sy = (float) camera.worldToScreenY(hub.y(), vpCy);
                float diameter = (float) (620.0D * zoom);
                if (!AtmosphereMath.glowIntersectsRect(sx, sy, diameter, false,
                        viewport.x(), viewport.y(), viewport.right(), viewport.bottom())) {
                    continue;
                }
                boolean dim = filterActive && !matchPath.contains(hub.id());
                GuiDraw.softGlowAdditive(g, sx, sy, diameter,
                        RuneTheme.withAlpha(hub.accentColor(), dim ? 10 : 26));
            }
        }

        for (int i = 0; i < visCount; i++) {
            SkillTreeNode node = visNodes[i];
            int flags = visFlags[i];
            boolean dimmed = (flags & F_DIMMED) != 0;
            boolean active = (flags & F_ACTIVE) != 0;
            boolean owned = (flags & F_OWNED) != 0;
            boolean hovSel = (flags & (F_HOVERED | F_SELECTED)) != 0;
            float sr = visSr[i];
            float sx = visSx[i];
            float sy = visSy[i];
            float pulse = (float) AtmosphereMath.breath(timeSec, 2.4D, visPhase[i]);
            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                GuiDraw.softGlowAdditive(g, sx, sy, sr * (4.2F + 0.5F * visScale[i]),
                        RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, dimmed ? 28 : 62 + Math.round(28 * pulse)));
                continue;
            }
            if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
                int a = dimmed ? 16 : hovSel ? 80 : 44;
                GuiDraw.softGlowAdditive(g, sx, sy, sr * 3.3F * visScale[i], RuneTheme.withAlpha(visAccent[i], a));
                continue;
            }
            if (dimmed) {
                continue;
            }
            boolean matchedFilter = filterActive && (flags & F_MATCHED) != 0;
            if (active || hovSel || matchedFilter) {
                int glowAlpha = active ? 90 + Math.round(35 * pulse)
                        : matchedFilter ? 80 + Math.round(45 * pulse)
                        : Math.round(70 + 45 * (visScale[i] - 1.0F) / 0.09F);
                int rgb = matchedFilter && !active ? RuneTheme.ACCENT_PURPLE : visAccent[i];
                GuiDraw.softGlowAdditive(g, sx, sy, sr * 3.5F * visScale[i], RuneTheme.withAlpha(rgb, glowAlpha));
            } else if (owned) {
                float mult = (flags & F_APEX) != 0 ? 3.9F
                        : (flags & F_TRANSCENDENT) != 0 ? 3.6F : (flags & F_RELIC) != 0 ? 3.2F : 2.8F;
                int a = (flags & F_APEX) != 0 ? 70 : (flags & F_TRANSCENDENT) != 0 ? 62 : (flags & F_RELIC) != 0 ? 50 : 38;
                GuiDraw.softGlowAdditive(g, sx, sy, sr * mult, RuneTheme.withAlpha(visAccent[i], a));
            } else if ((flags & F_ASCENDED_OR_APEX) != 0 && (flags & F_REVEALED) != 0 && sr >= 1.6F) {
                int rgb = (flags & F_ETERNAL_TIER) != 0 ? RuneTheme.ACCENT_ETERNAL
                        : (flags & F_SOVEREIGN) != 0 ? RuneTheme.ACCENT_SOVEREIGN
                        : (flags & F_ASCENDANT) != 0 ? RuneTheme.ACCENT_ASCENDANT
                        : (flags & F_TRANSCENDENT) != 0 ? RuneTheme.ACCENT_TRANSCENDENT : RuneTheme.ACCENT_RELIC;
                GuiDraw.softGlowAdditive(g, sx, sy, sr * 3.2F, RuneTheme.withAlpha(rgb, 26 + Math.round(14 * pulse)));
            }
        }
    }

    /** Pass D: twin counter-rotating Nexus rune halos + expanding ley-line pulse waves across the tiers. */
    private void renderNexusBackHalos(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double timeSec, final boolean reduced) {
        float nx = (float) camera.worldToScreenX(0.0D, vpCx);
        float ny = (float) camera.worldToScreenY(0.0D, vpCy);
        SkillTreeNode nexus = graph.node(SkillTreeGraph.NEXUS_ID).orElse(null);
        if (nexus == null) {
            return;
        }
        float nr = (float) (nexus.radius() * zoom);
        float dim = filterActive ? 0.5F : 1.0F;
        if (nr >= 4.0F) {
            float d1 = nr * 3.6F;
            if (AtmosphereMath.glowIntersectsRect(nx, ny, d1, true,
                    viewport.x(), viewport.y(), viewport.right(), viewport.bottom())) {
                double a1 = reduced ? 0.0D : AtmosphereMath.wrappedAngle(timeSec, 0.11D, 0.0D);
                GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_HALO_RUNE, nx, ny, d1, a1,
                        RuneTheme.withAlphaF(RuneTheme.ACCENT_PURPLE, 0.42F * dim));
            }
            float d2 = nr * 4.7F;
            if (AtmosphereMath.glowIntersectsRect(nx, ny, d2, true,
                    viewport.x(), viewport.y(), viewport.right(), viewport.bottom())) {
                double a2 = reduced ? Math.PI / 8.0D : AtmosphereMath.wrappedAngle(timeSec, -0.07D, Math.PI / 8.0D);
                GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_HALO_RUNE, nx, ny, d2, a2,
                        RuneTheme.withAlphaF(0xFFC89DFF, 0.22F * dim));
            }
        }
        if (reduced || filterActive || zoom < 0.12D) {
            return;
        }
        float outerWorld = (float) (SkillTreeGraph.FIRST_RUNE_RADIUS
                + (RuneLevelSpec.MAX_LEVEL - 1) * SkillTreeGraph.RUNE_RADIUS_STEP + 90.0D);
        for (int w = 0; w < 2; w++) {
            float frac = AtmosphereMath.pulseWaveFraction(timeSec, 8.5D, w * 0.5D);
            float env = AtmosphereMath.pulseWaveAlpha(frac);
            if (env <= 0.01F) {
                continue;
            }
            float worldR = AtmosphereMath.pulseWaveRadius(frac, (float) (SkillTreeGraph.HUB_RADIUS * 0.55D), outerWorld);
            float screenR = (float) (worldR * zoom);
            if (screenR < 8.0F || screenR > 5000.0F) {
                continue;
            }
            float waveD = screenR * 2.0F;
            if (!AtmosphereMath.glowIntersectsRect(nx, ny, waveD, true,
                    viewport.x(), viewport.y(), viewport.right(), viewport.bottom())) {
                continue;
            }
            // Thin luminous octagonal ley-line wave drawn via rotated halo ring at low opacity.
            GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_HALO_RUNE, nx, ny, waveD,
                    AtmosphereMath.wrappedAngle(timeSec, 0.04D, w),
                    RuneTheme.withAlphaF(0xFF9E7BFF, 0.13F * env));
        }
    }

    /** Pass E: parallax foreground dust motes, decorative star knots, and comet trails on energized edges. */
    private void renderDustAndComets(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY,
            final double timeSec, final boolean reduced) {
        // Foreground parallax dust motes (depth 0.72).
        int cell = AtmosphereMath.DUST_CELL;
        float depth = AtmosphereMath.PARALLAX_DEPTHS[3];
        double offX = AtmosphereMath.parallaxOffset(camera.x(), zoom, depth, vpCx);
        double offY = AtmosphereMath.parallaxOffset(camera.y(), zoom, depth, vpCy);
        int c0 = AtmosphereMath.firstCell(viewport.x(), offX, cell);
        int c1 = AtmosphereMath.lastCell(viewport.right(), offX, cell, c0, 32);
        int r0 = AtmosphereMath.firstCell(viewport.y(), offY, cell);
        int r1 = AtmosphereMath.lastCell(viewport.bottom(), offY, cell, r0, 32);
        float dustScale = filterActive ? 0.5F : 1.0F;
        for (int cy = r0; cy <= r1; cy++) {
            for (int cx = c0; cx <= c1; cx++) {
                float ux = StarfieldMath.unit(cx, cy, 1319L);
                float uy = StarfieldMath.unit(cx, cy, 1723L);
                if (ux < 0.35F) {
                    continue;
                }
                float driftY = reduced ? 0.0F : (float) ((timeSec * (3.0D + uy * 4.0D)) % cell);
                float sx = (float) (offX + cx * (double) cell + uy * (cell - 8));
                float sy = (float) (offY + cy * (double) cell + ((ux * (cell - 8) - driftY) % cell + cell) % cell);
                if (sx < viewport.x() || sx >= viewport.right() || sy < viewport.y() || sy >= viewport.bottom()) {
                    continue;
                }
                float tw = reduced ? 0.7F : 0.45F + 0.55F * GuiDraw.fastSin(timeSec * (0.9D + ux) + uy * 9.0D);
                float size = 4.0F + ux * 4.0F;
                int tint = uy > 0.7F ? 0xFFD9C8FF : 0xFFBFD4FF;
                GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_STAR_DUST, sx, sy, size,
                        reduced ? 0.0D : timeSec * 0.15D + ux * 6.0D,
                        RuneTheme.withAlphaF(tint, 0.55F * tw * dustScale));
            }
        }

        // Decorative star knots along branches.
        for (SkillTreeGraph.StarKnot knot : graph.starKnots()) {
            if (!knot.intersectsViewport(minX, minY, maxX, maxY)) {
                continue;
            }
            float sx = (float) camera.worldToScreenX(knot.x(), vpCx);
            float sy = (float) camera.worldToScreenY(knot.y(), vpCy);
            float size = Math.max(4.5F, Math.min(9.5F, (knot.ascension() ? 7.5F : 6.0F) * (float) zoom));
            int alpha = filterActive ? 40 : knot.ascension() ? 145 : 185;
            GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_STAR_DUST, sx, sy, size,
                    reduced ? 0.0D : timeSec * 0.25D,
                    RuneTheme.withAlpha(knot.accentColor(), alpha));
        }

        // Comet streams with tapered 4-sample tails along owned/active edges.
        if (reduced || zoom < 0.28D) {
            return;
        }
        List<SkillTreeEdge> edges = graph.edges();
        float zf = (float) zoom;
        for (int i = 0; i < edges.size() && i < edgeFlowing.length; i++) {
            if (!edgeFlowing[i] || edgeDimmed[i]) {
                continue;
            }
            SkillTreeEdge edge = edges.get(i);
            if (!edge.intersectsViewport(minX, minY, maxX, maxY, 20.0D)) {
                continue;
            }
            double phase = (i % 7) * 0.143D;
            double speed = edgeOnPath[i] ? 0.46D : 0.30D;
            double headT = AtmosphereMath.cometHeadT(timeSec, speed, phase);
            float env = AtmosphereMath.cometEnvelope(headT);
            if (env <= 0.01F) {
                continue;
            }
            int rgb = edgeFlowColors[i];
            for (int k = 3; k >= 0; k--) {
                double t = AtmosphereMath.cometTailT(headT, k, 4, 0.085D);
                float px = (float) camera.worldToScreenX(edge.pointX(t), vpCx);
                float py = (float) camera.worldToScreenY(edge.pointY(t), vpCy);
                if (px < viewport.x() - 8 || px > viewport.right() + 8
                        || py < viewport.y() - 8 || py > viewport.bottom() + 8) {
                    continue;
                }
                float fade = (4 - k) / 4.0F;
                float size = Math.max(3.5F, Math.min(10.0F, 7.5F * zf)) * (0.45F + 0.55F * fade);
                int a = Math.round((k == 0 ? 235 : 130) * fade * env);
                int col = k == 0 ? RuneTheme.withAlpha(RuneTheme.mixRgb(rgb, 0xFFFFFF, 0.45F), a)
                        : RuneTheme.withAlpha(rgb, a);
                GuiDraw.glowAdditive(g, RuneTheme.TEX_STAR_DUST, px, py, size, col);
            }
        }
    }

    /** Pass F: all bezier edges (underlay + colored stroke) in ONE SOLID batch. */
    private void renderEdges(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY, final double timeSec) {
        float zf = (float) zoom;
        List<SkillTreeEdge> edges = graph.edges();
        // First emit all dark underlays for thick edges so overlapping branches never shadow later strokes.
        for (int i = 0; i < edges.size() && i < edgeColors.length; i++) {
            SkillTreeEdge edge = edges.get(i);
            if (!edge.intersectsViewport(minX, minY, maxX, maxY, 20.0D)) {
                continue;
            }
            boolean dashed = edge.style() == SkillTreeEdge.Style.ASCENSION
                    || edge.style() == SkillTreeEdge.Style.CONVERGENCE
                    || (!edgeFlowing[i] && (baseEdgeColors[i] & 0xFFFFFF) == (RuneTheme.STATUS_LOCKED & 0xFFFFFF));
            float thick = Math.max(1.0F, Math.min(3.2F,
                    (edgeFlowing[i] ? 2.1F : edgeOnPath[i] ? 2.0F : 1.35F) * zf));
            if (thick > 1.5F && !dashed) {
                float x0 = (float) camera.worldToScreenX(edge.x0(), vpCx);
                float y0 = (float) camera.worldToScreenY(edge.y0(), vpCy);
                float cx = (float) camera.worldToScreenX(edge.ctrlX(), vpCx);
                float cy = (float) camera.worldToScreenY(edge.ctrlY(), vpCy);
                float x1 = (float) camera.worldToScreenX(edge.x1(), vpCx);
                float y1 = (float) camera.worldToScreenY(edge.y1(), vpCy);
                GuiDraw.bezier(g, x0, y0, cx, cy, x1, y1, thick + 2.0F,
                        RuneTheme.withAlpha(RuneTheme.BORDER_DARK, edgeDimmed[i] ? 50 : 170), false, 0.0F);
            }
        }
        for (int i = 0; i < edges.size() && i < edgeColors.length; i++) {
            SkillTreeEdge edge = edges.get(i);
            if (!edge.intersectsViewport(minX, minY, maxX, maxY, 20.0D)) {
                continue;
            }
            boolean dashed = edge.style() == SkillTreeEdge.Style.ASCENSION
                    || edge.style() == SkillTreeEdge.Style.CONVERGENCE
                    || (!edgeFlowing[i] && (baseEdgeColors[i] & 0xFFFFFF) == (RuneTheme.STATUS_LOCKED & 0xFFFFFF));
            float thick = Math.max(1.0F, Math.min(3.2F,
                    (edgeFlowing[i] ? 2.1F : edgeOnPath[i] ? 2.0F : 1.35F) * zf));
            float x0 = (float) camera.worldToScreenX(edge.x0(), vpCx);
            float y0 = (float) camera.worldToScreenY(edge.y0(), vpCy);
            float cx = (float) camera.worldToScreenX(edge.ctrlX(), vpCx);
            float cy = (float) camera.worldToScreenY(edge.ctrlY(), vpCy);
            float x1 = (float) camera.worldToScreenX(edge.x1(), vpCx);
            float y1 = (float) camera.worldToScreenY(edge.y1(), vpCy);
            float dashPhase = SkyllaClientConfig.reducedMotion() ? 0.0F : (float) (timeSec * 6.0D);
            GuiDraw.bezier(g, x0, y0, cx, cy, x1, y1, thick, edgeColors[i], dashed, dashPhase);
        }
    }

    /** Pass G: all octagonal medallion discs in one batch, then the pre-colored Nexus sigil. */
    private void renderNodeDiscs(final GuiGraphics g) {
        for (int i = 0; i < visCount; i++) {
            SkillTreeNode node = visNodes[i];
            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                continue;
            }
            if (node.kind() == SkillTreeNode.Kind.RUNE && visSr[i] < SPRITE_LOD_MIN_RADIUS
                    && (visFlags[i] & (F_HOVERED | F_SELECTED)) == 0) {
                continue;
            }
            boolean dimmed = (visFlags[i] & F_DIMMED) != 0;
            float d = visSr[i] * 2.02F * visScale[i];
            int base = node.kind() == SkillTreeNode.Kind.CATEGORY ? 0xF0171324 : 0xEC15111F;
            if (dimmed) {
                base = 0xF00C0A14;
            } else if ((visFlags[i] & F_ACTIVE) != 0) {
                base = 0xF01A1C24;
            }
            GuiDraw.glow(g, RuneTheme.TEX_OCT_DISC, 64, visSx[i], visSy[i], d, base);
        }
        for (int i = 0; i < visCount; i++) {
            if (visNodes[i].kind() == SkillTreeNode.Kind.NEXUS) {
                float d = visSr[i] * 2.12F * visScale[i];
                int tint = (visFlags[i] & F_DIMMED) != 0 ? 0xFF8A8098 : 0xFFFFFFFF;
                GuiDraw.glow(g, RuneTheme.TEX_NEXUS_SIGIL, 64, visSx[i], visSy[i], d, tint);
            }
        }
    }

    /** Pass H: every rune & category icon drawn from runes_atlas.png in ONE contiguous buffer run. */
    private void renderNodeIcons(final GuiGraphics g) {
        for (int i = 0; i < visCount; i++) {
            ResourceLocation icon = visIcons[i];
            if (icon == null) {
                if (visNodes[i].kind() == SkillTreeNode.Kind.CATEGORY && visSr[i] >= 4.0F) {
                    // Fallback rune sigil for addon categories without an emblem.
                    GuiDraw.glow(g, RuneTheme.TEX_NEXUS_SIGIL, 64, visSx[i], visSy[i],
                            visSr[i] * 1.1F, RuneTheme.withAlpha(visAccent[i], 220));
                }
                continue;
            }
            int flags = visFlags[i];
            float sr = visSr[i];
            if (visNodes[i].kind() == SkillTreeNode.Kind.CATEGORY && sr < 5.0F) {
                continue;
            }
            if (visNodes[i].kind() == SkillTreeNode.Kind.RUNE && sr < SPRITE_LOD_MIN_RADIUS
                    && (flags & (F_HOVERED | F_SELECTED)) == 0) {
                continue;
            }
            float iconSize = visNodes[i].kind() == SkillTreeNode.Kind.CATEGORY
                    ? Math.max(7.0F, sr * 1.35F * visScale[i])
                    : Math.max(2.5F, (visNodes[i].radius() * 2.0F - 5.0F) * (sr / visNodes[i].radius()) * visScale[i]);
            int tint;
            if ((flags & F_DIMMED) != 0) {
                tint = 0x7A6A627A;
            } else if ((flags & F_DISABLED) != 0) {
                tint = 0x90706878;
            } else if ((flags & F_REVEALED) == 0 && visNodes[i].kind() == SkillTreeNode.Kind.RUNE) {
                tint = 0xAA8E84A4;
            } else {
                tint = 0xFFFFFFFF;
            }
            RuneIconAtlas.drawTinted(g, icon, visSx[i] - iconSize * 0.5F, visSy[i] - iconSize * 0.5F, iconSize, tint);
        }
    }

    /** Pass I: textured rarity octagon rings (above icon threshold); tiny rings use vector pass K. */
    private void renderNodeRings(final GuiGraphics g, final double zoom) {
        for (int i = 0; i < visCount; i++) {
            SkillTreeNode node = visNodes[i];
            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                continue;
            }
            float r = visSr[i] * visScale[i];
            if (r < 7.0F) {
                continue;
            }
            int flags = visFlags[i];
            int accent = visAccent[i];
            int ringColor = (flags & F_DIMMED) != 0 ? RuneTheme.withAlpha(accent, 85)
                    : (flags & (F_HOVERED | F_SELECTED)) != 0 && node.kind() == SkillTreeNode.Kind.CATEGORY
                    ? RuneTheme.TEXT_PRIMARY : accent;
            ResourceLocation ringTex = (flags & F_ASCENDED) != 0
                    ? RuneTheme.TEX_RING_KEYSTONE : RuneTheme.TEX_OCT_RING;
            GuiDraw.glow(g, ringTex, 64, visSx[i], visSy[i], r * 2.02F, ringColor);
        }
    }

    /** Pass J: Mythical-V spike coronae, rune-band halos, selection shockwave, and hover/select reticles. */
    private void renderCoronaeAndReticles(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double timeSec, final boolean reduced, final boolean fx) {
        if (fx) {
        // J1: rarity coronae (Nexus heart + revealed Mythical V / Relic VI / Transcendent VII keystones).
        for (int i = 0; i < visCount; i++) {
            int flags = visFlags[i];
            float sr = visSr[i] * visScale[i];
            if (visNodes[i].kind() == SkillTreeNode.Kind.NEXUS) {
                if (sr >= 8.0F && (flags & F_DIMMED) == 0) {
                    double ang = reduced ? 0.0D : AtmosphereMath.wrappedAngle(timeSec, -0.16D, 0.0D);
                    GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_CORONA_SPIKES, visSx[i], visSy[i],
                            sr * 3.0F, ang, RuneTheme.withAlpha(0xFFD8B4FF, 130));
                }
                continue;
            }
            int crownMask = flags & (F_MYTHICAL | F_ASCENDED_OR_APEX);
            // Coronae belong to REVEALED keystones (matching J2 & icon reveal); undiscovered ??? nodes stay veiled.
            if (crownMask == 0 || (flags & F_DIMMED) != 0 || (flags & F_REVEALED) == 0) {
                continue;
            }
            float minSr = (flags & F_APEX) != 0 ? 1.9F
                    : (flags & F_TRANSCENDENT) != 0 ? 3.0F : (flags & F_RELIC) != 0 ? 4.0F : 6.5F;
            if (sr < minSr) {
                continue;
            }
            boolean energized = (flags & (F_OWNED | F_ACTIVE | F_HOVERED | F_SELECTED)) != 0;
            float pulse = (float) AtmosphereMath.breath(timeSec, 1.9D, visPhase[i]);
            ResourceLocation tex;
            double speed;
            int restColor;
            int restAlpha;
            float scale;
            if ((flags & F_APEX) != 0) {
                tex = RuneTheme.TEX_CORONA_APEX;
                speed = (flags & F_ETERNAL_TIER) != 0 ? -0.09D : (flags & F_SOVEREIGN) != 0 ? 0.11D : 0.15D;
                restColor = (flags & F_ETERNAL_TIER) != 0 ? RuneTheme.ACCENT_ETERNAL
                        : (flags & F_SOVEREIGN) != 0 ? RuneTheme.ACCENT_SOVEREIGN : RuneTheme.ACCENT_ASCENDANT;
                restAlpha = 120;
                scale = 2.95F;
            } else if ((flags & F_TRANSCENDENT) != 0) {
                tex = RuneTheme.TEX_CORONA_TRANSCENDENT;
                speed = -0.12D;
                restColor = RuneTheme.ACCENT_TRANSCENDENT;
                restAlpha = 105;
                scale = 2.85F;
            } else if ((flags & F_RELIC) != 0) {
                tex = RuneTheme.TEX_CORONA_RELIC;
                speed = 0.18D;
                restColor = RuneTheme.ACCENT_RELIC;
                restAlpha = 95;
                scale = 2.80F;
            } else {
                tex = RuneTheme.TEX_CORONA_SPIKES;
                speed = 0.22D;
                restColor = RuneTheme.ACCENT_MYTHICAL;
                restAlpha = 90;
                scale = 2.75F;
            }
            double ang = reduced ? visPhase[i] : AtmosphereMath.wrappedAngle(timeSec, speed, visPhase[i]);
            int alpha = energized ? restAlpha + 70 + Math.round(50 * pulse)
                    : restAlpha + Math.round(30 * pulse);
            int tint = (flags & F_ACTIVE) != 0 ? RuneTheme.STATUS_ACTIVE : restColor;
            GuiDraw.rotatedGlowAdditive(g, tex, visSx[i], visSy[i],
                    sr * (scale + 0.10F * pulse), ang, RuneTheme.withAlpha(tint, Math.min(245, alpha)));
        }

        // J2: halo_rune bands around energized keystones (V Mythical … X Eternal) & focused hubs.
        for (int i = 0; i < visCount; i++) {
            int flags = visFlags[i];
            if ((flags & F_DIMMED) != 0) {
                continue;
            }
            float sr = visSr[i] * visScale[i];
            SkillTreeNode.Kind kind = visNodes[i].kind();
            int crownMask = flags & (F_MYTHICAL | F_ASCENDED_OR_APEX);
            boolean mythFocus = kind == SkillTreeNode.Kind.RUNE && crownMask != 0
                    && (flags & (F_ACTIVE | F_HOVERED | F_SELECTED)) != 0 && (flags & F_REVEALED) != 0 && sr >= 6.0F;
            boolean catFocus = kind == SkillTreeNode.Kind.CATEGORY && (flags & (F_HOVERED | F_SELECTED)) != 0 && sr >= 8.0F;
            if (!mythFocus && !catFocus) {
                continue;
            }
            double ang = reduced ? visPhase[i] : AtmosphereMath.wrappedAngle(timeSec, -0.14D, visPhase[i]);
            int crownColor = (flags & F_ETERNAL_TIER) != 0 ? RuneTheme.ACCENT_ETERNAL
                    : (flags & F_SOVEREIGN) != 0 ? RuneTheme.ACCENT_SOVEREIGN
                    : (flags & F_ASCENDANT) != 0 ? RuneTheme.ACCENT_ASCENDANT
                    : (flags & F_TRANSCENDENT) != 0 ? RuneTheme.ACCENT_TRANSCENDENT
                    : (flags & F_RELIC) != 0 ? RuneTheme.ACCENT_RELIC : RuneTheme.ACCENT_MYTHICAL;
            int col = RuneTheme.withAlpha(mythFocus ? crownColor : visAccent[i],
                    mythFocus ? ((flags & F_ASCENDED) != 0 ? 165 : 150) : 120);
            GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_HALO_RUNE, visSx[i], visSy[i], sr * 3.1F, ang, col);
        }

        // Selection shockwave: a rune-circle flash expanding outward on newly selected node.
        if (!reduced && pulseNodeId != null) {
            double age = timeSec - pulseStartSec;
            if (age >= 0.0D && age < 0.55D) {
                for (int i = 0; i < visCount; i++) {
                    if (visNodes[i].id().equals(pulseNodeId)) {
                        float t = (float) (age / 0.55D);
                        float ease = UiAnimMath.easeOutCubic(t);
                        float d = visSr[i] * (2.4F + 2.2F * ease);
                        GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_HALO_RUNE, visSx[i], visSy[i], d,
                            AtmosphereMath.wrappedAngle(timeSec, 0.5D, 0.0D),
                            RuneTheme.withAlphaF(visAccent[i], 0.85F * (1.0F - t)));
                        break;
                    }
                }
            }
        }

        }

        // J3: targeting reticles on hovered & selected nodes (spring-snapped brackets — always drawn).
        for (int i = 0; i < visCount; i++) {
            int flags = visFlags[i];
            if ((flags & (F_HOVERED | F_SELECTED)) == 0) {
                continue;
            }
            boolean selected = (flags & F_SELECTED) != 0;
            float sr = visSr[i];
            if (sr < 3.0F) {
                continue;
            }
            float springT = (visScale[i] - 1.0F) / 0.09F; // 0 at rest -> 0.85 hover -> 1.0 selected
            float spread = (1.0F - springT) * 4.0F;
            float d = sr * 2.35F + spread + (selected ? 3.0F : 0.0F);
            double ang = !reduced && selected ? AtmosphereMath.wrappedAngle(timeSec, 0.35D, 0.0D) * 0.25D : 0.0D;
            int col = selected ? RuneTheme.TEXT_PRIMARY : RuneTheme.mixRgb(visAccent[i], RuneTheme.TEXT_PRIMARY, 0.5F);
            GuiDraw.rotatedGlowAdditive(g, RuneTheme.TEX_RUNE_RETICLE, visSx[i], visSy[i], d, ang,
                    RuneTheme.withAlpha(col, selected ? 235 : 190));
        }
    }

    /** Pass K: crisp SOLID vector accents (tiny rings, active orbital arcs, match pulses, owned/active pips). */
    private void renderVectorAccents(
            final GuiGraphics g, final double vpCx, final double vpCy, final double zoom,
            final double timeSec, final boolean reduced) {
        for (int i = 0; i < visCount; i++) {
            SkillTreeNode node = visNodes[i];
            int flags = visFlags[i];
            float sx = visSx[i];
            float sy = visSy[i];
            float sr = visSr[i] * visScale[i];
            boolean dimmed = (flags & F_DIMMED) != 0;
            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                if (!reduced && sr >= 10.0F && !dimmed) {
                    double rot = AtmosphereMath.wrappedAngle(timeSec, 0.25D, 0.0D);
                    for (int k = 0; k < 8; k++) {
                        double a0 = rot + k * Math.PI / 4.0D;
                        GuiDraw.arc(g, sx, sy, sr + 4.5F, a0, a0 + 0.42D, 3, 1.2F,
                                RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, 160));
                    }
                }
                continue;
            }
            if (node.kind() == SkillTreeNode.Kind.RUNE && sr < SPRITE_LOD_MIN_RADIUS
                    && (flags & (F_HOVERED | F_SELECTED)) == 0) {
                if (!dimmed) {
                    int starMask = flags & (F_MYTHICAL | F_ASCENDED | F_APEX | F_OWNED | F_ACTIVE);
                    float sz = (flags & (F_ASCENDED_OR_APEX | F_ACTIVE)) != 0 ? 3.0F : starMask != 0 ? 2.5F : 2.0F;
                    int col = (flags & (F_ACTIVE | F_OWNED)) != 0 ? visAccent[i]
                            : (flags & F_ETERNAL_TIER) != 0 ? RuneTheme.withAlpha(RuneTheme.ACCENT_ETERNAL, 230)
                            : (flags & F_SOVEREIGN) != 0 ? RuneTheme.withAlpha(RuneTheme.ACCENT_SOVEREIGN, 225)
                            : (flags & F_ASCENDANT) != 0 ? RuneTheme.withAlpha(RuneTheme.ACCENT_ASCENDANT, 220)
                            : (flags & F_TRANSCENDENT) != 0 ? RuneTheme.withAlpha(RuneTheme.ACCENT_TRANSCENDENT, 220)
                            : (flags & F_RELIC) != 0 ? RuneTheme.withAlpha(RuneTheme.ACCENT_RELIC, 205)
                            : (flags & F_MYTHICAL) != 0 ? RuneTheme.withAlpha(RuneTheme.ACCENT_MYTHICAL, 190)
                            : RuneTheme.withAlpha(visAccent[i], (flags & F_REVEALED) != 0 ? 185 : 135);
                    float half = sz * 0.5F;
                    GuiDraw.rect(g, sx - half, sy - half, sx + half, sy + half, col);
                }
                continue;
            }
            if (sr < 7.0F) {
                int ringColor = dimmed ? RuneTheme.withAlpha(visAccent[i], 85) : visAccent[i];
                GuiDraw.octagonOutline(g, sx, sy, Math.max(1.5F, sr), 1.0F, ringColor);
            }
            if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
                if ((flags & F_SELECTED) != 0) {
                    GuiDraw.octagonOutline(g, sx, sy, sr + 3.0F, 1.0F, RuneTheme.withAlpha(visAccent[i], 180));
                }
                continue;
            }

            if ((flags & F_ACTIVE) != 0 && !dimmed && sr >= 9.0F) {
                float orbitR = sr + 3.5F;
                if (reduced) {
                    GuiDraw.octagonOutline(g, sx, sy, orbitR, 1.0F, RuneTheme.withAlpha(RuneTheme.STATUS_ACTIVE, 160));
                } else {
                    double rot = AtmosphereMath.wrappedAngle(timeSec, 0.55D, visPhase[i]);
                    for (int k = 0; k < 4; k++) {
                        double a0 = rot + k * Math.PI / 2.0D;
                        GuiDraw.arc(g, sx, sy, orbitR, a0, a0 + 0.65D, 4, 1.2F,
                                RuneTheme.withAlpha(RuneTheme.STATUS_ACTIVE, 195));
                    }
                }
            }

            if (filterActive && (flags & F_MATCHED) != 0 && sr >= 8.0F) {
                float pulse = (float) AtmosphereMath.breath(timeSec, 2.6D, visPhase[i]);
                GuiDraw.octagonOutline(g, sx, sy, sr + 5.5F + pulse * 1.5F, 1.2F,
                        RuneTheme.withAlpha(RuneTheme.ACCENT_PURPLE, reduced ? 220 : 130 + Math.round(110 * pulse)));
            }

            // Crisp status pip at lower-right for owned/active runes.
            if (!dimmed && (flags & F_OWNED) != 0 && sr >= 9.0F) {
                float px = sx + sr * 0.72F;
                float py = sy + sr * 0.72F;
                int pipCol = (flags & F_ACTIVE) != 0 ? RuneTheme.STATUS_ACTIVE : RuneTheme.STATUS_OWNED;
                GuiDraw.rect(g, px - 2.0F, py - 2.0F, px + 3.0F, py + 3.0F, RuneTheme.BORDER_DARK);
                GuiDraw.rect(g, px - 1.0F, py - 1.0F, px + 2.0F, py + 2.0F, pipCol);
            }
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
        double slackWorld = Math.min(14.0D, 3.0D / Math.max(TreeCamera.MIN_ZOOM, camera.zoom()));
        return graph.hitTest(wx, wy, slackWorld).orElse(null);
    }

    private boolean showMinimap() {
        return !listMode && viewport.w() >= 260 && viewport.h() >= 140;
    }

    private boolean isMouseOverCanvasChrome(final double mouseX, final double mouseY) {
        if (showMinimap() && minimap.contains(mouseX, mouseY)) {
            return true;
        }
        return mouseY >= viewport.bottom() - 25
                && mouseX <= Math.max(viewport.x() + 84, canvasChromeRight + 2);
    }

    // ------------------------------------------------------------------ Labels & canvas chrome

    private void prepareLabels(
            final double vpCx, final double vpCy, final double zoom,
            final double minX, final double minY, final double maxX, final double maxY, final double timeSec) {
        Font font = host.uiFont();
        RuneUiStateCache states = host.uiState();
        ClientRuneSnapshot profile = host.profile();
        ClientEconomySnapshot economy = host.economy();
        boolean overview = zoom < 0.28D;
        boolean showAll = SkyllaClientConfig.treeLabels() && zoom >= 0.52D;
        labelCount = 0;

        for (int i = 0; i < visCount; i++) {
            SkillTreeNode node = visNodes[i];
            int flags = visFlags[i];
            boolean isHub = node.kind() != SkillTreeNode.Kind.RUNE;
            boolean hovered = (flags & F_HOVERED) != 0;
            boolean selected = (flags & F_SELECTED) != 0;
            boolean matched = filterActive && (flags & F_MATCHED) != 0;
            boolean ownedOrActive = (flags & (F_OWNED | F_ACTIVE)) != 0 && zoom >= 0.34D;
            boolean highlighted = hovered || selected || matched || ownedOrActive;
            if (isHub) {
                if (node.kind() == SkillTreeNode.Kind.CATEGORY && filterActive && !matchPath.contains(node.id())) {
                    continue;
                }
            } else {
                if (!node.intersectsViewport(minX, minY, maxX, maxY, 40.0D)) {
                    continue;
                }
                if ((!showAll && !highlighted) || (overview && !hovered && !selected && !matched)) {
                    continue;
                }
            }

            float sx = visSx[i];
            float sy = visSy[i];
            float sr = visSr[i];
            if (overview && node.kind() == SkillTreeNode.Kind.CATEGORY) {
                double ang = Math.atan2(node.y(), node.x());
                double rimR = categoryCrownRadius.getOrDefault(node.categoryId(),
                        SkillTreeGraph.FIRST_RUNE_RADIUS + 6.0D * SkillTreeGraph.RUNE_RADIUS_STEP) + 68.0D;
                sx = (float) camera.worldToScreenX(Math.cos(ang) * rimR, vpCx);
                sy = (float) camera.worldToScreenY(Math.sin(ang) * rimR, vpCy);
                sr = 6.0F;
            }
            String label;
            int color;
            String sub = null;
            int subColor = RuneTheme.TEXT_MUTED;
            if (node.kind() == SkillTreeNode.Kind.NEXUS) {
                label = com.hardysaint.skylla.client.ClientLang.tr("gui.skylla.tree.nexus");
                color = RuneTheme.ACCENT_PURPLE;
                sub = nexusSubText;
                subColor = RuneTheme.STATUS_ACTIVE;
            } else if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
                if (node.categoryId() == null) {
                    continue;
                }
                label = states.categoryPlainName(node.categoryId());
                color = RuneTheme.opaque(node.accentColor());
            } else {
                RuneUiStateCache.RuneVisual vis = states.get(node.id());
                RuneUiStateCache.RowText row = states.rowText(node.id());
                if (vis == null || row == null) {
                    continue;
                }
                label = vis.searchName();
                color = (flags & F_DISABLED) != 0 ? RuneTheme.TEXT_LOCKED
                        : vis.discovered() ? RuneTheme.opaque(row.rarityColor()) : RuneTheme.TEXT_LOCKED;
                if (filterActive && !matched && !hovered && !selected) {
                    color = RuneTheme.TEXT_LOCKED;
                }
                if (zoom >= 0.82D && row.priceTag() != null && economy.storeEnabled()) {
                    sub = row.priceTag();
                    subColor = profile.runicCoins() >= vis.storePrice() ? RuneTheme.COIN_GOLD : RuneTheme.DANGER;
                } else if ((flags & F_ACTIVE) != 0 && zoom >= 0.34D) {
                    sub = com.hardysaint.skylla.client.ClientLang.tr("state.skylla.active");
                    subColor = RuneTheme.STATUS_ACTIVE;
                }
            }

            int li = labelCount++;
            int w = font.width(label);
            labelMain[li] = label;
            labelSub[li] = sub;
            labelW[li] = w;
            labelX[li] = Math.round(sx) - w / 2;
            labelY[li] = Math.round(sy + sr + (isHub ? 4 : 5));
            labelColor[li] = color;
            labelSubColor[li] = subColor;
        }
    }

    private void renderLabelBackplates(final GuiGraphics g) {
        for (int i = 0; i < labelCount; i++) {
            int lx = labelX[i];
            int ly = labelY[i];
            int w = labelW[i];
            if (labelSub[i] != null) {
                int sw = host.uiFont().width(labelSub[i]);
                int bw = Math.max(w, sw);
                int bx = Math.round((lx + w * 0.5F) - bw * 0.5F);
                GuiDraw.rect(g, bx - 3, ly - 2, bx + bw + 3, ly + 20, 0xC4090712);
            } else {
                GuiDraw.rect(g, lx - 2, ly - 1, lx + w + 2, ly + 9, 0xA0090712);
            }
        }
    }

    private void renderLabelText(final GuiGraphics g) {
        Font font = host.uiFont();
        for (int i = 0; i < labelCount; i++) {
            g.drawString(font, labelMain[i], labelX[i], labelY[i], labelColor[i], false);
            if (labelSub[i] != null) {
                String sub = labelSub[i];
                int sw = font.width(sub);
                int cx = labelX[i] + labelW[i] / 2;
                g.drawString(font, sub, cx - sw / 2, labelY[i] + 10, labelSubColor[i], false);
            }
        }
    }

    private void ensureCrumb() {
        long rev = host.profile().revision();
        if (Objects.equals(crumbNodeId, selectedNodeId) && crumbRevision == rev) {
            return;
        }
        crumbNodeId = selectedNodeId;
        crumbRevision = rev;
        SkillTreeNode node = selectedNodeId == null ? null : graph.node(selectedNodeId).orElse(null);
        if (node == null) {
            cachedCrumb = Component.empty();
            return;
        }
        RuneUiStateCache states = host.uiState();
        if (node.kind() == SkillTreeNode.Kind.NEXUS) {
            cachedCrumb = Component.translatable("gui.skylla.tree.nexus");
        } else if (node.kind() == SkillTreeNode.Kind.CATEGORY) {
            RuneCategory cat = node.categoryId() != null ? RuneCategories.get(node.categoryId()).orElse(null) : null;
            cachedCrumb = Component.translatable("gui.skylla.tree.crumb_cat",
                    Component.translatable("gui.skylla.tree.nexus"),
                    cat != null ? Component.translatable(cat.translationKey()) : Component.literal("?"));
        } else {
            RuneDefinition def = node.runeId() != null ? RuneRegistry.get(node.runeId()).orElse(null) : null;
            RuneUiStateCache.RuneVisual vis = node.runeId() != null ? states.get(node.runeId()) : null;
            Component runeName = vis != null && vis.discovered() && def != null
                    ? vis.name() : Component.translatable("gui.skylla.unknown_name");
            Component catName = def != null ? Component.translatable(def.category().translationKey()) : Component.literal("?");
            cachedCrumb = Component.translatable("gui.skylla.tree.crumb_rune",
                    Component.translatable("gui.skylla.tree.nexus"), catName, runeName);
        }
    }

    private void renderChromeBackplates(final GuiGraphics g, final int mouseX, final int mouseY) {
        ensureCrumb();
        if (!cachedCrumb.getString().isEmpty() && viewport.h() >= 60 && viewport.w() >= 42) {
            int tw = Math.min(viewport.w() - 12, host.uiFont().width(cachedCrumb) + 10);
            if (tw >= 30) {
                int bx = viewport.x() + 5;
                int by = viewport.y() + 5;
                GuiDraw.rect(g, bx, by, bx + tw, by + 13, 0xD8141120);
                GuiDraw.rect(g, bx, by, bx + 2, by + 13, RuneTheme.ACCENT_PURPLE_SOFT);
            }
        }
        if (filterActive) {
            int tw = host.uiFont().width(matchCountText) + 10;
            int bx = viewport.right() - tw - 6;
            int by = viewport.y() + 5;
            int border = orderedMatches.isEmpty() ? RuneTheme.DANGER : RuneTheme.BORDER_GLOW;
            GuiDraw.rect(g, bx, by, bx + tw, by + 13, 0xE01B1628);
            GuiDraw.outline(g, bx, by, tw, 13, border);
        }
        if (showMinimap()) {
            renderMinimapBackplates(g, mouseX, mouseY);
        }
    }

    private void renderChromeText(final GuiGraphics g) {
        Font font = host.uiFont();
        if (!cachedCrumb.getString().isEmpty() && viewport.h() >= 60 && viewport.w() >= 42) {
            int tw = Math.min(viewport.w() - 12, font.width(cachedCrumb) + 10);
            if (tw >= 30) {
                GuiDraw.drawTrimmed(g, font, cachedCrumb, viewport.x() + 10, viewport.y() + 8,
                        tw - 11, RuneTheme.TEXT_SECONDARY);
            }
        }
        if (filterActive) {
            int tw = font.width(matchCountText) + 10;
            int bx = viewport.right() - tw - 6;
            g.drawString(font, matchCountText, bx + 5, viewport.y() + 8,
                    orderedMatches.isEmpty() ? RuneTheme.DANGER : RuneTheme.ACCENT_PURPLE, false);
        }
    }

    private void ensureMinimapProjection() {
        if (mmGraphEpoch == graphEpoch && minimap.equals(mmRect)) {
            return;
        }
        mmGraphEpoch = graphEpoch;
        mmRect = minimap;
        SkillTreeGraph.Bounds b = graph.bounds();
        double scale = MinimapMath.scaleFor(b, minimap.w(), minimap.h(), 6);
        double mcx = minimap.centerX();
        double mcy = minimap.centerY();
        List<SkillTreeEdge> edges = graph.edges();
        mmEdgeXY = new int[edges.size() * 4];
        for (int i = 0; i < edges.size(); i++) {
            SkillTreeEdge e = edges.get(i);
            mmEdgeXY[i * 4] = (int) Math.round(MinimapMath.worldToMapX(e.x0(), b, mcx, scale));
            mmEdgeXY[i * 4 + 1] = (int) Math.round(MinimapMath.worldToMapY(e.y0(), b, mcy, scale));
            mmEdgeXY[i * 4 + 2] = (int) Math.round(MinimapMath.worldToMapX(e.x1(), b, mcx, scale));
            mmEdgeXY[i * 4 + 3] = (int) Math.round(MinimapMath.worldToMapY(e.y1(), b, mcy, scale));
        }
        List<SkillTreeNode> nodes = graph.nodes();
        mmNodeXY = new int[nodes.size() * 2];
        mmNodeSize = new int[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            SkillTreeNode n = nodes.get(i);
            mmNodeXY[i * 2] = (int) Math.round(MinimapMath.worldToMapX(n.x(), b, mcx, scale));
            mmNodeXY[i * 2 + 1] = (int) Math.round(MinimapMath.worldToMapY(n.y(), b, mcy, scale));
            mmNodeSize[i] = n.kind() == SkillTreeNode.Kind.RUNE && n.keystone() ? 3 : 2;
        }
    }

    private void renderMinimapBackplates(final GuiGraphics g, final int mouseX, final int mouseY) {
        ensureMinimapProjection();
        boolean hovered = minimap.contains(mouseX, mouseY);
        GuiDraw.rect(g, minimap.x(), minimap.y(), minimap.right(), minimap.bottom(), 0xE60D0B15);
        GuiDraw.outline(g, minimap.x(), minimap.y(), minimap.w(), minimap.h(),
                hovered ? RuneTheme.BORDER_GLOW : RuneTheme.BORDER_MID);

        GuiDraw.withScissor(g, minimap.x() + 1, minimap.y() + 1, minimap.right() - 1, minimap.bottom() - 1, () -> {
            for (int i = 0; i < mmEdgeXY.length; i += 4) {
                GuiDraw.thickLine(g, mmEdgeXY[i], mmEdgeXY[i + 1], mmEdgeXY[i + 2], mmEdgeXY[i + 3], 1.0F, 0x703A324E);
            }
            RuneUiStateCache states = host.uiState();
            List<SkillTreeNode> nodes = graph.nodes();
            for (int i = 0; i < nodes.size(); i++) {
                SkillTreeNode node = nodes.get(i);
                int nx = mmNodeXY[i * 2];
                int ny = mmNodeXY[i * 2 + 1];
                RuneUiStateCache.RuneVisual vis = node.kind() == SkillTreeNode.Kind.RUNE ? states.get(node.id()) : null;
                int col = node.kind() == SkillTreeNode.Kind.NEXUS ? RuneTheme.TEXT_PRIMARY
                        : vis != null ? vis.statusColor() : RuneTheme.opaque(node.accentColor());
                if (vis != null && !vis.owned() && !vis.active()) {
                    RuneDefinition def = RuneRegistry.get(node.id()).orElse(null);
                    if (def != null) {
                        if (def.rarity() == RuneRarity.ETERNAL) col = RuneTheme.ACCENT_ETERNAL;
                        else if (def.rarity() == RuneRarity.SOVEREIGN) col = RuneTheme.ACCENT_SOVEREIGN;
                        else if (def.rarity() == RuneRarity.ASCENDANT) col = RuneTheme.ACCENT_ASCENDANT;
                        else if (def.rarity() == RuneRarity.TRANSCENDENT) col = RuneTheme.ACCENT_TRANSCENDENT;
                        else if (def.rarity() == RuneRarity.RELIC) col = RuneTheme.ACCENT_RELIC;
                        else if (def.rarity() == RuneRarity.MYTHICAL) col = RuneTheme.ACCENT_MYTHICAL;
                    }
                }
                int sz = mmNodeSize[i];
                GuiDraw.rect(g, nx - sz / 2, ny - sz / 2, nx - sz / 2 + sz, ny - sz / 2 + sz, col);
            }
            SkillTreeGraph.Bounds b = graph.bounds();
            double scale = MinimapMath.scaleFor(b, minimap.w(), minimap.h(), 6);
            double mcx = minimap.centerX();
            double mcy = minimap.centerY();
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
                GuiDraw.rect(g, x0, y0, x1, y1, 0x1AC8B4FF);
                GuiDraw.outline(g, x0, y0, x1 - x0, y1 - y0, RuneTheme.withAlpha(RuneTheme.TEXT_PRIMARY, 215));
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
        listScrollTarget = Mth.clamp(listScrollTarget, 0.0D, maxListScroll());
        if (listScrollbarDragging || SkyllaClientConfig.reducedMotion()) {
            listScroll = listScrollTarget;
        } else {
            listScroll = UiAnimMath.damp((float) listScroll, (float) listScrollTarget, 22.0F, UiClock.rawDt());
            if (Math.abs(listScrollTarget - listScroll) < 0.05D) {
                listScroll = listScrollTarget;
            }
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
                RuneUiStateCache.RowText row = states.rowText(def.id());
                if (vis == null || row == null) {
                    continue;
                }
                boolean sel = def.id().equals(selectedNodeId);
                int bg = sel ? RuneTheme.ROW_SELECTED : i == hoveredIdx ? RuneTheme.ROW_HOVER : RuneTheme.ROW_BG;
                GuiDraw.rect(g, listRect.x() + 2, ry, listRect.x() + 2 + rowW, ry + ROW_H - 1, bg);
                if (sel) {
                    GuiDraw.rect(g, listRect.x() + 2, ry, listRect.x() + 4, ry + ROW_H - 1, vis.statusColor());
                }
                RuneIconAtlas.draw(g, vis.discovered() ? vis.displayIcon() : RuneTheme.UNKNOWN_RUNE_ICON,
                        listRect.x() + 6, ry + 3, 16.0F);
                int rx = listRect.x() + 26;
                int rw = rowW - 34;
                boolean wide = rowW >= 230;
                int nameColor = vis.disabled() ? RuneTheme.TEXT_LOCKED
                        : vis.discovered() ? RuneTheme.opaque(row.rarityColor()) : RuneTheme.TEXT_LOCKED;
                String status = row.status();
                if (wide) {
                    int statusW = font.width(status) + 16;
                    int leftW = Math.max(30, rw - statusW);
                    GuiDraw.drawTrimmed(g, font, vis.name(), rx, ry + 3, leftW, nameColor);
                    GuiDraw.drawTrimmed(g, font, row.subline(), rx, ry + 13, leftW,
                            !vis.owned() && vis.purchasable() ? RuneTheme.COIN_GOLD : RuneTheme.TEXT_MUTED);
                    g.drawString(font, status, listRect.x() + 2 + rowW - 14 - font.width(status), ry + 8,
                            vis.statusColor(), false);
                } else {
                    GuiDraw.drawTrimmed(g, font, vis.name(), rx, ry + 3, rw - 8, nameColor);
                    GuiDraw.drawTrimmed(g, font, status, rx, ry + 13, rw - 8, vis.statusColor(), false);
                }
                GuiDraw.rect(g, listRect.x() + 2 + rowW - 8, ry + 10, listRect.x() + 2 + rowW - 4, ry + 14, vis.statusColor());
            }
        });

        if (maxListScroll() > 0.0D) {
            int barX = listRect.right() - 4;
            int contentH = visibleList.size() * ROW_H;
            GuiDraw.rect(g, barX, listRect.y(), barX + 2, listRect.bottom(), RuneTheme.DIVIDER);
            int thumbH = Math.max(14, (int) ((long) listRect.h() * listRect.h() / Math.max(1, contentH)));
            int travel = Math.max(1, listRect.h() - thumbH);
            int thumbY = listRect.y() + (int) Math.round((listScroll / maxListScroll()) * travel);
            GuiDraw.rect(g, barX - 1, thumbY, barX + 3, thumbY + thumbH, RuneTheme.BORDER_LIGHT);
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
        ClientEconomySnapshot economy = host.economy();
        long rev = host.profile().revision();
        if (!node.id().equals(tipNodeId) || rev != tipRevision || economy != tipEconomy || tipListMode) {
            tipNodeId = node.id();
            tipRevision = rev;
            tipEconomy = economy;
            tipListMode = false;
            cachedTooltip = buildCanvasTooltip(node, economy);
        }
        if (!cachedTooltip.isEmpty()) {
            g.renderComponentTooltip(host.uiFont(), cachedTooltip, mouseX, mouseY);
        }
    }

    private List<Component> buildCanvasTooltip(final SkillTreeNode node, final ClientEconomySnapshot economy) {
        RuneUiStateCache states = host.uiState();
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
                return List.of();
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
                return List.of();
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
                if (def.ability() != null) {
                    List<Component> stats = def.ability().statLines(economy.displayTuning());
                    if (!stats.isEmpty()) {
                        lines.add(stats.get(0).copy().withStyle(ChatFormatting.GREEN));
                    }
                }
                if (!vis.owned() && vis.purchasable() && economy.storeEnabled()) {
                    lines.add(Component.translatable("gui.skylla.store.price_line", CoinFormat.exact(vis.storePrice()))
                            .withStyle(ChatFormatting.GOLD));
                }
                lines.add(Component.translatable("gui.skylla.tree.click_inspect").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        return List.copyOf(lines);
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
        long rev = host.profile().revision();
        if (!def.id().equals(tipNodeId) || rev != tipRevision || !tipListMode) {
            tipNodeId = def.id();
            tipRevision = rev;
            tipListMode = true;
            List<Component> lines = new ArrayList<>(2);
            if (vis.discovered()) {
                lines.add(Component.translatable(def.translationKey()).withStyle(def.rarity().chatFormatting()));
                lines.add(Component.translatable(def.descriptionKey()).withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(Component.translatable("rune.skylla.unknown").withStyle(ChatFormatting.DARK_GRAY));
                lines.add(Component.translatable("rune.skylla.unknown.desc").withStyle(ChatFormatting.GRAY));
            }
            cachedTooltip = List.copyOf(lines);
        }
        g.renderComponentTooltip(host.uiFont(), cachedTooltip, mouseX, mouseY);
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
        listScrollTarget = ratio * maxListScroll();
        listScroll = listScrollTarget;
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
                listScrollTarget = Mth.clamp(listScrollTarget - delta * 22.0D, 0.0D, maxListScroll());
                if (SkyllaClientConfig.reducedMotion()) listScroll = listScrollTarget;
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
        if (top < listScrollTarget) {
            listScrollTarget = top;
        } else if (top + ROW_H > listScrollTarget + listRect.h()) {
            listScrollTarget = Math.min(maxListScroll(), top + ROW_H - listRect.h());
        }
        if (SkyllaClientConfig.reducedMotion()) listScroll = listScrollTarget;
        return true;
    }
}
