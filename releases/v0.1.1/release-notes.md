## [0.1.1] - 2026-12-06

![SKYLLA v0.1.1](https://github.com/thehardysaint/SKYLLA/releases/download/v0.1.1/skylla-v0.1.1-constellation.png)

Sealed Rune Tomes start dropping in vanilla structure loot, an optional status HUD keeps cooldowns readable in combat, the Rune Menu gains spoiler-safe search and sort, and a code and probability audit closes several multiplayer exploits.

### Sealed Rune Tomes

- Add **`skylla:sealed_rune`**: a glowing 16×16 inscribed tablet (max stack 16) that hides a bound rune in NBT and is injected at most once per generated chest through Forge's `SealedRuneLootModifier`.
- Cover **20 vanilla chest tables across 5 datapack rules**: Dungeons & Temples (8%), Overworld Treasure (12%), Nether & Ruined Portals (10%), Strongholds (10%), and End & Deep Dark (14%).
- Right-click or use `/skylla tome decipher` to unlock an unowned rune, or receive **max(25, 35% of store price)** in Runic Coins when you already own it. A blank or corrupted seal, a disabled rune, muted salvage or a `Long.MAX_VALUE` balance never consumes the tome.
- Keep tooltips spoiler-safe (`Sealed: ???` until discovered or `F3+H`), blacklist tomes from selling by default, and list all bound variants in Creative *Tools & Utilities*.
- Add the datapack schema `data/<namespace>/skylla/loot/<rule>.json` with `enabled`, `loot_table`/`loot_tables`, `loot_table_prefix`, `chance_percent`, `count` or `min_count`/`max_count`, and weighted `runes`.
- Add the `[discovery.tomes]` config section: `worldLootEnabled`, `globalChanceMultiplier`, `allowDuplicateSalvage`, `salvagePercentOfStorePrice` and `minimumSalvageCoins`.
- Add `/skylla tome give <rune> [count] [player]` (permission level 2), splitting into stacks of 16 and dropping overflow at the player's feet.

### Ability status HUD

- Add compact themed chips above the right end of the hotbar, hidden in menus, F1 and spectator mode, configured under `[hud]` in `skylla-client.toml` (`enabled`, `offsetX`, `offsetY`).
- Show **Aegis** as a green Ready bar or a live cooldown countdown with a depleting progress bar, and **Bloodrush** as a surge timer that appears only while its exact Speed and Strength effects are active — beacon effects, longer external potions and mismatched amplifiers are never misreported.
- Send `S2CSyncRuneStatusPacket` only on login, respawn, dimension change, Aegis proc and config reload; clients count down locally with clock-regression clamping, so there is no per-tick traffic.

### Rune Menu search & sort

- Add spoiler-safe search to Collection and Store: locked runes never match hidden names, IDs or rarities, and `L` no longer closes the menu while the box is focused.
- Add **5 sort modes** — Default, Status, Rarity, Name and Price.
- Give the chest odds table its own scissor and scrollbar so rune odds, cashback bands and the duplicate rule are never clipped.
- Center the narrow-window Sell layout instead of producing a negative-width panel, and state that selling scans all 36 main-inventory slots.

### Fixed

- Fix the swapped Aegis stat-line arguments, which rendered trigger % and absorb % in reversed order.
- Fix a dedicated-server config desync: the menu, stat lines, projectile rules, HUD bars and tome tooltips read the client's local `SkyllaConfig` instead of the server's tuning. `AbilityTuning` now travels in `S2CSyncEconomyPacket`, and `check_static.py` forbids client code from referencing `SkyllaConfig`.
- Fix profile `revision` loss — it was neither saved in NBT nor monotonic across `copyFrom`, and now persists under `Revision` as `max(this, other)`.
- Stop Armor Stands, FakePlayers, scoreboard teammates and your own tamed entities from triggering offensive runes, kill discovery or defensive cooldowns; un-teamed PvP remains fully functional.
- Replace biased chest rolls with `ChestService.nextLongBounded` (power-of-two masking plus overflow rejection sampling) and make chest weights and cashback odds iterate in a stable order.
- Exclude disabled and unknown runes from displayed cashback odds so the client matches server rolls exactly.
- Stop one per-rune discovery fallback from suppressing another (an Aegis kill rule previously hid Shura's boss fallback), with at most one datapack roll per rune per kill.
- Stop `/skylla chest open` from double-posting unlock messages, stop the unlock message from hardcoding `[L]`, and honour live `skylla-server.toml` edits on both `Loading` and `Reloading` — re-syncing economy and ability status and re-normalizing loadouts when `maxActiveRunes` drops.

### Compatibility

- Change the network protocol to `5` (v0.1.0 and v0.1.1 cannot cross-connect) for the new item, the `AbilityTuning` sync fields and `S2CSyncRuneStatusPacket`.
- Existing profiles upgrade automatically; new `[discovery]` and `[discovery.tomes]` keys plus `config/skylla-client.toml` are written with defaults.

### Downloads

- **Forge:** `skylla-0.1.1-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
