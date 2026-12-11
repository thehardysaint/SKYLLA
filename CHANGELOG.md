## [0.3.7] - 2026-12-11

A Fabric hotfix: the 0.3.6 Fabric jar crashed every player at "Initializing game" because Fabric could not create the mod's client entrypoint.

### Fixed

- Make both Fabric entrypoint constructors public, so Fabric's reflective instantiation no longer throws `IllegalAccessException` before the title screen.
- Add a CI job that instantiates every Fabric entrypoint in a client runtime, and Fabric tests for loader-shaped construction and client-class loading; Fabric's suite is now 78 tests.

### Changed

- `check_static.py` fails if an entrypoint is not publicly instantiable, or if the client-entrypoint job is removed.

### Notes

- Only the Fabric jar changes behaviour; protocol `9`, schema `3`/`2`, 360 runes and all configs are unchanged. Full details: [`releases/v0.3.7/release-notes.md`](releases/v0.3.7/release-notes.md).

# Changelog

Every released version of SKYLLA, newest first. Minecraft 1.20.1 only.

Each entry lists what changed in that release; the linked note has the full detail — exact numbers, config keys, commands and upgrade steps. All releases are production releases and ship one jar per supported loader.

## [0.3.6] - 2026-12-10

Loader-range hotfix. The NeoForge jar rejected every NeoForge 1.20.1 build older than 47.1.106, and the Fabric jar declared the build CI used as its loader minimum.

- Open the NeoForge range to `[47.1.60,)`, so every NeoForge 1.20.1 build that can boot loads the jar; 47.1.106 stays the build, not the floor.
- Lower the Fabric loader floor from 0.16.14 to `0.15.6`, Fabric API 0.92.3's own minimum.
- Fail the Fabric jar audit if `fabricloader` pins an exact build, and guard both ranges statically.
- No code, gameplay, config or save changes; protocol stays `9`.

Full notes: [`releases/v0.3.6`](releases/v0.3.6/release-notes.md)

## [0.3.5] - 2026-12-10

Fabric parity hotfix. The Fabric jar in 0.3.4 shipped without commands and ignored every config value written under a TOML table.

- Restore `/skylla` on Fabric by moving the command tree into shared code, registered from both loaders.
- Make the Fabric config reader honour sectioned keys, so `[discovery.tomes]`, `[economy.selling]`, `[ascension]` and `[discovery]` values are actually applied.
- Correct the Fabric `lifestealKillChancePercent` (0.5%) and `shuraKillChancePercent` (4%) defaults to match Forge.
- Optimize the per-hit path: copy-on-write `RuneRegistry` lookups, no `Optional` allocations in `byId`, `familyOf` and `mechanicOf`, and a pre-sorted `all()` view.
- Add `check_config_parity.py` and a GameTest that stages a Forge-shaped config on a live Fabric server.

Full notes: [`releases/v0.3.5`](releases/v0.3.5/release-notes.md)

## [0.3.4] - 2026-12-10

Third loader: SKYLLA ships Forge, NeoForge and Fabric jars, each built and booted on a real dedicated server before publishing.

- Add the Fabric port — full content, network channels, all five datapack listeners, profile storage, HUD and client caches — running 73 of the 85 GameTests.
- Fix an empty sell-value datapack wiping the price table instead of meaning "no overrides".
- Fix Fabric selling defaults and the missing vanilla sell blacklist, and stop the Fabric TOML parser discarding `[section]` headers.
- Document the one behavioural difference that remains: Fabric applies damage differences on the next tick rather than mutating the hit.

Full notes: [`releases/v0.3.4`](releases/v0.3.4/release-notes.md)

## [0.3.3] - 2026-12-10

Second loader: a separate NeoForge jar, built and booted on a real NeoForge server.

- Ship `skylla-0.3.3-neoforge-1.20.1.jar` declaring `[47.1,47.2)` next to the Forge jar's `[47,)`, from the identical source set.
- Audit each jar with `verify_release_jar.py --loader` before upload.
- Defer Fabric to v0.4.0 rather than shipping a stub jar that crashes on launch.

