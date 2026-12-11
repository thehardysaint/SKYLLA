## [0.3.7] - 2026-12-11

The Fabric jar could not start. Every player who installed 0.3.6 crashed during "Initializing game", before the title screen, because Fabric could not create the mod's client entrypoint. This release fixes that crash and adds the checks that would have caught it.

### Fixed

- **The Fabric jar no longer crashes on launch.** `SkyllaFabricClient` (and `SkyllaFabric`) declared private constructors, and Fabric creates entrypoints by reflection — it calls `Constructor.newInstance`, so a private constructor throws `IllegalAccessException: cannot access a member of class … with modifiers "private"` and the game dies during initialization. Both constructors are public now, and the crash report's exact stack trace is impossible with this jar.
- **Fabric client classes are exercised in CI.** Every previous Fabric job ran a dedicated *server*, which never invokes the `client` entrypoint — the reason a jar that crashed on every launch still had green checks. A new **Fabric client entrypoints** job builds the jar and instantiates each declared entrypoint inside a client runtime, using the loader's own reflection rule.
- **New Fabric tests cover the client half.** `SkyllaFabricClientSmokeTests` constructs the main entrypoint the way the loader does, reads the jar's own `fabric.mod.json` through the mod container to prove both stages are declared, and checks the shared UI clock. Fabric's suite is now **78 tests** (73 shared + 5 Fabric-only). The client entrypoint itself cannot be constructed on a dedicated server — Fabric refuses to load client screens there — which is exactly why the separate client-runtime job exists.

### Changed

- **Guards against a repeat.** `check_static.py` now fails if any entrypoint class in `fabric.mod.json` is not public, not instantiable, or loses its public no-argument constructor, and fails if the client-entrypoint CI job (or its Gradle task) is removed.

### Downloads

- **Forge:** `skylla-0.3.7-forge-1.20.1.jar` — `[47,)`, every 1.20.1 Forge build; built against 47.4.29.
- **NeoForge:** `skylla-0.3.7-neoforge-1.20.1.jar` — `[47.1.60,)`, every NeoForge 1.20.1 build that boots; built against 47.1.106.
- **Fabric:** `skylla-0.3.7-fabric-1.20.1.jar` — Minecraft `~1.20.1`, Fabric Loader 0.15.6 or newer, Fabric API 0.92.3 on 1.20.1.

### Notes

- ⚠ **Only the Fabric jar changed behaviour.** Forge and NeoForge jars are rebuilt from the same sources with no gameplay difference, so updating them is optional.
- Nothing else changes: same 360 runes, 373 tree nodes, 12 categories, 86 discovery rules, 85 Forge / 78 Fabric tests. Network protocol stays **`9`**, profile schema `3`, sealed rune schema `2`. No config, world or datapack migration.
- **Known limitation:** the Fabric client is verified by entrypoint construction in CI, not by launching a rendered game — a CI runner has no GPU. If the client crashes after the title screen, that is a different bug from 0.3.6's launch crash, and the log is what identifies it. Separately, Fabric's pre-damage callback receives damage **by value**, so amplify/mitigate runes apply their difference on the same tick as follow-up damage — identical numbers, but knockback and invulnerability frames differ from Forge.
- Install one jar per game: on a Fabric client, delete any older SKYLLA jar from `mods/` first.

Production release.
