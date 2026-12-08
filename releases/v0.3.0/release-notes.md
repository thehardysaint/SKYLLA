# SKYLLA v0.3.0 — Constellation Ascension

![SKYLLA v0.3.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.0/skylla-v0.3.0-constellation.png)

*Discover. Collect. Empower. Transcend.*

SKYLLA **0.3.0 — Constellation Ascension** is the largest expansion yet for **Minecraft 1.20.1 (Forge 47.4.27+, Java 17)**: **252 collectible runes** across **12 categories × 36 families × 7 tiers (I–VII)**, four new categories (**Ember**, **Chronos**, **Void**, **Tide**) with **12 brand-new rune mechanics**, two new ascended rarities (**VI Relic** & **VII Transcendent**), a server-atomic **Resonance & Ascension** endgame, **3 Attunement Sets** (loadout presets), a regenerated **265-node organic constellation** with a **V+ / VI+ / VII tier lens**, and a rebuilt **16-chip live HUD** with stack/bank gauges, rarity rims, and proc pulses.

## Update Instructions (Client & Server)
1. **Close Minecraft completely**, then **delete every older SKYLLA jar** from `mods/` so only one SKYLLA jar remains.
2. Download **`skylla-0.3.0-forge-1.20.1.jar`** below, verify it against the attached `.sha256`, and install it on **both the client and the server** for multiplayer.
3. Requires **Minecraft 1.20.1**, **Forge 47.4.27+**, and **Java 17**. No library mods are required.
4. **Network protocol is now `8`** (was `7` in v0.2.1–v0.2.5): v0.3.0 clients and servers must both run v0.3.0 to connect (v0.2.0 and older use protocol `6`).
5. **Automatic save migration:** v0.2.x profiles upgrade in place from **schema `2` → `3`** (adding Resonance, lifetime Resonance earned/spent, keystone-rebate tracking, and the 3 Attunement Set slots) while keeping all discovered/owned/active runes and Runic Coins. Sealed Rune tomes remain **item schema `2`** and carry over unchanged. v0.2.0 profiles/tomes still migrate to their matching leveled tier first (Stoneguard → II, Execution → II, Bloodrush → III, Aegis → III, Shura → V, Lifesteal → I).
6. Existing `skylla-server.toml` and `skylla-client.toml` files keep your settings and automatically gain the new `[ascension]`, `[hud]` (`skin`, `procFlashes`, `rarityRims`, `wallet`, `maxChips` up to `16`), and 12 new `[families.<name>]` entries.

---

## ✨ What's New in v0.3.0

### 1. Four New Categories & Twelve New Families (I–VII)
Every family spans the full **I → VII** lineage. Levels I–IV are purchasable in the Store; V–VII are earned through discovery, chests, tomes, and Ascension.

