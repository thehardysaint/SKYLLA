# Fabric port — state, plan, and what is actually proven

This document exists so the Fabric work is not vague. It records where the code lives, what the Fabric
target actually needs, and how the work is verified. Every claim here is checkable against the repo or CI.

## Where the code lives

| Path | Contents | Compiled by |
| :--- | :--- | :--- |
| `src/main/java` | shared vanilla core, **loader-free** (enforced) | all loaders |
| `src/main/resources` | shared assets + datapack data | all loaders |
| `src/forge/java` | Forge/NeoForge adapters: events, registries, config spec, entrypoint | Forge + NeoForge |
| `src/neoforge/java` | NeoForge-only deltas — empty: NeoForge 1.20.1 **is** Forge 47.1 forked | NeoForge |
| `src/fabric/java` | Fabric adapters: entrypoints, network transport, config | Fabric |
| `src/test/java` | 85 GameTests (Forge/NeoForge harness) | Forge + NeoForge |

The split is enforced, not documented: `tools/check_static.py` fails if any file under `src/main/java`
imports `net.minecraftforge.*`, `net.neoforged.*` or `net.fabricmc.*`, and it rejects a class that appears in
both a shared and a loader root (or in both `src/forge` and the `src/neoforge` delta).

## What the Fabric target needs

**Answer: almost nothing, because the seam now sits in shared code.** The original plan was to write 17
loader classes with matching static APIs. That would have duplicated roughly 5,000 lines three ways and
guaranteed drift. Instead, each of those 17 turned out to depend on Forge for exactly one narrow thing, and
that thing is now behind a shared interface:

| Was loader-only | Why it looked loader-locked | Resolution |
| :--- | :--- | :--- |
| 11 network packets (~1,084 lines) | `handle(Supplier<NetworkEvent.Context>)` | `PacketContext.dispatch` + `ServerBound`/`ClientBound`; packets are shared records over `FriendlyByteBuf` |
| `RuneProcService`, `RuneStatusService` | one `PacketDistributor` call each | `PacketSender.toPlayer` / `toAll` |
| `Chest`, `Economy`, `Profile` services (~1,690 lines) | one `PacketDistributor` call each | same |
| `ItemValueService`, `ClientEconomySnapshot` | `ForgeRegistries.ITEMS.getKey` | `RegistryIds.of` over vanilla `BuiltInRegistries` |
| `RuneAbility`, `LeveledRuneAbility` (~693 lines) | `LivingDamageEvent` in 3 signatures | `DamageContext` (amount accessor + source + victim); kills take the victim |
| `RuneCombatContext` | same event type | shared, takes `DamageContext` |
| `SkyllaHudOverlay` (1,003 lines) | `RenderGuiOverlayEvent` for `GuiGraphics` + window | shared renderer; loader supplies the hook |
| `SkyllaKeyBindings` | `KeyConflictContext` | vanilla `KeyMapping` ctor |
| `SkyllaItems` | `DeferredRegister` | shared construction, loader registers |
| `DiscoveryRule`, `DiscoveryService` | `ForgeRegistries.ENTITY_TYPES` | `RegistryIds.of` |
| `RunePassiveTicker` | `TickEvent` + `FakePlayer` | shared cadence; loader ticks and filters |
| `CombatEventHandler` | event types + `FakePlayer` | `CombatRules` holds the logic |
| `PlayerProfileCapability` | Forge capabilities | `ProfileAttachment` seam |
| `Skylla` | `@Mod` + `LogUtils` | `Skylla` (identity) shared; `ForgeEntrypoint` per loader |
| `SkyllaConfig`, `SkyllaClientConfig` | `ForgeConfigSpec` | plain TOML on Fabric; **API parity enforced by tool** |

The result: `src/forge/java` is now a set of small adapters — event handlers, registries, the config spec —
and every line of gameplay, economy and rendering logic is compiled for all three loaders from one copy.

### The two remaining loader-only surfaces

1. **Config** (`SkyllaConfig`, `SkyllaClientConfig`) — genuinely per-loader because Forge/NeoForge read TOML
   through `ForgeConfigSpec` and Fabric reads it directly. `tools/check_api_parity.py` compares the public
   static surface of both implementations and fails if either is missing a member the other declares, so the
   shared core cannot compile against one and not the other.
2. **Fabric profile storage** — Minecraft 1.20.1 has no attachment API (that arrived in 1.20.5), and Fabric
   ships no equivalent. `ProfileAttachment` is the seam; the Fabric implementation is tracked below.

