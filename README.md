# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold collectible runes that grant passive and active powers. Discover them through
combat, advancements, **Sealed Rune Tomes** hidden in structure chests, and quests — or earn
**Runic Coins** by selling spare loot and spend them in the Rune Store or on five tiers of
**Rune Chests**. All progression is per-player, persistent, and server-authoritative for multiplayer and
dedicated servers.

## Current Release — v0.1.1

Artifact: **`skylla-0.1.1-forge-1.20.1.jar`** (install on both client and server for multiplayer;
network protocol `5`, so v0.1.0 and v0.1.1 cannot cross-connect).

SKYLLA currently ships **six collectible runes across four categories** (Vitality, Soul, Fury, Bulwark),
**Sealed Rune Tomes** in 20 vanilla structure loot tables, an optional **Aegis / Bloodrush status HUD**,
spoiler-safe **search & sorting** in the **`L` Rune Menu** (Collection, Rune Store, Rune Chests, and Item
Selling), and an open/closed architecture designed to scale to 10 categories and 100+ runes.

| Rune | Category | Rarity | Effect (defaults) | Store Price |
|------|----------|--------|-------------------|-------------|
| **Lifesteal** | Vitality | **Mythical** | Restores **0.5 HP** (¼ heart) per successful hit on another living entity | 500 Runic Coins |
| **Shura** | Soul | **Mythical** | **2%** chance on a valid player kill to instantly restore health to full | 1,500 Runic Coins |
| **Execution** | Fury | **Rare** | **+25% damage** to living targets at or below **30% HP** (melee by default) | 800 Runic Coins |
| **Bloodrush** | Fury | **Epic** | Valid kills grant **Speed II + Strength I** for **5s** (refreshable, never downgrades stronger buffs) | 1,200 Runic Coins |
| **Stoneguard** | Bulwark | **Uncommon** | Passive **-10% damage** taken from living attackers (hard cap 80%) | 600 Runic Coins |
| **Aegis** | Bulwark | **Legendary** | Absorbs **50%** of a single hit **≥25% of max HP**, then **20s cooldown** (resets on death) | 2,200 Runic Coins |

### Rune Menu (`L`) — Milestones 3, 4 & 5
Press **L** in-game (rebindable under *Options → Controls → Key Binds → SKYLLA*) to open the Rune Menu:
- **Search & Sort (Collection & Store):**
  - Type in the **Search runes…** bar to filter by visible name, ID, category, rarity, or `???`/`undiscovered`.
    Undiscovered runes never match their hidden name, ID, or rarity, so searching cannot spoil unlocks.
    While typing, keys (including `L` and `E`) go to the search box; `Esc`/`Enter` releases focus.
  - Click **Sort** to cycle **Default → Status → Rarity → Name → Price**. Collection *Status* puts
    active/owned runes first; Store *Status* puts unowned purchases first.
- **Collection:**
  - View Runic Coin balance (hover for lifetime earned/spent), collection progress, and active rune count.
  - Every stat line, projectile note, and activation button reads **server-synced ability tuning**
    (`AbilityTuning`), never the client's local config file.
  - Filter by implemented categories (**Vitality**, **Soul**, **Fury**, **Bulwark**) — tabs wrap across
    rows automatically and show category descriptions on hover. Scroll/arrow-key through runes and hover
    for rarity, lore, and status tooltips; every rune displays live config-reflecting stat lines.
  - Undiscovered runes appear as `???` silhouettes with discovery hints until deciphered.
  - **Activate / Deactivate Rune** sends an intent packet to the server for validation.
- **Rune Store:**
  - Browse store-purchasable runes at **exact server-synced prices** (including config & datapack overrides).
  - See missing coins or projected post-purchase balance; **Buy** validates affordability, enabled state,
    and ownership atomically on the server and syncs once.
