![SKYLLA](https://raw.githubusercontent.com/thehardysaint/SKYLLA/main/src/main/resources/skylla_logo.png)

# SKYLLA — Rune Collection & Ability System

> *Discover. Collect. Empower. Transcend.*

**Minecraft `1.20.1` · Forge `47.4.27+` · Java `17` · Required on Client & Server · No Library Dependencies**

Hunt bosses, earn advancements, open Rune Chests, and build a permanent arsenal of **collectible runes** that bend combat in your favor — without cluttering your hotbar or adding a dozen new keybinds.

**SKYLLA** is a vanilla-friendly rune collection, ability, and progression mod built for singleplayer worlds, SMPs, and modpacks. Every rune you decipher is saved to your player profile forever. Mix offensive finishers, kill-streak momentum, life-sustaining blows, and heavy-hit defenses — all controlled from one clean interface: press **`L`**.

<!-- SCREENSHOT SLOT: Replace this comment with an uploaded screenshot of the v0.2.0 Astral Constellation Skill Tree (L), e.g.:
![The SKYLLA Rune Menu](https://media.forgecdn.net/attachments/...)
-->

---

## ✨ Features at a Glance

- **6 Handcrafted Runes across 4 Categories** — Vitality, Soul, Fury, and Bulwark, spanning Uncommon to Mythical rarity.
- **Sealed Rune Tomes in World Loot** — find glowing inscribed tablets in 20 vanilla dungeon, bastion, stronghold, End City, and Ancient City chest tables; right-click to unlock or salvage duplicates for coins.
- **🌌 Astral Constellation Skill Tree (`L`)** — a full-window, infinite-feeling star-chart of your runes: smooth drag & inertia panning, cursor-anchored zoom (`0.30x`–`2.40x`), glowing energy-flow prerequisite paths, search spotlighting, an interactive minimap, and a one-click accessible List view.
- **Customizable Ability Status HUD** — Aegis cooldown/readiness and Bloodrush surge chips in any screen corner, scalable (`0.75x`–`1.50x`) or compact icon-only with cooldown arcs, synced event-driven with zero per-tick network traffic.
- **Multiple Ways to Progress** — earn Runic Coins by selling items, buy runes directly, test your luck on 5 chest tiers, or discover runes naturally through mob hunts, structure loot, and vanilla advancements.
- **Undiscovered Rune Hints** — locked runes appear as mysterious `???` silhouettes with hints so you always have a lead on your next unlock.
- **Multiplayer & SMP Safe** — per-player persistent profiles survive death and relogging; every purchase, chest roll, tome decipher, activation, and sale is validated on the server. Pets, teammates, and Armor Stands cannot be farmed for runes.
- **Modpack-Ready & Datapack-Driven** — tune every ability number, toggle runes, set store prices, add chest loot pools, inject Sealed Runes into any loot table, create discovery rules, and price items via configs and datapacks.
- **Zero Bloat** — no new ores, no custom chunk generation, no required library mods, and an architecture designed to scale toward **10 categories and 100+ runes**.

---

## 🔮 The Rune Roster

All values below are the **defaults** and can be changed in `skylla-server.toml`.

| Rune | Category | Rarity | Effect | Store Price |
| :--- | :--- | :--- | :--- | ---: |
| **Lifesteal** | Vitality | Mythical | Restores **0.5 HP** (¼ heart) on every successful hit against a living target. | 500 |
| **Shura** | Soul | Mythical | **2% chance** on a valid player kill to instantly restore your health to full. | 1,500 |
| **Execution** | Fury | Rare | Deals **+25% damage** to living targets at or below **30% HP** *(melee by default)*. | 800 |
| **Bloodrush** | Fury | Epic | Valid kills grant **Speed II + Strength I for 5 seconds**. Refreshes on kill and never downgrades stronger potion buffs. | 1,200 |
| **Stoneguard** | Bulwark | Uncommon | Passively reduces damage taken from living attackers by **10%** *(hard-capped at 80%)*. | 600 |
| **Aegis** | Bulwark | Legendary | Absorbs **50%** of any single hit equal to **≥25% of your max HP**, then goes on a **20s cooldown**. | 2,200 |

**Buildcrafting synergies:**
- **The Juggernaut:** *Aegis* triggers first on heavy hits, then *Stoneguard* shaves another 10% off the remainder — turning lethal boss blows into survivable hits. Light chip damage never wastes Aegis's cooldown.
- **The Reaper:** *Execution* accelerates low-HP takedowns, which immediately fuel *Bloodrush* Speed II + Strength I to snowball through crowds.
- **The Immortal:** Pair *Lifesteal*'s steady sustain with *Shura*'s full-heal kill resets for relentless dungeon diving.

---

## 🖥️ The Astral Rune Menu (`L`)

Press **`L`** in-game *(rebindable under Options → Controls → Key Binds → SKYLLA)*. The menu scales cleanly from tiny windows to 4K GUI scales, and every number shown is synced from the server.

### 🌌 Constellation Skill Tree (Collection)
- **Explore your build like a skill tree:** the central **Runic Nexus** branches into four category sigils (Vitality, Soul, Fury, Bulwark) and outward rune constellations linked by curved prerequisite paths and an outer Ascension ring.
- **Fluid navigation:** drag with any mouse button to pan (with inertia), scroll to zoom around your cursor, double-click a node to zoom in, click the **minimap** to jump across the tree, or press **Fit** (`F`) / **Center Active** to reorient.
- **Live states at a glance:** active runes pulse green with flowing energy along their prerequisite chain; owned runes glow in their accent color; unowned runes show store prices; undiscovered runes stay spoiler-safe `???` silhouettes.
- **Search spotlight (`/`):** matching runes light up while unrelated branches dim; press **Enter** to cycle through matches. Category chips frame a single branch instantly.
- **Keyboard & List accessibility:** Arrow keys hop between nodes, WASD pans, Space activates/deactivates, Tab switches views, and the **Tree / List** toggle swaps to a sortable list. A **Reduced Motion** toggle disables inertia and particles.

### 🔎 Scrollable Inspector
- Click any rune, category sigil, or the Runic Nexus to open the **docked inspector** (overlay sheet on small windows).
- Read full server-synced ability stats, projectile rules, live **Aegis cooldown** / **Bloodrush surge** bars, discovery hints, prices, and lore — all scrollable so nothing ever clips.
- **Activate / Deactivate** owned runes, **Center** a node, inspect undiscovered store runes safely in the Store, or buy directly.

### ⚙️ In-Menu Preferences
Click **⚙** to move and scale your HUD (**4 corners**, `0.75x`–`1.50x`), toggle **compact icon-only chips**, hide Aegis when ready, enable **Reduced Motion**, or toggle **Remember Tree Camera** and **Node Labels**. Changes save immediately to `skylla-client.toml`.

### 🏪 Rune Store
- Buy store-purchasable runes directly with Runic Coins at **exact server-synced prices**, including any config or datapack overrides.
- Clearly shows missing coins and your projected balance before you commit.

### 🎁 Rune Chests
Feeling lucky? Spend coins on one of five chest tiers. Each server-side roll awards **either a rune or a cashback band** (0%, 20%, or 50% of the chest price):

| Chest Tier | Price | Rune Chance | Cashback Chance |
| :--- | ---: | ---: | ---: |
| **Worn Chest** | 100 | 28% | 72% |
| **Runic Chest** | 250 | 45% | 55% |
| **Arcane Chest** | 550 | 60% | 40% |
| **Exalted Chest** | 1,000 | 80% | 20% |
| **Mythical Chest** | 1,800 | **100%** | 0% |

- **Duplicate protection:** rolling a rune you already own automatically refunds **50% of the chest price**.
- The **Mythical Chest** always grants a rune from its pool until you own them all, then always refunds 900 coins.
- Exact per-rune odds are displayed right inside the GUI, synced directly from the server's loot table (disabled runes are automatically excluded from the odds).
- Large drop tables scroll smoothly with the mouse wheel, and unlocking a rune triggers an animated constellation reveal with a one-click **Inspect Rune →** jump onto your skill tree.

### 💰 Item Selling
Turn mob drops, mined ores, and farm surplus into Runic Coins without leaving the menu:
- **Left-click** to inspect · **Right-click** to sell 1 · **Shift + Left-click** to sell a stack · **Sell All Valuables** to liquidate every eligible stack at once.
- **Safe by design:** enchanted items, blacklisted valuables (nether stars, dragon eggs, elytras, shulker boxes, etc.), and containers holding items are protected from accidental sale.
- Damaged tools and armor scale their payout by remaining durability, and Creative/Spectator selling is blocked so items can't be duplicated into infinite coins.

---

## 🔍 Discovering Runes *(Spoilers)*

You don't have to spend a single coin to complete your collection. Every rune can also be unlocked through gameplay — both a **combat hunt** and a **vanilla advancement**:

| Rune | Combat Discovery | Advancement Unlock |
| :--- | :--- | :--- |
| **Lifesteal** | Slay undead monsters (**0.5%**) | *Monsters Hunted* (`adventure/kill_all_mobs`) |
| **Shura** | Slay major bosses — Ender Dragon, Wither, Warden, Elder Guardian (**2%**) | *Free the End* (`end/kill_dragon`) |
| **Stoneguard** | Slay Iron Golems (**5%**) | *Hidden in the Depths* (`nether/obtain_ancient_debris`) |
| **Execution** | Slay Illager raiders (`#minecraft:raiders`, **1.5%**) | *Hero of the Village* (`adventure/hero_of_the_village`) |
| **Bloodrush** | Slay Blazes (**2.5%**) | *How Did We Get Here?* (`nether/all_effects`) |
| **Aegis** | Slay Elder Guardians (**12%**) | *Beaconator* (`nether/create_full_beacon`) |

---

## 📜 Sealed Rune Tomes

Explorers can find **Sealed Runes** — glowing violet tablets bound to one rune — as bonus loot inside **20 vanilla structure chest tables**:

| Structure Group | Drop Chance | Possible Sealed Runes |
| :--- | ---: | :--- |
| **Dungeons & Temples** *(Simple Dungeon, Desert Pyramid, Jungle Temple, Mineshaft, Shipwreck Treasure)* | **8%** | Stoneguard (40%) · Execution (35%) · Lifesteal (25%) |
| **Overworld Treasure** *(Buried Treasure, Woodland Mansion, Pillager Outpost)* | **12%** | Execution (40%) · Stoneguard (30%) · Lifesteal (30%) |
| **Nether & Ruined Portals** *(Nether Fortress, all 4 Bastion chests, Ruined Portal)* | **10%** | Bloodrush (45%) · Execution (30%) · Shura (25%) |
| **Strongholds** *(Library, Crossing, Corridor)* | **10%** | Lifesteal (35%) · Bloodrush (35%) · Aegis (30%) |
| **End & Deep Dark** *(End City, Ancient City, Ancient City Ice Box)* | **14%** | Aegis (40%) · Shura (35%) · Lifesteal (25%) |

- **Right-click to decipher:** unlocks the bound rune permanently if you don't own it yet.
- **Already own it?** Deciphering salvages the duplicate for **35% of its store price (minimum 25 coins)** by default — 210 for Stoneguard up to 770 for Aegis.
- **Never wasted:** tomes for disabled runes, corrupted seals, disabled salvage, or a maxed-out coin balance are **not consumed**. Undiscovered runes stay hidden as `Sealed: ???` until you discover them.
- Trade extras with friends on an SMP, or find all 6 variants in the Creative *Tools & Utilities* tab.

## 📊 Ability Status HUD

When **Aegis** or **Bloodrush** is active, small status chips appear above the right side of your hotbar:
- **Aegis:** green **Ready** bar, or live cooldown countdown (`20s` → `0.1s`).
- **Bloodrush:** live surge timer while your kill-streak Speed & Strength burst is active.

Toggle or reposition it in `config/skylla-client.toml` (`[hud]` → `enabled`, `offsetX`, `offsetY`).

---

## ⚔️ Built for Multiplayer & SMPs

- **Server-authoritative:** clients only send requests; the server validates ownership, balances, cooldowns, activation limits, and RNG.
- **Death-proof progression:** coins, unlocked runes, and active loadouts persist through death and restarts.
- **PvP-ready & anti-exploit:** offensive and defensive runes work in unallied player-vs-player combat, while Armor Stands, FakePlayers, scoreboard teammates, and your own tamed pets can never be farmed for Lifesteal, Shura, Bloodrush, kill discoveries, or Aegis cooldown resets.
- **Live reloads:** editing per-world config or running `/reload` immediately re-syncs prices, odds, and ability tuning to everyone online — and trims active loadouts if you lower `maxActiveRunes`.

---

## 🛠️ Configuration, Commands & Datapacks

**Server config:** `config/skylla-server.toml` (defaults) and `world/serverconfig/skylla-server.toml` (per world).
Tune starting coins (`100` default), store/chest toggles, individual rune prices, activation rules (`maxActiveRunes`, `requireActivation`, `autoActivateOnUnlock`), and every rune's stats.
- `[discovery]`: `entityKillDiscoveryEnabled` (`true`), `advancementDiscoveryEnabled` (`true`), `lifestealKillChancePercent` (`0.5`), `shuraKillChancePercent` (`2.0`).
- `[discovery.tomes]`: `worldLootEnabled` (`true`), `globalChanceMultiplier` (`1.0`, up to `5.0`), `allowDuplicateSalvage` (`true`), `salvagePercentOfStorePrice` (`35`), `minimumSalvageCoins` (`25`).

**Client config:** `config/skylla-client.toml` — HUD visibility and X/Y offsets.

**Commands:**
- `/skylla profile` — view your balance and collection summary
- `/skylla rune list` · `/skylla rune info <rune>` · `/skylla rune activate|deactivate|toggle <rune>`
- `/skylla rune buy <rune>` · `/skylla rune unlock <rune> [player]` *(OP)*
- `/skylla chest list` · `/skylla chest open <tier>`
- `/skylla tome decipher` · `/skylla tome give <rune> [count] [player]` *(OP)*
- `/skylla sell hand` · `/skylla sell all` · `/skylla value`
- `/skylla coins get` · `/skylla coins give|take|set <amount> [player]` *(OP)*

**Datapack hooks** (`data/<namespace>/skylla/...`):
- `chests/<tier>.json` — chest prices, rune weights, cashback bands, duplicate refunds, custom tiers
- `discovery/<rule>.json` — entity/tag kill rules and advancement unlocks
- `loot/<rule>.json` — Sealed Rune drops per loot table or prefix (`chance_percent`, `min_count`/`max_count`/`count`, weighted `runes`)
- `runes/<rune>.json` — rune metadata & store overrides
- `sell_values/<file>.json` — item/tag sell values (`0` disables selling) and blacklists

---

## 📦 Installation

1. Install **Minecraft 1.20.1**, **Minecraft Forge 47.4.27+**, and **Java 17**.
2. Drop `skylla-0.1.1-forge-1.20.1.jar` into your `mods/` folder.
3. **Multiplayer:** install on **both the server and every client**. v0.1.1 uses network protocol `5` and adds the Sealed Rune item, so v0.1.0 and v0.1.1 clients/servers cannot cross-connect.

---

## 🗺️ Roadmap

- **Roster Expansion:** new categories and runes on the road toward **10 categories and 100+ runes**.
- **More Acquisition Paths:** archaeology, fishing, villager/wandering-trader exchanges, and optional quest/mod integrations.
- **Deeper UX & Accessibility:** more localizations, additional HUD layouts, and advancement/quest progression tracking.

Have a rune idea or balance feedback? Open an issue on GitHub — community suggestions shape the next categories!

---

## 📜 Modpacks & License

**Yes — you may include SKYLLA in any CurseForge or Modrinth modpack**, public or private. Credit and a link back to this page are appreciated.

SKYLLA is open-source under the **Apache License 2.0**. Verified against 33 automated Forge dedicated-server integration tests on every release.

[Source Code & Issue Tracker (GitHub)](https://github.com/thehardysaint/SKYLLA)
