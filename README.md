# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold collectible runes that grant passive and active powers. Discover them through
combat, advancements, exploration, and quests — or earn **Runic Coins** by selling spare loot and spend
them in the Rune Store or on five tiers of **Rune Chests**. All progression is per-player, persistent, and
server-authoritative for multiplayer and dedicated servers.

## Current Release — v0.0.3

Artifact: **`skylla-0.0.3-forge-1.20.1.jar`** (install on both client and server for multiplayer).

SKYLLA currently ships **two Mythical runes**, the **`L` Rune Menu** (Collection, Rune Store, Rune
Chests, and Item Selling), and an architecture designed to scale to 10 categories and 100+ runes.

| Rune | Category | Rarity | Effect (defaults) | Store Price |
|------|----------|--------|-------------------|-------------|
| **Lifesteal** | Vitality | **Mythical** | Restores **0.5 HP** (¼ heart) per successful hit on another living entity | 500 Runic Coins |
| **Shura** | Soul | **Mythical** | **2%** chance on a valid player kill to instantly restore health to full | 1,500 Runic Coins |

### Rune Menu (`L`) — Milestones 3, 4 & 5
Press **L** in-game (rebindable under *Options → Controls → Key Binds → SKYLLA*) to open the Rune Menu:
- **Collection:**
  - View Runic Coin balance (hover for lifetime earned/spent), collection progress, and active rune count.
  - Filter by implemented categories (**Vitality**, **Soul**), scroll/arrow-key through runes, and hover
    for rarity, lore, and status tooltips.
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
  - **Duplicate protection:** rolling an already-owned rune refunds **50%** of the chest price. The
    **Mythical Chest** has 100% rune weight (40% Lifesteal / 60% Shura), so it always grants a new rune
    until both are owned, then always refunds 900 coins.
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
- **Combat discovery:** killing undead monsters tracks progress and can drop Lifesteal (0.5%); killing
  bosses (Ender Dragon, Wither, Warden, Elder Guardian) can drop Shura (2%).
- **Advancements:** *Monsters Hunted* (`adventure/kill_all_mobs`) unlocks Lifesteal; *Free the End*
  (`end/kill_dragon`) unlocks Shura.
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
- `economy`: `startingRunicCoins` (`100`), `storeEnabled` (`true`), `chestsEnabled` (`true`),
  `lifestealStorePrice` (`500`), `shuraStorePrice` (`1500`)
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
    "skylla:lifesteal": 36,
    "skylla:shura": 14
  },
  "cashback_weights": {
    "0": 15,
    "20": 20,
    "50": 15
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
python3 tools/check_static.py  # JSON syntax, package/import integrity, client-class leaks, lang keys + arg counts
./gradlew build                # compiles & reobfuscates build/libs/skylla-0.0.3-forge-1.20.1.jar
./gradlew runGameTestServer    # boots a headless Forge dedicated server and runs 18 SkyllaGameTests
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
