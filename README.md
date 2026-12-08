# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold collectible runes that grant passive and active powers. Discover them through
combat, advancements, **Sealed Rune Tomes** hidden in structure chests, and quests — or earn
**Runic Coins** by selling spare loot and spend them in the Rune Store or on five tiers of
**Rune Chests**. All progression is per-player, persistent, and server-authoritative for multiplayer and
dedicated servers.

## Current Release — v0.2.5 (Full-Screen Scissor & Render-State Stability Hotfix)

Artifact: **[`skylla-0.2.5-forge-1.20.1.jar`](https://github.com/thehardysaint/SKYLLA/releases/tag/v0.2.5)**
(+ `.sha256` and 3200×1800 constellation poster; install on both client and server for multiplayer;
network protocol **`7`**, profile schema **`2`** — drop-in compatible with v0.2.1–v0.2.4 saves, configs,
tomes, and datapacks; v0.2.0 and older use protocol `6` and cannot cross-connect). Existing v0.2.0 profiles
and Sealed Rune tomes still migrate automatically to the matching leveled tier (schema `2`): Stoneguard → II,
Execution → II, Bloodrush → III, Aegis → III, Shura → V, Lifesteal → I.

> **Upgrading from v0.2.4 or older:** fully close Minecraft, **delete every older SKYLLA jar** from `mods/`,
> drop in `skylla-0.2.5-forge-1.20.1.jar` (verify against `.sha256`), and launch. A leaked OpenGL scissor state
> from an older build only clears on client restart; all saves/configs/datapacks carry over unchanged.

**What v0.2.5 fixes** (client render state & stability; includes all v0.2.4 work; zero gameplay balance changes):
- **Bottom-left corner / whole-screen freeze on opening `L` fixed at the root:** on normal windows the constellation
  minimap renders inside the canvas scissor on frame 1. Nested `GuiDraw.withScissor` previously called
  `enableScissor(parent)` on exit — pushing `parent ∩ child = minimap` onto 1.20.1's `ScissorStack` — so the outer
  `disableScissor()` landed back on the minimap and left **global OpenGL scissor enabled**. Because GL scissor has a
  bottom-left origin and clips `glClear` as well as world/GUI draws, everything outside that small box froze on the
  last frame, popovers/footers clipped away, and closing the menu did not recover. `withScissor` now pairs every
  push with **exactly one `disableScissor()` pop** in `finally` (vanilla restores the parent on pop).
- **Pose-exact, overflow-safe clipping (`ScissorMath`):** local scissor rects are transformed through all four
  corners of the current affine GUI pose (view-switch `contentDy`, popover `slideDy`, HUD scale, modded transforms),
  rounded outward (`floor`/`ceil`), and clamped to `[0, guiWidth] × [0, guiHeight]`; empty, off-screen, minimized,
  or `NaN`/`Infinity` rects skip drawing without touching GL state.
- **Render-state fail-safes:** `RuneMenuScreen.render` always runs `GuiDraw.unwindScissor(g)` in `finally`; HUD chip
  and Sell-view item poses use `try/finally { popPose(); }`; `GuiDraw` primitives and dashed paths reject non-finite
  coordinates/runaway dash counts before they reach `BufferBuilder`; shell/content rects clamp to `≥ 0` on tiny windows.
- **No per-frame exception-storm lockup:** the HUD overlay listener runs behind an error boundary that restores
  scissor state and logs at most once per 10 s; `UiClock.ensureActiveForScreen()` covers F1 / canceled GUI-Pre
  frames; `RuneMenuButton` refreshes cached labels on `GuiDraw.textCacheEpoch()`.
- **Regression gates:** `tools/check_static.py` enforces a single scissor choke point (no raw scissor calls outside
  `GuiDraw`, no `enableScissor` in `finally`); **68/68 GameTests** add `ScissorMath` affine/NaN/extreme-int bounds plus
  a 2,000-frame nested canvas→minimap balance check and a model reproducing the old leaked-minimap failure.

**Highlights from v0.2.4** (retained in full; no gameplay balance changes):
- **Instant Rune Menu (`L`) open:** `SkillTreeGraphCache` builds and relaxes the 129-node constellation once per
  rules snapshot instead of twice per open; category chips use O(1) graph-hub lookups instead of 8 full-catalog
  sorts; `RuneUiStateCache` reuses immutable per-snapshot presentation tables across menu opens; atlas-validated
  icons skip ~128 pack scans; initial `fitAll(true)` now runs after viewport layout so first open frames the tree.
- **Lower per-frame CPU & GC churn:** `SkyllaClientConfig` getters read a volatile `ReadCache` (including
  `hudKindMask`) instead of walking NightConfig ~100–300×/frame; Inspector action buttons reuse stable
  `Component`s behind an action-state memo; `RuneMenuButton.setMessage` preserves text caches on unchanged labels;
  subtitle, keybind hint, starfield tables, and `ClientLang.prefixed` hits avoid per-frame string work.
- **Clean GPU state & culled overdraw:** all three custom 2D render types use color-only depth write masks;
  hidden full-window outer glows (≥90% shell over the void) and FX-off hub veils are skipped; nebula lattice spans
  are pitch-bounded; off-screen Nexus halos, ley pulse waves, and veils are conservatively culled with exact
  size/UVs preserved for every visible sprite.
- **Coalesced settings saves:** continuous steppers/wheel/HUD-drag edits apply live in memory and coalesce
  `skylla-client.toml` writes behind a 250 ms quiet window, flushing on drag release, popover/menu close, and logout.

**Highlights from v0.2.3** (retained in full; no gameplay balance changes):
- **Transparent, fully adjustable Ability HUD:** chip background/border opacity from **0%–100%** (0% =
  chromeless floating icons & text), optional **text shadow**, **Vertical or corner-pinned Horizontal flow**,
  **1–8 chip cap** with a **`+N` overflow chip**, timer-text toggle (collapses full chips to minimal 30px
  icon+bar chips, or pure icons when progress is off too), progress bar/radial-ring toggle, per-kind filters
  (**Surges / Cooldowns / Ready Cooldowns / Rage Stance**), **Hide in F3 Debug**, and 4px/16px arrow nudging.
- **Transparent Rune Menu ("glass mode"):** adjustable **panel/canvas/inset opacity (35%–100%)** with crisp
  glass rims and full-opacity text/icons, **Live World Backdrop** (see your world under a soft violet tint
  instead of the opaque void), and **Constellation FX** & **Canvas Vignette** toggles for low-end GPUs.
- **Tabbed ⚙ Preferences (HUD / Interface)** with a **1:1 live draggable HUD preview** over split bright-sky /
  dark-cave mock terrain (drag to move, Shift for fine, double-click to reset), wheel-adjustable steppers,
  one-click presets (**HUD: Classic / Glass / Minimal**, **UI: Solid / Glass / Lite**), and **Reset All**.
- **10 bug fixes:** live language switching across HUD/Menu/Tree/Store (no restart needed), same-tick cooldown
  sync invalidation, translucent progress-bar highlight alpha, tree-camera hard-wall target clamping & outward
  fling cancellation (no more stuck-at-edge camera), menu keybind now closes the menu again, rebound key/inventory
  key support in header & close handling, Settings buttons survive window resize / GUI-scale changes, no
  `0.0s` flash on Inspector cooldown expiry, single-frame `UiClock` advance, and tiny-window HUD clamping.

**Foundation from v0.2.2** (retained in full):
- **Batched 2D render pipeline** (`SkyllaRenderTypes` + `GuiDraw`) with nest-safe scissor flushes.
- **Single-bind rune icon atlas** (`RuneIconAtlas` + `RuneAtlasMath`): all **134** built-in icons (120 runes
  + `rune_unknown` + 8 category sigils + 5 chest tiers) in one 576×324 atlas with 2px gutters.
- **Abyssal Constellation renderer**: ~16 draw calls for all 129 nodes + edges via painter's-order passes
  (nebula veils, LOD starfield, comet trails, twin Nexus rune halos, Mythical-V coronae, targeting reticles).
- **Native-refresh-rate motion** (`UiClock` + `UiAnimMath`) and memoized client & server hot paths.

SKYLLA ships **120 collectible runes — 8 categories × 3 rune families × 5 tiers (I–V)** — arranged in a
full-window **129-node Astral Constellation skill tree** (`L`), **Sealed Rune Tomes** in 20 vanilla
structure loot tables, **52 combat/advancement discovery rules**, a customizable **live status HUD** for
every cooldown/surge/stance rune, redesigned **Rune Store**, **Rune Chests**, and **Runic Exchange (Sell)**
views, and in-menu **HUD & accessibility preferences**. All progression, rolls, and transactions remain
strictly server-validated.

**Tier & lineage rules:**
- **Rarities:** I = Uncommon · II = Rare · III = Epic · IV = Legendary · V = Mythical.
- **IDs:** level I uses `skylla:<family>` (e.g. `skylla:lifesteal`); II–V use `skylla:<family>_2`..`_5`.
- **Store:** levels I–IV are purchasable (`×1 / ×2.2 / ×4.5 / ×9` of base price); **level V is discovery-only**.
- **One active rune per family:** activating a higher tier swaps in place without using an extra slot; with
  `requireActivation = false` your highest owned tier per family applies automatically.
- **No downgrades:** owning tier `N` blocks lower-tier Store purchases, salvages lower-tier tomes, converts
  lower-tier chest rolls to 50% duplicate cashback, and excludes superseded tiers from discovery fallbacks.
  Unlocking tier `N` automatically reveals tier `N+1` on your constellation.
- **Shared family cooldowns & DR cap:** swapping tiers mid-cooldown never resets or duplicates charges (HUD
  shows the exact duration started by the triggering tier); combined Stoneguard + Aegis reduction is capped
  at **80%** by default.

| Family | Category | Base Price (I) | Tier I → Tier V effect (defaults) |
|--------|----------|---------------:|-----------------------------------|
| **Lifesteal** | Vitality | 500 | Heals **0.5 → 5.0 HP** per successful hit |
| **Renewal** | Vitality | 650 | Out-of-combat pulse heals **0.5 → 2.0 HP** every **8s → 4s** (lockout 6s → 4s after hurt) |
| **Reaper** | Vitality | 900 | Kills grant stacking Absorption **+2 → +8 HP** up to **6 → 16 HP** (**6s → 15s**) |
| **Shura** | Soul | 1,500 | On kill: **4% → 2%** chance to heal **20% → 100%** of max HP |
| **Soulbolt** | Soul | 1,400 | Hits unleash **3 → 14** magic damage (**9s → 5s** CD) |
| **Undying** | Soul | 2,200 | Negates lethal damage, restores **2 → 12 HP** + Resistance II–III (**5min → 3min** CD) |
| **Execution** | Fury | 800 | **+15% → +70%** damage to targets at/below **25% → 45%** HP (melee by default) |
| **Bloodrush** | Fury | 1,200 | Kills grant Speed I–III + Strength I–II for **3s → 8s** (III = Speed II + Strength I 5s) |
| **Berserker** | Fury | 1,100 | While you are at/below **30% → 50%** HP: **+12% → +60%** damage |
| **Stoneguard** | Bulwark | 600 | Passive **-6% → -24%** damage from living attackers (combined rune DR cap 80%) |
| **Aegis** | Bulwark | 2,200 | Absorbs **30% → 75%** of a hit **≥30% → ≥20%** max HP (**26s → 14s** CD) |
| **Thorns** | Bulwark | 1,000 | Direct melee attackers take **15% → 55%** of the hit (capped **4 → 16 HP**) |
| **Tempest** | Storm | 1,300 | Chains **2 → 8** magic damage to **4/4/5/5/6** nearby hostiles within **4/4/5/5/6** blocks (**6s → 4s** CD) |
| **Frostbite** | Storm | 950 | **1 → 4** magic damage + Slowness I–III (+ Weakness I at IV–V) for **2s → 6s** |
| **Sunder** | Storm | 1,250 | Radial shockwave: **2 → 8** magic + knockback within **3 → 5** blocks (**5s → 3s** CD) |
| **Venom** | Venom | 850 | Poison I–III on living targets (**3s → 8s**); deals **2 → 8** bonus magic to undead instead |
| **Wither** | Venom | 1,350 | When hit, inflicts Wither I–III for **3s → 7s** (**8s → 4s** CD) |
| **Blight** | Venom | 750 | Inflicts Weakness I–II for **3s → 8s** (+ Glowing at III–V) |
| **Deadeye** | Gale | 900 | **+15% → +70%** projectile damage (+ Glowing **2s → 4s** at III–V; projectiles only) |
| **Frenzy** | Gale | 1,000 | Combo hits grant Haste I–III (+ Speed I at V) for **3s → 8s** (**4s → 2s** CD) |
| **Tailwind** | Gale | 800 | When hit, gain Speed I–IV + Jump I–II for **3s → 8s** + shove attacker (**10s → 6s** CD) |
| **Opener** | Astral | 950 | **+20% → +90%** damage to targets at/above **80% → 95%** HP (+ Glowing at III–V) |
| **Spellblade** | Astral | 1,150 | Bonus magic `max(1 → 4, targetArmor × 12% → 50%)` (bypasses armor) |
| **Colossus** | Astral | 1,600 | Passive **+2 → +10 max HP** (+ **15% → 40%** KB resistance at III–V) |

### Rune Menu (`L`) — Astral Constellation UI (v0.2.0+)
Press **L** in-game (rebindable under *Options → Controls → Key Binds → SKYLLA*) to open the full-window
Rune Menu. Narrow windows and GUI scales adapt automatically (compact header, bottom nav bar, stacked
panels) without overlapping controls. Every stat line, price, odd, and activation rule reads
**server-synced** snapshots (`AbilityTuning` + `S2CSyncEconomyPacket`), never the client's local config.

- **Collection — Astral Constellation Skill Tree (default):**
  - **Infinite-feeling canvas (129 nodes):** two-plane parallax eldritch nebula veils, two-layer twinkling
    starfield + foreground star-dust motes, smooth power-of-two LOD grid, twin counter-rotating Nexus rune
    halos with expanding ley-line pulse waves, and orbital rings around the central **Runic Nexus** →
    **8 category sigil hubs** → 3 family spokes × 5 outward tier rings linked by curved prerequisite paths
    and an outer **Ascension** keystone ring. All 134 built-in icons draw from a single-bind atlas.
  - **Pan & zoom:** drag with left/right/middle mouse (release flings with decaying inertia); **mouse
    wheel** zooms around the cursor (`0.12x`–`2.40x`); `+`/`-`, zoom `%` pill, **Fit** (`F`),
    **Center Active**, and `Home` recentering. Frame-rate-independent exponential smoothing plus soft and
    hard world boundaries prevent getting lost.
  - **Live node states:** active runes glow green with rotating orbital arcs and tapered comet streams along
    their branches; owned runes glow in their accent color; discovered/unowned runes show rarity frames and
    store prices; revealed **Mythical V** keystones wear spinning spike coronae; hovered/selected nodes snap
    luminous targeting reticles into place with per-node springs; undiscovered runes stay spoiler-safe `???`
    silhouettes; server-disabled runes are muted.
  - **Search spotlight (`/` or `Ctrl+F`):** matching runes pulse while unrelated branches dim; `Enter`
    cycles matches and centers them. Multi-row wrapping category chips (`All` + 8 categories) filter and
    frame a branch. Undiscovered runes never match hidden names, IDs, or rarities.
  - **Interactive minimap** (bottom-right): shows node states and the camera viewport; click or drag to
    jump anywhere in the constellation.
  - **Keyboard & List accessibility:** **Arrow keys** navigate spatially between nodes, **WASD** pans,
    **Space** toggles activation of an owned rune, **Tab** switches views, `F1`–`F4` jump to a view, and
    the **Tree / List** toggle switches to a sortable list view sharing the same inspector.
- **Unified Scrollable Inspector (Tree & Store):**
  - Docked on wide windows (`≥480px`), dismissible overlay sheet on narrow windows; mouse-wheel scrolls
    long descriptions, stat lines, hints, and lore without clipping.
  - **Runes:** server-tuned stat lines, projectile policy, live **surge / cooldown / Berserker stance**
    bars for every timed rune, family lineage I–V, discovery hints, price/balance-after/missing-coins, and lore.
  - **Runic Nexus:** profile mastery bars, lifetime coins earned/spent, clickable category mastery bars.
    **Categories:** branch description + clickable rune roster.
  - **Actions:** **Activate / Deactivate** owned runes, **Inspect in Store** for undiscovered store runes,
    direct **Buy / Claim**, and **Center** on the canvas.
- **Rune Store:**
  - Responsive multi-column card grid at **exact server-synced prices** (config + datapack overrides),
    with affordability bars, owned/free/missing-coins states, category chips, and **5 sort modes**
    (Default · Status · Rarity · Name · Price).
- **Rune Chests:**
  - Five tiers — **Worn** (100, tier I) · **Runic** (250, I–II) · **Arcane** (550, II–III) · **Exalted**
    (1,000, III–V) · **Mythical** (1,800, IV–V Runic Coins) — with live effective rune-chance bars (Worn
    **53.25%** · Runic **64.97%** · Arcane **71.63%** · Exalted **92.96%** · Mythical **100%**;
    disabled/unknown runes excluded from the denominator).
  - One server-side roll grants a rune or **0% / 20% / 50% cashback**; owned or superseded lower-tier
    runes refund **50%**.
  - Scissored, wheel-scrollable exact odds table plus an animated **reveal celebration** with a one-click
    **Inspect Rune →** jump onto the constellation skill tree.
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
event-driven family syncs; surges read exact local potion amplifiers):
- **Surges:** Bloodrush (Speed/Strength), Reaper (Absorption), Tailwind (Speed/Jump), Frenzy (Haste/Speed) —
  beacons/stronger external potions are never misreported.
