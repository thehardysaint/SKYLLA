# SKYLLA Development Log

> Tagline: **Discover. Collect. Empower. Transcend.**

This log records verified milestones and architectural decisions so future development can continue
without losing context. Nothing is marked "verified" here until an actual build/test run proves it.

---

## Environment & Repository Inspection (2026-12-06)

- Repository `thehardysaint/Skylla` started from commit `5076704` containing only `LICENSE`
  (Apache-2.0) and `README.md`. All remote branches (`main`, `develop`, `feature/*`) pointed to that
  same empty initial commit. Work is done on `arena/a93df8f5-skylla`.
- Target stack confirmed: **Minecraft 1.20.1**, **Forge 47.4.27**, **ForgeGradle 6.0.24**,
  **Gradle 8.8**, **Java 17**, **official Mojang mappings** (`official` / `1.20.1`).
- Zero external mod/library dependencies beyond Forge itself.
- Sandbox note: the Arena sandbox blocks `maven.minecraftforge.net`, `services.gradle.org`, and Mojang
  CDNs via SNI filtering. Real compilation and headless dedicated-server GameTests therefore run in
  **GitHub Actions** (`.github/workflows/build.yml`), and `.github/scripts/publish_check_log.py`
  publishes the full Gradle log tail into the GitHub CheckRun output via `api.github.com`.

---

## Architectural Decisions

1. **Data-driven rune registry (`rune/`)**
   - `RuneDefinition` holds immutable, locale-independent metadata (translation keys, category, rarity,
     accent color, icon path, default store settings, and an optional `RuneAbility`).
   - `RuneCategories` and `RuneRegistry` are open for new categories/runes without changing persistence,
     networking, commands, or UI. As of v0.2.1, 8 categories and 120 runes (`RuneCatalog`: 24 families × 5
     levels) are registered.
   - Datapacks can override presentation/store metadata in `data/<ns>/skylla/runes/<rune>.json`.
     Datapacks cannot invent rune abilities, preventing "fake" runes with no behavior.

2. **Three distinct rune states (`data/PlayerRuneProfile.java`)**
   - `discovered`: player has deciphered/seen the rune (details visible in collection).
   - `owned`: player can use the rune. Owning always implies discovered (`owned ⊆ discovered`).
   - `active`: rune is currently enabled by the player (`active ⊆ owned ⊆ discovered`).
   - If `requireActivation = false` in server config, every owned rune is effectively active.
   - Unknown rune IDs in NBT are preserved (after repairing subset invariants) so temporarily removing
     an addon never wipes player progress; gameplay checks registration + enabled state before use.

3. **Persistence via Forge Player Capability**
   - Attached to every `Player` (`AttachCapabilitiesEvent<Entity>`) and registered on the mod bus
     (`RegisterCapabilitiesEvent`).
   - Vanilla saves capabilities inside `world/playerdata/<uuid>.dat` on autosave/disconnect/stop —
     **no disk I/O occurs on rune hits or coin transactions**.
   - `PlayerEvent.Clone` calls `reviveCaps()`, copies the full profile on both death and End-return
     dimension changes, then calls `invalidateCaps()`.
   - NBT includes `SchemaVersion = 1` for future migrations, and clamps/repairs corrupted values on load.

4. **Server-authoritative networking (`network/`)**
   - Versioned `SimpleChannel` (`skylla:network`, protocol `1`).
   - Uses `ctx.enqueueWork(...)` + `setPacketHandled(true)` so handlers always execute on the main
     server/client thread (`net.minecraftforge.network.simple.SimpleChannel`).
   - Clients send intent-only packets (`C2SSetRuneActivePacket`); the server re-validates ownership,
     enabled state, `requireActivation`, and `maxActiveRunes`.
   - Client classes live exclusively in `com.hardysaint.skylla.client` and are loaded only through
     `DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ...)` double-lambdas. Client cache clears on logout
     and ignores out-of-order profile revisions.

5. **Combat event selection (`event/CombatEventHandler.java`)**
   - Lifesteal hooks `LivingDamageEvent` at `EventPriority.LOWEST` (skipping canceled events and
     `amount <= 0`). Unlike `LivingAttackEvent`/`LivingHurtEvent`, `LivingDamageEvent` only fires when
     damage actually passes invulnerability/block checks and final reductions — so unsuccessful hits
     (including hurt-invulnerability frames) never heal.
   - Shura hooks `LivingDeathEvent` at `LOWEST` (skipping canceled deaths), resolving the true killer via
     `DamageSource.getEntity()` (covers melee and player-owned projectiles, rejects environmental kills).
   - Both reject non-players, `FakePlayer`s, dead/spectator attackers, and self-damage (`attacker == target`).
   - Healing uses `LivingEntity.heal()`, which never fires damage events (no recursion).

6. **Modular discovery (`discovery/`)**
   - `ProfileService.unlockRune` / `discoverRune` accept a `DiscoverySource` (`ENTITY_KILL`,
     `ADVANCEMENT`, `COMMAND`, `STORE`, `CHEST`, `EXPLORATION`, `QUEST`).
   - Datapack rules in `data/<ns>/skylla/discovery/*.json` support `entity_kill` (by entity IDs and/or
     entity type tag, with `chance_percent`) and `advancement` unlocks.
   - Built-in defaults: undead monster kills track progress & can drop Lifesteal (default 0.5%); boss
     kills (Ender Dragon, Wither, Warden, Elder Guardian) can drop Shura (default 2%); vanilla
     advancements `adventure/kill_all_mobs` → Lifesteal and `end/kill_dragon` → Shura;
     `/skylla rune unlock` provides an immediate op/test unlock path.

---

## Milestone Status

### Milestone 1 — Foundation
- Gradle 8.8 / ForgeGradle 6.0.24 / Forge 47.4.27 build scripts, `mods.toml`, `pack.mcmeta`.
- `Skylla` entry point, `SkyllaConfig` (SERVER config, synced to clients, range-validated + clamped).
- Rune/category/rarity registries, datapack metadata reload listener.
- Player capability + profile model + lifecycle sync + `SimpleChannel` networking.
- `/skylla` command tree (profile, rune list/info/activate/deactivate/toggle, op unlock/discover/revoke, coins).

### Milestone 2 — First Two Runes (Lifesteal & Shura)
- `LifestealAbility` (default 0.5 HP per successful hit) and `ShuraAbility` (default 2% on valid kill,
  configurable `FULL` / `PERCENT_OF_MAX` / `FLAT` healing).
- Subtle server-side vanilla particles/sounds + Shura actionbar cue (no client-only classes on server).
- 32×32 pixel-art medallion icons (`lifesteal`, `shura`, `rune_unknown`) generated reproducibly by
  `tools/generate_rune_icons.py`.
- `SkyllaGameTests` (`src/test/java`) running on a real headless Forge dedicated server via
  `runGameTestServer`, plus 3×3×3 NBT template generated by `tools/gen_structure_nbt.py`.

### Build / Test History
- Run `47620179761` (commit `4602d65`): initial CI compile surfaced 2 errors (`MessageBuilder.consumer`
  signature) and deprecation warnings (`ResourceLocation` constructors, static mod context getters).
- Run `47620763252` (commit `dc24de4`): all deprecation warnings resolved via
  `ResourceLocation.fromNamespaceAndPath` / `parse` and constructor-injected `FMLJavaModLoadingContext`;
  packet context import corrected to `NetworkEvent.Context` used by `network.simple.SimpleChannel`
  (the legacy `network.SimpleChannel` uses a different context type).
- Run `47624000518` (commit `f4f0061`): **PASS** —
  - `./gradlew build`: `BUILD SUCCESSFUL` (0 errors, 0 mod-code warnings), reobfuscated
    `build/libs/skylla-0.1.0.jar` (93,481 bytes) uploaded as CI artifact.
  - `./gradlew runGameTestServer`: real headless Forge 1.20.1-47.4.27 dedicated server booted with
    `SKYLLA 0.1.0 | DONE`, loaded 2 built-in advancement discovery rules, no client-only classloading
    errors, and reported **`All 11 required tests passed :)`**:
    1. `config_defaults_loaded`
    2. `profile_invariants_and_activation_rules`
    3. `profile_nbt_round_trip_and_corruption_repair`
    4. `player_clone_preserves_profile`
    5. `coin_math_rejects_invalid_and_never_overflows`
    6. `rune_math_probability_and_heal_bounds`
    7. `lifesteal_requires_ownership_and_activation` (real `LivingEntity.hurt()` calls)
    8. `lifesteal_rejects_unsuccessful_and_self_hits_and_clamps_max`
    9. `shura_rejects_unowned_inactive_and_environmental_kills`
    10. `shura_restores_full_health_when_procced`
    11. `entity_kill_discovery_tracks_progress`

- Run `47624244486` (commit `f6a5370`): **PASS** — clean rebuild with `actions/cache@v6` split
  restore/save; `./gradlew build` (53s, 0 warnings/errors) and all 11 GameTests passed (1m17s).

---

## v0.0.1 Release & Milestone 3 — Rune Menu (2026-12-06)

### Changes
- **Mythical rarity:** added `RuneRarity.MYTHICAL` (sort order 5, above Legendary; rose-violet `0xF45B9A`,
  `LIGHT_PURPLE` chat format) and reassigned **both Lifesteal and Shura** to Mythical.
- **Version & artifact naming:** `mod_version=0.0.1`; `jar.archiveClassifier = "forge-${minecraft_version}"`
  → `skylla-0.0.1-forge-1.20.1.jar`. Added `skylla_logo.png` (128×128, wired in `mods.toml`) and `pack.png`
  (64×64), plus Mythical crown stars on the Lifesteal/Shura icons via `tools/generate_rune_icons.py`.
- **Milestone 3 — Rune Menu (`L`):**
  - `SkyllaKeyBindings` registers `key.skylla.open_menu` (`GLFW_KEY_L`, `IN_GAME`, category `SKYLLA`) via
    `RegisterKeyMappingsEvent` on the mod bus; `SkyllaClientEvents` consumes clicks on `ClientTickEvent`.
  - `RuneMenuScreen`, `RuneMenuButton`, `RuneTheme`: charcoal/violet vanilla+ GUI with Runic Coin header
    (hover for lifetime earned/spent), collection/active counters, category tabs generated **only** for
    categories containing registered runes, scissored + draggable-scrollable rune list, ↑/↓ keyboard
    navigation, `???` silhouette state for undiscovered runes (stats hidden, discovery hint shown),
    lore tooltips, live synced config stats, and server-validated Activate/Deactivate via
    `C2SSetRuneActivePacket`. No stub Store or Chest buttons.
  - Server datapack overrides are only consulted on the client when hosting an integrated server; on
    dedicated servers the authoritative server validates activation and reports rejections in chat.
- **Bug fixes / hardening:**
  - Wired `ClientProfileCache.clear()` to `ClientPlayerNetworkEvent.LoggingOut` (previously uncalled —
    switching servers could leave a stale higher `revision` and drop fresh syncs).
  - `DiscoveryService.onEntityKilledByPlayer` now tracks `syncedRevision` so a kill that increments
    progress *and* unlocks a rune sends a single `S2CSyncProfilePacket` instead of two.
  - `/skylla rune activate|deactivate|toggle` now prints explicit chat success/failure feedback with the
    rune's formatted name (previously silent apart from the transient actionbar cue).
  - `RuneTriggerEffects.clearAll()` invoked on `ServerStoppedEvent` so FX throttle timestamps never leak
    between integrated-server worlds.
  - `tools/check_static.py` now also rejects `org.lwjgl.*` imports outside `client` packages and verifies
    every literal `Component.translatable("...")` key exists in `en_us.json`.
- **CI / Release automation:**
  - `build.yml` runs `check_static.py` before Gradle and sets `if-no-files-found: error` on jar upload.
  - `release.yml` triggers on `v*` tags (or `workflow_dispatch`), validates `releases/v<version>/release-notes.md`
    and `gradle.properties` `mod_version` against the tag, runs static checks + `build` + `runGameTestServer`,
    verifies `skylla-<version>-forge-<mc>.jar` exists, and publishes via
    `softprops/action-gh-release@v2`.
  - ForgeGradle cache key hashes `build.gradle`, `settings.gradle`, and `gradle-wrapper.properties` (not
    `gradle.properties`) so version bumps reuse the decompiled MC/Forge & asset cache.

### v0.0.1 Build / Test History
- Run `47627129172` (commit `60d09df`): **PASS** —
  - `python3 tools/check_static.py`: 44 Java classes checked, 0 errors/missing lang keys.
  - `./gradlew build`: `BUILD SUCCESSFUL` on first CI compile of M3 client GUI, 0 check-run annotations;
    produced reobfuscated `build/libs/skylla-0.0.1-forge-1.20.1.jar` (116,268 bytes).
  - `./gradlew runGameTestServer` (1m16s): headless Forge 1.20.1-47.4.27 dedicated server booted cleanly
    (0 client-classloading errors) and reported **`All 12 required tests passed :)`** — the original 11
    tests plus `mythical_rarity_and_rune_registry`.

### v0.0.1 Release History
- PR #1 (`arena/a93df8f5-skylla` → `main`): merged at `ffec0a1` after runs `47627556321` (push) and
  `47627559400` (PR) passed (12/12 GameTests, 55s build with reused FG cache).
- Release run `47627876151` (tag `v0.0.1` on `ffec0a1`): **PASS** — 12/12 GameTests, published
  `skylla-0.0.1-forge-1.20.1.jar` (116,268 bytes) to GitHub Release `v0.0.1`.

---

## Milestone 4 — Economy: Rune Store & Item Selling (v0.0.2, 2026-12-06)

### Architecture & Changes
- **Network protocol bumped to `2`:**
  - `C2SPurchaseRunePacket(runeId)` — intent only; server resolves price and executes atomically.
  - `C2SSellItemsPacket(mode, slot)` — `SELL_ONE` / `SELL_STACK` / `SELL_ALL_VALUABLES`; no client count
    or price is trusted. Out-of-range slots are rejected on the server as `INVALID_SLOT`.
  - `S2CSyncEconomyPacket` — authoritative store listings (`runeId`, `price`, `purchasable`, `enabled`,
    `discoveryHintKey`), effective post-blacklist item base values, blacklist items/tags, and selling
    rule flags/multiplier. Sent via `OnDatapackSyncEvent` (login + `/reload`) and `ModConfigEvent.Reloading`
    (`ServerLifecycleHooks.getCurrentServer()`), with defensive decode bounds.
- **`EconomyService` (server-only mutation entry):**
  - `purchaseRune`: validates store toggle → registration → `RuneMetadataService.isEnabled` →
    `isStorePurchasable` → `!isOwned` → atomic `trySpendCoins` + `unlock` (+ optional auto-activate),
    single `S2CSyncProfilePacket`, chat receipt + actionbar + subtle enchant particles/level-up chime.
  - `sellSlot` / `sellAllValuables`: validates selling toggle, creative/spectator guard, 2-tick per-player
    rate limit (cleared on logout/stop), live inventory re-read across all 36 main+hotbar slots, full-balance
    guard, `Inventory.setChanged()` + `containerMenu.broadcastChanges()`, saturating `addCoins`, single sync.
- **`ItemValueService` + `SellValueReloadListener`:**
  - Priority: config exact item → config `#tag` (max) → datapack exact item → datapack `#tag` (max) →
    curated vanilla defaults → 0. Blacklist (config + datapack) always wins.
  - Always rejects bundles/containers with root `Items` or non-empty `BlockEntityTag`.
  - Enchanted items rejected when `allowEnchantedItems=false`; damaged items rejected when
    `allowDamagedItems=false` or scaled by remaining durability when `scaleByDurability=true`
    (minimum 1 coin per valued item when multiplier > 0; zero/NaN multiplier pays 0 and is never consumed).
  - `quoteWithRules(...)` is a pure evaluator shared by the server and `ClientEconomySnapshot` previews.
- **GUI (`RuneMenuScreen`):**
  - Top view switcher: **Collection** · **Rune Store** · **Sell** (tabs rebuilt in `tick()` on economy sync).
  - Store reveals purchasable runes with exact prices, affordability/missing/balance-after lines.
  - Sell renders the real 9×4 main+hotbar inventory (`renderItem`/`renderItemDecorations`), dims unsellable
    items, marks sellable ones with a gold pip, appends SKYLLA quotes to full vanilla tooltips
    (`GuiGraphics.renderTooltip(font, lines, tooltipImage, stack, x, y)`), and supports select / R-click
    sell-1 / Shift+L-click sell-stack / Sell All Valuables.
- **Commands:** `/skylla rune buy <rune>`, `/skylla sell hand`, `/skylla sell all`, `/skylla value`.
- **Bug fix:** `RuneMetadataService.isEnabled` now honors `SkyllaConfig.runeEnabled` (`runes.<rune>.enabled`),
  so config-disabled runes cannot be unlocked, activated, or purchased.
- **Static checks & release hardening:** `check_static.py` now validates all SKYLLA lang-key string literals
  (including enums) and uses a balanced-parenthesis scanner to verify `Component.translatable("key", ...)`
  argument counts against `en_us.json` placeholders (caught two `%s` order bugs during M4). `release.yml`
  now inspects jar manifest, `mods.toml`, lang JSON, icons, and core classes with Python `zipfile` before upload.

### v0.0.2 Build / Test History
- Run `47632595949` (`9495e6b`): static checks passed; compile failed on `C2SSellItemsPacket` using a
  value-returning switch expression inside a `Runnable` (`sellSlot` returns `SaleSummary`). Fixed in `1b92c53`
  by using a block lambda with a switch statement.
- Run `47632733591` (`1b92c53`): compile/jar passed (0 warnings); 13/15 GameTests passed — surfaced two real
  1.20.1 behaviors:
  1. `#minecraft:shulker_boxes` exists only as a **block** tag in 1.20.1 → added `ItemValueService.matchesTag`
     (item tag OR block tag for `BlockItem`s) and unified tag IDs as `ResourceLocation` across server/packet/client.
  2. `ServerPlayer.setGameMode` calls `onUpdateAbilities()` → `connection.send(...)` (NPE on unconnected test
     players), and `ServerPlayer.isCreative()` reads `ServerPlayerGameMode` rather than `abilities.instabuild`.
     Extracted pure `EconomyService.saleModeRejection(creative, spectator, allowCreative)` and verified all
     four combinations directly plus a full 64-diamond survival stack sale (1,600 coins).
- Run `47633151459` (`5762231`): 14/15 GameTests passed (block-tag fix verified).
- Run `47633444294` (`dc62c92`): **PASS** — static checks (57 classes), `./gradlew build` (0 check-run
  annotations), and **`All 15 required tests passed :)`** on headless Forge 1.20.1-47.4.27 dedicated server;
  reobfuscated `skylla-0.0.2-forge-1.20.1.jar` uploaded as CI artifact.

### Known Limitations / Not Yet Implemented (v0.0.2)
- **Manual client GUI / multiplayer playtest:** headless CI cannot open an OpenGL window or drive mouse
  input; server-side economy logic, client preview math, and packet serialization are covered by GameTests,
  while visual/interactive client QA remains for Milestone 6.
- **Milestone 5 (Chests):** five-tier Rune Chests, cashback tables (rune OR 0/20/50% cashback), and
  opening UI are not built yet *(superseded by v0.0.3 below)*.

### Recommended Next Milestone (as of v0.0.2)
**Milestone 5 — Rune Chests (server-resolved loot/cashback + Chest view in `L` menu)**, followed by
**Milestone 6 — In-client & multiplayer manual QA**.

---

## Milestone 5 — Rune Chests (v0.0.3)

