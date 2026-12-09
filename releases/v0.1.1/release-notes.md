## [0.1.1 · Sealed Rune Tomes, Ability HUD, Search & Multiplayer Hardening](https://github.com/thehardysaint/SKYLLA/compare/v0.1.0...v0.1.1) (2026-12-06)

![SKYLLA v0.1.1 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.1.1/skylla-v0.1.1-constellation.png)

*Discover. Collect. Empower. Transcend.*

A substantive feature and audit-hardening release: **Sealed Rune Tomes** start dropping in 20 vanilla structure chest tables, an optional **Aegis / Bloodrush status HUD** keeps cooldowns visible in combat, the Rune Menu gains **spoiler-safe search and 5 sort modes**, and a full code, probability, and multiplayer audit closes client-config desyncs, revision persistence, RNG bias, and pet/ally/Armor Stand farming exploits.

### Highlights

- **Sealed Rune Tomes (`skylla:sealed_rune`)** hide a bound rune in 20 vanilla chest tables across 5 datapack rules, injected at most once per generated chest.
- **Decipher or salvage:** right-click (or `/skylla tome decipher`) to unlock an unowned rune, or receive **max(25, 35% of store price)** in Runic Coins when you already own it. Failed uses never consume the tome.
- **Ability status HUD** shows Aegis readiness and Bloodrush surges above the hotbar with **zero per-tick network traffic**.
- **Spoiler-safe search** that never leaks hidden names, plus **5 sort modes** and a scrollable chest odds table that cannot clip.
- **Audit fixes** stop pets, allies, teammates, Armor Stands, and FakePlayers from farming runes, and remove a client/server config desync that could display wrong numbers on dedicated servers.

### Changes

#### Sealed Rune Tomes (`skylla:sealed_rune`)

- Glowing 16×16 inscribed tablets (max stack 16, bound rune stored in NBT `SkyllaRune`) injected at most once per generated chest through Forge's `SealedRuneLootModifier` and the `LootContext` world-seed `RandomSource`.
- **Built-in world-loot coverage — 20 vanilla chest tables across 5 datapack rules:**
  - *Dungeons & Temples (8%):* Simple Dungeon, Desert Pyramid, Jungle Temple, Abandoned Mineshaft, Shipwreck Treasure → Stoneguard 40% / Execution 35% / Lifesteal 25%
  - *Overworld Treasure (12%):* Buried Treasure, Woodland Mansion, Pillager Outpost → Execution 40% / Stoneguard 30% / Lifesteal 30%
  - *Nether & Ruined Portals (10%):* Nether Bridge, all 4 Bastion chest tables, Ruined Portal → Bloodrush 45% / Execution 30% / Shura 25%
  - *Strongholds (10%):* Library, Crossing, Corridor → Lifesteal 35% / Bloodrush 35% / Aegis 30%
  - *End & Deep Dark (14%):* End City Treasure, Ancient City, Ancient City Ice Box → Aegis 40% / Shura 35% / Lifesteal 25%
