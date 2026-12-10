## [0.0.2] - 2026-12-06

![SKYLLA v0.0.2](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.2/skylla-v0.0.2-constellation.png)

The Runic Coin loop closes: sell spare loot for coins, then spend them in the Rune Store.

### Rune Store

- Add the **Rune Store** view (`L` → Rune Store) selling Lifesteal for **500** and Shura for **1,500** coins, with exact server-synced prices, live affordability and projected balances.
- Add atomic purchases: coins are deducted and discovery plus ownership granted in one server transaction, followed by a single sync.
- Add `/skylla rune buy <rune>`.

### Item selling

- Add the **Sell** view (`L` → Sell): a 9×4 inventory grid where **left-click** inspects, **right-click** sells one, **Shift+Left-click** sells a stack, and **Sell All Valuables** handles bulk sales.
- Add durability-scaled payouts — damaged tools and weapons pay out proportionally, with a minimum of 1 coin per valued item — over curated vanilla+ prices for ores, gems, mob drops, crops and food.
- Protect enchanted gear, high-value blacklist items and containers with contents by default; block Creative and Spectator selling so infinite items cannot mint coins.
- Add `economy.storeEnabled` and the `economy.selling.*` keys: `enabled`, `payoutMultiplier`, `allowEnchantedItems`, `allowDamagedItems`, `scaleByDurability`, `allowCreativeSelling`, `blacklist`, and `itemValueOverrides` entries such as `"minecraft:diamond=30"` or `"#minecraft:logs=2"`.
- Add datapack sale tables at `data/<namespace>/skylla/sell_values/*.json` with `values` and `blacklist` maps.
- Add `/skylla sell hand`, `/skylla sell all` and `/skylla value` for the held item's quote.

### Fixed

- Honor `runes.lifesteal.enabled` and `runes.shura.enabled` in unlock, activation and store checks — previously only the combat triggers respected them.
- Sync store prices, discovery hints, enabled flags and item values to clients on login, `/reload` and config reload, so remote clients always show the server's real numbers.

### Compatibility

- Change the network protocol to `2`; v0.0.1 and v0.0.2 clients and servers cannot cross-connect.

### Downloads

- **Forge:** `skylla-0.0.2-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