### Scope & Architecture
- **`ChestTier` / `ChestOutcome` / `ChestOpenResult`:**
  - `ChestTier(id, price, enabled, accentColor, runeWeights, cashback0Weight, cashback20Weight,
    cashback50Weight, duplicateCashbackPercent)` validates bounds (`price >= 0`, non-negative weights,
    duplicate refund percent in `[0, 100]`) and resolves icon/name keys (`textures/gui/chests/<path>.png`,
    `chest.<namespace>.<path>`).
  - `ChestOutcome` is either `runeUnlocked(runeId)` or `cashback(coins, percent, duplicateRefund)`.
- **`ChestReloadListener` (`data/<namespace>/skylla/chests/*.json`):**
  - Built-in tiers: `worn` (100), `runic` (250), `arcane` (550), `exalted` (1000), `mythical` (1800).
  - Validates hex `#RRGGBB` color, weights in `[0, 1_000_000]`, `duplicate_cashback_percent` in `[0, 100]`,
    known registered rune IDs, and positive total weight. Invalid files are logged & skipped without
    discarding valid sibling tiers. Tiers are sorted by price then ID for deterministic UI/command order.
- **`ChestService` (server-authoritative):**
  - `effectiveTotalWeight` / `eligibleRuneWeights` filter to registered AND `RuneMetadataService.isEnabled`
    runes *before* `trySpendCoins`, so config-disabled runes never silently skew odds and an empty table
    rejects (`EMPTY_TABLE`) without touching balance or `totalCoinsSpent`.
  - Single uniform roll (`nextLongBounded` handles bounds > `Integer.MAX_VALUE`): rune unlock (with
    optional auto-activation) OR exact 0% / 20% / 50% cashback (`percentOf` uses quotient/remainder split
    so `Long.MAX_VALUE * percent` cannot overflow). Owned rune rolls convert to `duplicateCashbackPercent`
    (default 50%) cashback.
  - 5-tick per-player rate limit (`LAST_OPEN_TICK`), cleared on logout/server stop; single
    `ProfileService.sync` per mutation; tier-specific particles/sounds (challenge toast + enchant/soul for
    runes, amethyst chime + end rod for cashback, soul escape + ash for 0%).
- **Networking (protocol `3`, ids `0..6`):**
  - `5 = C2SOpenChestPacket(tierId)`, `6 = S2CChestOpenedPacket(tierId, runeUnlocked, runeId?, cashbackCoins,
    cashbackPercent, duplicateRefund)`. Decoder guards malformed `runeUnlocked=true` without `runeId` by
    degrading to a harmless 0% reveal instead of throwing.
  - `S2CSyncEconomyPacket` now carries `chestsEnabled` and bounded `List<ChestTierInfo>` (≤256 tiers, ≤4096
    rune weights each) on login, `/reload`, and config reload.
- **GUI (`RuneMenuScreen` — 4 views: Collection · Store · Chests · Sell):**
  - Unified list scrolling/keyboard math via `listRowHeight()` / `listEntryCount()` (`CHEST_ROW_H = 30`).
  - Chest list: 16×16 tier icon, name, price (color-coded by affordability), and rune % when space permits.
  - Detail panel: 32×32 tier medallion, cost, projected balance/missing coins, description, exact
    effective drop odds per rune (with `Owned` badge), cashback bands, duplicate refund rule, and a live
    10-second reveal banner driven only by `S2CChestOpenedPacket` (never client-rolled).
  - Open button has a 6-tick client cooldown matching the server's 5-tick guard and shows explicit
    disabled reasons (syncing, chests disabled, tier disabled, empty table, missing coins, opening).
  - Custom datapack chest icons fall back to `rune_unknown.png` if missing so `/reload` never crashes GUI.
- **Assets:** `tools/generate_rune_icons.py` now generates `worn`, `runic`, `arcane`, `exalted`, and
  `mythical` (crowned) 32×32 pixel-art chest medallions on the same charcoal-stone SKYLLA identity.
- **Commands:** `/skylla chest list`, `/skylla chest open <tier>` (tab-completes enabled tier IDs).
- **GameTests (+3 → 18 total):**
  - `rune_chest_datapack_tiers_and_math`: 5 tiers loaded/ordered, Mythical guaranteed rune table,
    `percentOf` exactness up to `Long.MAX_VALUE`, `nextLongBounded` > 2^31.
  - `rune_chest_weighted_rolls_and_duplicate_protection`: 20,000 seeded Worn rolls within ±200 of
    expected counts (emulated `java.util.Random` locally: 2386 / 607 / 8961 / 5002 / 3044), deterministic
    duplicate refunds on Mythical, dead-table rejection.
  - `rune_chest_atomic_open_rate_limit_and_packets`: unknown/insufficient rejection leaves coins & spent
    untouched; 8 funded Mythical opens (zero probabilistic flakiness: open #1 guaranteed unlock, every
    post-ownership open guaranteed 900-coin refund), same-tick rate limit, packet round-trips including
    malformed reveal guard and synced `ChestTierInfo`.
- **Static checks & release hardening:** `check_static.py` validates `chest.skylla.*` literals (caught a
  dynamic `"chest." + ...` concatenation in `SkyllaCommand`, refactored to `ChestTier.translationKey()`).
  `release.yml` verifies all 5 chest PNGs, parses all 5 chest datapack JSONs, and checks chest classes.

### v0.0.3 Build / Test History
- Run `47636945312` (`df276bf`): static checks (64 classes) and `compileJava`/`jar`/`assemble` passed with
  0 main-code warnings; `compileTestJava` failed because `ChestService.nextLongBounded` was package-private
  while called from `SkyllaGameTests`. Fixed in `7088430` by making it `public`.
- Run `47637106586` (`7088430`): **PASS** — static checks (64 classes), `./gradlew build`
  (`BUILD SUCCESSFUL in 24s`, 0 compiler/code annotations; sole annotation is Gradle's own version notice),
  server log `Loaded 5 SKYLLA Rune Chest tier(s)`, and **`All 18 required tests passed :)`**
  (`BUILD SUCCESSFUL in 1m 4s`) on headless Forge 1.20.1-47.4.27 dedicated server.
- PR #3 (`d5b66ff`) merged into `main` @ `6c4d4a78b5e90afdbbf17acd3a68c72e1489405a` after green PR check.
- Release run `47637619674` (tag `v0.0.3` on `6c4d4a7`): **PASS** — all steps green (static checks, build,
  18/18 GameTests, inline `zipfile` verification of manifest/`mods.toml`/lang/all 5 chest PNGs/all 5 chest
  datapack JSONs/chest classes, SHA-256 checksum, GitHub Release upload). Published
  `skylla-0.0.3-forge-1.20.1.jar` (223,626 bytes).

### Known Limitations / Not Yet Implemented (v0.0.3)
- **Manual client GUI / 2-player dedicated-server playtest (M6):** headless CI cannot open an OpenGL
  window or verify real client rendering/mouse feel; server roll logic, atomic coin/rune mutations,
  effective odds math, and packet round-trips are covered by GameTests.

---

## Milestone 7 — Rune Roster Expansion & Open/Closed Ability Refactor (v0.1.0)

### Scope & Architecture
- **Open/closed `RuneAbility` contract:**
  - Added `isOffensive()`, `allowsProjectiles()`, `statLines()` (common `Component`s reading clamped
    server-synced config), and defensive `onDamaged(victim, livingSource, LivingDamageEvent)`.
  - `CombatEventHandler`, `RuneMenuScreen.drawRuneDescriptionAndStats`, and `/skylla rune info` no longer
    contain any `LIFESTEAL_ID` / `SHURA_ID` branches — any future rune automatically gets live stat
    display, projectile policy, and combat dispatch.
  - **Bug fix:** `CombatEventHandler.onLivingDamage` previously returned early when
    `resolvePlayerAttacker` was null, which would have skipped defensive runes on mob attacks. Offensive
    and defensive passes are now independent; defensive pass runs for `ServerPlayer` victims struck by any
    other `LivingEntity` damage source (rejects void/self/spectator/dead/FakePlayer).
- **Generic config lookups:** `SkyllaConfig` registers `RUNE_ENABLED_FLAGS` and `RUNE_STORE_PRICES` maps
  (initialized in textual order before the spec static block) so `runeEnabled` / `defaultStorePrice` work
  for any rune while preserving every existing `skylla-server.toml` key.
- **New categories & runes (6 runes / 4 categories total):**
  - `Fury` (`0xF0783C`, sort 30):
    - **Execution** (Rare, 800 coins): `+25%` damage vs living targets with pre-hit HP ≤ `30%` of max;
      melee-only by default (`allowProjectiles=false`); rate-limited crit/ember FX.
    - **Bloodrush** (Epic, 1,200 coins): valid kills apply Speed II (`speedAmplifier=1`) + Strength I
      (`strengthAmplifier=0`) for `5.0s` (100 ticks); `applyOrRefresh` never downgrades a higher amplifier
      or shortens an equal/stronger longer-lasting external potion effect.
  - `Bulwark` (`0x6FB7D6`, sort 40):
    - **Aegis** (Legendary, 2,200 coins): absorbs `50%` (hard cap 90%) of a hit ≥ `25%` of victim max HP,
      then `20.0s` (400 ticks) per-player server cooldown; registered before Stoneguard so heavy-hit
      detection sees pre-Stoneguard damage; cooldown resets on death (`PlayerEvent.Clone.isWasDeath()`),
      logout, and server stop; 0% absorb never consumes cooldown.
    - **Stoneguard** (Uncommon, 600 coins): passive `10%` (hard cap 80%) living-attacker damage reduction;
      silent (no per-hit FX spam).
  - Pure math added to `RuneMath`: `isAtOrBelowHealthPercent`, `isHeavyHit`, `amplifyDamage`,
    `reduceDamage`, `clampPercent`, shared `formatDecimal` (all NaN-safe and bounded).
- **Economy / chest / discovery integration:**
  - All 5 chest tables rebalanced so `sum(runes) + sum(cashback_weights) == 100` exactly:
    Worn 28% rune · Runic 45% · Arcane 60% · Exalted 80% · Mythical 100% (Execution 15 / Bloodrush 20 /
    Lifesteal 20 / Aegis 15 / Shura 30). Duplicate refund stays 50%.
  - 8 new datapack discovery rules (10 total): Iron Golem 5% + *Hidden in the Depths* → Stoneguard;
    `#minecraft:raiders` 1.5% + *Hero of the Village* → Execution; Blaze 2.5% + *How Did We Get Here?* →
    Bloodrush; Elder Guardian 12% + *Beaconator* → Aegis.
- **Network protocol `4`:** bumped from `3` because v0.0.3 clients lack the new rune IDs and would
  silently omit unknown runes from effective chest-odds display against a v0.1.0 server.
- **UI:** category filter tabs now wrap across multiple rows (`≥56px` per tab, 20px row stride), use
  compact labels when narrow, and render category description tooltips on hover — ready for 10 categories.
- **Assets:** 4 new symmetric 32×32 medallions (`execution` ember double-axe, `bloodrush` surging flame
  burst, `aegis` golden kite shield with centered radiant star, `stoneguard` crenellated steel tower
  shield) generated via `_mirror_halves` (strict 22×11 validation caught a 23-row & 10-char mistake locally).
- **Static checks & release hardening:**
  - `check_static.py` now validates dynamically constructed lang keys + icons for every built-in rune
    (`rune.skylla.<id>{,.desc,.lore,.hint}`), category (`rune_category.skylla.<id>{,.desc}`), and chest
    tier (`chest.skylla.<id>{,.desc}` + PNG + registered rune references).
  - `release.yml` verifies all 7 rune PNGs, all 6 ability classes, all 10 discovery JSONs, and asserts every
    built-in chest's weights sum to 100 with valid rune references.
- **GameTests (+4 → 22 total):**
  - Updated registry (6 runes, rarities, prices, non-empty `statLines`), store listing count (6), Worn
    20k-roll distribution (all 5 runes + 3 cashback bands; tolerances >8σ against `Map.copyOf` salt),
    Mythical atomic opens (full pool owned check), Arcane synced odds (60%).
  - `execution_amplifies_only_weakened_targets`: pure math, inactive/healthy/30%-threshold/projectile
    behavior, real `Cow.hurt` (zombies have 2.0 natural armor pre-`LivingDamageEvent`), raider-tag tracking.
  - `bloodrush_kill_surge_refreshes_without_downgrading`: unowned no-op, Speed II + Strength I 100 ticks,
    external Strength II (300 ticks) preserved while expiring Speed II (40 ticks) refreshes to 100.
  - `stoneguard_and_aegis_mitigate_heavy_hits_with_cooldown`: 10→9 Stoneguard, 4→3.6 light hit (no CD),
    10→4.5 heavy combo (400-tick CD), cooldown hit 10→9, void/self bypass, real `player.hurt` 20→16.4 HP.
  - `multiplayer_pvp_isolation_and_death_clone_after_chests`: 2-player PvP Lifesteal/Execution/Stoneguard
    ownership isolation, independent chest cooldowns & balances, inventory-sale isolation, death `Clone`
    preserving coins/runes/activations and resetting Aegis cooldown.

### v0.1.0 Build / Test History
- `d8f939c` (Build `47640944137`): `build` + static checks passed (`68 Java classes`); GameTests 19/22.
  Three test-harness issues surfaced (not production logic):
  1. Cows have 10 max HP by default, so `6.0/10.0 = 60%` was above Execution's 30% threshold → set
     `Attributes.MAX_HEALTH` base value to `20.0` on the Cow before `setHealth(6.0F)`.
  2. `ServerPlayer.onEffectAdded` dereferences `this.connection` without a null check → unconnected mock
     players NPE when applying potion effects. Guarded `BloodrushAbility.onValidKill` with
     `killer.connection == null`, extracted pure `shouldApplyOrRefresh(...)`, and widened `applyOrRefresh`
     to `LivingEntity` so real effect add/refresh/no-downgrade runs on a live Cow.
  3. Unplaced mock `ServerPlayer.hurt()` returns `false` (never registered via `PlayerList.placeNewPlayer`)
     → `MinecraftForge.EVENT_BUS.post(LivingDamageEvent(player, ...))` already exercises the real ASM-
     registered `CombatEventHandler` on a `ServerPlayer`; added direct static handler assertion too.
- `35103cf` (`47641811385`) → `4095b46` (`47642289793`) → `ba28abd` (`47642786732`): Execution &
  Stoneguard/Aegis green (21/22); Bloodrush test-setup bug remained because `addEffect(Speed II, 40)`
  on top of Speed II @ 100 merges via `MobEffectInstance.update` (`max(100, 40)`), leaving 100 ticks.
  Seeded the expiring effect via `removeEffect` first; `applyOrRefresh` replaces via `removeEffect` +
  `addEffect` rather than depending on 1.20.1 `hiddenEffect` merge return semantics.
- `28cd956` (Build **`47643038339`**): **PASS** — static checks, `./gradlew build`
  (`skylla-0.1.0-forge-1.20.1.jar`, 243,508 bytes), and **22/22 GameTests** on headless Forge dedicated
  server. Milestone 7 verified in CI; only manual OpenGL GUI / human 2-player playtest remain outside CI.

### Known Limitations / Not Yet Implemented (v0.1.0)
- **In-client OpenGL visual QA & human 2-player playtest (M6):** server-side PvP, defense, buffs, chest
  rolls, economy isolation, and death cloning are now covered by automated dedicated-server GameTests;
  visual layout/mouse feel in a real game window still requires a local Minecraft client.

---

## Milestone 8 — v0.1.1: Sealed Rune Tomes, Status HUD, Search & Audit Hardening

### Full-Codebase Audit Findings & Fixes
- **Aegis stat-line swap:** `AegisAbility.statLines()` passed `(absorb%, trigger%, cd)` into a template
  expecting `(trigger%, absorb%, cd)`. Fixed and locked down by `ability_tuning_sync_and_stat_lines_match_server`.
- **Client local-config desync (dedicated servers):** `RuneMenuScreen`, `RuneAbility.statLines()`,
  `allowsProjectiles()`, HUD bars, and Sealed Rune tooltips read the client's local `SkyllaConfig`.
  Introduced immutable `rune/ability/AbilityTuning` (clamped `FriendlyByteBuf` codec) carried by
  `S2CSyncEconomyPacket`. `RuneAbility` now exposes `statLines(AbilityTuning)` and
  `allowsProjectiles(AbilityTuning)` (no-arg overloads delegate to `fromServerConfig()` for server commands).
  `check_static.py` rejects any `SkyllaConfig` reference in `client/` outside `ClientEconomySnapshot`'s
  audited pre-sync fallback.
- **Profile `revision` loss:** `PlayerRuneProfile.revision` was omitted from NBT and overwritten by
  `copyFrom`. Persisted as `Revision` and copied monotonically (`Math.max(this.revision, other.revision)`).
- **Non-determinism & modulo bias:**
  - `Map.copyOf` iteration order varies across JVMs due to hash salt — replaced in `ChestTier.runeWeights`
    (sorted `LinkedHashMap`) and `S2CSyncEconomyPacket` chest decode (`unmodifiableMap(LinkedHashMap)`).
  - `ChestService.nextLongBounded` used `(nextLong() & MAX) % bound` for `bound > Integer.MAX_VALUE`;
    replaced with power-of-two bit masking + JDK signed-overflow rejection sampling.
  - `ChestService.cashbackProbabilities` and client odds now exclude disabled/unregistered runes
    (`effectiveTotalWeight` / `effectiveRuneChancePercent`); overflow-safe `percentOf` used for previews.
- **Discovery fallback coupling:** any datapack kill rule suppressed *both* Lifesteal and Shura fallbacks.
  Rewrote `DiscoveryService`: rules sorted by `(source.ordinal(), id)`, at most one datapack roll per rune
  per kill, per-rune `datapackRuneTargets` fallback suppression, `advancementDiscoveryEnabled` gate.
- **Combat exploits:** `CombatEventHandler.isValidOffensiveTarget` rejects `ArmorStand`, `FakePlayer`,
  `owner.isAlliedTo(target)` (scoreboard teams), and `OwnableEntity` owned by the attacker. Defensive
  Aegis/Stoneguard ignore allied/owned/ArmorStand/FakePlayer attackers (allies cannot burn Aegis CD).
- **Lifecycle & commands:** `/skylla chest open` double-chat removed; `[L]` hardcode made rebind-safe;
  `Skylla` handles `ModConfigEvent.Loading` + `Reloading` (re-syncs economy, ability status, and
  re-normalizes active runes if `maxActiveRunes` shrinks); `ChestTier.icon()` uses tier namespace.

### Sealed Rune Tomes (Part B)
- `SkyllaItems.SEALED_RUNE` (`stacksTo(16)`, `Rarity.RARE`): NBT `SkyllaRune`, enchant foil when bound,
  spoiler-safe tooltip via `DistExecutor.unsafeCallWhenOn` (returns nullable `T`, **not** `Optional`),
  protected by default `skylla:sealed_rune` sell blacklist. 16×16 symmetric tablet sprite generated by
  `tools/generate_tome_icon.py` (strict row-width/palette/symmetry assertions).
- `TomeService.decipher` / `use`: unlocks via `ProfileService.unlockRune(..., EXPLORATION)` or salvages
  duplicates via `ProfileService.addCoins(..., CoinReason.TOME_SALVAGE)` at
  `max(minimumSalvageCoins, floorPercent(storePrice, salvagePercent))` (default `max(25, 35%)`).
  Consumes 1 item + awards `Stats.ITEM_USED` only when `DecipherResult.changed()` is true.
- `RuneLootRule` + `RuneLootReloadListener` (`data/<ns>/skylla/loot/*.json`) + `RuneLootService` +
  `SealedRuneLootModifier` (Forge `LootModifier` with `ObjectArrayList<ItemStack>`, `codecStart`,
  `context.getQueriedLootTableId()`, `LootContext.getRandom()`). 5 built-in rules cover 20 vanilla chest
  tables (8%–14%), skipping disabled/unknown runes and capping effective chance at `1.0`.
- `/skylla tome decipher` (main hand) and `/skylla tome give <rune> [count] [player]` (op 2, batched ≤16,
  drops overflow at feet via `target.drop(stack, false)`). Creative tab population via
  `BuildCreativeModeTabContentsEvent` (`TOOLS_AND_UTILITIES`).

### Ability HUD, Search & GUI Polish (Part C)
- `S2CSyncRuneStatusPacket` (protocol `5`, packet id 7) + `RuneStatusService`: event-driven only (login,
  respawn, dimension change, Aegis proc, config reload). `ClientRuneStatusCache.computeRemainingTicks`
  clamps clock regressions safely.
- `SkyllaHudOverlay` (`RenderGuiOverlayEvent.Post` on `VanillaGuiOverlay.HOTBAR.id()`): Aegis Ready/CD chip
  and Bloodrush surge chip above bottom-right hotbar; controlled by `SkyllaClientConfig`
  (`skylla-client.toml`). `HudStatusMath` uses exact integer ceiling-tenths formatting (avoids `199/20.0`
  formatting as `9.9s`) and matches Bloodrush effects by exact amplifier + surge duration window.
- `RuneListFilter` (pure, headless-testable): spoiler-safe search (hidden name/ID/rarity excluded when
  undiscovered) + Default/Status/Rarity/Name/Price sorts (Collection owned/active first; Store unowned first).
- `RuneMenuScreen`: borderless themed `EditBox` + sort cycling button; search focus consumes keybind keys
  (`L`/`E`) while typing (`Esc`/`Enter` unfocuses); `tick()` rebuilds Sell on economy sync; chest reveal
  matched by `tierId`; scissored wheel-scrollable chest odds table with dedicated scrollbar; compact stacked
  Sell layout when `panelW < 292` prevents negative `detailW`.

### Verification Expansion
- `tools/check_static.py`: PNG signature + IHDR dimensions, client `SkyllaConfig` ban, item
  model/layer0/lang/blacklist checks, GLM manifest checks, world-loot rule schema & rune-reference checks.
- `SkyllaGameTests`: 22 → **33** tests (+11 covering tomes, GLM loot rules & live `LootDataManager` table
  validation, anti-farming, discovery isolation, NBT/monotonic revision, `AbilityTuning` wire/stat lines,
  `RuneListFilter`, HUD math, and `nextLongBounded` uniformity/effective cashback).
- `release.yml`: asserts all new v0.1.1 classes, item model/texture, GLM JSONs, and 5 world-loot JSONs.

### v0.1.1 Build / Test History
- `a1af542` (Build `47652848021`): static checks (`86 Java classes`), `:compileJava`, `:jar`, `:reobfJar`
  all passed on first attempt; `:compileTestJava` failed on 3 test-harness method names
  (`ItemStack.hasFoil()`, `PlayerRuneProfile.saveNBT()` / `loadNBT(CompoundTag)`).
- `9421c91` (Build `47653028532`): build + server boot passed (`Loaded 5 SKYLLA world-loot rule(s)`);
  GameTests **31/33**. Two issues surfaced:
  1. `PlayerRuneProfile.loadNBT` had a trailing `touch()` so `saveNBT` → `loadNBT` bumped `revision` 2 → 3.
     Fixed: clean loads preserve the exact saved revision; invariant-repairing loads bump by 1.
     Also made `touch()` saturate at `Long.MAX_VALUE` instead of wrapping negative.
  2. `RuneListFilter` STATUS test failed; switched boxed `Boolean` comparators to primitive `comparingInt`
     ranks and added ordered-list diagnostics to the assertion.
- `87e5c08` (Build `47653515504`): GameTests **31/33**; diagnostics proved both remaining failures were
  test-harness mistakes, not production logic:
  1. Test passed `Set<ResourceLocation>::contains` as `Predicate<RuneDefinition>` (always `false` for
     `RuneDefinition` arguments) → changed to `def -> owned.contains(def.id())`.
  2. `copyFrom` intentionally calls `touch()` after `Math.max(this.revision, other.revision)` so cloned
     players invalidate stale client revisions (`newerRev + 1`, not `newerRev`) → updated assertion and
     strengthened Store STATUS test to verify all 4 unowned precede both owned runes.
- `4975863` (Build **`47653932043`**): **PASS** — static checks (`86 Java classes`), `./gradlew build`
  (`skylla-0.1.1-forge-1.20.1.jar`, 306,307 bytes), clean GLM + datapack load (`10` discovery rules,
  `5` chest tiers, `5` world-loot rules, `skylla:sealed_rune` in default sell blacklist), and
  **33/33 GameTests passed** on headless Forge dedicated server. Manual OpenGL GUI/HUD visual QA and a
  human 2-player playtest remain recommended outside CI.

---

## Milestone 9 — v0.2.0: Astral Skill Tree & Full UI Overhaul

**Goal (user-directed):** focus entirely on UI, improvements, and better UI — make the Rune Menu feel like
a giant, infinite-like skill tree, give it maximum polish, optimize rendering, and re-verify everything
works without weakening any server-authoritative gameplay/economy rule.

### Pure, Headless-Testable Math Core (`rune/tree/*`, `HudLayoutMath`, `CoinFormat`, `SellConfirmationPolicy`)
- **`SkillTreeNode` / `SkillTreeEdge`:** immutable world-space nodes (`NEXUS`, `CATEGORY`, `RUNE`) and
  border-trimmed, outward-bowing quadratic-bezier edges (`TRUNK`, `BRANCH`, `ASCENSION`) with cached AABBs
  for O(1) viewport culling and allocation-free `pointX(t)` / `pointY(t)` sampling.
- **`SkillTreeGraph`:** deterministic layout — Nexus pinned at `(0,0)`, category sigil hubs in sorted
  category order (diagonal quadrants for 4 categories), outward rarity-ordered rune chains, plus a dashed
  outer Ascension ring linking category keystones. Mod-added runes are placed deterministically.
  - Fixed-seed pairwise relaxation (up to 72 iterations) separates even 36 coincident datapack-placed nodes
    while respecting a minimum Nexus clearance and `MAX_WORLD_RADIUS`.
  - Optional server datapack overrides (`skill_tree: {x, y, parents}` or flat `tree_x`/`tree_y`/
    `tree_parents`) clamp to ±2800 and ≤8 unique parents; iterative 3-color DFS strips self-loops, unknown
    parents, and cycle back-edges so malformed datapacks never hang `ancestorsOf`.
- **`TreeCamera`:** cursor-anchored log-space zoom (`0.30x`–`2.40x`), 4px click-vs-drag threshold support,
  blended release inertia, soft radial spring (`SOFT_RADIUS`) + hard clamp (`HARD_RADIUS`), NaN/Infinity
  sanitization, padded `fit`/`snapFit`, and `1 - exp(-rate * dt)` smoothing (identical at 30/60/240 Hz).
- **`StarfieldMath` / `MinimapMath`:** power-of-two grid LOD (`step * zoom >= 18px`) and stable 64-bit-mixed
  integer-lattice hashing (no frame-to-frame star flicker while panning); exact minimap↔world projection.
- **`HudLayoutMath`:** 4 corner anchors, `0.75x`–`1.50x` scale snapped to `0.25`, compact square chips, and
  stack shrinking on ultra-tiny windows (verified down to 80×60 in GameTests and 40×30 in local mirroring).

### Modular Full-Window GUI Architecture (`client/gui/*`)
- `RuneMenuScreen` is now an adaptive full-window shell hosting `MenuView` implementations:
  `SkillTreeView` (Tree + List accessibility mode), `StoreView` (responsive card grid), `ChestsView`
  (responsive tier cards + odds + animated reveal), and `SellView` (cached valuation + 2-step confirm).
- Shell adapts at `<360px` / `<190px` (compact header), `<430px` / `<220px` (bottom nav strip), and
  `<280×200` (tiny mode hiding footer hints); `RuneInspectorPanel` docks at `≥480px` (tree) / `≥450px`
  (store) and becomes a dismissible sheet below that.
- Widget lifecycle: shell widgets persist across view rebuilds; view widgets are removed via protected
  `Screen.removeWidget` and cached widgets (inspector/canvas/reveal buttons) idempotently reattach via
  `ensureViewWidget` on resize or view switch. Button-triggered mode switches defer rebuilds to the next
  tick/render boundary so `children()` is never mutated mid-click.
- **Input priority fix:** `super.mouseClicked` (widgets: search boxes, zoom/Fit, inspector actions, Chest
  Open, Sell buttons, nav) runs **before** view canvas/card/slot hit-testing so canvas panning or panel
  background clicks never swallow button clicks. `Esc` priority: Settings → search clear → search unfocus
  → inspector sheet → close screen. `SkyllaClientEvents` checks `menu.isTextInputFocused()` before letting
  the `L` keybind close the screen.
- **Rendering optimization:**
  - Graph layout, edge visuals, search spotlight/match paths, and visible lists rebuild only on input
    revision changes — never per frame.
  - Off-screen nodes/edges/knots culled; bezier segment count scales with on-screen length; labels always
    draw at native GUI scale; wrapped inspector text uses a bounded 256-entry LRU cache and pre-measured
    block heights; `RuneUiStateCache` resolves rune states, search names, and resource-checked
    `displayIcon`s once per profile/economy revision.
  - `GuiDraw` thick/dashed lines, arcs, and octagon outlines use rotated `GuiGraphics.fill` quads
    (per-vertex ARGB, batched in one `RenderType.gui()` pass); tinted sprite masks flush around
    `RenderSystem.setShaderColor` to prevent batch tint leaks; zero-area scissors are skipped.
  - `SellView` scans the 36 main-inventory slots once per tick with a single `quote` call per stack
    instead of multiple full scans per frame.

### Preferences & Protocol `6`
- `SkyllaClientConfig` registers a single retained `ModConfig` (passed `modContext.getContainer()` from
  `Skylla` — no deprecated `ModLoadingContext.get()`), exposing setters that call `ModConfig.save()` so
  **⚙ Preferences** writes `skylla-client.toml` immediately (`[hud]` anchor/scale/compact/showReadyAegis/
  offsets; `[ui]` reducedMotion/rememberCamera/treeLabels).
- `SkyllaHudOverlay` renders anchored, pose-scaled full or compact chips (compact chips draw octagonal
  cooldown sweep arcs) with a brief Aegis-ready flash.
- `SkyllaNetwork.PROTOCOL_VERSION = "6"`: `S2CSyncEconomyPacket.StoreListing` carries `hasTreePosition`,
  `treeX`/`treeY` (signed shorts when present), and `treeParents`; `ClientEconomySnapshot.fromPacket`
  centralizes packet→snapshot conversion for both client handlers and GameTests. Server gameplay unchanged.

### Verification Expansion (33 → 43 GameTests)
- 10 new `@GameTest`s cover: deterministic default layout & reachability; 36 coincident synthetic runes +
  3-cycle + self-loop repair; spatial navigation & culling/bezier endpoints; camera round-trips, anchored
  zoom, NaN sanitization & fit bounds; 30 Hz vs 120 Hz convergence, hard/soft bounds & reduced motion;
  minimap round-trip & starfield LOD/unit range; HUD anchors/scales on 320×240, 427×240 & 80×60; coin
  compact/exact/signed-delta boundaries & enchanted Sell All confirm expiry/disarm; protocol `6` wire
  round-trip + client snapshot graph integration; and spoiler-safe spotlight filtering.
- `tools/check_static.py` now checks 105 Java classes, all 345 lang keys & format arg counts, 9 new
  constellation/category sprite IHDR dimensions, client-only import isolation for pure-math modules, and
  duplicate `@GameTest` method names. `release.yml` asserts all new tree/camera/view classes and sprites.

### v0.2.0 Build / Test History
- `1182ea8` (Build `47667909569`): static checks passed (`105 Java classes`); `:compileJava` failed on 2
  calls to `Screen.hasControlDown()` / `Screen.hasShiftDown()` from `MenuView` classes (fixed by
  qualifying with `Screen.`). Also replaced deprecated `ModLoadingContext.get().getActiveContainer()`
  with `modContext.getContainer()` to clear both javac removal warnings.
- `cbdab18` (Build `47668284691`): `./gradlew build` **SUCCESS** (zero warnings); GameTests **41/43**:
  1. Real edge-case bug in `HudLayoutMath.compute`: on 80×60 windows `totalH` was clamped without shrinking
     `chipH`/`stepY`, letting the 2nd chip overflow the bottom → fixed by collapsing gaps then chip heights.
  2. Test-harness inequality slip in `v2_tree_camera_roundtrip_zoom_and_nan`: fit of 800×600 world into a
     720×420 padded viewport gives `zoom = 0.7`, so `800 * zoom <= 720` (test had `>=`) → corrected and
     strengthened to verify the limiting axis fills exactly 100%.
- `2ee55db` (Build **`47668731585`**): **PASS** — static checks (`105 Java classes`), clean `./gradlew build`
  (zero warnings), and **All 43 required tests passed :)** on headless Forge dedicated server.