| Category | Family | Base (I) | Effect (Tier I → V · VI · VII defaults) |
| :--- | :--- | ---: | :--- |
| **Ember** | **Cinderwake** | 1,000 | Hits deal **1.5 → 5.5 · 7.0 · 9.0** bonus magic + ignite for at least **3s → 5s · 6s · 7s**; already-burning foes take an extra **+1.0 → +4.0 · +5.0 · +6.5** magic. |
| **Ember** | **Wildfire** | 1,350 | Striking a burning foe splashes **2.0 → 7.0 · 9.0 · 11.5** magic + **3s → 5s · 5s · 6s** fire onto **2 → 4 · 5 · 6** nearby foes within **3 → 5 · 5 · 6** blocks, plus **1.0 → 3.5 · 4.5 · 6.0** extra magic on the primary target (**6s → 4s · 3.5s · 3s** CD). |
| **Ember** | **Phoenix** | 2,000 | When a blow would leave you at/below **30% → 38% · 40% · 40%** HP: quenches fire, grants **3 → 10 · 12 · 16** Absorption HP + Fire Resistance for **5s → 7s · 8s · 9s**, and ignites your attacker at V+ (**45s → 33s · 30s · 27s** CD). |
| **Chronos** | **Timewarp** | 1,100 | When hurt, inflicts Slowness II→IV + Weakness (III+) on the attacker and grants you Speed I→III for **3s → 5s · 5.5s · 6s** (**9s → 7s · 6.5s · 6s** CD). |
| **Chronos** | **Rewind** | 1,500 | Heavy hits (**≥35% → ≥55% · ≥60% · ≥65%** max HP) schedule **8% → 18% · 22% · 26%** of the blow as healing **1.5s** later (capped at **50%** max HP; **12s → 8s · 7.25s · 6.5s** CD), with a live `♥` bank gauge. |
| **Chronos** | **Tempo** | 1,050 | Consecutive melee hits build up to **3 → 5 · 5 · 6 stacks** (**4s → 5.5s · 6s · 6.5s** window), each adding **+0.6% → +1.6% · +2.0% · +2.5%** damage to follow-up hits; V+ grants Haste II–III and VII adds Speed I. Shows `×N/max` live. |
| **Void** | **Singularity** | 1,450 | Hits pull up to **2 → 5 · 6 · 7** nearby foes within **4 → 6 · 6 · 7** blocks of your target inward (`0.35 → 0.55 · 0.62 · 0.70` pull), dealing **2.0 → 7.0 · 9.0 · 11.5** magic + brief Slowness (**7s → 5s · 4.5s · 4s** CD). |
| **Void** | **Nullveil** | 1,300 | Blunts arrows, tridents & indirect magic by **20% → 40% · 45% · 50%**, shrouding you in Invisibility (+ Resistance at V+) and inflicting Darkness on the shooter at V+ for **3s → 5s · 5.5s · 6s** (**10s → 8s · 7.5s · 7s** CD). |
| **Void** | **Eclipse** | 1,700 | Kills detonate **2.5 → 7.5 · 9.5 · 12.0** magic + Darkness (+ Blindness at V+) onto **2 → 4 · 5 · 6** foes within **3 → 5 · 5 · 6** blocks for **2s → 3.5s · 4s · 4.5s** (**4s → 3s · 2.75s · 2.5s** CD). |
| **Tide** | **Leviathan** | 1,250 | Hits deal `min(cap, targetMaxHP × pct)` magic: **1.5% → 3.8% · 4.5% · 5.5%** of target max HP, capped at **4 → 13 · 16 · 20** damage (**5s → 4s · 3.75s · 3.5s** CD); V+ adds Slowness for **3s → 4s**. |
| **Tide** | **Undertow** | 950 | Direct melee attackers are shoved back (`0.6 → 1.0 · 1.1 · 1.2`) and slowed while you gain Dolphin's Grace + Speed for **3s → 5s · 5.5s · 6s**; V+ adds **2.0 → 2.5 · 3.5** magic thorns (**9s → 7s · 6.5s · 6s** CD). |
| **Tide** | **Springtide** | 1,400 | When hurt while afflicted or at/below 60% HP: purges up to **1 → 3 · 3 · 4** harmful effects (strongest amplifier first), heals **1.5 → 5.0 · 6.5 · 8.0 HP**, and grants Regeneration I→III for **3s → 5s · 5.5s · 6s** (**15s → 11s · 10s · 9s** CD). |

All **24 original families** extend to VI & VII with stronger stat lines while keeping their **I–V balance unchanged** (e.g. Lifesteal VI/VII heal **6.5 / 8.5 HP**, Aegis VI/VII absorb **78% / 82%** on **13s / 12s** CD, Stoneguard VI/VII reduce **27% / 30%**, Tempest VII chains **13** damage across **8** targets within **7** blocks on a **3s** CD). Single-rune caps still hold (Stoneguard ≤ 60%, Aegis ≤ 85%) and combined Stoneguard + Aegis damage reduction remains capped at **80%** by default.

### 2. Relic VI & Transcendent VII — Resonance & Server-Atomic Ascension
- **Two new rarities:** **VI Relic** (`#FF8A5C`, ember-coral rims & coronae) and **VII Transcendent** (`#9BF6FF`, prismatic cyan coronae). IDs follow `skylla:<family>_6` and `skylla:<family>_7`.
- **Ascension requires owning the prerequisite tier** (V for VI, VI for VII) and pays **Resonance + Runic Coins** in one server-validated capability mutation. **Your previous tier is kept**, cooldowns stay family-shared, and downgrade protection still applies.
- **Default costs** (`[ascension]` in `skylla-server.toml`):
  - **Resonance:** V→VI = `40 + basePrice / 100`; VI→VII = `120 + basePrice / 100` (e.g. a 1,500-coin family costs **55 Res** for VI and **135 Res** for VII).
  - **Runic Coins:** `max(1500, ceilTo25(35% × prerequisite effective reference price))`, saturating safely at `Long.MAX_VALUE`.
  - **Action-bar quote & Inspector preview** show exact coin/Resonance costs, current balances, and the precise blocker (`missing prerequisite`, `higher tier owned`, `need X Resonance / Y coins`, `rune disabled`, `apex VII`, etc.). C2S requests are rate-limited (4 ticks) and re-validated on the server; `/skylla rune ascend <rune>` uses the exact same path.
