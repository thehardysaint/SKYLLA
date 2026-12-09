## [0.0.2 · Rune Store & Item Selling](https://github.com/thehardysaint/SKYLLA/compare/v0.0.1...v0.0.2) (2026-12-06)

![SKYLLA v0.0.2 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.2/skylla-v0.0.2-constellation.png)

*Discover. Collect. Empower. Transcend.*

The Runic Coin loop closes: sell spare loot for coins, then spend them in the Rune Store. Every price, payout, and purchase stays server-authoritative, so singleplayer, SMP, and modpacks all see the same economy.

### Highlights

- **Rune Store view (`L` → Rune Store)** sells Lifesteal for **500** and Shura for **1,500** coins with exact server-synced prices, live affordability, and projected balances.
- **Item Selling view (`L` → Sell)** turns a 9×4 inventory grid into a one-click economy with unit, stack, and durability quotes.
- **Protections are on by default:** enchanted gear, high-value blacklist items, and containers with contents are never sold, and Creative or Spectator selling is blocked so infinite items cannot mint coins.
- **Every number is configurable** through `skylla-server.toml` and `data/<namespace>/skylla/sell_values/*.json`, and remote clients always display the server's real prices.

### Changes

- **Atomic purchases:** buying a rune deducts coins and grants discovery + ownership in one server transaction, then syncs once. The Store shows owned and disabled states alongside missing-coin amounts.
- **Selling controls:** **left-click** inspects, **right-click** sells one, **Shift+Left-click** sells a stack, and **Sell All Valuables** handles bulk sales.
- **Curated vanilla+ prices** for ores, gems, mob drops, crops, and food; junk blocks such as cobblestone carry no value.
- **Durability-aware payouts** scale damaged tools and weapons proportionally by remaining durability, with a minimum of 1 coin per valued item.
- **Config surface:** new `economy.storeEnabled` and `economy.selling.*` keys — `enabled`, `payoutMultiplier`, `allowEnchantedItems`, `allowDamagedItems`, `scaleByDurability`, `allowCreativeSelling`, `blacklist`, and `itemValueOverrides` entries such as `"minecraft:diamond=30"` or `"#minecraft:logs=2"`.
- **Datapack sale tables** at `data/<namespace>/skylla/sell_values/*.json` with `values` and `blacklist` maps.
- **Live sync:** store prices, discovery hints, enabled flags, and item values push to clients on login, `/reload`, and config reload.
- **New commands:** `/skylla rune buy <rune>`, `/skylla sell hand`, `/skylla sell all`, and `/skylla value` for the held item's quote.
- **Fixed:** `runes.lifesteal.enabled` and `runes.shura.enabled` are now honored by unlock, activation, and store checks — previously only combat triggers respected them.

### Verification

- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17) with zero compiler annotations.
- Static checks: **57 Java classes** verified for package/import integrity, client/LWJGL class leaks, translation-key presence, and translation placeholder argument counts.
- Headless Forge dedicated server: **15/15 automated GameTests passed**, including atomic store purchases, enchanted/container/blacklist protections, durability and saturation math, real-inventory sell transactions, rate limiting, the Creative-mode guard, and packet wire round-trips.
- The release pipeline verifies the jar manifest, `mods.toml`, lang JSON, icons, and core classes before publishing.
- Headless CI cannot render an OpenGL window, so interactive GUI visuals and multiplayer playtesting remained scheduled for M6.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.0.2-forge-1.20.1.jar`** below.
3. Place it in `mods/` on **both client and server**.

> **⚠ Breaking:** network protocol is now `2`, so v0.0.1 clients and servers cannot cross-connect with v0.0.2.

### Not Yet Included

- **Milestone 5:** five-tier Rune Chests with server-resolved rune or 0% / 20% / 50% cashback rolls.

**Full changelog:** [`v0.0.1...v0.0.2`](https://github.com/thehardysaint/SKYLLA/compare/v0.0.1...v0.0.2)