- Interactive code audit after `2ee55db` additionally hardened widget click priority (`super.mouseClicked`
  before view hit-testing), Settings popover hover coordinates, missing modded-rune texture fallbacks via
  `RuneVisual.displayIcon()`, and single-quote-per-tick Sell scanning. Manual OpenGL visual QA and a
  2-player SMP playtest remain recommended before public modpack distribution.
- `929c299` (Build **`47670133592`**) & PR #6 checks: **PASS** (43/43 GameTests). PR #6 merged into `main` @
  **`6016b88`** (Build **`47670462212`** PASS); tag **`v0.2.0`** pushed; Release **`47670483551`** **SUCCESS**
  (`skylla-0.2.0-forge-1.20.1.jar`, 470,886 bytes, uploaded and verified `uploaded`).

---

## Milestone 10 — v0.2.1: The 120-Rune Expansion (2026-12-07)

### Scope & Architecture
- **Catalog (`rune/RuneCatalog`, `RuneFamily`, `RuneLevelSpec`, `RuneMechanic`):** 24 families × 5 levels
  (I–V = Uncommon, Rare, Epic, Legendary, Mythical) across 8 categories (`vitality`, `soul`, `fury`,
  `bulwark`, `storm`, `venom`, `gale`, `astral`) = **120 registered runes**. Level I keeps `skylla:<family>`;
  II–V append `_2`..`_5`. Levels I–IV are store-purchasable (`×1 / 2.2 / 4.5 / 9` of base price, rounded to
  25 coins); V (`×25` reference price) is discovery-only.
- **Universal abilities (`rune/ability/`):** `LeveledRuneAbility` implements all 24 mechanics via
  `SkyllaConfig.effectiveSpec(id)` (`[families.<name>]`: `enabled`, `powerMultiplier`, `cooldownMultiplier`,
  `allowProjectiles`). Deleted legacy `LifestealAbility`, `ShuraAbility`, `ExecutionAbility`, `StoneguardAbility`;
  retained thin `AegisAbility` / `BloodrushAbility` compatibility facades.
  - `RuneCooldowns` keys cooldowns by **family ID** and stores `CooldownEntry(readyAt, durationTicks)` so
    `activeTotals(player)` syncs the exact started duration even after mid-cooldown tier swaps.
  - `RuneCombatContext` enforces a global combined rune DR cap (default **80%**, clamped `50–90%`) across
    Aegis + Stoneguard and suppresses rune dispatch during secondary magic/thorns damage.
  - `RuneEffects` centralizes non-downgrading potion refresh (remove-then-add for equal-amplifier extension
    in 1.20.1), i-frame-safe bonus magic, recursion-safe thorns, and nearest-first ally/pet-safe AoE queries.
  - `RunePassiveTicker` (every 10 ticks) drives Renewal out-of-combat pulses and Colossus transient
    `MAX_HEALTH` / `KNOCKBACK_RESISTANCE` modifiers, stripped on deactivate/disable/logout.
- **Lineage & persistence (`data/`):** `PlayerRuneProfile` schema **2** migrates v1 saves and
  `SealedRuneItem` NBT schema **2** migrates pre-v0.2.1 tomes in place (`stoneguard→_2`, `execution→_2`,
  `bloodrush→_3`, `aegis→_3`, `shura→_5`; `lifesteal` stays I). `setActive` swaps same-family tiers in place
  before checking `maxActiveRunes`; `normalize` keeps the highest active tier per family. `ownsEqualOrHigherTier`
  guards Store purchases (`HIGHER_TIER_OWNED`), Tome salvage, Chest duplicate cashback, and Discovery rules /
  undead (I) & boss (II–V weighted `40/25/20/6`) fallbacks. `ProfileService.revealNextTier` reveals N+1 on unlock.
- **Client & UI (`client/`, protocol `7`):** `AbilityTuning` (7-component record: full 120-spec map +
  projectile families + DR cap + tome salvage policy) removes every `SkyllaConfig` reference from `client/`.
  `RuneLiveStatus` resolves HUD/Inspector chips for surges (Bloodrush, Reaper, Tailwind, Frenzy), cooldowns
  (Aegis, Undying, Tempest, Soulbolt, Sunder, Wither, Tailwind, Frenzy — trusting synced totals while active),
  and Berserker stance. `SkillTreeGraph` lays out **129 nodes** (Nexus + 8 sigil hubs + 24 spokes × 5 rings,
  `MAX_COORD = 3600`, `TreeCamera` soft/hard radii `2600` / `4200`). Tree/Store category chips wrap onto
  multiple rows; Inspector adds a clickable I–V level track.
- **Generated content (`tools/`):** `generate_lang_v021.py` (889 keys), `generate_datapacks_v021.py`
  (5 chests, 5 loot rules covering 20 vanilla tables, 52 discovery rules: 22 kill + 24 advancement + 6
  Mythical V boss keystones), `generate_v021_icons.py` (120 32² icons), `generate_tree_textures.py`
  (8 sigils), `generate_logo.py` (256×256 `skylla_logo.png` & `pack.png`). `tools/verify_release_jar.py`
  replaces the v0.2.0 inline jar assertions in `release.yml`.

### v0.2.1 Build / Test History
- `6643255` (Build `47732243221`): static checks PASS (`113 Java classes`); `:compileJava` failed on a
  shadowed inner loop index `i` in `RuneInspectorPanel.mouseClicked` (`LevelTrackBlock` hit-test).
- `9193798` (Build `47732415813`): `build` SUCCESS (748,452 B jar); GameTest bootstrap crashed with
  `ArrayIndexOutOfBoundsException: Index 4 out of bounds for length 4` at `RuneFamily.defaultStorePrice`
  (`PRICE_MULTIPLIERS_PERMILLE` had 4 entries for 5 levels). **CI gap caught:** ForgeGradle's dev
  `GameTestMain` exited `0` on pre-server mod-construction crash, marking the step green. Added
  `.github/scripts/verify_gametest_log.py` (wired into `build.yml` & `release.yml`) requiring the explicit
  `All N required tests passed` banner, rejecting load-crash markers, and enforced by `check_static.py`
  so `--expected N` always equals the `@GameTest` method count.
- `499715c` (Build `47732675192`): **50/53** GameTests passed; failures fixed:
  1. Real bug: `RuneLiveStatus` used `Math.max(spec.cooldownTicks(), syncedTotal)`, stretching an active
     Aegis V cooldown bar (`280t`) to `520t` after swapping to Aegis I → now uses `syncedTotal` while `rem > 0`.
  2. Wire sync intentionally includes all **120** listings (96 `purchasable` I–IV + 24 discovery-only V);
     test updated to assert both counts.
  3. Back-to-back synthetic Thorns hits in one tick hit vanilla `invulnerableTime` (`8.0 - 3.0 = 5.0`);
     test resets `invulnerableTime = 0` between independent hits.
