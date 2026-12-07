![SKYLLA](https://raw.githubusercontent.com/thehardysaint/SKYLLA/main/src/main/resources/skylla_logo.png)

# SKYLLA — Rune Collection & Ability System

> *Discover. Collect. Empower. Transcend.*

**Minecraft `1.20.1` · Forge `47.4.27+` · Java `17` · Required on Client & Server · No Library Dependencies**

Hunt bosses, earn advancements, open Rune Chests, and build a permanent arsenal of **120 collectible runes across 8 categories** that bend combat in your favor — without cluttering your hotbar or adding a dozen new keybinds.

**SKYLLA** is a vanilla-friendly rune collection, ability, and progression mod built for singleplayer worlds, SMPs, and modpacks. Every rune you decipher is saved to your player profile forever. Mix chain lightning, lethal-blow saves, armor-piercing spellblades, kill-streak momentum, life-sustaining blows, and heavy-hit barriers — all controlled from one clean interface: press **`L`**.

<!-- SCREENSHOT SLOT: Replace this comment with an uploaded screenshot of the v0.2.2 129-node Abyssal Constellation Skill Tree (L), e.g.:
![The SKYLLA Rune Menu](https://media.forgecdn.net/attachments/...)
-->

---

## ✨ Features at a Glance

- **120 Runes — 8 Categories × 3 Families × 5 Tiers (I–V):** Vitality, Soul, Fury, Bulwark, **Storm**, **Venom**, **Gale**, and **Astral**, spanning **Uncommon (I) → Rare (II) → Epic (III) → Legendary (IV) → Mythical (V)**.
- **Family Lineage Progression:** levels I–IV are purchasable in the Store; **level V is discovery-only**. One active rune per family (upgrading swaps in place), shared family cooldowns, and full **downgrade protection** — owning a higher tier blocks lower-tier Store buys, salvages lower-tier tomes, converts lower-tier chest rolls to cashback, and skips superseded tiers in discovery fallbacks. Unlocking tier `N` reveals tier `N+1` on your tree.
- **Sealed Rune Tomes in World Loot:** find glowing inscribed tablets in 20 vanilla dungeon, bastion, stronghold, End City, and Ancient City chest tables spanning tiers I–V; right-click to unlock or salvage duplicates for coins.
- **🌌 129-Node Abyssal Constellation Skill Tree (`L`):** a full-window, infinite-feeling star-chart of your runes — native-refresh-rate drag & inertia panning, cursor-anchored zoom (`0.12x`–`2.40x`), parallax eldritch nebula veils, comet-lit prerequisite paths, counter-rotating Nexus rune halos, Mythical-V coronae & targeting reticles, search spotlighting, multi-row category chips, an interactive minimap, and a one-click accessible List view.
- **⚡ Buttery-Smooth Batched Renderer (v0.2.2):** a custom batched 2D pipeline and **single-bind 134-icon atlas** draw the entire constellation in ~16 draw calls instead of hundreds of texture binds/flushes, with stall-safe springs, sub-tick HUD cooldowns, and memoized client & server caches that cut per-frame CPU and garbage-collection pressure.
- **Transparent & Customizable Live Ability HUD (v0.2.3):** surges (Bloodrush, Reaper, Tailwind, Frenzy), cooldowns (Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy), and the low-health **Berserker** stance in any corner — vertical or horizontal, `0.75x`–`1.50x` scale, full/minimal/compact chips, **0%–100% background opacity** (fully transparent floating icons supported), optional text shadow, 1–8 chips with `+N` overflow, F3 auto-hide, and drag-to-position preview — event-driven with zero per-tick network traffic.
- **Glass Rune Menu (v0.2.3):** adjustable **35%–100% panel opacity**, optional **Live World Backdrop** so you can see your surroundings under a soft violet tint, and **Constellation FX / Vignette** toggles for low-end GPUs — plus one-click **Classic / Glass / Minimal** HUD and **Solid / Glass / Lite** UI presets.
- **Multiple Ways to Progress:** earn Runic Coins by selling loot, buy runes directly, test your luck on 5 chest tiers, or complete **52 combat hunts & vanilla advancements** (plus tier-aware undead and boss fallbacks).
- **Spoiler-Safe Discovery:** locked runes appear as mysterious `???` silhouettes with hints so you always have a lead on your next unlock.
- **Multiplayer & SMP Safe:** per-player persistent profiles survive death and relogging; every purchase, chest roll, tome decipher, activation, cooldown, and sale is validated on the server. Pets, teammates, and Armor Stands cannot be farmed.
- **Modpack-Ready & Datapack-Driven:** scale every family's power/cooldowns, toggle families, override store prices, add chest pools, inject Sealed Runes into any loot table, rewire constellation layouts, and price items via configs and datapacks.
- **Zero Bloat:** no new ores, no custom chunk generation, no required library mods, and seamless automatic upgrades from v0.2.0 saves and tomes.

---

## 🔮 The Rune Roster (24 Families × 5 Tiers)

All values below are **defaults** (`Tier I → Tier V`) and can be scaled per family in `skylla-server.toml`.

| Category | Family | Base Price (I) | Effect (Tier I → Tier V) |
| :--- | :--- | ---: | :--- |
| **Vitality** | **Lifesteal** | 500 | Restores **0.5 → 5.0 HP** on every successful hit. |
| **Vitality** | **Renewal** | 650 | Out-of-combat pulses heal **0.5 → 2.0 HP** every **8s → 4s** (pauses after taking damage). |
| **Vitality** | **Reaper** | 900 | Kills grant stacking Absorption **+2 → +8 HP** up to **6 → 16 HP** for **6s → 15s**. |
| **Soul** | **Shura** | 1,500 | On a valid kill: **4% → 2%** chance to heal **20% → 100%** of max HP. |
| **Soul** | **Soulbolt** | 1,400 | Hits unleash **3 → 14** bonus magic damage (**9s → 5s** cooldown). |
| **Soul** | **Undying** | 2,200 | Negates a lethal hit, restores **2 → 12 HP**, and grants Resistance II–III (**5min → 3min** cooldown). |
| **Fury** | **Execution** | 800 | **+15% → +70%** damage to targets at/below **25% → 45%** HP *(melee by default)*. |
| **Fury** | **Bloodrush** | 1,200 | Kills grant Speed I–III + Strength I–II for **3s → 8s** *(never downgrades stronger buffs)*. |
| **Fury** | **Berserker** | 1,100 | While you are at/below **30% → 50%** HP: **+12% → +60%** damage. |
| **Bulwark** | **Stoneguard** | 600 | Passively reduces damage from living attackers by **6% → 24%** *(combined rune DR cap 80%)*. |
| **Bulwark** | **Aegis** | 2,200 | Absorbs **30% → 75%** of a hit **≥30% → ≥20%** of max HP (**26s → 14s** cooldown). |
| **Bulwark** | **Thorns** | 1,000 | Direct melee attackers take **15% → 55%** of the hit (capped at **4 → 16 HP**). |
| **Storm** | **Tempest** | 1,300 | Chains **2 → 8** magic damage to **4/4/5/5/6** hostiles within **4/4/5/5/6** blocks (**6s → 4s** CD). |
| **Storm** | **Frostbite** | 950 | **1 → 4** magic damage + Slowness I–III (+ Weakness I at IV–V) for **2s → 6s**. |
| **Storm** | **Sunder** | 1,250 | Shockwave deals **2 → 8** magic + knockback within **3 → 5** blocks (**5s → 3s** CD). |
| **Venom** | **Venom** | 850 | Poison I–III on living targets (**3s → 8s**); deals **2 → 8** bonus magic to undead instead. |
| **Venom** | **Wither** | 1,350 | When hit, inflicts Wither I–III on the attacker for **3s → 7s** (**8s → 4s** CD). |
| **Venom** | **Blight** | 750 | Inflicts Weakness I–II for **3s → 8s** (+ Glowing at III–V). |
| **Gale** | **Deadeye** | 900 | **+15% → +70%** projectile damage (+ Glowing **2s → 4s** at III–V; projectiles only). |
| **Gale** | **Frenzy** | 1,000 | Combo hits grant Haste I–III (+ Speed I at V) for **3s → 8s** (**4s → 2s** CD). |
| **Gale** | **Tailwind** | 800 | When hit, gain Speed I–IV + Jump I–II for **3s → 8s** + shove attacker (**10s → 6s** CD). |
| **Astral** | **Opener** | 950 | **+20% → +90%** damage to targets at/above **80% → 95%** HP (+ Glowing at III–V). |
| **Astral** | **Spellblade** | 1,150 | Armor-piercing magic `max(1 → 4, targetArmor × 12% → 50%)`. |
| **Astral** | **Colossus** | 1,600 | Passive **+2 → +10 max HP** (+ **15% → 40%** knockback resistance at III–V). |

**Buildcrafting synergies:**
- **The Juggernaut:** *Aegis* absorbs heavy boss blows first, *Stoneguard* shaves the remainder (capped at 80% combined reduction), *Thorns* punishes melee attackers, and *Undying* catches anything that would still kill you.
- **The Stormcaller:** *Opener* bursts full-health packs, *Tempest* chains lightning through the crowd, *Frostbite* locks down stragglers, and *Execution* finishes low-HP survivors.
- **The Snowballer:** *Execution* + *Berserker* accelerate takedowns, fueling *Bloodrush* Speed/Strength, *Reaper* absorption shields, and *Shura* heal resets.
- **The Titan Ranger:** *Colossus* bonus HP + *Deadeye* marked shots + *Spellblade* armor-piercing bursts + *Tailwind* evasive knockback when anything gets close.

---

## 🖥️ The Astral Rune Menu (`L`)

Press **`L`** in-game *(rebindable under Options → Controls → Key Binds → SKYLLA)*. The menu scales cleanly from tiny windows to 4K GUI scales, and every number shown is synced from the server.

### 🌌 Constellation Skill Tree (Collection)
- **Explore your build like a skill tree:** the central **Runic Nexus** branches into **8 category sigils** and **24 family spokes × 5 outward tier rings** (`129` nodes total), linked by curved prerequisite paths and an outer Ascension keystone ring.
- **Fluid navigation:** drag with any mouse button to pan (with inertia), scroll to zoom around your cursor, click the **minimap** to jump across the tree, or press **Fit** (`F`) / **Center Active** to reorient.
- **Live states at a glance:** active runes pulse green with tapered comet streams along their prerequisite chain; owned runes glow in their accent color; revealed Mythical V keystones wear spinning spike coronae; hovered/selected nodes snap luminous targeting reticles into place; discovered runes show store prices; undiscovered runes stay spoiler-safe `???` silhouettes.
- **Search spotlight (`/` or `Ctrl+F`):** matching runes light up while unrelated branches dim; press **Enter** to cycle through matches. Multi-row category chips frame any of the 8 branches instantly.
- **Keyboard & List accessibility:** Arrow keys hop between nodes, WASD pans, Space activates/deactivates, Tab switches views (`F1`–`F4` jump directly), and the **Tree / List** toggle swaps to a sortable list. A **Reduced Motion** toggle disables inertia and particles.

### 🔎 Scrollable Inspector
- Click any rune, category sigil, or the Runic Nexus to open the **docked inspector** (overlay sheet on small windows).
- Read full server-synced ability stats, projectile rules, live **surge / cooldown / Berserker stance** bars, discovery hints, prices, and lore — all scrollable so nothing ever clips.
- **Activate / Deactivate** owned runes, **Center** a node, inspect undiscovered store runes safely in the Store, or buy directly.

### ⚙️ In-Menu Preferences
Click **⚙** to open the tabbed **HUD / Interface** preferences sheet:
- **HUD tab:** drag chips directly in the **live preview** (bright sky on the left, dark cave on the right; double-click to reset), pick **Classic / Glass / Minimal** presets, choose any of **4 corners** and **Vertical / Horizontal** flow, scale `0.75x`–`1.50x`, set **HUD Opacity `0%–100%`** (0% = floating icons & text), set **Max Chips `1–8`** (`+N` overflow chip for extras), nudge by 4 px (Shift: 16 px), and toggle **Compact Mode**, **Timer Text**, **Progress Bars**, **Text Shadow**, **Ready Cooldowns**, **Surges**, **Cooldowns**, **Rage Stance**, and **Hide in F3 Debug**.
- **Interface tab:** pick **Solid / Glass / Lite** presets, adjust **Panel Opacity `35%–100%`**, toggle **Live World Backdrop**, **Constellation FX**, **Canvas Vignette**, **Reduced Motion**, **Remember Tree Camera**, and **Node Labels**, or **Reset All**.

Changes preview live and save immediately to `skylla-client.toml`. Pressing your menu key again (default **L**, fully respected if rebound) closes the menu.

### 🏪 Rune Store
- Buy levels **I–IV** of all 24 families directly with Runic Coins at **exact server-synced prices** (base price × `1 / 2.2 / 4.5 / 9`, plus any config or datapack overrides).
- Clearly shows missing coins and your projected balance before you commit; lower tiers of families you already outrank are marked superseded and protected from accidental purchase.

### 🎁 Rune Chests
Feeling lucky? Spend coins on one of five chest tiers. Each server-side roll awards **either a rune or a cashback band** (0%, 20%, or 50% of the chest price):

| Chest Tier | Price | Pool Tiers | Rune Chance | Cashback Chance |
| :--- | ---: | :--- | ---: | ---: |
| **Worn Chest** | 100 | I | 53.25% | 46.75% |
| **Runic Chest** | 250 | I–II | 64.97% | 35.03% |
| **Arcane Chest** | 550 | II–III | 71.63% | 28.37% |
| **Exalted Chest** | 1,000 | III–V | 92.96% | 7.04% |
| **Mythical Chest** | 1,800 | IV–V | **100%** | 0% |

- **Duplicate & downgrade protection:** rolling a rune you already own — **or a lower tier of a family where you own a higher tier** — automatically refunds **50% of the chest price**.
- Exact per-rune odds are displayed right inside the GUI, synced directly from the server's loot table (disabled runes are automatically excluded from the odds).
- Large drop tables scroll smoothly with the mouse wheel, and unlocking a rune triggers an animated constellation reveal with a one-click **Inspect Rune →** jump onto your skill tree.

### 💰 Item Selling
Turn mob drops, mined ores, and farm surplus into Runic Coins without leaving the menu:
- **Left-click** to inspect · **Right-click** to sell 1 · **Shift + Left-click** to sell a stack · **Sell All Valuables** to liquidate every eligible stack at once (with two-step confirmation if enchanted sales are enabled).
- **Safe by design:** enchanted items (by default), blacklisted valuables, Sealed Runes, and containers holding items are protected from accidental sale.
- Damaged tools and armor scale their payout by remaining durability, and Creative/Spectator selling is blocked unless enabled.

---

## 🔍 Discovering Runes *(Spoilers)*

You don't have to spend a single coin to complete your collection — **52 built-in discovery rules** plus tier-aware fallbacks cover the entire roster:

- **Every family has a vanilla advancement unlock** for its base inscription:
  - *Monsters Hunted* → Lifesteal · *Bring Home the Beacon* → Renewal · *Find Fortress* → Reaper
  - *Free the End* → Shura · *Dragon's Breath* → Soulbolt · *Totem of Undying* → Undying
  - *Hero of the Village* → Execution · *How Did We Get Here?* → Bloodrush · *A Furious Cocktail* → Berserker
  - *Hidden in the Depths* → Stoneguard · *Beaconator* → Aegis · *A Throwaway Joke* → Thorns
  - *Very Very Frightening* → Tempest · *Light as a Rabbit* → Frostbite · *Over-Overkill* → Sunder
  - *With Our Powers Combined!* → Venom · *Withering Heights* → Wither · *Sneak 100* → Blight
  - *Sniper Duel* → Deadeye · *Into Fire* → Frenzy · *Sky's the Limit* → Tailwind
  - *The City at the End of the Game* → Opener · *Serious Dedication* → Spellblade · *Adventuring Time* → Colossus
- **22 mob-kill rules** reward themed hunts: Iron Golems (5%) → Stoneguard · Raiders (1.5%) → Execution · Blazes (2.5%) → Bloodrush · Elder Guardians (12%) → Aegis · Guardians (2.5%) → Thorns · Drowned (1.5%) → Tempest · Strays (3%) → Frostbite · Ravagers (12%) → Sunder · Spiders (1.5%) → Venom · Wither (35%) → Wither · Zoglins (6%) → Blight · Skeletons (1%) → Deadeye · Magma Cubes (2.5%) → Frenzy · Phantoms (2.5%) → Tailwind · Endermen (2%) → Opener · Evokers (12%) → Spellblade · Wardens (20%) → Colossus & (25%) → Undying · Witches (3%) → Renewal · Wither Skeletons (3%) → Reaper · Vexes (8%) → Soulbolt · Piglin Brutes (4%) → Berserker.
- **6 Mythical V boss keystones:** Ender Dragon → Shura V (8%) & Undying V (5%) · Wither → Bloodrush V (5%) · Elder Guardian → Aegis V (5%) & Tempest V (4%) · Warden → Colossus V (5%).
- **Tier-aware fallbacks:** undead kills (**0.5%**) roll any unowned level-I rune; Ender Dragon / Wither / Warden / Elder Guardian kills (**4%**) roll unowned levels II–V weighted **40 / 25 / 20 / 6** — never awarding a tier at or below what you already own.

---

## 📜 Sealed Rune Tomes

Explorers can find **Sealed Runes** — glowing violet tablets bound to one rune — as bonus loot inside **20 vanilla structure chest tables**:

| Structure Group | Drop Chance | Pool Tiers |
| :--- | ---: | :--- |
| **Dungeons & Temples** *(Simple Dungeon, Desert Pyramid, Jungle Temple, Mineshaft, Shipwreck Treasure)* | **8%** | I–II |
| **Overworld Treasure** *(Buried Treasure, Woodland Mansion, Pillager Outpost)* | **12%** | I–III |
| **Nether & Ruined Portals** *(Nether Fortress, all 4 Bastion chests, Ruined Portal)* | **10%** | I–IV |
| **Strongholds** *(Library, Crossing, Corridor)* | **10%** | I–III |
| **End & Deep Dark** *(End City, Ancient City, Ancient City Ice Box)* | **14%** | I, III–V |

- **Right-click to decipher:** unlocks the bound rune permanently and reveals the next tier of that family.
- **Already own that tier or higher?** Deciphering salvages it for **35% of its store price (minimum 25 coins)** by default.
- **Never wasted:** tomes for disabled runes, corrupted seals, disabled salvage, or a maxed-out coin balance are **not consumed**. Undiscovered runes stay hidden as `Sealed: ???` until you discover them.
- Trade extras with friends on an SMP, or find all 120 variants in the Creative *Tools & Utilities* / Search tabs.

## 📊 Live Ability Status HUD

Status chips appear in your chosen screen corner while your runes work:
- **Surges:** Bloodrush, Reaper absorption, Tailwind, Frenzy timers (external stronger potions are never misreported).
- **Cooldowns:** Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy countdowns — plus optional ready indicators.
- **Stance:** Berserker lights up whenever your health drops into rage range.

Toggle, scale, or reposition everything live from **⚙ Preferences** in the Rune Menu (`config/skylla-client.toml`).

---

## ⚔️ Built for Multiplayer & SMPs

- **Server-authoritative:** clients only send requests; the server validates ownership, balances, family cooldowns, activation limits, and RNG.
- **Death-proof progression:** coins, unlocked runes, and active loadouts persist through death and restarts; Aegis/Undying cooldowns reset on death.
- **PvP-ready & anti-exploit:** offensive and defensive runes work in unallied PvP, while Armor Stands, FakePlayers, scoreboard teammates, and your own tamed pets can never be farmed for procs, kill discoveries, or defensive cooldown burns. Secondary rune damage is recursion-guarded so two Thorns users can never ping-pong infinitely.
- **Live reloads:** editing per-world config or running `/reload` immediately re-syncs prices, odds, specs, and passive attributes to everyone online — and trims active loadouts if you lower `maxActiveRunes`.

---

## 🛠️ Configuration, Commands & Datapacks

**Server config:** `config/skylla-server.toml` (defaults) and `world/serverconfig/skylla-server.toml` (per world).
Tune starting coins (`100`), store/chest toggles, `runePriceOverrides` (`"skylla:lifesteal_4=6000"`), activation rules (`maxActiveRunes`, `requireActivation`, `autoActivateOnUnlock`), `maxTotalDamageReductionPercent` (`80.0`), and every family under `[families.<name>]` (`enabled`, `powerMultiplier`, `cooldownMultiplier`, `allowProjectiles`).
- `[discovery]`: `entityKillDiscoveryEnabled` (`true`), `advancementDiscoveryEnabled` (`true`), `lifestealKillChancePercent` (`0.5`), `shuraKillChancePercent` (`4.0`).
- `[discovery.tomes]`: `worldLootEnabled` (`true`), `globalChanceMultiplier` (`1.0`, up to `5.0`), `allowDuplicateSalvage` (`true`), `salvagePercentOfStorePrice` (`35`), `minimumSalvageCoins` (`25`).

**Client config:** `config/skylla-client.toml` — HUD anchor, flow, scale, opacity (0–100%), text shadow, timers, progress bars, max chips & per-kind filters, F3 hiding, position offsets, menu glass opacity (35–100%), live world backdrop, constellation FX & vignette, reduced motion, camera memory, and node labels. Clients never read server config files directly.

**Commands:**
- `/skylla profile` — view your balance and collection summary
- `/skylla rune list` · `/skylla rune info <rune>` · `/skylla rune activate|deactivate|toggle <rune>`
- `/skylla rune buy <rune>` · `/skylla rune unlock <rune> [player]` *(OP)*
- `/skylla chest list` · `/skylla chest open <tier>`
- `/skylla tome decipher` · `/skylla tome give <rune> [count] [player]` *(OP)*
- `/skylla sell hand` · `/skylla sell all` · `/skylla value`
- `/skylla coins get` · `/skylla coins give|take|set <amount> [player]` *(OP)*

**Datapack hooks** (`data/<namespace>/skylla/...`):
- `chests/<tier>.json` — chest prices, relative rune weights, cashback bands, duplicate refunds, custom tiers
- `discovery/<rule>.json` — entity/tag kill rules and advancement unlocks
- `loot/<rule>.json` — Sealed Rune drops per loot table or prefix (`chance_percent`, `min_count`/`max_count`/`count`, weighted `runes`)
- `runes/<rune>.json` — rune metadata, store price/purchasability, hints, and `skill_tree` placement/parent overrides
- `sell_values/<file>.json` — item/tag sell values (`0` disables selling) and blacklists

---

## 📦 Installation & Upgrading

1. Install **Minecraft 1.20.1**, **Minecraft Forge 47.4.27+**, and **Java 17**.
2. Drop `skylla-0.2.3-forge-1.20.1.jar` into your `mods/` folder.
3. **Multiplayer:** install on **both the server and every client**. v0.2.3 keeps network protocol `7` (same as v0.2.1/v0.2.2; v0.2.0 and older use protocol `6` and cannot cross-connect). Running matching versions on client and server is recommended.
4. **Upgrading from v0.2.1 / v0.2.2:** drop-in replacement — profiles, configs, tomes, and datapacks carry over unchanged, with zero balance changes. Existing `skylla-client.toml` files keep your settings and gain the new v0.2.3 keys automatically.
5. **Upgrading from v0.2.0:** your player profiles and unopened Sealed Rune tomes migrate automatically to the matching-power tier (Stoneguard → II, Execution → II, Bloodrush → III, Aegis → III, Shura → V, Lifesteal → I). Back up `skylla-server.toml` if you customized v0.2.0 ability values — v0.2.1+ uses per-family `[families.<name>]` sections.

---

## 🗺️ Roadmap

- **Final Categories:** expanding from 8 categories / 120 runes toward **10 categories**.
- **More Acquisition Paths:** archaeology, fishing, villager/wandering-trader exchanges, and optional quest/mod integrations.
- **Deeper UX & Accessibility:** more localizations, customizable per-rune HUD pin/favorite slots, and advancement/quest progression tracking.

Have a rune idea or balance feedback? Open an issue on GitHub — community suggestions shape the next categories!

---

## 📜 Modpacks & License

**Yes — you may include SKYLLA in any CurseForge or Modrinth modpack**, public or private. Credit and a link back to this page are appreciated.

SKYLLA is open-source under the **Apache License 2.0**. Verified against **65 automated Forge dedicated-server integration tests** plus static asset/lang/datapack checks on every release.

[Source Code & Issue Tracker (GitHub)](https://github.com/thehardysaint/SKYLLA)
