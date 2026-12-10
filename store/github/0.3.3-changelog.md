## [0.3.3] - 2026-12-10

![SKYLLA v0.3.3](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.3/skylla-v0.3.3-constellation.png)

SKYLLA now ships two jars — one for Forge, one for NeoForge. Same mod, same content, same protocol, each built and booted on its own loader so neither is a guess. Fabric is not in this release.

### Downloads

- **Forge:** `skylla-0.3.3-forge-1.20.1.jar` — declares `[47,)`, so every 1.20.1 Forge build works; built against 47.4.29.
- **NeoForge:** `skylla-0.3.3-neoforge-1.20.1.jar` — declares `[47.1,47.2)`, NeoForge 1.20.1 only; built against 47.1.106.
- Install **one** jar. They are not interchangeable, and putting more than one in `mods/` is not supported.

### Why two jars

- On 1.20.1, NeoForge is a fork of Forge 47.1 that kept the `net.minecraftforge` packages and the `forge` mod ID, which is why one 1.20.1 file often carries both tags. Two things still make a separate file the honest option.
- **NeoForge stopped at 47.1.106** (May 2024), so the Forge jar's `[47,)` range is a promise NeoForge cannot keep. The NeoForge jar declares `[47.1,47.2)` and only claims what it was tested against.
- **The loaders load different things.** A jar verified to boot on Forge 47.4.29 is not thereby verified on a NeoForge runtime, so the NeoForge jar is compiled against `net.neoforged:forge:1.20.1-47.1.106` and booted on a real NeoForge server before publishing.
- Both jars come from the identical source set; only the dependency coordinate, jar name and declared range differ, selected by `-Ploader=forge|neoforge`.
- Audit each jar before upload with `tools/verify_release_jar.py --loader`, which fails if a jar declares the wrong range for its loader or leaks a single build number into the range.

### Not in this release

- Fabric support is **not** included, and the reason is scope rather than priority. Of 104 non-client source files, **42** import Forge directly, and the client layer adds **14,215 lines across 36 files** of Forge-only UI. Capabilities have no Fabric equivalent, `SimpleChannel` becomes Fabric networking, both `ForgeConfigSpec`s need replacing, and the 85 GameTests run on Forge's harness.
- That is a multi-week port with real behavioural risk in the GUI, and a stub jar would have crashed on launch, so Fabric is scheduled as **v0.4.0 with full parity**: every screen, every mechanic, all 85 tests. From v0.4.0 onward all three loaders will be kept in step.

### Notes

- Nothing changes in play: same 360 runes, 373 tree nodes, 12 categories.
- Network protocol stays **`9`**; no packet, field or payload changed, so 0.3.2 and 0.3.3 interoperate. A Forge client with a NeoForge server is *not* a supported pairing in general — match your loader.
- Configs and saves carry over: profile schema `3`, sealed rune schema `2`, both TOMLs, runes, coins, Resonance and Attunement Sets are untouched.
- Delete the old jar first and install only the one for your loader.

Production release.