- `a7c24bb` (Build `47733127051`): **52/53** passed; Tailwind test checked `hurtMarked` (set by `hurt()`),
  whereas vanilla `LivingEntity.knockback` sets `hasImpulse` + delta movement → assertion corrected.
- `0e462cb` (Build **`47733460229`** push & **`47733465155`** PR #7): **PASS** — static checks, clean build,
  and **`All 53 required tests passed :)`**. PR #7 merged into `main` @ **`cc77aff`** (Build **`47733731784`**
  **PASS**); annotated tag **`v0.2.1`** pushed on `cc77aff`; Release **`47733999073`** **SUCCESS** —
  `verify_release_jar.py` validated manifest/`mods.toml` `0.2.1`, 120 rune icons/lang keys, 8 category sigils,
  256² logo/pack, 5 loot rules, 52 discovery rules & 5 chests; published
  **`skylla-0.2.1-forge-1.20.1.jar` (748,559 bytes)** at
  `https://github.com/thehardysaint/SKYLLA/releases/tag/v0.2.1`.
---

## Milestone 11 — v0.2.2: Abyssal Constellation Renderer, Single-Bind Atlas & Frame-Rate-Independent UI (2026-12-07)

### Scope & Architecture
- **Zero-flush batched 2D pipeline (`client/gui/SkyllaRenderTypes`, `GuiDraw`):**
  - MC 1.20.1 `GuiGraphics` defaults to `managed = false`, so every `fill` / `fillGradient` / `renderOutline` /
    `blit` calls `flushIfUnmanaged()` (full buffer draw per call), while `applyScissor` only calls
    `flushIfManaged()` (no-op). SKYLLA now emits per-vertex ARGB into custom `RenderType`s: `SOLID`
    (`POSITION_COLOR`, 4096-byte buffer) and memoized `texturedLinear` / `additiveLinear`
    (`POSITION_COLOR_TEX`, 2048-byte buffer, `TextureStateShard(tex, blur=true, mipmap=false)`, no cull,
    `GL_LEQUAL`). `TRANSLUCENT` / `ADDITIVE` / `LEQUAL_DEPTH` / `NO_CULL` shards are constructed directly
    because `RenderType`'s built-in shards are `protected static final` (JLS 6.6.2).
  - **Painter's-order rule verified against 1.20.1 `MultiBufferSource.BufferSource`:** all non-fixed types
    share one buffer; `getBuffer(rt)` auto-`endBatch`es the previous type on switch, so draw calls equal
    contiguous same-type runs. Every visual layer groups its primitives by render type instead of
    interleaving per node → ~16 draw calls for the whole 129-node constellation.
  - **`GuiDraw.withScissor`:** flushes unmanaged vertices before `enableScissor` and before exit, and keeps
    a zero-allocation `int[8][4]` nested scissor stack (intersects child rects with parent; restores parent
    scissor on exit so the minimap scissor inside the canvas scissor cannot disable canvas clipping).
  - **Zero unmanaged `g.fill`/`g.blit` remain** anywhere in `client/` (all 93 former calls migrated to
    `GuiDraw`, plus rewritten primitives: miter polylines, beziers, arcs, octagons, rotated quads, glows,
    cached `trimmedString` / `wrapCached` 512-entry LRUs).
- **Single-bind rune icon atlas (`RuneIconAtlas`, `client/RuneAtlasMath`, `tools/build_icon_atlas.py`):**
  - Packs 134 icons (120 runes + `rune_unknown` + 8 category sigils + 5 chest tiers) into
    `runes_atlas.png` (**576×324**, 16×9 grid of 36px cells, 2px gutters, 32px glyphs) + `runes_atlas.index`.
  - `RuneAtlasMath` is headless-safe (pure UV math + strict `BufferedReader` parser rejecting missing
    headers, dup IDs, grid overflow, bad pad/icon geometry, out-of-bounds slots). Addon icons fall back to
    `GuiDraw.sprite`. Reload listener (`RegisterClientReloadListenersEvent`) invalidates `RuneUiStateCache`
    (now epoch-guarded so resource-pack swaps refresh resolved icons), `GuiDraw` text caches, and trims
    render-type caches. `RuneTheme.categoryIcon` memoizes `ResourceLocation`s.
- **`SkillTreeView` full rewrite (129 nodes):**
  - **Split filter vs. path keys:** search/category/sort/revision/economy rebuild `matchSet`/`matchPath`/
    `visibleList`/base edge colors ONLY when those inputs change; hover/selection updates ONLY
    `pathHighlight` + `edgeOnPath`/`edgeColors` in O(edges). Hovering never re-sorts 120 runes.
  - **Reused render scratch arrays** (`visNodes`, `visSx/Sy/Sr/Scale/Phase/Accent/Flags/Icons`, `label*`)
    eliminate per-frame `LabelDraw`/record allocations; per-node `UiAnimMath.Spring` map drives hover/select.
  - **Passes A–M:** nebula veils (additive `nebula_veil`) → starfield + LOD grid + orbit rings (`SOLID`) →
    category/node soft bloom (additive `soft_glow`) → twin counter-rotating Nexus halos + ley-line pulse
    waves (`halo_rune`) → parallax star dust + star knots + 4-sample tapered comets (`star_dust`) →
    miter bezier underlays + strokes (`SOLID`) → octagonal medallion discs + Nexus sigil → **all rune &
    category icons in one atlas batch** → rarity octagon rings (`oct_ring`) → Mythical-V `corona_spikes` +
    focused `halo_rune` bands + selection shockwave + spring-snapped `rune_reticle` brackets → vector arcs &
    status pips (`SOLID`) → `vignette` → label backplates (`SOLID`) + consecutive font strings.
  - Opaque `CANVAS_BG` floor emitted before `withScissor` batches with the preceding shell `SOLID` pass.
  - Minimap node/edge projection cached per `(graphEpoch, minimap Rect)`; only the camera viewport rect is
    recomputed per frame. Breadcrumbs, match counts, Nexus sublines, and hover/list tooltips memoized.
- **Motion & partial ticks (`client/UiClock`, `client/UiAnimMath`):**
  - `UiClock.onFrameStart()` (on `RenderGuiEvent.Pre` / `ScreenEvent.Render.Pre`) advances a monotonic
    nanosecond clock clamped to `MAX_FRAME_DT_SECONDS = 0.1`; `dt()` = 1.0 and `timeSec()` = 0 under
    Reduced Motion; `timeSecDouble()` preserves precision for multi-hour rotations.
  - `UiAnimMath`: `damp` (`float` for UI values; **`double` overload for 64-bit coin/payout roll-ups** —
    `float` ULP exceeds 1 coin above 16.7M so `displayedCoins`/`displayedPayout` now use `double`),
    exact critically damped `Spring` (`step`, `snap`, `isSettled(target)`, `isSettled()` = zero residual
    velocity after convergence snap), cubic/back easings, `smoothRemainingTicks`, `staggerProgress`.
  - `TreeCamera.step(rawDt, reducedMotion)` + WASD glide run on the render clock instead of 20 Hz ticks;
    `zoomResetButton` updates its label only when rounded zoom % changes. List/Store/Chests/Inspector
    scrolls use exponential damping. `HudStatusMath.formatSecondsContinuous`/`progressFractionContinuous`
    + `ClientRuneStatusCache.computeRemainingPartial` drive sub-tick HUD/Inspector bars & text (paused =
    frozen; final active tick stays > 0, never flashes `0.0s`).
  - `RuneMenuScreen` caches subtitle/balance/delta/active-pill/footer strings & coin/active tooltips;
    view switch crossfades header accent + seam sweep and shifts view content **and** its `AbstractWidget`
    Y coordinates together (`IdentityHashMap` base Y) so hitboxes match pixels. `SettingsPopover` shifts
    its toggle buttons with `openSpring` similarly. `SkyllaHudOverlay` memoizes chip collection, animates
    per-chip appear/Y springs, fixes hidden-ready pulse & iterator eviction, resets on logout.
- **Client view caches:** `StoreView` (`StoreCard` cache, field-keyed filter invalidation, per-economy
  candidate cache), `SellView` (inventory-fingerprint-gated 36-slot scan + `slotQuotes`, change-gated
  buttons, memoized selection quote), `ChestsView` (`TierCard`, `ClientEconomySnapshot.chestTable` memo,
  `detailSwitchSpring`), `RuneInspectorPanel` (springs, damped scroll, cached headers).
  `ClientEconomySnapshot` adds `listingOrNull`, `ChestTable` memo, per-`Item` blacklist memo, and
  `clearDerivedCaches()` on logout.
- **Server caches & bug fixes:**
  - `SkyllaConfig`: immutable `RuntimeSnapshot` + monotonic `configVersion()`; `invalidateRuntimeCaches()`
    cascades to `AbilityTuning`, `ItemValueService`, `EconomyService`.
  - `EconomyService.createEconomySyncPacket()` memoized on `(configVersion, overridesVersion, allTiers()
    identity, currentTables() identity)` — O(1) per login after first build.
  - `RuneLoadout`: single canonical `isServerUsable` predicate; `forProfile(profile, requireActivation)`
    `WeakHashMap` cache keyed by `(revision, requireActivation, configVersion, overridesVersion)`;
    `EffectiveLoadout.firstOfMechanic(Phase, RuneMechanic)` fixes Colossus lookup (`PASSIVE_ORDER` lists
    `RENEWAL` before `COLOSSUS`, so `all().get(0)` was wrong and predicate-keyed caches risked poisoning).
  - `AbilityTuning` versioned snapshot + `defaults()`; `RuneMetadataService.overridesVersion()`;
    `ItemValueService` LRU caches; `DiscoveryService` `RuleIndex` / `PoolSnapshot`; `RuneTriggerEffects`
    `Map<UUID, long[]>` (cleared by `PlayerLifecycleEvents` on death/logout/stop).
- **Protocol & compatibility:** `SkyllaNetwork.PROTOCOL_VERSION` stays **`"7"`**; schema `2` saves, configs,
  tomes, and datapacks are untouched. Zero gameplay balance changes.

### Verification Expansion (53 → 61 GameTests)
- 8 new `@GameTest`s: `v22_ui_anim_damp_frame_rate_and_64bit_precision` (30 vs 240 Hz, 987,654,321-coin
  roll-up, NaN/stall clamps), `v22_ui_anim_spring_no_overshoot_and_stall_safety` (30/60/240 Hz monotonic
  convergence, 10s stall = one 0.1s step, `omega*dt > 40` snap, easing bounds),
  `v22_partial_tick_hud_and_cooldown_math`, `v22_atmosphere_math_lattice_and_envelopes` (10-hour wrapped
  angles, lattice overflow clamps, comet head→tail ordering/envelope, Nexus pulse alpha/radius),
  `v22_shipped_rune_atlas_index_and_uv_gutters` (reads real shipped index, checks 134 slots, 32px glyphs
  inside 2px gutters, rejects 4 corrupt indexes), `v22_loadout_cache_not_poisoned_by_mechanic_queries`,
  `v22_economy_sync_packet_memoized_and_invalidated`, and
  `v22_client_economy_derived_caches_and_edge_math`.
- `tools/check_static.py` adds `UiAnimMath` & `RuneAtlasMath` to `pure_math_files` (`rune/tree/*.java`
  already covers `AtmosphereMath`), checks the 6 new tree sprite dimensions + 576×324 atlas PNG, validates
  index header vs. PNG dimensions, uniqueness, capacity, 120 runes + unknown + 8 categories + 5 chests
  coverage, and individual texture existence. `tools/verify_release_jar.py` verifies the new classes,
  all 11 tree sprites with exact dimensions, and every atlas slot's UV bounds inside the jar.

