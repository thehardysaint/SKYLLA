# SKYLLA v0.2.2 — Abyssal Constellation Renderer, Single-Bind Atlas & Frame-Rate-Independent UI

![SKYLLA v0.2.2 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.2/skylla-v0.2.2-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA **0.2.2** is a performance, atmosphere, and feel overhaul for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
The entire 129-node Astral Constellation, Rune Menu, and live Ability HUD now render through a custom batched 2D
render pipeline with a **single-texture rune icon atlas**, native-refresh-rate spring animation, an eldritch
deep-space atmosphere, and heavily reduced per-frame CPU/GC work on both client and server — with **zero gameplay
balance changes** and **full network/save compatibility with v0.2.1** (protocol **`7`**).

## Installation & Compatibility
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.2-forge-1.20.1.jar`** below and verify it against the attached `.sha256` file.
3. Place it in `mods/` on **both client and server** for multiplayer.
4. **Seamless upgrade from v0.2.1:** drop-in replacement. Player profiles (schema `2`), Sealed Rune tomes,
   `skylla-server.toml`, `skylla-client.toml`, and datapacks carry over unchanged. Network protocol remains **`7`**,
   though running the same version on client and server is always recommended. *(v0.2.0 saves still migrate
   automatically through the v0.2.1 schema `1` → `2` upgrader.)*

## ✨ What's New

### 🌌 Abyssal Constellation Renderer (`SkillTreeView`)
The skill tree has been rebuilt around strict back-to-front painter's-order passes grouped by render type, so all
129 nodes, edges, halos, coronae, and icons draw in **~16 batched draw calls** instead of hundreds of per-node buffer
flushes — while looking dramatically richer:
- **Eldritch nebula veils:** two slow-drifting parallax planes of tinted void-indigo, violet, crimson, and spectral
  nebula clouds (`nebula_veil`) on a stable world lattice — no shimmer when panning.
- **Deep-space starfield & LOD grid:** two parallax star layers with sub-pixel twinkle, smooth level-of-detail grid
  fading at far zoom (no moiré), axis highlights, and concentric tier orbit rings around the Runic Nexus.
- **Twin Nexus rune halos & ley-line pulse waves:** counter-rotating runic bands (`halo_rune`) encircle the Runic
  Nexus while soft expanding ley-line waves ripple outward across the five tier rings.
- **Parallax star dust & comet streams:** foreground astral motes (`star_dust`) drift at a closer parallax depth;
  owned and active prerequisite branches carry **tapered 4-sample comet trails** that accelerate on your hovered or
  selected ancestor path and fade smoothly at both endpoints.
- **Mythical V spike coronae:** revealed tier-V keystones wear slow-spinning `corona_spikes` sun-rings — bright pink
  for Mythical, vivid green when active — plus runic bands when hovered, selected, or active.
- **Spring-snapped targeting reticles & shockwave:** hovering or selecting a node snaps luminous corner-bracket
  `rune_reticle` brackets into place with an individual per-node critically damped spring; selecting fires a brief
  expanding rune-circle shockwave.
- **Cinematic vignette:** a subtle void-purple edge vignette frames the star-chart beneath crisp, backplated labels.

### 🖼️ Single-Bind Rune Icon Atlas (`RuneIconAtlas` + `RuneAtlasMath`)
- All **134 built-in GUI icons** — **120 runes + `rune_unknown` + 8 category sigils + 5 chest tiers** — are packed
  into one **576×324 `runes_atlas.png`** (`36px` cells, `2px` transparent gutters) generated reproducibly by
  `tools/build_icon_atlas.py`.
- Whether you view the whole zoomed-out constellation, the Store grid, Chests, or a stacked HUD, **every built-in
  icon shares a single texture bind**. Bilinear zoom never bleeds neighboring glyphs thanks to the 2px gutters.
- Third-party / addon icons absent from `runes_atlas.index` automatically fall back to batched direct blits.
  Resource-pack reloads rebuild the index and invalidate resolved icon, category-name, trim, and wrap caches.
- `RuneAtlasMath` parses and validates the index headlessly (missing header, duplicate IDs, grid overflow, invalid
  pad/icon geometry, and out-of-bounds UVs all fail loudly).

### ⚡ Zero-Flush Batched GUI & HUD Pipeline (`SkyllaRenderTypes` + `GuiDraw`)
- Minecraft 1.20.1's unmanaged `GuiGraphics.fill` / `blit` flush the entire buffer on **every call**. SKYLLA's menu
  and HUD now emit per-vertex ARGB directly into custom `POSITION_COLOR` (`SOLID`) and `POSITION_COLOR_TEX`
  (`texturedLinear` / `additiveLinear`) render types — bilinear filtering, no back-face culling, and zero
  `RenderSystem.setShaderColor` churn.
- Miter-joined thick lines, quadratic beziers, octagonal outlines/fills, arcs, gradients, rotated sprites, and glows
  are all emitted without per-segment `PoseStack` rotations.
- **Nest-safe scissor fix:** `GuiDraw.withScissor` explicitly flushes pending vertices at **both** scissor boundaries
  (1.20.1 `applyScissor` only flushes managed buffers) and maintains an allocation-free nested scissor stack so the
  interactive minimap clipped inside the canvas restores the outer canvas scissor on exit.

### 🌊 Native-Refresh-Rate Motion & Sub-Tick HUD (`UiClock` + `UiAnimMath`)
- **Render-clock camera & springs:** constellation pan, fling inertia, zoom, WASD glide, node hover/selection,
  buttons, inspector open/switch, popover open, toast arrival, and HUD chip stacking all advance on the real render
  delta instead of 20 Hz ticks — equally smooth at 60, 144, or 240+ FPS.
- **Stall-safe springs:** exact critically damped harmonic oscillator steps clamp frame deltas to `0.1s` so alt-tab,
  window dragging, or debugger pauses never teleport UI elements across the screen, and never overshoot.
- **64-bit coin & payout roll-ups:** animated Runic Coin balance and Sell payout counters use double-precision
  damping and snap to the **exact `long` value** even past 16.7M coins (where 32-bit float loses single-coin
  precision).
- **Sub-tick HUD & Inspector timers:** cooldown readouts and progress bars interpolate smoothly with partial ticks
  when unpaused, freeze cleanly while paused, and never flash `0.0s` on the final active tick.
- **Cohesive transitions:** switching tabs crossfades the header accent with a luminous seam sweep while the view
  content and its widgets rise together by 5px (hitboxes track drawn positions exactly); the ⚙ Preferences popover
  and its toggle buttons slide as one unit.
- **Reduced Motion respected everywhere:** freezes ambient drift/rotation/twinkle/comets/shockwaves and snaps
  springs, damping, and scrolls instantly.

### 🧹 Client Hot-Path & Allocation Cleanup
- **Split filter vs. hover state:** moving your mouse across the 129-node constellation now updates only ancestor-path
  edge alphas — hovering never re-sorts the 120-rune list or rebuilds search matches.
- **Memoized minimap:** node/edge minimap projections recompute only when the graph or minimap rectangle changes;
  each frame draws only the live camera viewport rectangle.
- **Store / Chests / Sell / Inspector / Settings / HUD:**
  - Store prebuilds cards per `(economy, profile revision)` and invalidates filters only when query/category/sort
    actually changes.
  - Sell scans the 36 inventory slots only when the inventory fingerprint changes, caches per-slot `SaleQuote`s, and
    rebuilds button states only on change.
  - Chests memoize effective `ChestTable` odds per snapshot and cache per-tier card strings/icons.
  - Header balance/delta/active labels, subtitles, footers, breadcrumbs, and hover tooltips are cached and rebuilt
    only when their underlying inputs change; `ResourceLocation` comparisons avoid per-call string allocations.
  - Logging out clears derived client economy caches, HUD chip animations, session camera memory, and the UI clock.

### 🛡️ Server Cache Hardening & Bug Fixes
- **Canonical loadout cache + Colossus fix:** `RuneLoadout.forProfile(profile, requireActivation)` caches phased
  loadouts per `(profile revision, requireActivation, configVersion, overridesVersion)` using one canonical
  server-usability predicate, and exposes `firstOfMechanic(Phase, RuneMechanic)`. This both prevents caller-specific
  predicates from poisoning the shared combat cache and fixes Colossus attribute ticking when Renewal (which sorts
  earlier in `PASSIVE_ORDER`) is also owned.
- **Memoized economy sync packet:** `EconomyService.createEconomySyncPacket()` reuses one immutable packet until
  server config, datapack rune overrides, chest tiers, or item-value tables actually change — 50 players joining at
  once no longer rebuild all 120 listings and value tables per login.
- **Versioned config & tuning snapshots:** `SkyllaConfig` resolves `RuntimeSnapshot` + `configVersion()` once per
  load/reload; `AbilityTuning` caches its server snapshot and offers pure `defaults()` for unsynced screens.
- **Faster lookups & timers:** `ItemValueService` uses bounded per-item/tag resolution caches, `DiscoveryService`
  indexes entity/advancement rules and caches fallback pools, and `RuneTriggerEffects` stores per-player cooldown
  arrays (`Map<UUID, long[]>`) instead of nested string-keyed maps.

## ✅ Verification
- **61 automated headless Forge dedicated-server GameTests** (`53` from v0.2.1 **+ 8 new v0.2.2 suites**):
  - frame-rate-independent damping (30 vs 240 Hz) & exact 64-bit coin roll-up above 987M coins
  - spring no-overshoot across 30/60/240 Hz, alt-tab stall clamping, extreme-stiffness snapping & easing bounds
  - partial-tick HUD formatting/progress & sub-tick family cooldown countdowns (including clock regressions)
  - atmosphere lattice clamping, wrapped angles after 10 hours, comet envelopes & Nexus pulse waves
  - **real shipped `runes_atlas.index`** geometry, all 120 rune + 8 category UV gutters, and corrupt-index rejection
  - loadout cache identity, revision invalidation, activation-mode isolation & Colossus `firstOfMechanic` regression
  - economy sync packet reuse & explicit invalidation without config-version churn
  - client `ChestTable` / `listingOrNull` / blacklist memos, 129-node synced graph & bezier edge endpoint/culling math
- **`tools/check_static.py`** additionally verifies the 6 new tree sprites (`nebula_veil` 256², `star_dust` 32²,
  `halo_rune` 256², `corona_spikes` 128², `rune_reticle` 64², `vignette` 128²), atlas PNG/index agreement, all 134
  atlas entries, and that `UiAnimMath` / `RuneAtlasMath` / `AtmosphereMath` contain zero client-only imports.
- **`tools/verify_release_jar.py`** validates every new class, sprite dimension, and atlas slot bound inside the
  staged release jar before publishing.
