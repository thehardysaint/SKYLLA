# SKYLLA v0.0.1 — First Release

![SKYLLA v0.0.1 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.0.1/skylla-v0.0.1-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA is a vanilla+ Rune Collection & Ability System for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
Decipher ancient runes through adventure and combat, collect them in your personal Rune Codex, and empower yourself with their passive abilities — fully server-authoritative and multiplayer-safe.

## Installation
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.0.1-forge-1.20.1.jar`** below.
3. Place it in the `mods/` folder of your client. For multiplayer, install it on **both** the server and all clients.

## What's in v0.0.1
- **Rune Menu (`L`, rebindable in Controls → SKYLLA):**
  - Charcoal-and-violet vanilla+ interface showing your Runic Coin balance, collection progress, and active rune count.
  - Category filters for implemented categories (**Vitality**, **Soul**), scrollable list, keyboard navigation (↑/↓), and tooltips.
  - Undiscovered runes appear as silhouettes (`???`) with discovery hints — ability details stay hidden until deciphered.
  - Activate / deactivate owned runes directly from the menu; changes are validated and applied by the server.
- **Mythical Rarity:** a new top rarity tier above Legendary, with its own rose-violet accent and crowned rune icons.
- **Two Mythical Runes:**
  - **Lifesteal** *(Vitality)* — restores **0.5 HP (¼ heart)** per successful hit against living enemies. Discover by slaying undead (**0.5%** chance per kill) or earning *Monsters Hunted* (`adventure/kill_all_mobs`).
  - **Shura** *(Soul)* — **2%** chance on killing a living enemy to instantly restore your health to full. Discover by slaying bosses (Wither, Ender Dragon, Warden, Elder Guardian — **2%** chance per kill) or earning *Free the End* (`end/kill_dragon`).
- **Persistent Profiles & Runic Coins:**
  - Per-player profiles save automatically inside vanilla `playerdata` (survives death, relogs, and restarts).
  - New players start with **100 Runic Coins**; balances use overflow-safe math.
- **Commands:**
  - `/skylla profile` · `/skylla rune list|info|activate|deactivate|toggle`
  - Admin: `/skylla rune unlock|discover|revoke`, `/skylla coins give|take|set`
- **Server Config & Datapacks:**
  - Config at `config/skylla-server.toml` (healing amounts, proc chances, projectile rules, active slot caps, store prices, discovery toggles — all safely clamped).
  - Datapack-driven discovery rules (`data/<namespace>/skylla/discovery/*.json`) and rune metadata overrides (`data/<namespace>/skylla/runes/<rune>.json`).

## Verification
- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17) with **0 compiler warnings/errors**.
- Booted on a real headless Forge dedicated server: **12/12 automated GameTests passed** (ownership/activation invariants, NBT round-trip & corruption repair, death/clone persistence, coin saturation, real `hurt()` Lifesteal & invulnerability/self-hit guards, Shura proc bounds & overheal guards, undead kill discovery, and Mythical registry/snapshot parity).
- Note: headless CI cannot render an OpenGL window; in-client GUI visuals and multiplayer playtesting are scheduled for manual QA in M6.

## Not Yet Included (Planned)
- Item-selling interface & Rune Store purchases (M4 — store prices and coin economy are already configured).
- Rune Chests with cashback rolls (M5).
