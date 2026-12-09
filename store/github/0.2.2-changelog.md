## [0.2.2 · Abyssal Constellation Renderer, Single-Bind Atlas & Frame-Rate-Independent UI](https://github.com/thehardysaint/SKYLLA/compare/v0.2.1...v0.2.2) (2026-12-07)

![SKYLLA v0.2.2 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.2/skylla-v0.2.2-constellation.png)

*Discover. Collect. Empower. Transcend.*

A performance, atmosphere, and feel overhaul. The entire 129-node Astral Constellation, Rune Menu, and live Ability HUD now render through a custom batched 2D pipeline with a **single-texture rune icon atlas**, native-refresh-rate spring animation, an eldritch deep-space atmosphere, and heavily reduced per-frame CPU/GC work on both client and server — with **zero gameplay balance changes** and full save compatibility with v0.2.1.

### Highlights

- **~16 batched draw calls** now cover all 129 nodes, edges, halos, coronae, and icons instead of hundreds of per-node buffer flushes.
- **Single-bind atlas:** all 134 built-in GUI icons live in one `576×324` `runes_atlas.png`, so every view shares one texture bind at any zoom.
- **Native-refresh-rate motion:** camera pan, flings, springs, buttons, popovers, and HUD chips advance on the real render delta — equally smooth at 60, 144, or 240+ FPS.
- **Eldritch deep-space atmosphere:** nebula veils, twin Nexus halos, ley-line pulse waves, comet trails, spike coronae, targeting reticles, and a cinematic vignette.
- **Zero gameplay balance changes** and full network/save compatibility with v0.2.1 (protocol `7`).

### Changes

#### Abyssal Constellation Renderer (`SkillTreeView`)

The tree was rebuilt around strict back-to-front painter's-order passes grouped by render type:

- **Eldritch nebula veils:** two slow-drifting parallax planes of tinted void-indigo, violet, crimson, and spectral nebula clouds (`nebula_veil`) on a stable world lattice — no shimmer when panning.
- **Deep-space starfield and LOD grid:** two parallax star layers with sub-pixel twinkle, a smooth level-of-detail grid fading at far zoom (no moiré), axis highlights, and concentric tier orbit rings around the Runic Nexus.
- **Twin Nexus rune halos and ley-line pulse waves:** counter-rotating runic bands (`halo_rune`) encircle the Nexus while soft expanding ley-line waves ripple outward across the five tier rings.
- **Parallax star dust and comet streams:** foreground astral motes (`star_dust`) drift at a closer parallax depth, while owned and active prerequisite branches carry **tapered 4-sample comet trails** that accelerate on your hovered or selected ancestor path and fade at both endpoints.
- **Mythical V spike coronae:** revealed tier-V keystones wear slow-spinning `corona_spikes` sun-rings — bright pink for Mythical, vivid green when active — plus runic bands when hovered, selected, or active.
- **Spring-snapped targeting reticles and shockwave:** hovering or selecting snaps luminous corner-bracket `rune_reticle` brackets into place with a per-node critically damped spring, and selecting fires a brief expanding rune-circle shockwave.
- **Cinematic vignette:** a subtle void-purple edge vignette frames the star chart beneath crisp, backplated labels.

#### Single-Bind Rune Icon Atlas (`RuneIconAtlas` + `RuneAtlasMath`)

- All **134 built-in GUI icons** — **120 runes + `rune_unknown` + 8 category sigils + 5 chest tiers** — are packed into one **576×324 `runes_atlas.png`** (`36px` cells, `2px` transparent gutters) generated reproducibly by `tools/build_icon_atlas.py`.
- Whether you view the whole zoomed-out constellation, the Store grid, Chests, or a stacked HUD, **every built-in icon shares a single texture bind**, and the 2px gutters mean bilinear zoom never bleeds neighbouring glyphs.
- Third-party or addon icons absent from `runes_atlas.index` fall back to batched direct blits, and resource-pack reloads rebuild the index and invalidate resolved icon, category-name, trim, and wrap caches.
- `RuneAtlasMath` parses and validates the index headlessly: missing headers, duplicate IDs, grid overflow, invalid pad/icon geometry, and out-of-bounds UVs all fail loudly.

#### Zero-Flush Batched GUI & HUD Pipeline (`SkyllaRenderTypes` + `GuiDraw`)

- Minecraft 1.20.1's unmanaged `GuiGraphics.fill`/`blit` flush the entire buffer on **every call**. SKYLLA now emits per-vertex ARGB directly into custom `POSITION_COLOR` (`SOLID`) and `POSITION_COLOR_TEX` (`texturedLinear` / `additiveLinear`) render types with bilinear filtering, no back-face culling, and zero `RenderSystem.setShaderColor` churn.
- Miter-joined thick lines, quadratic beziers, octagonal outlines and fills, arcs, gradients, rotated sprites, and glows are emitted without per-segment `PoseStack` rotations.
- **Nest-safe scissor fix:** `GuiDraw.withScissor` flushes pending vertices at **both** scissor boundaries (1.20.1 `applyScissor` only flushes managed buffers) and keeps an allocation-free nested scissor stack, so the interactive minimap clipped inside the canvas restores the outer canvas scissor on exit.

#### Native-Refresh-Rate Motion & Sub-Tick HUD (`UiClock` + `UiAnimMath`)

