# SKYLLA v0.0.3 — Rune Chests (Milestone 5)

![SKYLLA v0.0.3 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.3/skylla-v0.0.3-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA is a vanilla+ Rune Collection & Ability System for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
Version **0.0.3** completes the core gameplay loop: sell spare loot for Runic Coins, buy runes directly in the Rune Store, or test your fate against five tiers of **Rune Chests** — every roll resolved atomically on the server.

## Installation
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.0.3-forge-1.20.1.jar`** below.
3. Place it in `mods/` on **both client and server** (network protocol bumped to `3`; v0.0.2 clients/servers are not cross-compatible with v0.0.3).

## What's New in v0.0.3
- **Five Rune Chest tiers** (datapack-defined, ordered by price):

  | Chest | Cost | Lifesteal | Shura | Total Rune Chance | 0% Back | 20% Back | 50% Back |
  |---|---:|---:|---:|---:|---:|---:|---:|
  | **Worn Chest** | 100 | 12% | 3% | **15%** | 45% | 25% | 15% |
  | **Runic Chest** | 250 | 24% | 6% | **30%** | 30% | 25% | 15% |
  | **Arcane Chest** | 550 | 36% | 14% | **50%** | 15% | 20% | 15% |
  | **Exalted Chest** | 1,000 | 45% | 30% | **75%** | 5% | 8% | 12% |
  | **Mythical Chest** | 1,800 | 40% | 60% | **100%** | — | — | — |

- **Duplicate protection:** rolling a rune you already own never wastes it — it refunds **50% of the chest price** instead. The Mythical Chest therefore guarantees a new rune until you own both, then always refunds 900 coins.
- **Server-authoritative single-roll resolution:**
  - Exactly one RNG roll per chest selects a rune or a 0% / 20% / 50% cashback band.
  - Config-disabled or unregistered runes are excluded from the effective pool before coins are deducted; an empty pool is rejected *without* spending coins.
  - Coin deduction, rune unlock (with optional auto-activation), and cashback are applied atomically and synced once.
  - 5-tick per-player server rate limit (plus a matching client button cooldown) prevents double-click spam.
- **Chests view in the `L` Rune Menu** (Collection · Store · **Chests** · Sell):
  - Custom 32×32 crowned pixel-art chest medallions matching each tier's palette.
  - Exact server-synced drop odds per rune (with an `Owned` tag), cashback bands, duplicate refund rule, price, and projected post-open balance.
  - Live **reveal banner** driven by the authoritative `S2CChestOpenedPacket` (new rune unlocked, cashback returned, duplicate refund, or empty chest).
  - Distinct sounds and particles for rune unlocks, cashback, and empty results.
- **Datapack & config support:**
  - Tiers load from `data/<namespace>/skylla/chests/<tier>.json` (`enabled`, `price`, `color`, `runes` weights, `cashback_weights` for `"0"`/`"20"`/`"50"`, `duplicate_cashback_percent`). `/reload` re-syncs all connected clients.
  - New `economy.chestsEnabled` (`true`) toggle in `skylla-server.toml`.
- **New commands:** `/skylla chest list` and `/skylla chest open <tier>`.

## Verification
- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17).
- Static checks: 64 Java classes verified (package/import integrity, client/LWJGL class-leak checks, translation-key presence including `chest.skylla.*`, and translation placeholder argument counts).
- Headless Forge dedicated server: **18/18 automated GameTests passed**, adding datapack tier validation & overflow-safe percentage math, 20,000-roll seeded distribution checks, duplicate protection, guaranteed-outcome Mythical chest atomic transactions, rate limiting, malformed-packet guards, and economy/chest packet wire round-trips.
- Release pipeline verifies jar manifest, `mods.toml`, lang JSON, all 5 chest icons, all 5 chest datapack JSONs, and core chest classes before publishing.
- Note: headless CI cannot render an OpenGL window; interactive GUI visuals and 2-player multiplayer manual playtesting remain scheduled for M6.

## Not Yet Included (Planned)
- **Milestone 6:** in-client OpenGL visual QA and 2-player dedicated-server manual playtest.