- **Cooldowns:** Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy — live countdowns plus
  optional ready chips (defensive ready chips lead offensive ones; optionally hidden while ready).
- **Stance:** Berserker appears while your health is at/below its rage threshold.

Open **⚙ Preferences** inside the Rune Menu (saved immediately to `config/skylla-client.toml`; **Esc** or the
menu key closes Preferences first, then the menu). The popover has **HUD** and **Interface** tabs:
- **HUD tab — live preview & layout:** drag chips inside the split bright-sky / dark-cave preview box to
  reposition (Shift = fine, double-click = reset); presets **Classic / Glass / Minimal**; `enabled`;
  `anchor` (`BOTTOM_RIGHT` / `BOTTOM_LEFT` / `TOP_LEFT` / `TOP_RIGHT`); `orientation` (`VERTICAL` /
  `HORIZONTAL`, corner-pinned so slot 0 never shifts as chips appear); `scale` (`0.75`–`1.50`, `0.25` steps);
  `backgroundOpacity` (`0`–`100%`, 0% = floating icons/text); `maxChips` (`1`–`8`, extra statuses collapse
  into a `+N` chip); `offsetX` / `offsetY` via ◀ ▶ ▲ ▼ (4px, Shift 16px) + **Reset Pos**; `compact` (24px
  square icon chips with radial sweep); `showTimers` (off = minimal 30px icon+bar chips); `showProgress`;
  `textShadow`; `showReadyCooldowns`; `showSurges`; `showCooldowns`; `showStances`; `hideInDebug` (F3).
