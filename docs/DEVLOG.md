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
     networking, commands, or UI. Only implemented categories (`vitality`, `soul`) are registered.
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
    verifies `skylla-<version>-forge-<mc>.jar` exists, generates `.sha256`, and publishes via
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

### Known Limitations / Not Yet Implemented
- **Manual client GUI / multiplayer playtest:** headless CI cannot open an OpenGL window or drive mouse
  input; `RuneMenuScreen` is compiled and its underlying snapshot/packet/config semantics are tested on
  the dedicated server, but visual/interactive client QA remains for Milestone 6.
- **Milestone 4 (Economy):** Runic Coin balances, starting grant, coin commands, stats, and pricing
  resolution are implemented and tested; the item-selling UI/server validation and Rune Store purchase
  flow are intentionally omitted from v0.0.1 (no fake buttons).
- **Milestone 5 (Chests):** five-tier Rune Chests, cashback tables, and opening UI are not built yet.

### Recommended Next Milestone
**Milestone 4 — Economy (Rune Store + server-validated item selling UI)**, followed by
**Milestone 5 — Rune Chests** and **Milestone 6 — In-client & multiplayer manual QA**.
