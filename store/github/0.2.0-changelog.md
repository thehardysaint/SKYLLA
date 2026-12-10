## [0.2.0] - 2026-12-06

![SKYLLA v0.2.0](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.0/skylla-v0.2.0-constellation.png)

The Rune Menu becomes an **Astral Constellation**: the rune list becomes a pannable, zoomable deep-space graph with a unified inspector, redesigned Store, Chests and Sell views, in-menu preferences and datapack-driven layout overrides.

### Constellation

- Replace the flat list with the **Astral Constellation** — the Runic Nexus at the centre, four category sigil hubs, outward rune branches, and a dashed Ascension ring linking category keystones.
- Add a deterministic layout: Nexus at `(0,0)`, hubs per category, runes ordered foundational-to-keystone, joined by border-trimmed outward-bowing quadratic beziers. Mod-added runes are placed deterministically without overlap.
- Add a full-window deep-space canvas with two parallax star layers, a power-of-two LOD grid that never moirés, category nebula glows and orbital rings.
- Add camera physics: drag with any mouse button (4px click/drag threshold), release to fling with decaying inertia, wheel zoom around the cursor from `0.30x` to `2.40x`, `+`/`-`, the zoom pill, **Fit** (`F`), **Center Active**, `Home`, and `dt` integration that converges identically at 30, 60 and 240 Hz.
- Show node state at a glance: active runes glow green with orbital arcs and energy flowing along their prerequisite path, owned runes glow in their accent colour, discovered runes show rarity frames and prices at zoom, undiscovered runes stay `???`, and server-disabled runes are muted.
- Add search spotlighting (`/` or `Ctrl+F`, `Enter` cycles matches) and category chips that filter and frame the selected branch.
- Add an interactive bottom-right minimap with live node states and a draggable viewport rectangle.
- Add keyboard navigation: arrows move spatially between nodes, **WASD** pans, **Space** toggles the selected owned rune, **Tab** switches views, `F1`–`F4` jump to Tree/Store/Chests/Sell, **List** switches to a sortable list with the same inspector, and **Reduced Motion** disables inertia, pulses, twinkle and particles.

### Inspector

- Add one scrollable **Inspector**, docked right on windows ≥480px wide and a dismissible sheet on narrow ones, with a mouse-wheel scrollbar and a 256-entry LRU cache for wrapped text.
- Show live server-tuned stat lines, the projectile rule, Aegis cooldown and Bloodrush surge bars, discovery hints, prices and lore for runes; mastery bars and lifetime coins for the Nexus; and branch mastery plus a clickable roster for categories.
- Activate and deactivate owned runes, jump to the Store to reveal an undiscovered rune, buy directly from the Inspector, and centre the selected node.

### Store, Chests & Sell

- Redesign the **Rune Store** as a responsive card grid with 32×32 icons, affordability tracks, owned/free/missing-coins states, sort cycling, category chips and the shared Inspector.
- Redesign **Rune Chests** with responsive tier cards, live rune-chance bars, scissored exact-odds breakdowns and an animated reveal celebration that offers **Inspect Rune →**.
- Redesign the **Runic Exchange** (Sell) with gold sellable pips, darkened unsellable veils, enlarged previews and unit/stack/durability quotes; valuations now compute once per tick instead of scanning all 36 slots repeatedly per frame.
- Require a second confirming click within 4 seconds for **Sell All** when `allowEnchantedItems = true` and enchanted stacks would be included; any inventory or payout change disarms it.

### Preferences & interface

- Add in-menu **⚙ Preferences**, persisted immediately to `config/skylla-client.toml`: HUD Corner, HUD Scale (`0.75x`–`1.50x`), Reset Pos, Show Ability HUD, Compact Icon-Only HUD, Show Aegis When Ready, Reduced Motion, Remember Tree Camera and Show Node Labels.
- Adapt the shell from tiny windows (<280×200) through 4K: compact header, bottom navigation strip, stacked Sell grid and horizontal chest tiers.

### Datapacks

- Add server datapack overrides in `data/<namespace>/skylla/runes/<rune>.json` under `skill_tree` (`x`, `y`, `parents`), with the flat `tree_x`, `tree_y` and `tree_parents` keys also accepted.
- Clamp coordinates to `[-2800, 2800]`, keep up to 8 unique parents, and strip or repair self-loops, unknown targets and cycles via iterative 3-colour DFS. Layout changes are visual-only.

### Fixed

- Stop `L` from closing the menu mid-search, and keep search text, focus and caret position across view switches, resizes and live syncs.
- Defer widget replacement out of click dispatch (`Screen.removeWidget` plus idempotent reattachment), so view switches and mode changes cannot corrupt the widget list.
- Rebuild layout, edge visuals, spotlight and ancestor paths only when inputs change, frustum-cull off-screen nodes and edges in O(1), and adapt bezier tessellation to on-screen length.
- Skip zero-area or inverted scissor rectangles and flush around `RenderSystem.setShaderColor` so vanilla batching never inherits a stale tint.

### Compatibility

- Change the network protocol to `6` (v0.1.x and v0.2.0 cannot cross-connect) because `S2CSyncEconomyPacket` now carries the optional constellation overrides.
- Existing profiles, `skylla-server.toml` and `config/skylla-client.toml` upgrade automatically; new `[hud]` and `[ui]` keys are written with defaults.

### Downloads

- **Forge:** `skylla-0.2.0-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
