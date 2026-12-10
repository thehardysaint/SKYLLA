## [0.3.4] - 2026-12-10

![SKYLLA v0.3.4](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.4/skylla-v0.3.4-constellation.png)

SKYLLA now ships three jars — Forge, NeoForge and Fabric. Each is built and booted on a real dedicated server in its own CI job before it is published. Fabric is a genuine port, not a repackaged Forge jar.

### Downloads

- **Forge:** `skylla-0.3.4-forge-1.20.1.jar` — declares `[47,)`, so every 1.20.1 Forge build works; built against 47.4.29.
- **NeoForge:** `skylla-0.3.4-neoforge-1.20.1.jar` — declares `[47.1,47.2)`, NeoForge 1.20.1 only; built against 47.1.106.
- **Fabric:** `skylla-0.3.4-fabric-1.20.1.jar` — Minecraft `~1.20.1`; needs Fabric Loader 0.16.14 and Fabric API 0.92.3 or newer.
- Install **one** jar. They are not interchangeable, and putting more than one in `mods/` is not supported.

### Fabric

- Ship full content on Fabric: 360 runes, 373 tree nodes, 12 categories, the item, the config system, all network channels, all five datapack listeners (chests, sell values, loot, discovery, rune metadata), per-player profile storage under `<world>/skylla/`, combat and kill discovery, lifecycle and passive ticks, the HUD, the menu keybind and the client caches.
- Run **73 of the 85 GameTests** on Fabric; the other 12 assert on damage-event mutation and stay on Forge rather than being rewritten into tests that cannot fail.
- **Known limitation:** Forge hands SKYLLA a damage event it can rewrite, so amplifying and mitigating runes change the hit before it lands. Fabric's pre-damage callback receives the amount by value, so the port applies the difference as follow-up damage on the next tick — same tick, suppressed so it cannot re-trigger runes, clamped so mitigation never becomes extra damage — but knockback and invulnerability frames are not identical to Forge's single mutated hit. Closing that gap needs a `LivingEntity` mixin, which this release does not add.

### Fixed

- An empty sell-value datapack no longer wipes the price table: "no datapack" now means "no overrides" instead of "nothing is sellable".
- Give the Fabric config the selling rules and tuning it was missing — `allowEnchantedItems` no longer defaults to `true`, the nine-entry vanilla sell blacklist is present, and salvage is 35%/25% instead of 25%/5.
- Stop the Fabric TOML parser from discarding `[section]` headers, which had collapsed every rune family's `enabled` and `powerMultiplier` onto one another.
- Keep the network protocol version in one place instead of being written down once per loader.

### Notes

- Nothing changes in play on Forge or NeoForge: same 360 runes, 373 tree nodes, 85 GameTests.
- Network protocol stays **`9`**; Forge and NeoForge 0.3.3 and 0.3.4 interoperate. A Forge client with a Fabric server is **not** a supported pairing.
- Configs and saves carry over: profile schema `3`, sealed rune schema `2`.
- Delete the old jar first and install exactly one jar for your loader.
- Still missing on Fabric in this release: `/skylla` commands, and the four tuning values `lifestealKillChancePercent`, `shuraKillChancePercent`, `worldLootEnabled` and `globalChanceMultiplier`, whose call sites were still in Forge's discovery and loot adapters. Both are fixed in v0.3.5.

Production release.
