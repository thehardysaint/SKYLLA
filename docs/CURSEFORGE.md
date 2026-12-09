![SKYLLA](https://raw.githubusercontent.com/thehardysaint/SKYLLA/main/src/main/resources/skylla_logo.png)

# SKYLLA — Rune Collection & Ability System

> *Discover. Collect. Empower. Transcend.*

**Minecraft `1.20.1` · Forge `47.x` (any 1.20.1 build) · Java `17` · Required on Client & Server · No Library Dependencies**

Hunt bosses, earn advancements, open Rune Chests, and build a permanent arsenal of **252 collectible runes across 12 categories and 7 tiers (I–VII)** that bend combat in your favor — without cluttering your hotbar or adding a dozen new keybinds. **v0.3.0 — Constellation Ascension** adds four new categories, **Relic VI** & **Transcendent VII** rarities, **Resonance & Ascension**, and **three Attunement Sets**.

**SKYLLA** is a vanilla-friendly rune collection, ability, and progression mod built for singleplayer worlds, SMPs, and modpacks. Every rune you decipher is saved to your player profile forever. Mix chain lightning, lethal-blow saves, armor-piercing spellblades, kill-streak momentum, burning Cinderwake chains, Tempo combo stacks, Rewind heavy-blow refunds, Singularity pulls, and heavy-hit barriers — all controlled from one clean interface: press **`L`** (sets on **`P`** / **`Ctrl+1–3`**).

![SKYLLA v0.3.0 — 265-Node Organic Constellation](https://github.com/thehardysaint/SKYLLA/releases/download/v0.3.0/skylla-v0.3.0-constellation.png)

<!-- SCREENSHOT SLOT: Optionally replace with an uploaded CurseForge screenshot of the v0.3.0 265-node Organic Constellation Skill Tree (L). -->

---

## ✨ Features at a Glance

- **252 Runes — 12 Categories × 3 Families × 7 Tiers (I–VII):** Vitality, Soul, Fury, Bulwark, Storm, Venom, Gale, Astral, plus new **Ember**, **Chronos**, **Void**, and **Tide** — spanning **Uncommon (I) → Rare (II) → Epic (III) → Legendary (IV) → Mythical (V) → Relic (VI) → Transcendent (VII)**.
- **◆ Resonance & Server-Atomic Ascension (v0.3.0):** earn Resonance from first-time **V (+10) / VI (+25) / VII (+60)** keystone unlocks, duplicate tome salvage, and rune-unlocking chest opens — then **Ascend V→VI Relic** and **VI→VII Transcendent** with Resonance + Runic Coins right from the Inspector or `/skylla rune ascend`. Your previous tier is kept, costs and blockers are quoted live, and every spend is validated atomically on the server.
- **Attunement Sets (v0.3.0):** save up to **3 loadout presets** from the header Active Runes ▾ menu or **`P`**, quick-apply with **`Ctrl+1` / `Ctrl+2` / `Ctrl+3`** or `/skylla loadout apply <1..3>`, and hover for a live diff of what will attune, swap out, or is currently unavailable. Applies always re-check ownership, enabled state, one-per-family, and the server's active cap.
- **Family Lineage & Downgrade Protection:** levels I–IV are purchasable in the Store; **V–VII are earned** through discovery, chests, tomes, and Ascension. One active rune per family (upgrading swaps in place), shared family cooldowns, and full downgrade protection — owning a higher tier blocks lower-tier Store buys, salvages lower-tier tomes for coins + Resonance, converts lower-tier chest rolls to cashback, and skips superseded tiers in discovery fallbacks. Unlocking tier `N` reveals tier `N+1` on your tree.
- **🌌 265-Node Organic Constellation Skill Tree (`L`):** 1 Runic Nexus + 12 category sigil hubs + 252 runes grown by deterministic force relaxation, with VI triad webs, VII polar rings, and **Convergence** ley lines; native-refresh-rate drag & inertia panning, cursor-anchored zoom (`0.06x`–`2.40x`), an **`All Tiers → V+ → VI+ → VII` tier lens**, V/VI/VII spike coronae, comet-lit prerequisite paths, search spotlighting, multi-row category chips, an interactive minimap, and a one-click accessible List view.
- **⚡ Batched Renderer & 272-Slot Single-Bind Atlas:** all 252 rune icons (with 121 legacy icons preserved pixel-for-pixel), 12 category sigils, 7 chest tiers, and the unknown medallion live in one 576×612 atlas, drawn with stall-safe springs, sub-tick HUD cooldowns, pose-exact balanced scissor scopes, and memoized client & server caches.
- **📊 Live Ability HUD with Stacks, Banks & Proc Pulses (v0.3.0):** up to **16 chips** (`+N` overflow) with **Abyssal / Prism / Relic** skins, rarity rims, event-driven **proc flashes** (zero per-tick network polling), **Tempo `×N/max`** stack chips, **Rewind `♥` bank** gauges, surges, cooldowns, and the **Berserker** stance — vertical or horizontal in any corner, `0.75x`–`1.50x` scale, **0%–100% opacity**, hold **`Left Alt`** for details, optional **Resonance & Coin wallet pill**, F3 auto-hide, and drag-to-position preview.
- **Glass Rune Menu:** adjustable **35%–100% panel opacity**, optional **Live World Backdrop**, **Constellation FX / Vignette** & **Reduced Motion** toggles, a live **◆ Resonance** header pill, and one-click **Classic / Glass / Minimal / Ascend** HUD and **Solid / Glass / Lite** UI presets.
- **Multiple Ways to Progress:** earn Runic Coins by selling loot, buy runes directly, test your luck on **7 chest tiers** (including the **Relic Cache** and **Transcendent Vault** with its ~1.4% VII jackpot), or complete **86 combat hunts, boss keystone drops & vanilla advancements** (plus tier-aware undead and boss fallbacks).
- **Spoiler-Safe Discovery:** locked runes appear as mysterious `???` silhouettes with hints so you always have a lead on your next unlock.
- **Multiplayer & SMP Safe:** per-player persistent profiles survive death and relogging; every purchase, chest roll, tome decipher, ascension, preset apply, activation, cooldown, and sale is validated on the server. Pets, teammates, FakePlayers, and Armor Stands cannot be farmed.
- **Modpack-Ready & Datapack-Driven:** scale every family's power/cooldowns across I–VII, tune Ascension & Resonance costs, toggle families, override store prices, add chest pools, inject Sealed Runes into any loot table, rewire constellation layouts, and price items via configs and datapacks.
- **Zero Bloat:** no new ores, no custom chunk generation, no required library mods, and automatic in-place upgrades from v0.2.x profiles (schema `2` → `3`), tomes, and configs.

---

## 🔮 The Rune Roster (36 Families × 7 Tiers = 252 Runes)

All values below are **defaults** (`Tier I → V · VI · VII`) and can be scaled per family in `skylla-server.toml`.

| Category | Family | Base Price (I) | Effect (Tier I → V · VI · VII) |
| :--- | :--- | ---: | :--- |
| **Vitality** | **Lifesteal** | 500 | Restores **0.5 → 5.0 · 6.5 · 8.5 HP** on every successful hit. |
| **Vitality** | **Renewal** | 650 | Out-of-combat pulses heal **0.5 → 2.0 · 2.5 · 3.5 HP** every **8s → 4s · 3.5s · 3s** (pauses after taking damage). |
| **Vitality** | **Reaper** | 900 | Kills grant stacking Absorption **+2 → +8 · +10 · +12 HP** up to **6 → 16 · 20 · 24 HP** for **6s → 15s · 17s · 20s**. |
| **Soul** | **Shura** | 1,500 | On a valid kill: **4% → 2% · 2.6% · 3.5%** chance to heal **20% → 100%** of max HP. |
| **Soul** | **Soulbolt** | 1,400 | Hits unleash **3 → 14 · 18 · 24** bonus magic damage (**9s → 5s · 4.5s · 4s** cooldown). |
| **Soul** | **Undying** | 2,200 | Negates a lethal hit, restores **2 → 12 · 15 · 18 HP**, and grants Resistance II–IV (**5min → 3min · 2m50s · 2m40s** cooldown). |
| **Fury** | **Execution** | 800 | **+15% → +70% · +85% · +105%** damage to targets at/below **25% → 45% · 45% · 50%** HP *(melee by default)*. |
| **Fury** | **Bloodrush** | 1,200 | Kills grant Speed I–IV + Strength I–III for **3s → 8s · 9s · 11s** *(never downgrades stronger buffs)*. |
| **Fury** | **Berserker** | 1,100 | While at/below **30% → 50% · 55% · 60%** HP: **+12% → +60% · +75% · +90%** damage. |
| **Bulwark** | **Stoneguard** | 600 | Passively reduces damage from living attackers by **6% → 24% · 27% · 30%** *(combined rune DR cap 80%)*. |
| **Bulwark** | **Aegis** | 2,200 | Absorbs **30% → 75% · 78% · 82%** of a hit **≥30% → ≥20% · ≥20% · ≥18%** of max HP (**26s → 14s · 13s · 12s** cooldown). |
| **Bulwark** | **Thorns** | 1,000 | Direct melee attackers take **15% → 55% · 65% · 80%** of the hit (capped at **4 → 16 · 20 · 26 HP**). |
| **Storm** | **Tempest** | 1,300 | Chains **2 → 8 · 10 · 13** magic damage to **4 → 6 · 7 · 8** hostiles within **4 → 6 · 6 · 7** blocks (**6s → 4s · 3.5s · 3s** cooldown). |
| **Storm** | **Frostbite** | 950 | **1 → 4 · 5 · 6.5** magic damage + Slowness I–IV (+ Weakness I at IV–V, II at VI–VII) for **2s → 6s · 7s · 8s**. |
| **Storm** | **Sunder** | 1,250 | Shockwave deals **2 → 8 · 10 · 13** magic + knockback within **3 → 5 · 5 · 6** blocks (**5s → 3s · 2.75s · 2.5s** cooldown). |
| **Venom** | **Venom** | 850 | Poison I–IV on living targets (**3s → 8s · 9s · 10s**); deals **2 → 8 · 10 · 13** bonus magic to undead instead. |
| **Venom** | **Wither** | 1,350 | When hit, inflicts Wither I–IV on the attacker for **3s → 7s · 8s · 9s** (**8s → 4s · 3.75s · 3.5s** cooldown). |
| **Venom** | **Blight** | 750 | Inflicts Weakness I–III for **3s → 8s · 9s · 11s** (+ Glowing at III–VII). |
| **Gale** | **Deadeye** | 900 | **+15% → +70% · +85% · +105%** projectile damage (+ Glowing **2s → 4s · 5s · 6s** at III–VII; projectiles only). |
| **Gale** | **Frenzy** | 1,000 | Combo hits grant Haste I–IV (+ Speed I at V–VI, II at VII) for **3s → 8s · 9s · 11s** (**4s → 2s · 1.75s · 1.5s** cooldown). |
| **Gale** | **Tailwind** | 800 | When hit, gain Speed I–V + Jump I–III for **3s → 8s · 9s · 10s** + shove attacker (**10s → 6s · 5.5s · 5s** cooldown). |
| **Astral** | **Opener** | 950 | **+20% → +90% · +110% · +135%** damage to targets at/above **80% → 95% · 92% · 90%** HP (+ Glowing at III–VII). |
| **Astral** | **Spellblade** | 1,150 | Armor-piercing magic `max(1 → 4 · 5 · 6.5, targetArmor × 12% → 50% · 60% · 75%)`. |
| **Astral** | **Colossus** | 1,600 | Passive **+2 → +10 · +14 · +18 max HP** (+ **15% → 40% · 50% · 60%** knockback resistance at III–VII). |
| **Ember** | **Cinderwake** | 1,000 | Hits deal **1.5 → 5.5 · 7.0 · 9.0** bonus magic + ignite for at least **3s → 5s · 6s · 7s**; burning foes take **+1.0 → +4.0 · +5.0 · +6.5** extra magic. |
| **Ember** | **Wildfire** | 1,350 | Hitting a burning foe splashes **2.0 → 7.0 · 9.0 · 11.5** magic + fire onto **2 → 4 · 5 · 6** nearby foes within **3 → 5 · 5 · 6** blocks, plus **1.0 → 3.5 · 4.5 · 6.0** extra on the primary target (**6s → 4s · 3.5s · 3s** CD). |
| **Ember** | **Phoenix** | 2,000 | When a blow would leave you at/below **30% → 38% · 40% · 40%** HP: quenches fire, grants **3 → 10 · 12 · 16** Absorption HP + Fire Resistance for **5s → 7s · 8s · 9s**, and ignites your attacker at V+ (**45s → 33s · 30s · 27s** CD). |
| **Chronos** | **Timewarp** | 1,100 | When hurt, slows (Slowness II–IV) and weakens (III+) the attacker while granting you Speed I–III for **3s → 5s · 5.5s · 6s** (**9s → 7s · 6.5s · 6s** CD). |
| **Chronos** | **Rewind** | 1,500 | Heavy hits (**≥35% → ≥55% · ≥60% · ≥65%** max HP) refund **8% → 18% · 22% · 26%** of the blow **1.5s** later (up to **50%** max HP; **12s → 8s · 7.25s · 6.5s** CD), with a live `♥` bank chip. |
| **Chronos** | **Tempo** | 1,050 | Melee chains build up to **3 → 5 · 5 · 6 stacks** (**4s → 5.5s · 6s · 6.5s** window) for **+0.6% → +1.6% · +2.0% · +2.5%** damage per stack; Haste at V+, Speed at VII. |
| **Void** | **Singularity** | 1,450 | Hits drag up to **2 → 5 · 6 · 7** nearby foes within **4 → 6 · 6 · 7** blocks of your target inward for **2.0 → 7.0 · 9.0 · 11.5** magic + brief Slowness (**7s → 5s · 4.5s · 4s** CD). |
| **Void** | **Nullveil** | 1,300 | Blunts arrows, tridents & indirect magic by **20% → 40% · 45% · 50%**, granting Invisibility (+ Resistance & shooter Darkness at V+) for **3s → 5s · 5.5s · 6s** (**10s → 8s · 7.5s · 7s** CD). |
| **Void** | **Eclipse** | 1,700 | Kills detonate **2.5 → 7.5 · 9.5 · 12.0** magic + Darkness (+ Blindness at V+) onto **2 → 4 · 5 · 6** foes within **3 → 5 · 5 · 6** blocks (**4s → 3s · 2.75s · 2.5s** CD). |
| **Tide** | **Leviathan** | 1,250 | Hits deal **1.5% → 3.8% · 4.5% · 5.5%** of target max HP as magic, capped at **4 → 13 · 16 · 20** damage (**5s → 4s · 3.75s · 3.5s** CD); Slowness at V+. |
| **Tide** | **Undertow** | 950 | Melee attackers are shoved back and slowed while you gain Dolphin's Grace + Speed for **3s → 5s · 5.5s · 6s**; V+ adds **2.0 → 2.5 · 3.5** magic thorns (**9s → 7s · 6.5s · 6s** CD). |
| **Tide** | **Springtide** | 1,400 | When hurt while afflicted or ≤60% HP: purges up to **1 → 3 · 3 · 4** debuffs (strongest first), heals **1.5 → 5.0 · 6.5 · 8.0 HP**, and grants Regeneration I–III for **3s → 5s · 5.5s · 6s** (**15s → 11s · 10s · 9s** CD). |

### ◆ Earning Resonance & Ascending (v0.3.0)
- **Earn Resonance:** first-time unlocks of **Mythical V (+10)**, **Relic VI (+25)**, and **Transcendent VII (+60)** (once per rune per profile, whichever way you unlock it); salvaging duplicate or superseded tomes (**4 / 6 / 10 / 16 / 30 / 50 / 90 Res** for I–VII alongside normal coin salvage); and opening Rune Chests **when a rune unlocks** (3% of chest price, min 1 — pure cashback and duplicate refunds give none).
- **Ascend V→VI Relic & VI→VII Transcendent:** own the prerequisite tier and pay **Resonance** (`40 + basePrice/100` for VI; `120 + basePrice/100` for VII) plus **Runic Coins** (`max(1500, 35% of prerequisite reference price rounded up to 25)`) by default. Click **Ascend** in the rune Inspector or run `/skylla rune ascend <rune>` — both spend both currencies in one server-validated step and **keep your previous tier**.

**Buildcrafting synergies:**
- **The Juggernaut:** *Aegis* absorbs heavy boss blows first, *Stoneguard* shaves the remainder (capped at 80% combined reduction), *Rewind* refunds heavy hits that get through, *Springtide* cleanses debuffs, and *Undying* catches anything that would still kill you.
- **The Pyre Dancer:** *Cinderwake* kindles targets and hits burning foes harder, *Wildfire* bursts that flame across packs, and *Phoenix* wraps you in fire-warded absorption when a counterattack lands low.
- **The Stormcaller:** *Opener* bursts full-health packs, *Singularity* pulls stragglers together, *Tempest* chains lightning through the crowd, *Frostbite* locks down survivors, and *Execution* finishes low-HP targets.
- **The Chronomancer:** *Tempo* rewards steady melee rhythm with stacking damage and Haste, *Timewarp* turns enemy hits against their tempo, and *Rewind* gives back a share of heavy blows.
- **The Snowballer:** *Execution* + *Berserker* accelerate takedowns, fueling *Bloodrush* Speed/Strength, *Reaper* absorption shields, *Eclipse* void detonations, and *Shura* heal resets.
- **The Leviathan Ranger:** *Colossus* bonus HP + *Leviathan* max-HP-scaling bites against bosses + *Deadeye* marked shots + *Spellblade* armor-piercing bursts + *Nullveil* & *Undertow* protection against return fire and divers.

---

## 🖥️ The Astral Rune Menu (`L`)

Press **`L`** in-game *(rebindable under Options → Controls → Key Binds → SKYLLA)*. The menu scales cleanly from tiny windows to 4K GUI scales, and every number shown is synced from the server.

### 🌌 Constellation Skill Tree (Collection)
- **Explore your build like a living star chart:** the central **Runic Nexus** branches into **12 category sigil hubs** and **36 family lineages × 7 tiers** (`265` nodes total), organically relaxed into curved `TRUNK` / `BRANCH` / `ASCENSION` paths plus `CONVERGENCE` webs linking each branch's Relic VI triad and Transcendent VII apex.
- **Fluid navigation:** drag with any mouse button to pan (with inertia), scroll to zoom around your cursor (`0.06x`–`2.40x`), click the **minimap** to jump across the tree, or press **Fit** (`F`, focuses the active category filter) / **Center Active** to reorient.
- **Tier lens:** click **`All Tiers` → `V+` → `VI+` → `VII`** beside Fit to spotlight keystones and ascended lineages while dimming lower rings.
- **Live states at a glance:** active runes pulse green with tapered comet streams along their prerequisite chain; owned runes glow in their accent color; revealed Mythical V, Relic VI, and Transcendent VII nodes wear rarity-scaled spike coronae; hovered/selected nodes snap luminous targeting reticles into place; discovered runes show store prices; undiscovered runes stay spoiler-safe `???` silhouettes.
- **Search spotlight (`/` or `Ctrl+F`):** matching runes light up while unrelated branches dim; press **Enter** to cycle through matches. Multi-row category chips frame any of the 12 branches instantly.
- **Keyboard & List accessibility:** Arrow keys hop between nodes, WASD pans, Space activates/deactivates, Tab switches views (`F1`–`F4` jump directly), and the **Tree / List** toggle swaps to a sortable list. A **Reduced Motion** toggle disables inertia and animated particles/coronae.

### 🔎 Scrollable Inspector
- Click any rune, category sigil, or the Runic Nexus to open the **docked inspector** (overlay sheet on small windows).
- Read full server-synced ability stats, projectile rules, live **surge / cooldown / Tempo stack / Rewind bank / Berserker stance** bars, a **7-pip I–VII lineage track**, **Ascension → VI / VII quotes** (Resonance + Coins, balances, and exact blocker), discovery hints, prices, and lore — all scrollable so nothing ever clips.
- **Activate / Deactivate** owned runes, **Ascend** ready V/VI lineages, **Center** a node, inspect undiscovered store runes safely in the Store, or buy directly. Click the header **◆ Resonance** pill or the Nexus for lifetime Resonance earned/spent.

### 🎛️ Attunement Sets (`P` · `Ctrl+1`–`Ctrl+3`)
- Open from the header **Active Runes ▾** button (or right-click Active Runes, or press **`P`**) to **Save**, **Apply**, or **Clear** Sets **1–3**; **`Ctrl+1`–`Ctrl+3`** quick-applies a set.
- Hovering a saved set previews exactly which runes will attune (highest owned/enabled tier per family within the server active cap), which swap in/out, and which saved entries are currently unowned or disabled.

### ⚙️ In-Menu Preferences
Click **⚙** to open the tabbed **HUD / Interface** preferences sheet:
- **HUD tab:** drag chips directly in the **live preview** (bright sky on the left, dark cave on the right; double-click to reset), pick **Classic / Glass / Minimal / Ascend** presets and **Abyssal / Prism / Relic** skins, choose any of **4 corners** and **Vertical / Horizontal** flow, scale `0.75x`–`1.50x`, set **HUD Opacity `0%–100%`** (0% = floating icons & text), set **Max Chips `1–16`** (`+N` overflow chip for extras), toggle **Proc Flashes**, **Rarity Rims**, and the **Wallet Pill** (`Off / On Change / Always`), nudge by 4 px (Shift: 16 px), and toggle **Compact Mode**, **Timer Text**, **Progress Bars**, **Text Shadow**, **Ready Cooldowns**, **Surges**, **Cooldowns**, **Rage Stance**, and **Hide in F3 Debug**.
- **Interface tab:** pick **Solid / Glass / Lite** presets, adjust **Panel Opacity `35%–100%`**, toggle **Live World Backdrop**, **Constellation FX**, **Canvas Vignette**, **Reduced Motion**, **Remember Tree Camera**, and **Node Labels**, or **Reset All**.

Changes preview live and save automatically (coalesced) to `skylla-client.toml`. Pressing your menu key again (default **L**, fully respected if rebound) closes Preferences first, then the menu.

### 🏪 Rune Store
- Buy levels **I–IV** of all 36 families (**144 runes**) directly with Runic Coins at **exact server-synced prices** (base price × `1 / 2.2 / 4.5 / 9`, plus any config or datapack overrides).
- Clearly shows missing coins and your projected balance before you commit; lower tiers of families you already outrank are marked superseded and protected from accidental purchase.

### 🎁 Rune Chests
Feeling lucky? Spend coins on one of **seven** chest tiers. Each server-side roll awards **either a rune or a cashback band** (0%, 20%, or 50% of the chest price):

| Chest Tier | Price | Pool Tiers | Rune Chance | Cashback Chance | Dup Refund | Resonance on Rune Unlock |
| :--- | ---: | :---: | ---: | ---: | ---: | ---: |
| **Worn Chest** | 100 | I | 62.11% | 37.89% | 50% | +3 |
| **Runic Chest** | 250 | I–II | 73.17% | 26.83% | 50% | +7 |
| **Arcane Chest** | 550 | II–III | 78.84% | 21.16% | 50% | +16 |
| **Exalted Chest** | 1,000 | III–V | 95.19% | 4.81% | 50% | +30 |
| **Mythical Chest** | 1,800 | IV–V | **100%** | 0% | 50% | +54 |
| **Relic Cache** | 3,200 | IV–VI | **91.55%** | 8.45% | **60%** | **+96** |
| **Transcendent Vault** | 7,500 | V–VII | **89.51%** | 10.49% | **65%** | **+225** |

- **Endgame chests:** **Relic Cache** weights Mythical V heavily with a **15.49% Relic VI** roll share; **Transcendent Vault** rolls only V–VII runes with a **~1.40% combined Transcendent VII jackpot**.
- **Duplicate & downgrade protection:** rolling a rune you already own — **or a lower tier of a family where you own a higher tier** — automatically refunds the chest's duplicate percentage (50% / 60% / 65%) without granting Resonance.
- Exact per-rune odds, duplicate refund %, and `Rune unlock: +N Resonance` are displayed right inside the GUI, synced directly from the server's loot table (disabled runes are automatically excluded from the odds).
- Large drop tables scroll smoothly with the mouse wheel, and unlocking a rune triggers an animated constellation reveal with `+N Resonance` and a one-click **Inspect Rune →** jump onto your skill tree.

### 💰 Item Selling
Turn mob drops, mined ores, and farm surplus into Runic Coins without leaving the menu:
- **Left-click** to inspect · **Right-click** to sell 1 · **Shift + Left-click** to sell a stack · **Sell All Valuables** to liquidate every eligible stack at once (with two-step confirmation if enchanted sales are enabled).
- **Safe by design:** enchanted items (by default), blacklisted valuables, Sealed Runes, and containers holding items are protected from accidental sale.
- Damaged tools and armor scale their payout by remaining durability, and Creative/Spectator selling is blocked unless enabled.

---

## 🔍 Discovering Runes *(Spoilers)*

You don't have to spend a single coin to complete your collection — **86 built-in discovery rules** plus tier-aware fallbacks cover the roster through tier VI (with VII awaiting apex Ascension, Relic Cache/Vault luck, or admin grants):

- **Every family has a vanilla advancement unlock** for its base inscription (36 total):
  - *Monsters Hunted* → Lifesteal · *Bring Home the Beacon* → Renewal · *Find Fortress* → Reaper
  - *Free the End* → Shura · *Dragon's Breath* → Soulbolt · *Totem of Undying* → Undying
  - *Hero of the Village* → Execution · *How Did We Get Here?* → Bloodrush · *A Furious Cocktail* → Berserker
  - *Hidden in the Depths* → Stoneguard · *Beaconator* → Aegis · *A Throwaway Joke* → Thorns
  - *Very Very Frightening* → Tempest · *Light as a Rabbit* → Frostbite · *Bullseye* → Sunder
  - *With Our Powers Combined!* → Venom · *Withering Heights* → Wither · *Sneak 100* → Blight
  - *Sniper Duel* → Deadeye · *Into Fire* → Frenzy · *Sky's the Limit* → Tailwind
  - *The City at the End of the Game* → Opener · *Serious Dedication* → Spellblade · *Adventuring Time* → Colossus
  - **New (v0.3.0):** *Return to Sender* → Cinderwake · *Loot Bastion* → Wildfire · *Not Quite "Nine" Lives* → Phoenix · *Subspace Bubble* → Timewarp · *Remote Getaway* → Rewind · *Who's the Pillager Now?* → Tempo · *Great View From Up Here* → Singularity · *Ol' Betsy* → Nullveil · *The Next Generation* → Eclipse · *Tactical Fishing* → Leviathan · *Whatever Floats Your Goat!* → Undertow · *The Healing Power of Friendship!* → Springtide
- **34 targeted mob-kill hunts** reward themed base inscriptions: Iron Golems (5%) → Stoneguard · Raiders (1.5%) → Execution · Blazes (2.5%) → Bloodrush · Elder Guardians (12%) → Aegis & **(10%) → Leviathan** · Guardians (2.5%) → Thorns & **(2.5%) → Springtide** · Drowned (1.5%) → Tempest & **(2%) → Undertow** · Strays (3%) → Frostbite · Ravagers (12%) → Sunder · Spiders (1.5%) → Venom · Wither (35%) → Wither & **(22%) → Phoenix** · Zoglins (6%) → Blight · Skeletons (1%) → Deadeye · Magma Cubes (2.5%) → Frenzy · Phantoms (2.5%) → Tailwind · Endermen (2%) → Opener · Evokers (12%) → Spellblade · Wardens (20%) → Colossus & (25%) → Undying · Witches (3%) → Renewal · Wither Skeletons (3%) → Reaper · Vexes (8%) → Soulbolt · Piglin Brutes (4%) → Berserker · **Blazes (2%) → Cinderwake** · **Ghasts (5%) → Wildfire** · **Shulkers (6% / 4% / 7%) → Timewarp / Rewind / Singularity** · **Raiders (1.2%) → Tempo** · **Pillagers (2%) → Nullveil** · **Ender Dragon (30%) → Eclipse**.
- **12 Mythical V boss keystones:** Ender Dragon → Shura V (8%), Undying V (5%), **Rewind V (4%) & Singularity V (4%)** · Wither → Bloodrush V (5%), **Phoenix V (4%) & Wildfire V (4%)** · Elder Guardian → Aegis V (5%), Tempest V (4%) & **Leviathan V (4%)** · Warden → Colossus V (5%) & **Timewarp V (4%)**.
- **4 Relic VI boss drops:** Ender Dragon → **Eclipse VI (2.5%)** · Wither → **Phoenix VI (2%)** · Warden → **Timewarp VI (2%)** · Elder Guardian → **Leviathan VI (2%)**.
- **Tier-aware fallbacks:** undead kills (**0.5%**) roll any unowned level-I rune; Ender Dragon / Wither / Warden / Elder Guardian kills (**4%**) roll unowned levels **II–V** weighted **40 / 25 / 20 / 6** (VI–VII excluded) — never awarding a tier at or below what you already own.

---

## 📦 Installation & Upgrading

1. Install **Minecraft 1.20.1**, **any Minecraft Forge 47.x build (47.0.0 – 47.4.29)**, and **Java 17**.
2. Close Minecraft, **delete every older SKYLLA jar** from `mods/`, and drop **`skylla-0.3.0-forge-1.20.1.jar`** into your `mods/` folder (verify against the release `.sha256`).
3. **Multiplayer:** install on **both the server and every client**. v0.3.0 uses network **protocol `8`** (v0.2.1–v0.2.5 use protocol `7`; v0.2.0 and older use protocol `6`), so clients and servers cannot cross-connect across protocol versions.
4. **Upgrading from v0.2.1–v0.2.5:** your profiles automatically migrate from **schema `2` → `3`** (keeping all runes, coins, and active loadouts while adding Resonance, lifetime Resonance counters, keystone rebates, and 3 Attunement Set slots). Sealed Rune tomes (item schema `2`) carry over unchanged, and existing `skylla-server.toml` / `skylla-client.toml` files gain the new `[ascension]`, 12-family, and HUD keys automatically. Original I–V rune values are unchanged; the 5 original chest pools now include the 12 new families, raising their base rune-chance percentages.
5. **Upgrading from v0.2.0:** your player profiles and unopened Sealed Rune tomes first migrate automatically to the matching-power tier (Stoneguard → II, Execution → II, Bloodrush → III, Aegis → III, Shura → V, Lifesteal → I), then to schema `3`. Back up `skylla-server.toml` if you customized v0.2.0 ability values — v0.2.1+ uses per-family `[families.<name>]` sections.

---

## 🗺️ Roadmap

- **More Acquisition Paths:** archaeology, fishing, villager/wandering-trader exchanges, and optional quest/mod integrations.
- **Deeper UX & Accessibility:** more localizations, customizable per-rune HUD pin/favorite slots, and advancement/quest progression tracking.

Have a rune idea or balance feedback? Open an issue on GitHub — community suggestions shape what comes next!

---

## 📜 Modpacks & License

**Yes — you may include SKYLLA in any CurseForge or Modrinth modpack**, public or private. Credit and a link back to this page are appreciated.

SKYLLA is open-source under the **Apache License 2.0**. Verified against **84 automated Forge dedicated-server integration tests** plus static asset/lang/datapack/atlas checks (139 Java classes, 1,620 lang keys) and a release-jar content audit on every release.

[Source Code & Issue Tracker (GitHub)](https://github.com/thehardysaint/SKYLLA)
