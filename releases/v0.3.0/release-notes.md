## [0.3.0 · Constellation Ascension](https://github.com/thehardysaint/SKYLLA/compare/v0.2.5...v0.3.0) (2026-12-08)

![SKYLLA v0.3.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.0/skylla-v0.3.0-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA becomes a 252-rune endgame. Four new categories and twelve new mechanics land next to **Relic VI** and **Transcendent VII** rarities that are reached through a server-atomic **Resonance** economy, three **Attunement Sets** for swapping whole playstyles, and a regenerated **265-node constellation** that can be lensed down to only the tiers you still care about.

### Highlights

- Collect **252 runes** across **12 categories × 36 families × 7 tiers (I–VII)**, with Ember (Cinderwake, Wildfire, Phoenix), Chronos (Timewarp, Rewind, Tempo), Void (Singularity, Nullveil, Eclipse), and Tide (Leviathan, Undertow, Springtide) added on top of the original eight categories.
- Ascend a rune you already own from **V → VI Relic** and **VI → VII Transcendent** by spending **Resonance + Runic Coins** in a single server-validated transaction that always keeps your previous tier.
- Earn Resonance three ways: first-time keystone unlocks (**+10 / +25 / +60**), duplicate or superseded Sealed Rune tomes (**4–90** by tier), and chest opens that actually unlock a rune (**3%** of chest price).
- Save, preview, and apply **three Attunement Sets** from the menu, `Ctrl+1`–`Ctrl+3`, or `/skylla loadout apply`, with a live hover diff of what will attune, swap out, or turn out to be unavailable.
- Pan an **organic 265-node constellation** with a `All Tiers → V+ → VI+ → VII` lens, VI triad webs, VII polar rings, and Convergence ley lines that make the endgame legible at a glance.
- Track up to **16** live chips on the ability HUD, including Tempo `×N/max` stacks and the Rewind `♥` bank, with three skins, rarity rims, and event-driven proc pulses.
- Open **seven Rune Chests** — the new Relic Cache and Transcendent Vault join the five originals — with every pool widened to all 36 families and a **~1.40%** Transcendent VII jackpot.
- Find **86 discovery rules** and **28 tome tables**: two new tome rules (Village Sanctuaries, Ocean Depths) and rare Relic VI tomes inside End City and Ancient City loot.

### Changes

#### Rune catalog

Every family now spans the full **I → VII** lineage. Levels I–IV are purchasable; V–VII are earned through discovery, chests, tomes, and Ascension. The `I → V` values below are unchanged from v0.2.x, and each row's **VI · VII** figures are the defaults in `skylla-server.toml`.

| Category | Family | Base (I) | Effect (I → V · VI · VII) |
| :--- | :--- | ---: | :--- |
| **Ember** | **Cinderwake** | 1,000 | Hits deal **1.5 → 5.5 · 7.0 · 9.0** bonus magic + ignite for at least **3s → 5s · 6s · 7s**; already-burning foes take an extra **+1.0 → +4.0 · +5.0 · +6.5** magic. |
| **Ember** | **Wildfire** | 1,350 | Striking a burning foe splashes **2.0 → 7.0 · 9.0 · 11.5** magic + **3s → 5s · 5s · 6s** fire onto **2 → 4 · 5 · 6** nearby foes within **3 → 5 · 5 · 6** blocks, plus **1.0 → 3.5 · 4.5 · 6.0** extra magic on the primary target (**6s → 4s · 3.5s · 3s** CD). |
| **Ember** | **Phoenix** | 2,000 | When a blow would leave you at/below **30% → 38% · 40% · 40%** HP: quenches fire, grants **3 → 10 · 12 · 16** Absorption HP + Fire Resistance for **5s → 7s · 8s · 9s**, and ignites your attacker at V+ (**45s → 33s · 30s · 27s** CD). |
| **Chronos** | **Timewarp** | 1,100 | When hurt, inflicts Slowness II→IV + Weakness (III+) on the attacker and grants you Speed I→III for **3s → 5s · 5.5s · 6s** (**9s → 7s · 6.5s · 6s** CD). |
| **Chronos** | **Rewind** | 1,500 | Heavy hits (**≥35% → ≥55% · ≥60% · ≥65%** max HP) schedule **8% → 18% · 22% · 26%** of the blow as healing **1.5s** later (capped at **50%** max HP; **12s → 8s · 7.25s · 6.5s** CD), with a live `♥` bank gauge. |
| **Chronos** | **Tempo** | 1,050 | Consecutive melee hits build up to **3 → 5 · 5 · 6 stacks** (**4s → 5.5s · 6s · 6.5s** window), each adding **+0.6% → +1.6% · +2.0% · +2.5%** damage; V+ grants Haste II–III and VII adds Speed I. Shows `×N/max` live. |
| **Void** | **Singularity** | 1,450 | Hits pull up to **2 → 5 · 6 · 7** nearby foes within **4 → 6 · 6 · 7** blocks of your target inward (`0.35 → 0.55 · 0.62 · 0.70` pull), dealing **2.0 → 7.0 · 9.0 · 11.5** magic + brief Slowness (**7s → 5s · 4.5s · 4s** CD). |
| **Void** | **Nullveil** | 1,300 | Blunts arrows, tridents & indirect magic by **20% → 40% · 45% · 50%**, shrouding you in Invisibility (+ Resistance at V+) and inflicting Darkness on the shooter at V+ for **3s → 5s · 5.5s · 6s** (**10s → 8s · 7.5s · 7s** CD). |
| **Void** | **Eclipse** | 1,700 | Kills detonate **2.5 → 7.5 · 9.5 · 12.0** magic + Darkness (+ Blindness at V+) onto **2 → 4 · 5 · 6** foes within **3 → 5 · 5 · 6** blocks for **2s → 3.5s · 4s · 4.5s** (**4s → 3s · 2.75s · 2.5s** CD). |
| **Tide** | **Leviathan** | 1,250 | Hits deal `min(cap, targetMaxHP × pct)` magic: **1.5% → 3.8% · 4.5% · 5.5%** of target max HP, capped at **4 → 13 · 16 · 20** damage (**5s → 4s · 3.75s · 3.5s** CD); V+ adds Slowness for **3s → 4s**. |
| **Tide** | **Undertow** | 950 | Direct melee attackers are shoved back (`0.6 → 1.0 · 1.1 · 1.2`) and slowed while you gain Dolphin's Grace + Speed for **3s → 5s · 5.5s · 6s**; V+ adds **2.0 → 2.5 · 3.5** magic thorns (**9s → 7s · 6.5s · 6s** CD). |
| **Tide** | **Springtide** | 1,400 | When hurt while afflicted or at/below 60% HP: purges up to **1 → 3 · 3 · 4** harmful effects (strongest amplifier first), heals **1.5 → 5.0 · 6.5 · 8.0 HP**, and grants Regeneration I→III for **3s → 5s · 5.5s · 6s** (**15s → 11s · 10s · 9s** CD). |

All **24 original families** extend to VI and VII with stronger stat lines while keeping their **I–V balance unchanged** — Lifesteal VI/VII heal **6.5 / 8.5 HP**, Aegis VI/VII absorb **78% / 82%** on **13s / 12s** cooldowns, Stoneguard VI/VII reduce **27% / 30%**, and Tempest VII chains **13** damage across **8** targets within **7** blocks on a **3s** cooldown. Single-rune caps still hold (Stoneguard ≤ 60%, Aegis ≤ 85%), and combined Stoneguard + Aegis damage reduction is still capped at **80%**.

#### Resonance & Ascension

- **Two new rarities:** **VI Relic** (`#FF8A5C`, ember-coral rims and coronae) and **VII Transcendent** (`#9BF6FF`, prismatic cyan coronae), registered as `skylla:<family>_6` and `skylla:<family>_7`.
- **Ascension requires owning the prerequisite tier** (V for VI, VI for VII) and pays **Resonance + Runic Coins** in one capability mutation. Your previous tier is kept, cooldowns stay family-shared, and downgrade protection still applies.
- **Resonance cost:** V→VI is `40 + basePrice / 100`; VI→VII is `120 + basePrice / 100`. A 1,500-coin family therefore costs **55 Res** for VI and **135 Res** for VII.
- **Coin cost:** `max(1500, ceilTo25(35% × prerequisite effective reference price))`, saturating safely at `Long.MAX_VALUE`.
- **Quotes and blockers are live:** the action-bar quote and Inspector preview show exact costs, current balances, and the precise blocker (`missing prerequisite`, `higher tier owned`, `need X Resonance / Y coins`, `rune disabled`, `apex VII`). C2S requests are rate-limited to 4 ticks and re-validated on the server; `/skylla rune ascend <rune>` uses the identical path.
- **Keystone rebates:** first-time unlocks pay **+10** for Mythical V, **+25** for Relic VI, and **+60** for Transcendent VII, rebated **once per rune per profile** across every unlock path.
- **Tome salvage:** duplicate or superseded Sealed Rune tomes pay normal coin salvage (`max(25, 35% of store price)`) plus **4 / 6 / 10 / 16 / 30 / 50 / 90 Resonance** for tiers I–VII in the same sync.
- **Chest Resonance:** **3% of chest price** (minimum 1) **only when a rune unlocks** — Worn `+3` · Runic `+7` · Arcane `+16` · Exalted `+30` · Mythical `+54` · Relic Cache `+96` · Transcendent Vault `+225`. Pure cashback and duplicate refunds never farm Resonance.
- **Header and Nexus:** a live **◆ Resonance pill** sits beside Coins in the Rune Menu header; clicking it (or inspecting the Runic Nexus) shows lifetime earned/spent and Ascension details.

#### Attunement Sets

- Open **Attunement Sets** from the header **Active Runes ▾** button, by right-clicking Active Runes, or with **`P`**; **`Ctrl+1` / `Ctrl+2` / `Ctrl+3`** quick-apply Sets 1–3 from anywhere in the menu.
- **Save / Apply / Clear** up to three sets. Saving snapshots your current active runes (one per lineage), and empty or invalid entries are sanitized before they count against the profile limit.
- **Live hover diff** shows which runes will be **attuned** (highest owned, enabled tier per saved family, capped by `maxActiveRunes`), which are **added** or **removed**, and which saved entries are currently **unavailable**.
- **Server-authoritative apply** re-filters ownership, enabled state, one-per-family, and the active cap. It respects `requireActivation = false` (ignored with a clear message), a `0`-rune cap or a set with no usable runes leaves your loadout untouched, and C2S requests are rate-limited to 3 ticks. Closing or switching views flushes pending saves safely.
- **Commands:** `/skylla loadout save|apply|clear <1..3>`.

#### Constellation

- **265 nodes** — 1 Runic Nexus, 12 category sigil hubs, and 252 runes — are now grown by deterministic force relaxation instead of hand-placed spokes, giving every category an organic web while keeping every layout reproducible from the same datapack.
- **Tier lens** cycles `All Tiers → V+ → VI+ → VII`, dimming the tiers you have already outgrown; **VI triad webs** and **VII polar rings** group ascended runes, and **Convergence** ley lines link cross-category affinities (visual only — ownership and activation never change).
- **VI/VII coronae and spikes** extend the existing V coronae so ascended runes stay readable at every zoom level, and the tier key was redrawn for seven tiers.
- **Camera hardening:** rim projection plus outward radial velocity cancellation at the sub-step inertia crossing keeps flings from pinning against the `HARD_RADIUS` wall (`SOFT_RADIUS 3600` / `HARD_RADIUS 6000` / `MAX_COORD 6400`), while tangential glide keeps moving.
- Pan, zoom (`0.06x`–`2.40x`), `F` Fit, search spotlighting, category chips, the minimap, and the accessible List view all carry over unchanged.

#### HUD, menu & inspector

- The ability HUD now holds up to **16** chips (`maxChips` 1–16, default 6) with `ABYSSAL` / `PRISM` / `RELIC` skins, optional rarity rims, and event-driven proc pulses driven by `S2CRuneProcPacket`.
- **Tempo** shows live `×N/max` stacks and **Rewind** shows its `♥` bank, alongside the existing surge, cooldown, and stance chips; hold **Left Alt** for the expanded detail view.
- A **wallet pill** can be set to `OFF`, `ON_CHANGE`, or `ALWAYS`, and the **Ascend** HUD preset joins Classic, Glass, and Minimal.
- The Inspector grows to **7 pips** for the extended lineage, gains an Ascension preview with live quotes, and the Loadout preview mirrors server tuning exactly.

#### Chests

| Chest | Price | Pool Tiers | Rune Chance | Cashback (0% / 20% / 50%) | Dup Refund | Resonance on Rune Unlock |
| :--- | ---: | :---: | ---: | :--- | ---: | ---: |
| **Worn Chest** | 100 | I | **62.11%** | 21.05% / 10.53% / 6.32% | 50% | +3 |
| **Runic Chest** | 250 | I–II | **73.17%** | 12.20% / 8.78% / 5.85% | 50% | +7 |
| **Arcane Chest** | 550 | II–III | **78.84%** | 6.35% / 8.47% / 6.35% | 50% | +16 |
| **Exalted Chest** | 1,000 | III–V | **95.19%** | 0.96% / 1.44% / 2.40% | 50% | +30 |
| **Mythical Chest** | 1,800 | IV–V | **100%** | — | 50% | +54 |
| **Relic Cache** *(new)* | 3,200 | IV–VI | **91.55%** | 2.11% / 2.82% / 3.52% | **60%** | **+96** |
| **Transcendent Vault** *(new)* | 7,500 | V–VII | **89.51%** | 3.50% / 3.50% / 3.50% | **65%** | **+225** |

- **Relic Cache** rolls split **25.35% IV · 50.70% V · 15.49% VI**; the **Transcendent Vault** splits **50.35% V · 37.76% VI · ~1.40% VII**.
- The Chests view shows exact server-synced per-rune odds, duplicate-refund percentages, and `Rune unlock: +N Resonance`; reveals only display `+N Resonance` when a rune actually unlocks.

#### Discovery & tomes

- **86 built-in discovery rules** (up from 52): **36 family advancements**, **34 targeted family kill hunts**, **12 Mythical V boss keystones**, and **4 Relic VI boss drops**.
- New advancement rules include *Return to Sender* → Cinderwake, *Loot Bastion* → Wildfire, *Not Quite "Nine" Lives* → Phoenix, *Subspace Bubble* → Timewarp, *Remote Getaway* → Rewind, *Who's the Pillager Now?* → Tempo, *Great View From Up Here* → Singularity, *Ol' Betsy* → Nullveil, *The Next Generation* → Eclipse, *Tactical Fishing* → Leviathan, *Whatever Floats Your Goat!* → Undertow, and *The Healing Power of Friendship!* → Springtide.
- New kill hunts include Blazes (2%) → Cinderwake, Ghasts (5%) → Wildfire, Wither (22%) → Phoenix, Shulkers (6% / 4% / 7%) → Timewarp / Rewind / Singularity, Raiders (1.2%) → Tempo, Pillagers (2%) → Nullveil, Ender Dragon (30%) → Eclipse, Elder Guardians (10%) → Leviathan, Drowned (2%) → Undertow, and Guardians (2.5%) → Springtide.
- **Mythical V keystones** (12) add Ender Dragon → Rewind V & Singularity V, Wither → Phoenix V & Wildfire V, Warden → Timewarp V, and Elder Guardian → Leviathan V at **4%** each.
- **Relic VI drops** (4) add Ender Dragon → Eclipse VI (2.5%), Wither → Phoenix VI (2%), Warden → Timewarp VI (2%), and Elder Guardian → Leviathan VI (2%).
- **Tier-aware fallbacks** stay intact: undead kills roll unowned tier I at 0.5%, boss kills roll unowned **II–V** at 4% weighted `40 / 25 / 20 / 6`, VI–VII are excluded so Ascension stays meaningful, and nothing ever awards a tier at or below one you already own.
- **Sealed Rune Tomes in 28 vanilla chest tables** across **7 loot rules** (up from 20 tables / 5 rules), adding **Village Sanctuaries** (Temple, Armorer, Toolsmith, Weaponsmith — **6%**, I–II) and **Ocean Depths** (Underwater Ruins, Shipwreck Map/Supply — **12%**, I–III), widening the Nether, Stronghold, and Overworld pools to all 36 families, and seeding rare Relic VI tomes into End City and Ancient City loot (**14%**, I & III–V plus 2 VI variants).
- All **252 bound Sealed Rune variants** appear in Creative *Tools & Utilities* / Search, and unowned/disabled/full-balance guards still never consume a tome on failure.

#### Commands, config & networking

- **New commands:** `/skylla rune ascend <rune> [player]`, `/skylla loadout save|apply|clear <slot 1..3>`, `/skylla resonance get [player]`, and `/skylla resonance give|take|set <amount> [player]` (`[player]` forms require OP level 2; `set` adjusts balance without falsifying lifetime earned/spent).
- **`[ascension]` server config:** `enabled` (`true`), `relicResonanceBase` (`40`), `transcendentResonanceBase` (`120`), `familyPriceDivisor` (`100`), `coinPercentOfPrereq` (`35`), `minCoins` (`1500`), and `chestResonancePercent` (`3`). Tome Resonance salvage derives from `salvagePercentOfStorePrice` (`35`).
- **Per-family tuning** now covers all **36 families** under `[families.<name>]` (`enabled`, `powerMultiplier`, `cooldownMultiplier`, `allowProjectiles`), synced through a 9-component `AbilityTuning` (with `-1` sentinels for unused secondary fields) and `S2CSyncEconomyPacket`.
- **`[hud]` client config** gains `skin`, `procFlashes`, `rarityRims`, `wallet`, and `maxChips` (1–16).

### ⚠ BREAKING CHANGES

- **Network protocol is now `8`.** v0.3.0 clients and servers must both run v0.3.0; v0.2.1–v0.2.5 use `7` and v0.2.0 and older use `6`, so mixed versions cannot connect.
- **Player profiles migrate to schema `3`** in place, preserving every discovered/owned/active rune, Runic Coin balance, and loadout while adding Resonance, lifetime Resonance counters, keystone-rebate tracking, and the three Attunement Set slots. v0.2.0 profiles and tomes still migrate to their matching leveled tier first (Stoneguard → II, Execution → II, Bloodrush → III, Aegis → III, Shura → V, Lifesteal → I). Sealed Rune items remain schema `2` and carry over unchanged.
- **Existing `skylla-server.toml` and `skylla-client.toml` files are kept** and automatically gain `[ascension]`, the 12 new `[families.<name>]` sections, and the new `[hud]` keys.

### Upgrading

1. Fully close Minecraft, then **delete every older SKYLLA jar** from `mods/` so only one remains.
2. Drop in **`skylla-0.3.0-forge-1.20.1.jar`**, verify it against the attached `.sha256`, and install it on **both the client and the server** for multiplayer.
3. Requires **Minecraft 1.20.1**, **Forge 47.4.27+**, and **Java 17**. No library mods are required.

### Verification

- **`tools/check_static.py`:** **139 Java classes · 1,620 lang keys** — JSON/lang arity, package/import and client-leak audits, pure-math checks (now including `AscensionMath`, `AscensionRules`, `LoadoutMath`, `LoadoutPreview`, `RuneGaugeMath`, `HudLayoutMath`, `OrganicTreeLayout`, `TreeViewFilter`, and `ScissorMath`), 272-slot 576×612 atlas PNG/index validation, 252 rune icons + 12 category + 7 chest sprites, 7 chest / 7 loot / 86 discovery JSONs (104 resource JSONs), the scissor single-chokepoint gate, and exact `@GameTest` ↔ CI `--expected` parity.
- **84 automated Forge dedicated-server GameTests** (`--expected 84` in the Build and Release workflows): the 68 retained tests plus 16 new `v30_*` suites covering I–VII rarity/lineage and catalog invariants, schema-3 Resonance NBT and keystone rebates, Ascension quote statuses and atomic commit/rebate, tome and chest Resonance rules, Attunement Set save/apply/cap-0 and protocol-8 wire round-trips, gauge packing and status/proc cache math, the twelve new combat mechanics on real spawned entities, live status/flash ordering, 16-chip HUD and wallet bounds, the organic tree and tier lens, datapack discovery counts, and client previews.
- **`tools/verify_release_jar.py`** audits manifest/`mods.toml` version `0.3.0`, 36 families / 252 runes / 12 categories / ≥1,600 lang keys, atlas and sprite assets, new core classes, and datapack tables inside the published jar.
- **Release constellation poster:** `skylla-v0.3.0-constellation.png` (3200×1800) renders the exact 252-rune / 265-node `HEAD` graph with VI/VII coronae, `CONVERGENCE` webs, a seven-tier key, and an Ascendant HUD dock.
- Verify your download with `sha256sum -c skylla-0.3.0-forge-1.20.1.jar.sha256` (or `certutil -hashfile skylla-0.3.0-forge-1.20.1.jar SHA256` on Windows).

**Full changelog:** [`v0.2.5...v0.3.0`](https://github.com/thehardysaint/SKYLLA/compare/v0.2.5...v0.3.0)
