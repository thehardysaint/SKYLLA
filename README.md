# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold **252 collectible runes across 12 categories and 7 tiers (I–VII)** that grant
passive, reactive, and combat powers. Discover them through combat hunts, vanilla advancements, **Sealed
Rune Tomes** hidden in 28 vanilla structure chest tables — or earn **Runic Coins** by selling spare loot
and spend them in the Rune Store or on seven tiers of **Rune Chests**. Unlock Mythical keystones, earn
**Resonance**, **Ascend** your favorite lineages into **Relic VI** and **Transcendent VII**, and swap
between **three Attunement Sets** on the fly. All progression is per-player, persistent, and
server-authoritative for multiplayer and dedicated servers.

## Current Release — v0.3.0 (Constellation Ascension)

![SKYLLA v0.3.0 — Rune Constellation & Skill Tree](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.0/skylla-v0.3.0-constellation.png)

Artifact: **[`skylla-0.3.0-forge-1.20.1.jar`](https://github.com/thehardysaint/SKYLLA/releases/tag/v0.3.0)**
(+ `.sha256` and 3200×1800 constellation poster; install on both client and server for multiplayer;
network protocol **`8`**, profile schema **`3`**, Sealed Rune item schema **`2`**). v0.2.1–v0.2.5 use
protocol `7` and v0.2.0 and older use protocol `6`, so clients and servers must both run v0.3.0 to connect.
v0.2.x profiles migrate in place to schema `3` (preserving all runes, coins, and loadouts while adding
Resonance, lifetime Resonance counters, keystone rebates, and 3 Attunement Sets); v0.2.0 profiles/tomes
still migrate to their matching leveled tier first (Stoneguard → II, Execution → II, Bloodrush → III,
Aegis → III, Shura → V, Lifesteal → I).

> **Upgrading from v0.2.x:** fully close Minecraft, **delete every older SKYLLA jar** from `mods/`, drop in
> `skylla-0.3.0-forge-1.20.1.jar` (verify against `.sha256`), and launch on client **and** server. Existing
> `skylla-server.toml` / `skylla-client.toml` files keep your settings and gain `[ascension]`, the 12 new
> `[families.<name>]` sections, and new `[hud]` keys (`skin`, `procFlashes`, `rarityRims`, `wallet`,
> `maxChips` up to `16`) automatically. Full details: [`releases/v0.3.0/release-notes.md`](releases/v0.3.0/release-notes.md).

**What's new in v0.3.0:**
- **252 runes — 12 categories × 36 families × 7 tiers (I–VII):** four new categories — **Ember**
  (Cinderwake, Wildfire, Phoenix), **Chronos** (Timewarp, Rewind, Tempo), **Void** (Singularity, Nullveil,
  Eclipse), and **Tide** (Leviathan, Undertow, Springtide) — plus **Relic VI** & **Transcendent VII**
  tiers for every family. Original I–V values are unchanged and all **121 legacy rune icons are byte-identical**.
- **Resonance & server-atomic Ascension:** earn Resonance from first-time **V (+10) / VI (+25) / VII (+60)**
  keystone unlocks (once per rune across all unlock paths), duplicate/superseded tome salvage
  (**4 / 6 / 10 / 16 / 30 / 50 / 90 Res** at 35% default), and rune-unlocking chest opens (**3%** of price,
  min 1 — never on pure cashback or duplicate refunds). Ascend **V→VI** (`40 + basePrice/100` Res) and
  **VI→VII** (`120 + basePrice/100` Res) plus **Runic Coins** (`max(1500, ceilTo25(35% × prereq ref price))`)
  from the Inspector or `/skylla rune ascend`; previous tiers are kept.
- **Attunement Sets (`P` · `Ctrl+1`–`Ctrl+3`):** save, preview (attuned / +added / −removed / unavailable),
  apply, and clear **3 server-side loadout presets** from the header Active Runes ▾ button or
  `/skylla loadout save|apply|clear <1..3>`, re-filtering ownership, enabled state, and active cap on apply.
- **265-node organic constellation & tier lens:** `OrganicTreeLayout` + `SkillTreeGraph` grow 1 Nexus +
  12 hubs + 252 runes with VI triad webs, a VII polar ring per category, and **`CONVERGENCE`** ley lines;
  cycle **`All Tiers → V+ → VI+ → VII`** to spotlight ascended lineages; wheel zoom **`0.06x`–`2.40x`**;
  `[-6400, 6400]` world/datapack bounds; VI/VII coronae; 7-pip Inspector with live Ascension quotes; live
  **◆ Resonance** header pill.
- **16-chip live Ability HUD:** Tempo **`×N/max`** stack chips & Rewind **`♥` bank** gauges (Bank before
  Cooldown), per-rarity rims, event-driven **proc flashes** (`S2CRuneProcPacket`, zero per-tick polling),
  **hold `Left Alt`** for HUD details (rebindable), on-screen **Resonance & Runic Coin wallet** pill
  (`OFF` / `ON_CHANGE` / `ALWAYS`), and one-click **Ascend** HUD preset.
- **7 Rune Chests, 86 discovery rules & 28 tome loot tables:** adds **Relic Cache** (3,200c · 91.55% rune ·
  60% dup refund · +96 Res on unlock) and **Transcendent Vault** (7,500c · V–VII · ~1.4% VII jackpot · 65%
  dup refund · +225 Res on unlock); widens all 5 original pools to 36 families; adds **Village Sanctuaries**
  (6%, 4 tables) & **Ocean Depths** (12%, 4 tables) tome rules plus rare Relic VI tomes in End/Ancient
  City loot; adds 12 family advancements, 12 family kill hunts, 6 new Mythical V boss keystones, and 4
  Relic VI boss drops.
- **84/84 GameTests & release hardening:** protocol `8` (`C2SAscendRunePacket` id 8, `C2SLoadoutPresetPacket`
  id 9, `S2CRuneProcPacket` id 10), C2S rate limits & disconnect cleanup, 9-component `AbilityTuning`,
  packed 3×21-bit gauges, `S2CChestOpenedPacket` Resonance field, 272-slot **576×612** single-bind atlas,
  **1,620 lang keys**, and all v0.2.5 scissor/pose/render-state fail-safes retained.

**Previous releases (retained in full):**
- **v0.2.5:** root-fix for the bottom-left / whole-screen freeze on opening `L` — nested minimap scissor
  previously re-pushed `parent ∩ child = minimap` onto 1.20.1's `ScissorStack`; `GuiDraw.withScissor` now
  pairs every `enableScissor` with exactly one `disableScissor()` pop in `finally`, `ScissorMath` clips
  pose-exact outward-rounded bounds, `RuneMenuScreen.render` unwinds scissor in `finally`, HUD/Sell poses
  are `try/finally`-guarded, non-finite `GuiDraw` inputs are rejected, and HUD errors log at most once/10s.
- **v0.2.4:** `SkillTreeGraphCache` (build & relax once per rules snapshot), O(1) category chips, shared
  `RuneUiStateCache`, atlas fast-path icon checks, layout-before-`fitAll(true)`, volatile
  `SkyllaClientConfig.ReadCache`, color-only depth masks, FX/overdraw culling, and 250 ms coalesced
  `skylla-client.toml` saves.
- **v0.2.3:** 0%–100% HUD & 35%–100% menu glass opacity, Live World Backdrop, Constellation FX / Vignette
  toggles, draggable split-terrain HUD preview, Classic / Glass / Minimal HUD & Solid / Glass / Lite UI
  presets, live language switching, and camera/resize/cooldown fixes.
- **v0.2.2:** batched 2D render pipeline (`SkyllaRenderTypes` + `GuiDraw`), single-bind rune icon atlas,
  Abyssal Constellation renderer, and native-refresh-rate motion (`UiClock` + `UiAnimMath`).

---

## Roster, Tiers & Progression

SKYLLA ships **252 collectible runes — 12 categories × 3 rune families × 7 tiers (I–VII)** — arranged in a
full-window **265-node organic Astral Constellation** (`L`), **Sealed Rune Tomes** in **28 vanilla
structure loot tables** (7 loot rules), **86 combat/advancement discovery rules** plus tier-aware
fallbacks, **3 Attunement Sets**, a customizable **live status HUD** with stack/bank gauges and proc
pulses, redesigned **Rune Store**, **Rune Chests**, and **Runic Exchange (Sell)** views, and in-menu
**HUD & accessibility preferences**. All progression, rolls, ascensions, and transactions remain strictly
server-validated.

**Tier, lineage & Ascension rules:**
- **Rarities:** I = Uncommon · II = Rare · III = Epic · IV = Legendary · V = Mythical · VI = Relic · VII = Transcendent.
- **IDs:** level I uses `skylla:<family>` (e.g. `skylla:lifesteal`); II–VII use `skylla:<family>_2`..`_7`.
- **Store:** levels I–IV (**144 runes**) are purchasable (`×1 / ×2.2 / ×4.5 / ×9` of base price);
  **levels V–VII are earned** through discovery, chests, tomes, and Ascension.
- **Ascension (V→VI & VI→VII):** own the previous tier and pay **Resonance + Runic Coins** (defaults:
  `40` / `120` Res + `basePrice/100`; coins `max(1500, ceilTo25(35% × prereq effective reference price))`).
  Commits atomically on the server and **keeps your previous tier**. Earn Resonance from first-time V/VI/VII
  unlocks (`+10 / +25 / +60`, once per rune), duplicate tome salvage, and rune-unlocking chest opens.
- **Attunement Sets:** save up to **3 active-loadout presets** (`P` or Active Runes ▾; `Ctrl+1..3` to apply;
  `/skylla loadout ...`). Applying resolves each saved family to your highest owned, enabled tier within
  the server active cap; `requireActivation = false` or a `0` cap never corrupts your loadout.
- **One active rune per family:** activating a higher tier swaps in place without using an extra slot; with
  `requireActivation = false` your highest owned tier per family applies automatically.
- **No downgrades:** owning tier `N` blocks lower-tier Store purchases, salvages lower-tier tomes (coins +
  Resonance), converts lower-tier chest rolls to duplicate cashback (no Resonance), and excludes superseded
  tiers from discovery fallbacks. Unlocking tier `N` automatically reveals tier `N+1` on your constellation.
- **Shared family cooldowns & DR cap:** swapping tiers mid-cooldown never resets or duplicates charges (HUD
  shows the exact duration started by the triggering tier); combined Stoneguard + Aegis reduction is capped
  at **80%** by default (single-rune caps: Stoneguard ≤60%, Aegis ≤85%).

All values below are **defaults** (`I → V · VI · VII`) and scale via `[families.<name>]` in `skylla-server.toml`:

| Family | Category | Base Price (I) | Effect (Tier I → V · VI · VII defaults) |
|--------|----------|---------------:|------------------------------------------|
| **Lifesteal** | Vitality | 500 | Heals **0.5 → 5.0 · 6.5 · 8.5 HP** per successful hit |
| **Renewal** | Vitality | 650 | Out-of-combat pulse heals **0.5 → 2.0 · 2.5 · 3.5 HP** every **8s → 4s · 3.5s · 3s** (lockout 6s → 4s · 4s · 3.5s after hurt) |
| **Reaper** | Vitality | 900 | Kills grant stacking Absorption **+2 → +8 · +10 · +12 HP** up to **6 → 16 · 20 · 24 HP** (**6s → 15s · 17s · 20s**) |
| **Shura** | Soul | 1,500 | On kill: **4% → 2% · 2.6% · 3.5%** chance to heal **20% → 100% · 100% · 100%** of max HP |
| **Soulbolt** | Soul | 1,400 | Hits unleash **3 → 14 · 18 · 24** magic damage (**9s → 5s · 4.5s · 4s** CD) |
| **Undying** | Soul | 2,200 | Negates lethal damage, restores **2 → 12 · 15 · 18 HP** + Resistance II–IV (**5min → 3min · 2m50s · 2m40s** CD) |
| **Execution** | Fury | 800 | **+15% → +70% · +85% · +105%** damage to targets at/below **25% → 45% · 45% · 50%** HP (melee by default) |
| **Bloodrush** | Fury | 1,200 | Kills grant Speed I–IV + Strength I–III for **3s → 8s · 9s · 11s** |
| **Berserker** | Fury | 1,100 | At/below **30% → 50% · 55% · 60%** HP: **+12% → +60% · +75% · +90%** damage |
| **Stoneguard** | Bulwark | 600 | Passive **-6% → -24% · -27% · -30%** damage from living attackers (combined rune DR cap 80%) |
| **Aegis** | Bulwark | 2,200 | Absorbs **30% → 75% · 78% · 82%** of a hit **≥30% → ≥20% · ≥20% · ≥18%** max HP (**26s → 14s · 13s · 12s** CD) |
| **Thorns** | Bulwark | 1,000 | Direct melee attackers take **15% → 55% · 65% · 80%** of the hit (capped **4 → 16 · 20 · 26 HP**) |
| **Tempest** | Storm | 1,300 | Chains **2 → 8 · 10 · 13** magic to **4 → 6 · 7 · 8** hostiles within **4 → 6 · 6 · 7** blocks (**6s → 4s · 3.5s · 3s** CD) |
| **Frostbite** | Storm | 950 | **1 → 4 · 5 · 6.5** magic + Slowness I–IV (+ Weakness I at IV–V, II at VI–VII) for **2s → 6s · 7s · 8s** |
| **Sunder** | Storm | 1,250 | Radial shockwave: **2 → 8 · 10 · 13** magic + knockback within **3 → 5 · 5 · 6** blocks (**5s → 3s · 2.75s · 2.5s** CD) |
| **Venom** | Venom | 850 | Poison I–IV on living targets (**3s → 8s · 9s · 10s**); deals **2 → 8 · 10 · 13** bonus magic to undead instead |
| **Wither** | Venom | 1,350 | When hit, inflicts Wither I–IV for **3s → 7s · 8s · 9s** (**8s → 4s · 3.75s · 3.5s** CD) |
| **Blight** | Venom | 750 | Inflicts Weakness I–III for **3s → 8s · 9s · 11s** (+ Glowing at III–VII) |
| **Deadeye** | Gale | 900 | **+15% → +70% · +85% · +105%** projectile damage (+ Glowing **2s → 4s · 5s · 6s** at III–VII; projectiles only) |
| **Frenzy** | Gale | 1,000 | Combo hits grant Haste I–IV (+ Speed I at V–VI, II at VII) for **3s → 8s · 9s · 11s** (**4s → 2s · 1.75s · 1.5s** CD) |
| **Tailwind** | Gale | 800 | When hit, gain Speed I–V + Jump I–III for **3s → 8s · 9s · 10s** + shove attacker (**10s → 6s · 5.5s · 5s** CD) |
| **Opener** | Astral | 950 | **+20% → +90% · +110% · +135%** damage to targets at/above **80% → 95% · 92% · 90%** HP (+ Glowing at III–VII) |
| **Spellblade** | Astral | 1,150 | Bonus magic `max(1 → 4 · 5 · 6.5, targetArmor × 12% → 50% · 60% · 75%)` (bypasses armor) |
| **Colossus** | Astral | 1,600 | Passive **+2 → +10 · +14 · +18 max HP** (+ **15% → 40% · 50% · 60%** KB resistance at III–VII) |
| **Cinderwake** | Ember | 1,000 | Hits deal **1.5 → 5.5 · 7.0 · 9.0** magic + ignite **≥3s → ≥5s · ≥6s · ≥7s**; burning foes take **+1.0 → +4.0 · +5.0 · +6.5** extra |
| **Wildfire** | Ember | 1,350 | Hitting a burning foe splashes **2.0 → 7.0 · 9.0 · 11.5** magic + fire to **2 → 4 · 5 · 6** foes within **3 → 5 · 5 · 6** blocks + **1.0 → 3.5 · 4.5 · 6.0** on primary (**6s → 4s · 3.5s · 3s** CD) |
| **Phoenix** | Ember | 2,000 | Blow leaving you **≤30% → ≤38% · ≤40% · ≤40%** HP: quenches fire, grants **3 → 10 · 12 · 16** Absorption HP + Fire Resistance **5s → 7s · 8s · 9s**, ignites attacker at V+ (**45s → 33s · 30s · 27s** CD) |
| **Timewarp** | Chronos | 1,100 | When hurt: Slowness II–IV + Weakness (III+) on attacker & Speed I–III on you for **3s → 5s · 5.5s · 6s** (**9s → 7s · 6.5s · 6s** CD) |
| **Rewind** | Chronos | 1,500 | Heavy hits (**≥35% → ≥55% · ≥60% · ≥65%** max HP) refund **8% → 18% · 22% · 26%** of the blow after **1.5s** (cap **50%** max HP; **12s → 8s · 7.25s · 6.5s** CD) with live `♥` bank |
| **Tempo** | Chronos | 1,050 | Melee chains build **3 → 5 · 5 · 6 stacks** (**4s → 5.5s · 6s · 6.5s** window) for **+0.6% → +1.6% · +2.0% · +2.5%** damage/stack; Haste at V+, Speed at VII |
| **Singularity** | Void | 1,450 | Hits pull **2 → 5 · 6 · 7** foes within **4 → 6 · 6 · 7** blocks inward for **2.0 → 7.0 · 9.0 · 11.5** magic + Slowness (**7s → 5s · 4.5s · 4s** CD) |
| **Nullveil** | Void | 1,300 | Blunts arrows/tridents/indirect magic **20% → 40% · 45% · 50%** + Invisibility (Resistance & shooter Darkness at V+) for **3s → 5s · 5.5s · 6s** (**10s → 8s · 7.5s · 7s** CD) |
| **Eclipse** | Void | 1,700 | Kills detonate **2.5 → 7.5 · 9.5 · 12.0** magic + Darkness (Blindness at V+) on **2 → 4 · 5 · 6** foes within **3 → 5 · 5 · 6** blocks (**4s → 3s · 2.75s · 2.5s** CD) |
| **Leviathan** | Tide | 1,250 | Hits deal **1.5% → 3.8% · 4.5% · 5.5%** of target max HP as magic, capped at **4 → 13 · 16 · 20** (**5s → 4s · 3.75s · 3.5s** CD); Slowness at V+ |
| **Undertow** | Tide | 950 | Melee attackers shoved (`0.6 → 1.0 · 1.1 · 1.2`) + slowed while you gain Dolphin's Grace & Speed **3s → 5s · 5.5s · 6s**; **2.0 → 2.5 · 3.5** magic thorns at V+ (**9s → 7s · 6.5s · 6s** CD) |
| **Springtide** | Tide | 1,400 | When hurt while afflicted or ≤60% HP: purges **1 → 3 · 3 · 4** debuffs (strongest first), heals **1.5 → 5.0 · 6.5 · 8.0 HP** + Regeneration I–III **3s → 5s · 5.5s · 6s** (**15s → 11s · 10s · 9s** CD) |

### Rune Menu (`L`) — Astral Constellation UI (v0.3.0)
Press **L** in-game (rebindable under *Options → Controls → Key Binds → SKYLLA*) to open the full-window
Rune Menu. Narrow windows and GUI scales adapt automatically (compact header, bottom nav bar, stacked
panels) without overlapping controls. Every stat line, price, odd, Ascension cost, and activation rule
reads **server-synced** snapshots (`AbilityTuning` + `S2CSyncEconomyPacket`), never the client's local config.

- **Header & Attunement Sets:** live **◆ Resonance** pill (click to open Nexus Resonance & Ascension
  summary), **Runic Coins** balance, and **Active Runes ▾** — click ▾, right-click Active Runes, or press
  **`P`** for **Attunement Sets** (Save / Apply / Clear Sets 1–3 with live attuned / +added / −removed /
  unavailable hover diffs); **`Ctrl+1` / `Ctrl+2` / `Ctrl+3`** quick-applies a set.
- **Collection — Organic Astral Constellation (default):**
  - **Infinite-feeling canvas (265 nodes):** two-plane parallax eldritch nebula veils, two-layer twinkling
    starfield + foreground star-dust motes, smooth power-of-two LOD grid, twin counter-rotating Nexus rune
    halos with expanding ley-line pulse waves, and orbital rings around the central **Runic Nexus** →
    **12 category sigil hubs** → 3 family spokes × 7 tiers per category grown by deterministic
    `OrganicTreeLayout` relaxation (`TRUNK`, `BRANCH`, `ASCENSION`, and **`CONVERGENCE`** edges linking
    each category's VI triad web & VII polar ring). All **272 atlas slots** (252 runes + unknown + 12
    sigils + 7 chests) draw from a single-bind **576×612** atlas.
  - **Pan & zoom:** drag with left/right/middle mouse (release flings with decaying inertia); **mouse
    wheel** zooms around the cursor (`0.06x`–`2.40x`); `+`/`-`, zoom `%` pill, **Fit** (`F`, or focus the
    selected category), **Center Active**, and `Home` / `0` recentering. Frame-rate-independent exponential
    smoothing plus soft and hard world boundaries (`[-6400, 6400]`) prevent getting lost.
  - **Tier lens (`All Tiers` → `V+` → `VI+` → `VII`):** click the tier-lens button beside Fit/Center Active
    to spotlight Mythical keystones, Relic ascensions, or only Transcendent VII apexes while dimming lower
    tiers; combines with search and category filters and remembers your choice for the session.
  - **Live node states:** active runes glow green with rotating orbital arcs and tapered comet streams along
    their branches; owned runes glow in their accent color; discovered/unowned runes show rarity frames and
    store prices; revealed **Mythical V**, **Relic VI**, and **Transcendent VII** nodes wear rarity-scaled
    spike coronae (static under Reduced Motion); hovered/selected nodes snap luminous targeting reticles
    into place with per-node springs; undiscovered runes stay spoiler-safe `???` silhouettes;
    server-disabled runes are muted.
  - **Search spotlight (`/` or `Ctrl+F`):** matching runes pulse while unrelated branches dim; `Enter`
    cycles matches and centers them. Multi-row wrapping category chips (`All` + 12 categories) filter and
    frame a branch. Undiscovered runes never match hidden names, IDs, or rarities.
  - **Interactive minimap** (bottom-right): shows node states and the camera viewport; click or drag to
    jump anywhere in the constellation.
  - **Keyboard & List accessibility:** **Arrow keys** navigate spatially between nodes, **WASD** pans,
    **Space** toggles activation of an owned rune, **Tab** switches views, `F1`–`F4` jump to a view, and
    the **Tree / List** toggle switches to a sortable list view sharing the same inspector.
- **Unified Scrollable Inspector (Tree & Store):**
  - Docked on wide windows / slide-over on narrow ones. **Runes:** server-tuned stat lines, projectile
    policy, live **surge / cooldown / stack / bank / Berserker stance** readouts, **7-pip lineage track
    (I–VII)**, **Ascension → VI / VII** cost quote & tooltip (Resonance + Coins, balances, keep-prereq note,
    exact blocker reason), discovery hints, price/balance-after/missing-coins, and lore.
  - **Runic Nexus:** profile mastery bars, lifetime coins & Resonance earned/spent, clickable category
    mastery bars. **Categories:** branch description + clickable rune roster.
  - **Actions:** **Activate / Deactivate** owned runes, **Ascend** ready V/VI lineages,
    **Inspect in Store** for undiscovered store runes, direct **Buy / Claim**, and **Center** on the canvas.
- **Rune Store:**
  - Responsive multi-column card grid at **exact server-synced prices** (config + datapack overrides),
    with affordability bars, owned/free/missing-coins states, category chips, and **5 sort modes**
    (Default · Status · Rarity · Name · Price).
- **Rune Chests:**
  - Seven tiers — **Worn** (100, I) · **Runic** (250, I–II) · **Arcane** (550, II–III) · **Exalted**
    (1,000, III–V) · **Mythical** (1,800, IV–V) · **Relic Cache** (3,200, IV–VI) · **Transcendent Vault**
    (7,500, V–VII) — with live effective rune-chance bars at default config (Worn **62.11%** · Runic
    **73.17%** · Arcane **78.84%** · Exalted **95.19%** · Mythical **100%** · Relic **91.55%** ·
    Transcendent **89.51%**, including a **~1.40% VII jackpot**; disabled/unknown runes are excluded from
    the denominator).
  - One server-side roll grants a rune or **0% / 20% / 50% cashback**; owned or superseded lower-tier
    runes refund **50%** on Worn–Mythical, **60%** on Relic Cache, and **65%** on Transcendent Vault.
  - Rune-unlocking opens also grant **3% of chest price as Resonance** (min 1: `+3 / +7 / +16 / +30 / +54 /
    +96 / +225`); pure cashback and duplicate refunds grant none.
  - Scissored, wheel-scrollable exact odds table (showing duplicate refund & `Rune unlock: +N Resonance`)
    plus an animated **reveal celebration** with a one-click **Inspect Rune →** jump onto the constellation.
- **Runic Exchange (Sell):**
  - 9×4 main-inventory + hotbar grid (36 slots; slot mapping `row < 3 ? 9 + row*9 + col : col`) with gold
    sellable pips, darkened unsellable veils, full item tooltips + unit/stack/durability quotes, enlarged
    selected-item preview, and fingerprint-gated cached per-slot quotes & valuation summaries with damped payout roll-up.
  - **Left-click** selects · **Right-click** sells 1 · **Shift+Left-click** sells a stack ·
    **Sell All** sells every eligible stack in one server-validated transaction.
  - **Two-step enchanted Sell All confirmation:** when a server allows selling enchanted items, clicking
    **Sell All** while enchanted stacks are included arms a 4-second confirmation requiring a second
    click (any inventory/payout change disarms it). Enchanted gear is protected by default; blacklisted
    items, containers with contents, and Sealed Rune Tomes cannot be sold; creative/spectator selling is
    blocked unless explicitly enabled.

### In-game Status HUD & Preferences (`⚙`)
Themed status chips render on the HUD with zero per-tick network traffic (cooldowns count down from
event-driven family syncs; surges read exact local potion amplifiers; Tempo stacks & Rewind banks arrive
via packed status syncs; `S2CRuneProcPacket` drives rarity-colored proc flashes):
- **Stacks & Banks:** **Tempo** shows live `×N/max` rhythm stacks (with an idle `×0/max` chip when synced);
  **Rewind** shows its banked hearts (e.g. `4.5♥`) ahead of its cooldown chip so you can see what is ready
  to return after a heavy blow.
- **Surges:** Bloodrush (Speed/Strength), Reaper (Absorption), Tailwind (Speed/Jump), Frenzy (Haste/Speed),
  Tempo (Haste/Speed), Timewarp (Speed), Undertow (Dolphin's Grace/Speed), Phoenix (Absorption/Fire Res),
  Nullveil (Invisibility/Resistance), Springtide (Regeneration) — beacons/stronger external potions are
  never misreported.
- **Cooldowns:** Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy, Wildfire, Phoenix,
  Timewarp, Rewind, Singularity, Nullveil, Eclipse, Leviathan, Undertow, Springtide — live countdowns plus
  optional ready chips (defensive ready chips lead offensive ones; optionally hidden while ready).
- **Stance:** Berserker appears while your health is at/below its rage threshold.
- **Wallet & Details:** optional **◆ Resonance & Runic Coin wallet** pill (`OFF` / `ON_CHANGE` / `ALWAYS`)
  placed rect-accurately on screen; hold **`Left Alt`** (*HUD Details (Hold)*, rebindable) for expanded details.

Open **⚙ Preferences** inside the Rune Menu (saved to `config/skylla-client.toml` with 250 ms coalesced
writes, flushed on close/logout; **Esc** or the menu key closes Preferences first, then the menu). The
popover has **HUD** and **Interface** tabs:
- **HUD tab — live preview & layout:** drag chips inside the split bright-sky / dark-cave preview box to
  reposition (Shift = fine, double-click = reset); presets **Classic / Glass / Minimal / Ascend**;
  `enabled`; `skin` (`ABYSSAL` / `PRISM` / `RELIC`); `procFlashes`; `rarityRims`; `wallet`; `anchor` (`BOTTOM_RIGHT` /
  `BOTTOM_LEFT` / `TOP_LEFT` / `TOP_RIGHT`); `orientation` (`VERTICAL` / `HORIZONTAL`, corner-pinned so
  slot 0 never shifts as chips appear); `scale` (`0.75`–`1.50`, `0.25` steps); `backgroundOpacity`
  (`0`–`100%`, 0% = floating icons/text); `maxChips` (`1`–`16`, extra statuses collapse into a `+N` chip);
  `offsetX` / `offsetY` via ◀ ▶ ▲ ▼ (4px, Shift 16px) + **Reset Pos**; `compact` (24px square icon chips
  with radial sweep); `showTimers` (off = minimal 30px icon+bar chips); `showProgress`; `textShadow`;
  `showReadyCooldowns`; `showSurges`; `showCooldowns`; `showStances`; `hideInDebug` (F3).
- **Interface tab — live menu glass & accessibility:** presets **Solid / Glass / Lite**; `menuOpacity`
  (`35`–`100%` on shell, panels, constellation floor & insets; text/icons stay crisp); `transparentBackdrop`
  (live world under a soft violet tint); `atmosphereFx` (nebulae, Nexus waves, dust/comets, V–VII coronae —
  disable to save GPU frames); `treeVignette`; `reducedMotion`; `rememberCamera`; `treeLabels`; **Reset All**.

### Sealed Rune Tomes (world loot)
**Sealed Rune** tablets (`skylla:sealed_rune`, max stack 16, enchant glint when bound) can appear as bonus
loot in **28 vanilla structure chest tables** across **7 loot rules** via Forge's `SealedRuneLootModifier`
global loot modifier:

| Loot Rule | Chance | Vanilla Tables | Pool (36 families) |
|-----------|-------:|---------------:|--------------------|
| **Village Sanctuaries** *(Temple, Armorer, Toolsmith, Weaponsmith)* | 6% | 4 | I–II (72 runes) |
| **Overworld Dungeons** *(Simple Dungeon, Desert Pyramid, Jungle Temple, Mineshaft, Shipwreck Treasure)* | 8% | 5 | I–II (72 runes) |
| **Nether & Ruined Portals** *(Nether Bridge, 4 Bastion tables, Ruined Portal)* | 10% | 6 | I–IV (114 runes) |
| **Strongholds** *(Library, Crossing, Corridor)* | 10% | 3 | I–III (108 runes) |
| **Overworld Treasure** *(Buried Treasure, Woodland Mansion, Pillager Outpost)* | 12% | 3 | I–III (108 runes) |
| **Ocean Depths** *(Big/Small Underwater Ruin, Shipwreck Map & Supply)* | 12% | 4 | I–III (108 runes) |
| **End & Deep Dark** *(End City Treasure, Ancient City, Ancient City Ice Box)* | 14% | 3 | I, III–V + 2 rare VI (117 runes) |

- **Right-click** (or `/skylla tome decipher`) deciphers an unowned rune into permanent discovery + ownership
  (`DiscoverySource.EXPLORATION`) with enchant/end-rod particles (and keystone Resonance on first V/VI/VII unlock).
- **Already own that tier or higher?** Deciphering salvages it in **one atomic profile sync** for
  **max(25, 35% of effective store price)** Runic Coins **plus tier-scaled Resonance**
  (**4 / 6 / 10 / 16 / 30 / 50 / 90** for I–VII at default 35%).
- Tomes for disabled runes, unbound/corrupt seals, disabled salvage, or a maxed-out Runic Coin balance
  **never consume** the tome. Undiscovered tomes show `Sealed: ???` until deciphered/discovered
  (or `F3+H` advanced tooltips). All **252** bound variants appear in Creative *Tools & Utilities* / Search.

### Other ways to obtain runes (86 discovery rules + fallbacks)
- **Family kill hunts & advancements (base inscription):** every one of the 36 families has a vanilla
  advancement, and 34 families have a themed mob hunt — e.g. Iron Golems (5%) / *Hidden in the Depths* →
  Stoneguard; `#minecraft:raiders` (1.5%) / *Hero of the Village* → Execution; Blazes (2.5%) / *How Did We
  Get Here?* → Bloodrush; Elder Guardians (12%) / *Beaconator* → Aegis; Wardens (25%) / *Totem of Undying* →
  Undying; *Monsters Hunted* → Lifesteal; *Free the End* → Shura. New v0.3.0 inscriptions:
  - **Ember:** Blazes (2%) / *Return to Sender* → Cinderwake · Ghasts (5%) / *Loot Bastion* → Wildfire ·
    Wither (22%) / *Not Quite "Nine" Lives* → Phoenix.
  - **Chronos:** Shulkers (6%) / *Subspace Bubble* → Timewarp · Shulkers (4%) / *Remote Getaway* → Rewind ·
    `#minecraft:raiders` (1.2%) / *Who's the Pillager Now?* → Tempo.
  - **Void:** Shulkers (7%) / *Great View From Up Here* → Singularity · Pillagers (2%) / *Ol' Betsy* →
    Nullveil · Ender Dragon (30%) / *The Next Generation* → Eclipse.
  - **Tide:** Elder Guardians (10%) / *Tactical Fishing* → Leviathan · Drowned (2%) / *Whatever Floats Your
    Goat!* → Undertow · Guardians (2.5%) / *The Healing Power of Friendship!* → Springtide.
- **Mythical V boss keystones (12 rules):** Ender Dragon → Shura V (8%), Undying V (5%), Rewind V (4%) &
  Singularity V (4%) · Wither → Bloodrush V (5%), Phoenix V (4%) & Wildfire V (4%) · Elder Guardian →
  Aegis V (5%), Tempest V (4%) & Leviathan V (4%) · Warden → Colossus V (5%) & Timewarp V (4%).
- **Relic VI boss drops (4 rules):** Ender Dragon → Eclipse VI (2.5%) · Wither → Phoenix VI (2%) · Warden →
  Timewarp VI (2%) · Elder Guardian → Leviathan VI (2%).
- **Tier-aware fallbacks:** undead kills (0.5% default) roll any unowned level-I rune when no undead rule
  targets Lifesteal I; Ender Dragon / Wither / Warden / Elder Guardian kills (4% default) roll unowned
  levels **II–V** weighted **40 / 25 / 20 / 6** (VI–VII excluded so Ascension stays meaningful) when no boss
  rule targets Shura I — never awarding a tier at or below one you already own in that family.
- Full list: `src/main/resources/data/skylla/skylla/discovery/`. **Testing / admin:**
  `/skylla rune unlock skylla:lifesteal [player]`, `/skylla rune discover <rune> [player]`,
  `/skylla rune ascend <rune> [player]`, or `/skylla tome give <rune> [count] [player]` (permission level 2).

Offensive runes and kill discovery **never** trigger on Armor Stands, FakePlayers, scoreboard teammates,
or your own tamed/owned pets; allied/pet hits never burn Aegis cooldown or get reduced by Stoneguard;
secondary rune damage is recursion-guarded so Thorns/Undertow users can never ping-pong infinitely.

### Commands
- `/skylla profile` — Runic Coin & Resonance balance and collection summary
- `/skylla rune list` · `/skylla rune info <rune>` · `/skylla rune activate|deactivate|toggle <rune>`
- `/skylla rune buy <rune>` — purchase a rune from the Rune Store
- `/skylla rune ascend <rune> [player]` — ascend an owned V→VI or VI→VII lineage (`[player]`: OP level 2)
- `/skylla loadout save|apply|clear <slot 1..3>` — manage Attunement Sets
- `/skylla resonance get [player]` — check Resonance (`give|take|set <amount> [player]` require OP level 2)
- `/skylla rune unlock|discover|revoke <rune> [player]` — admin progression controls (OP level 2)
- `/skylla chest list` · `/skylla chest open <tier>` — inspect tiers or open a Rune Chest
- `/skylla tome decipher` — decipher/salvage the Sealed Rune held in your main hand
- `/skylla tome give <rune> [count] [player]` — give bound Sealed Runes (OP level 2; drops overflow safely)
- `/skylla sell hand` · `/skylla sell all` — sell held stack or all sellable items (main 36 inventory slots)
- `/skylla value` — inspect held item's base value, per-item payout, stack payout, or rejection reason
- `/skylla coins get` — check balance (`give|take|set` require permission level 2)

## Configuration

Gameplay values live in `skylla-server.toml` (under `config/` for defaults and
`world/serverconfig/skylla-server.toml` per world). As a Forge `SERVER` config, values are owned by the
server and synced to clients automatically.

- `runes`: `requireActivation`, `autoActivateOnUnlock`, `maxActiveRunes` (`-1` = unlimited),
  `showAbilityEffects`, `announceUnlocks`, `maxTotalDamageReductionPercent` (`80.0`, range `50`–`90`)
- `ascension`: `enabled` (`true`), `relicResonanceBase` (`40`), `transcendentResonanceBase` (`120`),
  `familyPriceDivisor` (`100`), `coinPercentOfPrereq` (`35`, rounded up to 25), `minCoins` (`1500`),
  `chestResonancePercent` (`3`, min 1 on rune unlock; `0` disables chest Resonance)
- `families.<family>` (all **36 families**: `lifesteal`, `renewal`, `reaper`, `shura`, `soulbolt`, `undying`,
  `execution`, `bloodrush`, `berserker`, `stoneguard`, `aegis`, `thorns`, `tempest`, `frostbite`, `sunder`,
  `venom`, `wither`, `blight`, `deadeye`, `frenzy`, `tailwind`, `opener`, `spellblade`, `colossus`,
  `cinderwake`, `wildfire`, `phoenix`, `timewarp`, `rewind`, `tempo`, `singularity`, `nullveil`, `eclipse`,
  `leviathan`, `undertow`, `springtide`):
  - `enabled` (`true`), `powerMultiplier` (`1.0`, range `0.0`–`10.0`; scales primary effect across I–VII),
    `cooldownMultiplier` (`1.0`, range `0.1`–`10.0`), `allowProjectiles` (per-mechanic default; Deadeye
    always requires projectiles, Tempo melee by default). Single-rune caps are preserved: Stoneguard ≤60%,
    Aegis ≤85%.
- `economy`: `startingRunicCoins` (`100`), `storeEnabled` (`true`), `chestsEnabled` (`true`),
  `runePriceOverrides` (list of `"namespace:rune=coins"`, e.g. `"skylla:lifesteal_4=6000"`; datapack
  `store_price` overrides take priority)
- `economy.selling`:
  - `enabled` (`true`), `payoutMultiplier` (`1.0`, `0.0`–`100.0`)
  - `allowEnchantedItems` (`false`), `allowDamagedItems` (`true`), `scaleByDurability` (`true`)
  - `allowCreativeSelling` (`false`)
  - `blacklist`: item IDs or `#namespace:tag` entries that can never be sold
  - `itemValueOverrides`: `"namespace:item=coins"` or `"#namespace:tag=coins"` entries
    (exact item > tag > datapack > built-in defaults; `=0` makes an item unsellable without blacklisting)
- `discovery`: `entityKillDiscoveryEnabled` (`true`), `advancementDiscoveryEnabled` (`true`),
  fallback drop chances (`lifestealKillChancePercent` `0.5` for level-I undead fallback;
  `shuraKillChancePercent` `4.0` for level II–V boss fallback)
- `discovery.tomes`:
  - `worldLootEnabled` (`true`)
  - `globalChanceMultiplier` (`1.0`, range `0.0`–`5.0`; `0.0` disables world tome drops)
  - `allowDuplicateSalvage` (`true`)
  - `salvagePercentOfStorePrice` (`35`, range `0`–`100`; drives both coin salvage & tier-based Resonance salvage)
  - `minimumSalvageCoins` (`25`, range `0`–`1,000,000,000`)

All numeric values are range-validated by Forge and defensively clamped at read time (including NaN
protection) so invalid edits cannot corrupt balances or crash gameplay. Live edits to
`world/serverconfig/skylla-server.toml` (both `Loading` and `Reloading`) re-sync economy/tuning and ability
status to all online players and immediately re-normalize active rune loadouts if `maxActiveRunes` shrinks.

Client-only HUD & UI preferences live in `config/skylla-client.toml` (`[hud]`: `enabled`, `anchor`,
`orientation`, `scale`, `compact`, `skin`, `procFlashes`, `rarityRims`, `wallet`, `backgroundOpacity`,
`textShadow`, `showTimers`, `showProgress`, `maxChips` `1`–`16`, `showReadyCooldowns`, `showSurges`,
`showCooldowns`, `showStances`, `hideInDebug`, `offsetX`, `offsetY`; `[ui]`: `menuOpacity`,
`transparentBackdrop`, `atmosphereFx`, `treeVignette`, `reducedMotion`, `rememberCamera`, `treeLabels`)
and can be edited live via the Rune Menu's tabbed **⚙ Preferences** popover (older TOML files upgrade in
place with new keys defaulted). Clients never read `SkyllaConfig`: all displayed stats/odds/ascension
quotes come from synced `AbilityTuning` / `S2CSyncEconomyPacket` / `S2CSyncProfilePacket` (with pure
`RuneCatalog` defaults before login sync).

## Datapack Extensibility

### Rune metadata & skill-tree overrides — `data/<namespace>/skylla/runes/<rune>.json`
```json
{
  "enabled": true,
  "store_purchasable": true,
  "store_price": 750,
  "discovery_hint": "rune.skylla.lifesteal.hint",
  "skill_tree": {
    "x": -320,
    "y": -260,
    "parents": ["skylla:tree/category/vitality", "skylla:stoneguard"]
  }
}
```
- Optional `skill_tree` (or flat `tree_x` / `tree_y` / `tree_parents`) customizes constellation placement
  and prerequisite edges. Coordinates clamp to `[-6400, 6400]`; up to 8 unique parents are kept;
  self-loops, unknown parents, and cycles are repaired deterministically client-side.
- Overrides sync to clients through `S2CSyncEconomyPacket` (protocol `8`) on join/reload. Tree edges are
  **visual only** — ownership and activation remain governed by normal progression.

### Item sale values — `data/<namespace>/skylla/sell_values/<file>.json`
```json
{
  "values": {
    "minecraft:diamond": 40,
    "#minecraft:logs": 2,
    "minecraft:cobblestone": 0
  },
  "blacklist": ["minecraft:spawner", "#minecraft:beds"]
}
```

### Rune Chest tiers — `data/<namespace>/skylla/chests/<tier>.json`
```json
{
  "enabled": true,
  "price": 550,
  "color": "#A97BFF",
  "runes": {
    "skylla:stoneguard_2": 12,
    "skylla:execution_2": 15,
    "skylla:lifesteal_3": 10,
    "skylla:bloodrush_3": 12,
    "skylla:aegis_3": 3
  },
  "cashback_weights": {
    "0": 12,
    "20": 16,
    "50": 12
  },
  "duplicate_cashback_percent": 50
}
```
Weights are relative (percentages = weight / total). Built-in tiers live at `skylla:worn` (100),
`skylla:runic` (250), `skylla:arcane` (550), `skylla:exalted` (1000), `skylla:mythical` (1800),
`skylla:relic` (3200, 60% dup refund), and `skylla:transcendent` (7500, 65% dup refund).
Rune-unlocking opens also grant `[ascension].chestResonancePercent` Resonance.
Chest icons resolve to `assets/<namespace>/textures/gui/chests/<tier>.png` (falls back to the unknown
medallion if a custom tier has no texture). Name/description keys are `chest.<namespace>.<tier>` and
`chest.<namespace>.<tier>.desc`.

### Discovery rules — `data/<namespace>/skylla/discovery/<rule>.json`
```json
{
  "source": "entity_kill",
  "rune": "skylla:lifesteal",
  "entities": ["minecraft:drowned", "minecraft:husk"],
  "entity_tag": "minecraft:raiders",
  "chance_percent": 5.0
}
```
```json
{
  "source": "advancement",
  "rune": "skylla:shura",
  "advancement": "minecraft:nether/kill_wither"
}
```
Rules are evaluated deterministically in `(source, id)` order: at most one datapack roll per rune per
kill, superseded tiers (`ownsEqualOrHigherTier`) are skipped so kills/advancements never regress your
collection, and fallback undead/boss kill pools exclude any rune targeted by installed datapack rules.

### Sealed Rune world-loot rules — `data/<namespace>/skylla/loot/<rule>.json`
```json
{
  "enabled": true,
  "loot_tables": ["minecraft:chests/simple_dungeon"],
  "loot_table_prefix": "minecraft:chests/village/",
  "chance_percent": 8.0,
  "min_count": 1,
  "max_count": 1,
  "runes": {
    "skylla:stoneguard": 40,
    "skylla:execution_2": 35,
    "skylla:lifesteal": 25
  }
}
```
- `count: N` is shorthand for `min_count = max_count = N` (`1..16`).
- `loot_table` (single string) or `loot_tables` (array) and/or `loot_table_prefix` select tables.
- Matching rules are checked in sorted rule-ID order and roll at most one tome stack per generated chest,
  using the `LootContext` `RandomSource` (world-seed deterministic) and skipping disabled/unknown runes.
- Further conditions (e.g. `LootTableIdCondition`) can be added in
  `data/skylla/loot_modifiers/sealed_rune.json`.

## Building, Testing & Releasing

Requires JDK 17 and internet access to Gradle, Forge Maven, and Mojang servers:

```bash
python3 tools/check_static.py  # JSON/PNG/atlas/package/import/client-leak/client-config-desync, lang args, item/chest/loot/GLM assets
./gradlew build                # compiles & reobfuscates build/libs/skylla-0.3.0-forge-1.20.1.jar
./gradlew runGameTestServer    # boots a headless Forge dedicated server and runs 84 SkyllaGameTests
./gradlew runClient            # launches a dev client
./gradlew runServer            # launches a dev dedicated server (accept EULA in run/server)
```

- **CI** (`.github/workflows/build.yml`) runs static checks, `build`, and `runGameTestServer` on every push
  and pull request, uploading the built jar as an artifact.
- **Releases** (`.github/workflows/release.yml`) trigger on `v*` tags (or manual dispatch), re-run static
  checks + build + GameTests, verify `mod_version`, release notes, and internal jar contents (manifest,
  `mods.toml`, lang JSON, icons, rune atlas PNG/index UV bounds, tree sprites, core classes), and attach `skylla-<version>-forge-1.20.1.jar` plus its
  SHA-256 checksum **and a giant 3200×1800 version-authentic constellation poster**
  (`skylla-v<version>-constellation.png`, embedded at the top of the release notes) to the GitHub Release.
- **Release constellation posters** (`tools/render_release_trees.py`, `tools/sync_release_art.py`): each poster
  reads that tag's actual Java rune/category catalog and datapack chest odds via `git show`, ports
  `SkillTreeGraph` + `SkillTreeEdge` + `OrganicTreeLayout` (120-step relaxation for v0.3.0, 72-step for earlier eras), and composites that tag's own pixel-art
  sprites with era-specific framing. Re-render with `pip install Pillow numpy` then
  `python3 tools/render_release_trees.py --tags v0.3.0` (OFL Cinzel/Inter fonts bundled in `tools/fonts/`);
  backfill or republish existing releases via the **Release Constellation Art** workflow
  (`.github/workflows/release-art-backfill.yml`).

- **Store publishing** ([`store/`](store), `tools/sync_release_platforms.py`): `releases/<tag>/release-notes.md`
  is the single source of truth. One sync derives the CurseForge and Modrinth paste-in changelogs, a frozen
  copy of the GitHub body, upload sheets with every compatibility dropdown, and a styled local preview at
  [`store/preview/index.html`](store/preview/index.html). Run
  `python3 tools/sync_release_platforms.py --all` after editing a changelog (the Release workflow fails on stale
  store copy). See [`docs/RELEASING.md`](docs/RELEASING.md) for the end-to-end checklist.

See [`docs/DEVLOG.md`](docs/DEVLOG.md) for the development log and architectural decisions.

## License

Apache License 2.0 — see [`LICENSE`](LICENSE).
