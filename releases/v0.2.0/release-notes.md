## [0.2.0 · Astral Skill Tree & UI Overhaul](https://github.com/thehardysaint/SKYLLA/compare/v0.1.1...v0.2.0) (2026-12-06)

![SKYLLA v0.2.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.0/skylla-v0.2.0-constellation.png)

*Discover. Collect. Empower. Transcend.*

The Rune Menu becomes an **Astral Constellation**. Instead of a list, your collection now lives on a deep-space canvas of nodes, bezier branches, and orbital rings — with an infinite-feeling camera, a unified inspector, redesigned Store/Chests/Sell views, in-menu preferences, and datapack-driven tree overrides.

### Highlights

- **Astral Constellation Skill Tree** replaces the flat list: the Runic Nexus at the centre, four category sigil hubs, outward rune branches, and a dashed Ascension ring linking category keystones.
- **Fluid camera physics** with drag-or-fling panning, cursor-anchored zoom from `0.30x` to `2.40x`, `F` Fit, and exponential `dt` integration that converges identically at 30, 60, and 240 Hz.
- **Unified scrollable Inspector** docked on the right (or presented as a sheet on narrow windows) that never clips descriptions, stats, hints, or lore.
- **Redesigned Store, Chests, and Sell** views with card grids, animated reveal celebrations, and a two-step enchanted Sell All confirmation.
- **In-menu ⚙ Preferences**, a richer adaptive shell, and optional **datapack constellation overrides** synced from the server.

### Changes

#### Astral Constellation Skill Tree (new default Collection view)

- **Infinite-feeling canvas:** a full-window deep-space starfield with two parallax star layers, an adaptive power-of-two LOD grid that never moirés at low zoom, subtle category nebula glows, and orbital rings around the central **Runic Nexus**.
- **Deterministic layout:** Nexus at `(0,0)` → four category sigil hubs (**Vitality**, **Soul**, **Fury**, **Bulwark**) → outward rune branches ordered foundational-to-keystone, connected by border-trimmed outward-bowing quadratic beziers plus a dashed outer **Ascension** ring. Mod-added runes are placed deterministically without overlap.
- **Camera:** drag with left, right, or middle mouse (a 4px click/drag threshold means panning never mis-selects a node) and release to fling with decaying inertia. The mouse wheel zooms around the cursor (`0.30x`–`2.40x`, log-space smoothing); `+`/`-`, the zoom `%` pill, **Fit** (`F`), **Center Active**, and `Home` recenter; NaN/tiny-window guards plus soft and hard radial boundaries pull lost cameras back.
- **Node states at a glance:** active runes glow green with rotating orbital arcs and flowing energy along their prerequisite path, owned runes glow in their accent colour, discovered-but-unowned runes show rarity frames and store prices at zoom, undiscovered runes stay spoiler-safe `???` veils, and server-disabled runes are muted.
- **Search spotlight and category chips:** `/` or `Ctrl+F` focuses search, matches pulse with a violet spotlight while other branches dim, and `Enter` cycles matches by panning and opening the inspector. Category chips (`All`, `Vitality`, `Soul`, `Fury`, `Bulwark`) filter and frame the selected branch.
- **Interactive minimap** in the bottom-right corner with live node states and a viewport rectangle you can click or drag to jump.
- **Keyboard and accessibility:** arrow keys perform spatial node-to-node navigation (weighted by angle and distance with deterministic tie-breaks), **WASD** pans, **Space** toggles activation of the selected owned rune, **Tab** switches views, `F1`–`F4` jump to Tree/Store/Chests/Sell, **List** toggle switches to a sortable keyboard-friendly list with the same inspector, and **Reduced Motion** disables inertia, pulses, twinkle, and particles.

#### Unified Scrollable Rune Inspector

- Docked right on wide windows (`≥480px`) and a dismissible sheet on narrow ones, pre-measuring wrapped text only when selection, revision, or width changes (zero per-frame word-wrap layout) with a mouse-wheel scrollbar.
- **Rune view:** live server-tuned stat lines, projectile rule, live **Aegis cooldown** and **Bloodrush surge** bars, discovery hints, price/balance-after/missing-coins lines, and lore.
- **Nexus view:** owned/discovered/active mastery bars, lifetime earned/spent coins, and clickable per-category branch mastery.
- **Category view:** branch description, ownership bar, and a clickable roster of every rune in the branch.
- **Unified actions:** Activate/Deactivate owned runes, jump to the Store to reveal an undiscovered rune's inscription, buy directly from the inspector, and **Center** the selected node.

#### Store, Chests & Sell Redesigns

- **Rune Store:** responsive multi-column card grid with 32×32 icons, affordability tracks, owned/free/missing-coins states, sort cycling, category chips, and the shared inspector.
- **Rune Chests:** responsive tier cards (left column on wide screens, horizontal strip on narrow), live effective rune-chance bars, scissored exact-odds breakdowns using overflow-safe `ChestService.percentOf`, and an animated **reveal celebration** (octagonal shockwave + sparkle burst + challenge chime) with an **Inspect Rune →** button that jumps to the unlocked rune.
- **Runic Exchange (Sell):** inventory valuations compute once per tick instead of scanning all 36 slots multiple times per frame; crisp slot frames with gold sellable pips, darkened unsellable veils, enlarged previews, unit/stack/durability quotes, and a sellable summary strip.
- **Two-step enchanted Sell All confirmation:** when `allowEnchantedItems = true` and enchanted stacks would be included, bulk selling needs a second confirming click within 4 seconds, and any inventory or payout change disarms it immediately. Server-side protections are unchanged.

