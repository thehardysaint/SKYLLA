## [0.2.5] - 2026-12-08

![SKYLLA v0.2.5](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.5/skylla-v0.2.5-constellation.png)

A stability hotfix for rendering clipped into a small box near the bottom-left corner while the rest of the game appeared frozen after opening the Rune Menu or Preferences — even after closing it.

### Fixed

- Fix the root cause: a nested scissor push/pop imbalance left global OpenGL scissor enabled at the minimap rectangle, clipping `glClear` and every later draw. `GuiDraw.withScissor` now pops the child on nested exit instead of re-enabling the parent.
- Enforce strict 1:1 scissor push/pop with nested scopes plus a per-frame `unwindScissor` fail-safe, so SKYLLA can never leave a scissor scope open.
- Add pure `ScissorMath` for pose-exact clipping under scaled, rotated and translated GUI poses, with NaN, infinity, overflow and inverted-rectangle handling.
- Guard poses with `try/finally { popPose(); }` in the HUD overlay and scaled Sell items, reject non-finite vertices in every `GuiDraw` primitive, and clamp shell and content rects to non-negative sizes on tiny windows.
- Catch and log HUD render errors at most once every 10 seconds instead of spamming the log into a freeze.
- Keep v0.2.4's graph cache, shared UI state tables, depth-write-free 2D render types, off-screen glow culling and coalesced 250 ms settings writes.

### Compatibility

- No gameplay or balance changes. Protocol stays `7` and profile schema stays `2`: a drop-in replacement over v0.2.1–v0.2.4.
- Carries every v0.2.4 open-time, per-frame CPU, GPU depth-mask, overdraw and settings-save improvement.
- **Close Minecraft completely** before replacing the jar — a leaked OpenGL scissor state from an older build only clears on client restart.
- Remove every older SKYLLA jar from `mods/` so only one remains.

### Downloads

- **Forge:** `skylla-0.2.5-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
