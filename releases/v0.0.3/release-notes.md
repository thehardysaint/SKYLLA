## [0.0.3 · Rune Chests](https://github.com/thehardysaint/SKYLLA/compare/v0.0.2...v0.0.3) (2026-12-06)

![SKYLLA v0.0.3 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.3/skylla-v0.0.3-constellation.png)

*Discover. Collect. Empower. Transcend.*

The core gameplay loop is complete. Sell spare loot for Runic Coins, buy runes outright in the Rune Store, or test your fate against five tiers of **Rune Chests** — every roll resolved atomically on the server.

### Highlights

- **Five Rune Chest tiers**, from the 100-coin **Worn Chest** to the guaranteed 1,800-coin **Mythical Chest**, each with its own crowned pixel-art medallion.
- **Duplicate protection:** rolling a rune you already own refunds **50% of the chest price** instead of wasting it, so the Mythical Chest guarantees a new rune until you own both.
- **One RNG roll per chest** picks either a rune or a **0% / 20% / 50%** cashback band, and config-disabled runes leave the pool before coins are ever deducted.
- **Live reveal banner** driven by the authoritative `S2CChestOpenedPacket`, with distinct sounds and particles for unlocks, cashback, duplicates, and empty rolls.
- **Fully datapack-driven tiers** that `/reload` re-syncs to every connected client.

### Changes

| Chest | Cost | Lifesteal | Shura | Total Rune Chance | 0% Back | 20% Back | 50% Back |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| **Worn Chest** | 100 | 12% | 3% | **15%** | 45% | 25% | 15% |
| **Runic Chest** | 250 | 24% | 6% | **30%** | 30% | 25% | 15% |
| **Arcane Chest** | 550 | 36% | 14% | **50%** | 15% | 20% | 15% |
| **Exalted Chest** | 1,000 | 45% | 30% | **75%** | 5% | 8% | 12% |
| **Mythical Chest** | 1,800 | 40% | 60% | **100%** | — | — | — |

- **Server-authoritative resolution:** coin deduction, rune unlock (with optional auto-activation), and cashback are applied atomically and synced once, with a 5-tick per-player rate limit plus a matching client button cooldown.
- **Empty pools are free:** a pool with no valid runes is rejected *without* spending coins.
- **Chests view (`L` → Chests):** Collection · Store · **Chests** · Sell, showing exact server-synced odds per rune (with an `Owned` tag), cashback bands, the duplicate rule, price, and your projected post-open balance.
- **Datapack tiers** at `data/<namespace>/skylla/chests/<tier>.json` — `enabled`, `price`, `color`, `runes` weights, `cashback_weights` for `"0"`/`"20"`/`"50"`, and `duplicate_cashback_percent`.
- **New `economy.chestsEnabled`** toggle (`true` by default) in `skylla-server.toml`.
- **New commands:** `/skylla chest list` and `/skylla chest open <tier>`.

### Verification

- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17).
- Static checks: **64 Java classes** verified for package/import integrity, client/LWJGL class leaks, translation keys (including `chest.skylla.*`), and placeholder argument counts.
- Headless Forge dedicated server: **18/18 automated GameTests passed**, adding datapack tier validation with overflow-safe percentage math, 20,000-roll seeded distribution checks, duplicate protection, guaranteed-outcome Mythical transactions, rate limiting, malformed-packet guards, and economy/chest packet wire round-trips.
- The release pipeline verifies the jar manifest, `mods.toml`, lang JSON, all five chest icons, all five chest datapack JSONs, and the core chest classes before publishing.
- Headless CI cannot render an OpenGL window, so interactive GUI visuals and a 2-player multiplayer playtest remained scheduled for M6.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.0.3-forge-1.20.1.jar`** below.
3. Place it in `mods/` on **both client and server**.

> **⚠ Breaking:** network protocol is now `3`, so v0.0.2 clients and servers cannot cross-connect with v0.0.3.

### Not Yet Included

- **Milestone 6:** in-client OpenGL visual QA and a 2-player dedicated-server manual playtest.

**Full changelog:** [`v0.0.2...v0.0.3`](https://github.com/thehardysaint/SKYLLA/compare/v0.0.2...v0.0.3)