- **Interface tab — live menu glass & accessibility:** presets **Solid / Glass / Lite**; `menuOpacity`
  (`35`–`100%` on shell, panels, constellation floor & insets; text/icons stay crisp); `transparentBackdrop`
  (live world under a soft violet tint); `atmosphereFx` (nebulae, Nexus waves, dust/comets, Mythical coronae —
  disable to save GPU frames); `treeVignette`; `reducedMotion`; `rememberCamera`; `treeLabels`; **Reset All**.

### Sealed Rune Tomes (world loot)
**Sealed Rune** tablets (`skylla:sealed_rune`, max stack 16, enchant glint when bound) can appear as bonus
loot in **20 vanilla structure chest tables** via Forge's `SealedRuneLootModifier` global loot modifier:
- **Overworld dungeons (8%):** Simple Dungeon, Desert Pyramid, Jungle Temple, Abandoned Mineshaft,
  Shipwreck Treasure → tiers **I–II** (48 runes)
- **Overworld treasure (12%):** Buried Treasure, Woodland Mansion, Pillager Outpost → tiers **I–III** (72 runes)
- **Nether & Ruined Portals (10%):** Nether Fortress, all 4 Bastion chest tables, Ruined Portal → tiers **I–IV** (78 runes)
- **Strongholds (10%):** Library, Crossing, Corridor → tiers **I–III** (72 runes)
- **End Cities & Ancient Cities (14%):** End City Treasure, Ancient City, Ancient City Ice Box → tiers **I, III–V** (79 runes)

