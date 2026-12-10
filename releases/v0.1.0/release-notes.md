## [0.1.0] - 2026-12-06

![SKYLLA v0.1.0](https://github.com/thehardysaint/SKYLLA/releases/download/v0.1.0/skylla-v0.1.0-constellation.png)

The roster grows from 2 runes to **6 runes across 4 categories**, adding execute and momentum playstyles in Fury and heavy-hit mitigation in Bulwark.

### Runes

- Add **Execution** (Fury, Rare, 800 coins) — **+25% damage** to living targets at or below **30% HP**; melee by default.
- Add **Bloodrush** (Fury, Epic, 1,200 coins) — valid kills grant **Speed II + Strength I** for **5s**, refreshable.
- Add **Stoneguard** (Bulwark, Uncommon, 600 coins) — passive **−10% damage** from living attackers, hard cap 80%.
- Add **Aegis** (Bulwark, Legendary, 2,200 coins) — absorbs **50%** of a single hit **≥25% of max HP**, then a **20s** cooldown.
- Keep **Lifesteal** (Vitality, Mythical, 500 coins, 0.5 HP per hit) and **Shura** (Soul, Mythical, 1,500 coins, 2% full heal on kill) unchanged.
- Resolve Aegis and Stoneguard in order: Aegis absorbs half of a heavy hit first, then Stoneguard shaves 10% off the remainder (**55% total**). Light hits only get Stoneguard and do not consume Aegis's cooldown, which also resets on death and logout.
- Refresh expiring Speed and Strength on each Bloodrush kill but never downgrade or shorten a stronger or longer external potion effect.
- Check pre-hit health for Execution at `LivingDamageEvent` LOWEST; indirect, self and environmental hits never trigger it.
- Add a datapack kill rule and a vanilla advancement for every new rune: Stoneguard from Iron Golems (5%) or *Hidden in the Depths*; Execution from `#minecraft:raiders` (1.5%) or *Hero of the Village*; Bloodrush from Blazes (2.5%) or *How Did We Get Here?*; Aegis from Elder Guardians (12%) or *Beaconator*.

### Data-driven abilities

- Remove every hardcoded rune-ID branch: `RuneAbility` now owns `statLines()`, `isOffensive()`, `allowsProjectiles()` and `onDamaged(...)`, so the menu, `/skylla rune info` and the combat handler handle new runes without code changes.
- Replace per-rune config fields with generic per-rune registries, preserving every existing TOML key while adding `runes.execution`, `runes.bloodrush`, `runes.aegis`, `runes.stoneguard` and matching `<rune>StorePrice` entries.

### Balance & interface

- Rebalance chests so every tier's weights sum to exactly 100, with rarity-weighted pools: rune chance now **28% / 45% / 60% / 80% / 100%** from Worn to Mythical and a **50%** duplicate refund throughout.
- Wrap category tabs across multiple rows automatically (headroom for up to 10 categories), with compact labels when space is tight and category descriptions on hover.

### Fixed

- Trigger defensive runes when monsters damage you — non-player attackers previously returned early from `onLivingDamage`, so Stoneguard and Aegis only worked in PvP.

### Compatibility

- Change the network protocol to `4`; v0.0.3 and v0.1.0 clients and servers cannot cross-connect. Existing player profiles and `skylla-server.toml` files upgrade automatically.

### Downloads

- **Forge:** `skylla-0.1.0-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
