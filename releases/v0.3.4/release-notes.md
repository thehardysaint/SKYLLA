## [0.3.4 · Third Loader](https://github.com/thehardysaint/SKYLLA/compare/v0.3.3...v0.3.4) (2026-12-06)

![SKYLLA v0.3.4 — Forge, NeoForge and Fabric](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.4/skylla-v0.3.4-constellation.png)

**SKYLLA now ships three jars: Forge, NeoForge and Fabric.** Each is built, booted on a real dedicated
server and tested in its own CI job before it is published. Fabric is a genuine port, not a repackaged
Forge jar.

### Downloads

| Loader | File | Declared target | Built against |
| :--- | :--- | :--- | :--- |
| **Forge** | `skylla-0.3.4-forge-1.20.1.jar` | `[47,)` — every 1.20.1 Forge build | 47.4.29 |
| **NeoForge** | `skylla-0.3.4-neoforge-1.20.1.jar` | `[47.1,47.2)` — NeoForge 1.20.1 only | 47.1.106 |
| **Fabric** | `skylla-0.3.4-fabric-1.20.1.jar` | Minecraft `~1.20.1` | Fabric Loader 0.16.14, Fabric API 0.92.3 |

Install **one** jar. They are not interchangeable, and putting more than one in `mods/` is not supported.

### Fabric: what works, and the one thing that behaves differently

The port is real. On a Fabric dedicated server the jar loads as a mod, registers its item, config,
network channels and all five datapack listeners, stores each player's profile, and runs the shared
gameplay suite:

| Area | Fabric |
| :--- | :--- |
| 360 runes, 373 tree nodes, 12 categories | same content, shared source |
| Item, config, networking | registered |
| Datapacks (chests, sell values, loot, discovery, rune metadata) | all five listeners registered |
| Profile storage | per-player NBT under `<world>/skylla/` |
| Combat, kill discovery, lifecycle, passive tick | wired |
| HUD, menu keybind, client caches | wired |
| GameTests | **73 of 85** |

**The difference:** Forge hands SKYLLA a damage event it can rewrite, so a rune that amplifies or mitigates
damage changes the hit before it lands. Fabric's pre-damage callback receives the amount **by value**, so
Fabric cannot do that. The port applies the difference as follow-up damage on the next tick — same tick,
suppressed so it cannot re-trigger runes, clamped so mitigation never becomes extra damage — but knockback
and invulnerability frames are not identical to Forge's single mutated hit. Closing the gap properly needs
a `LivingEntity` mixin, which this release does not add.

The other 12 tests do not run on Fabric because they assert on exactly that mutation. They remain on Forge
rather than being rewritten into tests that cannot fail. Full detail: [`docs/FABRIC_PORT.md`](docs/FABRIC_PORT.md).

**Not on Fabric yet:** `/skylla` commands, and four tuning values (`lifestealKillChancePercent`,
`shuraKillChancePercent`, `worldLootEnabled`, `globalChanceMultiplier`) that are stored with the right
defaults but whose call sites are still in Forge's discovery and loot adapters.

### What is verified, and how

| Job | What it proves |
| :--- | :--- |
| `Build & GameTest (Forge 1.20.1)` | 85/85 on Forge 47.4.29 |
| `Compat · oldest 1.20.1 Forge (47.0.0)` | 85/85 on the oldest supported Forge build |
| `NeoForge 1.20.1 (47.1.106)` | 85/85 on a real NeoForge server |
| `Fabric 1.20.1` | 73/73 on a real Fabric server, after asserting the jar is a real Fabric mod |

The Fabric job does not take the build on trust. It unzips the jar and fails if `fabric.mod.json`, the
access widener or the main entrypoint class is missing — a jar that Fabric silently ignores had shipped
once, and that is now a gate rather than something a log has to reveal.

Each jar is audited by `tools/verify_release_jar.py --loader forge|neoforge|fabric` before upload and gets
a `.sha256` alongside it.

### Bugs this release fixed in shared code

Porting forced behaviours into the open that the Forge-only suite never reached:

- **An empty sell-value datapack wiped the price table.** The listener replaced the built-in values with an
  empty map, so every item became unsellable. Now "no datapack" means "no overrides".
- **The Fabric config was missing selling rules and tuning.** `allowEnchantedItems` defaulted to `true`
  (Forge protects enchanted gear), the sell blacklist was missing nine vanilla entries, salvage was 25%/5
  instead of 35%/25, and four tuning values did not exist at all.
- **The Fabric TOML parser discarded `[section]` headers**, collapsing every rune family's `enabled` and
  `powerMultiplier` onto one another.
- **The network protocol version was written down twice**, once per loader. It now lives in one place.

### Upgrade notes

- **Nothing changes in play on Forge or NeoForge.** Same 360 runes, 373 tree nodes, 85 GameTests.
- **Network protocol stays `9`.** Forge and NeoForge 0.3.3 and 0.3.4 interoperate. A Forge client and a
  Fabric server are **not** a supported pairing.
- **Configs and saves carry over.** Profile schema `3`, sealed rune schema `2`.
- **Delete the old jar first.** Install exactly one jar for your loader.
