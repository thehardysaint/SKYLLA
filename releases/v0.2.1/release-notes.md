## [0.2.1] - 2026-12-07

![SKYLLA v0.2.1](https://github.com/thehardysaint/SKYLLA/releases/download/v0.2.1/skylla-v0.2.1-constellation.png)

SKYLLA goes from 6 runes to **120 leveled runes** — 8 categories × 3 families × 5 tiers (I–V) — with 18 new ability mechanics, family lineage progression, a 129-node constellation and bespoke artwork.

### Runes

- Expand to **120 runes**: Vitality, Soul, Fury and Bulwark grow to three families each, joined by four new categories — **Storm** (Tempest, Frostbite, Sunder), **Venom** (Venom, Wither, Blight), **Gale** (Deadeye, Frenzy, Tailwind) and **Astral** (Opener, Spellblade, Colossus).
- Span every family from **I Uncommon** to **V Mythical**. I–IV are purchasable; **V is discovery-only** through boss hunts, advancements and Sealed Rune tomes.
- Keep the clean ID on tier I (`skylla:lifesteal`) and suffix II–V (`skylla:lifesteal_2` … `_5`), so v0.2.0 datapacks keep working.
- Add 18 new mechanics, including Tempest chain lightning (up to 6 targets within 6 blocks), Undying lethal-damage negation, Spellblade armor-scaling magic damage, and Colossus (+10 max HP and 40% knockback resistance via server-synced transient attributes).
- Make Deadeye projectile-only and restrict Thorns retaliation to direct melee so arrows cannot ping-pong.

### Lineage & progression

- Enforce **one active rune per family**: upgrading Lifesteal II to IV swaps in place without consuming a slot or tripping `maxActiveRunes`, and hand-edited NBT with two active tiers is repaired to the highest on load.
- Share cooldowns per family (`skylla:aegis` and so on), so swapping tiers never grants extra charges, and sync the exact cooldown started by the triggering tier.
- Cap combined rune damage reduction at a configurable **80%** (range 50–90%).
- Block lower-tier Store buys (`HIGHER_TIER_OWNED`) with zero coin loss, salvage lower-tier tomes into coins, convert lower-tier chest rolls to cashback, and never award a tier at or below one you own.
- Reveal level `N+1`'s inscription when you unlock level `N`, so the next goal is always visible.
- Auto-equip your highest owned tier per family when `requireActivation = false`.

### Constellation & art

- Grow the constellation to **129 nodes** — 120 runes + 8 category hubs + the Runic Nexus — in three family spokes per category with five outward tier rings, with soft and hard camera boundaries at 2600 and 4200.
- Wrap all 9 category chips across two rows in Tree and Store instead of clipping them.
- Add 120 bespoke 32×32 mirrored-pixel rune icons, 8 category sigils, and a 256×256 `skylla_logo.png` / `pack.png`.

### HUD & effects

- Show live HUD and Inspector bars for every timed rune — surges (Bloodrush, Reaper, Tailwind, Frenzy), cooldowns (Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy), the low-health Berserker stance, and optional ready cooldowns via **Show Ready Cooldowns**.
- Add per-family proc bursts, Tempest chain arcs, Sunder shockwaves and Frostbite/Venom/Blight/Thorns/Undying/Colossus feedback, all throttled and guarded for dedicated servers.

### Economy, loot & discovery

- Scale store prices `×1 / ×2.2 / ×4.5 / ×9 / ×25` off each family's base (500 for Lifesteal I up to 37,500 for Shura V), all overridable by datapacks.
- Roll all five chest tiers across I–V with tier-weighted pools and exact synced odds.
- Inject Sealed Runes spanning I–V into 20 vanilla loot tables.
- Add **52 discovery rules**: 22 mob-kill rules, 24 advancement rules and 6 Mythical V boss keystones, plus tier-aware undead (I) and boss (II–V, weighted 40/25/20/6) fallbacks.
- Add a `[families.<name>]` server config section per family (`enabled`, `powerMultiplier`, `cooldownMultiplier`, `allowProjectiles`) scaling all five tiers, and let `[economy].runePriceOverrides` accept any number of `namespace:rune=coins` entries.

### Fixed

- Stop `RuneCombatContext` from double-clamping out-of-range config values.
- Remove the old potion instance before applying an equal-amplifier refresh, so 1.20.1 never tucks the longer duration into an unapplied `hiddenEffect`.
- Clear `RuneCooldowns` and transient Colossus attributes on logout and death so nothing leaks across sessions or dimensions.

### Compatibility

- Change the network protocol to `7` (v0.2.0 and v0.2.1 cannot cross-connect) because tuning and rune-status sync now cover all 120 leveled specs and per-family cooldown totals.
- Migrate existing profiles and unopened Sealed Rune tomes from schema `1` to `2`, mapping each v0.2.0 rune to the tier matching its old power: Lifesteal → I, Stoneguard → II, Execution → II, Bloodrush → III, Aegis → III, Shura → V.
- `skylla-server.toml` regenerates with per-family sections for every tier I–V — back up a customized v0.2.0 config first. `skylla-client.toml` upgrades automatically.

### Downloads

- **Forge:** `skylla-0.2.1-forge-1.20.1.jar`

Requires **Minecraft 1.20.1**, **Forge 47.4.27** or newer, and **Java 17**. Install on the client and on the server for multiplayer.

Production release.
