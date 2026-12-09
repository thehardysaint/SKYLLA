## [0.3.2 · Whole-Line Forge](https://github.com/thehardysaint/SKYLLA/compare/v0.3.1...v0.3.2) (2026-12-06)

![SKYLLA v0.3.2 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.2/skylla-v0.3.2-constellation.png)

*One jar. Every 1.20.1 Forge build.*

SKYLLA no longer demands the newest Forge. The jar now declares **`forge_version_range=[47,)`**, so it loads on **every** Minecraft 1.20.1 Forge build — from the first release, **47.0.0**, all the way to **47.4.29** — instead of refusing to start on anything older than 47.4.27.

### Highlights

- **Runs on all 47.** A 1.20.1 server pinned to **47.0.0**, **47.1.x**, **47.2.x**, **47.3.x**, or **47.4.x** now accepts the mod. Before, Forge rejected it at load with a dependency-version error.
- **No code changes were needed to make this true.** SKYLLA only touches Forge APIs that existed in 47.0.0 (FML, the SimpleChannel network, the event bus, registries, capabilities, `Dist`), and its mod metadata already resolved the loader range from `gradle.properties`. The old range was simply too strict.
- **The claim is now tested, not asserted.** A dedicated CI job builds against the **oldest** 1.20.1 Forge (**47.0.0**) and boots a dedicated server with the resulting jar. If a future change reaches for an API added after 47.0.0, that job fails instead of shipping a jar that breaks old servers.
- **Built on 47.4.29** — the last 1.20.1 Forge release at the time of publishing — so the compiler checks against the newest API surface while the range covers all of 47.x.

### Changes

#### Forge compatibility

| | Before (0.3.1) | After (0.3.2) |
| :--- | :--- | :--- |
| Declared dependency | `forge_version_range=[47.4.27,)` | **`forge_version_range=[47,)`** |
| Loads on 47.0.0 – 47.4.26 | **No** (refused at load) | **Yes** |
| Loads on 47.4.27 – 47.4.29 | Yes | Yes |
| Compiled against | 47.4.27 | **47.4.29** |
| Minecraft range | `[1.20.1,1.21)` | `[1.20.1,1.21)` (unchanged) |

The loader range was already `[47,)`; the **mod dependency** on Forge was the only thing narrowing it. `mods.toml` still interpolates the value from `gradle.properties` (`versionRange="${forge_version_range}"`), so there is one place to change and no hardcoded build number in the shipped metadata.

#### Three 1.21 APIs had quietly crept in

Widening the declaration alone was **not** enough. Compiling against 47.0.0 surfaced 18 errors from three helpers that Forge backported from 1.21 into later 47.x builds — so 0.3.1 was compiled against APIs the oldest builds never had:

| Helper | Present since | Replacement (works on all 47.x) |
| :--- | :--- | :--- |
| `ResourceLocation.fromNamespaceAndPath(ns, path)` | later 47.4.x | `new ResourceLocation(ns, path)` |
| `ResourceLocation.parse(String)` | later 47.4.x | `new ResourceLocation(String)` |
| `FMLJavaModLoadingContext#getContainer()` | later 47.4.x | `ModLoadingContext.get().getContainer()` |

All 19 call sites (15 in `main`, 4 in tests) now go through a single seam, `com.hardysaint.skylla.compat.ForgeCompat`. This is the compatibility bug the declaration change was hiding: a permissive range on code that could never have run there. `check_static.py` fails if any of the three spellings reappears in compiled code.

#### And one that only failed at runtime

Compiling clean on 47.0.0 was still not enough. Booting the dedicated server there failed with
`NoSuchMethodException: com.hardysaint.skylla.Skylla.<init>()` — FML 47.0.x constructs a mod with
`getDeclaredConstructor()` and had no constructor injection yet, so the `Skylla(FMLJavaModLoadingContext)`
signature added in later builds could not be satisfied. The mod entry point is now a no-arg constructor that
resolves its context through `FMLJavaModLoadingContext.get()`, which every build in the 47.x line supports.

The client config's `ModContainer` is likewise now resolved from `ModList.get()` by mod id instead of
`ModLoadingContext`'s thread-local "active" container, so the client TOML can never be bound to the wrong mod.

#### Compatibility is verified on the oldest supported build

The Build workflow gains a second job, **`Compat · oldest 1.20.1 Forge (47.0.0)`**, which:

1. compiles the mod against **Forge 47.0.0** (`-Pforge_version=47.0.0`),
2. boots a **dedicated server** with that jar and runs the full **85-test** GameTest suite,
3. uploads both logs as an artifact when it fails.

This runs on every push and PR, in parallel with the main build. "Supports all 47.x" is now a green check you can point at rather than a promise.

#### Guards

- **`tools/check_static.py`** now fails the build if `forge_version_range` drifts off `[47,)`, if `forge_version` leaves the 47.x line, if `minecraft_version_range` widens beyond the tested `[1.20.1,1.21)`, if `mods.toml` stops interpolating `${forge_version_range}`, or if any post-47.0.0 helper (`fromNamespaceAndPath`, `ResourceLocation.parse`, `getContainer()`) reappears. Each rule was verified by deliberately reintroducing the offending value — the check reports it and exits non-zero.
- **CI cache keys** for ForgeGradle now hash `gradle.properties`, so changing the toolchain version cannot reuse a stale 47.4.27 cache directory.

#### Documentation & store copy

- Every store changelog header reads **`Forge 47.x (any 1.20.1 build)`** instead of `47.4.27+`.
- The CurseForge/Modrinth upload sheets now say to leave the **Forge version** dropdown empty ("all") and list the dependency as `>= 47` with the built/tested builds spelled out.
- `README.md` and `docs/RELEASING.md` requirements updated to match.

### Upgrade notes

- **Network protocol stays `9`.** No packet, field, or sync payload changed in 0.3.2, so a 0.3.1 client and a 0.3.2 server remain wire-compatible and **no protocol bump was needed**. (0.3.0 and older still use `8`/`7` and cannot connect.)
- **No data or config changes.** Profiles (schema `3`), sealed runes (schema `2`), `skylla-server.toml`, `skylla-client.toml`, runes, coins, Resonance, and Attunement Sets carry over untouched — including when you downgrade your Forge build.
- **No gameplay changes.** Run, drop, craft, and combat behaviour are identical to 0.3.1. The Java diff is limited to swapping the three post-47.0.0 helpers for their equivalents — same inputs, same outputs.

### Upgrading

1. Fully close Minecraft, then **delete every older SKYLLA jar** from `mods/`.
2. Install **`skylla-0.3.2-forge-1.20.1.jar`** on **both client and server**, and verify it against the attached `.sha256`.
3. Keep your existing Forge build — **any 1.20.1 47.x release works**, from 47.0.0 to 47.4.29. No Forge upgrade is required to run this version.
4. Requires **Minecraft 1.20.1** and **Java 17**. No library mods.

### Verification

- **`tools/check_static.py`:** **141 Java classes** — the new Forge-range and helper guards, 360 runes, 11 rarities, 383-slot atlas, and the existing JSON/lang, import, and pure-math audits.
- **85/85 Forge GameTests** on **both** the newest (47.4.29) and the oldest (47.0.0) 1.20.1 Forge builds — the 47.0.0 run ends with `All 85 required tests passed`.
- **`tools/verify_release_jar.py`** audits manifest/`mods.toml` version `0.3.2`, the interpolated Forge range inside the published jar, 360 runes, 10 chests, and all assets.

**Full changelog:** [`v0.3.1...v0.3.2`](https://github.com/thehardysaint/SKYLLA/compare/v0.3.1...v0.3.2)