Full notes: [`releases/v0.3.3`](releases/v0.3.3/release-notes.md)

## [0.3.2] - 2026-12-09

Whole-line Forge support: one jar loads on every 1.20.1 Forge build from 47.0.0 to 47.4.29.

- Widen the declared mod dependency from `[47.4.27,)` to `[47,)`.
- Replace three Forge helpers backported from 1.21 through a `ForgeCompat` seam, and fix the FML 47.0.x mod constructor failure.
- Add the `Compat · oldest 1.20.1 Forge (47.0.0)` CI job that builds against 47.0.0 and runs the full suite on a dedicated server.

Full notes: [`releases/v0.3.2`](releases/v0.3.2/release-notes.md)

## [0.3.1] - 2026-12-09

Tenfold Ascension: every lineage runs I → X, adding VIII Ascendant, IX Sovereign and X Eternal.

- Expand to 360 runes across 12 categories × 36 families × 10 tiers, with I–VII unchanged.
- Extend the Ascension ladder with 450 / 1,500 / 5,000 Resonance steps and coin floors of 60,000 / 250,000 / 1,000,000.
- Add Ascendant Reliquary, Sovereign Sanctum and Eternal Apex chests with ~1% own-tier jackpots and 70% / 75% / 80% duplicate cashback.
- Grow the constellation to 373 nodes with `VIII+` and `IX+` lens stops and an apex corona sprite; rebuild the atlas to 383 slots.

Full notes: [`releases/v0.3.1`](releases/v0.3.1/release-notes.md)

## [0.3.0] - 2026-12-08

Constellation Ascension: a 252-rune endgame with four new categories, two new rarities and a Resonance economy.

- Add Ember, Chronos, Void and Tide families, extending to 12 categories × 36 families × 7 tiers.
- Introduce Resonance and Ascension (V → VI Relic, VI → VII Transcendent) as one server-validated transaction.
- Add three Attunement Sets with quick-apply, hover diff and `/skylla loadout`.
- Regrow the constellation to 265 nodes with a tier lens, VI triad webs, VII polar rings and Convergence ley lines.
- Add Relic Cache and Transcendent Vault chests, 86 discovery rules and 28 tome-enabled loot tables.

Full notes: [`releases/v0.3.0`](releases/v0.3.0/release-notes.md)

## [0.2.5] - 2026-12-08

Render-state stability hotfix for the clipped, frozen screen after opening the Rune Menu.

- Fix the nested scissor push/pop imbalance that left global OpenGL scissor enabled at the minimap rectangle.
- Enforce 1:1 scissor scopes with a per-frame fail-safe, and add pose-exact `ScissorMath` clipping.
- Throttle HUD render errors to once every 10 seconds instead of flooding the log into a freeze.

Full notes: [`releases/v0.2.5`](releases/v0.2.5/release-notes.md)

## [0.2.4] - 2026-12-07

Client-performance hotfix for the stall when opening the Rune Menu.

- Build and relax the constellation graph once per rules snapshot; make category chips O(1).
- Cache translated strings and icons so reopening the menu stops re-translating ~500 strings.
- Coalesce settings writes behind a 250 ms window and keep 2D quads out of the depth buffer.

Full notes: [`releases/v0.2.4`](releases/v0.2.4/release-notes.md)

## [0.2.3] - 2026-12-07

Transparent HUD and glass interface, with presets and ten audited fixes.

- Add adjustable HUD background opacity, text shadow, orientation, chip caps, timers, progress bars and per-kind filters.
- Add menu opacity, a live-world backdrop and independent atmosphere and vignette toggles.
- Add Classic, Glass, Minimal, Solid and Lite presets plus a live draggable HUD preview.
- Fix live language switching, same-tick cooldown sync, skill-tree pan debt, the menu keybind, hardcoded `L` and eight more.

Full notes: [`releases/v0.2.3`](releases/v0.2.3/release-notes.md)

## [0.2.2] - 2026-12-07

Renderer and performance overhaul with an eldritch deep-space atmosphere.

