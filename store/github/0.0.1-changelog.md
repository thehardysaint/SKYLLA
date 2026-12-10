## [0.0.1] - 2026-12-06

![SKYLLA v0.0.1](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.1/skylla-v0.0.1-constellation.png)

First release: a server-authoritative rune collection and passive-ability system for Minecraft 1.20.1 on Forge.

### Runes

- Add **Lifesteal** (Vitality, Mythical, 500 coins) — restores **0.5 HP** on every successful hit against a living enemy.
- Add **Shura** (Soul, Mythical, 1,500 coins) — **2%** chance on a valid kill to restore health to full.
- Add two discovery paths per rune: Lifesteal from undead kills (**0.5%** per kill) or *Monsters Hunted*; Shura from the Wither, Ender Dragon, Warden or Elder Guardian (**2%** per kill) or *Free the End*.
- Add **Mythical**, a new top rarity above Legendary, with rose-violet accents and crowned icons.
- Hide undiscovered runes as `???` with a discovery hint; ability details stay sealed until deciphered.

### Interface

- Add the **Rune Menu** (`L`, rebindable in Controls → SKYLLA): coin balance, collection progress, active rune count, category filters for the two shipped categories, a scrollable list, ↑/↓ navigation and tooltips.
- Add server-validated activation and deactivation from the menu — the server applies every change and rejects invalid ones.

### Progression

- Add persistent per-player profiles stored in vanilla `playerdata`, surviving death, relogs, restarts and dimension changes.
- Start every player with **100 Runic Coins**; all coin arithmetic saturates at `Long.MAX_VALUE` instead of overflowing.

### Commands & configuration

- Add `/skylla profile` and `/skylla rune list|info|activate|deactivate|toggle`.
- Add `/skylla rune unlock|discover|revoke` and `/skylla coins give|take|set` for operators (permission level 2).
- Add `config/skylla-server.toml`: healing amounts, proc chances, projectile rules, active slot caps, store prices and discovery toggles, all clamped to safe ranges.
- Add datapack hooks at `data/<namespace>/skylla/discovery/*.json` (discovery rules) and `data/<namespace>/skylla/runes/<rune>.json` (metadata overrides).

### Downloads

- **Forge:** `skylla-0.0.1-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
