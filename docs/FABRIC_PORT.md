# Fabric port — state, plan, and what is actually proven

This document exists so the Fabric work is not vague. It records what the repository does today, what the
Fabric target needs, and the order the remaining work has to happen in. Every claim here is checkable against
the repo or CI.

## Where the code lives

| Path | Contents | Compiled by |
| :--- | :--- | :--- |
| `src/main/java` | 93 shared vanilla files, **loader-free** | all loaders |
| `src/main/resources` | shared assets + datapack data | all loaders |
| `src/forge/java` | 47 loader-coupled files (`net.minecraftforge.*`) | Forge + NeoForge |
| `src/neoforge/java` | NeoForge-only deltas — empty: NeoForge 1.20.1 **is** Forge 47.1 forked | NeoForge |
| `src/fabric/java` | Fabric target | Fabric |
| `src/test/java` | 85 GameTests (Forge/NeoForge harness) | Forge + NeoForge |

The split is enforced, not documented: `tools/check_static.py` fails if any file under `src/main/java`
imports `net.minecraftforge.*`, `net.neoforged.*` or `net.fabricmc.*`. A duplicate package between
`src/main/java` and a loader dir is a compile error, so drift cannot hide.

Verified in CI: with the 47 files moved to `src/forge/java`, the Forge (47.4.29), oldest-Forge (47.0.0) and
NeoForge (47.1.106) jobs all still pass 85/85. The refactor did not change behaviour.

## What the Fabric target needs

The shared core is *not* loader-agnostic in its dependencies. It imports 17 classes that currently exist only
in `src/forge/java`, so Fabric needs a class of the same fully-qualified name and compatible static API:

| Missing on Fabric | Shared callers | Used for |
| :--- | :--- | :--- |
| `SkyllaConfig` | 8 files, 20 accessors | config values (149 options in the Forge version) |
| `ProfileService` | 3 | per-player profile persistence + sync |
| `ForgeCompat` | 8 | `id(ns,path)` / `parse(s)` — pure vanilla, trivially portable |
| `ChestService` | 3 | chest odds + tier reload |
| `SkyllaNetwork` | 4 | packet channel |
| `SkyllaItems`, `SealedRuneItem` | 3 | sealed rune item |
| `RuneAbility`, `LeveledRuneAbility` | 2 | ability base classes |
| `RuneStatusService`, `CheatService`-adjacent helpers | 2 | HUD sync |
| `ChestService`, `SkyllaCommand`, `Skylla` | several | commands, entrypoint |

Measured Fabric build state: **100 errors across 32 shared files** (mostly cascading from those 17 classes).

## Order of work

1. **Toolchain** — Loom applied for `-Ploader=fabric`, Mojang official mappings (required: the shared core is
   written in official names; Yarn would rename every shared symbol), `fabric.mod.json`, access widener.
   *Done in the repo; first build reached javac.*
2. **Trivial bridges** — `ForgeCompat` (pure vanilla), `ChestService` RNG/math helpers, `SkyllaItems.entries`
   → registry-backed on Fabric.
3. **Config** — port 149 documented options to a Fabric config (Cloth Config or a TOML reader) behind the same
   static accessors, so no shared file changes.
4. **Items/registry** — `SealedRuneItem` on Fabric item API, including the sealed-rune schema 2 payload.
5. **Networking** — `SimpleChannel` → Fabric networking for the 14 packet classes; keep wire protocol `9`.
6. **Capabilities** — the Forge capability pair → a Fabric attachment/component equivalent.
7. **Events** — damage/death/tick/advancement → Fabric callbacks, keeping behaviour identical.
8. **Client** — 5 files (1,003-line HUD overlay, 816-line client config, keybinds, screens) on Fabric's HUD and
   screen APIs.
9. **GameTests** — 85 tests re-hosted on `fabric-gametest-api-v1`.
10. **Release** — third jar, `verify_release_jar.py --loader fabric`, store copy, notes, poster.

## Why this is not in v0.3.3

v0.3.3 is published with the Forge and NeoForge jars. Adding a third jar to a published release would mean
re-tagging it, which this repository does not do. The Fabric jar ships in **v0.3.4** when it builds and boots.

## Honesty rules for this port

- No Fabric jar is published until a dedicated Fabric server boots it and the GameTest gate passes.
- `check_static.py` refuses to produce a release whose Fabric entrypoint is missing, so a jar that launches
  and does nothing cannot slip out.
- If a shared file has to change to satisfy Fabric, the change must keep the Forge jobs green in the same
  commit — the three targets share one truth, and the CI matrix is the referee.