- **Right-click** (or `/skylla tome decipher`) deciphers an unowned rune into permanent discovery + ownership
  (`DiscoverySource.EXPLORATION`) with enchant/end-rod particles.
- **Already own that tier or higher?** Deciphering salvages it for **max(25, 35% of effective store price)**
  Runic Coins by default (e.g. Lifesteal I 175 · Stoneguard I 210 · Aegis I 770).
- **Safe by design:** disabled runes, unknown/corrupted seals, disabled salvage, or a full (`Long.MAX_VALUE`)
  coin balance **never consume** the tome. Undiscovered tomes show `Sealed: ???` until deciphered/discovered
  (or `F3+H` advanced tooltips). All 120 bound variants appear in Creative *Tools & Utilities* / Search.

### Other ways to obtain runes (52 discovery rules)
- **Family kill hunts & advancements (base inscription):** every family has both a themed mob hunt and a
  vanilla advancement — e.g. Iron Golems (5%) / *Hidden in the Depths* → Stoneguard; `#minecraft:raiders`
  (1.5%) / *Hero of the Village* → Execution; Blazes (2.5%) / *How Did We Get Here?* → Bloodrush; Elder
  Guardians (12%) / *Beaconator* → Aegis; Strays (3%) / *Light as a Rabbit* → Frostbite; Drowned (1.5%) /
  *Very Very Frightening* → Tempest; Witches (3%) / *Bring Home the Beacon* → Renewal; Wardens (25%) /
  *Totem of Undying* → Undying; Wardens (20%) / *Adventuring Time* → Colossus; Phantoms (2.5%) /
  *Sky's the Limit* → Tailwind; *Monsters Hunted* → Lifesteal; *Free the End* → Shura (full list in
  `src/main/resources/data/skylla/skylla/discovery/`).
