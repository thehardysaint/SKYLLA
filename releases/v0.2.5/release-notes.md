# SKYLLA v0.2.5 — Full-Screen Scissor & Render-State Stability Hotfix

![SKYLLA v0.2.5 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.5/skylla-v0.2.5-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA **0.2.5** is a stability hotfix for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)** that fixes the bug where opening the Rune Menu / HUD interface (`L` or ⚙ Preferences) could leave rendering clipped into a small box near the **bottom-left / lower corner of the screen** while the rest of the game appeared **completely frozen** — even after closing the menu. It includes all v0.2.4 open-time, per-frame CPU, GPU depth-mask, overdraw, and settings-save improvements, and adds hard fail-safes around every scissor, pose, and HUD render boundary.

**Zero gameplay balance changes.** Network protocol remains **`7`** and player profile schema remains **`2`**: v0.2.5 is a drop-in replacement over v0.2.1–v0.2.4 saves, profiles, Sealed Rune tomes, `skylla-server.toml`, `skylla-client.toml`, and datapacks.

## Update Instructions (Client & Server)
1. **Close Minecraft completely** before replacing the jar (a leaked OpenGL scissor state from an older build only clears on client restart).
2. In `mods/`, **delete every older SKYLLA jar** (`skylla-0.2.1` / `0.2.2` / `0.2.3` / `0.2.4`) so only **one** SKYLLA jar remains.
3. Download **`skylla-0.2.5-forge-1.20.1.jar`** below, verify it against the attached `.sha256`, and place it in `mods/` on **both the client and the server** for multiplayer (singleplayer only needs it in the client's `mods/`).
4. Requires **Minecraft 1.20.1**, **Forge 47.4.27+**, and **Java 17**. Your existing `config/skylla-client.toml`, `config/skylla-server.toml`, world saves, runes, and Runic Coins carry over unchanged. (v0.2.0 and older use protocol `6` and cannot cross-connect; v0.2.0 profiles/tomes still auto-migrate to schema `2`.)

## 🎯 Root Cause of the Bottom-Left / Frozen-Screen Bug
On any normal window (constellation viewport ≥ `260×140` GUI px), opening `L` renders the **minimap inside the scissored constellation canvas on the very first frame**:

- `SkillTreeView.renderCanvas` opened `GuiDraw.withScissor(viewport)` → `renderChromeBackplates` → `renderMinimapBackplates` opened a nested `withScissor(minimap)`.
- On nested exit, `GuiDraw.withScissor` called `g.enableScissor(parent)` **instead of popping the child**. Minecraft 1.20.1's `GuiGraphics` keeps its own `ScissorStack` where `enableScissor` **pushes an intersection with the current top** and `disableScissor` **pops one entry**. Re-pushing the parent pushed `parent ∩ child = minimap` onto the stack.
- The outer scope's single `disableScissor()` then popped only that duplicate entry, landing back on **`minimap` — leaving global `RenderSystem` / OpenGL scissor ENABLED**.
- OpenGL scissor uses **bottom-left origin** and clips **`glClear` as well as world and GUI drawing**. Everything outside that small box stopped clearing or drawing (freezing the last frame on screen), buttons/footers/popovers drawn afterward were clipped out, disjoint popover intersections collapsed to empty boxes, and closing the screen did not reset global GL scissor.

v0.2.4 removed heavy CPU and overdraw costs but did not touch this scissor-stack imbalance. v0.2.5 fixes it at the single scissor choke point and locks it behind static and headless regression gates.

## 🛠️ Fixes & Stabilization Hardening

### 1. Balanced, pose-aware scissor stack (`GuiDraw.withScissor` + new `ScissorMath`)
- **Strict 1:1 push/pop:** every `g.enableScissor(...)` has exactly one matching `g.disableScissor()` in `finally`, including nested scopes — vanilla's `ScissorStack.pop()` restores the exact enclosing parent or disables scissor at the root. Parent re-push is removed entirely.
- **Pose-exact clipping:** new pure **`ScissorMath.transformedBounds`** transforms all four local corners by the current 2D affine pose (covering view-switch `contentDy`, popover `slideDy`, HUD scale, and rotated/scaled modded poses), rounds **outward** (`floor` min / `ceil` max), and clamps to `[0, guiWidth] × [0, guiHeight]` without integer overflow.
- **Safe degenerate handling:** empty, inverted-after-clamp, fully off-screen, minimized-window (`0×0`), or `NaN`/`Infinity` rectangles skip drawing **without touching GL scissor state**.
- **Per-frame fail-safe:** `RuneMenuScreen.render` runs inside `try { ... } finally { GuiDraw.unwindScissor(g); }`, guaranteeing SKYLLA can never leave a scissor scope open even if a view or popover throws unexpectedly.
- **Static regression gate:** `tools/check_static.py` now forbids raw `enableScissor`/`disableScissor` outside `GuiDraw`, requires a single `enableScissor` call inside `withScissor`, and rejects any `enableScissor` inside `finally`.

### 2. Pose & batch integrity across Menu and HUD
- **`SkyllaHudOverlay.drawChip`** validates finite position/scale/alpha/fraction inputs and wraps its `translate` + `scale` pose in `try/finally { popPose(); }`, so chip rendering can never leave a scaled/translated matrix on the shared GUI stack.
- **`SellView`** scaled 2× item rendering now uses `try/finally { popPose(); }` as well (view-switch, Inspector, and Settings popover poses were already `try/finally`-guarded).
- **Non-finite vertex guards:** `GuiDraw` solid/textured/rotated quads, gradients, outlines, thick lines, polylines, beziers, arcs, octagons, and glows reject `NaN`/`Infinity` geometry before it can enter the shared `BufferBuilder`; `dashedLine` rejects non-finite inputs and runaway dash counts.
- **Non-negative layout rects:** `RuneMenuScreen.init` clamps shell and content rect sizes to `≥ 0` on tiny windows / extreme GUI scales.

### 3. No per-frame exception-storm freeze
- **`SkyllaHudOverlay.onRenderOverlay`** now runs behind an error boundary: if an unexpected runtime error occurs (e.g. an interaction with another HUD mod), it restores any SKYLLA scissor state and logs **at most once every 10 seconds** instead of letting Forge print hundreds of full stack traces per second (which itself locks up the render thread).
- **`UiClock.ensureActiveForScreen()`** advances the UI clock from `RuneMenuScreen.render` only if `RenderGuiEvent.Pre` has not fired for >100 ms (e.g. F1 `hideGui` or another mod cancelling GUI Pre), without double-stepping normal frames.
- **`RuneMenuButton`** ties its plain/trimmed label cache to `GuiDraw.textCacheEpoch()` so language and resource-pack reloads refresh button text immediately.

### 4. Carried over from v0.2.4
- `SkillTreeGraphCache` (build & relax the 129-node DAG once per rules snapshot, no eager double build), O(1) category chips, layout-before-`fitAll(true)`.
- Shared immutable `RuneUiStateCache` tables + atlas fast-path icon checks.
- Volatile `SkyllaClientConfig.ReadCache` (no per-primitive NightConfig lookups), memoized Inspector action labels, identity-preserving `RuneMenuButton.setMessage`, cached subtitle/keybind text.
- `COLOR_WRITE` (no depth writes) on all three custom 2D render types; hidden outer-glow skip, FX-aware hub veils, pitch-bounded nebula lattice, and conservative off-screen glow culling.
- 250 ms coalesced `skylla-client.toml` writes with clamp no-op guards and flush on release/close/tick/logout.

## 🔍 Modpack Note
SKYLLA targets **Forge 47.4.27+ on 1.20.1** without OptiFine (OptiFine replaces core 1.20.1 rendering and is not supported on heavily modded Forge GUIs). If you use HUD/GUI interceptors (e.g. ImmediatelyFast, Exordium, Modern UI, FancyMenu), v0.2.5's balanced scissor/pose scopes and throttled HUD logging keep state isolated; if any issue persists, check `logs/latest.log` for the throttled `SKYLLA ability HUD render error` line and share your mod list + log on the issue tracker.

## ✅ Verification & Checksums
- `tools/check_static.py`: **122 Java classes, 942 lang keys** — JSON/lang arity, package/import & client-leak audits, pure-math checks (now including `ScissorMath`), 134-slot atlas PNG/index validation, **scissor single-chokepoint / no-repush-in-`finally` gate**, and exact `@GameTest` ↔ CI `--expected` parity.
- **68 automated Forge dedicated-server GameTests** (`--expected 68` in Build & Release workflows), adding:
  - `v25_scissor_math_pose_bounds_intersection_and_nesting_balance` — identity/inverted rects, integer & fractional translations, positive/negative scales & rotations with 4-corner outward containment, exact 45° `±10√2 → ±15` AABB, window clamping & off-screen/minimized skips, `NaN`/`Infinity`/overflow rejection, `Integer.MIN_VALUE..MAX_VALUE` safety, disjoint-intersection normalization, **2,000-frame nested canvas→minimap push/pop balance** ending empty with scissor disabled every frame, and a reproduction of the pre-v0.2.5 leaked-minimap failure mode.
  - Plus v0.2.4's `v23_menu_graph_cache_reuses_relaxed_dag_per_rules_snapshot` and `v23_menu_overdraw_culling_lattice_cap_and_ambient_gate`.
- `tools/verify_release_jar.py` audits manifest/`mods.toml` version `0.2.5`, `ScissorMath.class`, `SkillTreeGraphCache.class`, `RuneUiStateCache.class`, atlas/sprites, lang keys, and datapack contents inside the published jar.
- Verify your download with `sha256sum -c skylla-0.2.5-forge-1.20.1.jar.sha256` (or `certutil -hashfile skylla-0.2.5-forge-1.20.1.jar SHA256` on Windows).