- **Chests:**
  - Five tiers — **Worn** (100), **Runic** (250), **Arcane** (550), **Exalted** (1,000), and **Mythical**
    (1,800 Runic Coins) — with tier-colored crowned chest medallions.
  - One server-side roll grants a **rune** OR a **0% / 20% / 50% cashback** band. Exact odds per rune,
    cashback band, price, and projected balance are shown directly from the synced server table.
  - **Rune chance by tier:** Worn **28%** · Runic **45%** · Arcane **60%** · Exalted **80%** ·
    Mythical **100%** (every tier's weights sum to exactly 100, weighted by rarity).
  - **Duplicate protection:** rolling an already-owned rune refunds **50%** of the chest price. The
    **Mythical Chest** always grants a rune from its pool (Execution 15%, Bloodrush 20%, Lifesteal 20%,
    Aegis 15%, Shura 30%), or always refunds 900 coins once you own all five.
  - Authoritative reveal banner shows the unlocked rune, cashback amount, duplicate refund, or empty result
    for the **currently selected chest tier**. The drop table scrolls independently with the mouse wheel
    when all rune/cashback rows do not fit vertically, and disabled/unknown runes are excluded from odds.
- **Sell:**
  - 9×4 main-inventory + hotbar grid with full vanilla tooltips plus SKYLLA unit/stack valuations.
  - **Left-click** selects · **Right-click** sells 1 · **Shift+Left-click** sells a stack ·
    **Sell All Valuables** sells every eligible stack in one server-validated transaction.
  - **Safe by default:** enchanted gear, blacklisted items (nether stars, dragon eggs, elytras, shulker
    boxes, etc.), and containers with contents (bundles, chests, backpacks) are protected from sale.
    Creative/spectator selling is blocked so infinite items cannot mint coins. Damaged gear scales by
    remaining durability (minimum 1 coin per valued item). Sealed Rune Tomes are blacklisted from sale.
  - Narrow game windows automatically switch Sell to a stacked layout (grid centered above full-width
    action buttons) so panel widths never collapse.

### In-game Status HUD
When **Aegis** or **Bloodrush** is active, compact status chips render above the right end of the hotbar:
- **Aegis:** shows **Ready** (green full bar) or remaining cooldown seconds with a depleting progress bar.
  Synced event-driven on login, respawn, dimension change, proc, and config reload — **zero per-tick packets**.
- **Bloodrush:** shows remaining surge time while its Speed/Strength burst is running (external beacon or
  higher-amplifier/longer potion effects are ignored).

Configure locally in `config/skylla-client.toml` (`[hud]` → `enabled = true`, `offsetX = 0`, `offsetY = 0`).

### Sealed Rune Tomes (world loot)
**Sealed Rune** tablets (`skylla:sealed_rune`, max stack 16, enchant glint when bound) can appear as bonus
loot in **20 vanilla structure chest tables** via Forge's `SealedRuneLootModifier` global loot modifier:
- **Overworld dungeons (8%):** Simple Dungeon, Desert Pyramid, Jungle Temple, Abandoned Mineshaft,
  Shipwreck Treasure → Stoneguard 40% / Execution 35% / Lifesteal 25%
- **Overworld treasure (12%):** Buried Treasure, Woodland Mansion, Pillager Outpost →
  Execution 40% / Stoneguard 30% / Lifesteal 30%
- **Nether & Ruined Portals (10%):** Nether Fortress, all 4 Bastion chest tables, Ruined Portal →
  Bloodrush 45% / Execution 30% / Shura 25%
- **Strongholds (10%):** Library, Crossing, Corridor → Lifesteal 35% / Bloodrush 35% / Aegis 30%
- **End Cities & Ancient Cities (14%):** End City Treasure, Ancient City, Ancient City Ice Box →
  Aegis 40% / Shura 35% / Lifesteal 25%

- **Right-click** (or `/skylla tome decipher`) deciphers an unowned rune into permanent discovery + ownership
  (`DiscoverySource.EXPLORATION`) with enchant/end-rod particles.
- **Already own the rune?** Deciphering salvages it for **max(25, 35% of effective store price)** Runic
  Coins by default (Stoneguard 210 · Lifesteal 175 · Execution 280 · Bloodrush 420 · Shura 525 · Aegis 770).
- **Safe by design:** disabled runes, unknown/corrupted seals, disabled salvage, or a full (`Long.MAX_VALUE`)
  coin balance **never consume** the tome. Undiscovered tomes show `Sealed: ???` until deciphered/discovered
  (or `F3+H` advanced tooltips). All 6 bound variants appear in Creative *Tools & Utilities* / Search.

### Other ways to obtain runes
- **Combat discovery:**
  - Undead monsters → Lifesteal (0.5% fallback); Ender Dragon / Wither / Warden / Elder Guardian → Shura (2% fallback)
  - Iron Golem → Stoneguard (5%) · `#minecraft:raiders` → Execution (1.5%)
  - Blaze → Bloodrush (2.5%) · Elder Guardian → Aegis (12%)
- **Advancements:** *Monsters Hunted* → Lifesteal · *Free the End* → Shura ·
  *Hidden in the Depths* → Stoneguard · *Hero of the Village* → Execution ·
  *How Did We Get Here?* → Bloodrush · *Beaconator* → Aegis.
- **Testing / admin:** `/skylla rune unlock skylla:lifesteal [player]` or
  `/skylla tome give <rune> [count] [player]` (permission level 2).

Offensive runes and kill discovery **never** trigger on Armor Stands, FakePlayers, scoreboard teammates,
or your own tamed/owned pets; allied/pet hits never burn Aegis cooldown or get reduced by Stoneguard.

### Commands
- `/skylla profile` — Runic Coin balance and collection summary
- `/skylla rune list` · `/skylla rune info <rune>` · `/skylla rune activate|deactivate|toggle <rune>`
- `/skylla rune buy <rune>` — purchase a rune from the Rune Store
- `/skylla chest list` · `/skylla chest open <tier>` — inspect tiers or open a Rune Chest
- `/skylla tome decipher` — decipher/salvage the Sealed Rune held in your main hand
- `/skylla tome give <rune> [count] [player]` — give bound Sealed Runes (op level 2; drops overflow safely)
- `/skylla sell hand` · `/skylla sell all` — sell held stack or all sellable items (main 36 inventory slots)
- `/skylla value` — inspect held item's base value, per-item payout, stack payout, or rejection reason
- `/skylla coins get` — check balance (`give|take|set` require permission level 2)

## Configuration

Gameplay values live in `skylla-server.toml` (under `config/` for defaults and
`world/serverconfig/skylla-server.toml` per world). As a Forge `SERVER` config, values are owned by the
server and synced to clients automatically.

- `runes`: `requireActivation`, `autoActivateOnUnlock`, `maxActiveRunes` (`-1` = unlimited),
  `showAbilityEffects`, `announceUnlocks`
- `runes.lifesteal`: `enabled`, `healingPerHit` (`0.5`), `allowProjectiles`
- `runes.shura`: `enabled`, `activationChancePercent` (`2.0`), `healMode`
  (`FULL` | `PERCENT_OF_MAX` | `FLAT`), `healPercentOfMax`, `flatHealAmount`, `allowProjectiles`
- `runes.execution`: `enabled`, `healthThresholdPercent` (`30.0`), `bonusDamagePercent` (`25.0`),
  `allowProjectiles` (`false`)
- `runes.bloodrush`: `enabled`, `durationSeconds` (`5.0`), `speedAmplifier` (`1`),
  `strengthAmplifier` (`0`), `allowProjectiles` (`true`)
- `runes.aegis`: `enabled`, `triggerMaxHealthPercent` (`25.0`), `absorbPercent` (`50.0`, cap 90),
  `cooldownSeconds` (`20.0`)
- `runes.stoneguard`: `enabled`, `damageReductionPercent` (`10.0`, cap 80)
- `economy`: `startingRunicCoins` (`100`), `storeEnabled` (`true`), `chestsEnabled` (`true`),
  `lifestealStorePrice` (`500`), `shuraStorePrice` (`1500`), `executionStorePrice` (`800`),
  `bloodrushStorePrice` (`1200`), `stoneguardStorePrice` (`600`), `aegisStorePrice` (`2200`)
- `economy.selling`:
  - `enabled` (`true`), `payoutMultiplier` (`1.0`, `0.0`–`100.0`)
  - `allowEnchantedItems` (`false`), `allowDamagedItems` (`true`), `scaleByDurability` (`true`)
  - `allowCreativeSelling` (`false`)
  - `blacklist`: item IDs or `#namespace:tag` entries that can never be sold
  - `itemValueOverrides`: `"namespace:item=coins"` or `"#namespace:tag=coins"` entries
    (exact item > tag > datapack > built-in defaults; `=0` makes an item unsellable without blacklisting)
- `discovery`: `entityKillDiscoveryEnabled` (`true`), `advancementDiscoveryEnabled` (`true`),
  fallback drop chances (`lifestealKillChancePercent` / `shuraKillChancePercent`)
- `discovery.tomes`:
  - `worldLootEnabled` (`true`)
  - `globalChanceMultiplier` (`1.0`, range `0.0`–`5.0`; `0.0` disables world tome drops)
  - `allowDuplicateSalvage` (`true`)
  - `salvagePercentOfStorePrice` (`35`, range `0`–`100`)
  - `minimumSalvageCoins` (`25`, range `0`–`1,000,000,000`)

All numeric values are range-validated by Forge and defensively clamped at read time (including NaN
protection) so invalid edits cannot corrupt balances or crash gameplay. Live edits to
`world/serverconfig/skylla-server.toml` (both `Loading` and `Reloading`) re-sync economy/tuning and ability
status to all online players and immediately re-normalize active rune loadouts if `maxActiveRunes` shrinks.

Client-only HUD preferences live in `config/skylla-client.toml` (`[hud]`: `enabled`, `offsetX`, `offsetY`).

## Datapack Extensibility

### Rune metadata overrides — `data/<namespace>/skylla/runes/<rune>.json`
```json
{
  "enabled": true,
  "store_purchasable": true,
  "store_price": 750,
  "discovery_hint": "rune.skylla.lifesteal.hint"
}
```

### Item sale values — `data/<namespace>/skylla/sell_values/<file>.json`
```json
{
  "values": {
    "minecraft:diamond": 40,
    "#minecraft:logs": 2,
    "minecraft:cobblestone": 0
  },
  "blacklist": ["minecraft:spawner", "#minecraft:beds"]
}
```

### Rune Chest tiers — `data/<namespace>/skylla/chests/<tier>.json`
```json
{
  "enabled": true,
  "price": 550,
  "color": "#A97BFF",
  "runes": {
    "skylla:stoneguard": 12,
    "skylla:execution": 15,
    "skylla:lifesteal": 10,
    "skylla:bloodrush": 12,
    "skylla:shura": 8,
    "skylla:aegis": 3
  },
  "cashback_weights": {
    "0": 12,
    "20": 16,
    "50": 12
  },
  "duplicate_cashback_percent": 50
}
```
Weights are relative (percentages = weight / total). Built-in tiers live at `skylla:worn` (100),
`skylla:runic` (250), `skylla:arcane` (550), `skylla:exalted` (1000), and `skylla:mythical` (1800).
Chest icons resolve to `assets/<namespace>/textures/gui/chests/<tier>.png` (falls back to the unknown
medallion if a custom tier has no texture). Name/description keys are `chest.<namespace>.<tier>` and
`chest.<namespace>.<tier>.desc`.

### Discovery rules — `data/<namespace>/skylla/discovery/<rule>.json`
```json
{
  "source": "entity_kill",
  "rune": "skylla:lifesteal",
  "entities": ["minecraft:drowned", "minecraft:husk"],
  "entity_tag": "minecraft:raiders",
  "chance_percent": 5.0
}
```
```json
{
  "source": "advancement",
  "rune": "skylla:shura",
  "advancement": "minecraft:nether/kill_wither"
}
```
Rules are evaluated deterministically in `(source, id)` order: at most one datapack roll per rune per
kill, and fallback undead/boss kill rolls are suppressed **per rune** only when a datapack kill rule
matches that same rune and entity.

### Sealed Rune world-loot rules — `data/<namespace>/skylla/loot/<rule>.json`
```json
{
  "enabled": true,
  "loot_tables": ["minecraft:chests/simple_dungeon"],
  "loot_table_prefix": "minecraft:chests/village/",
  "chance_percent": 8.0,
  "min_count": 1,
  "max_count": 1,
  "runes": {
    "skylla:stoneguard": 40,
    "skylla:execution": 35,
    "skylla:lifesteal": 25
  }
}
```
- `count: N` is shorthand for `min_count = max_count = N` (`1..16`).
- `loot_table` (single string) or `loot_tables` (array) and/or `loot_table_prefix` select tables.
- Matching rules are checked in sorted rule-ID order and roll at most one tome stack per generated chest,
  using the `LootContext` `RandomSource` (world-seed deterministic) and skipping disabled/unknown runes.
- Further conditions (e.g. `LootTableIdCondition`) can be added in
  `data/skylla/loot_modifiers/sealed_rune.json`.

## Building, Testing & Releasing

Requires JDK 17 and internet access to Gradle, Forge Maven, and Mojang servers:

```bash
python3 tools/check_static.py  # JSON/PNG/package/import/client-leak/client-config-desync checks, lang args, item/chest/loot/GLM assets
./gradlew build                # compiles & reobfuscates build/libs/skylla-0.1.1-forge-1.20.1.jar
./gradlew runGameTestServer    # boots a headless Forge dedicated server and runs 33 SkyllaGameTests
./gradlew runClient            # launches a dev client
./gradlew runServer            # launches a dev dedicated server (accept EULA in run/server)
```

- **CI** (`.github/workflows/build.yml`) runs static checks, `build`, and `runGameTestServer` on every push
  and pull request, uploading the built jar as an artifact.
- **Releases** (`.github/workflows/release.yml`) trigger on `v*` tags (or manual dispatch), re-run static
  checks + build + GameTests, verify `mod_version`, release notes, and internal jar contents (manifest,
  `mods.toml`, lang JSON, icons, core classes), and attach `skylla-<version>-forge-1.20.1.jar` plus its
  SHA-256 checksum to the GitHub Release.

See [`docs/DEVLOG.md`](docs/DEVLOG.md) for the development log and architectural decisions.

## License

Apache License 2.0 — see [`LICENSE`](LICENSE).