- **Mythical V boss keystones (6 rules):** Ender Dragon → Shura V (8%) & Undying V (5%) · Wither →
  Bloodrush V (5%) · Elder Guardian → Aegis V (5%) & Tempest V (4%) · Warden → Colossus V (5%).
- **Tier-aware fallbacks:** undead kills (0.5% default) roll any unowned level-I rune when no undead rule
  targets Lifesteal I; Ender Dragon / Wither / Warden / Elder Guardian kills (4% default) roll unowned
  levels **II–V** weighted **40 / 25 / 20 / 6** when no boss rule targets Shura I — never awarding a tier
  at or below one you already own in that family.
- **Testing / admin:** `/skylla rune unlock skylla:lifesteal [player]` or
  `/skylla tome give <rune> [count] [player]` (permission level 2).

Offensive runes and kill discovery **never** trigger on Armor Stands, FakePlayers, scoreboard teammates,
or your own tamed/owned pets; allied/pet hits never burn Aegis cooldown or get reduced by Stoneguard.

### Commands
- `/skylla profile` — Runic Coin balance and collection summary
- `/skylla rune list` · `/skylla rune info <rune>` · `/skylla rune activate|deactivate|toggle <rune>`
- `/skylla rune buy <rune>` — purchase a rune from the Rune Store
- `/skylla chest list` · `/skylla chest open <tier>` — inspect tiers or open a Rune Chest
- `/skylla tome decipher` — decipher/salvage the Sealed Rune held in your main hand
- `/skylla tome give <rune> [count] [player]` — give bound Sealed Runes (op level 2; drops overflow safely)
- `/skylla sell hand` · `/skylla sell all` — sell held stack or all sellable items (main 36 inventory slots)
- `/skylla value` — inspect held item's base value, per-item payout, stack payout, or rejection reason
- `/skylla coins get` — check balance (`give|take|set` require permission level 2)