### v0.2.2 Build / Test History
- `a309ec1` (Build `47749823492` push / `47749873441` PR #9): static checks PASS (`119 Java classes`);
  `:compileJava` failed on **1** lossy `double`→`float` conversion in `SkillTreeView.renderNexusBackHalos`
  (`SkillTreeGraph.RUNE_RADIUS_STEP` is `double`) — fixed by explicit `(float)` cast on `outerWorld`.
- `1f383dc` (Build `47750175684` push): `build` SUCCESS (`skylla-0.2.2-forge-1.20.1.jar`, 981,249 B);
  **60/61** GameTests passed. Sole failure was a test-direction bug in
  `v22_atmosphere_math_lattice_and_envelopes`: `cometTailT(headT, k, 4, 0.085)` trails *behind* the head
  (`k=0` is head, increasing `k` subtracts `frac * tailFraction`), while the test asserted non-decreasing
  samples. Assertion corrected to non-increasing and `<= headT`.
- `51d3043` (Build **`47750602840`** push & **`47750608370`** PR #9): **PASS** — static checks
  (`119 Java classes`), clean build, and **`All 61 required tests passed :)`** on both runs.
- PR #9 merged into `main` @ **`bccf6dc`** (main Build **`47750898727`** **PASS**); annotated tag
  **`v0.2.2`** pushed on `bccf6dc`; Release **`47750916008`** **SUCCESS** — static checks, clean build,
  **`All 61 required tests passed :)`**, `verify_release_jar.py` jar audit (manifest/`mods.toml` `0.2.2`,
  120 runes + 8 sigils + 5 chests, 11 tree sprites with exact dimensions, 134-slot atlas PNG/index UV
  bounds, all new render/atlas/spring classes), published **`skylla-0.2.2-forge-1.20.1.jar`
  (981,249 bytes)**, `uploaded`, at
  `https://github.com/thehardysaint/SKYLLA/releases/tag/v0.2.2`.
- Manual in-client OpenGL visual QA (pan/zoom across `0.12x`–`2.40x`, resource-pack reloads, GUI scales
  1–4, Reduced Motion toggle, and high-refresh monitors) remains recommended before CurseForge featuring.
- **Post-release CI flake fixed (test-only, no jar change):** PR #10 docs run `47751283870` exposed a
  pre-existing ~2.58% flake in `multiplayer_pvp_isolation_and_death_clone_after_chests`: Bob opens his own
  Worn Chest (`skylla:aegis` weight `4/155`), and the final assertion required
  `!bobProfile.isOwned(AEGIS_ID)`. Now snapshots `bobOwnedBeforeAliceAegis` right before Alice's Aegis III
  unlock and asserts Bob's owned set is unchanged and lacks `aegis3` — strictly stronger and deterministic.


## Milestone 12 — v0.2.3: Transparent HUD & Glass Interface, QoL Presets & Bug-Fix Pass (2026-12-07)

### Scope & Architecture
- **Client-only customization; zero protocol/balance changes:** `SkyllaNetwork.PROTOCOL_VERSION` stays `"7"`,
  `PlayerRuneProfile` schema stays `2`, and all rune tuning/economy/chest tables are untouched. All new options
  live in `config/skylla-client.toml` (`SkyllaClientConfig`); existing v0.2.2 TOML files load in place and gain
  the new keys with defaults (`backgroundOpacity=88` matches the old blended `0xE6`/`0xAA` look, `menuOpacity=96`
  matches `PANEL_BG` `0xF6`). Setters write through `ForgeConfigSpec` and call `ModConfig.save()` once per
  action; presets & `resetAllPreferences()` batch all field mutations into a single TOML write.
- **Pure layout & opacity math (`HudLayoutMath`):**
  - `Orientation` enum (`VERTICAL` / `HORIZONTAL`), `MINIMAL_CHIP_W = 30`, `clampMaxChips` (`[1, 8]`),
    `clampHudOpacityPercent` (`[0, 100]`), `clampMenuOpacityPercent` (`[35, 100]`), `opacityFactor`.
  - `visibleStatusSlots(total, maxChips)` / `hiddenStatusCount`: when `total > maxChips`, the final slot becomes
    an animated `+N` overflow chip (`maxChips=1` → single `+N` chip; `total <= maxChips` → no reserved slot).
  - 10-arg `compute(...)` (8-arg legacy overload delegates with `minimal=false`, `VERTICAL`): horizontal
    right-anchored rows use negative `stepX` so slot 0 stays corner-pinned as chips appear; short windows
    collapse gaps first then shrink chip heights within `safeH - 46` (bottom) / `safeH - 4` (top), and
    horizontal rows shrink widths within `safeW - 4`. Verified over 36,000 placements locally + GameTest.
- **HUD renderer (`SkyllaHudOverlay`):**
  - `ChipAnim` now springs both `xSpring` and `ySpring` (smooth biaxial reflow across corners/orientations) and
    supports a synthetic `skylla:hud_overflow` key with `hiddenCount`.
  - `ChipStyle(chromeAlpha, textShadow, showProgress)`: chrome (outer shadow, border, fill, compact timer pill)
    scales by `backgroundOpacity`; at 0% opacity icons, text, and bars float chrome-free. Timers-off mode uses
    30px minimal chips (icon + 4px bar, or icon only when progress is also off). Compact chips use localized
    short labels (`gui.skylla.hud.ready.short` = `Rdy`, `gui.skylla.hud.rage.short` = `Rage`) so text fits 24px.
  - `drawChip(...)` is shared directly with the Settings live preview (exact WYSIWYG parity).
  - `RuneLiveStatus.collect(..., kindMask)` filters SURGE (`0b001`), COOLDOWN (`0b010`), STANCE (`0b100`); when
    surges are filtered off, `COOLDOWN_AND_SURGE` runes (Tailwind/Frenzy) fall through to cooldown display.
  - `hideInDebug` checks `mc.options.renderDebug` so top-left HUD anchors don't collide with F3 text.
- **Tabbed Preferences popover (`SettingsPopover`):**
  - `HUD` and `Interface` tabs; rows (`ToggleRow`, `CycleRow`, `StepperRow`, `PresetRow`, position nudge row)
    scroll in whole `19px` steps so child `RuneMenuButton` hitboxes always lie strictly inside the list viewport
    (zero scissor bleed over tabs/preview/footer). Wheel over a stepper row adjusts its value directly
    (`Shift` = 1% fine steps on opacities).
  - HUD tab renders a 1:1 preview over split bright-sky (`0xFF7D95B5`→`0xFF5B6E88`) and dark-cave
    (`0xFF1B2029`→`0xFF0E1118`) gradients plus a mini hotbar strip; left-drag nudges `offsetX/offsetY`
    (5px/px, Shift 2px/px), double-click resets offsets. Interface tab previews directly on the live menu shell.
  - Presets: HUD `Classic` / `Glass` / `Minimal`; Interface `Solid` / `Glass` / `Lite`; plus `Reset All`.
- **Glass menu surfaces (`RuneTheme`, `RuneMenuScreen`, `SkillTreeView`, `RuneInspectorPanel`):**
  - `RuneTheme.surface(argb)` scales structural fill alpha by `menuOpacity`; `RuneTheme.rim(argb)` scales rims
    by `0.55 + 0.45 * surfaceAlpha` so beveled glass edges stay legible at 35% fill while text/icons stay opaque.
    Applied inside `drawPanel(..., extraAlpha)` and `drawInset`, plus shell header/footer, inspector header, and
    constellation `CANVAS_BG` floor. Interactive cards/buttons keep full opacity to avoid stacked-alpha muddiness.
  - `transparentBackdrop`: when in a level, replaces the opaque void gradient with a live-world violet tint
    (`0x4606040D`→`0x780A0716`); falls back to the void gradient on title/no-level.
  - `atmosphereFx`: skips SkillTree Pass A (nebula veils), Pass D (Nexus halos/waves), Pass E (dust/comets),
    Pass J1/J2 (coronae/halo bands) and `RuneMenuScreen.renderOuterAmbient`, while always keeping Pass J3
    hover/selection reticles. `treeVignette` independently toggles Pass L.

### Audit Findings & Fixes (10)
1. **Frozen class-load translations:** `SkyllaHudOverlay`, `RuneInspectorPanel`, `RuneMenuScreen`,
   `SkillTreeView`, and `StoreView` held `static final String = Component.translatable(...).getString()`.
   Added `client/ClientLang` (`tr`, `prefixed`) keyed on `LanguageManager.getSelected()` (clears on language
   change and logout; zero steady-state allocations). Store price suffix now uses `gui.skylla.store.price_coins`.
2. **Same-tick cooldown sync staleness:** `ClientRuneStatusCache` gained a monotonic `revision()` incremented on
   `accept`/`clear`; included in `SkyllaHudOverlay.collectMemoized`'s key alongside `kindMask`.
3. **Progress-bar specular alpha > fill alpha:** `GuiDraw.progressBarF` hardcoded highlight alpha `140` whenever
   fill alpha > 120. `HudStatusMath.specularAlpha(fillAlpha)` = `min(a, round(a * 140/255))`.
4. **Tree camera hard-wall pan debt:** `TreeCamera.clampToHardBounds()` now clamps `(targetX, targetY)` to
   `HARD_RADIUS` as well as `(x, y)`, cancels outward radial fling velocity at the wall
   (`dot = (x·vx + y·vy) / R²`, subtracted when positive), and `panKeyboard` clamps targets immediately.
5. **Menu keybind couldn't close menu:** `OPEN_MENU` uses `KeyConflictContext.IN_GAME` (inactive when
   `mc.screen != null`), so `SkyllaClientEvents` `consumeClick()` never fired in-menu. `RuneMenuScreen.keyPressed`
   now checks `OPEN_MENU.matches(keyCode, scanCode)` when no text box is focused.
6. **Hardcoded `L` button & `E` close:** header shortcut button/tooltip sync from
   `OPEN_MENU.getTranslatedKeyMessage()`; inventory close uses `minecraft.options.keyInventory.matches(...)`.
7. **Settings popover buttons lost on resize:** `Screen.init()` → `clearWidgets()` detached persistent popover
   buttons because `SettingsPopover` was only constructed once. Added `SettingsPopover.reattach()` invoked from
   `RuneMenuScreen.buildShellWidgets` on every rebuild. Search/Tab/F1–F4 & view WASD are also blocked behind
   the modal popover.
8. **Inspector `0.0s` flash on sub-tick expiry:** `RuneInspectorPanel` now treats `smoothRem <= 0` on cooldowns
   as `liveReady` (`Ready` label, green color, `1.0` bar fraction) immediately on the expiry frame.
9. **Redundant `UiClock.onFrameStart()`:** removed `ScreenEvent.Render.Pre` listener; `RenderGuiEvent.Pre` fires
   every rendered frame even with screens open, preventing a slow screen init/resize from overwriting `dt`.
10. **Tiny-window HUD bleed / overflow:** bottom stack clamping reserves the 46px hotbar zone before falling back
    to screen margin, and horizontal right/left rows clamp via `[minX, maxX]` with `loX/hiX` ordering.

### Verification Expansion (61 → 65 GameTests)
- `v23_hud_layout_orientation_minimal_and_overflow` (overflow slot math, opacity/TOML parsing clamps, 4 anchors ×
  2 orientations × 5 scales × compact × minimal × 5 screen sizes × 3 chip counts × 3 extreme offsets).
- `v23_progress_bar_specular_alpha_never_exceeds_fill` (all 256 alpha levels: bounds, monotonicity, 255→140,
  121 regression).
- `v23_client_status_revision_and_kind_filters` (`accept`/`clear` revisions on same game tick, `kindMask=0`,
  surge-only, cooldown-only Tailwind fall-through during active surge, stance-only, 7-arg `0b111` equivalence).
- `v23_tree_camera_hard_bounds_target_and_fling` (600-step WASD into wall + frame-1 reverse response, outward
  fling radial monotonicity + immediate reverse, extreme `zoomAt` target clamp on first step).
- `tools/verify_release_jar.py` requires `ClientLang.class` and `>= 940` lang keys (942 shipped); CI workflows
  gate on `--expected 65`.

### v0.2.3 Build / Test History
- `692c4c4` (Build `47756235289` push / `47756239710` PR #11): static checks PASS (`120 Java classes`);
  `:compileJava` failed on **1** error at `SettingsPopover.java:678` — `GuiDraw.drawTrimmed` `String` overload
  is 8-arg only (`shadow` boolean required), whereas 7-arg is `Component`-only. Fixed with explicit `false`.
- `20d567e` (Build `47756527510` push / **`47756533406`** PR #11): static checks PASS (`120 Java classes`),
  `:build` **SUCCESS** (`skylla-0.2.3-forge-1.20.1.jar`, 1,014,976 B); **64/65** GameTests passed. Sole failure
  was an assertion-order bug in the new `v23_tree_camera_hard_bounds_target_and_fling`: the fling *did* clamp
  at `HARD_RADIUS` on step 1 and cancel outward velocity, then the soft spring pulled it back inside over steps
  2–10 as designed, while the test checked `prevR >= HARD_RADIUS` *after* the 10-step loop. Test restructured to
  assert exact `HARD_RADIUS` clamp on step 1, immediate inward spring on step 2 (which directly proves outward
  velocity cancellation), frame-1 reverse pan on a separate pinned camera, and monotonic inward spring thereafter.
- `ade2526` (Build **`47756924829`** push & **`47756930203`** PR #11): **PASS** — static checks
  (`120 Java classes`, 942 lang keys), clean build (`skylla-0.2.3-forge-1.20.1.jar`, 1,014,976 B), and
  **`All 65 required tests passed :)`** on both runs.
- PR #11 merged into `main` @ **`762e18d`** (main Build **`47757256341`** **SUCCESS**); annotated tag
  **`v0.2.3`** pushed on `762e18d` (tag Build **`47757275320`** **SUCCESS**); Release **`47757275276`**
  **SUCCESS** — static checks, clean build, **`All 65 required tests passed :)`**, `Stage release artifacts`
  (`verify_release_jar.py` hard gate: manifest/`mods.toml` `0.2.3`, `ClientLang.class`, `>=940` lang keys,
  120 runes + 8 sigils + 5 chests, 11 tree sprites, 134-slot atlas PNG/index UV bounds), published
  **`skylla-0.2.3-forge-1.20.1.jar` (1,014,976 bytes)**, `uploaded`, at
  `https://github.com/thehardysaint/SKYLLA/releases/tag/v0.2.3`.
- Manual in-client visual QA recommended before CurseForge featuring: drag/scroll ⚙ Preferences at GUI
  scales 1–4 & window resize, Glass/Minimal HUD against bright sky & caves, F3 auto-hide, live-world
  backdrop in singleplayer & multiplayer, language switching without restart, and rebound menu/inventory keys.

### Release Constellation Posters (v0.0.1 – v0.2.4)
- Added `tools/render_release_trees.py` (Pillow + NumPy): renders a giant **3200×1800** rune-constellation poster
  per release tag using that tag's real Java catalog (`SkyllaRunes` / `RuneCatalog` / `RuneCategories`), exact
  `SkillTreeGraph` + `SkillTreeEdge` + 72-iteration relaxation math, real tag sprites (`runes/`, `categories/`,
  `chests/`, `item/sealed_rune.png`, `tree/*`), and exact datapack chest odds (`data/skylla/skylla/chests/*.json`).
- Era-authentic differentiation: `v0.0.1` twin-spoke first spark; `v0.0.2` Runic Coin orbit + store prices;
  `v0.0.3` pentagonal 5-chest fate wheel + odds table; `v0.1.0` 6-rune / 4-category rose; `v0.1.1` Sealed Tome
  orbit + first Aegis/Bloodrush HUD chips; `v0.2.0` 11-node tree + live minimap; `v0.2.1` clean 129-node astral
  chart; `v0.2.2` Abyssal nebula veils, twin Nexus halos & Mythical-V spike coronae; `v0.2.3` translucent glass
  Rune Menu over a live-world twilight valley + low-opacity horizontal Glass HUD dock; `v0.2.4` ice-cyan
  zero-freeze hotfix accents over the glass UI with a `67/67 GAMETESTS` performance highlights card.
- Bundled OFL Cinzel & Inter fonts + licenses under `tools/fonts/` for deterministic offline CI rendering;
  added `tools/sync_release_art.py` (stdlib, idempotent asset upload + verbatim-preserving notes embed).
- `release.yml` now stages `skylla-v<version>-constellation.png` automatically on every future release;
  `release-art-backfill.yml` (`workflow_dispatch`) uploads & embeds posters across all existing releases and
  verifies `state == uploaded` + embedded body link for every tag.

### v0.2.4 — Rune Menu / HUD Open Freeze & Frame-Time Churn Hotfix
- **Symptom:** pressing `L` (Rune Menu, default Constellation view) caused a multi-hundred-ms render-thread
  stall on open and heavy frame drops / apparent whole-screen freezes while the menu or ⚙ Preferences stayed open.
  Diagnosis found no infinite loop; the stall was cumulative open-time work + per-frame CPU/GPU/disk churn
  introduced across the v0.2.2 batching rewrite and v0.2.3 glass/preferences UI.
- **Open-time spike removed:**
  - `SkillTreeView` no longer eagerly builds a throwaway `SkillTreeGraph.buildDefault()` in its field initializer
    before `ensureGraph()` immediately rebuilds it; new client-import-free `SkillTreeGraphCache` memoizes the
    relaxed 129-node DAG across menu opens/resizes keyed by `(economy identity, runeCount, overridesVersion)`
    with lazy category/rune suppliers (cleared on logout).
  - `rebuildToolbar()` uses O(1) graph hub lookups for active categories instead of 8 full `RuneRegistry.byCategory`
    sorts; built-in rune/category icons present in the validated `RuneIconAtlas` skip ~128 `ResourceManager` pack scans.
  - `RuneUiStateCache` publishes immutable cross-screen tables keyed by `(profile identity, economy identity,
    resourceEpoch)` so reopening against unchanged snapshots does not re-translate ~500 strings; `update()` warms
    lazy atlas load before sampling `resourceEpoch`.
  - `init()` now lays out `viewport`/`minimap` **before** first-open `fitAll(true)` (previously fitted against an
    empty viewport and silently returned).
- **Per-frame CPU churn removed:**
  - `SkyllaClientConfig` getters now read an immutable volatile `ReadCache` (including `hudKindMask`) invalidated on
    register, `ModConfigEvent` Loading/Reloading/Unloading, loaded-state transition, and every setter — eliminating
    ~100–300 NightConfig map walks per frame from `RuneTheme.surfaceAlpha()`, camera, and FX toggles.
  - `RuneMenuButton.setMessage` no-ops on identical `Component` references (preserving measured text caches);
    `RuneInspectorPanel` memoizes action-button state and reuses stable `Component` constants instead of resetting
    to `Component.empty()` and allocating fresh translatables every frame; `RuneMenuScreen` caches subtitle emptiness
    and refreshes keybind hint text on init/key events rather than every frame; `ClientLang.prefixed` avoids
    composite-key string concatenation on cache hits; redundant `builtEconomy` filter invalidation removed
    (`graphEpoch` already tracks economy/rules changes).
- **GPU depth pollution & hidden overdraw removed:**
  - All three custom 2D `RenderType`s (`SOLID`, `texturedLinear`, `additiveLinear`) now set `COLOR_WRITE`
    (`WriteMaskStateShard(true, false)`), matching vanilla GUI/text types so 2D quads test `LEQUAL` depth without
    writing into the depth buffer.
  - Two full-window outer additive glows are skipped (`HudLayoutMath.outerGlowVisible`) when a >=90%-opaque shell
    over the opaque void hides them; 8 `620×zoom` category hub veils now respect the Atmosphere FX toggle;
    nebula lattice iteration is capped by actual screen-space cell pitch (`AtmosphereMath.latticeCellSpan`, max
    5×5 cells/layer); off-screen Nexus halos, ley pulse waves (up to 10,000 px quads), and hub veils are
    conservatively culled via `AtmosphereMath.glowIntersectsRect` (circumscribed radius + 0.5 px guard for rotated
    squares, preserving exact size/UVs for every visible sprite).
- **Disk I/O coalesced:** continuous preference edits (steppers/scroll wheel, scale, opacities, max chips, HUD
  offset drag/nudge) update memory immediately and coalesce TOML writes behind a 250 ms quiet window, with no-op
  clamp guards and immediate flush on drag release, popover close, menu `onClose()`, client tick after quiet, and
  logout; external config reloads cancel stale pending writes.
- **Tests & gates:** 65 → **67** GameTests (`v23_menu_graph_cache_reuses_relaxed_dag_per_rules_snapshot`,
  `v23_menu_overdraw_culling_lattice_cap_and_ambient_gate`); `build.yml`/`release.yml` `--expected 67`;
  `verify_release_jar.py` requires `SkillTreeGraphCache.class` + `RuneUiStateCache.class`. Protocol `"7"` and
  profile schema `2` unchanged; zero balance changes.
- **Hotfix CI verification:** `aee3497` compiled main sources + `reobfJar` cleanly and caught one test-only missing
  qualification (`java.util.List.of`, matching `SkyllaGameTests` FQN style); fixed in `78076a2`. PR #15 Build
  **`47843413234`** & push Build **`47843400768`** **SUCCESS** — static checks (`121 Java classes`), clean build
  (`skylla-0.2.3-forge-1.20.1.jar`, 1,023,869 B), **`All 67 required tests passed :)`**. Merged into `main` @
  **`cff9421`** (main Build **`47844075288`** **SUCCESS**).
- **v0.2.4 release prep:** `gradle.properties` `mod_version=0.2.4`, `releases/v0.2.4/release-notes.md` +
  pre-inspected `constellation.png`, `v0.2.4` poster metadata in `tools/render_release_trees.py`, `v0.2.4` added to
  `tools/sync_release_art.py` `DEFAULT_TAGS` and `release-art-backfill.yml` defaults, README current-release &
  67-GameTest references updated.
- **v0.2.4 published:** PR #16 (`c7ceda9` + `c42a3c4`) Build **`47846040357`** **SUCCESS** (**`All 67 required tests passed :)`**),
  merged into `main` @ **`33134cd733b7ebf416fa5842f77f7f18f161d8b8`** (main Build **`47846502556`** **SUCCESS**).
  Annotated tag **`v0.2.4`** pushed on `33134cd`: tag Build **`47846554771`** **SUCCESS**; Release **`47846554962`**
  **SUCCESS** — version/metadata gate (`0.2.4` == `mod_version`), static checks, clean build,
  **`All 67 required tests passed :)`**, `verify_release_jar.py` hard gate, and all three assets **`uploaded`**:
  **`skylla-0.2.4-forge-1.20.1.jar` (1,023,868 B)** and
  **`skylla-v0.2.4-constellation.png` (1,379,085 B)**. Live release body matches
  `releases/v0.2.4/release-notes.md` with the versioned poster embed at
  `https://github.com/thehardysaint/SKYLLA/releases/tag/v0.2.4`.

### 2026-12-06 — v0.2.5 Full-Screen Scissor & Render-State Stability Hotfix

- **User regression report on v0.2.4:** opening the mod's HUD/interface (`L`) made the UI appear in the bottom-left /
  lower corner of the screen and froze the entire game, persisting after menu close.
- **Root cause (confirmed by call-graph trace):** default constellation view (`!listMode && viewport.w() >= 260 &&
  viewport.h() >= 140`) nests `SkillTreeView.renderCanvas` `GuiDraw.withScissor(viewport)` (`:1028`) around
  `renderChromeBackplates` (`:1933`) → `renderMinimapBackplates` (`:1953` / `:2011`) **on frame 1**.
  `GuiDraw.withScissor` nested exit called `g.enableScissor(parent)` instead of popping the child. In MC 1.20.1,
  `GuiGraphics.enableScissor` **pushes** an intersection onto `ScissorStack` while `disableScissor` **pops** one entry
  (restoring remaining top or disabling GL scissor when empty). Re-pushing parent produced `parent ∩ child = minimap`;
  the single outer `disableScissor()` popped only that duplicate and left **global `RenderSystem` / GL scissor enabled
  on the minimap rect**, while `GuiDraw.scissorDepth` returned to `0`. GL scissor is bottom-left-origin and clips
  `glClear` as well as world & GUI geometry: everything outside the box stopped updating on its last frame, later
  popovers/footers clipped away, and closing the screen never disabled GL scissor. Headless dedicated-server GameTests
  never exercise `GuiGraphics`/OpenGL, and v0.2.4 only reduced CPU/overdraw without touching `GuiDraw`. Secondary flaws:
  `Math.min(scissorDepth, 7)` overwrote slot 7 past 8 levels, and raw GUI-int coords ignored pose translations.
- **Scissor fix:**
  - `GuiDraw.withScissor` now performs a strict **1:1 `enableScissor` / `disableScissor`** pair with the single pop in
    `finally` (plus defensive over-depth unwind); local `SCISSOR_STACK` is used only for conservative empty culling.
  - New client-import-free `client/ScissorMath.java` (`transformedBounds` / `bounds` / `intersectInPlace`) transforms all
    four local corners through JOML 2D affine pose (`m00,m01,m10,m11,m30,m31`), rounds **outward** (`floor`/`ceil`),
    clamps to `[0, guiW]×[0, guiH]` without int overflow, normalizes inverted corners, and rejects zero-area, minimized,
    off-screen, `NaN`/`Infinity`, or overflowing-corner inputs before touching GL.
  - `GuiDraw.unwindScissor(g)` fail-safe runs in `RuneMenuScreen.render` `finally` and on caught HUD errors;
    `RuneMenuScreen.init` clamps shell/content rect sizes to `>= 0`.
  - `tools/check_static.py` registers `ScissorMath.java` in `pure_math_files` and enforces: no raw
    `enableScissor`/`disableScissor` outside `GuiDraw`, exactly one `enableScissor` call in `GuiDraw`, and zero
    `enableScissor` calls inside any `finally` block.
- **Additional hardening:**
  - `SkyllaHudOverlay.drawChip` → finite `px/py/scale/alphaScale/pulse/fraction` guards + `try/finally popPose()`
    around `drawChipLocal`; `onRenderOverlay` delegates to `renderOverlay` inside a `try/catch (RuntimeException)` that
    unwinds scissor state and logs **at most once per 10 s** (prevents Forge's per-frame uncaught-listener stack-trace
    storm from locking up the client if another HUD mod causes an unexpected runtime failure).
  - `SellView` 2× item pose wrapped in `try/finally popPose()`; `GuiDraw` quad/gradient/outline/thickLine/polyline/bezier/
    dashedLine/arc/octagon/glow entry points guard `NaN`/`Infinity` (and runaway dash counts) before `BufferBuilder`.
  - `UiClock.ensureActiveForScreen()` invoked from `RuneMenuScreen.render` advances only when `onFrameStart` has not run
    within 100 ms (F1 / canceled `RenderGuiEvent.Pre`); `RuneMenuButton` invalidates label caches via
    `GuiDraw.textCacheEpoch()` bumped by `clearTextCaches()`.
- **Tests & gates:** 67 → **68** GameTests (`v25_scissor_math_pose_bounds_intersection_and_nesting_balance` in
  `SkyllaGameTests`, FQ `java.util.*`): identity/inverted rects, translations, positive/negative scales × rotations with
  4-corner containment & tightness, exact 45° `±10√2 → ±15` AABB, window clamps, off-screen/minimized skips, NaN/Inf &
  corner-overflow rejection, `Integer.MIN_VALUE..MAX_VALUE` clamp, disjoint normalized intersection, 2,000-frame
  vanilla-`ScissorStack`-model push/pop balance ending empty with GL scissor OFF each frame, and reproduction of the
  pre-v0.2.5 leaked-minimap state when parent is re-pushed. `build.yml` / `release.yml` `--expected 68`;
  `verify_release_jar.py` requires `ScissorMath.class`. Protocol `"7"` / schema `2` / balance unchanged.
- **Static gate:** `python3 tools/check_static.py` passes (`122 Java classes`).
- **v0.2.5 CI & publication (verified):**
  - First PR #18 commit `e8ceb1f` (runs `48068994687` / `48068983682`) failed `:compileJava` on `rotatedGlowAdditive`
    finite guard referencing `centerX`/`centerY` instead of its `cx`/`cy` parameters; `3400e3c` (`48069281751` /
    `48069269161`) added the poster & diagonal AABB bound before that identifier fix. Fixed in **`6240107`** (also
    double-precision dash cursors, `dash > 0` guard, `segLen` finite / 1M-px sanity cap & 8192-step chord budget).
  - PR #18 `6240107` runs: push Build **`48069536615`** & PR Build **`48069548809`** **SUCCESS** — static checks
    (`122 Java classes`), clean `skylla-0.2.5-forge-1.20.1.jar` (**1,027,864 B**), **`All 68 required tests passed :)`**.
  - Merged PR #18 into `main` @ **`25535d01bb972e65c45cf8743eb5897acd2fc7c8`**; main Build **`48070547830`** **SUCCESS**.
  - Annotated tag **`v0.2.5`** pushed on `25535d0`: tag Build **`48070597745`** **SUCCESS**; Release **`48070597797`**
    **SUCCESS** — `0.2.5` version/metadata gate, static checks, clean build, **`All 68 required tests passed :)`**,
    `verify_release_jar.py` hard gate (including `ScissorMath.class`), and all assets **`uploaded`**:
    `skylla-0.2.5-forge-1.20.1.jar` (**1,027,864 B**),
    `skylla-v0.2.5-constellation.png` (**1,373,925 B**). `python3 tools/sync_release_art.py --tags v0.2.5` confirms
    live release body + poster parity at `https://github.com/thehardysaint/SKYLLA/releases/tag/v0.2.5`.

---

## Milestone 13 — v0.3.0: Constellation Ascension (2026-12-06)

- **Scope:** protocol **`8`**, player profile schema **`3`**, Sealed Rune item schema **`2`**, `mod_version=0.3.0`.
  **252 runes** (12 categories × 36 families × I–VII; 144 Store-purchasable I–IV), **265 constellation nodes**
  (1 Nexus + 12 category hubs + 252 runes), **7 chests**, **7 tome loot rules / 28 vanilla tables**,
  **86 discovery JSONs**, **272-slot 576×612 atlas**, **1,620 `en_us.json` keys**, **139 Java classes**, **84 `@GameTest`s**.
- **M1 — Roster & new mechanics:**
  - `RuneRarity` gains `RELIC` (VI, `0xFF8A5C`) and `TRANSCENDENT` (VII, `0x9BF6FF`) with sort-order clamping;
    `RuneCategories` adds `EMBER`, `CHRONOS`, `VOID`, `TIDE`; `RuneMechanic` + `RuneCatalog` register 12 new
    I–VII families (`cinderwake`, `wildfire`, `phoenix`, `timewarp`, `rewind`, `tempo`, `singularity`, `nullveil`,
    `eclipse`, `leviathan`, `undertow`, `springtide`) and extend all 24 legacy families to VI/VII with I–V untouched.
  - `LeveledRuneAbility` + `RuneMath` implement all 12 mechanics (`cinderwakeBonus`, `leviathanDamage`,
    `rewindRefund` capped at `RuneRewindTracker.BANK_CAP_FRACTION = 0.5`, `DEFAULT_DELAY_TICKS = 30L`,
    `tempoBonusPercent`, `wouldBeAtOrBelowHealthPercent`, NaN-safe `amplifyDamage` ≤10,000%), backed by
    `RuneTempoTracker` (UUID-keyed `STATES.remove(uuid, state)` on expiry) and `RuneRewindTracker`
    (`RuneCooldowns.tryStart` BEFORE `schedule`, full-HP bank maturation + `rewindMatured` sync even at full HP).
  - `RuneTriggerEffects` / `RuneProcService` emit server FX + event-driven `S2CRuneProcPacket` pulses (32-tick window).
- **M2 — Resonance, Ascension & Attunement Sets:**
  - `PlayerRuneProfile` schema `3` adds `resonance`, `totalResonanceEarned`, `totalResonanceSpent`,
    once-per-rune keystone rebate ledger, and 3 sanitized `LoadoutPreset` slots; unknown rune IDs stay preserved;
    admin `setResonance` adjusts balance without falsifying lifetime earned/spent counters.
  - `[ascension]` server config + `AscensionRules` / `AscensionMath` / `AscensionService`:
    Res `40 + base/div` (VI) & `120 + base/div` (VII); coins `max(1500, ceilTo25(35% × prereq ref))` (MAX-safe);
    ordered blockers `UNKNOWN_RUNE → DISABLED → INVALID_TIER → RUNE_DISABLED → ALREADY_OWNED → HIGHER_TIER_OWNED →
    MISSING_PREREQUISITE → INSUFFICIENT_BOTH → INSUFFICIENT_COINS → INSUFFICIENT_RESONANCE → READY`;
    atomic dual-currency commit **keeping the prerequisite tier**; single keystone rebate per unlock path (`+10/+25/+60`).
  - `TomeService.decipher` credits coin salvage + tier-scaled Resonance (`4/6/10/16/30/50/90` @35%) in ONE mutation/sync;
    `ChestService` grants `chestResonance(price, 3%)` (`+96` Relic / `+225` Transcendent) **only on rune unlock**.
  - `LoadoutMath` / `LoadoutPreview` resolve highest owned+enabled tier per saved family within active cap
    (`RuneLoadout::compareIds` tie-break); cap `0` / `NO_USABLE_RUNES` / `ACTIVATION_NOT_REQUIRED` leave loadout unmutated;
    `LoadoutPreset.decode` retains raw saved slot for accurate UI diffs; `S2CSyncProfilePacket` sanitizes before counting.
- **M3 — Wire & commands:** protocol `"8"` adds id 8 `C2SAscendRunePacket` (4-tick limit), id 9
  `C2SLoadoutPresetPacket` (`SAVE`/`APPLY`/`CLEAR`, 3-tick limit), id 10 `S2CRuneProcPacket`; `AbilityTuning`
  widens to 9 components (7/8-arg decode compat → `-1`); `S2CSyncRuneStatusPacket` carries packed 3×21-bit
  non-negative `RuneGaugeMath` gauges + clamped tick maps; `S2CChestOpenedPacket` adds `resonanceEarned` (6-arg compat → 0).
  C2S rate-limit maps clear on disconnect; client status/proc caches clear on logout. `/skylla rune ascend`,
  `/skylla loadout save|apply|clear <1..3>`, and `/skylla resonance get|give|take|set` join `/skylla`.
- **M4 — Organic tree & Inspector:** `OrganicTreeLayout` + `SkillTreeGraph` + `SkillTreeEdge` (`TRUNK`, `BRANCH`,
  `ASCENSION`, `CONVERGENCE`) grow 265 nodes within `MAX_COORD = 6400` (`TreeCamera.MIN_ZOOM = 0.06`);
  `TreeViewFilter` cycles `ALL → V+ → VI+ → VII` via the canvas tier-lens button (`F` stays Fit / Focus Category);
  `RuneInspectorPanel` adds a 7-pip track + `AscensionPreview` cost/blocker block & `Ascend` action;
  `LoadoutPresetPopover` (`P`, Active Runes ▾ / right-click, `Ctrl+1..3` quick apply) previews attuned/+add/−remove/unavailable;
  `RuneMenuScreen` adds the ◆ Resonance header pill & `flushPendingSave` on close; `SkillTreeView` gates coronae on J1
  detail and zeroes `dashPhase` under Reduced Motion.
- **M5 — HUD, shell & lifecycle:** `HudLayoutMath` raises `MAX_MAX_CHIPS = 16`, adds `Skin` (`ABYSSAL`/`PRISM`/`RELIC`),
  `WalletMode` (`OFF`/`ON_CHANGE`/`ALWAYS`) with rect-accurate `(x,y,w,h)` `walletRect`, `procFlashStrength`
  (`age < -40 || age >= 32 || NaN → 0`) & `procScaleBump`; `RuneLiveStatus` orders `STACKS` / `BANK` (before `COOLDOWN`);
  `SettingsPopover` adds Ascend preset, Relic VI + Tempo preview badges, skin/rim/proc/wallet controls;
  `SkyllaHudOverlay` renders `×N/max` Tempo stacks, `♥` Rewind banks, proc flashes, rarity rims, hold-`Left Alt` details,
  and caption-scaled wallet inside the v0.2.5 throttled error/scissor boundary.
- **M6 — Assets, datapacks & gates:**
  - `generate_datapacks_v021.py` → 7 chests (Relic Cache 3,200c / 60% dup / 91.55% rune; Transcendent Vault 7,500c /
    65% dup / 89.51% rune / ~1.40% VII; all 5 original pools widened to 36 families: 62.11% / 73.17% / 78.84% / 95.19% /
    100%), 7 loot rules across 28 vanilla tables (+ Village Sanctuaries 6% ×4 & Ocean Depths 12% ×4, rare VI in End/Ancient),
    86 discovery rules (36 adv + 34 kill base-I + 12 V + 4 VI; boss fallback remains II–V `40/25/20/6`).
  - `generate_lang_v021.py` → 1,620 keys (chest Resonance wording states rune-unlock-only).
  - `generate_v021_icons.py` + `generate_tree_textures.py` → 252 rune PNGs (**121 legacy PNGs SHA-256 identical** to v0.2.5;
    VI/VII rarity rims over 36 glyphs), 7 chest sprites, 14 tree sprites; 272-slot 576×612 atlas.
  - `check_static.py` & `verify_release_jar.py` updated for 36 families / 252 runes / 12 categories / ≥1,600 lang keys /
    new pure-math & core classes; `SkyllaGameTests` grows 68 → **84** (16 `v30_*` tests + updated fixtures: admin
    `setResonance` lifetime `130L`, `ClientRuneStatusCache.clear()` before idle Tempo inspect); both workflows `--expected 84`.
- **Release art & docs:**
  - `render_release_trees.py` + `sync_release_art.py` + `release-art-backfill.yml` add `v0.3.0` (`tree_v030`,
    120-step exact-port `build_graph_v030`, VI/VII coronae & `CONVERGENCE` webs, de-overlapped 12-cat nameplates,
    two-line I–VII rarity key, Resonance header pill, framed Ascendant HUD dock).
  - Render audit caught `parse_runes` counting only `new RuneLevelSpec(` — `lifesteal` & `stoneguard` use the
    `spec(lvl, power)` shorthand, yielding 240 runes / 253 nodes; parser now reads both forms and **asserts
    `252 runes / 265 nodes / 12 categories`**. Footer corrected to actual keybinds (`F: fit`, `All/V+/VI+/VII: tier lens`,
    `P: loadouts`). Poster committed at `releases/v0.3.0/constellation.png` (3200×1800) and embedded via
    `sync_release_art.py --tags v0.3.0 --update-notes-files`.
  - `README.md`, `docs/CURSEFORGE.md`, and `releases/v0.3.0/release-notes.md` updated against shipped code/lang/JSONs
    (12-family mechanics verified in `LeveledRuneAbility`, exact chest odds, protocol `8` / schema `3` upgrade steps).
- **Local gates (pre-push):** `python3 tools/check_static.py` PASS (139 classes); `git diff --check` clean;
  104 resource JSONs parse; 121/121 legacy rune PNG hashes unchanged; poster renders 252 runes / 265 nodes at 3200×1800.
- **v0.3.0 CI & publication (verified):**
  - **PR #20 commits `38e74f7` + `8ee103d`** (runs `48118653623` push / `48118665812` PR): static checks PASS; `:compileJava`
    failed on `AscensionService.describe(...)` (`Component` interface) `.withStyle(...)` in `AscensionService` &
    `RuneInspectorPanel` (fixed via `.copy().withStyle(...)`) and `LoadoutPresetPopover` calling `send(...)` instead of
    its `request(slot, action)` intent sender.
  - **`c9efe4c`** (runs `48119115078` push / `48119127908` PR): main + test compilation & jar build PASS; **76/84** GameTests
    passed on first server boot. Fixes for the 8 failures:
    1. `rune_chest_atomic_open_rate_limit_and_packets`: hand-built malformed reveal frame still wrote 6 fields — appended
       `writeVarLong(0L)` for `resonanceGranted` (+ round-trip `resonanceGranted == 0` assertions).
    2. `rune_chest_datapack_tiers_and_math`: Relic Cache (`6/8/10`, `260/284` rune, 60% dup) & Transcendent Vault
       (`10/10/10`, `256/286` rune incl. `4/286` VII, V+ only, 65% dup) DO have cashback bands; test now asserts exact weights.
    3. **Real hardening — negative gauge words:** `RuneGaugeMath.value/maxValue/windowTicks` masked `-packed` without rejecting
       sign-bit words; all three now return `0` for `packed <= 0L` and `S2CSyncRuneStatusPacket.sanitizeGauges` requires
       `value > 0L` before masking.
    4. **Real camera fix — wide soft-band wall crossing:** with `HARD 6000 / SOFT 3600`, outward fling inertia crossed
       `HARD_RADIUS` (`6041.6`) then soft spring + smoothing pulled `x` to `5992.31` before `clampToHardBounds()`, leaving
       outward radial velocity alive an extra frame. `TreeCamera.step` now projects onto the rim & cancels outward radial
       velocity at the sub-step crossing (verified numerically across 30–240 Hz, radial/diagonal/tangential glides; contact
       frame relaxes `6000 → 5951.55 → 5869.26` at 62.5 Hz without re-pinning tangential glide); v23 test asserts monotonic
       inward relaxation within `HARD_RADIUS`.
    5. `v30_new_offensive_math_and_ember_tide_combat`: split Wildfire guard assertions; freshly spawned, un-ticked `Cow`
       starts `remainingFireTicks == -1` in 1.20.1 (`bystanderFire=-1, hp=10.0, cowFire=0`), so unignited check uses `<= 0`.
    6. **Real datapack fix (latent since v0.2.1):** `advancement_sunder` pointed at `minecraft:adventure/overoverkill`
       (a post-1.20.1 advancement) — now `minecraft:adventure/bullseye` in `generate_datapacks_v021.py`, JSON, and CurseForge
       docs; v30 discovery test verifies all **36** advancements resolve on the 1.20.1 server, **34** explicit level-I kill
       hunts (+ `lifesteal`/`shura` undead & boss fallbacks), and **16** V/VI boss rules.
    7. `v30_keystone_rebates_chest_resonance_and_tome_salvage`: single seeded Vault open hit a 10.49% cashback band (3,750c);
       test now runs up to 64 funded rolls (asserting 0 Resonance on every empty cashback) then checks keystone + `+225` Res
       and v8 packet `resonanceGranted` on unlock, clearing `ChestService` rate limit at end.
    8. `v23_hud_layout_orientation_minimal_and_overflow`: clamp updated `[1, 8]` → `[1, 16]` (`MAX_MAX_CHIPS`).
  - **`a0a7d21`** (run `48122308981` PR): `:compileTestJava` caught `prevR` shadow & `LazyOptional.orElseThrow()` supplier;
    **`e55cdb2`** (run `48122641144` PR) reached **83/84** (only the fresh-cow `fireTicks == -1` check remained).
  - **`94fd42c`** runs: push Build **`48123295590`** & PR Build **`48123309287`** **SUCCESS** — static checks (`139 Java classes`),
    clean `skylla-0.3.0-forge-1.20.1.jar` (**1,392,566 B**), **`All 84 required tests passed :)`**.
  - Merged **PR #20** into `main` @ **`7eb08b7cc89f540d96fba3ef7e544f3e2188fb3c`**; main Build **`48123836371`** **SUCCESS**.
  - Annotated tag **`v0.3.0`** pushed on `7eb08b7`: tag Build **`48124371919`** **SUCCESS**; Release **`48124371845`** **SUCCESS**
    — version/notes gate, static checks, clean build, **`All 84 required tests passed :)`**, `verify_release_jar.py` + poster
    staging hard gates, and public release published at `https://github.com/thehardysaint/SKYLLA/releases/tag/v0.3.0` with
    poster-embedded notes and all three assets: `skylla-0.3.0-forge-1.20.1.jar` (**1,392,566 B**),
    `skylla-v0.3.0-constellation.png` (**1,765,722 B**, matching
    `releases/v0.3.0/constellation.png`). (Sandbox SNI allowlist blocks `release-assets.githubusercontent.com`, so direct
    asset re-download runs on GitHub-hosted CI.)

## Milestone 14 — Release Changelog Restyle & Store Publishing Hub

**Goal:** make every SKYLLA changelog read like a modern release note, and turn the repository into a
publishing station for CurseForge and Modrinth instead of a GitHub-only release pipeline.

### 1. Changelog style (all 12 releases rewritten)

Every `releases/<tag>/release-notes.md` was rewritten to one house style modelled on a Keep-a-Changelog +
conventional-commits hybrid:

- **Heading anchor:** `## [<version> · <codename>](compare/vPREV...vTHIS) (YYYY-MM-DD)` — the version is a
  link to the diff against its predecessor, followed by the date. No `# SKYLLA vX — title` line anymore.
- **Poster second:** the constellation poster image sits directly under the heading, then the tagline, then a
  one-paragraph summary.
- **Sections:** `### Highlights` (outcome-first bullets with bold lead-ins), `### Changes` (grouped under bold
  `####` subsections), `### Fixed` (numbered audit findings where a release is a fix pass),
  `### ⚠ BREAKING CHANGES` (only when something actually breaks), `### Upgrading`, `### Verification`
  (static checks, GameTest count, jar audit, checksum), and a `**Full changelog:**` footer.
- **Tables kept** on GitHub for rune rosters, chest odds, and the discovery mix — they are the densest way to
  convey numbers.
- **No facts dropped:** the rewrite is a restructure, not a summary. Every number, config key, command, test
  count, and platform note from the previous notes survives, reorganised into the new ladder.

`tools/sync_release_art.py` was extended for the new anchor: `embed_image_in_notes` now prefers the first
`## [` release heading (falling back to `# SKYLLA ...`, then the top of the file) and only scans the first
five lines, so body headings can never attract the poster. Verified idempotent across all 12 releases.

### 2. Store publishing hub (`store/`, `tools/sync_release_platforms.py`)

`releases/<tag>/release-notes.md` remains the single source of truth. New generator
`tools/sync_release_platforms.py` (standard library only, `--all`, `--tags`, `--check`, `--stats`) derives:

- `store/curseforge/<version>-changelog.md` and `store/modrinth/<version>-changelog.md` — paste-in changelogs
  for the store editors. Deliberately **not** a copy of GitHub: the heading ladder collapses into bold
  `**✦ Highlights**` / `**What changed**` lead-ins separated by `---`, markdown tables flatten into one bullet
  per row (`**Worn Chest** — Price: 100 · Rune Chance: 62.11% …`, merging category+family and rune+category
  identity columns while de-duplicating bold), the poster and compare links are stripped (the store page
  provides its own chrome), and an **Installing & upgrading** block, a **Links** block, and a
  verify-your-download line are appended.
- `store/github/<version>-changelog.md` — frozen copy of what the GitHub release published.
- `store/<platform>/upload.md` — upload sheets quoting the newest tag: exact jar name and download URL,
  title/version fields, compatibility dropdowns (`1.20.1`, Forge, client+server, Java 17), dependency table,
  and before/after-publish checklists.
- `store/<platform>/project-description.md` / `project-body.md` — the long project page mirrored from
  `docs/CURSEFORGE.md` (HTML comments stripped; Modrinth additionally gets a self-contained title, tagline,
  and intro because its body is the page).
- `store/links.md` — every release with download, checksum, notes, compare, and store shortcuts plus
  copy-paste verification commands.
- `store/preview/index.html`, `curseforge.html`, `modrinth.html` — self-contained styled HTML previews rendered
  from the generated Markdown by a small built-in converter (escapes HTML, handles fences, nested bullets,
  blockquotes, inline code/emphasis/links/images) so a changelog can be eyeballed in a browser before pasting.

Supporting docs: `store/README.md` (hub map and the "one rule"), `store/templates/release-notes.md`,
`store/templates/curseforge-changelog.md` (shape reference), `store/templates/upload-checklist.md`, and
`docs/RELEASING.md` (end-to-end release → store checklist; README's build section links to it).

**Guard:** `.github/workflows/release.yml` gained a *Verify store changelog copy is current* step after the
static checks — it regenerates everything and fails the release if `store/` or `releases/` changed, so a tag can
never publish with stale or un-synced store copy.

### 3. Author handle

`mod_authors=HardySaint` → `mod_authors=hardysaint` in `gradle.properties`. That value feeds
`mods.toml` `authors`, the `pom.properties`, and the jar manifest vendor fields via `build.gradle`, so the
in-jar author string now matches the lowercase handle used everywhere else (repository owner, package id
`com.hardysaint.skylla`, issue tracker URLs). No class, package, or resource paths changed.

### Notes

- Store copy sizes today: 4.4k characters for v0.0.2 up to **19.8k** for v0.3.0 — both stores scroll, and the
  flagship expansion is expected to be long.
- `tools/sync_release_platforms.py --check` is the fast local equivalent of the release guard.
- `mod_version` stayed `0.3.0` during this milestone; it changed documentation, store copy, and the author
  string only, so it needed no re-tag and no re-release of `v0.3.0`.

## Milestone 15 — v0.3.1: Tenfold Ascension, I–X Lineages (2026-12-06)

**Goal:** answer "runes have about 6 levels, right? rise them to 10 and make them much better" — while correcting
the premise (the catalog was at **I–VII / 252 runes**, not six) and keeping every published v0.3.0 number intact.

### 1. One curve instead of 108 hand-authored rows

Adding VIII–X by hand would have meant 108 new `RuneLevelSpec` rows across 36 families, each easy to get
inconsistent with its neighbours. Instead `rune/RuneTierCurve.java` derives them from VII under one rule set:

- **Power** × `1.25 / 1.22 / 1.20`, clamped per mechanic to what the ability code can actually consume
  (`ABSORB_CEILING` 100, `MITIGATION_CEILING` 60, `SHURA_CEILING` 100, `REWIND_CEILING` 50,
  `COLOSSUS_HP_CEILING` 60).
- **Cooldown** × `0.90 / 0.92 / 0.94`, floored per mechanic family (defensive 6s, sustain 1.8s, reactive 3s,
  everything else 1s) so no lineage can reach a free cooldown.
- **Duration** × `1.26 / 1.24 / 1.22` — the primary upgrade axis for Bloodrush, Wither, Timewarp, Frenzy, Blight.
- **Amplifiers** +1 per tier to a cap of 5; radius/count +1 per tier to 12.

`RuneCatalog.register()` now calls `extendToMax(mechanic, levels)` and `RuneFamily` validates ten levels, so
levels I–VII keep the exact v0.3.0 values and IDs with zero copy-paste risk.

### 2. The bug the simulation caught

A Python mirror of the curve (run against the real `RuneCatalog` source before committing) surfaced three
problems that would have shipped:

1. **Direction-blind `secondary`.** Aegis, Rewind, and Renewal use `secondary` as a *lower-is-better* stat
   (heavy-hit threshold, heal lockout). Multiplying it upward would have made Aegis VIII absorb **only on hits
   above 22.5% max HP** — a strict downgrade. `secondaryFallsWithTier()` now inverts those three and
   `secondaryFloor()` keeps them sane (Aegis 6%, Rewind 22%, Renewal 0.6s).
2. **Floor-equals-ceiling inversion.** The first descending implementation used `secondaryCeiling()` as the
   lower bound, which would have pushed Renewal's 3.5s lockout up to **100s**. Separate floor/ceiling tables fix it.
3. **Ceiling-bound no-ops.** Shura is already at its 100% cap at VII, and Renewal/Frenzy sat exactly on a 60/30
   tick floor, so X would have been identical to VII. Amplifier and duration now carry those families
   (Shura X gains +3% proc chance, Frenzy X reaches amplifier V + IV and a 24-tick cooldown).

### 3. Everything that hardcoded 7 / 252 / VII

- **Rarities:** `ASCENDANT(8)`, `SOVEREIGN(9)`, `ETERNAL(10)`; `fromSortOrder` clamps to `ETERNAL`; `isAscended()`
  and `isKeystone()` use `>=`, so the new tiers inherited both semantics with no extra branching.
- **Ascension:** `AscensionRules` carries five Resonance bases (`relic/transcendent/ascendant/sovereign/eternal`),
  `coinCost(targetLevel, price)` applies escalating `35/35/60/90/150%` shares and `1500/1500/60k/250k/1M` floors,
  and `keystoneUnlockBonus`/`tomeSalvageResonance` gained explicit VIII–X cases (they previously **silently paid
  nothing** for unknown levels — a hard classic-default trap).
- **UI:** three new accents (`ACCENT_ASCENDANT/SOVEREIGN/ETERNAL`), `F_ASCENDANT/F_SOVEREIGN/F_ETERNAL_TIER`
  node flags plus `F_APEX`, a new `corona_apex.png` (16 lances, triple orbital band, 16-point prism star) tinted
  gold/violet/jade, and a six-stop tier lens (`TreeViewFilter.ASCENDANT` VIII+, `ETERNAL` IX+).
- **Tree:** 373 nodes, `MAX_COORD` 7400/trailing world radius 7600, `TreeCamera` soft 4600 / hard 7200 so the new
  rings sit inside the pan bounds.
- **Assets:** 108 new rune icons (`tools/generate_v031_apex_icons.py`), 3 new chest emblems
  (`tools/generate_v031_chest_icons.py`), atlas rebuilt to **383 slots / 576×864**, lang regenerated to
  **2,064 keys** with `ROMAN`/`TIER_WORD` through X.
- **Datapacks:** Ascendant Reliquary (20k), Sovereign Sanctum (55k), Eternal Apex (150k). Own-tier jackpots are
  deliberately **~1.0%** vs VII's ~1.40% — VIII–X stay Ascension-primary.
- **Guards:** `check_static.py` (360 runes, 11 rarities, 576×864, `RuneTierCurve` in the pure-math allowlist),
  `verify_release_jar.py` (360 IDs, 10 chests), `render_release_trees.py` (rarity tables and `min(10, …)`
  catalog parse, `tree_v031` era), and `--expected 84` → **85**.

### 4. Proof, not vibes

New GameTest `v31_apex_tiers_are_strictly_stronger_than_vii` walks all 36 families and asserts: ten levels each,
strictly rising prices I–X, X never losing power vs VII, X beating VII on at least one real axis, per-mechanic
cooldown floors respected, and monotonicity across VIII→IX→X. Flagship spot checks cover Lifesteal (+82%),
Aegis (absorb up *and* cooldown down), and Renewal (descending lockout).

### Notes

- `mod_version=0.3.1`, protocol **`9`**. `v0.3.0` was **not** re-tagged or re-released.
- I–VII numbers, IDs, prices, `LEGACY_V1_UPGRADES`, and all legacy icon PNGs are unchanged, so v0.3.0 profiles,
  sealed runes, and datapacks keep working without migration.
- Store copy regenerated for both CurseForge and Modrinth (`sync_release_platforms.py --all`), distinct from the
  GitHub release body by construction.

## Milestone 16 — v0.3.2: Whole-Line Forge Support (47.x) (2026-12-06)

**Goal:** "make mod support all forge 1.20.1 versions, not only 47.4.27 but also all other."

### 1. What actually restricted loading

Only one thing: `forge_version_range=[47.4.27,)` in `gradle.properties`, which `mods.toml` interpolates into the
Forge dependency's `versionRange`. Everything at or above 47.4.27 loaded; every earlier 1.20.1 build (47.0.0 …
47.4.26) was refused by Forge at dependency resolution. The **loader** range (`loaderVersion="[47,)"`) was
already permissive, and the Minecraft range (`[1.20.1,1.21)`) was already correct.

An API audit of `net.minecraftforge.*` usage suggested the mod touched nothing newer than 47.0.0 ships: FML
lifecycle, `NetworkRegistry.ChannelBuilder` / `SimpleChannel`, the event bus (`TickEvent`, `LivingDamageEvent`,
`AttachCapabilitiesEvent`, `RegisterCommandsEvent`, `OnDatapackSyncEvent`, `BuildCreativeModeTabContentsEvent`),
registries, capabilities, `ForgeConfigSpec`, global loot modifiers, and the client overlay/keymapping events.

**That audit was incomplete, and CI proved it.** The first run of the new compat job failed to compile against
47.0.0 with 18 errors across 3 helpers — not Forge event APIs at all, but three *vanilla/Forge conveniences
backported from 1.21 into later 47.x builds*:

| Helper | Present since | Replacement |
| :--- | :--- | :--- |
| `ResourceLocation.fromNamespaceAndPath(ns, path)` | later 47.4.x | `new ResourceLocation(ns, path)` |
| `ResourceLocation.parse(String)` | later 47.4.x | `new ResourceLocation(String)` |
| `FMLJavaModLoadingContext#getContainer()` | later 47.4.x | `ModLoadingContext.get().getContainer()` |

So 0.3.1 was compiled against APIs the oldest 1.20.1 builds never had — which means the old narrow range was
hiding a real bug, not just being conservative. All 19 call sites (15 main, 4 test) were routed through one seam,
`com.hardysaint.skylla.compat.ForgeCompat`. This is the argument for *testing* the claim instead of asserting it:
a hand audit missed it and a compiler found it in 47 seconds.

A second, runtime-only gap surfaced after the build went green: FML 47.0.0 constructs a mod with
`getDeclaredConstructor()` and had no constructor injection, so `Skylla(FMLJavaModLoadingContext)` — the signature
later builds accept — failed with `NoSuchMethodException` when the server booted. The entry point is now a no-arg
constructor using `FMLJavaModLoadingContext.get()`, valid across the whole line. The client config similarly
resolves its `ModContainer` from `ModList.get()` rather than the thread-local active container, which also removes
a latent "wrong TOML" hazard. Compiling on the oldest build would never have caught this; only booting it did.

### 2. The change

| Key | Before | After |
| :--- | :--- | :--- |
| `forge_version` (build/test toolchain) | `47.4.27` | `47.4.29` (newest 1.20.1 release) |
| `forge_version_range` (shipped dependency) | `[47.4.27,)` | **`[47,)`** |
| `minecraft_version_range` | `[1.20.1,1.21)` | unchanged |
| Java call sites using post-47.0.0 helpers | 19 | **0** (via `ForgeCompat`) |

Building on the newest build while declaring the widest range is deliberate: the compiler checks the newest API
surface, and the runtime promise covers the line. The `-Pforge_version=` override makes any build reproducible.

### 3. Making "supports all 47.x" a tested claim

A declaration alone is a promise. `build.yml` gains a second job,
**`Compat · oldest 1.20.1 Forge (47.0.0)`**, that:

1. runs `./gradlew build -Pforge_version=47.0.0`,
2. boots a **dedicated server** on 47.0.0 with that jar and runs the full **85-test** GameTest suite,
3. uploads `compat-build.log` / `compat-gametest.log` as an artifact on failure.

It runs in parallel with the main job on every push and PR. If a future change reaches for an API added after
47.0.0, this job fails before a jar is published — the range then gets renegotiated deliberately instead of
silently breaking old servers.

### 4. Guards and copy

- `tools/verify_release_jar.py` now asserts the *published* `mods.toml` really contains
  `versionRange="[47,)"` and pins no specific 47.x build — the release notes had claimed this audit
  existed when it did not, so the claim was made true rather than deleted. Both failure modes verified by
  feeding it pinned variants.
- `tools/check_static.py` fails if `forge_version_range` ≠ `[47,)`, if `forge_version` leaves the 47.x line, if
  `minecraft_version_range` widens past the tested `[1.20.1,1.21)`, if `mods.toml` stops interpolating
  `${forge_version_range}`, or if `fromNamespaceAndPath` / `ResourceLocation.parse` / `getContainer()` reappear in
  compiled code. Each rule verified by temporary reversion — caught, reported, exited non-zero.
- ForgeGradle CI cache keys now hash `gradle.properties`, so a toolchain bump can't reuse a stale cache.
- 37 generated store files, `README.md`, `docs/RELEASING.md` (new "Forge compatibility contract" section),
  `docs/CURSEFORGE.md`, and `store/README.md` updated. Store upload sheets now instruct leaving the Forge
  version dropdown empty ("all") and list the dependency as `>= 47` with built/tested builds spelled out.

### Notes

- **No protocol bump.** No packet, field, or payload changed, so protocol stays **`9`** and 0.3.1 ↔ 0.3.2 remain
  wire-compatible. Bumping to `10` purely because the version string changed would have needlessly broken
  mixed-version servers — the release notes were corrected mid-draft for this reason.
- No behavioural, data, or config changes; profiles (schema 3), sealed runes (schema 2), and both TOMLs carry
  over. The Java diff is 19 mechanical call-site swaps to `ForgeCompat` — identical semantics.
- Historical release notes and store changelogs keep their original `47.4.27+` wording — only the *current*
  requirement was rewritten. Rewriting published changelogs would have been revisionist.

## Milestone 17 — v0.3.3: Second Forge (Forge + NeoForge) (2026-12-06)

**Goal:** "Fabric + NeoForge 1.20.1 support… we will be working fabric+forge+neoforge from now on."

### 1. What was actually achievable, established before writing code

Three facts changed the plan, and all three came from checking rather than assuming:

1. **NeoForge's 1.20.1 line is Forge 47.1 forked.** It is published as `net.neoforged:forge:1.20.1-47.1.5`
   through `1.20.1-47.1.106` (last build May 2024), keeps the `net.minecraftforge` packages and the `forge`
   mod id. So a NeoForge jar is the *same code*, not a port.
2. **It stopped at 47.1.106.** A `[47,)` NeoForge jar would promise 47.4 APIs that build never had. The
   NeoForge jar therefore declares **`[47.1,47.2)`** — it claims only what was tested.
3. **Fabric is a real port.** 42 of 104 non-client files import Forge directly, and `client/` is 14,215 lines
   across 36 files. Capabilities, `SimpleChannel`, both `ForgeConfigSpec`s and the GameTest harness have no
   drop-in Fabric equivalent.

The user chose: ship Forge + NeoForge now, Fabric as v0.4.0 with **full parity**, and no stub jar.

### 2. One source set, two targets

`build.gradle` takes `-Ploader=forge|neoforge`. The switch selects exactly three things:

| | Forge | NeoForge |
| :--- | :--- | :--- |
| Dependency | `net.minecraftforge:forge:1.20.1-47.4.29` | `net.neoforged:forge:1.20.1-47.1.106` |
| Declared range | `[47,)` | `[47.1,47.2)` |
| Jar name | `skylla-<v>-forge-1.20.1.jar` | `skylla-<v>-neoforge-1.20.1.jar` |

No loader-specific source directories were needed. The only API that differed — `FMLJavaModLoadingContext#getContainer()`,
added in Forge 47.4 and absent from NeoForge's 47.1 fork — was already routed through `ForgeCompat.modContainer()`,
which resolves the container from `ModList`, so it compiles identically on both.

### 3. What CI proves

`build.yml` gained a third job, `NeoForge 1.20.1 (47.1.106)`, that builds with `-Ploader=neoforge` and boots a
dedicated server, gated on 85/85. The three jobs now cover: newest Forge (47.4.29), oldest Forge (47.0.0), and
NeoForge (47.1.106) — **255 GameTest runs per push**. The NeoForge log confirms it is a real NeoForge runtime
(`Forge mod loading, version 47.1.106`, `net.neoforged.fancymodloader` 47.2.2 on the classpath), not a Forge
build wearing a different filename.

### 4. Resolution had to be earned

Getting `net.neoforged:forge` userdev to resolve took three attempts, each caught by CI:

1. `Could not resolve net.neoforged:forge:…:userdev` — the repo was only in `buildscript`, but ForgeGradle's
   `minecraft` configuration resolves from *project* repositories. Added `maven.neoforged.net/releases`.
2. `Could not find net.neoforged.fancymodloader:*:47.2.2` — a `content { includeGroup 'net.neoforged' }` filter
   excluded the `net.neoforged.fancymodloader` group.
3. **Self-inflicted, and it broke all three jobs:** replacing that filter with `includeGroupByRegex 'net\.neoforged(\..*)?'`
   is not legal Groovy — `\(` is an invalid escape in a single-quoted string, so `build.gradle` failed to compile
   for *every* target. The filter was removed entirely; it was only an optimisation.

The lesson is recorded here deliberately: a build-script edit that cannot be syntax-checked locally should be
made as small as possible, because it fails globally and costs a full CI cycle.

### 5. Release plumbing

- `release.yml` builds, boot-tests and stages **both** jars, running `verify_release_jar.py --loader <name>` on each.
- `verify_release_jar.py` knows each loader's legal range and fails if neither matches, or if any concrete build
  number appears inside the declared dependency range.
- `sync_release_platforms.py` gained `LOADER_JARS`/`jar_names()`/`primary_jar()` so the links table and both
  upload sheets list two files with their distinct ranges instead of one hardcoded name.
- `render_release_trees.py` gained a v0.3.3 poster and a `loaders` badge field, so dual-loader releases read
  `PROTOCOL 9 · FORGE + NEOFORGE 1.20.1` instead of implying Forge only.

### Notes

- **Protocol stays `9`.** No packet, field or payload changed. A Forge client and a NeoForge server are not a
  supported pairing in general — users must match their loader — but 0.3.2 ↔ 0.3.3 remain wire-compatible.
- **No data or config migration.** Profile schema 3, sealed rune schema 2, both TOMLs, all progression carry over.
- Fabric work starts after this release; nothing in v0.3.3 pretends otherwise.

---

## v0.3.4 — Third Loader (Fabric) (2026-12-06)

### 1. The Fabric jar was not a Fabric mod

The port compiled for the first time and the CI job still failed with `No test batches were given!`. The
loader log held the answer: `Loading 45 mods`, every one of them Fabric API, and **no skylla**.

`src/fabric/resources` had never been added as a resource directory. Every Fabric build produced a jar of
classes with nothing that identifies it to the loader — so the access widener was not in the jar either.
Nothing in the code was wrong; the jar simply was not a mod. There is now a CI step that unzips the built
jar and fails on a missing `fabric.mod.json`, access widener or main entrypoint class.

The follow-on was equally quiet: `remapJar`, the jar that actually ships for Fabric, kept its default name
`skylla-0.3.4.jar` while the other two were loader-qualified. Three jars cannot have a shared naming scheme
two thirds of the time, and `release.yml` was already looking for the full name.

### 2. The port's shape

`src/main/java` already held everything loader-neutral, so the Fabric side is adapters, not a second
implementation:

| Concern | Fabric approach |
| :--- | :--- |
| Profile storage | per-UUID NBT under `<world>/skylla/`; 1.20.1 has no attachment API and a mixin was not worth it for state `PlayerRuneProfile` already serialises |
| Item | `BuiltInRegistries.ITEM` directly (no deferred registry) |
| Datapacks | five vanilla listeners bridged onto `ResourceManagerHelper` |
| Combat | `ALLOW_DAMAGE` for abilities, `AFTER_DEATH` for kill discovery |
| Lifecycle | join / disconnect / respawn / world change / server start & stop |
| Client | `HudRenderCallback`, `ClientTickEvents`, keybind helper, logout cache reset |

`DiscoveryReloadListener` and `SellValueReloadListener` were loader-locked only by one
`ForgeRegistries.containsKey` call each, so they moved to `src/main/java`. **One loader-only class remains
in the whole mod**: Forge's `CombatEventHandler`.

### 3. Running the suite on Fabric

The 85-test suite looked Forge-locked. It has five Forge imports, all about how a *test delivers an
event*; the assertions are shared code and vanilla entities. `tools/port_gametests.py` rewrites the harness
plumbing and leaves the assertions alone, so **73 tests** run on both loaders from one source.

The 12 that stay on Forge assert that a damage amount was mutated. Fabric's pre-damage callback receives the
amount **by value**, so a ported copy could only assert on a local variable — a test that cannot fail.

### 4. What the ported tests caught in shared code

Worth recording, because none of it was Fabric-specific:

1. **An empty sell-value datapack wiped the price table.** The listener replaced the built-in values with an
   empty map, so *every* item became unsellable. "No datapack" has to mean "no overrides".
2. **The Fabric config had drifted badly**: `allowEnchantedItems` defaulted to `true` (Forge protects
   enchanted gear on purpose), the sell blacklist was missing nine vanilla entries, salvage was 25%/5 instead
   of 35%/25, four tuning values did not exist, and the TOML parser discarded `[section]` headers so every
   rune family's settings collapsed onto one another.
3. **The protocol version was written down twice**, once per loader transport. It now lives in
   `ProtocolVersion.CURRENT`.

`tools/check_api_parity.py` was extended to compare *default values*, not just member names, and to alias
Forge's unprefixed TOML keys to Fabric's prefixed ones. Re-introducing the 25/5 salvage defaults now fails
the build rather than shipping.

### 5. The one honest behavioural difference

Forge gives SKYLLA a damage event it can rewrite, so amplify/mitigate runes change the hit before it lands.
Fabric cannot do that. The port opens a per-hit frame, accumulates the delta, and applies the *positive*
difference as follow-up magic damage on the next tick — suppressed so it cannot re-trigger runes, unattributed
so it cannot earn kill credit, clamped so mitigation never becomes extra damage.

That is close, not equal: knockback and invulnerability frames differ from a single mutated hit. An exact
fix is a `LivingEntity` mixin, which this release does not add. `DamageContext.mutable()` exists so the
difference is visible in the code rather than implied.

### 6. A flake that was called a flake

The Compat job failed once on `discovery_per_rune_fallback_and_single_roll_per_kill` and passed on a rerun
of the **same commit**. Nothing in that change touched discovery, and the failing branch is a synthetic
`new Zombie(level)` entity that never ticked. It is logged here as an unexplained failure rather than
silently dismissed, because "it passed the second time" is not a diagnosis.

### Notes

- **Protocol stays `9`.** Forge and NeoForge 0.3.3 ↔ 0.3.4 interoperate; Forge client to Fabric server does not.
- **No data or config migration.**
- **Fabric gaps, stated:** damage mutation (above), `/skylla` commands, and four tuning values stored but
  not yet read. `docs/FABRIC_PORT.md` tracks them.

### 7. Shipping it: two failures the release job hid

The tag was created on the merged `main` commit and the release job built and tested all three jars before it
published. Staging then failed twice, and both times the only visible signal was `exit code 1`: a failing
step's stdout is not part of the published build report, and the job log archive was unreachable.

The first fix was diagnostic, not functional — `set -x` and then `::error::` lines carrying the tail of
stderr, because annotations *are* readable. With that in place the actual bug was one line away:

> `Missing jar entry: com/hardysaint/skylla/loot/SealedRuneLootModifier.class`

`SealedRuneLootModifier` implements Forge's `GlobalLootModifier`, and its JSON is a Forge data type. It cannot
exist in the Fabric jar, which rolls the same rules through the shared `RuneLootService`. The verifier
required it unconditionally, so two of three jars passed and the third failed on its own correctness check.

Recorded because the pattern will recur: a verifier written while there was one loader carries that loader's
shape. It is worth re-reading every "required" list against what each loader can physically contain.

### Result

`v0.3.4` is published with `skylla-0.3.4-{forge,neoforge,fabric}-1.20.1.jar` and the
three-loader poster. The tag points at the merged `main` commit; the staging fixes above are on top of it and
came after the release was published, which is exactly the ordering that should be avoided next time — they
should have been in the tag, and only the missing `::error::` reporting kept them from being.

## v0.3.5 — Fabric parity hotfix

### What 0.3.4 shipped without noticing

Both defects were silent by construction, which is why "all four jobs green" meant less than it looked.

**The Fabric jar had no commands.** The whole `/skylla` tree lived in `src/forge` and was registered from
Forge's `RegisterCommandsEvent`. Its only Forge-bound members were that event, `@SubscribeEvent` and the
class annotation — the tree is plain Brigadier over shared code. A command that is never registered throws
nothing; it just isn't there. The obvious lesson (a missing feature needs a test that asserts its presence,
not the absence of an error) is cheaper to state than to remember.

**Nothing under a TOML table was read.** Forge writes `[discovery.tomes]` + `worldLootEnabled`; the Fabric
accessors read `tomeWorldLootEnabled`. The reader kept the section header correctly and stored
`discovery.tomes.worldLootEnabled`, so the value parsed, was never read, and the server kept its default.
0.3.4's notes named four affected values. The real number was every sectioned key: `[economy.selling]`,
`[ascension]` and `[discovery]` too.

### The shape of the fix

One table, `KEY_PATHS`, maps Forge's qualified path to the accessor key in both directions. The reader
applies it on the way in and `writeDefaultFile` applies it on the way out, so the generated file has Forge's
sectioned shape and a config can move between loaders. Two defaults were also wrong underneath the mapping
problem — the discovery fallbacks were fractions (`0.02`/`0.02` → 2%/2%) where the spec holds percentages
(`0.5`/`4.0`), and duplicate salvage used `price * pct / 100`, which overflows `long` to 0 at extreme prices.

`tools/check_config_parity.py` compares the two files statically. This is the part worth keeping: the first
version of it read `case "x" -> "y"` aliases and reported a clean pass while reading a different switch
entirely, and its default-value parser silently dropped multi-line `DEFAULTS.put(...)` calls and then
reported the list-valued keys as missing. A checker that cannot fail is worse than none, so it now fails
loudly when it cannot find the table it is supposed to read.

### Both new tests failed on their first run — correctly

The tests were wrong about the tree, not about the code:

- `[families.<family>]`, not `[runes.families.<family>]`. The Forge spec pops `"runes"` before it pushes
  `"families"`. I had "fixed" the reader to alias a path the spec never writes, on the strength of a test
  asserting the same wrong thing. The build was green for a while with both halves agreeing on nonsense.
- `/skylla loadout`, `/skylla coins`, `/skylla chest`, `/skylla tome`, `/skylla sell`, `/skylla value` and
  `/skylla resonance` hang off the root; only `ascend`, `unlock`, `discover` and `revoke` sit under `rune`.
  The test asserted `rune loadout`, which has never existed on any loader.

This is the useful part of the story: on Fabric both tests failed on the first CI run, and the failure output
named the exact wrong assertion. Had they passed, they would have been testing my assumption instead of the
mod. A test that has never failed has not been read.

### Optimisation

Genuinely requested, so it was scoped to something measurable rather than cosmetic. `RuneRegistry` was
`synchronized` on the class for every lookup, and lookups run once per rune per combat hit, per kill, and per
passive tick — every player on the server serialised on one monitor to read a map that is written once at
bootstrap. It is now copy-on-write behind `volatile` snapshots, `byId()` returns the definition instead of an
`Optional`, and `all()` returns a list sorted once at registration rather than re-sorted and copied on every
call. `RuneCatalog.familyOf` and `RuneLoadout.mechanicOf` remove the `Optional` churn the phase partition was
doing three times per hit.

### Result

`v0.3.5` restores the Fabric jar to being the same mod: same commands, same config file, 75 GameTests on a
real Fabric server (73 generated + 2 that would have caught this). Forge and NeoForge are unchanged.

### Then the tag run failed twice, on release plumbing only

Both jars built, all four suites passed, and the run died at staging — twice, for reasons that had nothing
to do with the mod:

1. **`Expected 73 passing GameTests, log reported 75`.** The Fabric count is a literal in `build.yml` *and*
   in `release.yml`. I bumped one. `tools/gametest_counts.py` now counts `@GameTest` in the three suite
   files and `check_static.py` fails if either workflow disagrees, naming both numbers.
2. **`Missing jar entry: SealedRuneLootModifier.class`** in the Fabric jar — the exact 0.3.4 bug, back. The
   0.3.4 fix had been made on a scratch branch (`relcheck`), the tag was published from it, and the branch
   was deleted. `main` and the session branch never contained the fix, so the next release reproduced the
   original failure faithfully. The lesson from 0.3.4 ("re-read every required list per loader") was written
   into this very file and was still not enough; what would have been enough is a check that fails when the
   fix is absent. It now asserts *presence* for Forge and *absence* for Fabric, and I verified both
   directions on synthetic jars before pushing.
3. **A missing poster.** `render_release_trees.py --out releases/v0.3.5` writes
   `skylla-v0.3.5-constellation.png`; staging copies `releases/v0.3.5/constellation.png`. Two plausible
   spellings of the same file, one of which the release job cannot find. `check_static.py` now rejects the
   stray name in any release directory.

The common shape: each was a fact known in two places with nothing asserting they agreed. That is now three
small checks rather than three paragraphs of lesson.

## Releases ship jars, not checksums

`v0.0.1` through `v0.3.5` each published a `.sha256` beside every jar — 24 files across 17 releases. Removed
on request, from the release pages and from the pipeline:

- **Deleted** all 24 assets from the published releases. Each release now has its jars and its poster.
- `release.yml` no longer runs `sha256sum`; the staging step copies jars and the poster and nothing else.
- `tools/sync_release_platforms.py` no longer writes the "verify with `sha256sum -c …`" line into the
  CurseForge/Modrinth changelogs, the `links.md` shortcut table or the upload sheets.
- The release-note templates, `docs/CURSEFORGE.md`, `docs/RELEASING.md`, the README and every shipped
  release-note file were cleaned to match — 10 of the 17 had a step whose only purpose was pointing at a
  checksum.
- `check_static.py` fails if `release.yml` grows a `sha256sum` back, or if any shipped notes or store copy
  mentions one.

The reasoning, for the next time someone proposes it: a checksum is only useful to a reader who is going to
verify a download by hand, and it must then be fetched from the *same* origin that served the jar, which
proves nothing an attacker who could serve a bad jar could not also forge. GitHub, CurseForge and Modrinth
all serve from HTTPS origins. The cost is real: it sits next to the jar in the download list and reads as a
required second file. If integrity verification is ever wanted for real, it needs a detached signature with
a published key, not a hash next to the thing it hashes.

## Milestone 15 — Mandatory Changelog Standard

**Goal:** release notes are read by players deciding whether to download, so they state what changed and
what stops going wrong — not how it was built.

### 1. House format (all 17 releases rewritten)

Every `releases/<tag>/release-notes.md` now follows one shape:

- `## [X.Y.Z] - YYYY-MM-DD` heading, poster directly below it.
- One-sentence summary.
- Fixed category ladder — `### Added`, `### Changed`, `### Fixed`, `### Removed`, `### Optimized` — with
  verb-led bullets, grouped by area, only the categories a release actually uses.
- `### ⚠ Breaking changes` when protocol, schema, config or API compatibility breaks.
- `### Downloads` near the end, one bullet per jar.
- Closing status line: `Production release.` or `Pre-release.`

Removed from every note: implementation narratives, debugging stories, architecture explanations, CI job and
GameTest tables, giant intros, emojis beyond `⚠`, and per-code-change bullets. Kept: Minecraft version,
loader ranges, rune names and numbers, commands and permissions, config keys and defaults, protocol and
schema bumps, migrations, and known limitations (Fabric damage handling, the 12 Forge-only tests).

### 2. `CHANGELOG.md`

New consolidated index, newest first: one entry per release with 3–5 condensed bullets and a link to
`releases/<tag>/release-notes.md`. It is generated by hand alongside a release, and validated by
`tools/check_static.py` against the release directories.

### 3. Tooling

- `tools/sync_release_platforms.py`: `TITLE_RE` now parses `## [x.y.z] - date`, with `LEGACY_TITLE_RE`
  retained for the old `## [x.y.z · Codename](compare) (date)` form; `Downloads` is re-issued next to the
  links block, the `Production release.` status line is stripped from store copy, and the store header names
  only the loaders each version actually shipped (`LOADERS_FORGE_OLD` → `LOADERS_ALL`).
- `tools/sync_release_art.py`: poster alt text is `SKYLLA vX.Y.Z`, since the heading no longer carries a
  codename.
- `tools/check_static.py`: new gates on changelog shape (heading, at least one `###` section, bullets, status
  line) and on `CHANGELOG.md` (every release listed once, newest first, each linking to its note).
- Templates (`store/templates/release-notes.md`, `curseforge-changelog.md`, `upload-checklist.md`),
  `docs/RELEASING.md` §1b, `store/README.md` and `README.md` describe and enforce the same standard.

### 4. Live GitHub releases

Every published release body was replaced with its rewritten note, so the repo, the store copies and the
release pages carry identical text.

## Milestone 16 — Posters Out of the Release Pages

**Goal:** a release page should be exactly what you download, and images should have one home in the repo.

- **Moved** every `releases/v*/constellation.png` to `docs/art/posters/<tag>.png` (17 files, 20 MB) with
  `docs/art/posters/README.md` explaining what the folder is.
- **Removed from GitHub:** the `skylla-v*-constellation.png` asset was deleted from all 17 releases and the
  embedded image line was removed from all 17 release bodies. Release assets are now jars only.
- **Removed from every release note:** no `![...]` line in `releases/v*/release-notes.md`, so a published
  body is text from the heading down.
- **Tooling:** `tools/sync_release_art.py` is now a poster keeper, not an uploader — `--render-missing`,
  `--verify`, `--strip-from-releases` (the one-shot used above). `tools/render_release_trees.py --upload`
  copies renders into `docs/art/posters/` and verifies them. The Release workflow stages jars only, and the
  `Release Constellation Art` workflow re-renders posters and uploads them as a build artifact instead of
  touching releases.
- **Gate:** `tools/check_static.py` fails if a `releases/v*` directory holds a PNG, if a release note embeds
  an image, if a released tag has no `docs/art/posters/<tag>.png`, or if a poster has no matching release.
- **Docs:** `README.md` now shows `docs/art/posters/v0.3.5.png` (and its jar table was still on 0.3.4),
  `docs/CURSEFORGE.md` points at the raw GitHub URL for the same poster, and the store templates, upload
  sheets and `docs/RELEASING.md` all state that release bodies carry no images.

## Milestone 17 — v0.3.6 Loader Lines

**Goal:** every jar should name the loader *line* it runs on, never the single build CI happened to use.

- **NeoForge range opened** from `[47.1,47.2)` to **`[47.1.60,)`**, moved out of `build.gradle` into
  `neoforge_version_range`. 47.1.106 stays the build; the `[47.1,47.2)` cap only rejected working builds.
- **The floor is 47.1.60, and CI found it.** Three guesses failed in a row and each failure was informative:
  - `47.1.0` — the artifact does not exist. `maven-metadata.xml` starts at 47.1.5; 47.1.0–47.1.4 were never
    published.
  - `47.1.5` in ForgeGradle — `Could not find forge-1.20.1-47.1.37 in classpath`: its userdev config names an
    FML build that was never published. 47.1.54 boots the full 85-test suite in userdev, so this is tooling.
  - `47.1.5` as a **real installed server** — still dies, on `Duplicate key … loader-47.1.37.jar`. Installed
    again with **no mods at all**, and it dies identically, which settles it: NeoForged's launcher, not us.
  - Probing 47.1.56–47.1.59 all fail the same way (FML 47.1.41); **47.1.60** is the first build that boots.
    So the honest floor is 47.1.60 — declaring 47.1 would have promised ~59 builds that cannot start a server.
- **Fabric loader floor lowered** from the pinned 0.16.14 to `fabric_loader_min_version=0.15.6`. The first
  attempt used 0.15.0 and the new compat job booted it: Fabric API 0.92.3 refuses with
  `requires 0.15.6 or later`, so 0.15.6 is the real boundary. `fabric_loader_version` (0.16.14) remains the
  CI toolchain. Fabric API stays `*`.
- **Guards:** `verify_release_jar.py` fails a Fabric jar that pins an exact loader build and checks
  `[47.1.60,)`; `check_static.py` pins both declared ranges, the `build.gradle` interpolation and the
  `fabric.mod.json` floor key.
- **Two boundary jobs** in `build.yml`, both publishing their log tail into the check-run (the log archive CDN
  is unreachable from the API, so annotations are the only readable channel):
  - `Compat · oldest Fabric loader (0.15.6)` — builds and boots on the loader floor. Green.
  - `Compat · oldest NeoForge 1.20.1 (47.1.60, real server)` — builds on 47.1.106, installs a genuine
    47.1.60 server with the published installer, drops the release jar in `mods/`, and requires `Done (…)`
    plus the mod in the log via `.github/scripts/boot_neoforge_server.py` (fails on load crashes).
- Release: `releases/v0.3.6/`, `CHANGELOG.md` entry, poster `docs/art/posters/v0.3.6.png` (1379 KiB,
  360 runes / 12 categories / 373 nodes).

## Milestone 18 — v0.3.7 Fabric Client Entrypoints

**Reported:** "fabric mod not working" — 0.3.6 crashed every player at `Initializing game`.

The crash report said it exactly:

    DefaultLanguageAdapter cannot access a member of class
    com.hardysaint.skylla.client.SkyllaFabricClient with modifiers "private"

- **Cause.** `SkyllaFabricClient` and `SkyllaFabric` both declared private constructors. Fabric creates
  entrypoints reflectively with `Constructor.newInstance`, which cannot call a private constructor, so the
  client entrypoint blew up before the title screen. Both constructors are public now.
- **Why CI was green.** Every Fabric job ran a dedicated *server*; the server never invokes the `client`
  entrypoint, so the failing code path was never executed. The jar also shipped a `fabric.mod.json` that
  declared `client`, which the jar assertion only checked for presence, not instantiation.
- **Fix the gap, not just the bug.**
  - `tools/check_static.py` reads every entrypoint's source and requires a public no-argument constructor,
    and fails if the new client-entrypoint job or its Gradle task disappears. Negative-tested by reverting
    each constructor to `private`.
  - `./gradlew checkClientEntrypoints` (job **Fabric client entrypoints**) runs
    `com.hardysaint.skylla.dev.EntrypointProbe` inside Loom's *client* runtime and constructs each declared
    entrypoint with the loader's rule — the exact call that failed in production.
  - `SkyllaFabricClientSmokeTests` adds two server-runnable regression tests: loader-shaped construction of
    both entrypoints, and client classes (keybinds, HUD overlay, `UiClock`) loading without a GL context.
    Fabric's suite: 73 shared + 5 Fabric-only = **78**. The first attempt asserted construction of the
    client entrypoint inside the server test run and failed with `Cannot load class
    net.minecraft.client.gui.screens.Screen in environment type SERVER` — the server cannot even load the
    client class, which is the same structural gap in another form. The in-game tests now assert the
    constructor *shape* (via `Class.forName(..., false, ...)`, which does not initialise) and the metadata;
    real construction stays in the client-runtime job.
- **Release:** `releases/v0.3.7/`, `CHANGELOG.md`, store copy regenerated, poster
  `docs/art/posters/v0.3.7.png`. Only the Fabric jar changes behaviour.

