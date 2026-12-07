# SKYLLA v0.0.2 — Rune Store & Item Selling (Milestone 4)

![SKYLLA v0.0.2 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.2/skylla-v0.0.2-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA is a vanilla+ Rune Collection & Ability System for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
Version **0.0.2** completes the Runic Coin gameplay loop: earn coins by selling spare loot, then spend them in the Rune Store — all server-authoritative and multiplayer-safe.

## Installation
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.0.2-forge-1.20.1.jar`** below.
3. Place it in `mods/` on **both client and server** (network protocol bumped to `2`; v0.0.1 clients/servers are not cross-compatible with v0.0.2).

## What's New in v0.0.2
- **Rune Store view (`L` → Rune Store):**
  - Buy **Lifesteal** (500 Runic Coins) and **Shura** (1,500 Runic Coins) with exact server-synced prices.
  - Shows live affordability, missing coins, projected balance after purchase, and owned/disabled states.
  - Purchases deduct coins and grant discovery + ownership **atomically** on the server in a single sync.
- **Item Selling view (`L` → Sell):**
  - 9×4 main-inventory + hotbar grid with full vanilla item tooltips plus SKYLLA unit/stack values.
  - **Left-click** to inspect · **Right-click** to sell 1 · **Shift+Left-click** to sell a stack · **Sell All Valuables** for bulk selling.
  - Curated vanilla+ baseline prices (ores, gems, mob drops, crops, food) — junk blocks like cobblestone have no value.
  - **Protections enabled by default:** enchanted gear, blacklisted items (nether stars, dragon eggs, elytras, shulker boxes, etc.), and containers holding contents (bundles, chests, modded backpacks) are never sold. Creative/spectator selling is blocked by default so infinite items cannot mint coins.
  - Damaged tools/weapons scale proportionally by remaining durability (minimum 1 coin per item when valued).
- **Full server configurability & datapack support:**
  - New `economy.storeEnabled` and `economy.selling.*` settings in `skylla-server.toml` (`enabled`, `payoutMultiplier`, `allowEnchantedItems`, `allowDamagedItems`, `scaleByDurability`, `allowCreativeSelling`, `blacklist`, `itemValueOverrides` such as `"minecraft:diamond=30"` or `"#minecraft:logs=2"`).
  - Datapack sale tables at `data/<namespace>/skylla/sell_values/*.json` (`"values"` + `"blacklist"`).
  - Store prices, discovery hints, enabled flags, and item values sync to clients on login, `/reload`, and config reload — remote clients always display exact server prices.
- **New commands:**
  - `/skylla rune buy <rune>` · `/skylla sell hand` · `/skylla sell all` · `/skylla value` (inspect held item's sale quote).
- **Bug fix:** `runes.lifesteal.enabled` / `runes.shura.enabled` in server config are now respected by unlock, activation, and store checks (previously only combat triggers checked them).

## Verification
- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17) with 0 compiler annotations.
- Static checks: 57 Java classes verified (package/import integrity, client/LWJGL class-leak checks, translation-key presence, and translation placeholder argument counts).
- Headless Forge dedicated server: **15/15 automated GameTests passed**, including atomic store purchases, enchanted/container/blacklist protections, durability & saturation math, real-inventory sell transactions, rate limiting, creative-mode guard, and packet wire round-trips.
- Release pipeline verifies jar manifest, `mods.toml`, lang JSON, icons, and core classes before publishing.
- Note: headless CI cannot render an OpenGL window; interactive GUI visuals and multiplayer manual playtesting remain scheduled for M6.

## Not Yet Included (Planned)
- **Milestone 5:** five-tier Rune Chests with server-resolved rune or 0% / 20% / 50% cashback rolls.
