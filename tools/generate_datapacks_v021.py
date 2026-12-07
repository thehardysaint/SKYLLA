"""Generates SKYLLA v0.2.1 built-in datapack JSONs for the 120-rune (24 x I-V) progression:

- 5 Rune Chest tiers (worn/runic/arcane/exalted/mythical) spanning levels I..V at unchanged v0.2.0 prices.
- 5 world-loot Sealed Rune tables spanning levels I..V, themed by structure & dimension.
- Discovery rules: one kill rule + one advancement rule for every family's level I, plus Mythical V
  keystone boss drops so every category has endgame world-discovery goals.

Run:
    python tools/generate_datapacks_v021.py
"""
from __future__ import annotations

import json
import pathlib

DATA_ROOT = pathlib.Path("src/main/resources/data/skylla/skylla")

FAMILIES = [
    ("lifesteal", "vitality"), ("renewal", "vitality"), ("reaper", "vitality"),
    ("shura", "soul"), ("soulbolt", "soul"), ("undying", "soul"),
    ("execution", "fury"), ("bloodrush", "fury"), ("berserker", "fury"),
    ("stoneguard", "bulwark"), ("aegis", "bulwark"), ("thorns", "bulwark"),
    ("tempest", "storm"), ("frostbite", "storm"), ("sunder", "storm"),
    ("venom", "venom"), ("wither", "venom"), ("blight", "venom"),
    ("deadeye", "gale"), ("frenzy", "gale"), ("tailwind", "gale"),
    ("opener", "astral"), ("spellblade", "astral"), ("colossus", "astral"),
]


def rid(path: str, level: int) -> str:
    return f"skylla:{path}" if level == 1 else f"skylla:{path}_{level}"


