## [0.3.0] - 2026-12-08

![SKYLLA v0.3.0](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.0/skylla-v0.3.0-constellation.png)

SKYLLA becomes a 252-rune endgame: four new categories, two new rarities reached through a server-atomic Resonance economy, three Attunement Sets for switching whole playstyles, and a regenerated 265-node constellation with a tier lens.

### Runes

- Expand to **252 runes** across **12 categories × 36 families × 7 tiers (I–VII)**.
- Add four categories with three families each: **Ember** (Cinderwake, Wildfire, Phoenix), **Chronos** (Timewarp, Rewind, Tempo), **Void** (Singularity, Nullveil, Eclipse) and **Tide** (Leviathan, Undertow, Springtide).
- Add a dozen new mechanics: bonus damage and ignite on hit, splash fire onto burning crowds, a low-health absorption and fire-resistance save, attacker slows with self haste, delayed self-healing scheduled from heavy hits, stacking melee damage ramps, inward pulls that clump foes, mitigation of arrows and indirect magic, on-kill detonations, max-HP-scaled damage, knockback retaliation, and a harmful-effect purge that heals.
- Extend all 24 existing families to VI and VII without touching their I–V numbers — Lifesteal VI/VII heal **6.5 / 8.5 HP**, Aegis VI/VII absorb **78% / 82%** on **13s / 12s** cooldowns, Stoneguard VI/VII reduce **27% / 30%**, Tempest VII chains 13 damage across 8 targets within 7 blocks on a 3s cooldown.
- Add rarities **VI Relic** (`#FF8A5C`) and **VII Transcendent** (`#9BF6FF`), registered as `skylla:<family>_6` and `skylla:<family>_7`. Single-rune caps still hold (Stoneguard ≤ 60%, Aegis ≤ 85%) and combined Stoneguard plus Aegis reduction is still capped at 80%.

### Resonance & Ascension

- Add **Resonance**, earned from first-time keystone unlocks (**+10** Mythical V, **+25** Relic VI, **+60** Transcendent VII, once per rune per profile), duplicate or superseded Sealed Rune tomes (**4 / 6 / 10 / 16 / 30 / 50 / 90** for tiers I–VII) and **3% of chest price** when a chest actually unlocks a rune. Cashback and duplicate refunds never farm Resonance.
- Add **Ascension**: upgrade an owned rune from **V → VI** or **VI → VII** for Resonance plus Runic Coins in one capability mutation that keeps your previous tier and keeps cooldowns family-shared.
- Price it at `40 + basePrice / 100` Resonance for VI and `120 + basePrice / 100` for VII, with coins at `max(1500, ceilTo25(35% × prerequisite effective price))` saturating at `Long.MAX_VALUE`.
- Show live quotes and precise blockers (`missing prerequisite`, `higher tier owned`, `need X Resonance / Y coins`, `rune disabled`, `apex VII`) in the action bar and Inspector, rate-limit requests to 4 ticks, re-validate on the server, and expose `/skylla rune ascend <rune>`.
- Add a live **◆ Resonance** pill beside Coins in the menu header and lifetime earned/spent figures on the Runic Nexus.

### Attunement Sets

- Add three saved **Attunement Sets**, opened from the header **Active Runes ▾** button, by right-clicking Active Runes, with **`P`**, or applied instantly with **`Ctrl+1`–`Ctrl+3`**.
- Show a live hover diff of which runes will be attuned, added or removed, and which saved entries are currently unavailable.
- Re-filter ownership, enabled state, one-per-family and the active cap on the server when applying; a 0-rune cap or a set with no usable runes leaves your loadout untouched. Requests are rate-limited to 3 ticks.
- Add `/skylla loadout save|apply|clear <1..3>`.

### Constellation

- Regrow the **265 nodes** (1 Nexus, 12 category hubs, 252 runes) by deterministic force relaxation instead of hand-placed spokes, so every category forms an organic web while remaining reproducible from the same datapack.
- Add a tier lens cycling `All Tiers → V+ → VI+ → VII`, **VI triad webs**, **VII polar rings**, and **Convergence** ley lines linking cross-category affinities (visual only).
- Extend the V coronae to VI and VII, redraw the tier key for seven tiers, and cancel radial velocity at the hard boundary so flings glide instead of pinning (`SOFT_RADIUS 3600`, `HARD_RADIUS 6000`, `MAX_COORD 6400`).
- Keep pan, zoom (`0.06x`–`2.40x`), `F` Fit, search spotlighting, category chips, the minimap and the accessible List view.

