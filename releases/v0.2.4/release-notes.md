## [0.2.4 · Zero-Freeze Rune Menu & HUD Performance Hotfix](https://github.com/thehardysaint/SKYLLA/compare/v0.2.3...v0.2.4) (2026-12-07)

![SKYLLA v0.2.4 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.4/skylla-v0.2.4-constellation.png)

*Discover. Collect. Empower. Transcend.*

A client-performance hotfix. It eliminates the render-thread stall and apparent whole-screen freeze when opening the Rune Menu (`L`) — especially on the default 129-node Constellation view — and cuts heavy per-frame CPU, GPU, and disk-I/O churn while the menu, Inspector, Ability HUD, or ⚙ Preferences are active. Every v0.2.3 glass-interface, transparent-HUD, preset, and localization feature is retained with **zero gameplay balance changes**.

### Highlights

- **No more open-time hitch:** the constellation graph is built and relaxed once per rules snapshot instead of twice, and cold string/icon rebuilds are cached.
- **Lower steady-state CPU and GC pressure** from snapshot config reads, stable Inspector buttons, and preserved label caches.
- **Cleaner GPU state:** 2D quads no longer pollute the depth buffer, and hidden full-screen glows plus off-screen atmosphere passes are skipped.
- **Coalesced settings writes:** continuous controls go through a **250 ms** quiet window instead of one synchronous TOML write per drag step.
- **Zero gameplay balance changes.** Network protocol remains **`7`** and profile schema remains **`2`**, so this is a drop-in replacement over v0.2.1–v0.2.3.

### Changes

Profiling the v0.2.2–v0.2.3 UI found **no infinite loop**. The hitch came from four compounding client-side costs landing on the render thread.

#### 1. Instant menu open (no double graph build or cold string/icon rebuild)

- **Single relaxed constellation layout:** `SkillTreeView` previously built a throwaway `SkillTreeGraph.buildDefault()` in its field initializer and then built the graph *again* in `ensureGraph()`. The new **`SkillTreeGraphCache`** memoizes the relaxed 129-node DAG across menu opens and window resizes, keyed by `(economy rules identity, rune count, datapack overrides version)` with lazy category/rune suppliers, and clears on logout.
- **O(1) category chips:** `rebuildToolbar()` checks category hubs already present in the graph instead of running 8 full `RuneRegistry.byCategory` sorts over all 120 runes.
- **Shared presentation tables:** `RuneUiStateCache` publishes immutable tables keyed by `(profile identity, economy identity, resource epoch)`, so reopening against unchanged snapshots no longer re-translates roughly 500 strings. The lazy first atlas load runs before `resourceEpoch` is sampled so it cannot invalidate mid-build.
- **Atlas fast path:** built-in rune and category icons already validated in `RuneIconAtlas` (134 slots) skip about 128 per-file `ResourceManager` pack scans, while addon icons outside the atlas still get the missing-texture check and `rune_unknown` fallback.
- **Correct first-open framing:** `init()` lays out the viewport and minimap **before** `fitAll(true)`; previously the initial fit ran against an empty viewport and silently returned.

#### 2. Lower steady-state CPU & garbage-collection pressure

- **Snapshot config reads:** `SkyllaClientConfig` getters read an immutable volatile `ReadCache` (including `hudKindMask`) invalidated on register, on every setter, on loaded-state transitions, and on Forge `ModConfigEvent` Loading/Reloading/Unloading — removing roughly 100–300 NightConfig map walks per frame from `RuneTheme.surfaceAlpha()`, camera settings, and FX toggles.
- **Stable Inspector buttons:** `RuneInspectorPanel.updateActionButtons` memoizes action state and reuses stable `Component` constants (plus a zero-allocation `listingOrNull`) instead of assigning `Component.empty()` and allocating fresh translatables every frame.
- **Preserved button text caches:** `RuneMenuButton.setMessage` no-ops when the `Component` reference is unchanged, keeping measured plain/trimmed label caches intact across per-frame settings syncs.
- **Header and localization trims:** `RuneMenuScreen` caches subtitle emptiness once per view/revision and refreshes the keybind shortcut label on init and key events rather than every frame; `ClientLang.prefixed` avoids composite-key string concatenation on cache hits; `SkillTreeView` reuses static starfield tables and drops a redundant economy-reference filter invalidation already covered by `graphEpoch`.