def write_json(path: pathlib.Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def pool(weights_by_level: dict[int, int], boost_legacy: dict[str, int] | None = None) -> dict[str, int]:
    out: dict[str, int] = {}
    for path, _cat in FAMILIES:
        for lvl, w in weights_by_level.items():
            if w > 0:
                out[rid(path, lvl)] = w
    for legacy_id, w in (boost_legacy or {}).items():
        out[legacy_id] = out.get(legacy_id, 0) + w
    return out


def generate_chests() -> None:
    # Prices & cashback weights stay identical to v0.2.0; rune pools now span all 24 families & tiers.
    legacy6 = {
        "skylla:stoneguard": 2, "skylla:execution": 2, "skylla:lifesteal": 2,
        "skylla:bloodrush": 2, "skylla:shura": 1, "skylla:aegis": 1,
    }
    tiers = {
        "worn": dict(
            enabled=True, price=100, color="#9AA3B2",
            runes=pool({1: 3}, legacy6),
            cashback_weights={"0": 40, "20": 20, "50": 12}, duplicate_cashback_percent=50,
        ),
        "runic": dict(
            enabled=True, price=250, color="#58C9B9",
            runes=pool({1: 1, 2: 3}, {"skylla:stoneguard_2": 2, "skylla:execution_2": 2, "skylla:bloodrush_2": 2}),
            cashback_weights={"0": 25, "20": 18, "50": 12}, duplicate_cashback_percent=50,
        ),
        "arcane": dict(
            enabled=True, price=550, color="#A97BFF",
            runes=pool({2: 1, 3: 3}, {"skylla:bloodrush_3": 2, "skylla:aegis_3": 2, "skylla:shura_3": 1}),
            cashback_weights={"0": 12, "20": 16, "50": 12}, duplicate_cashback_percent=50,
        ),
        "exalted": dict(
            enabled=True, price=1000, color="#F0B35A",
            runes=pool({3: 4, 4: 6, 5: 1}),
            cashback_weights={"0": 4, "20": 6, "50": 10}, duplicate_cashback_percent=50,
        ),
        "mythical": dict(
            enabled=True, price=1800, color="#F45B9A",
            runes=pool({4: 2, 5: 1}, {"skylla:shura_5": 2, "skylla:aegis_5": 2, "skylla:undying_5": 2, "skylla:colossus_5": 2}),
            cashback_weights={"0": 0, "20": 0, "50": 0}, duplicate_cashback_percent=50,
        ),
    }
    for name, data in tiers.items():
        write_json(DATA_ROOT / "chests" / f"{name}.json", data)


def generate_loot() -> None:
    # Category-themed bonus weights per structure group, preserving original v0.2.0 anchor weights.
    loot = {
        "overworld_dungeons": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/simple_dungeon", "minecraft:chests/desert_pyramid",
                "minecraft:chests/jungle_temple", "minecraft:chests/abandoned_mineshaft",
                "minecraft:chests/shipwreck_treasure",
            ],
            chance_percent=8.0, count=1,
            runes=pool({1: 10, 2: 2}, {
                "skylla:stoneguard": 30, "skylla:execution": 25, "skylla:lifesteal": 15,
                "skylla:venom": 10, "skylla:thorns": 10, "skylla:blight": 10,
            }),
        ),
        "overworld_treasure": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/buried_treasure", "minecraft:chests/woodland_mansion",
                "minecraft:chests/pillager_outpost",
            ],
            chance_percent=12.0, count=1,
            runes=pool({1: 6, 2: 6, 3: 2}, {
                "skylla:execution": 34, "skylla:stoneguard": 24, "skylla:lifesteal": 24,
                "skylla:deadeye": 12, "skylla:opener": 10, "skylla:sunder": 10,
            }),
        ),
        "strongholds": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/stronghold_library", "minecraft:chests/stronghold_crossing",
                "minecraft:chests/stronghold_corridor",
            ],
            chance_percent=10.0, count=1,
            runes=pool({1: 4, 2: 8, 3: 3}, {
                "skylla:lifesteal": 31, "skylla:bloodrush": 31, "skylla:aegis": 26,
                "skylla:spellblade": 12, "skylla:soulbolt": 12, "skylla:reaper": 10,
            }),
        ),
        "nether_fortresses": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/nether_bridge", "minecraft:chests/bastion_treasure",
                "minecraft:chests/bastion_bridge", "minecraft:chests/bastion_hoglin_stable",
                "minecraft:chests/bastion_other", "minecraft:chests/ruined_portal",
            ],
            chance_percent=10.0, count=1,
            runes=pool({2: 6, 3: 6, 4: 1}, {
                "skylla:bloodrush": 39, "skylla:execution": 24, "skylla:shura": 19,
                "skylla:berserker": 12, "skylla:wither": 10, "skylla:frenzy": 10,
            }),
        ),
        "end_and_ancient": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/end_city_treasure", "minecraft:chests/ancient_city",
                "minecraft:chests/ancient_city_ice_box",
            ],
            chance_percent=14.0, count=1,
            runes=pool({3: 6, 4: 6, 5: 1}, {
                "skylla:aegis": 34, "skylla:shura": 29, "skylla:lifesteal": 19,
                "skylla:undying": 10, "skylla:colossus": 10, "skylla:tailwind": 10, "skylla:frostbite": 10,
            }),
        ),
    }
    for name, data in loot.items():
        write_json(DATA_ROOT / "loot" / f"{name}.json", data)


