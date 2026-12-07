# SKYLLA v0.2.0 — Astral Skill Tree & UI Overhaul

![SKYLLA v0.2.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.0/skylla-v0.2.0-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA is a vanilla+ Rune Collection & Ability System for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
Version **0.2.0** is a dedicated UI/UX overhaul: the fixed-size Rune Menu is replaced by a full-window,
infinite-like **Astral Constellation skill tree** with smooth pan/zoom physics, energy-flow prerequisite
curves, search spotlighting, a live minimap, an accessible List fallback, a unified scrollable rune
inspector, redesigned Store/Chests/Sell views, and an in-menu Preferences popover backed by
`skylla-client.toml`. **All gameplay, economy, and server validation remain 100% server-authoritative.**

## Installation & Compatibility
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.0-forge-1.20.1.jar`** below and verify it against the attached `.sha256` file.
3. Place it in `mods/` on **both client and server**. Network protocol is bumped to **`6`** (v0.1.x and
   v0.2.0 cannot cross-connect) because `S2CSyncEconomyPacket` now carries optional server datapack
   constellation layout overrides.
4. Existing player profiles, `skylla-server.toml`, and `config/skylla-client.toml` upgrade automatically;
   new `[hud]` / `[ui]` client preferences are written with defaults on first load.

## New Features

### 🌌 Astral Constellation Skill Tree (new default Collection view)
- **Infinite-feeling canvas:** full-window deep-space starfield with two parallax star layers, an adaptive
  power-of-two LOD grid (never moirés at low zoom), subtle category nebula glows, and orbital rings around
  the central **Runic Nexus**.
- **Deterministic constellation layout:** Nexus at `(0,0)` → four category sigil hubs (**Vitality**,
  **Soul**, **Fury**, **Bulwark**) → outward rune branches ordered from foundational to keystone rarity,
  connected by border-trimmed, outward-bowing quadratic bezier edges plus a dashed outer **Ascension** ring
  linking category keystones. Mod-added runes are placed deterministically without overlapping existing
  nodes.
- **Fluid camera physics:**
  - Drag with **left, right, or middle mouse** (click vs. drag separated by a 4px threshold so panning
    never mis-selects a node); release flings with decaying inertia.
  - **Mouse wheel** zooms around the cursor (`0.30x`–`2.40x`, log-space perceptually uniform smoothing);
    `+` / `-`, zoom `%` pill, **Fit** (`F`), **Center Active**, and `Home` recentering.
  - Exponential `dt` integration converges identically at 30/60/240 Hz; NaN/tiny-window guards and soft +
    hard radial boundaries gently pull lost cameras back toward the constellation.
- **Rich node states at a glance:** active runes glow green with rotating orbital arcs and flowing energy
  particles along their prerequisite path; owned runes glow in their accent color; discovered-but-unowned
  runes show rarity frames and store prices when zoomed in; undiscovered runes stay spoiler-safe `???`
  veiled silhouettes; server-disabled runes are muted.
- **Search spotlight & category jump chips:** `/` or `Ctrl+F` focuses search; matching runes pulse with a
  violet spotlight while non-matching branches dim, and `Enter` / `↵` cycles through matches, panning and
  opening the inspector automatically. Category chips (`All`, `Vitality`, `Soul`, `Fury`, `Bulwark`)
  filter and frame the selected branch.
- **Interactive minimap:** bottom-right constellation map with live node states and viewport rectangle;
  click or drag anywhere on it to jump across large trees.
- **Full keyboard & accessibility support:**
  - **Arrow keys** perform spatial node-to-node navigation (weighted by angle + distance, deterministic
    tie-breaks); **WASD** pans smoothly; **Space** toggles activation of an owned selected rune; **Tab**
    switches top-level views; `F1`–`F4` jump directly to Tree / Store / Chests / Sell.
  - **List toggle** switches Collection to a sortable, screen-reader/keyboard-friendly list with the same
    shared inspector.
  - **Reduced Motion** preference disables camera inertia, pulsing glows, twinkle, and energy particles.

### 🔎 Unified Scrollable Rune Inspector
- Docked on the right on wide windows (`≥480px`) and presented as a dismissible sheet on narrow windows.
- Pre-measures wrapped text blocks whenever selection/revision/width changes (zero per-frame word-wrap
  layout), with a mouse-wheel scrollbar so long descriptions, stat lists, hints, and lore never clip.
- **Rune view:** live server-tuned stat lines, projectile rule, live **Aegis cooldown** and **Bloodrush
  surge** progress bars, discovery hints, price/balance-after/missing-coins lines, and lore.
- **Nexus view:** owned/discovered/active mastery bars, lifetime earned/spent coins, and clickable
  per-category branch mastery bars.
- **Category view:** branch description, ownership bar, and a clickable roster of every rune in the branch.
- **Unified actions:** Activate / Deactivate owned runes, jump straight to the Store to reveal an
  undiscovered store rune's inscription, or buy directly from the inspector; **Center** re-focuses the
  node on the canvas.

### 🏪 Store, 🎲 Chests & 💰 Sell Redesigns
- **Rune Store:** responsive multi-column card grid with 32×32 icons, affordability progress tracks,
  owned/free/missing-coins states, sort cycling, category chips, and the shared inspector.
- **Rune Chests:** responsive tier cards (left column on wide screens, horizontal strip on narrow ones)
  showing live effective rune chance bars; scissored exact-odds breakdown using overflow-safe
  `ChestService.percentOf`; and an animated constellation **reveal celebration** (expanding octagonal
  shockwave + sparkle burst + challenge chime) with a one-click **Inspect Rune →** button that jumps
  straight to the unlocked rune on your skill tree.
- **Runic Exchange (Sell):**
  - Inventory valuations are computed **once per tick** instead of scanning all 36 slots multiple times
    per frame.
  - Crisp slot frames with gold sellable pips, darkened unsellable veils, enlarged selected-item preview,
    unit/stack/durability quotes, and sellable summary strip.
  - **Two-step enchanted Sell All confirmation:** on servers with `allowEnchantedItems = true`, bulk
    selling while enchanted stacks would be included requires a confirming second click within 4 seconds;
    any inventory/payout change disarms it immediately. Server-side protection remains unchanged.

### ⚙️ In-Menu Preferences & Upgraded Ability HUD
- Click **⚙** in the header to change settings live (persisted immediately to `config/skylla-client.toml`):
  - **HUD Corner:** Bottom Right · Bottom Left · Top Left · Top Right.
  - **HUD Scale:** `0.75x`–`1.50x` in crisp `0.25` steps; **Reset Pos** clears manual offsets.
  - **Show Ability HUD**, **Compact Icon-Only HUD** (24×24 chips with octagonal cooldown arcs + timer),
    **Show Aegis When Ready** (off hides Aegis until it procs; brief flash on ready).
  - **Reduced Motion**, **Remember Tree Camera** (restores pan/zoom across menu openings until logout),
    **Show Node Labels**.
- Adaptive shell handles GUI scales from tiny (`<280×200`) through 4K: compact header, bottom navigation
  strip, stacked Sell grid, and horizontal chest tiers activate automatically without overlapping regions.

### 🧩 Datapack Constellation Overrides (synced via protocol `6`)
Server datapacks can optionally place runes or rewire prerequisite edges in
`data/<namespace>/skylla/runes/<rune>.json`:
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
- Coordinates clamp to `[-2800, 2800]`; up to 8 unique parents are kept; self-loops, unknown targets, and
  cycles are stripped/repaired deterministically via iterative 3-color DFS so malformed datapacks can never
  hang traversal or desync clients. Layout changes are **visual-only** — gameplay ownership/activation is
  unaffected.

## Bug Fixes & Performance
- **Fixed `L` keybind closing the menu mid-search:** `SkyllaClientEvents` now checks whether a text box has
  focus before closing the menu when `L` is pressed (typing `lifesteal` is safe even before focus settles).
- **Search focus survives rebuilds:** switching Tree/List, resizing, or receiving a live economy/datapack
  sync preserves search text, focus, and caret position.
- **Safe widget lifecycle:** view switches and button-triggered mode changes defer widget replacement out of
  click dispatch via `Screen.removeWidget` + idempotent reattachment of cached view widgets on resize.
- **Optimized render loop:**
  - Graph layout, edge visuals, search spotlight, and ancestor paths rebuild only when inputs change.
  - Off-screen nodes, edges, and star knots are frustum-culled in O(1); bezier tessellation adapts to
    on-screen length; labels always draw at native GUI scale.
  - Bounded 256-entry LRU cache for wrapped inspector text; per-revision rune visual-state cache; tinted
    sprite blits flush around `RenderSystem.setShaderColor` so vanilla batching never inherits stale tint.
  - Zero-area or inverted scissor rectangles are skipped safely.

## Verification
- `tools/check_static.py`: **105 Java classes** checked — JSON syntax, package/import resolution,
  client-only import leaks, client `SkyllaConfig` desync guard, all 345 `en_us.json` keys & format
  argument counts, item/chest/loot/GLM schemas, **9 new constellation/category PNG sprites** (IHDR
  dimensions), pure-headless math isolation, and duplicate `@GameTest` detection.
- Headless Forge dedicated server: **43/43 automated GameTests** (+10 new tests covering deterministic
  default tree layout, 36-node coincident collision + 3-cycle/self-loop repair, spatial navigation &
  culling, camera round-trips/anchored zoom/NaN guards, 30 Hz vs 120 Hz convergence & soft/hard bounds,
  minimap round-trip & starfield LOD, HUD anchors/scales on 80×60–427×240 windows, coin formatting &
  `Long.MIN_VALUE` delta safety, enchanted Sell All confirm expiry/disarm, protocol v6 wire round-trip,
  and spoiler-safe spotlight filtering).
- Release workflow additionally asserts all new tree/camera/view classes and UI sprites inside the
  reobfuscated jar before attaching the jar and SHA-256 checksum.
- Note: headless CI cannot open an OpenGL window; an interactive client pass (drag/zoom feel, GUI scale 1–4,
  modded HUD overlap) and a 2-player SMP smoke test are still recommended before modpack distribution.