### HUD & menu

- Raise the Ability HUD to **16 chips** (`maxChips` 1–16, default 6) with `ABYSSAL` / `PRISM` / `RELIC` skins, optional rarity rims and event-driven proc pulses from `S2CRuneProcPacket`.
- Show live `×N/max` Tempo stacks and the Rewind `♥` bank, with **Left Alt** for expanded detail.
- Add a wallet pill (`OFF` / `ON_CHANGE` / `ALWAYS`) and the **Ascend** HUD preset alongside Classic, Glass and Minimal.
- Grow the Inspector to **7 pips** with an Ascension preview and live quotes, and mirror server tuning exactly in the loadout preview.

### Chests

- Add **Relic Cache** (3,200 coins) and **Transcendent Vault** (7,500) to the five existing tiers, with duplicate refunds of **60%** and **65%** and Resonance on unlock of **+96** and **+225**.
- Split Relic Cache rolls **25.35% IV · 50.70% V · 15.49% VI**, and Transcendent Vault rolls **50.35% V · 37.76% VI · ~1.40% VII**.
- Show exact server-synced per-rune odds, duplicate-refund percentages and `Rune unlock: +N Resonance`, displaying Resonance only when a rune actually unlocks.

### Discovery & tomes

- Grow built-in discovery to **86 rules**: 36 family advancements, 34 targeted family kill hunts, 12 Mythical V boss keystones and 4 Relic VI boss drops.
- Widen tome loot to **28 vanilla chest tables across 7 rules**, adding Village Sanctuaries (6%, I–II) and Ocean Depths (12%, I–III), widening Nether, Stronghold and Overworld pools to all 36 families, and seeding Relic VI tomes into End City and Ancient City loot.
- Keep tier-aware fallbacks intact: undead roll unowned I at 0.5%, bosses roll unowned II–V at 4% weighted `40 / 25 / 20 / 6`, VI–VII are excluded, and nothing awards a tier at or below one you own.

### Commands & configuration

- Add `/skylla rune ascend <rune> [player]`, `/skylla loadout save|apply|clear <slot 1..3>`, `/skylla resonance get [player]` and `/skylla resonance give|take|set <amount> [player]`; player forms require permission level 2.
- Add the `[ascension]` section: `enabled` (`true`), `relicResonanceBase` (`40`), `transcendentResonanceBase` (`120`), `familyPriceDivisor` (`100`), `coinPercentOfPrereq` (`35`), `minCoins` (`1500`) and `chestResonancePercent` (`3`).
- Extend per-family tuning to all 36 families under `[families.<name>]`, synced through a 9-component `AbilityTuning` with `-1` sentinels for unused secondary fields.
- Add `[hud]` keys `skin`, `procFlashes`, `rarityRims`, `wallet` and `maxChips` (1–16).

### ⚠ Breaking changes

- Network protocol is now **`8`**; v0.3.0 clients and servers must both run v0.3.0. v0.2.1–v0.2.5 use `7` and v0.2.0 and older use `6`, so mixed versions cannot connect.
- Player profiles migrate in place to schema **`3`**, preserving every discovered, owned and active rune, coin balance and loadout while adding Resonance, lifetime counters, keystone-rebate tracking and the three Attunement Set slots. v0.2.0 profiles and tomes first migrate to their matching leveled tier (Stoneguard → II, Execution → II, Bloodrush → III, Aegis → III, Shura → V, Lifesteal → I). Sealed Rune items remain schema `2`.
- Existing `skylla-server.toml` and `skylla-client.toml` files are kept and automatically gain `[ascension]`, the 12 new `[families.<name>]` sections and the new `[hud]` keys.

### Downloads

- **Forge:** `skylla-0.3.0-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. No library mods. Install on the client and on the server for multiplayer, and delete every older SKYLLA jar from `mods/` first.

Production release.
