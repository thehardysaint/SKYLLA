## [0.0.1 · First Release](https://github.com/thehardysaint/SKYLLA/compare/5076704...v0.0.1) (2026-12-06)

![SKYLLA v0.0.1 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.1/skylla-v0.0.1-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA arrives as a vanilla+ rune collection and ability system for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**: decipher ancient runes through adventure and combat, collect them in a personal Rune Codex, and let their passive powers fight for you. Everything is server-authoritative and multiplayer-safe from the first build.

### Highlights

- Open a dedicated **Rune Menu (`L`)** that shows your Runic Coin balance, collection progress, and active rune count in a charcoal-and-violet vanilla+ shell.
- Discover runes the old-fashioned way — **slay undead for Lifesteal, slay bosses for Shura** — or earn the matching vanilla advancements.
- Keep everything forever: per-player profiles save into vanilla `playerdata` and survive death, relogs, and restarts.
- Start every player with **100 Runic Coins** and overflow-safe balances that later releases spend on the Store and Rune Chests.
- Tune the whole system from `skylla-server.toml` or flip discovery rules and rune metadata from a datapack.

### Changes

- **Rune Menu (`L`, rebindable in Controls → SKYLLA):** category filters for the implemented **Vitality** and **Soul** categories, a scrollable list, ↑/↓ keyboard navigation, and tooltips.
- **Spoiler-safe silhouettes:** undiscovered runes appear as `???` with discovery hints, and ability details stay hidden until you decipher them.
- **Server-validated activation:** activate or deactivate owned runes straight from the menu; the server validates and applies every change.
- **Mythical rarity:** a new top tier above Legendary with its own rose-violet accent and crowned icons.
- **Lifesteal** *(Vitality, Mythical, 500 coins)* — restores **0.5 HP (¼ heart)** on every successful hit against a living enemy. Found by slaying undead (**0.5%** per kill) or earning *Monsters Hunted* (`adventure/kill_all_mobs`).
- **Shura** *(Soul, Mythical, 1,500 coins)* — **2%** chance on a valid kill to restore health to full. Found by slaying the Wither, Ender Dragon, Warden, or Elder Guardian (**2%** per kill) or earning *Free the End* (`end/kill_dragon`).
- **Persistent profiles & Runic Coins:** profiles save automatically inside vanilla `playerdata`, and coin math is overflow-safe.
- **Commands:** `/skylla profile` and `/skylla rune list|info|activate|deactivate|toggle`, plus the admin forms `/skylla rune unlock|discover|revoke` and `/skylla coins give|take|set`.
- **Server config & datapacks:** `config/skylla-server.toml` covers healing amounts, proc chances, projectile rules, active slot caps, store prices, and discovery toggles (all safely clamped); discovery rules live in `data/<namespace>/skylla/discovery/*.json` and metadata overrides in `data/<namespace>/skylla/runes/<rune>.json`.

### Verification

- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17) with **0 compiler warnings or errors**.
- Booted on a real headless Forge dedicated server: **12/12 automated GameTests passed**, covering ownership/activation invariants, NBT round-trip and corruption repair, death/clone persistence, coin saturation, real `hurt()` Lifesteal plus invulnerability and self-hit guards, Shura proc bounds and overheal guards, undead kill discovery, and Mythical registry/snapshot parity.
- Headless CI cannot render an OpenGL window, so in-client GUI visuals and multiplayer playtesting were scheduled for manual QA in M6.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.0.1-forge-1.20.1.jar`** below.
3. Place it in `mods/` on your client — and on **both** the server and all clients for multiplayer.

### Not Yet Included

- Item-selling interface and Rune Store purchases (M4 — prices and the coin economy are already configured).
- Rune Chests with cashback rolls (M5).

**Full changelog:** [`5076704...v0.0.1`](https://github.com/thehardysaint/SKYLLA/compare/5076704...v0.0.1)