- **Render-clock camera and springs:** constellation pan, fling inertia, zoom, WASD glide, node hover/selection, buttons, inspector open/switch, popover open, toast arrival, and HUD chip stacking all advance on the real render delta.
- **Stall-safe springs:** exact critically damped harmonic oscillator steps clamp frame deltas to `0.1s`, so alt-tab, window dragging, or debugger pauses never teleport UI elements or overshoot.
- **64-bit coin and payout roll-ups:** the animated Runic Coin balance and Sell payout counters use double-precision damping and snap to the **exact `long`** value even past 16.7M coins, where 32-bit float loses single-coin precision.
- **Sub-tick HUD and Inspector timers:** cooldown readouts and progress bars interpolate with partial ticks when unpaused, freeze cleanly while paused, and never flash `0.0s` on the final active tick.
- **Cohesive transitions:** switching tabs crossfades the header accent with a luminous seam sweep while the view content and widgets rise together by 5px (hitboxes track drawn positions exactly), and the ⚙ Preferences popover slides as one unit with its buttons.
- **Reduced Motion respected everywhere:** ambient drift, rotation, twinkle, comets, and shockwaves freeze, and springs, damping, and scrolls snap instantly.

#### Client Hot-Path & Allocation Cleanup

- **Split filter vs. hover state:** moving the mouse across the 129-node constellation now updates only ancestor-path edge alphas and never re-sorts the 120-rune list or rebuilds search matches.
- **Memoized minimap:** node and edge projections recompute only when the graph or minimap rectangle changes; each frame draws only the live viewport rectangle.
- **Store / Chests / Sell / Inspector / Settings / HUD:** Store prebuilds cards per `(economy, profile revision)` and invalidates filters only on real query/category/sort changes; Sell scans the 36 slots only when the inventory fingerprint changes, caching per-slot `SaleQuote`s; Chests memoize effective `ChestTable` odds per snapshot; header balance/delta/active labels, subtitles, footers, breadcrumbs, and tooltips rebuild only when their inputs change, with `ResourceLocation` comparisons avoiding per-call string allocations.
- **Logout cleanup** clears derived client economy caches, HUD chip animations, session camera memory, and the UI clock.

#### Server Cache Hardening & Fixed

- **Canonical loadout cache and Colossus fix:** `RuneLoadout.forProfile(profile, requireActivation)` caches phased loadouts per `(profile revision, requireActivation, configVersion, overridesVersion)` behind one canonical server-usability predicate and exposes `firstOfMechanic(Phase, RuneMechanic)`. This stops caller-specific predicates from poisoning the shared combat cache and fixes Colossus attribute ticking when Renewal (which sorts earlier in `PASSIVE_ORDER`) is also owned.
- **Memoized economy sync packet:** `EconomyService.createEconomySyncPacket()` reuses one immutable packet until server config, datapack rune overrides, chest tiers, or item-value tables actually change, so 50 simultaneous logins no longer rebuild all 120 listings and value tables each.
- **Versioned config and tuning snapshots:** `SkyllaConfig` resolves `RuntimeSnapshot` and `configVersion()` once per load/reload, and `AbilityTuning` caches its server snapshot while offering pure `defaults()` for unsynced screens.
- **Faster lookups and timers:** `ItemValueService` uses bounded per-item/tag resolution caches, `DiscoveryService` indexes entity/advancement rules and caches fallback pools, and `RuneTriggerEffects` stores per-player cooldown arrays (`Map<UUID, long[]>`) instead of nested string-keyed maps.

### Verification

- **61 automated headless Forge dedicated-server GameTests** (`53` from v0.2.1 plus **8 new v0.2.2 suites**): frame-rate-independent damping (30 vs 240 Hz) and exact 64-bit coin roll-up above 987M coins; spring no-overshoot across 30/60/240 Hz with alt-tab stall clamping, extreme-stiffness snapping, and easing bounds; partial-tick HUD formatting/progress and sub-tick family cooldowns including clock regressions; atmosphere lattice clamping, wrapped angles after 10 hours, comet envelopes, and Nexus pulse waves; the **real shipped `runes_atlas.index`** geometry with all 120 rune + 8 category UV gutters and corrupt-index rejection; loadout cache identity, revision invalidation, activation-mode isolation, and the Colossus `firstOfMechanic` regression; economy sync packet reuse and explicit invalidation without config-version churn; and client `ChestTable`/`listingOrNull`/blacklist memos with the 129-node synced graph and bezier edge endpoint/culling math.
- **`tools/check_static.py`** additionally verifies the 6 new tree sprites (`nebula_veil` 256², `star_dust` 32², `halo_rune` 256², `corona_spikes` 128², `rune_reticle` 64², `vignette` 128²), atlas PNG/index agreement, all 134 atlas entries, and that `UiAnimMath` / `RuneAtlasMath` / `AtmosphereMath` contain zero client-only imports.
- **`tools/verify_release_jar.py`** validates every new class, sprite dimension, and atlas slot bound inside the staged release jar before publishing.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.2-forge-1.20.1.jar`** below and verify it against the attached `.sha256`.
3. Place it in `mods/` on **both client and server** for multiplayer.

**Seamless upgrade from v0.2.1:** drop-in replacement. Player profiles (schema `2`), Sealed Rune tomes, `skylla-server.toml`, `skylla-client.toml`, and datapacks carry over unchanged, and network protocol remains **`7`** — though running the same version on client and server is always recommended. v0.2.0 saves still migrate automatically through the v0.2.1 schema `1` → `2` upgrader.

**Full changelog:** [`v0.2.1...v0.2.2`](https://github.com/thehardysaint/SKYLLA/compare/v0.2.1...v0.2.2)
