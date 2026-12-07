# SKYLLA v0.1.1 — Sealed Rune Tomes, Ability HUD, Search & Multiplayer Hardening

![SKYLLA v0.1.1 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.1.1/skylla-v0.1.1-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA is a vanilla+ Rune Collection & Ability System for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
Version **0.1.1** is a substantive feature and audit-hardening update: **Sealed Rune Tomes** now drop in
20 vanilla structure chest tables, an optional **Aegis / Bloodrush status HUD** keeps cooldowns visible in
combat, the Rune Menu gains **spoiler-safe search & 5 sort modes**, and a full code/probability/multiplayer
audit fixed client-config desyncs, revision persistence, RNG bias, and pet/ally/Armor-Stand farming exploits.

## Installation & Compatibility
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.1.1-forge-1.20.1.jar`** below and verify it against the attached `.sha256` file.
3. Place it in `mods/` on **both client and server**. Network protocol is bumped to **`5`** (v0.1.0 and
   v0.1.1 cannot cross-connect) because v0.1.1 adds the `skylla:sealed_rune` item, `AbilityTuning` economy
   sync fields, and the `S2CSyncRuneStatusPacket` ability-status packet.
4. Existing player profiles (`Revision` now persisted in NBT) and `skylla-server.toml` files upgrade
   automatically; new `[discovery]` / `[discovery.tomes]` keys and `config/skylla-client.toml` are written
   with defaults on first load.

## New Features

### 📜 Sealed Rune Tomes (`skylla:sealed_rune`)
- Glowing 16×16 inscribed tablets (max stack 16, bound rune stored in NBT `SkyllaRune`) injected at most once
  per generated chest via Forge's `SealedRuneLootModifier` global loot modifier and `LootContext`'s
  world-seed `RandomSource`.
- **Built-in world-loot coverage (20 vanilla chest tables, 5 datapack rules):**
  - *Dungeons & Temples (8%):* Simple Dungeon, Desert Pyramid, Jungle Temple, Abandoned Mineshaft,
    Shipwreck Treasure → Stoneguard 40% / Execution 35% / Lifesteal 25%
  - *Overworld Treasure (12%):* Buried Treasure, Woodland Mansion, Pillager Outpost →
    Execution 40% / Stoneguard 30% / Lifesteal 30%
  - *Nether & Ruined Portals (10%):* Nether Bridge, all 4 Bastion chest tables, Ruined Portal →
    Bloodrush 45% / Execution 30% / Shura 25%
  - *Strongholds (10%):* Library, Crossing, Corridor → Lifesteal 35% / Bloodrush 35% / Aegis 30%
  - *End & Deep Dark (14%):* End City Treasure, Ancient City, Ancient City Ice Box →
    Aegis 40% / Shura 35% / Lifesteal 25%
- **Right-click (or `/skylla tome decipher`):** unlocks an unowned rune (`DiscoverySource.EXPLORATION`) with
  enchant/end-rod FX and level-up chime; if already owned, salvages for
  **`max(minimumSalvageCoins, floor(storePrice * salvagePercentOfStorePrice / 100))`** — default
  **max(25, 35%)**: Stoneguard **210** · Lifesteal **175** · Execution **280** · Bloodrush **420** ·
  Shura **525** · Aegis **770** Runic Coins.
- **Never lost on failed use:** blank/corrupted seals, disabled runes, muted salvage, or a `Long.MAX_VALUE`
  balance reject without consuming the tome. Spoiler-safe tooltip (`Sealed: ???` until discovered or `F3+H`).
  Blacklisted from item selling by default. All 6 bound variants appear in Creative *Tools & Utilities*.
- **Admin command:** `/skylla tome give <rune> [count] [player]` (op level 2; splits into stacks of 16 and
  drops overflow at the player's feet instead of voiding items).
- **Datapack API:** `data/<namespace>/skylla/loot/<rule>.json` supports `enabled`, `loot_table`/`loot_tables`,
  `loot_table_prefix`, `chance_percent` (`0..100`), `count` or `min_count`/`max_count` (`1..16`), and weighted
  `runes`. New `[discovery.tomes]` server config: `worldLootEnabled`, `globalChanceMultiplier` (`0..5`),
  `allowDuplicateSalvage`, `salvagePercentOfStorePrice` (`0..100`), `minimumSalvageCoins`.

### 📊 Ability Status HUD (`skylla-client.toml`)
- Compact themed chips above the right end of the hotbar (hidden in menus, F1, and spectator mode):
  - **Aegis:** green **Ready** bar or live cooldown countdown (`20s` → `0.1s`) with depleting progress bar.
  - **Bloodrush:** live surge timer when its exact Speed/Strength surge effects are active; beacon/longer
    external potions and mismatched amplifiers are never misreported as Bloodrush.
- **Zero per-tick network traffic:** `S2CSyncRuneStatusPacket` is sent only on login, respawn, dimension
  change, Aegis proc, and config reload; clients count down locally with clock-regression clamping.
- Configurable in `config/skylla-client.toml` (`[hud]`: `enabled = true`, `offsetX = 0`, `offsetY = 0`).

### 🔍 Rune Menu Search, Sort & Layout Polish
- **Spoiler-safe search bar** in Collection & Store: matches visible name, ID, category, rarity (revealed
  only), and `???`/`undiscovered`. Locked runes never match hidden names, IDs, or rarities. Typing `L`
  (e.g. "lifesteal") no longer closes the menu while the search box is focused; `Esc`/`Enter` unfocuses.
- **5 sort modes:** Default · Status (Collection: active → owned → unowned; Store: unowned first) ·
  Rarity · Name · Price.
- **Scrollable chest odds table:** scissored, mouse-wheel-scrollable drop table with its own scrollbar so
  6 runes + 3 cashback bands + the duplicate rule are never silently clipped above the Open button.
- **Narrow-window Sell layout:** windows narrower than 292 GUI px automatically center the 9×4 grid above
  full-width Sell buttons and a compact quote/summary row instead of producing a negative-width panel.
- Sell view now explicitly notes that selling scans the 36 main-inventory slots (hotbar + storage rows).

## Audit Fixes & Multiplayer Hardening
- **Fixed Aegis stat-line argument swap:** displayed trigger % and absorb % in reversed order; now renders
  `(>=25.0% max HP, -50.0% dmg, 20.0s CD)` correctly and is covered by a direct string regression test.
- **Fixed dedicated-server config desync:** `RuneMenuScreen`, ability `statLines()` / `allowsProjectiles()`,
  HUD bars, and Sealed Rune tooltips previously read the client's local `SkyllaConfig`. Added
  `AbilityTuning` to `S2CSyncEconomyPacket`; client code (except the single audited pre-sync fallback in
  `ClientEconomySnapshot`) is statically forbidden from referencing `SkyllaConfig`.
- **Fixed profile `revision` loss:** `PlayerRuneProfile.revision` was not saved in NBT and was reset by
  `copyFrom`. Now persisted under `Revision` and copied monotonically (`max(this, other)`).
- **Anti-farming & anti-griefing guards:** offensive runes and kill discovery no longer trigger on
  **Armor Stands**, **FakePlayers**, **scoreboard teammates**, or **the attacker's own tamed/owned entities**.
  Defensive runes (Aegis/Stoneguard) ignore allied/owned/ArmorStand/FakePlayer attackers, so teammates and
  pets cannot burn Aegis cooldowns. Un-teamed PvP remains fully functional.
- **Deterministic, unbiased probability math:**
  - Replaced `Map.copyOf` iteration-order dependence in `ChestTier.runeWeights` and economy packet chest
    decoding with sorted/insertion-ordered `LinkedHashMap`s.
  - Replaced biased `nextLong() & Long.MAX_VALUE % bound` in `ChestService.nextLongBounded` (for totals
    above `Integer.MAX_VALUE`) with power-of-two masking + JDK-style overflow rejection sampling.
  - `ChestService.cashbackProbabilities` and client chest odds now exclude disabled/unknown runes from the
    denominator, matching server roll behavior exactly; overflow-safe `ChestService.percentOf` used for
    client coin previews.
  - Per-rune discovery fallback: a datapack kill rule for Aegis no longer suppresses Shura's boss fallback
    (and vice versa); at most one datapack roll per rune per kill, ordered by `(source, id)`. Added
    `discovery.advancementDiscoveryEnabled` (`true`).
- **Command & lifecycle fixes:**
  - `/skylla chest open` no longer double-posts chat unlock messages when `announceUnlocks` is enabled.
  - Unlock chat message no longer hardcodes `[L]` as if unchangeable (`default: L`).
  - Live `skylla-server.toml` edits handle both `Loading` and `Reloading`, re-syncing economy, ability status,
    and immediately re-normalizing active rune loadouts if `maxActiveRunes` is lowered.
  - `ChestTier.icon()` uses the tier's namespace rather than hardcoding `skylla`.
  - `S2CSyncEconomyPacket` order preserved; `tick()` rebuilds the Sell view on economy/datapack reloads.

## Verification
- Static checks (`tools/check_static.py`): **86 Java classes** + JSON syntax, PNG IHDR integrity across all
  textures, package/import resolution, client-only class leak checks, client `SkyllaConfig` desync guard,
  translatable keys & `%s`/`%d` argument counts, dynamic rune/category/chest lang keys & icons, registered
  item model/texture/lang/blacklist checks, GLM manifest resolution, and world-loot rule schema validation.
- Headless Forge dedicated server: **33/33 automated GameTests** (+11 new tests covering Sealed Rune NBT &
  sale protection, decipher/salvage atomicity & overflow, survival consumption rules, all 20 loot tables
  verified against the live server `LootDataManager` + seeded rolls, ArmorStand/pet/team anti-farming,
  per-rune discovery fallback & single-roll-per-kill, NBT/monotonic `revision`, `AbilityTuning` wire
  round-trip & stat-line order, `RuneListFilter` spoiler safety & all sort modes, HUD countdown/format/surge
  math, and `nextLongBounded` uniformity + effective cashback odds).
- Release workflow additionally verifies Sealed Rune classes/model/texture, GLM JSONs, and all 5 world-loot
  rules inside the reobfuscated jar before attaching the jar and SHA-256 checksum.
- Note: headless CI cannot render an OpenGL window; interactive in-client visual QA (HUD placement with
  other mods' hotbar overlays, search typing, narrow-window Sell) and a human 2-player playtest remain
  recommended before public modpack distribution.