#### In-Menu Preferences & Upgraded Ability HUD

- Click **⚙** in the header to change settings live (persisted immediately to `config/skylla-client.toml`): **HUD Corner** (Bottom Right · Bottom Left · Top Left · Top Right), **HUD Scale** (`0.75x`–`1.50x` in crisp `0.25` steps) with **Reset Pos**, **Show Ability HUD**, **Compact Icon-Only HUD** (24×24 chips with octagonal cooldown arcs and timers), **Show Aegis When Ready** (a brief flash when it becomes ready), **Reduced Motion**, **Remember Tree Camera** (kept until logout), and **Show Node Labels**.
- **Adaptive shell** from tiny windows (`<280×200`) through 4K: compact header, bottom navigation strip, stacked Sell grid, and horizontal chest tiers activate automatically without overlapping regions.

#### Datapack Constellation Overrides (protocol `6`)

Server datapacks can place runes or rewire prerequisite edges in `data/<namespace>/skylla/runes/<rune>.json`:

```json
{
  "enabled": true,
  "store_purchasable": true,
  "store_price": 750,
  "discovery_hint": "rune.skylla.lifesteal.hint",
  "skill_tree": {
    "x": -320,
    "y": -260,
    "parents": ["skylla:tree/category/vitality", "skylla:stoneguard"]
  }
}
```

- Flat `tree_x`, `tree_y`, and `tree_parents` keys are also accepted.
- Coordinates clamp to `[-2800, 2800]`, up to 8 unique parents are kept, and self-loops, unknown targets, and cycles are stripped or repaired deterministically via iterative 3-colour DFS so malformed datapacks can never hang traversal or desync clients. Layout changes are **visual-only** — gameplay ownership and activation are unaffected.

### Fixed

- **`L` no longer closes the menu mid-search:** `SkyllaClientEvents` checks whether a text box has focus before closing, so typing `lifesteal` is safe even before focus settles.
- **Search focus survives rebuilds:** switching Tree/List, resizing, or receiving a live economy/datapack sync preserves search text, focus, and caret position.
- **Safe widget lifecycle:** view switches and button-triggered mode changes defer widget replacement out of click dispatch via `Screen.removeWidget` plus idempotent reattachment of cached view widgets on resize.
- **Optimized render loop:** graph layout, edge visuals, search spotlight, and ancestor paths rebuild only when inputs change; off-screen nodes, edges, and star knots are frustum-culled in O(1); bezier tessellation adapts to on-screen length; labels always draw at native GUI scale.
- **Bounded caches:** a 256-entry LRU cache for wrapped inspector text, a per-revision rune visual-state cache, and tinted sprite blits that flush around `RenderSystem.setShaderColor` so vanilla batching never inherits a stale tint. Zero-area or inverted scissor rectangles are skipped safely.

### Verification

- `tools/check_static.py`: **105 Java classes** checked for JSON syntax, package/import resolution, client-only import leaks, the client `SkyllaConfig` desync guard, all 345 `en_us.json` keys and format argument counts, item/chest/loot/GLM schemas, **9 new constellation/category PNG sprites** (IHDR dimensions), pure-headless math isolation, and duplicate `@GameTest` detection.
- Headless Forge dedicated server: **43/43 automated GameTests** (+10 new tests covering deterministic default tree layout, 36-node coincident collision with 3-cycle/self-loop repair, spatial navigation and culling, camera round-trips/anchored zoom/NaN guards, 30 Hz vs 120 Hz convergence with soft/hard bounds, minimap round-trip and starfield LOD, HUD anchors/scales on 80×60–427×240 windows, coin formatting with `Long.MIN_VALUE` delta safety, enchanted Sell All confirm expiry/disarm, protocol-6 wire round-trip, and spoiler-safe spotlight filtering).
- The release workflow additionally asserts all new tree/camera/view classes and UI sprites inside the reobfuscated jar before attaching the jar and SHA-256 checksum.
- Headless CI cannot open an OpenGL window, so an interactive client pass (drag/zoom feel, GUI scale 1–4, modded HUD overlap) and a 2-player SMP smoke test remain recommended before modpack distribution.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.0-forge-1.20.1.jar`** below and verify it against the attached `.sha256`.
3. Place it in `mods/` on **both client and server**.

> **⚠ Breaking:** network protocol is now `6` (v0.1.x and v0.2.0 cannot cross-connect) because `S2CSyncEconomyPacket` now carries optional server datapack constellation overrides. Existing profiles, `skylla-server.toml`, and `config/skylla-client.toml` upgrade automatically, and new `[hud]`/`[ui]` keys are written with defaults on first load.

**Full changelog:** [`v0.1.1...v0.2.0`](https://github.com/thehardysaint/SKYLLA/compare/v0.1.1...v0.2.0)
