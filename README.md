# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold collectible runes that grant passive and active powers. Discover them through
combat, advancements, exploration, and quests — or earn **Runic Coins** by selling spare loot and spend
them in the Rune Store or on five tiers of **Rune Chests**. All progression is per-player, persistent, and
server-authoritative for multiplayer and dedicated servers.

## Current Release — v0.1.0

Artifact: **`skylla-0.1.0-forge-1.20.1.jar`** (install on both client and server for multiplayer).

SKYLLA currently ships **six collectible runes across four categories** (Vitality, Soul, Fury, Bulwark),
the **`L` Rune Menu** (Collection, Rune Store, Rune Chests, and Item Selling), and an open/closed
architecture designed to scale to 10 categories and 100+ runes.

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
- **Collection:**
  - View Runic Coin balance (hover for lifetime earned/spent), collection progress, and active rune count.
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
  - Authoritative reveal banner shows the unlocked rune, cashback amount, duplicate refund, or empty result.
- **Sell:**
  - 9×4 main-inventory + hotbar grid with full vanilla tooltips plus SKYLLA unit/stack valuations.
  - **Left-click** selects · **Right-click** sells 1 · **Shift+Left-click** sells a stack ·
    **Sell All Valuables** sells every eligible stack in one server-validated transaction.
  - **Safe by default:** enchanted gear, blacklisted items (nether stars, dragon eggs, elytras, shulker
    boxes, etc.), and containers with contents (bundles, chests, backpacks) are protected from sale.
    Creative/spectator selling is blocked so infinite items cannot mint coins. Damaged gear scales by
    remaining durability (minimum 1 coin per valued item).

### Other ways to obtain runes
- **Combat discovery:**
  - Undead monsters → Lifesteal (0.5% fallback); Ender Dragon / Wither / Warden / Elder Guardian → Shura (2% fallback)
  - Iron Golem → Stoneguard (5%) · `#minecraft:raiders` → Execution (1.5%)
  - Blaze → Bloodrush (2.5%) · Elder Guardian → Aegis (12%)
- **Advancements:** *Monsters Hunted* → Lifesteal · *Free the End* → Shura ·
  *Hidden in the Depths* → Stoneguard · *Hero of the Village* → Execution ·
  *How Did We Get Here?* → Bloodrush · *Beaconator* → Aegis.
- **Testing / admin:** `/skylla rune unlock skylla:lifesteal [player]` (permission level 2).

### Commands
- `/skylla profile` — Runic Coin balance and collection summary
- `/skylla rune list` · `/skylla rune info <rune>` · `/skylla rune activate|deactivate|toggle <rune>`
- `/skylla rune buy <rune>` — purchase a rune from the Rune Store
- `/skylla chest list` · `/skylla chest open <tier>` — inspect tiers or open a Rune Chest
- `/skylla sell hand` · `/skylla sell all` — sell held stack or all sellable items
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
- `discovery`: `entityKillDiscoveryEnabled`, fallback drop chances

All numeric values are range-validated by Forge and defensively clamped at read time (including NaN
protection) so invalid edits cannot corrupt balances or crash gameplay.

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

## Building, Testing & Releasing

Requires JDK 17 and internet access to Gradle, Forge Maven, and Mojang servers:

```bash
python3 tools/check_static.py  # JSON/package/import/client-leak checks, lang literals + arg counts, dynamic rune/category/chest keys & icons
./gradlew build                # compiles & reobfuscates build/libs/skylla-0.1.0-forge-1.20.1.jar
./gradlew runGameTestServer    # boots a headless Forge dedicated server and runs 22 SkyllaGameTests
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