- **How to earn Resonance:**
  - **First-time keystone unlocks:** **+10** for Mythical V, **+25** for Relic VI, **+60** for Transcendent VII — rebated **once per rune per profile** across every unlock path.
  - **Duplicate / superseded Sealed Rune tomes:** alongside normal coin salvage (`max(25, 35% of store price)`), grants **4 / 6 / 10 / 16 / 30 / 50 / 90 Resonance** for tiers I–VII (35% default) in the same single sync.
  - **Rune-yielding Rune Chest opens:** **3% of chest price** (min 1) **only when a rune unlocks** — Worn `+3` · Runic `+7` · Arcane `+16` · Exalted `+30` · Mythical `+54` · Relic Cache **`+96`** · Transcendent Vault **`+225`**. Pure-cashback rolls and duplicate refunds never farm Resonance.
- **Header & Nexus:** a live **◆ Resonance pill** sits beside Coins in the Rune Menu header; click it (or inspect the Runic Nexus) for lifetime earned/spent and Ascension details.

### 3. Attunement Sets — Three Server-Side Loadout Presets
- Open **Attunement Sets** via the header **Active Runes ▾** button, right-clicking Active Runes, or pressing **`P`** inside the menu; **`Ctrl+1` / `Ctrl+2` / `Ctrl+3`** quick-applies Sets 1–3 from anywhere in the menu.
- **Save / Apply / Clear** up to **3 sets** (`Set 1`–`Set 3`; the wire packet also carries an optional sanitized display name). Saving snapshots your current active runes (one per lineage); empty/invalid entries are sanitized before counting against the profile limit.
- **Live hover diff:** shows which runes will be **attuned** (highest owned/enabled tier per saved family, capped by the server's `maxActiveRunes`), which are **added/removed**, and which saved entries are currently **unavailable** (unowned or disabled).
- **Server-authoritative apply:** re-filters ownership, enabled state, one-per-family, and active cap on apply; respects `requireActivation = false` (ignored with a clear message); a `0`-rune cap or a set with no usable runes leaves your loadout untouched. C2S requests are rate-limited (3 ticks); closing/switching views flushes pending saves safely.
- **Commands:** `/skylla loadout save|apply|clear <1..3>`.

### 4. 265-Node Organic Constellation & Tier Lens
- **Organic force-relaxed canopy:** `OrganicTreeLayout` + `SkillTreeGraph` grow **1 Runic Nexus + 12 category hubs + 252 rune nodes = 265 nodes** with deterministic seeded relaxation, per-rarity radii (**18 / 19 / 21 / 23 / 26 / 29 / 32**), VI triad webs and a VII polar ring per category linked by **`CONVERGENCE`** ley lines alongside `TRUNK`, `BRANCH`, and `ASCENSION` paths.
- **Wider world & zoom:** coordinates clamp to `[-6400, 6400]` (datapack `skill_tree.x/y` too), wheel zoom spans **`0.06x`–`2.40x`**, and soft/hard camera walls scale to the larger canopy.
- **Tier lens button (`All Tiers` → `V+` → `VI+` → `VII`):** spotlights keystones and ascended tiers while dimming lower rings; combines cleanly with category chips and `/` / `Ctrl+F` search without leaking undiscovered rune names.
- **New visuals:** category sigils for Ember, Chronos, Void & Tide; Relic VI & Transcendent VII spike coronae; **VII** Inspector pip track; reduced-motion respects static coronae/edges (`dashPhase = 0`). **`F`** remains Fit / Focus Category.
- **Single-bind atlas:** **272 slots in a 576×612 atlas** (252 rune icons + `rune_unknown` + 12 category sigils + 7 chest tiers). All **121 pre-v0.3.0 rune icons are byte-identical** to v0.2.5; VI/VII variants add hand-built rarity rims over the 36 family glyphs.

### 5. Rebuilt Live Ability HUD & Preferences
- **Up to 16 chips** (`maxChips` `1`–`16`) with `+N` overflow, **`ABYSSAL` / `PRISM` / `RELIC` chip skins**, one-click **Classic / Glass / Minimal / Ascend** presets, per-rarity rims (`rarityRims`), and **proc flash & scale pulses** (`procFlashes`, 32-tick window) driven by lightweight event-driven `S2CRuneProcPacket` pulses — zero per-tick polling.
- **Live stack & bank gauges:** **Tempo** shows `×N/max` stacks (even while waiting on sync) and **Rewind** shows its matured/damaged heart bank (e.g. `4.5♥`); Bank sorts ahead of Cooldown so you see what Rewind will refund before it triggers.
- **Hold `Left Alt` (*HUD Details (Hold)*, rebindable)** to expand extra detail; **◆ Resonance & Runic Coin wallet pill** (`wallet`: `OFF` / `ON_CHANGE` / `ALWAYS`) anchors on-screen with rect-accurate placement and caption scaling.
- **All v0.2.5 render-state protections retained:** strict 1:1 scissor push/pop, `ScissorMath` pose-exact clipping, `unwindScissor` fail-safe, pose `try/finally` guards, throttled HUD error boundary, `SkillTreeGraphCache`, `RuneUiStateCache`, volatile client-config `ReadCache`, and 250 ms coalesced `skylla-client.toml` writes (flushed on close/logout).

### 6. Seven Rune Chests (Updated Odds & Endgame Tiers)
The 12 new families join all five original pools (raising base rune-chance percentages at default config), and two endgame chests arrive:

| Chest | Price | Pool Tiers | Rune Chance | Cashback (0% / 20% / 50%) | Dup Refund | Resonance on Rune Unlock |
| :--- | ---: | :---: | ---: | :--- | ---: | ---: |
| **Worn Chest** | 100 | I | **62.11%** | 21.05% / 10.53% / 6.32% | 50% | +3 |
| **Runic Chest** | 250 | I–II | **73.17%** | 12.20% / 8.78% / 5.85% | 50% | +7 |
| **Arcane Chest** | 550 | II–III | **78.84%** | 6.35% / 8.47% / 6.35% | 50% | +16 |
| **Exalted Chest** | 1,000 | III–V | **95.19%** | 0.96% / 1.44% / 2.40% | 50% | +30 |
| **Mythical Chest** | 1,800 | IV–V | **100%** | — | 50% | +54 |
| **Relic Cache** *(new)* | 3,200 | IV–VI | **91.55%** | 2.11% / 2.82% / 3.52% | **60%** | **+96** |
| **Transcendent Vault** *(new)* | 7,500 | V–VII | **89.51%** | 3.50% / 3.50% / 3.50% | **65%** | **+225** |

- **Relic Cache** roll split: **25.35% IV · 50.70% V · 15.49% VI**.
- **Transcendent Vault** roll split: **50.35% V · 37.76% VI · ~1.40% VII jackpot**.
- The Chests view shows exact server-synced per-rune odds, duplicate-refund %, and `Rune unlock: +N Resonance`; reveals display `+N Resonance` only when a rune actually unlocks.

### 7. Expanded Discovery & Sealed Rune Tomes
- **86 built-in datapack discovery rules** (up from 52):
  - **36 family advancements** (base tier I), adding: *Return to Sender* → Cinderwake · *Loot Bastion* → Wildfire · *Not Quite "Nine" Lives* → Phoenix · *Subspace Bubble* → Timewarp · *Remote Getaway* → Rewind · *Who's the Pillager Now?* → Tempo · *Great View From Up Here* → Singularity · *Ol' Betsy* → Nullveil · *The Next Generation* → Eclipse · *Tactical Fishing* → Leviathan · *Whatever Floats Your Goat!* → Undertow · *The Healing Power of Friendship!* → Springtide.
  - **34 targeted family kill hunts** (base tier I), adding: Blazes (2%) → Cinderwake · Ghasts (5%) → Wildfire · Wither (22%) → Phoenix · Shulkers (6% / 4% / 7%) → Timewarp / Rewind / Singularity · Raiders (1.2%) → Tempo · Pillagers (2%) → Nullveil · Ender Dragon (30%) → Eclipse · Elder Guardians (10%) → Leviathan · Drowned (2%) → Undertow · Guardians (2.5%) → Springtide.
  - **12 Mythical V boss keystones** (6 original + Ender Dragon → Rewind V & Singularity V · Wither → Phoenix V & Wildfire V · Warden → Timewarp V · Elder Guardian → Leviathan V, each 4%).
  - **4 Relic VI boss drops:** Ender Dragon → Eclipse VI (2.5%) · Wither → Phoenix VI (2%) · Warden → Timewarp VI (2%) · Elder Guardian → Leviathan VI (2%).
  - **Tier-aware fallbacks:** undead kills (0.5%) roll unowned tier I; boss kills (4%) roll unowned **II–V** weighted `40 / 25 / 20 / 6` (VI–VII intentionally excluded from fallback so Ascension stays meaningful), never awarding a tier at or below one you already own.
- **Sealed Rune Tomes in 28 vanilla chest tables** across **7 loot rules** (up from 20 tables / 5 rules): adds **Village Sanctuaries** (Temple, Armorer, Toolsmith, Weaponsmith — **6%**, I–II) and **Ocean Depths** (Underwater Ruins, Shipwreck Map/Supply — **12%**, I–III), expands Nether/Stronghold/Overworld pools to all 36 families, and seeds rare Relic VI tomes into End City & Ancient City loot (**14%**, I & III–V plus 2 VI variants).
- All **252 bound Sealed Rune variants** appear in Creative *Tools & Utilities* / Search; unowned/disabled/full-balance guards still never consume a tome on failure.

### 8. Expanded `/skylla` Commands, Config & Datapacks
- **New commands:**
  - `/skylla rune ascend <rune> [player]` — ascend an owned V→VI or VI→VII lineage (`[player]` requires OP level 2).
  - `/skylla loadout save|apply|clear <slot 1..3>`
  - `/skylla resonance get [player]` · `/skylla resonance give|take|set <amount> [player]` (OP level 2; `set` adjusts balance without falsifying lifetime earned/spent).
- **`[ascension]` server config:** `enabled` (`true`), `relicResonanceBase` (`40`), `transcendentResonanceBase` (`120`), `familyPriceDivisor` (`100`), `coinPercentOfPrereq` (`35`), `minCoins` (`1500`), `chestResonancePercent` (`3`). Tome Resonance salvage derives from `salvagePercentOfStorePrice` (`35`).
- **Per-family tuning** now covers all **36 families** under `[families.<name>]` (`enabled`, `powerMultiplier`, `cooldownMultiplier`, `allowProjectiles`), synced in `AbilityTuning` (now 9 components, with `-1` sentinels for unused secondary fields) and `S2CSyncEconomyPacket` (protocol `8`).
- **Wire & lifecycle hardening:** intent-only `C2SAscendRunePacket` (id 8), `C2SLoadoutPresetPacket` (id 9), and `S2CRuneProcPacket` (id 10); packed 3×21-bit non-negative gauges in `S2CSyncRuneStatusPacket`; `S2CChestOpenedPacket` carries `resonanceEarned`; server C2S rate-limit maps and client status/proc caches clear on disconnect/logout; `RuneMenuScreen` flushes pending preset saves on close.

---

## ✅ Verification & Checksums
- **`tools/check_static.py`:** **139 Java classes · 1,620 lang keys** — JSON/lang arity, package/import & client-leak audits, pure-math checks (now including `AscensionMath`, `AscensionRules`, `LoadoutMath`, `LoadoutPreview`, `RuneGaugeMath`, `HudLayoutMath` wallet/proc/gauge math, `OrganicTreeLayout`, `TreeViewFilter`, and `ScissorMath`), 272-slot 576×612 atlas PNG/index validation, 252 rune icons + 12 category + 7 chest sprites, 7 chest / 7 loot / 86 discovery JSONs (104 resource JSONs total), scissor single-chokepoint gate, and exact `@GameTest` ↔ CI `--expected` parity.
- **84 automated Forge dedicated-server GameTests** (`--expected 84` in Build & Release workflows): 68 retained & updated tests plus 16 new `v30_*` tests covering I–VII rarity/lineage & catalog invariants, schema-3 Resonance NBT & keystone rebates, Ascension quote statuses & atomic commit/rebate, tome & chest Resonance rules, Attunement Set save/apply/cap-0 & wire protocol 8, gauge packing & status/proc cache math, Tempo/Rewind/Cinderwake/Leviathan/Timewarp/Undertow/Nullveil/Singularity/Eclipse/Wildfire/Springtide/Phoenix combat behavior on real spawned entities, live status/flash ordering, 16-chip HUD & wallet bounds, organic tree & tier lens, datapack discovery counts, and client previews.
- **`tools/verify_release_jar.py`** audits manifest/`mods.toml` version `0.3.0`, 36 families / 252 runes / 12 categories / ≥1,600 lang keys, atlas & sprite assets, new core classes, and datapack tables inside the published jar.
- **Release constellation poster:** `skylla-v0.3.0-constellation.png` (3200×1800) renders the exact 252-rune / 265-node `HEAD` graph with VI/VII coronae, `CONVERGENCE` webs, 7-tier key, and an Ascendant HUD dock.
- Verify your download with `sha256sum -c skylla-0.3.0-forge-1.20.1.jar.sha256` (or `certutil -hashfile skylla-0.3.0-forge-1.20.1.jar SHA256` on Windows).
