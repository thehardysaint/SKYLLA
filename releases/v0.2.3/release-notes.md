## [0.2.3 · Transparent HUD & Glass Interface, QoL Presets & Bug-Fix Pass](https://github.com/thehardysaint/SKYLLA/compare/v0.2.2...v0.2.3) (2026-12-07)

![SKYLLA v0.2.3 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.3/skylla-v0.2.3-constellation.png)

*Discover. Collect. Empower. Transcend.*

A customization, quality-of-life, and stability release. Both the in-world Ability HUD and the Astral Constellation Rune Menu become fully transparency-adjustable — from crisp obsidian panels to floating chromeless HUD icons and a live-world glass menu — alongside one-click presets, a live draggable HUD preview, low-GPU toggles, and **10 audited bug fixes**. **Zero gameplay balance changes.**

### Highlights

- **Fully transparent UI:** independent opacity for HUD backgrounds and the menu shell, plus an optional live-world glass backdrop.
- **One-click presets** for both HUD (Classic · Glass · Minimal) and Interface (Solid · Glass · Lite).
- **Live 1:1 draggable HUD preview** over split bright-sky / dark-cave mock terrain, so you can judge readability before leaving the menu.
- **Tabbed ⚙ Preferences** (`HUD` / `Interface`) that stay crisp on small windows and high GUI scales.
- **10 audited bug fixes**, including live language switching, same-tick cooldown sync, a camera "pan debt" bug, and a hardcoded `L` shortcut.

### Changes

#### Tabbed ⚙ Preferences (`HUD` / `Interface`)

- **Live 1:1 draggable HUD preview** over split **bright-sky / dark-cave** mock terrain with a mini hotbar strip: drag inside the preview to reposition the HUD (**Shift** = fine, **double-click** = reset offset).
- **Whole-row scrolling** keeps every button and tooltip crisp on small windows and high GUI scales.
- **Wheel-adjustable steppers** for scale, opacities, max chips, and vertical nudge (**Shift** = 1% fine opacity steps).
- **HUD presets:** `Classic` (88% opaque vertical stack), `Glass` (28% translucent horizontal row with text shadow, 5 chips), and `Minimal` (compact 24px radial chips, 35% opacity, active cooldowns only).
- **Interface presets:** `Solid` (96% panels plus deep-space void), `Glass` (62% glass panels plus live world backdrop), and `Lite` (92% panels with atmosphere FX and vignette off for low-end GPUs).
- **Reset All** restores every client preference at once, and dependent toggles grey out automatically when they do not apply (for example Timer Text in compact mode).

#### Expanded Ability HUD (`[hud]` in `skylla-client.toml`)

