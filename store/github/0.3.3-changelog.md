## [0.3.3 · Second Forge](https://github.com/thehardysaint/SKYLLA/compare/v0.3.2...v0.3.3) (2026-12-06)

![SKYLLA v0.3.3 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.3/skylla-v0.3.3-constellation.png)

**SKYLLA now ships two jars: one for Forge, one for NeoForge.** Same mod, same content, same protocol — built, booted and tested separately on each loader so neither is a guess. Fabric is coming next as v0.4.0; it is a genuine port rather than a repackage, so it gets its own release instead of a jar that crashes on launch.

### Downloads

| Loader | File | Declared Forge range | Built against |
| :--- | :--- | :--- | :--- |
| **Forge** | `skylla-0.3.3-forge-1.20.1.jar` | `[47,)` — every 1.20.1 Forge build | 47.4.29 |
| **NeoForge** | `skylla-0.3.3-neoforge-1.20.1.jar` | `[47.1,47.2)` — NeoForge 1.20.1 only | 47.1.106 |

Pick the jar that matches your loader. **They are not interchangeable.**

### Why two jars instead of one

On Minecraft 1.20.1, NeoForge is a fork of Forge 47.1 — it kept the `net.minecraftforge` packages and the `forge` mod ID, which is why one 1.20.1 file often carries both tags. Two things still make a separate file the honest option:

1. **NeoForge stopped at 47.1.106** (May 2024). The Forge jar declares `[47,)` and is built against 47.4.29, so its declared range is a promise NeoForge cannot keep. The NeoForge jar is capped at `[47.1,47.2)` — it only claims what it was actually tested against.
2. **The loaders load different things.** A jar verified to boot on Forge 47.4.29 is not thereby verified on a NeoForge runtime, even a binary-compatible one. The NeoForge jar is compiled against `net.neoforged:forge:1.20.1-47.1.106` and booted on a real NeoForge server before it is published.

Both jars come from the identical source set. The only differences are the dependency coordinate, the jar name and the declared range, all selected by `-Ploader=forge|neoforge`.

### What is verified, and how

Three CI jobs run on every push, and the release repeats the work before publishing:

| Job | What it proves |
| :--- | :--- |
| `Build & GameTest (Forge 1.20.1)` | 85/85 GameTests on **Forge 47.4.29** |
| `Compat · oldest 1.20.1 Forge (47.0.0)` | 85/85 on the **oldest** supported Forge build |
| `NeoForge 1.20.1 (47.1.106)` | 85/85 on a **real NeoForge server** |

The NeoForge job is not theoretical: its log shows `Forge mod loading, version 47.1.106` with `net.neoforged.fancymodloader` on the classpath, then `All 85 required tests passed`.

Each jar is also audited before upload. `tools/verify_release_jar.py` now takes `--loader` and fails if a jar declares the wrong range for its loader, or if any single build number leaks into the declared dependency range.

### Fabric — the honest status

Fabric support is **not** in this release, and the reason is scope rather than priority. Of 104 non-client source files, **42** import Forge directly; the client layer adds **14,215 lines across 36 files** of Forge-only UI (screens, HUD overlays, keybinds). On top of that: capabilities have no Fabric equivalent, `SimpleChannel` becomes Fabric networking, both `ForgeConfigSpec`s need replacing, and the 85 GameTests run on Forge's harness.

That is a multi-week port with real behavioural risk in the GUI. Shipping a stub jar would have crashed on launch, so Fabric is scheduled as **v0.4.0 with full parity** — every screen, every mechanic, all 85 tests — and from v0.4.0 onward all three loaders will be kept in step.

### Upgrade notes

- **Nothing changes in play.** Same 360 runes, 373 tree nodes, 12 categories, 85 GameTests.
- **Network protocol stays `9`.** No packet, field or payload changed, so 0.3.2 and 0.3.3 interoperate. A Forge client and a NeoForge server are *not* a supported pairing in general — match your loader.
- **Configs and saves carry over.** Profile schema `3`, sealed rune schema `2`, both TOMLs, runes, coins, Resonance and Attunement Sets are untouched.
- **Delete the old jar first.** Putting both new jars in one `mods/` folder is wrong: install only the one for your loader.

### Verification

- **`tools/check_static.py`:** 141 Java classes, plus guards on the shared range, the NeoForge pin, the per-loader declared ranges, and CI coverage of both jars.
- **255 GameTest runs** across the three jobs (85 × 3).
- **`tools/verify_release_jar.py --loader forge|neoforge`** audits each published jar's metadata and declared range.

**Full changelog:** [`v0.3.2...v0.3.3`](https://github.com/thehardysaint/SKYLLA/compare/v0.3.2...v0.3.3)