## Configuration

Gameplay values live in `skylla-server.toml` (under `config/` for defaults and
`world/serverconfig/skylla-server.toml` per world). As a Forge `SERVER` config, values are owned by the
server and synced to clients automatically.

- `runes`: `requireActivation`, `autoActivateOnUnlock`, `maxActiveRunes` (`-1` = unlimited),
  `showAbilityEffects`, `announceUnlocks`, `maxTotalDamageReductionPercent` (`80.0`, range `50`–`90`)
- `families.<family>` (all 24 families: `lifesteal`, `renewal`, `reaper`, `shura`, `soulbolt`, `undying`,
  `execution`, `bloodrush`, `berserker`, `stoneguard`, `aegis`, `thorns`, `tempest`, `frostbite`, `sunder`,
  `venom`, `wither`, `blight`, `deadeye`, `frenzy`, `tailwind`, `opener`, `spellblade`, `colossus`):
  - `enabled` (`true`), `powerMultiplier` (`1.0`, range `0.0`–`10.0`; scales primary effect across I–V),
    `cooldownMultiplier` (`1.0`, range `0.1`–`10.0`), `allowProjectiles` (per-mechanic default; Deadeye
    always requires projectiles). Single-rune caps are preserved: Stoneguard ≤60%, Aegis ≤85%.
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
  - `salvagePercentOfStorePrice` (`35`, range `0`–`100`)
  - `minimumSalvageCoins` (`25`, range `0`–`1,000,000,000`)

