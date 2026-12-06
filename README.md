# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold collectible runes that grant passive and active powers. Discover them through
combat, advancements, exploration, and quests — or earn **Runic Coins** to spend in the Rune Store and
Rune Chests. All progression is per-player, persistent, and server-authoritative for multiplayer and
dedicated servers.

## Current Release — v0.0.1

Artifact: **`skylla-0.0.1-forge-1.20.1.jar`** (install on both client and server for multiplayer).

The first release focuses on quality over quantity: **two Mythical runes**, the **`L` Rune Menu**, and an
architecture designed to scale to 10 categories and 100+ runes.

| Rune | Category | Rarity | Effect (defaults) | Store Price *(M4)* |
|------|----------|--------|-------------------|--------------------|
| **Lifesteal** | Vitality | **Mythical** | Restores **0.5 HP** (¼ heart) per successful hit on another living entity | 500 Runic Coins |
| **Shura** | Soul | **Mythical** | **2%** chance on a valid player kill to instantly restore health to full | 1,500 Runic Coins |

### How to obtain & use runes (v0.0.1 — Milestones 1–3)
- **Rune Menu (`L`):** press **L** in-game (rebindable under *Options → Controls → Key Binds → SKYLLA*) to
  open the Rune Menu:
  - View Runic Coin balance, collection progress, and active rune count.
  - Filter by implemented categories (**Vitality**, **Soul**), scroll/arrow-key through runes, and hover
    for rarity, lore, and status tooltips.
  - Undiscovered runes appear as `???` silhouettes with discovery hints until deciphered.
  - **Activate Rune / Deactivate Rune** sends an intent packet to the server, which re-validates
    ownership, enabled state, `requireActivation`, and `maxActiveRunes`.
- **Combat discovery:** killing undead monsters tracks progress and can drop Lifesteal (0.5%); killing
  bosses (Ender Dragon, Wither, Warden, Elder Guardian) can drop Shura (2%).
- **Advancements:** *Monsters Hunted* (`adventure/kill_all_mobs`) unlocks Lifesteal; *Free the End*
  (`end/kill_dragon`) unlocks Shura.
- **Testing / admin:** `/skylla rune unlock skylla:lifesteal [player]` (permission level 2).
- **Commands (optional alongside the menu):**
  - `/skylla profile` — view Runic Coin balance and collection summary
  - `/skylla rune list` / `/skylla rune info skylla:lifesteal`
  - `/skylla rune activate skylla:lifesteal` / `deactivate` / `toggle`

## Configuration

Gameplay values live in `skylla-server.toml` (under `config/` for defaults and
`world/serverconfig/skylla-server.toml` per world). As a Forge `SERVER` config, values are owned by the
server and synced to clients automatically.

- `runes`: `requireActivation`, `autoActivateOnUnlock`, `maxActiveRunes` (`-1` = unlimited),
  `showAbilityEffects`, `announceUnlocks`
- `runes.lifesteal`: `enabled`, `healingPerHit` (`0.5`), `allowProjectiles`
- `runes.shura`: `enabled`, `activationChancePercent` (`2.0`), `healMode`
  (`FULL` | `PERCENT_OF_MAX` | `FLAT`), `healPercentOfMax`, `flatHealAmount`, `allowProjectiles`
- `economy`: `startingRunicCoins` (`100`), `lifestealStorePrice` (`500`), `shuraStorePrice` (`1500`)
- `discovery`: `entityKillDiscoveryEnabled`, fallback drop chances

All numeric values are range-validated by Forge and defensively clamped at read time (including NaN
protection) so invalid edits cannot corrupt balances or crash gameplay.

## Datapack Extensibility

### Rune metadata overrides — `data/<namespace>/skylla/runes/<rune>.json`
```json
{
  "enabled": true,
  "store_purchasable": true,
  "store_price": 750,
  "discovery_hint": "rune.skylla.lifesteal.hint"
}
```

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

## Building, Testing & Releasing

Requires JDK 17 and internet access to Gradle, Forge Maven, and Mojang servers:

```bash
python3 tools/check_static.py  # JSON syntax, package/import integrity, client-class leaks, lang keys
./gradlew build                # compiles & reobfuscates build/libs/skylla-0.0.1-forge-1.20.1.jar
./gradlew runGameTestServer    # boots a headless Forge dedicated server and runs 12 SkyllaGameTests
./gradlew runClient            # launches a dev client
./gradlew runServer            # launches a dev dedicated server (accept EULA in run/server)
```

- **CI** (`.github/workflows/build.yml`) runs static checks, `build`, and `runGameTestServer` on every push
  and pull request, uploading the built jar as an artifact.
- **Releases** (`.github/workflows/release.yml`) trigger on `v*` tags (or manual dispatch), re-run static
  checks + build + GameTests, verify `mod_version` matches the tag and `releases/v<version>/release-notes.md`
  exists, and attach `skylla-<version>-forge-1.20.1.jar` plus its SHA-256 checksum to the GitHub Release.

See [`docs/DEVLOG.md`](docs/DEVLOG.md) for the development log and architectural decisions.

## License

Apache License 2.0 — see [`LICENSE`](LICENSE).