- Replace per-call GUI flushes with a batched per-vertex pipeline; ~16 draw calls cover the whole constellation.
- Pack all 134 icons into one 576×324 atlas so every view shares a single texture bind.
- Drive camera, springs and HUD chips from the real render delta for smooth motion at any refresh rate.
- Cut per-frame CPU and GC work with cached layout, projections, loadouts and economy sync packets.

Full notes: [`releases/v0.2.2`](releases/v0.2.2/release-notes.md)

## [0.2.1] - 2026-12-07

The 120-rune expansion.

- Expand to 120 runes: 8 categories × 3 families × 5 tiers, adding Storm, Venom, Gale and Astral with 18 new mechanics.
- Add family lineage with in-place upgrades, family-shared cooldowns and downgrade protection.
- Grow the constellation to 129 nodes with bespoke 32×32 icons, category sigils and a 256×256 logo.
- Add 52 discovery rules, tier-weighted chests and per-family config sections.

Full notes: [`releases/v0.2.1`](releases/v0.2.1/release-notes.md)

## [0.2.0] - 2026-12-06

Astral constellation and interface overhaul.

- Replace the rune list with a pannable, zoomable constellation of nodes, bezier branches and orbital rings.
- Add a unified scrollable Inspector and redesigned Store, Chests and Sell views.
- Add in-menu preferences and an adaptive shell from tiny windows to 4K.
- Add datapack constellation overrides for layout and parents.

Full notes: [`releases/v0.2.0`](releases/v0.2.0/release-notes.md)

## [0.1.1] - 2026-12-06

Sealed Rune Tomes, the ability status HUD and a multiplayer hardening audit.

- Add Sealed Rune Tomes dropping across 20 vanilla chest tables and 5 datapack rules, with decipher and salvage paths.
- Add an optional status HUD showing Aegis readiness and Bloodrush surges with no per-tick traffic.
- Add spoiler-safe search, five sort modes and a scrollable chest odds table.
- Fix the Aegis stat-line order, a dedicated-server config desync, profile revision loss, and several farming exploits; replace biased chest rolls.

Full notes: [`releases/v0.1.1`](releases/v0.1.1/release-notes.md)

## [0.1.0] - 2026-12-06

Rune roster expansion: Fury and Bulwark.

- Add Execution, Bloodrush, Stoneguard and Aegis, taking the roster to 6 runes across 4 categories.
- Make abilities describe their own stats, removing every hardcoded rune-ID branch.
- Rebalance chests so every tier sums to 100 with rarity-weighted pools.
- Fix defensive runes not triggering against monster damage.

Full notes: [`releases/v0.1.0`](releases/v0.1.0/release-notes.md)

## [0.0.3] - 2026-12-06

Rune Chests, completing the core loop.

- Add five chest tiers from 100 to 1,800 coins with one server-resolved roll per open.
- Refund 50% of the chest price on duplicates and reject empty pools without charging.
- Add datapack chest tiers, the `economy.chestsEnabled` toggle and `/skylla chest list|open`.

Full notes: [`releases/v0.0.3`](releases/v0.0.3/release-notes.md)

## [0.0.2] - 2026-12-06

Rune Store and item selling.

- Add the Rune Store view with atomic, server-authoritative purchases.
- Add the Sell view with stack, durability-aware payouts and protections for enchanted gear, blacklisted items and containers.
- Add `economy.selling.*` config, datapack sale tables and `/skylla sell` and `/skylla value`.
- Fix `runes.*.enabled` being ignored outside combat triggers.

Full notes: [`releases/v0.0.2`](releases/v0.0.2/release-notes.md)

## [0.0.1] - 2026-12-06

First release: a server-authoritative rune system for Minecraft 1.20.1 on Forge.

- Add Lifesteal and Shura with kill-based and advancement discovery paths, and the Mythical rarity.
- Add the Rune Menu with server-validated activation, deactivation and spoiler-safe silhouettes.
- Add persistent per-player profiles, Runic Coins and `/skylla` commands.
- Add `skylla-server.toml` and datapack hooks for discovery rules and rune metadata.

Full notes: [`releases/v0.0.1`](releases/v0.0.1/release-notes.md)
