## [0.3.5] - 2026-12-10

![SKYLLA v0.3.5](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.5/skylla-v0.3.5-constellation.png)

A Fabric parity hotfix. In v0.3.4 the Fabric jar was not running the mod it claimed to: `/skylla` did not exist, and every config value written under a TOML table was parsed and then discarded, so a Fabric server ran on defaults regardless of its config. Both are fixed and now covered by tests, and the per-hit path lost a shared lock.

### Fixed

- Restore `/skylla` on Fabric. The command tree lived in `src/forge` and was registered from Forge's `RegisterCommandsEvent`; its only Forge-bound members were that event, `@SubscribeEvent` and the class annotation. It now lives in `src/main/java` as a plain `register(CommandDispatcher)`, called from Forge's event bus and from Fabric's `CommandRegistrationCallback` — same tree, one copy, both loaders, with permission level 2 for anything that mutates balances or discovery. A command that was never registered produces no load-time error, which is exactly why this shipped; the Fabric job now asserts on a live server that `/skylla` and its subcommands reached the dispatcher.
- Make the Fabric config reader honour sectioned keys. Forge writes nested tables such as `[discovery.tomes]`, while the Fabric accessors read flat keys (`tomeWorldLootEnabled`), so every sectioned key parsed cleanly, was never read and kept its default — including `[economy.selling]`, `[ascension]` and `[discovery]`, not only the four tuning values named in the 0.3.4 notes. One `KEY_PATHS` table now maps Forge's qualified path to the accessor key in both directions, and the generated file is written in Forge's sectioned shape, so a config moves between loaders unchanged.
- Correct two Fabric defaults that disagreed with the spec: `lifestealKillChancePercent` defaulted to `0.02` and was read as a fraction where Forge holds `0.5` as a percentage (0.5%), and `shuraKillChancePercent` was `0.02` where Forge has `4.0` (4%). Both now match the spec and divide by 100.
- Use Forge's overflow-safe `floorPercent` for Fabric duplicate salvage, which previously computed `price * percent / 100` and overflowed `long` to a negative product near `Long.MAX_VALUE`.
- Add `tools/check_config_parity.py` to CI, failing the build on a Forge key with no Fabric route, a mapped pair whose defaults disagree, an accessor reading a key with no default, or a default nothing can reach — plus a GameTest that stages a real Forge-shaped file on a live Fabric server and asserts the values arrive.

### Optimized

- Make `RuneRegistry` copy-on-write behind a `volatile` snapshot: registration happens once at bootstrap, and lookups no longer take a class-level monitor shared by every player.
- Return the definition directly from `RuneRegistry.byId` and a pre-sorted view from `all()`, removing an `Optional` allocation per rune per combat, kill and passive loop and a 360-entry re-sort per call.
- Remove the `Optional` allocations in `RuneCatalog.familyOf` and `RuneLoadout.mechanicOf`, which ran three times per hit in the phase partition.

### Notes

- Nothing changes in play on Forge or NeoForge: same 360 runes, 373 tree nodes, 85 GameTests.
- **Fabric now reads your config.** If you worked around the old behaviour by editing defaults, check `config/skylla-server.toml` — the values you set are applied now. The file is rewritten in Forge's sectioned shape on first start, and existing flat keys are still accepted.
- Network protocol stays **`9`**; Forge and NeoForge 0.3.4 and 0.3.5 interoperate. A Forge client against a Fabric server is still not a supported pairing.
- Configs and saves carry over: profile schema `3`, sealed rune schema `2`. Delete the old jar first and install exactly one jar for your loader.
- **Still different on Fabric:** Forge hands SKYLLA a damage event it can rewrite; Fabric's pre-damage callback receives the amount by value, so the port applies the difference as follow-up damage on the next tick — suppressed so it cannot re-trigger runes and clamped so mitigation never becomes extra damage — but knockback and invulnerability frames are not identical to Forge's single mutated hit. Closing that needs a `LivingEntity` mixin, which this release does not add. The 12 tests that do not run on Fabric assert on exactly that mutation and stay on Forge.

### Downloads

- **Forge:** `skylla-0.3.5-forge-1.20.1.jar` — declares `[47,)`, every 1.20.1 Forge build; built against 47.4.29.
- **NeoForge:** `skylla-0.3.5-neoforge-1.20.1.jar` — declares `[47.1,47.2)`; built against 47.1.106.
- **Fabric:** `skylla-0.3.5-fabric-1.20.1.jar` — Minecraft `~1.20.1`; Fabric Loader 0.16.14 and Fabric API 0.92.3.

Requires **Minecraft 1.20.1** and **Java 17**. Install one jar, on the client and on the server for multiplayer.

Production release.