## Verifying without a JVM

The sandbox has no JDK, so compile errors would otherwise cost a 10-minute CI round trip each. Three checks
run locally in about a second:

```
python3 tools/check_static.py        # layout, loader-import ban, parity of entry points, duplicate classes
python3 tools/parse_check.py         # tree-sitter Java 17 parse of every file + unresolved project imports
python3 tools/check_api_parity.py    # SkyllaConfig / SkyllaClientConfig member-by-member comparison
python3 tools/gen_fabric_client_config.py   # regenerates the Fabric client config from the Forge one
```

`tools/parse_check.py` earns its keep: it found real missing imports that CI had not reached, and it caught
the case where a loader root duplicated a shared class. Install with
`pip install -r tools/requirements-dev.txt`.

## Remaining Fabric work

| Item | State |
| :--- | :--- |
| Shared core refactor | **done** — no `net.minecraftforge.*` under `src/main/java` |
| `SkyllaConfig` (Fabric) | **done** — 43/43 members, plain TOML, catalog defaults pre-load |
| `SkyllaClientConfig` (Fabric) | **done** — 70/70 members, generated from the Forge source |
| Network transport (Fabric) | **done** — one channel per packet, shared codecs |
| Profile storage (Fabric) | **done** — `FabricProfileStore`, per-UUID NBT under `<world>/skylla/`; no mixin, no third-party dependency |
| Item registration (Fabric) | **done** — `BuiltInRegistries.ITEM` |
| Commands (Fabric) | **open** — `/skylla` is not registered |
| Datapack listeners (Fabric) | **done** — all five, on `ResourceManagerHelper` |
| Combat / lifecycle / tick (Fabric) | **done** — pre-damage, after-death, join/leave/respawn, per-tick |
| Client (Fabric) | **done** — HUD overlay, menu keybind, frame clock, logout reset |
| Damage *mutation* (Fabric) | **open** — see below |
| Fabric GameTest harness | **done, 73/85** — `fabric-gametest` runs the shared suite |

### What CI proves today

The Fabric job builds the jar, asserts the jar is genuinely a Fabric mod (metadata, access widener and
entrypoint present), boots a dedicated server on it, and runs the suite. Run `48513245154`-era:
`Loading 46 mods` including `skylla`, then `All 3 required tests passed`.

Two bugs that gate uncovered, both of which had shipped silently:

- `src/fabric/resources` was never a resource directory, so **no Fabric jar contained `fabric.mod.json`**.
  Fabric ignored it entirely; the loader log listed Fabric API and nothing of ours.
- `remapJar` emitted a bare `skylla-<version>.jar` while Forge and NeoForge emitted loader-qualified names,
  so the three release jars were not distinguishable and `release.yml` could not find the Fabric one.

At the time of the run above the Fabric job reports `All 73 required tests passed`.

### The 12 tests that deliberately do not run on Fabric

73 of the 85 tests are generated into the Fabric suite by `tools/port_gametests.py`. The other 12 post a
Forge event object and assert that the damage amount was changed. Fabric's pre-damage callback
(`ServerLivingEntityEvents.ALLOW_DAMAGE`) receives the amount **by value** and its callback cannot return a
replacement, so a ported version could not observe a mutation. Asserting on a local copy would be a test
that cannot fail, which is worse than one that does not exist yet.

This is a behavioural difference, not only a test difference: a rune that amplifies or mitigates damage has
nowhere to write the result on Fabric. `DamageContext.mutable()` reports it, and the shared rules read the
flag. Closing it needs one of:

- `LivingEntityMixin` rewriting `hurt()`'s `amount` argument (Mixin, ~40 lines), or
- re-applying the delta as a second damage application, which double-counts knockback and invulnerability
  frames unless carefully suppressed.

Both are real work and neither is done. **The Fabric jar currently applies rune effects that do not change
the damage number**; everything else in the suite passes.

### Not yet closed

| Gap | Consequence |
| :--- | :--- |
| Damage mutation (above) | Amplify/mitigate runes do not change the hit on Fabric |
| `/skylla` commands | No command surface on Fabric |
| 4 tuning values | `lifestealKillChancePercent`, `shuraKillChancePercent`, `worldLootEnabled`, `globalChanceMultiplier` are stored and defaulted correctly but their call sites are still in Forge's discovery/loot adapters |

