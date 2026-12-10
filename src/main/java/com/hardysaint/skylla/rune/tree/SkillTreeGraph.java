package com.hardysaint.skylla.rune.tree;

import com.hardysaint.skylla.compat.PlatformCompat;
import com.hardysaint.skylla.Skylla;
import com.hardysaint.skylla.rune.RuneCategories;
import com.hardysaint.skylla.rune.RuneCategory;
import com.hardysaint.skylla.rune.RuneDefinition;
import com.hardysaint.skylla.rune.RuneRarity;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Pure, deterministic constellation skill-tree model shared by the interactive GUI and headless tests.
 *
 * <p>Layout rules:</p>
 * <ul>
 *   <li>The Runic Nexus sits at {@code (0, 0)}; category sigil hubs radiate around it in sorted category order.</li>
 *   <li>Runes fan outward along their category branch from foundational (lower rarity) to keystone (higher rarity),
 *       unless a server-synced datapack override supplies explicit {@code tree_x}/{@code tree_y} coordinates.</li>
 *   <li>A fixed-seed relaxation pass separates overlapping nodes and keeps every node inside the world radius.</li>
 *   <li>Prerequisite edges ({@code tree_parents}) are deduplicated, stripped of self-loops/unknown targets, and
 *       repaired deterministically into a DAG via 3-color DFS so malformed datapacks can never hang traversal.</li>
 *   <li>An outer {@link SkillTreeEdge.Style#ASCENSION} ring visually links category keystones into one constellation
 *       web without polluting prerequisite ancestry.</li>
 * </ul>
 *
 * <p>Contains no {@code net.minecraft.client.*} references and performs no allocations after construction.</p>
 */
public final class SkillTreeGraph {
    public static final ResourceLocation NEXUS_ID = Skylla.id("tree/nexus");
    /** v0.3.0 giant constellation: ~5.4k world-unit span with ascended outer firmament shells. */
    public static final int MAX_COORD = 7400;
    public static final double MAX_WORLD_RADIUS = 7600.0D;
    public static final int NEXUS_RADIUS = 34;
    public static final int CATEGORY_RADIUS = 24;
    public static final double HUB_RADIUS = 360.0D;
    public static final double FIRST_RUNE_RADIUS = 580.0D;
    public static final double RUNE_RADIUS_STEP = 245.0D;
    public static final double FAMILY_ANGLE_SPREAD = 0.19D;
    public static final double NODE_GAP = 40.0D;
    public static final int NEXUS_COLOR = 0xA97BFF;
    public static final int MAX_PARENTS = 8;

    public record TreeOverride(@Nullable Integer x, @Nullable Integer y, List<ResourceLocation> parents) {
        public static final TreeOverride NONE = new TreeOverride(null, null, List.of());

        public TreeOverride {
            parents = parents == null ? List.of() : List.copyOf(parents);
        }

        public boolean hasPosition() {
            return x != null && y != null;
        }
    }

    public record Bounds(double minX, double minY, double maxX, double maxY) {
        public double width() {
            return Math.max(1.0D, maxX - minX);
        }

        public double height() {
            return Math.max(1.0D, maxY - minY);
        }

        public double centerX() {
            return (minX + maxX) * 0.5D;
        }

        public double centerY() {
            return (minY + maxY) * 0.5D;
        }
    }

    /** Non-interactive four-point sparkle anchored on a constellation edge. */
    public record StarKnot(double x, double y, int accentColor, boolean ascension) {
        public boolean intersectsViewport(
                final double minX, final double minY, final double maxX, final double maxY) {
            return x >= minX - 4.0D && x <= maxX + 4.0D && y >= minY - 4.0D && y <= maxY + 4.0D;
        }
    }

    private static final Comparator<RuneCategory> CATEGORY_ORDER = Comparator
            .comparingInt(RuneCategory::sortOrder)
            .thenComparing(c -> c.id().toString());

    private static final Comparator<RuneDefinition> BRANCH_ORDER = Comparator
            .comparingInt((RuneDefinition def) -> def.rarity().sortOrder())
            .thenComparing(def -> def.id().toString());

    private final List<SkillTreeNode> nodes;
    private final Map<ResourceLocation, SkillTreeNode> byId;
    private final List<SkillTreeNode> runeNodes;
    private final List<SkillTreeEdge> edges;
    private final Map<ResourceLocation, List<ResourceLocation>> parents;
    private final List<StarKnot> starKnots;
    private final Bounds bounds;
    private final int repairedEdges;
    private final String signature;

    private SkillTreeGraph(
            final List<SkillTreeNode> nodes,
            final List<SkillTreeNode> runeNodes,
            final List<SkillTreeEdge> edges,
            final Map<ResourceLocation, List<ResourceLocation>> parents,
            final List<StarKnot> starKnots,
            final int repairedEdges) {
        this.nodes = List.copyOf(nodes);
        this.runeNodes = List.copyOf(runeNodes);
        this.edges = List.copyOf(edges);
        this.starKnots = List.copyOf(starKnots);
        this.repairedEdges = repairedEdges;
        Map<ResourceLocation, SkillTreeNode> index = new LinkedHashMap<>();
        for (SkillTreeNode node : this.nodes) {
            index.put(node.id(), node);
        }
        this.byId = Collections.unmodifiableMap(index);
        Map<ResourceLocation, List<ResourceLocation>> parentCopy = new LinkedHashMap<>();
        for (SkillTreeNode node : this.nodes) {
            List<ResourceLocation> p = parents.getOrDefault(node.id(), List.of());
            parentCopy.put(node.id(), List.copyOf(p));
        }
        this.parents = Collections.unmodifiableMap(parentCopy);

        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        StringBuilder sig = new StringBuilder();
        for (SkillTreeNode node : this.nodes) {
            double pad = node.radius() + 30.0D;
            minX = Math.min(minX, node.x() - pad);
            minY = Math.min(minY, node.y() - pad);
            maxX = Math.max(maxX, node.x() + pad);
            maxY = Math.max(maxY, node.y() + pad);
            sig.append(node.id()).append('@')
                    .append(Math.round(node.x() * 10.0D)).append(',')
                    .append(Math.round(node.y() * 10.0D)).append(';');
        }
        if (this.nodes.isEmpty()) {
            minX = -100.0D;
            minY = -100.0D;
            maxX = 100.0D;
            maxY = 100.0D;
        }
        this.bounds = new Bounds(minX, minY, maxX, maxY);
        for (SkillTreeEdge edge : this.edges) {
            sig.append(edge.fromId()).append('>').append(edge.toId()).append(':')
                    .append(edge.style().ordinal()).append(';');
        }
        this.signature = sig.toString();
    }

    public static SkillTreeGraph build(
            final Collection<RuneCategory> categories,
            final Collection<RuneDefinition> runes,
            final Function<ResourceLocation, TreeOverride> overrides) {
        List<RuneDefinition> sortedRunes = new ArrayList<>(runes);
        sortedRunes.sort(Comparator
                .comparingInt((RuneDefinition d) -> d.category().sortOrder())
                .thenComparing(d -> d.category().id().toString())
                .thenComparing(BRANCH_ORDER));

        Set<ResourceLocation> presentCategoryIds = new LinkedHashSet<>();
        for (RuneDefinition def : sortedRunes) {
            presentCategoryIds.add(def.category().id());
        }
        List<RuneCategory> activeCategories = new ArrayList<>();
        Set<ResourceLocation> seenCats = new HashSet<>();
        List<RuneCategory> sortedCats = new ArrayList<>(categories);
        sortedCats.sort(CATEGORY_ORDER);
        for (RuneCategory cat : sortedCats) {
            if (presentCategoryIds.contains(cat.id()) && seenCats.add(cat.id())) {
                activeCategories.add(cat);
                presentCategoryIds.remove(cat.id());
            }
        }
        // Defensive fallback for any category omitted from the supplied collection.
        List<RuneCategory> missingCats = new ArrayList<>();
        for (RuneDefinition def : sortedRunes) {
            if (presentCategoryIds.contains(def.category().id()) && seenCats.add(def.category().id())) {
                missingCats.add(def.category());
                presentCategoryIds.remove(def.category().id());
            }
        }
        missingCats.sort(CATEGORY_ORDER);
        activeCategories.addAll(missingCats);

        Map<ResourceLocation, MutablePos> pos = new LinkedHashMap<>();
        MutablePos nexus = new MutablePos(
                NEXUS_ID, SkillTreeNode.Kind.NEXUS, 0.0D, 0.0D, NEXUS_RADIUS, NEXUS_COLOR, 0.0D);
        pos.put(NEXUS_ID, nexus);

        int maxLineageLevel = 5;
        for (RuneDefinition def : sortedRunes) {
            maxLineageLevel = Math.max(maxLineageLevel, def.level());
        }

        int catCount = activeCategories.size();
        double sectorWidth = catCount > 1 ? OrganicTreeLayout.TAU / catCount : OrganicTreeLayout.TAU;
        Map<ResourceLocation, ResourceLocation> hubByCategory = new LinkedHashMap<>();
        Map<ResourceLocation, Double> angleByCategory = new LinkedHashMap<>();
        for (int i = 0; i < catCount; i++) {
            RuneCategory cat = activeCategories.get(i);
            double angle = OrganicTreeLayout.categoryAngle(i, catCount);
            ResourceLocation hubId = hubId(cat.id());
            hubByCategory.put(cat.id(), hubId);
            angleByCategory.put(cat.id(), angle);
            double hx = Math.cos(angle) * HUB_RADIUS;
            double hy = Math.sin(angle) * HUB_RADIUS;
            pos.put(hubId, new MutablePos(
                    hubId, SkillTreeNode.Kind.CATEGORY, hx, hy, CATEGORY_RADIUS, cat.accentColor(), 0.30D));
        }

        Map<ResourceLocation, List<RuneDefinition>> byCategory = new LinkedHashMap<>();
        for (RuneDefinition def : sortedRunes) {
            byCategory.computeIfAbsent(def.category().id(), k -> new ArrayList<>()).add(def);
        }

        Map<ResourceLocation, RuneDefinition> defsById = new LinkedHashMap<>();
        Map<ResourceLocation, List<RuneDefinition>> familyChains = new LinkedHashMap<>();
        for (RuneCategory cat : activeCategories) {
            List<RuneDefinition> branch = byCategory.getOrDefault(cat.id(), List.of());
            double baseAngle = angleByCategory.getOrDefault(cat.id(), -Math.PI / 2.0D);

            // Group by rune family so each lineage radiates outward I -> V along its own sub-spoke.
            Map<ResourceLocation, List<RuneDefinition>> byFamily = new LinkedHashMap<>();
            for (RuneDefinition def : branch) {
                byFamily.computeIfAbsent(def.familyId(), k -> new ArrayList<>()).add(def);
            }
            List<ResourceLocation> familyIds = new ArrayList<>(byFamily.keySet());
            familyIds.sort(Comparator
                    .comparingInt((ResourceLocation fid) -> com.hardysaint.skylla.rune.RuneCatalog.family(fid)
                            .map(com.hardysaint.skylla.rune.RuneFamily::branchIndex)
                            .orElse(Integer.MAX_VALUE))
                    .thenComparing(ResourceLocation::toString));

            int f = familyIds.size();
            double finalSector = catCount > 1 ? OrganicTreeLayout.TAU / catCount : Math.min(1.6D, OrganicTreeLayout.TAU / Math.max(1, f));
            for (int fi = 0; fi < f; fi++) {
                ResourceLocation familyId = familyIds.get(fi);
                String fKey = familyId.toString();
                double yaw = OrganicTreeLayout.signedNoise(fKey, 11L);
                double familyAngle = OrganicTreeLayout.familyAngle(baseAngle, fi, f, finalSector, yaw);
                double radialJitter = OrganicTreeLayout.signedNoise(fKey, 23L);
                double vinePhase = OrganicTreeLayout.phaseFor(fKey, 37L);
                List<RuneDefinition> lineage = new ArrayList<>(byFamily.get(familyId));
                lineage.sort(Comparator
                        .comparingInt((RuneDefinition d) -> d.level() > 0 ? d.level() : d.rarity().sortOrder() + 1)
                        .thenComparing(BRANCH_ORDER));
                familyChains.put(familyId, lineage);

                for (int idx = 0; idx < lineage.size(); idx++) {
                    RuneDefinition def = lineage.get(idx);
                    double radius = OrganicTreeLayout.tierRadius(
                            idx, FIRST_RUNE_RADIUS, RUNE_RADIUS_STEP, radialJitter);
                    double sway = OrganicTreeLayout.vineSway(
                            idx, vinePhase, OrganicTreeLayout.signedNoise(def.id().toString(), 53L));
                    double growthAngle = familyAngle + OrganicTreeLayout.boughCurl(idx, fi, f);
                    double rx = Math.cos(growthAngle) * radius - Math.sin(growthAngle) * sway;
                    double ry = Math.sin(growthAngle) * radius + Math.cos(growthAngle) * sway;
                    TreeOverride ov = safeOverride(overrides, def.id());
                    if (ov.hasPosition()) {
                        rx = clampCoord(ov.x());
                        ry = clampCoord(ov.y());
                    }
                    int nodeRadius = OrganicTreeLayout.nodeRadiusForLevel(def.level(), maxLineageLevel);
                    defsById.put(def.id(), def);
                    pos.put(def.id(), new MutablePos(
                            def.id(), SkillTreeNode.Kind.RUNE, rx, ry,
                            nodeRadius, def.accentColor(), 1.0D));
                }
            }
        }

        List<MutablePos> ordered = new ArrayList<>(pos.values());
        // Sort movable nodes by ID (nexus pinned first) so relaxation never depends on map iteration order.
        ordered.sort(Comparator
                .comparing((MutablePos p) -> p.kind != SkillTreeNode.Kind.NEXUS)
                .thenComparing(p -> p.id.toString()));
        relax(ordered);

        Map<ResourceLocation, SkillTreeNode> resolved = new LinkedHashMap<>();
        for (MutablePos p : ordered) {
            RuneDefinition def = p.kind == SkillTreeNode.Kind.RUNE ? defsById.get(p.id) : null;
            ResourceLocation catId = switch (p.kind) {
                case NEXUS -> null;
                case CATEGORY -> categoryFromHubId(p.id);
                case RUNE -> def != null ? def.category().id() : null;
            };
            resolved.put(p.id, new SkillTreeNode(
                    p.id, p.kind, p.x, p.y, p.radius, p.color,
                    def != null ? def.id() : null, catId,
                    def != null && (def.rarity().isKeystone()
                            || def.rarity().sortOrder() >= RuneRarity.LEGENDARY.sortOrder())));
        }

        // Assemble prerequisite candidates in deterministic order.
        Map<ResourceLocation, List<ResourceLocation>> candidates = new LinkedHashMap<>();
        candidates.put(NEXUS_ID, List.of());
        for (RuneCategory cat : activeCategories) {
            candidates.put(hubId(cat.id()), List.of(NEXUS_ID));
        }

        Map<ResourceLocation, List<ResourceLocation>> defaultChain = new LinkedHashMap<>();
        List<ResourceLocation> categoryTips = new ArrayList<>();
        for (RuneCategory cat : activeCategories) {
            ResourceLocation hubId = hubByCategory.get(cat.id());
            ResourceLocation categoryTip = null;
            double bestTipRadius = -1.0D;
            for (Map.Entry<ResourceLocation, List<RuneDefinition>> entry : familyChains.entrySet()) {
                List<RuneDefinition> lineage = entry.getValue();
                if (lineage.isEmpty() || !lineage.get(0).category().id().equals(cat.id())) {
                    continue;
                }
                ResourceLocation prev = hubId;
                for (RuneDefinition def : lineage) {
                    defaultChain.put(def.id(), prev == null ? List.of(NEXUS_ID) : List.of(prev));
                    prev = def.id();
                }
                SkillTreeNode tipNode = prev != null ? resolved.get(prev) : null;
                double tipR = tipNode != null ? Math.hypot(tipNode.x(), tipNode.y()) : -1.0D;
                if (tipR > bestTipRadius) {
                    bestTipRadius = tipR;
                    categoryTip = prev;
                }
            }
            if (categoryTip != null && !categoryTip.equals(hubId)) {
                categoryTips.add(categoryTip);
            }
        }

        List<ResourceLocation> sortedNodeIds = new ArrayList<>(resolved.keySet());
        sortedNodeIds.sort(Comparator.comparing(ResourceLocation::toString));
        for (ResourceLocation id : sortedNodeIds) {
            SkillTreeNode node = resolved.get(id);
            if (node.kind() != SkillTreeNode.Kind.RUNE) {
                continue;
            }
            TreeOverride ov = safeOverride(overrides, id);
            List<ResourceLocation> raw = !ov.parents().isEmpty()
                    ? ov.parents() : defaultChain.getOrDefault(id, List.of(NEXUS_ID));
            LinkedHashSet<ResourceLocation> cleaned = new LinkedHashSet<>();
            for (ResourceLocation parent : raw) {
                if (parent != null && !parent.equals(id) && resolved.containsKey(parent)
                        && cleaned.size() < MAX_PARENTS) {
                    cleaned.add(parent);
                }
            }
            candidates.put(id, new ArrayList<>(cleaned));
        }

        CycleRepair repair = repairCycles(sortedNodeIds, candidates);
        Map<ResourceLocation, List<ResourceLocation>> dag = repair.parents();
        for (ResourceLocation id : sortedNodeIds) {
            SkillTreeNode node = resolved.get(id);
            if (node.kind() == SkillTreeNode.Kind.RUNE && dag.getOrDefault(id, List.of()).isEmpty()) {
                ResourceLocation fallback = node.categoryId() != null && hubByCategory.containsKey(node.categoryId())
                        ? hubByCategory.get(node.categoryId()) : NEXUS_ID;
                dag.put(id, List.of(fallback));
            }
        }

        List<SkillTreeEdge> edgeList = new ArrayList<>();
        Set<String> seenEdgeKeys = new HashSet<>();
        for (ResourceLocation id : sortedNodeIds) {
            SkillTreeNode child = resolved.get(id);
            for (ResourceLocation parentId : dag.getOrDefault(id, List.of())) {
                SkillTreeNode parent = resolved.get(parentId);
                if (parent == null) {
                    continue;
                }
                SkillTreeEdge.Style style = child.kind() == SkillTreeNode.Kind.CATEGORY
                        ? SkillTreeEdge.Style.TRUNK : SkillTreeEdge.Style.BRANCH;
                if (seenEdgeKeys.add(parentId + "->" + id)) {
                    edgeList.add(SkillTreeEdge.between(parent, child, style));
                }
            }
        }

        // Cosmetic constellation webs (never added to `dag`, so prerequisite ancestry stays a pure chain):
        //   1) Mythical V inner crown links all Mythical keystones clockwise around the Nexus.
        //   2) Relic VI boughs within each category weave into a small triad convergence.
        //   3) Transcendent VII firmament links all Transcendent keystones around the outer perimeter.
        List<ResourceLocation> mythicalRing = runeIdsByPolarAngle(resolved, defsById, RuneRarity.MYTHICAL);
        List<ResourceLocation> ringNodes = mythicalRing.size() >= 3 ? mythicalRing : categoryTips;
        addRingEdges(resolved, ringNodes, SkillTreeEdge.Style.ASCENSION, seenEdgeKeys, edgeList);

        Map<ResourceLocation, List<ResourceLocation>> relicByCategory = new LinkedHashMap<>();
        for (RuneDefinition def : defsById.values()) {
            if (def.rarity() == RuneRarity.RELIC && resolved.containsKey(def.id())) {
                relicByCategory.computeIfAbsent(def.category().id(), k -> new ArrayList<>()).add(def.id());
            }
        }
        for (List<ResourceLocation> triad : relicByCategory.values()) {
            triad.sort(Comparator.comparingDouble((ResourceLocation id) -> {
                SkillTreeNode n = resolved.get(id);
                return Math.atan2(n.y(), n.x());
            }).thenComparing(ResourceLocation::toString));
            addRingEdges(resolved, triad, SkillTreeEdge.Style.CONVERGENCE, seenEdgeKeys, edgeList);
        }
        List<ResourceLocation> transcendentRing = runeIdsByPolarAngle(resolved, defsById, RuneRarity.TRANSCENDENT);
        addRingEdges(resolved, transcendentRing, SkillTreeEdge.Style.CONVERGENCE, seenEdgeKeys, edgeList);

        edgeList.sort(Comparator
                .comparingInt((SkillTreeEdge e) -> e.style().ordinal())
                .thenComparing(e -> e.fromId().toString())
                .thenComparing(e -> e.toId().toString()));

        List<StarKnot> knots = new ArrayList<>();
        for (SkillTreeEdge edge : edgeList) {
            if (Math.hypot(edge.x1() - edge.x0(), edge.y1() - edge.y0()) < 95.0D) {
                continue;
            }
            SkillTreeNode child = resolved.get(edge.toId());
            int color = child != null ? child.accentColor() : NEXUS_COLOR;
            boolean web = edge.style() == SkillTreeEdge.Style.ASCENSION
                    || edge.style() == SkillTreeEdge.Style.CONVERGENCE;
            knots.add(new StarKnot(edge.pointX(0.36D), edge.pointY(0.36D), color, web));
            knots.add(new StarKnot(edge.pointX(0.70D), edge.pointY(0.70D), color, web));
        }

        // Draw/hit order: trunk hubs first, nexus, then rune nodes on top (runes sorted by ID).
        List<SkillTreeNode> drawOrder = new ArrayList<>(resolved.values());
        drawOrder.sort(Comparator
                .comparingInt((SkillTreeNode n) -> n.kind() == SkillTreeNode.Kind.RUNE ? 1 : 0)
                .thenComparing(n -> n.id().toString()));
        List<SkillTreeNode> runeOnly = drawOrder.stream()
                .filter(n -> n.kind() == SkillTreeNode.Kind.RUNE)
                .toList();
        return new SkillTreeGraph(drawOrder, runeOnly, edgeList, dag, knots, repair.repairedCount());
    }

    public static SkillTreeGraph buildDefault() {
        return build(RuneCategories.all(), com.hardysaint.skylla.rune.RuneRegistry.all(), id -> TreeOverride.NONE);
    }

    public static ResourceLocation hubId(final ResourceLocation categoryId) {
        return PlatformCompat.id(
                categoryId.getNamespace(), "tree/category/" + categoryId.getPath());
    }

    @Nullable
    private static ResourceLocation categoryFromHubId(final ResourceLocation id) {
        String path = id.getPath();
        String prefix = "tree/category/";
        return path.startsWith(prefix) && path.length() > prefix.length()
                ? PlatformCompat.id(id.getNamespace(), path.substring(prefix.length()))
                : null;
    }

    /** Adds undirected ring edges (deduped both ways) without touching prerequisite ancestry. */
    private static void addRingEdges(
            final Map<ResourceLocation, SkillTreeNode> resolved,
            final List<ResourceLocation> ringNodes,
            final SkillTreeEdge.Style style,
            final Set<String> seenEdgeKeys,
            final List<SkillTreeEdge> edgeList) {
        if (ringNodes.size() < 2) {
            return;
        }
        int ringEdges = ringNodes.size() == 2 ? 1 : ringNodes.size();
        for (int i = 0; i < ringEdges; i++) {
            ResourceLocation aId = ringNodes.get(i);
            ResourceLocation bId = ringNodes.get((i + 1) % ringNodes.size());
            if (aId.equals(bId)) {
                continue;
            }
            boolean freshAB = seenEdgeKeys.add(aId + "->" + bId);
            boolean freshBA = seenEdgeKeys.add(bId + "->" + aId);
            if (freshAB && freshBA) {
                edgeList.add(SkillTreeEdge.between(resolved.get(aId), resolved.get(bId), style));
            }
        }
    }

    /** All rune IDs of {@code rarity} ordered clockwise by polar angle around the Nexus. */
    private static List<ResourceLocation> runeIdsByPolarAngle(
            final Map<ResourceLocation, SkillTreeNode> resolved,
            final Map<ResourceLocation, RuneDefinition> defsById,
            final RuneRarity rarity) {
        List<ResourceLocation> out = new ArrayList<>();
        for (RuneDefinition def : defsById.values()) {
            if (def.rarity() == rarity && resolved.containsKey(def.id())) {
                out.add(def.id());
            }
        }
        out.sort(Comparator
                .comparingDouble((ResourceLocation id) -> {
                    SkillTreeNode n = resolved.get(id);
                    double a = Math.atan2(n.y(), n.x());
                    return a < -Math.PI / 2.0D ? a + 2.0D * Math.PI : a;
                })
                .thenComparing(ResourceLocation::toString));
        return out;
    }

    private static int clampCoord(final int value) {
        return Math.max(-MAX_COORD, Math.min(MAX_COORD, value));
    }

    private static TreeOverride safeOverride(
            final Function<ResourceLocation, TreeOverride> overrides,
            final ResourceLocation id) {
        if (overrides == null) {
            return TreeOverride.NONE;
        }
        TreeOverride ov = overrides.apply(id);
        return ov == null ? TreeOverride.NONE : ov;
    }

    private static void relax(final List<MutablePos> nodes) {
        for (int iter = 0; iter < 120; iter++) {
            double maxOverlap = 0.0D;
            for (int i = 0; i < nodes.size(); i++) {
                MutablePos a = nodes.get(i);
                for (int j = i + 1; j < nodes.size(); j++) {
                    MutablePos b = nodes.get(j);
                    double minDist = a.radius + b.radius + NODE_GAP;
                    double dx = b.x - a.x;
                    double dy = b.y - a.y;
                    double distSq = dx * dx + dy * dy;
                    if (distSq >= minDist * minDist) {
                        continue;
                    }
                    double dist = Math.sqrt(distSq);
                    if (dist < 1.0E-6D) {
                        int h = a.id.toString().hashCode() * 31 + b.id.toString().hashCode();
                        double ang = ((h & 0xFFFF) / 65536.0D) * 2.0D * Math.PI;
                        dx = Math.cos(ang);
                        dy = Math.sin(ang);
                        dist = 1.0D;
                    }
                    double overlap = minDist - dist;
                    maxOverlap = Math.max(maxOverlap, overlap);
                    double wSum = a.weight + b.weight;
                    if (wSum <= 0.0D) {
                        continue;
                    }
                    double ux = dx / dist;
                    double uy = dy / dist;
                    double push = overlap * 1.04D;
                    a.x -= ux * push * (a.weight / wSum);
                    a.y -= uy * push * (a.weight / wSum);
                    b.x += ux * push * (b.weight / wSum);
                    b.y += uy * push * (b.weight / wSum);
                }
            }
            for (MutablePos p : nodes) {
                if (p.kind == SkillTreeNode.Kind.NEXUS) {
                    p.x = 0.0D;
                    p.y = 0.0D;
                    continue;
                }
                double r = Math.hypot(p.x, p.y);
                double minR = NEXUS_RADIUS + p.radius + 22.0D;
                if (r < minR) {
                    double ang = r < 1.0E-6D
                            ? ((p.id.toString().hashCode() & 0xFFFF) / 65536.0D) * 2.0D * Math.PI
                            : Math.atan2(p.y, p.x);
                    p.x = Math.cos(ang) * minR;
                    p.y = Math.sin(ang) * minR;
                } else if (r > MAX_WORLD_RADIUS) {
                    p.x = p.x / r * MAX_WORLD_RADIUS;
                    p.y = p.y / r * MAX_WORLD_RADIUS;
                }
            }
            if (maxOverlap < 0.001D && iter >= 8) {
                break;
            }
        }
    }

    private record CycleRepair(Map<ResourceLocation, List<ResourceLocation>> parents, int repairedCount) {
    }

    /** Iterative 3-color DFS; drops deterministic back-edges so the parent relation is always a DAG. */
    private static CycleRepair repairCycles(
            final List<ResourceLocation> sortedIds,
            final Map<ResourceLocation, List<ResourceLocation>> candidates) {
        Map<ResourceLocation, List<ResourceLocation>> result = new LinkedHashMap<>();
        for (ResourceLocation id : sortedIds) {
            result.put(id, new ArrayList<>(candidates.getOrDefault(id, List.of())));
        }
        Map<ResourceLocation, Integer> color = new HashMap<>();
        int[] repaired = {0};
        for (ResourceLocation root : sortedIds) {
            if (color.getOrDefault(root, 0) != 0) {
                continue;
            }
            Deque<ResourceLocation> stack = new ArrayDeque<>();
            Deque<Integer> nextParentIdx = new ArrayDeque<>();
            color.put(root, 1);
            stack.push(root);
            nextParentIdx.push(0);
            while (!stack.isEmpty()) {
                ResourceLocation u = stack.peek();
                int idx = nextParentIdx.pop();
                List<ResourceLocation> uParents = result.get(u);
                if (idx >= uParents.size()) {
                    color.put(u, 2);
                    stack.pop();
                    continue;
                }
                nextParentIdx.push(idx + 1);
                ResourceLocation v = uParents.get(idx);
                int vColor = color.getOrDefault(v, 0);
                if (vColor == 1) {
                    uParents.set(idx, null);
                    repaired[0]++;
                } else if (vColor == 0) {
                    color.put(v, 1);
                    stack.push(v);
                    nextParentIdx.push(0);
                }
            }
        }
        Map<ResourceLocation, List<ResourceLocation>> cleaned = new LinkedHashMap<>();
        for (ResourceLocation id : sortedIds) {
            List<ResourceLocation> list = new ArrayList<>();
            for (ResourceLocation p : result.get(id)) {
                if (p != null) {
                    list.add(p);
                }
            }
            cleaned.put(id, list);
        }
        return new CycleRepair(cleaned, repaired[0]);
    }

    private static final class MutablePos {
        private final ResourceLocation id;
        private final SkillTreeNode.Kind kind;
        private double x;
        private double y;
        private final int radius;
        private final int color;
        private final double weight;

        private MutablePos(
                final ResourceLocation id,
                final SkillTreeNode.Kind kind,
                final double x,
                final double y,
                final int radius,
                final int color,
                final double weight) {
            this.id = id;
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.radius = radius;
            this.color = color;
            this.weight = weight;
        }
    }

    public List<SkillTreeNode> nodes() {
        return nodes;
    }

    public List<SkillTreeNode> runeNodes() {
        return runeNodes;
    }

    public List<SkillTreeEdge> edges() {
        return edges;
    }

    public List<StarKnot> starKnots() {
        return starKnots;
    }

    public Bounds bounds() {
        return bounds;
    }

    public int repairedEdges() {
        return repairedEdges;
    }

    public String signature() {
        return signature;
    }

    public Optional<SkillTreeNode> node(@Nullable final ResourceLocation id) {
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    public List<ResourceLocation> parentsOf(final ResourceLocation id) {
        return parents.getOrDefault(id, List.of());
    }

    /** Returns the node plus every transitive prerequisite (cycle-safe even for foreign graphs). */
    public Set<ResourceLocation> ancestorsOf(final ResourceLocation id) {
        if (!byId.containsKey(id)) {
            return Set.of();
        }
        Set<ResourceLocation> visited = new LinkedHashSet<>();
        Deque<ResourceLocation> queue = new ArrayDeque<>();
        queue.add(id);
        while (!queue.isEmpty()) {
            ResourceLocation current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            queue.addAll(parents.getOrDefault(current, List.of()));
        }
        return Collections.unmodifiableSet(visited);
    }

    /** Topmost interactive node containing the world point (runes take priority over hubs/nexus). */
    public Optional<SkillTreeNode> hitTest(final double worldX, final double worldY, final double slack) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            SkillTreeNode node = nodes.get(i);
            if (node.contains(worldX, worldY, slack)) {
                return Optional.of(node);
            }
        }
        return Optional.empty();
    }

    /**
     * Finds the best node in a cardinal direction for arrow-key / d-pad navigation, preferring small
     * angular deviation first and shorter distance second. Deterministic ties break on node ID.
     */
    public Optional<SkillTreeNode> navigate(
            @Nullable final ResourceLocation fromId,
            final double dirX,
            final double dirY) {
        double dirLen = Math.hypot(dirX, dirY);
        if (dirLen < 1.0E-6D || nodes.isEmpty()) {
            return Optional.empty();
        }
        SkillTreeNode from = fromId == null ? null : byId.get(fromId);
        if (from == null) {
            return Optional.of(nodes.get(0));
        }
        double nx = dirX / dirLen;
        double ny = dirY / dirLen;
        SkillTreeNode best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (SkillTreeNode candidate : nodes) {
            if (candidate.id().equals(from.id())) {
                continue;
            }
            double dx = candidate.x() - from.x();
            double dy = candidate.y() - from.y();
            double dist = Math.hypot(dx, dy);
            if (dist < 1.0E-6D) {
                continue;
            }
            double cos = (dx * nx + dy * ny) / dist;
            if (cos <= 0.35D) {
                continue;
            }
            double score = dist * (2.0D - cos);
            if (score < bestScore - 1.0E-6D
                    || (Math.abs(score - bestScore) <= 1.0E-6D && best != null
                    && candidate.id().toString().compareTo(best.id().toString()) < 0)) {
                bestScore = score;
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }
}
