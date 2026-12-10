## [0.2.4] - 2026-12-07

![SKYLLA v0.2.4](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.4/skylla-v0.2.4-constellation.png)

A client-performance hotfix for the stall when opening the Rune Menu, especially on the 129-node Constellation view, plus lower per-frame CPU, GPU and disk churn while the menu, Inspector, HUD or Preferences are active.

### Performance

- Build and relax the constellation graph once per rules snapshot instead of twice: a new `SkillTreeGraphCache` memoizes the relaxed 129-node DAG across opens and resizes, keyed by `(economy rules identity, rune count, datapack overrides version)`, and clears on logout.
- Make `rebuildToolbar()` O(1) by checking hub nodes already present in the graph instead of running 8 full `RuneRegistry.byCategory` sorts over all 120 runes.
- Cache translated strings and icons in `RuneUiStateCache`, keyed by `(profile identity, economy identity, resource epoch)`, so reopening against unchanged snapshots no longer re-translates roughly 500 strings.
- Stop hidden full-screen glows and off-screen atmosphere passes from being drawn, cap lattice spans, and keep 2D quads out of the depth buffer.
- Coalesce continuous settings writes behind a **250 ms** quiet window instead of one synchronous TOML write per drag step.
- Cache Inspector buttons across rebuilds so they stop being reallocated per frame.

### Compatibility

- No gameplay or balance changes. Network protocol stays `7` and profile schema stays `2`, so this is a drop-in replacement over v0.2.1–v0.2.3.
- `skylla-client.toml` keeps every existing value unchanged.

### Downloads

- **Forge:** `skylla-0.2.4-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
