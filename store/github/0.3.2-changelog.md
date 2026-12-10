## [0.3.2] - 2026-12-09

![SKYLLA v0.3.2](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.2/skylla-v0.3.2-constellation.png)

One jar for every 1.20.1 Forge build. The mod now declares `forge_version_range=[47,)`, so it loads on anything from Forge **47.0.0** through **47.4.29** instead of refusing to start below 47.4.27.

### Forge compatibility

- Widen the declared mod dependency from `[47.4.27,)` to **`[47,)`**. The loader range was already `[47,)`; only the mod dependency narrowed it. `mods.toml` still interpolates the value from `gradle.properties`, so no build number is hardcoded in the shipped metadata.
- Run on a server pinned to **47.0.0**, **47.1.x**, **47.2.x**, **47.3.x** or **47.4.x**; previously Forge rejected the jar at load with a dependency-version error.
- Build against **47.4.29**, the last 1.20.1 Forge release, so the compiler still checks the newest API surface while the range covers all of 47.x. The Minecraft range stays `[1.20.1,1.21)`.
- Test the claim instead of asserting it: a dedicated CI job compiles against **47.0.0**, boots a dedicated server with that jar and runs the full GameTest suite on every push, so a future API regression fails the build rather than shipping a jar that breaks old servers.

### Fixed

- Replace three helpers that Forge backported from 1.21 into later 47.4.x builds — `ResourceLocation.fromNamespaceAndPath`, `ResourceLocation.parse(String)` and `FMLJavaModLoadingContext#getContainer()` — through a single `com.hardysaint.skylla.compat.ForgeCompat` seam at all 19 call sites. Compiling against 47.0.0 surfaced 18 errors from them.
- Fix the runtime failure those checks could not catch: `NoSuchMethodException: Skylla.<init>()`, because FML 47.0.x constructs mods with `getDeclaredConstructor()`. The mod entry point is now a no-arg constructor that resolves its context through `FMLJavaModLoadingContext.get()`.
- Resolve the client config's `ModContainer` from `ModList.get()` by mod id instead of the thread-local "active" container, so the client TOML can never bind to the wrong mod.
- Add static guards in `check_static.py` for the declared range, the toolchain line, the Minecraft range, the `mods.toml` interpolation and each of the three removed helpers — each rule confirmed by deliberately reintroducing the offending value. ForgeGradle cache keys now hash `gradle.properties` so a toolchain change cannot reuse a stale cache.
- Update every place the old range was quoted: store changelog headers now read **Forge 47.x (any 1.20.1 build)**, the CurseForge and Modrinth upload sheets say to leave the Forge version dropdown empty and depend on `>= 47`, and `README.md` plus `docs/RELEASING.md` match.

### Notes

- Network protocol stays **`9`**; no packet, field or payload changed, so a 0.3.1 client and a 0.3.2 server remain wire-compatible. 0.3.0 and older still use `8`/`7` and cannot connect.
- No data or config changes: profiles (schema `3`), sealed runes (schema `2`), both TOMLs, runes, coins, Resonance and Attunement Sets carry over untouched — including when you downgrade your Forge build.
- No gameplay changes; the Java diff only swaps the three helpers for equivalents.

### Downloads

- **Forge:** `skylla-0.3.2-forge-1.20.1.jar`

Requires **Minecraft 1.20.1** and **Java 17** — keep your existing Forge build, any 1.20.1 47.x release works. No library mods.

Production release.
