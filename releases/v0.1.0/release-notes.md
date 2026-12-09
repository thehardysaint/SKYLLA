## [0.1.0 · Rune Roster Expansion: Fury & Bulwark](https://github.com/thehardysaint/SKYLLA/compare/v0.0.3...v0.1.0) (2026-12-06)

![SKYLLA v0.1.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.1.0/skylla-v0.1.0-constellation.png)

*Discover. Collect. Empower. Transcend.*

The roster grows from 2 runes to **6 runes across 4 categories**, adding execute/momentum offense in **Fury** and heavy-hit mitigation in **Bulwark** — and hardening multiplayer with dedicated 2-player PvP, economy isolation, and death-persistence tests.

### Highlights

- **Four new runes:** Execution (finisher damage), Bloodrush (kill momentum), Stoneguard (passive mitigation), and Aegis (heavy-hit barrier) join Lifesteal and Shura.
- **Two new playstyles:** Fury rewards low-HP finishing and chained kills, while Bulwark turns big hits into survivable ones — and both combine cleanly.
- **Zero hardcoded rune IDs:** abilities now describe their own stats, so new runes appear correctly in the menu, `/skylla rune info`, and combat without fresh branches.
- **Rune Chests rebalanced** so every tier's weights sum to exactly 100, with rarity-weighted pools that make cheap runes common early and Aegis/Shura rare.

### Changes

| Rune | Category | Rarity | Effect (defaults) | Store Price |
| :--- | :--- | :--- | :--- | ---: |
| **Lifesteal** | Vitality | Mythical | Restores **0.5 HP** per successful hit on a living entity | 500 |
| **Shura** | Soul | Mythical | **2%** chance on a valid kill to restore health to full | 1,500 |
| **Execution** *(new)* | Fury | Rare | **+25% damage** to living targets at or below **30% HP** (melee by default) | 800 |
| **Bloodrush** *(new)* | Fury | Epic | Valid kills grant **Speed II + Strength I** for **5s** (refreshable) | 1,200 |
| **Stoneguard** *(new)* | Bulwark | Uncommon | Passive **-10% damage** taken from living attackers (hard cap 80%) | 600 |
| **Aegis** *(new)* | Bulwark | Legendary | Absorbs **50%** of a single hit **≥25% of your max HP**, then **20s cooldown** | 2,200 |

- **Execution** checks pre-hit health at `LivingDamageEvent` LOWEST; indirect, self, and environmental hits never trigger it, and crit/ember FX are rate-limited per player.
- **Bloodrush** refreshes expiring Speed/Strength on each kill but **never downgrades or shortens** a stronger or longer external potion effect.
- **Aegis + Stoneguard** resolve in order: Aegis absorbs 50% of a heavy hit first, then Stoneguard shaves 10% off the remainder (**55% total**). Light hits only get Stoneguard and do **not** consume Aegis's cooldown, which also resets on death and logout.
- **Discovery** gives every new rune both a datapack kill rule and a vanilla advancement:
  - *Stoneguard:* Iron Golem kills (5%) · *Hidden in the Depths* (`nether/obtain_ancient_debris`)
  - *Execution:* `#minecraft:raiders` kills (1.5%) · *Hero of the Village* (`adventure/hero_of_the_village`)
  - *Bloodrush:* Blaze kills (2.5%) · *How Did We Get Here?* (`nether/all_effects`)
  - *Aegis:* Elder Guardian kills (12%) · *Beaconator* (`nether/create_full_beacon`)
- **Chests rebalanced:** rune chance rises **28% / 45% / 60% / 80% / 100%** from Worn to Mythical, weighted by rarity, with duplicate refund still 50%.
- **Open/closed abilities:** `RuneAbility` now owns `statLines()`, `isOffensive()`, `allowsProjectiles()`, and defensive `onDamaged(...)`, so `RuneMenuScreen`, `/skylla rune info`, and `CombatEventHandler` contain **zero hardcoded rune-ID branches**.
- **Generic config maps:** `SkyllaConfig.runeEnabled` and `defaultStorePrice` use per-rune registries while preserving every existing TOML key, adding `runes.execution`, `runes.bloodrush`, `runes.aegis`, `runes.stoneguard`, and matching `<rune>StorePrice` entries.
- **Multi-row category tabs** wrap automatically across rows (future-proofing up to 10 categories), use compact labels when space is tight, and show category descriptions on hover.
- **Fixed:** defensive runes now trigger when monsters damage you — previously non-player attackers returned early from `onLivingDamage`.

### Verification

- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17).
- Static checks: **68 Java classes** verified, now including **data-driven completeness checks** for every built-in rune (`.desc`/`.lore`/`.hint` plus icon), category, and chest tier (lang keys, icon, and valid rune references).
- Headless Forge dedicated server: **22/22 automated GameTests passed**, adding Execution threshold/projectile/armor interaction, Bloodrush refresh and no-downgrade semantics, Stoneguard + Aegis heavy-hit/cooldown/bypass math against real mob `hurt()`, and 2-player PvP plus chest/economy rate-limit isolation and death clone.
- The release pipeline verifies all 7 rune PNGs, all 5 chest PNGs and JSONs (weights summing to 100, valid rune references), all 10 discovery JSONs, and all 6 ability classes before publishing.
- Headless CI cannot render an OpenGL window, so interactive in-client visual QA and a human 2-player playtest remain recommended before public modpack distribution.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.1.0-forge-1.20.1.jar`** below.
3. Place it in `mods/` on **both client and server**.

> **⚠ Breaking:** network protocol is now `4`, so v0.0.3 clients and servers cannot cross-connect with v0.1.0. Existing player profiles and `skylla-server.toml` files upgrade automatically.

**Full changelog:** [`v0.0.3...v0.1.0`](https://github.com/thehardysaint/SKYLLA/compare/v0.0.3...v0.1.0)
