## [0.2.2] - 2026-12-07

![SKYLLA v0.2.2](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.2/skylla-v0.2.2-constellation.png)

A performance and atmosphere overhaul: the whole menu and HUD render through a custom batched 2D pipeline with a single-texture icon atlas and native-refresh-rate motion, while per-frame CPU and GC work drop on both client and server.

### Rendering

- Replace per-call `GuiGraphics.fill`/`blit` with a zero-flush pipeline that emits per-vertex ARGB into custom `POSITION_COLOR` and `POSITION_COLOR_TEX` render types with bilinear filtering, no back-face culling and no `RenderSystem.setShaderColor` churn — roughly **16 batched draw calls** cover all 129 nodes, edges, halos, coronae and icons.
- Draw miter-joined thick lines, quadratic beziers, octagonal outlines and fills, arcs, gradients, rotated sprites and glows without per-segment `PoseStack` rotations.
- Pack all **134 built-in GUI icons** (120 runes, `rune_unknown`, 8 category sigils, 5 chest tiers) into one **576×324 `runes_atlas.png`** with 36px cells and 2px gutters, generated reproducibly by `tools/build_icon_atlas.py`, so every view shares a single texture bind at any zoom.
- Fall back to batched direct blits for addon icons missing from the atlas index, and rebuild the index and dependent caches on resource-pack reload.

### Atmosphere

- Add two drifting parallax nebula planes on a stable world lattice, two star layers with sub-pixel twinkle, a smooth LOD grid with axis highlights, and concentric tier orbit rings.
- Add twin counter-rotating Nexus rune halos and expanding ley-line pulse waves, foreground star dust, and tapered comet trails along the hovered or selected ancestor path.
- Add slow-spinning spike coronae on revealed tier-V keystones (pink for Mythical, green when active), spring-snapped targeting reticles, a selection shockwave, and a cinematic edge vignette.

### Motion & HUD

- Advance camera pan, flings, springs, buttons, popovers, toasts and HUD chips on the real render delta, so motion is equally smooth at 60, 144 and 240+ FPS.
- Clamp frame deltas to `0.1s` for critically damped springs, so alt-tab, window dragging or a debugger pause never teleports or overshoots UI elements.
- Use 64-bit animated counters for coins and Sell payouts that snap to the exact `long` value past 16.7M coins.
- Interpolate HUD and Inspector countdowns with partial ticks when unpaused, freeze them while paused, and never flash `0.0s` on the final active tick.
- Crossfade the header accent on tab switches, slide the ⚙ Preferences popover as one unit, and make Reduced Motion freeze drift, rotation, twinkle, comets and shockwaves while snapping springs and scrolls.

### Performance

- Split filter from hover state so moving across the 129 nodes updates only ancestor-path alphas instead of re-sorting 120 runes.
- Memoize minimap node and edge projections and prebuild Store cards per economy and profile revision; scan the 36 Sell slots only when the inventory fingerprint changes and memoize chest odds per snapshot.
- Cache phased loadouts per `(revision, requireActivation, configVersion, overridesVersion)` behind one canonical usability predicate — which also fixes Colossus attribute ticking when Renewal is owned.
- Reuse one immutable economy sync packet until config, datapack overrides, chest tiers or item values change, so 50 simultaneous logins no longer rebuild every listing.
- Resolve `SkyllaConfig` runtime snapshots once per load or reload, and index discovery rules and fallback pools instead of scanning them.
- Store per-player cooldowns as `Map<UUID, long[]>` instead of nested string-keyed maps.

### Fixed

- Flush pending vertices at both scissor boundaries and keep an allocation-free nested scissor stack, so the minimap clipped inside the canvas restores the outer canvas scissor on exit.

### Compatibility

- No protocol change: network protocol stays `7`, and saves, configs and datapacks carry over from v0.2.1 unchanged.

### Downloads

- **Forge:** `skylla-0.2.2-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