- **Salvage values** at the default 35%: Stoneguard **210** · Lifesteal **175** · Execution **280** · Bloodrush **420** · Shura **525** · Aegis **770** Runic Coins.
- **Never lost on failed use:** blank or corrupted seals, disabled runes, muted salvage, or a `Long.MAX_VALUE` balance reject all leave the tome intact. Tooltips stay spoiler-safe (`Sealed: ???` until discovered or `F3+H`), tomes are blacklisted from selling by default, and all 6 bound variants appear in Creative *Tools & Utilities*.
- **Admin command:** `/skylla tome give <rune> [count] [player]` (op level 2; splits into stacks of 16 and drops overflow at the player's feet).
- **Datapack API:** `data/<namespace>/skylla/loot/<rule>.json` supports `enabled`, `loot_table`/`loot_tables`, `loot_table_prefix`, `chance_percent` (`0..100`), `count` or `min_count`/`max_count` (`1..16`), and weighted `runes`. New `[discovery.tomes]` server config: `worldLootEnabled`, `globalChanceMultiplier` (`0..5`), `allowDuplicateSalvage`, `salvagePercentOfStorePrice` (`0..100`), and `minimumSalvageCoins`.

#### Ability Status HUD (`skylla-client.toml`)

- Compact themed chips above the right end of the hotbar, hidden in menus, F1, and spectator mode.
- **Aegis:** a green **Ready** bar or a live cooldown countdown (`20s` → `0.1s`) with a depleting progress bar.
- **Bloodrush:** a live surge timer that appears only while its exact Speed/Strength effects are active — beacon effects, longer external potions, and mismatched amplifiers are never misreported.
- **Zero per-tick traffic:** `S2CSyncRuneStatusPacket` is sent only on login, respawn, dimension change, Aegis proc, and config reload, and clients count down locally with clock-regression clamping.
- Configured in `config/skylla-client.toml` under `[hud]`: `enabled = true`, `offsetX = 0`, `offsetY = 0`.

#### Rune Menu Search, Sort & Layout

- **Spoiler-safe search** in Collection and Store matches visible name, ID, category, rarity (only once revealed), and `???`/undiscovered; locked runes never match hidden names, IDs, or rarities. Typing `L` while the box is focused no longer closes the menu, and `Esc`/`Enter` unfocuses.
- **5 sort modes:** Default · Status (Collection: active → owned → unowned; Store: unowned first) · Rarity · Name · Price.
- **Scrollable chest odds table** with its own scissor and scrollbar, so 6 runes + 3 cashback bands + the duplicate rule are never clipped above the Open button.
- **Narrow-window Sell layout** centers the 9×4 grid above full-width Sell buttons and a compact quote row instead of producing a negative-width panel, and the view explicitly notes that selling scans all 36 main-inventory slots.

#### Audit Fixes & Multiplayer Hardening

- **Fixed Aegis stat-line argument swap:** trigger % and absorb % rendered in reversed order; the line now reads `(>=25.0% max HP, -50.0% dmg, 20.0s CD)` and is covered by a direct string regression test.
- **Fixed dedicated-server config desync:** the menu, `statLines()`, `allowsProjectiles()`, HUD bars, and Sealed Rune tooltips previously read the client's local `SkyllaConfig`. `AbilityTuning` now travels in `S2CSyncEconomyPacket`, and client code (except the single audited pre-sync fallback in `ClientEconomySnapshot`) is statically forbidden from referencing `SkyllaConfig`.
- **Fixed profile `revision` loss:** it was not saved in NBT and was reset by `copyFrom`; it now persists under `Revision` and copies monotonically (`max(this, other)`).
- **Anti-farming and anti-griefing guards:** offensive runes and kill discovery no longer trigger on **Armor Stands**, **FakePlayers**, scoreboard teammates, or your own tamed entities, and defensive runes ignore allied/owned/ArmorStand/FakePlayer attackers, so teammates and pets cannot burn Aegis cooldowns. Un-teamed PvP remains fully functional.
- **Deterministic, unbiased probability math:**
  - `ChestTier.runeWeights` and economy packet chest decoding now use sorted/insertion-ordered `LinkedHashMap`s instead of depending on `Map.copyOf` iteration order.
  - `ChestService.nextLongBounded` replaces the biased `nextLong() & Long.MAX_VALUE % bound` with power-of-two masking plus JDK-style overflow rejection sampling for totals above `Integer.MAX_VALUE`.
  - `ChestService.cashbackProbabilities` and client chest odds exclude disabled/unknown runes from the denominator to match server rolls exactly, and `ChestService.percentOf` keeps coin previews overflow-safe.
  - Per-rune discovery fallbacks no longer suppress each other (an Aegis kill rule previously hid Shura's boss fallback), with at most one datapack roll per rune per kill ordered by `(source, id)`. Added `discovery.advancementDiscoveryEnabled` (`true`).
- **Command and lifecycle fixes:** `/skylla chest open` no longer double-posts unlock messages when `announceUnlocks` is on; the unlock chat message no longer hardcodes `[L]`; live `skylla-server.toml` edits handle both `Loading` and `Reloading`, re-syncing economy and ability status and re-normalizing loadouts when `maxActiveRunes` drops; `ChestTier.icon()` uses the tier's namespace rather than hardcoding `skylla`; `S2CSyncEconomyPacket` order is preserved and `tick()` rebuilds the Sell view on economy/datapack reloads.

### Verification

- Static checks (`tools/check_static.py`): **86 Java classes** plus JSON syntax, PNG IHDR integrity across all textures, package/import resolution, client-only class leak checks, the client `SkyllaConfig` desync guard, translatable keys and `%s`/`%d` argument counts, dynamic rune/category/chest lang keys and icons, registered item model/texture/lang/blacklist checks, GLM manifest resolution, and world-loot rule schema validation.
- Headless Forge dedicated server: **33/33 automated GameTests** (+11 new tests covering Sealed Rune NBT and sale protection, decipher/salvage atomicity and overflow, survival consumption rules, all 20 loot tables verified against the live server `LootDataManager` with seeded rolls, ArmorStand/pet/team anti-farming, per-rune discovery fallback and single-roll-per-kill, NBT/monotonic `revision`, `AbilityTuning` wire round-trip and stat-line order, `RuneListFilter` spoiler safety and all sort modes, HUD countdown/format/surge math, and `nextLongBounded` uniformity plus effective cashback odds).
- The release workflow additionally verifies Sealed Rune classes/model/texture, GLM JSONs, and all 5 world-loot rules inside the reobfuscated jar before attaching the jar and SHA-256 checksum.
- Headless CI cannot render an OpenGL window, so interactive visual QA (HUD placement against other mods' hotbar overlays, search typing, narrow-window Sell) and a human 2-player playtest remain recommended before public modpack distribution.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.1.1-forge-1.20.1.jar`** below and verify it against the attached `.sha256`.
3. Place it in `mods/` on **both client and server**.

> **⚠ Breaking:** network protocol is now `5` (v0.1.0 and v0.1.1 cannot cross-connect) because v0.1.1 adds the `skylla:sealed_rune` item, `AbilityTuning` sync fields, and `S2CSyncRuneStatusPacket`. Existing profiles upgrade automatically (`Revision` is now persisted), and new `[discovery]`/`[discovery.tomes]` keys plus `config/skylla-client.toml` are written with defaults.

**Full changelog:** [`v0.1.0...v0.1.1`](https://github.com/thehardysaint/SKYLLA/compare/v0.1.0...v0.1.1)