- **`backgroundOpacity`** (0–100%, default 88) scales chip backgrounds, borders, and compact timer pills; at **0%** chips render as clean floating icons, timers, and progress bars.
- **`textShadow`** (default false) adds a drop shadow for bright terrain and low-opacity setups.
- **`orientation`** (`VERTICAL` / `HORIZONTAL`): horizontal rows stay corner-pinned and right-anchored rows grow right-to-left so the highest-priority surge never jumps as new chips appear. Switching flow exits compact mode automatically.
- **`maxChips`** (1–8, default 4): extra statuses collapse into an animated **`+N` overflow chip`, which summarizes everything at `maxChips = 1`.
- **`showTimers`** (default true): turning timers off collapses 68px chips into **minimal 30px icon + bar** chips, or pure floating icons when `showProgress` is also off.
- **`showProgress`** (default true) toggles linear drain bars (full/minimal) and radial sweep rings (compact).
- **Per-kind filters:** `showSurges`, `showCooldowns`, `showStances`, plus the existing `showReadyCooldowns`. Disabling Surges lets Tailwind/Frenzy fall through to their ticking cooldowns instead of leaving a blind spot.
- **`hideInDebug`** (default true) hides SKYLLA chips while **F3** is open so top-left anchors never collide with debug text.
- **Biaxial spring reflow** glides chips smoothly along both X and Y when changing corners, orientation, or priority order, and new `Rdy`/`Rage` short labels fit inside 24px compact chips.

#### Transparent Rune Menu & Performance Options (`[ui]` in `skylla-client.toml`)

- **`menuOpacity`** (35–100%, default 96) adjusts the menu shell, header/footer, inspector and popover panels, constellation floor, and inset wells while text, icons, and glass rim highlights stay crisp.
- **`transparentBackdrop`** (default false) replaces the opaque deep-space void with your **live game world** under a light abyssal-violet tint. The screen remains non-pausing in singleplayer, so the world stays alive behind glass panels.
- **`atmosphereFx`** (default true) toggles nebula veils, Nexus halo waves, parallax star dust and comets, and Mythical coronae (saving up to 4 texture batches per frame), while hover/selection reticles always remain.
- **`treeVignette`** (default true) toggles the cinematic edge vignette independently.
- `reducedMotion`, `rememberCamera`, and `treeLabels` remain available in the **Interface** tab.

### Fixed

1. **Language changes apply live:** `SkyllaHudOverlay`, `RuneInspectorPanel`, `RuneMenuScreen`, `SkillTreeView`, and `StoreView` froze several translated strings into `static final` fields at class load. A new `ClientLang` cache now invalidates automatically when the selected language changes, with zero steady-state allocations, and Store card prices use a localized `"%s Coins"` key instead of a hardcoded English suffix.
2. **Same-tick cooldown sync:** `ClientRuneStatusCache` exposes a monotonic `revision()` included in the HUD memo key, so a cooldown packet arriving mid-tick updates the HUD immediately.
3. **Translucent progress-bar highlight flash:** `GuiDraw.progressBarF` used a fixed `140`-alpha specular edge whenever fill alpha exceeded 120, making a fading 121-alpha bar render a brighter highlight. `HudStatusMath.specularAlpha` now scales proportionally and never exceeds the fill's alpha.
4. **Skill-tree camera stuck at the boundary:** `TreeCamera.clampToHardBounds()` clamped `x/y` but left `targetX/targetY` outside the wall, building "pan debt" that delayed reverse WASD/zoom input. Targets now clamp to `HARD_RADIUS` too, and outward fling velocity against the wall is cancelled so reversing direction responds on frame 1.
5. **Menu keybind would not close the menu:** `OPEN_MENU` uses `KeyConflictContext.IN_GAME` (inactive while any screen is open), so `consumeClick()` never fired inside the Rune Menu. `RuneMenuScreen.keyPressed` now matches `OPEN_MENU` (and the rebound `options.keyInventory` instead of a hardcoded `E`) directly when not typing in a search box.
6. **Hardcoded `L` shortcut:** the header shortcut button and tooltip now display the actual bound key (`getTranslatedKeyMessage()`) and update live when you rebind controls.
7. **Settings buttons broke after resize or GUI-scale change:** `Screen.init()` clears widgets on resize but `SettingsPopover` was only constructed once. `SettingsPopover.reattach()` now re-registers all popover buttons on every shell rebuild.
8. **Inspector `0.0s` flash on cooldown expiry:** sub-tick expiry now immediately shows `Ready` with a full green bar instead of one frame of `0.0s` and an empty gold bar.
9. **Double frame-clock notifications:** removed a redundant `ScreenEvent.Render.Pre` advancement, since `RenderGuiEvent.Pre` fires every rendered frame (even with screens open), preventing slow init/resize stalls from overwriting `UiClock.dt()`.
10. **Tiny-window HUD clamping:** bottom-anchored stacks shrink within the hotbar-safe region and horizontal rows shrink within screen margins without overlapping chips or sliding under the hotbar.

### Verification

- `tools/check_static.py`: JSON/lang key and `%s` arity checks, package/import audit, pure-math headless checks, 24 families / 120 runes / 52 discovery rules / 20 loot modifiers, and 134-slot atlas PNG/index validation — **120 Java classes, 942 lang keys**.
- **65 automated Forge dedicated-server GameTests** (`--expected 65` in the Build and Release workflows), including 4 new `v23_*` regression suites: `v23_hud_layout_orientation_minimal_and_overflow`, `v23_progress_bar_specular_alpha_never_exceeds_fill`, `v23_client_status_revision_and_kind_filters`, and `v23_tree_camera_hard_bounds_target_and_fling`.
- `tools/verify_release_jar.py` audits the manifest and `mods.toml` version `0.2.3`, `ClientLang.class`, atlas/sprites, lang keys, and datapack contents inside the published jar.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.3-forge-1.20.1.jar`** below, verify it against the attached `.sha256`, and place it in `mods/` on **both client and server** for multiplayer.
3. **Seamless upgrade from v0.2.1 / v0.2.2:** drop-in replacement. Existing `skylla-client.toml` files keep every setting and gain the new v0.2.3 keys with safe defaults.

Network protocol stays **`7`** — matching client/server versions are recommended. v0.2.0 and older use protocol `6` and cannot cross-connect, and v0.2.0 profiles/tomes still auto-migrate to schema `2`.

Verify your download with `sha256sum -c skylla-0.2.3-forge-1.20.1.jar.sha256` (or `certutil -hashfile skylla-0.2.3-forge-1.20.1.jar SHA256` on Windows).

**Full changelog:** [`v0.2.2...v0.2.3`](https://github.com/thehardysaint/SKYLLA/compare/v0.2.2...v0.2.3)