def generate_discovery() -> None:
    disc_dir = DATA_ROOT / "discovery"
    # Replace generated directory contents deterministically.
    for old in disc_dir.glob("*.json"):
        old.unlink()

    kill_rules: dict[str, tuple[list[str] | None, str | None, float]] = {
        "lifesteal": (None, None, 0.0),  # Handled by the undead fallback pool; keep LIFESTEAL free.
        "shura": (None, None, 0.0),      # Handled by the boss fallback pool.
        "execution": (None, "minecraft:raiders", 1.5),
        "bloodrush": (["minecraft:blaze"], None, 2.5),
        "stoneguard": (["minecraft:iron_golem"], None, 5.0),
        "aegis": (["minecraft:elder_guardian"], None, 12.0),
        "renewal": (["minecraft:witch"], None, 3.0),
        "reaper": (["minecraft:wither_skeleton"], None, 3.0),
        "soulbolt": (["minecraft:vex"], None, 8.0),
        "undying": (["minecraft:warden"], None, 25.0),
        "berserker": (["minecraft:piglin_brute"], None, 4.0),
        "thorns": (["minecraft:guardian"], None, 2.5),
        "tempest": (["minecraft:drowned"], None, 1.5),
        "frostbite": (["minecraft:stray"], None, 3.0),
        "sunder": (["minecraft:ravager"], None, 12.0),
        "venom": (["minecraft:spider", "minecraft:cave_spider"], None, 1.5),
        "wither": (["minecraft:wither"], None, 35.0),
        "blight": (["minecraft:zoglin"], None, 6.0),
        "deadeye": (["minecraft:skeleton"], None, 1.0),
        "frenzy": (["minecraft:magma_cube"], None, 2.5),
        "tailwind": (["minecraft:phantom"], None, 2.5),
        "opener": (["minecraft:enderman"], None, 2.0),
        "spellblade": (["minecraft:evoker"], None, 12.0),
        "colossus": (["minecraft:warden"], None, 20.0),
    }
    advancements: dict[str, str] = {
        "lifesteal": "minecraft:adventure/kill_all_mobs",
        "shura": "minecraft:end/kill_dragon",
        "execution": "minecraft:adventure/hero_of_the_village",
        "bloodrush": "minecraft:nether/all_effects",
        "stoneguard": "minecraft:nether/obtain_ancient_debris",
        "aegis": "minecraft:nether/create_full_beacon",
        "renewal": "minecraft:nether/create_beacon",
        "reaper": "minecraft:nether/find_fortress",
        "soulbolt": "minecraft:end/dragon_breath",
        "undying": "minecraft:adventure/totem_of_undying",
        "berserker": "minecraft:nether/all_potions",
        "thorns": "minecraft:adventure/throw_trident",
        "tempest": "minecraft:adventure/very_very_frightening",
        "frostbite": "minecraft:adventure/walk_on_powder_snow_with_leather_boots",
        "sunder": "minecraft:adventure/overoverkill",
        "venom": "minecraft:husbandry/froglights",
        "wither": "minecraft:nether/summon_wither",
        "blight": "minecraft:adventure/avoid_vibration",
        "deadeye": "minecraft:adventure/sniper_duel",
        "frenzy": "minecraft:nether/obtain_blaze_rod",
        "tailwind": "minecraft:end/elytra",
        "opener": "minecraft:end/find_end_city",
        "spellblade": "minecraft:husbandry/obtain_netherite_hoe",
        "colossus": "minecraft:adventure/adventuring_time",
    }
    for fam, (entities, tag, chance) in kill_rules.items():
        if entities is None and tag is None:
            continue
        rule: dict = {"source": "entity_kill", "rune": rid(fam, 1)}
        if entities is not None:
            rule["entities"] = entities
        if tag is not None:
            rule["entity_tag"] = tag
        rule["chance_percent"] = chance
        write_json(disc_dir / f"kill_{fam}.json", rule)

    for fam, adv in advancements.items():
        write_json(disc_dir / f"advancement_{fam}.json", {
            "source": "advancement",
            "rune": rid(fam, 1),
            "advancement": adv,
        })

    # Mythical V keystone world drops on major bosses (independent of fallback pool).
    mythical_boss_drops = [
        ("shura_5", "minecraft:ender_dragon", 8.0),
        ("undying_5", "minecraft:ender_dragon", 5.0),
        ("colossus_5", "minecraft:warden", 5.0),
        ("bloodrush_5", "minecraft:wither", 5.0),
        ("aegis_5", "minecraft:elder_guardian", 5.0),
        ("tempest_5", "minecraft:elder_guardian", 4.0),
    ]
    for rune_path, entity, chance in mythical_boss_drops:
        short = entity.split(":", 1)[1]
        write_json(disc_dir / f"keystone_{rune_path}_{short}.json", {
            "source": "entity_kill",
            "rune": f"skylla:{rune_path}",
            "entities": [entity],
            "chance_percent": chance,
        })


def main() -> None:
    generate_chests()
    generate_loot()
    generate_discovery()
    print("Generated v0.2.1 chests (5), world loot (5), and discovery rules.")


if __name__ == "__main__":
    main()