#### 3. Clean GPU depth state & culled overdraw (visuals preserved)

- **Colour-only 2D depth masks:** `SOLID`, `texturedLinear`, and `additiveLinear` in `SkyllaRenderTypes` now set `WriteMaskStateShard(true, false)`, matching vanilla GUI/text render types so 2D quads test `LEQUAL` depth without polluting the depth buffer.
- **Hidden full-screen glows skipped:** two full-window outer additive passes are skipped (`HudLayoutMath.outerGlowVisible`) when a ≥90%-opaque shell over the opaque void backdrop hides them, while live-world backdrops and translucent glass panels keep them.
- **FX toggle honoured:** the eight `620×zoom` category hub veils respect **Atmosphere FX**, while active/owned/hover/match node bloom always remains.
- **Bounded lattice and conservative culling:** nebula iteration is capped by actual screen-space cell pitch (`AtmosphereMath.latticeCellSpan`, at most 5×5 cells per parallax layer even on extreme windows or zoom). Completely off-screen Nexus halos, ley-line pulse waves (previously submitted as quads up to 10,000 px across behind scissor), and hub veils are skipped before vertex emission via `AtmosphereMath.glowIntersectsRect`, using the circumscribed corner radius plus a 0.5 px guard for rotated sprites so **every visible quad keeps its exact size, rotation, and UVs**.

#### 4. Coalesced preference saves (no synchronous TOML write per drag step)

- Continuous controls — HUD scale, HUD and menu opacity, max chips, and HUD offset drag/nudge — update memory and the live HUD preview immediately, skip clamped no-op edits, and coalesce `skylla-client.toml` writes behind a **250 ms quiet window**.
- Pending writes flush immediately on preview-drag release, popover close, menu `onClose()`, client tick once quiet, and logout. External TOML reloads cancel stale pending writes, while discrete toggles, cycles, presets, and **Reset All** still save immediately with one write per action.

### Verification

- `tools/check_static.py`: JSON/lang arity, package/import and client-leak audits, pure-math headless checks, catalog/discovery/loot checks, and 134-slot atlas PNG/index validation — **121 Java classes, 942 lang keys**.
- **67 automated Forge dedicated-server GameTests** (`--expected 67` in the Build and Release workflows), adding two regression suites over v0.2.3's 65:
  - `v23_menu_graph_cache_reuses_relaxed_dag_per_rules_snapshot` — single build on first open, zero supplier calls across 64 reopens, a layout signature identical to `buildDefault()`, uncached null-token isolation, and snapshot identity / override-version / rune-count / `clear()` invalidation.
  - `v23_menu_overdraw_culling_lattice_cap_and_ambient_gate` — monotonic hard-capped lattice spans (NaN/degenerate safe), rotated-corner glow culling that never drops a visible corner, inverted-rect and NaN handling, outer-ambient gating at the 90% threshold, and `kindMask` popcount invariants.
- `tools/verify_release_jar.py` audits the manifest and `mods.toml` version `0.2.4`, `SkillTreeGraphCache.class`, `RuneUiStateCache.class`, atlas/sprites, lang keys, and datapack contents inside the published jar.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.4-forge-1.20.1.jar`** below, verify it against the attached `.sha256`, and place it in `mods/` on **both client and server** for multiplayer (recommended so both sides report `0.2.4`).
3. **Seamless upgrade from v0.2.1–v0.2.3:** drop-in replacement; existing `skylla-client.toml` values load unchanged.

Protocol stays **`7`** (v0.2.0 and older use protocol `6` and cannot cross-connect; v0.2.0 profiles and tomes still auto-migrate to schema `2`).

Verify your download with `sha256sum -c skylla-0.2.4-forge-1.20.1.jar.sha256` (or `certutil -hashfile skylla-0.2.4-forge-1.20.1.jar SHA256` on Windows).

**Full changelog:** [`v0.2.3...v0.2.4`](https://github.com/thehardysaint/SKYLLA/compare/v0.2.3...v0.2.4)
