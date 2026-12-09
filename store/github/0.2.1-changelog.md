## [0.2.1 · The 120-Rune Expansion](https://github.com/thehardysaint/SKYLLA/compare/v0.2.0...v0.2.1) (2026-12-07)

![SKYLLA v0.2.1 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.1/skylla-v0.2.1-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA goes from 6 runes to **120 leveled runes** — **8 categories × 3 rune families × 5 tiers (I–V)** — with 18 brand-new ability mechanics, family-wide lineage progression, a **129-node Astral Constellation**, live HUD/Inspector tracking for every timed rune, bespoke 32×32 icons, new combat FX, and a crisp 256×256 logo. All gameplay, economy, and validation remain 100% server-authoritative.

### Highlights

- **120 runes:** Vitality, Soul, Fury, and Bulwark grow to three families each, joined by four new categories — **Storm**, **Venom**, **Gale**, and **Astral**.
- **Family lineage:** one active rune per family with in-place upgrades, family-shared cooldowns, and downgrade protection that blocks cheap re-buys, salvages lower tomes, and converts lower chest rolls to cashback.
- **129-node constellation:** 120 runes + 8 category hubs + the Runic Nexus, laid out deterministically with soft/hard camera boundaries of `2600` / `4200`.
- **Live HUD and Inspector bars for every timed rune**, ordered surges → cooldowns → optional ready cooldowns.
- **52 discovery rules** across mob kills, advancements, boss keystones, and tier-aware fallbacks, plus 20 vanilla loot tables of Sealed Runes.

### Changes

#### 120 Runes — 8 Categories × 3 Families × 5 Tiers (I–V)

Every family spans **I (Uncommon) → II (Rare) → III (Epic) → IV (Legendary) → V (Mythical)**. Levels I–IV are purchasable; **Level V is discovery-only** (boss hunts, advancements, and Sealed Rune tomes). Level I keeps the clean ID (`skylla:lifesteal`) while II–V use `_2`…`_5` (`skylla:lifesteal_5`), keeping v0.2.0 datapacks readable.

| Category | Families | Playstyle |
| --- | --- | --- |
| **Vitality** | Lifesteal · **Renewal** · **Reaper** | On-hit healing, out-of-combat regen pulses, stacking kill absorption shields |
| **Soul** | Shura · **Soulbolt** · **Undying** | Kill recovery, cooldown spectral magic bursts, clutch lethal-damage cheat-death |
| **Fury** | Execution · Bloodrush · **Berserker** | Low-HP finishers, kill momentum, low-self-HP rage amplification |
| **Bulwark** | Stoneguard · Aegis · **Thorns** | Passive mitigation, heavy-hit barriers, melee damage reflection |
| **Storm** *(new)* | **Tempest** · **Frostbite** · **Sunder** | Chain lightning, deep chill + weakness, radial shockwaves + knockback |
| **Venom** *(new)* | **Venom** · **Wither** · **Blight** | Poison (bonus magic vs. undead), retaliatory Wither, Weakness + Glowing marks |
| **Gale** *(new)* | **Deadeye** · **Frenzy** · **Tailwind** | Projectile precision + target marking, combo Haste/Speed surges, evasive knockback |
| **Astral** *(new)* | **Opener** · **Spellblade** · **Colossus** | Full-HP first-strike bursts, armor-scaling magic, bonus max HP + KB resistance |

- **Tempest** chains magic damage to up to `4/4/5/5/6` nearby hostiles within `4/4/5/5/6` blocks.
- **Undying** negates a lethal blow, restores `2–12 HP`, grants Resistance, and enters a family cooldown.
- **Spellblade** deals `max(power, targetArmor × secondary%)` armor-piercing magic damage.
- **Colossus** adds up to `+10` max HP and `40%` knockback resistance through server-synced transient attributes, cleanly removed on deactivate, death, config disable, or logout.
- **Deadeye** is projectile-only, and **Thorns** only retaliates against direct melee so arrows cannot ping-pong.

#### Family Lineage, Downgrade Protection & Progressive Reveals

- **One active rune per family:** upgrading Lifesteal II to IV swaps in place without consuming an extra slot or tripping `maxActiveRunes` mid-swap, and hand-edited NBT with two active tiers of one family is repaired on load (highest tier wins).
- **Family-keyed cooldowns:** Aegis I–V share `skylla:aegis` (likewise Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, and Frenzy), so swapping tiers never grants extra charges, and the HUD syncs the **exact cooldown started by the triggering tier** (swapping Aegis V → I mid-cooldown keeps the true `14s` bar instead of stretching to `26s`).
- **Global 80% rune damage-reduction cap** (configurable `50%`–`90%`) across combined Stoneguard + Aegis.
- **`ownsEqualOrHigherTier` everywhere:** lower-tier Store buys are blocked (`HIGHER_TIER_OWNED`) with zero coin loss, lower-tier Sealed Rune tomes **salvage** into coins instead of cluttering the collection, lower-tier chest rolls convert to **duplicate cashback**, and undead/boss fallbacks plus advancement rules never award a tier at or below what you own.
- **Progressive spoiler-safe reveals:** unlocking level `N` reveals level `N+1`'s inscription in your constellation and Inspector so the next goal is always visible.
- **No-activation mode** (`requireActivation = false`) automatically equips your **highest owned tier** per family.

#### 129-Node Astral Constellation, Icons & Live HUD

- **Constellation scale-up:** 120 rune nodes + 8 category sigil hubs + the Runic Nexus = `129` nodes, laid out deterministically in three family spokes per category with five outward tier rings inside soft boundary `2600` / hard boundary `4200`.
- **Multi-row category chips:** all 9 filters (`All` + 8 categories) wrap onto a second row in both Tree and Store instead of clipping on narrower windows.
- **All-new artwork:** 120 bespoke mirrored-pixel 32×32 rune icons (distinct family glyphs plus tier frames), 8 category sigils, and a 256×256 `skylla_logo.png` / `pack.png`.
- **Live HUD and Inspector bars for every timed rune:** surges (Bloodrush, Reaper absorption, Tailwind, Frenzy), active cooldowns (Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy), and the low-health **Berserker** stance. Priority puts surges and stances first, then ticking cooldowns, then optional ready cooldowns (**Show Ready Cooldowns** in ⚙ Preferences).
- **New combat FX:** per-family accent colours for proc bursts, Tempest chain lightning arcs, Sunder radial shockwaves, and Frostbite/Venom/Blight/Thorns/Undying/Colossus feedback — all throttled and guarded for unconnected clients and dedicated servers.

#### Rebalanced Economy, Loot & 52 Discovery Rules

- **Store prices** scale `×1 / ×2.2 / ×4.5 / ×9 / ×25` off each family's base price (`500` for Lifesteal I up to `37,500` for Shura V), all overridable via datapacks.
- **5 Rune Chests** (`100 / 250 / 550 / 1000 / 1800` coins) roll across tiers I–V with tier-weighted pools and exact synced odds, with `S2CSyncEconomyPacket` computing effective rune % from real weights.
- **20 vanilla loot tables** (dungeons, bastions, strongholds, End Cities, Ancient Cities, and more) inject Sealed Runes spanning I–V.
- **52 datapack discovery rules** in `data/skylla/skylla/discovery/`: 22 mob-kill rules, 24 advancement rules, and 6 Mythical V boss keystones, plus tier-aware undead (level I) and boss (levels II–V weighted `40 / 25 / 20 / 6`) fallback pools.
- **Server config:** every family gets a `[families.<name>]` section with `enabled`, `powerMultiplier` (`0.0–10.0`), `cooldownMultiplier` (`0.1–10.0`), and `allowProjectiles`, scaling all five tiers together. `[economy].runePriceOverrides` accepts any number of `namespace:rune=coins` entries. Clients never read `SkyllaConfig`; remote clients receive exact server numbers via `AbilityTuning` (or pure catalog defaults before login sync).

### Fixed

- `RuneCombatContext` no longer double-clamps out-of-range config values.
- Equal-amplifier potion refreshes remove the old instance before adding the extended one, so vanilla 1.20.1 never tucks the longer duration into an unapplied `hiddenEffect`.
- Logout and death cleanup clear `RuneCooldowns` and transient Colossus attributes so nothing leaks across sessions or dimensions.
- `tools/check_static.py` now validates all 120 expanded runes, all 889 `en_us.json` translation keys, 120 icons + 8 sigils + 256×256 logo/pack images, zero `SkyllaConfig` usage anywhere in `client/`, and every discovery/chest/loot JSON reference.

### Verification

- Headless Forge dedicated server: **53 GameTests** covering v1→v2 migration, same-family swaps, downgrade protection, the 80% DR cap, Undying lethal saves, exact cooldown totals across tier swaps, all new offensive/AoE/retaliation mechanics, Renewal/Colossus ticking, the 129-node DAG, and rule-free boss fallback filtering.
- The release workflow verifies the jar manifest, `mods.toml`, lang JSON, icons, and core classes before publishing.

### Upgrading

1. Install **Minecraft 1.20.1** with **Minecraft Forge 47.4.27** (or newer 47.x) and **Java 17**.
2. Download **`skylla-0.2.1-forge-1.20.1.jar`** below and verify it against the attached `.sha256`.
3. Place it in `mods/` on **both client and server**.

> **⚠ Breaking:** network protocol is now `7` (v0.2.0 and v0.2.1 cannot cross-connect) because `AbilityTuning` and `S2CSyncRuneStatusPacket` now sync all 120 leveled specs and per-family cooldown totals.

- **Seamless v0.2.0 upgrades:** existing player profiles and unopened Sealed Rune tomes migrate automatically (schema `1` → `2`) to the tier matching their old v0.2.0 power, with no lost progress and no silent downgrades: **Lifesteal** → Lifesteal I (`0.5 HP`/hit) · **Stoneguard** → Stoneguard II (`10%` DR) · **Execution** → Execution II (`+25%` at `≤30%` HP) · **Bloodrush** → Bloodrush III (Speed II + Strength I, `5s`) · **Aegis** → Aegis III (`50%` absorb on hits `≥25%` max HP, `20s` CD) · **Shura** → Shura V (`2%` full-heal on kill).
- `config/skylla-server.toml` regenerates cleanly with per-family `[families.<name>]` sections for every tier I–V. Back up a customized v0.2.0 config first; `skylla-client.toml` upgrades automatically (`Show Aegis When Ready` generalizes to **Show Ready Cooldowns**).

**Full changelog:** [`v0.2.0...v0.2.1`](https://github.com/thehardysaint/SKYLLA/compare/v0.2.0...v0.2.1)
