# SKYLLA v0.1.0 — Rune Roster Expansion: Fury & Bulwark (Milestone 7)

![SKYLLA v0.1.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.1.0/skylla-v0.1.0-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA is a vanilla+ Rune Collection & Ability System for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**.
Version **0.1.0** expands the roster from 2 runes to **6 collectible runes across 4 categories**, introduces offensive execute/momentum and defensive mitigation playstyles, and hardens multiplayer behavior with dedicated 2-player PvP/economy isolation and death-persistence tests.

## Installation
1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.1.0-forge-1.20.1.jar`** below.
3. Place it in `mods/` on **both client and server**. Network protocol is bumped to `4` (v0.0.3 clients/servers cannot cross-connect) so both sides always share the same rune registry and compute exact chest odds. Existing player profiles and `skylla-server.toml` files upgrade automatically.

## New Categories & Runes

| Rune | Category | Rarity | Effect (defaults) | Store Price |
|---|---|---|---|---:|
| **Lifesteal** | Vitality | Mythical | Restores **0.5 HP** per successful hit on a living entity | 500 |
| **Shura** | Soul | Mythical | **2%** chance on a valid kill to restore health to full | 1,500 |
| **Execution** *(new)* | Fury | Rare | **+25% damage** to living targets at or below **30% HP** (melee by default) | 800 |
| **Bloodrush** *(new)* | Fury | Epic | Valid kills grant **Speed II + Strength I** for **5s** (refreshable) | 1,200 |
| **Stoneguard** *(new)* | Bulwark | Uncommon | Passive **-10% damage** taken from living attackers (hard cap 80%) | 600 |
| **Aegis** *(new)* | Bulwark | Legendary | Absorbs **50%** of a single hit **≥25% of your max HP**, then **20s cooldown** | 2,200 |

### Gameplay & Balance Details
- **Execution** checks the target's pre-hit health at `LivingDamageEvent` LOWEST; indirect/self/environmental hits never trigger it. Subtle crit/ember FX are rate-limited per player.
- **Bloodrush** refreshes expiring Speed/Strength on each kill but **never downgrades or shortens** a stronger/longer external potion effect (e.g. a Strength II potion stays Strength II).
- **Aegis + Stoneguard combo:** Aegis resolves first on heavy hits (50% absorb), then Stoneguard shaves 10% off the remainder (55% total reduction on a heavy proc). Light hits only get Stoneguard and do **not** consume Aegis's cooldown. Aegis cooldown resets on death and logout.
- **Discovery:** each new rune has both a datapack kill rule and a vanilla advancement unlock:
  - *Stoneguard:* Iron Golem kills (5%) · *Hidden in the Depths* (`nether/obtain_ancient_debris`)
  - *Execution:* `#minecraft:raiders` kills (1.5%) · *Hero of the Village* (`adventure/hero_of_the_village`)
  - *Bloodrush:* Blaze kills (2.5%) · *How Did We Get Here?* (`nether/all_effects`)
  - *Aegis:* Elder Guardian kills (12%) · *Beaconator* (`nether/create_full_beacon`)
- **Rune Chests rebalanced:** every tier's weights sum to exactly 100 (28% / 45% / 60% / 80% / 100% rune chance from Worn → Mythical), weighted by rarity so Stoneguard & Execution are common in lower chests while Aegis & Shura favor Exalted/Mythical. Duplicate refund remains 50%.

## Architecture & UI Improvements
- **Open/closed rune abilities:** `RuneAbility` now owns `statLines()`, `isOffensive()`, `allowsProjectiles()`, and defensive `onDamaged(...)`. `RuneMenuScreen`, `/skylla rune info`, and `CombatEventHandler` have **zero hardcoded rune-ID branches** — new runes automatically display live config-reflecting stats everywhere.
- **Generic config maps:** `SkyllaConfig.runeEnabled` and `defaultStorePrice` use per-rune registries while preserving all existing TOML keys. New sections: `runes.execution`, `runes.bloodrush`, `runes.aegis`, `runes.stoneguard`, plus `<rune>StorePrice` entries.
- **Multi-row category tabs:** the Collection/Store filter bar wraps across rows automatically (future-proofing up to 10 categories), uses compact labels when space is tight, and shows category descriptions on hover.
- **Mob-attacker fix:** defensive runes now correctly trigger when monsters (not just players) damage you; previously non-player attackers returned early from `onLivingDamage`.

## Verification
- Built and reobfuscated on GitHub Actions (Forge 1.20.1 / 47.4.27 / Java 17).
- Static checks: 68 Java classes verified, now including **data-driven completeness checks** for every built-in rune (`.desc`/`.lore`/`.hint` + icon), category, and chest tier (lang keys, icon, and valid rune references).
- Headless Forge dedicated server: **22/22 automated GameTests passed** (+4 new tests: Execution threshold/projectile/armor interaction, Bloodrush refresh & no-downgrade semantics, Stoneguard + Aegis heavy-hit/cooldown/bypass math & real mob `hurt()`, and 2-player PvP + chest/economy rate-limit isolation + death clone).
- Release pipeline verifies all 7 rune PNGs, all 5 chest PNGs + JSONs (weights summing to 100, valid rune refs), all 10 discovery JSONs, and all 6 ability classes before publishing.
- Note: headless CI cannot render an OpenGL window; interactive in-client visual QA and a human 2-player playtest remain recommended before public modpack distribution.
