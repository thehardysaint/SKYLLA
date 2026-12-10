## [0.2.3] - 2026-12-07

![SKYLLA v0.2.3](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.3/skylla-v0.2.3-constellation.png)

Customization and quality-of-life: the Ability HUD and the Rune Menu become adjustable from crisp obsidian panels to chromeless floating icons, with one-click presets, a live draggable preview and low-GPU toggles — plus ten audited bug fixes and no balance changes.

### Preferences

- Add tabbed **⚙ Preferences** (`HUD` / `Interface`) with whole-row scrolling so every button and tooltip stays crisp on small windows and high GUI scales.
- Add a **live 1:1 draggable HUD preview** over split bright-sky and dark-cave mock terrain with a mini hotbar strip: drag to reposition (**Shift** for fine steps, **double-click** to reset).
- Add wheel-adjustable steppers for scale, opacities, max chips and vertical nudge (**Shift** = 1% opacity steps).
- Add **HUD presets** — `Classic` (88% opaque vertical stack), `Glass` (28% translucent horizontal row with text shadow, 5 chips) and `Minimal` (compact 24px radial chips, 35% opacity, active cooldowns only).
- Add **Interface presets** — `Solid` (96% panels plus deep-space void), `Glass` (62% glass panels plus live world backdrop) and `Lite` (92% panels with atmosphere FX and vignette off for low-end GPUs).
- Add **Reset All**, and grey out dependent toggles automatically when they do not apply (for example Timer Text in compact mode).

### Ability HUD (`[hud]`)

- Add `backgroundOpacity` (0–100%, default 88) — at 0% chips render as clean floating icons, timers and progress bars.
- Add `textShadow` (default false) for bright terrain and low-opacity setups.
- Add `orientation` (`VERTICAL` / `HORIZONTAL`); horizontal rows stay corner-pinned and right-anchored rows grow right-to-left so the highest-priority surge never jumps as chips appear.
- Add `maxChips` (1–8, default 4); extra statuses collapse into an animated `+N` overflow chip that summarizes everything at `maxChips = 1`.
- Add `showTimers` (default true) — turning it off collapses 68px chips into 30px icon-plus-bar chips, or pure icons when `showProgress` is also off.
- Add `showProgress` (default true) for linear drain bars and radial sweep rings.
- Add per-kind filters `showSurges`, `showCooldowns` and `showStances`; disabling Surges lets Tailwind and Frenzy fall through to their ticking cooldowns.
- Add `hideInDebug` (default true) so chips never collide with F3 text.
- Glide chips along both axes with a biaxial spring when changing corners, orientation or priority order.

### Rune Menu (`[ui]`)

- Add `menuOpacity` (35–100%, default 96) for the menu shell, header and footer, inspector and popover panels, constellation floor and inset wells, while text and icons stay crisp.
- Add `transparentBackdrop` (default false) to replace the deep-space void with your live game world under an abyssal-violet tint; the screen remains non-pausing in singleplayer.
- Add `atmosphereFx` (default true) to toggle nebula veils, Nexus halo waves, star dust, comets and Mythical coronae — saving up to 4 texture batches per frame — while reticles always remain.
- Add `treeVignette` (default true) to toggle the cinematic edge vignette independently.

### Fixed

- Apply language changes live: a new `ClientLang` cache invalidates when the selected language changes, and Store prices use a localized `"%s Coins"` key instead of a hardcoded English suffix.
- Update the HUD immediately when a cooldown packet arrives mid-tick, via a monotonic `ClientRuneStatusCache.revision()` in the HUD memo key.
- Scale the progress-bar highlight proportionally so it never exceeds the fill's alpha.
- Stop the skill-tree camera building "pan debt" against the boundary: targets now clamp to `HARD_RADIUS` and outward fling velocity is cancelled, so reversing direction responds on frame 1.
- Let the menu keybind close the menu again, and match the rebound inventory key instead of a hardcoded `E`.
- Show the actually bound key in the header shortcut button and tooltip, updating live when you rebind controls.
- Re-register Preferences buttons after a resize or GUI-scale change.
- Show `Ready` immediately on sub-tick cooldown expiry instead of one frame of `0.0s` and an empty bar.
- Remove a redundant frame-clock notification that let slow init or resize stalls overwrite `UiClock.dt()`.
- Keep bottom-anchored HUD stacks inside the hotbar-safe region and horizontal rows inside screen margins without overlapping chips.

### Compatibility

- No protocol change: network protocol stays `7`, and existing `skylla-client.toml` files gain the new keys with safe defaults.

### Downloads

- **Forge:** `skylla-0.2.3-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
