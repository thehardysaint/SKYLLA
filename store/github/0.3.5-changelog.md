## [0.3.5 · Fabric Parity Hotfix](https://github.com/thehardysaint/SKYLLA/compare/v0.3.4...v0.3.5) (2026-12-06)

![SKYLLA v0.3.5 — Fabric Parity Hotfix](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.5/skylla-v0.3.5-constellation.png)

**A hotfix for the Fabric jar: it was not running the mod it claimed to.** Two defects, both silent, both
released in 0.3.4. Commands did not exist on Fabric, and every config value written under a TOML table was
parsed and then thrown away, so a Fabric server ran on defaults no matter what its config said. Both are
fixed, both now have a test that fails if they come back, and the per-hit path lost a lock while we were
in there.

Forge and NeoForge behaviour is unchanged. Nothing here changes gameplay on any loader.

### Downloads

| Loader | File | Declared target | Built against |
| :--- | :--- | :--- | :--- |
| **Forge** | `skylla-0.3.5-forge-1.20.1.jar` | `[47,)` — every 1.20.1 Forge build | 47.4.29 |
| **NeoForge** | `skylla-0.3.5-neoforge-1.20.1.jar` | `[47.1,47.2)` — NeoForge 1.20.1 only | 47.1.106 |
| **Fabric** | `skylla-0.3.5-fabric-1.20.1.jar` | Minecraft `~1.20.1` | Fabric Loader 0.16.14, Fabric API 0.92.3 |

Install **one** jar. They are not interchangeable, and putting more than one in `mods/` is not supported.

### `/skylla` did not exist on Fabric

The 690-line command tree lived in `src/forge` and was registered from Forge's `RegisterCommandsEvent`. Its
only Forge-bound members were that event, `@SubscribeEvent` and the class annotation — the tree itself is
plain Brigadier over shared code. On Fabric the mod simply had no commands.

It now lives in `src/main/java` as a plain `register(CommandDispatcher)`, called from Forge's event bus and
from Fabric's `CommandRegistrationCallback`. Same tree, one copy, both loaders:

```
/skylla                       profile & balance summary
/skylla profile [player]
/skylla rune list|info|activate|deactivate|toggle|buy
/skylla rune unlock|discover|revoke|ascend <rune> [player]   (permission 2)
/skylla loadout save|apply|clear <slot>
/skylla coins get|give|take|set ...   (mutations require permission 2)
/skylla chest open|buy · tome ... · sell · value
/skylla resonance ...
```

A command that was never registered produces no error at load time, which is exactly why this shipped. The
Fabric job now asserts, on a live server, that `/skylla` and its subcommands reached the dispatcher the
server actually serves from.

### The Fabric config read nothing under a table

Both loaders use `skylla-server.toml`, but they described it differently. Forge's spec writes nested
tables:

```toml
[discovery.tomes]
worldLootEnabled = false
```

The Fabric accessors read flat keys (`tomeWorldLootEnabled`). The reader recorded the section header and
stored `discovery.tomes.worldLootEnabled`, so the line parsed cleanly, was never read, and the server kept
its default. **Every sectioned key behaved this way** — not only the four tuning values named in the 0.3.4
notes, but `[economy.selling]`, `[ascension]` and `[discovery]` as well.

- One `KEY_PATHS` table now maps Forge's qualified path to the accessor key in both directions. The reader
  applies it, and the generated file is written in Forge's sectioned shape, so a config moves between
  loaders unchanged.
- Two defaults were wrong on top of that: `lifestealKillChancePercent` defaulted to `0.02` and was read as
  a fraction, while Forge's spec holds `0.5` as a **percentage** (0.5%). `shuraKillChancePercent` was
  `0.02` where Forge has `4.0` (4%). Both now match the spec and divide by 100.
- Duplicate salvage used `price * percent / 100`, which overflows `long` to a negative product near
  `Long.MAX_VALUE`; Fabric now uses Forge's overflow-safe `floorPercent`.

`tools/check_config_parity.py` runs in CI and fails the build on a Forge key with no Fabric route, a mapped
pair whose defaults disagree, an accessor reading a key with no default, or a default nothing can reach. A
new GameTest stages a real Forge-shaped file on a live Fabric server and asserts the values arrive.

### Optimisation on the per-hit path

Lookups were taking a class-level lock, and combat runs them once per rune per hit:

| Change | Before |
| :--- | :--- |
| `RuneRegistry` is copy-on-write behind a `volatile` snapshot | every lookup took a monitor that all players shared |
| `RuneRegistry.byId` returns the definition directly | an `Optional` allocated per rune per combat, kill and passive loop |
| `all()` returns a pre-sorted view | re-sorted 360 entries and copied the list on every call |
| `RuneCatalog.familyOf`, `RuneLoadout.mechanicOf` | `Optional` per rune, three times per hit, in the phase partition |

Registration happens once at bootstrap, so the copy-on-write cost is paid where it does not matter and the
read path never contends.

### What is verified, and how

| Job | What it proves |
| :--- | :--- |
| `Build & GameTest (Forge 1.20.1)` | 85/85 on Forge 47.4.29 |
| `Compat · oldest 1.20.1 Forge (47.0.0)` | 85/85 on the oldest supported Forge build |
| `NeoForge 1.20.1 (47.1.106)` | 85/85 on a real NeoForge server |
| `Fabric 1.20.1` | 75/75 on a real Fabric server, after asserting the jar is a real Fabric mod |

Fabric is 73 generated tests plus two hand-written ones: the config reader against a Forge-authored file,
and the `/skylla` tree actually being registered. Each jar is audited by
`tools/verify_release_jar.py --loader forge|neoforge|fabric` before upload and gets a `.sha256` alongside it.

### Still different on Fabric

Forge hands SKYLLA a damage event it can rewrite, so a rune that amplifies or mitigates changes the hit
before it lands. Fabric's pre-damage callback receives the amount **by value**, so the port applies the
difference as follow-up damage on the next tick — suppressed so it cannot re-trigger runes, clamped so
mitigation never becomes extra damage — but knockback and invulnerability frames are not identical to
Forge's single mutated hit. Closing that needs a `LivingEntity` mixin, which this release does not add. The
12 tests that do not run on Fabric assert on exactly that mutation and stay on Forge rather than being
rewritten into tests that cannot fail. Detail: [`docs/FABRIC_PORT.md`](docs/FABRIC_PORT.md).

### Upgrade notes

- **Nothing changes in play on Forge or NeoForge.** Same 360 runes, 373 tree nodes, 85 GameTests.
- **Fabric now reads your config.** If you worked around the old behaviour by editing defaults, check
  `config/skylla-server.toml` — the values you set are applied now. The file is rewritten in Forge's
  sectioned shape on first start; your existing flat keys are still accepted.
- **Fabric now has commands.** Permission level 2 for anything that mutates balances or discovery.
- **Network protocol stays `9`.** Forge and NeoForge 0.3.4 and 0.3.5 interoperate. A Forge client against a
  Fabric server is still not a supported pairing.
- **Configs and saves carry over.** Profile schema `3`, sealed rune schema `2`. Delete the old jar first:
  install exactly one jar for your loader.
