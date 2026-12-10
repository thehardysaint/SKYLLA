## [0.3.6] - 2026-12-10

A loader-range hotfix. The NeoForge jar rejected every 1.20.1 NeoForge build older than 47.1.106, and the Fabric jar advertised the exact loader build it was compiled on (0.16.14) as its minimum, so 0.15.x and early 0.16.x users were told their loader was too old. Neither was true — both were declarations narrower than the code.

### Fixed

- Open the NeoForge range from `[47.1,47.2)` to **`[47.1.60,)`**: every NeoForge 1.20.1 build that can boot now loads the jar, and the 47.4 line NeoForge never shipped is still rejected. 47.1.106 stays the build CI compiles against; it is no longer the floor. The floor is 47.1.60 because every NeoForge 1.20.1 build up to 47.1.59 ships FancyModLoader 47.1.41, which crashes on a duplicate loader jar before any mod loads — with no mods installed at all. The range now lives in `neoforge_version_range` in `gradle.properties` instead of being hardcoded in `build.gradle`.
- Lower the Fabric loader floor from **0.16.14** to **`0.15.6`** in `fabric.mod.json`. The jar declares a floor, not the build CI uses, and 0.15.6 is the real boundary: Fabric API 0.92.3 (+1.20.1) itself requires loader 0.15.6 or newer, so a lower floor would promise a combination that cannot start. Fabric API stays `*` — no minimum API build was ever claimed.
- Audit the Fabric jar for a pinned loader instead of trusting the metadata: `verify_release_jar.py` now fails if `fabricloader` names 0.16.14 (or any exact build) rather than a floor.
- Add static guards for both ranges, so a future edit cannot quietly re-narrow either one: `neoforge_version_range` must stay `[47.1.60,)`, `build.gradle` must interpolate it, and `fabric.mod.json` must use the floor key rather than the toolchain key.
- Add two CI jobs that boot the new boundaries instead of assuming them: **Compat · oldest NeoForge 1.20.1 (47.1.60, real server)** installs a genuine NeoForge 47.1.60 server with the published installer, drops the release jar in `mods/`, and requires it to reach `Done (…)`; **Compat · oldest Fabric loader (0.15.6)** builds and boots a Fabric server on Fabric API's own loader floor. Both publish their logs as check-run reports.

### Downloads

- **Forge:** `skylla-0.3.6-forge-1.20.1.jar` — `[47,)`, every 1.20.1 Forge build; built against 47.4.29.
- **NeoForge:** `skylla-0.3.6-neoforge-1.20.1.jar` — `[47.1.60,)`, every NeoForge 1.20.1 build that boots; built against 47.1.106.
- **Fabric:** `skylla-0.3.6-fabric-1.20.1.jar` — Minecraft `~1.20.1`, Fabric Loader 0.15.6 or newer, Fabric API 0.92.3 on 1.20.1.

### Notes

- No code, gameplay, config or save changes: same 360 runes, 373 tree nodes, 85 GameTests. Network protocol stays **`9`**, profile schema `3`, sealed rune schema `2`. Configs, worlds and datapacks carry over untouched.
- The Forge jar is unchanged. The NeoForge jar runs on any NeoForge 1.20.1 build it previously rejected for being too old, and the Fabric jar accepts any loader from 0.15.6 up.
- **Known limitation:** NeoForge must be **47.1.60 or newer**. Builds 47.1.0–47.1.59 cannot start a server with or without this mod (their bundled FancyModLoader 47.1.41 crashes on a duplicate loader jar), so the range refuses them instead of pretending they work. Fabric needs loader **0.15.6 or newer**, which is Fabric API 0.92.3's own requirement.
- Install one jar for your loader, and delete any older SKYLLA jar from `mods/` first.

Production release.