All numeric values are range-validated by Forge and defensively clamped at read time (including NaN
protection) so invalid edits cannot corrupt balances or crash gameplay. Live edits to
`world/serverconfig/skylla-server.toml` (both `Loading` and `Reloading`) re-sync economy/tuning and ability
status to all online players and immediately re-normalize active rune loadouts if `maxActiveRunes` shrinks.

Client-only HUD & UI preferences live in `config/skylla-client.toml` (`[hud]`: `enabled`, `anchor`, `orientation`, `scale`, `compact`, `backgroundOpacity`, `textShadow`, `showTimers`, `showProgress`, `maxChips`, `showReadyCooldowns`, `showSurges`, `showCooldowns`, `showStances`, `hideInDebug`, `offsetX`, `offsetY`; `[ui]`: `menuOpacity`, `transparentBackdrop`, `atmosphereFx`, `treeVignette`, `reducedMotion`, `rememberCamera`, `treeLabels`) and can be edited live via the Rune Menu's tabbed **⚙ Preferences** popover (v0.2.2 TOML files upgrade in place with new keys defaulted). Clients never read `SkyllaConfig`: all displayed stats/odds come from synced `AbilityTuning` / `S2CSyncEconomyPacket` (with pure `RuneCatalog` defaults before login sync).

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
  and prerequisite edges. Coordinates clamp to `[-3600, 3600]`; up to 8 unique parents are kept;
  self-loops, unknown parents, and cycles are repaired deterministically client-side.
- Overrides sync to clients through `S2CSyncEconomyPacket` (protocol `7`) on join/reload. Tree edges are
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
`skylla:runic` (250), `skylla:arcane` (550), `skylla:exalted` (1000), and `skylla:mythical` (1800).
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
./gradlew build                # compiles & reobfuscates build/libs/skylla-0.2.5-forge-1.20.1.jar
./gradlew runGameTestServer    # boots a headless Forge dedicated server and runs 68 SkyllaGameTests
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
  `SkillTreeGraph` + `SkillTreeEdge` + the 72-step relaxation verbatim, and composites that tag's own pixel-art
  sprites with era-specific framing. Re-render with `pip install Pillow numpy` then
  `python3 tools/render_release_trees.py --tags v0.2.5` (OFL Cinzel/Inter fonts bundled in `tools/fonts/`);
  backfill or republish existing releases via the **Release Constellation Art** workflow
  (`.github/workflows/release-art-backfill.yml`).

See [`docs/DEVLOG.md`](docs/DEVLOG.md) for the development log and architectural decisions.

## License

Apache License 2.0 — see [`LICENSE`](LICENSE).
