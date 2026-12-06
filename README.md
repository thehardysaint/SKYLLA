# SKYLLA

**Discover. Collect. Empower. Transcend.**

SKYLLA is a vanilla+ Minecraft rune collection, ability, discovery, and runic economy mod built for
**Minecraft 1.20.1 · Minecraft Forge 47.4.27 · Java 17**.

Ancient inscriptions hold collectible runes that grant passive and active powers. Discover them through
combat, advancements, exploration, and quests — or earn **Runic Coins** to spend in the Rune Store and
Rune Chests. All progression is per-player, persistent, and server-authoritative for multiplayer and
dedicated servers.

## Current Release Scope

The initial release focuses on quality over quantity: **two fully implemented runes** on an architecture
designed to scale to 10 categories and 100+ runes.

| Rune | Category | Rarity | Effect (defaults) | Store Price |
|------|----------|--------|-------------------|-------------|
| **Lifesteal** | Vitality | Uncommon | Restores **0.5 HP** (¼ heart) per successful hit on another living entity | 500 Runic Coins |
| **Shura** | Soul | Rare | **2%** chance on a valid player kill to instantly restore health to full | 1,500 Runic Coins |

### How to obtain & use runes (Milestones 1–2)
- **Combat discovery:** killing undead monsters tracks progress and can drop Lifesteal (0.5%); killing
  bosses (Ender Dragon, Wither, Warden, Elder Guardian) can drop Shura (2%).
- **Advancements:** *Monsters Hunted* (`adventure/kill_all_mobs`) unlocks Lifesteal; *Free the End*
  (`end/kill_dragon`) unlocks Shura.
- **Testing / admin:** `/skylla rune unlock skylla:lifesteal [player]` (permission level 2).
- **Activation:** ownership and activation are separate by default:
  - `/skylla rune list` — view your collection
  - `/skylla rune info skylla:lifesteal` — view stats, rarity, category, and status
  - `/skylla rune activate skylla:lifesteal` / `deactivate` / `toggle`
  - `/skylla` — view Runic Coin balance and collection summary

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

## Building & Testing

Requires JDK 17 and internet access to Gradle, Forge Maven, and Mojang servers:

```bash
./gradlew build               # compiles & reobfuscates build/libs/skylla-<version>.jar
./gradlew runGameTestServer   # boots a headless Forge dedicated server and runs SkyllaGameTests
./gradlew runClient           # launches a dev client
./gradlew runServer           # launches a dev dedicated server (accept EULA in run/server)
```

CI (`.github/workflows/build.yml`) runs both `build` and `runGameTestServer` on every push.

See [`docs/DEVLOG.md`](docs/DEVLOG.md) for the development log and architectural decisions.

## License

Apache License 2.0 — see [`LICENSE`](LICENSE).
