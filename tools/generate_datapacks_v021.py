"""Generates SKYLLA v0.3.0 built-in datapack JSONs for the 252-rune (36 x I-VII) progression:

- 7 Rune Chest tiers: the original five (worn/runic/arcane/exalted/mythical) keep their v0.2.0 prices,
  cashback weights, and legacy boosts while spanning all 36 families; Relic Cache (3,200c) and
  Transcendent Vault (7,500c) add endgame IV-VI / V-VI pools with a four-rune VII jackpot.
- 7 world-loot Sealed Rune tables spanning levels I..VI, themed by structure & dimension.
- Discovery rules: one kill rule + one advancement rule for every family's level I, twelve Mythical V
  keystone boss drops (covering all 12 categories), and four ultra-rare Relic VI boss drops.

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
    ("cinderwake", "ember"), ("wildfire", "ember"), ("phoenix", "ember"),
    ("timewarp", "chronos"), ("rewind", "chronos"), ("tempo", "chronos"),
    ("singularity", "void"), ("nullveil", "void"), ("eclipse", "void"),
    ("leviathan", "tide"), ("undertow", "tide"), ("springtide", "tide"),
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
    # Original five prices & cashback weights stay identical to v0.2.0; pools now span all 36 families.
    # v0.3.0 adds Relic Cache & Transcendent Vault above Mythical.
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
        "relic": dict(
            enabled=True, price=3200, color="#FF8A5C",
            runes=pool({4: 2, 5: 4, 6: 1}, {
                "skylla:phoenix_6": 2, "skylla:timewarp_6": 2, "skylla:singularity_6": 2, "skylla:leviathan_6": 2,
            }),
            cashback_weights={"0": 6, "20": 8, "50": 10}, duplicate_cashback_percent=60,
        ),
        "transcendent": dict(
            enabled=True, price=7500, color="#9BF6FF",
            # VII stays Ascension-primary: only four apex VII jackpots (~1.4% combined) appear here.
            runes=pool({5: 4, 6: 3}, {
                "skylla:eclipse_7": 1, "skylla:phoenix_7": 1, "skylla:timewarp_7": 1, "skylla:leviathan_7": 1,
            }),
            cashback_weights={"0": 10, "20": 10, "50": 10}, duplicate_cashback_percent=65,
        ),
        # v0.3.1 apex caches. VIII/IX/X stay Ascension-primary: each cache carries only a small jackpot
        # slice of its own tier, so buying Resonance + climbing the ladder is still the main path.
        "ascendant": dict(
            enabled=True, price=20000, color="#FFC94D",
            # No bulk VIII pool: only three apex jackpots (~1.0% combined), everything else is VI/VII.
            runes=pool({6: 4, 7: 3}, {
                "skylla:eclipse_8": 1, "skylla:phoenix_8": 1, "skylla:nullveil_8": 1,
            }),
            cashback_weights={"0": 8, "20": 12, "50": 14}, duplicate_cashback_percent=70,
        ),
        "sovereign": dict(
            enabled=True, price=55000, color="#C77DFF",
            runes=pool({7: 4, 8: 3}, {
                "skylla:eclipse_9": 1, "skylla:phoenix_9": 1, "skylla:nullveil_9": 1,
            }),
            cashback_weights={"0": 6, "20": 14, "50": 16}, duplicate_cashback_percent=75,
        ),
        "eternal": dict(
            enabled=True, price=150000, color="#7DFFD4",
            runes=pool({8: 4, 9: 3}, {
                "skylla:eclipse_10": 1, "skylla:phoenix_10": 1, "skylla:nullveil_10": 1,
            }),
            cashback_weights={"0": 4, "20": 16, "50": 20}, duplicate_cashback_percent=80,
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
                "skylla:undertow": 10, "skylla:springtide": 10, "skylla:tempo": 8,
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
                "skylla:tempo_2": 10, "skylla:cinderwake_2": 10, "skylla:leviathan_2": 8,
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
                "skylla:timewarp_2": 10, "skylla:rewind_2": 10, "skylla:nullveil_2": 8,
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
                "skylla:cinderwake_3": 14, "skylla:wildfire_3": 12, "skylla:phoenix_3": 8, "skylla:wildfire_2": 8,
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
                "skylla:singularity_4": 8, "skylla:nullveil_4": 8, "skylla:eclipse_4": 6,
                "skylla:timewarp_4": 6, "skylla:rewind_4": 6,
                # Ultra-rare Relic VI tomes in End Cities / Ancient Cities (<0.4% per tome each).
                "skylla:eclipse_6": 1, "skylla:singularity_6": 1, "skylla:timewarp_5": 2,
            }),
        ),
        "ocean_depths": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/underwater_ruin_big", "minecraft:chests/underwater_ruin_small",
                "minecraft:chests/shipwreck_map", "minecraft:chests/shipwreck_supply",
            ],
            chance_percent=12.0, count=1,
            runes=pool({1: 4, 2: 6, 3: 2}, {
                "skylla:leviathan": 16, "skylla:leviathan_2": 18, "skylla:leviathan_3": 8,
                "skylla:undertow_2": 16, "skylla:springtide_2": 14, "skylla:thorns_2": 6,
            }),
        ),
        "village_sanctuaries": dict(
            enabled=True,
            loot_tables=[
                "minecraft:chests/village/village_temple", "minecraft:chests/village/village_armorer",
                "minecraft:chests/village/village_toolsmith", "minecraft:chests/village/village_weaponsmith",
            ],
            chance_percent=6.0, count=1,
            runes=pool({1: 8, 2: 2}, {
                "skylla:springtide": 18, "skylla:tempo": 14, "skylla:rewind": 10, "skylla:stoneguard": 12,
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
        "cinderwake": (["minecraft:blaze"], None, 2.0),
        "wildfire": (["minecraft:ghast"], None, 5.0),
        "phoenix": (["minecraft:wither"], None, 22.0),
        "timewarp": (["minecraft:shulker"], None, 6.0),
        "rewind": (["minecraft:shulker"], None, 4.0),
        "tempo": (None, "minecraft:raiders", 1.2),
        "singularity": (["minecraft:shulker"], None, 7.0),
        "nullveil": (["minecraft:pillager"], None, 2.0),
        "eclipse": (["minecraft:ender_dragon"], None, 30.0),
        "leviathan": (["minecraft:elder_guardian"], None, 10.0),
        "undertow": (["minecraft:drowned"], None, 2.0),
        "springtide": (["minecraft:guardian"], None, 2.5),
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
        "sunder": "minecraft:adventure/bullseye",
        "venom": "minecraft:husbandry/froglights",
        "wither": "minecraft:nether/summon_wither",
        "blight": "minecraft:adventure/avoid_vibration",
        "deadeye": "minecraft:adventure/sniper_duel",
        "frenzy": "minecraft:nether/obtain_blaze_rod",
        "tailwind": "minecraft:end/elytra",
        "opener": "minecraft:end/find_end_city",
        "spellblade": "minecraft:husbandry/obtain_netherite_hoe",
        "colossus": "minecraft:adventure/adventuring_time",
        "cinderwake": "minecraft:nether/return_to_sender",
        "wildfire": "minecraft:nether/loot_bastion",
        "phoenix": "minecraft:nether/charge_respawn_anchor",
        "timewarp": "minecraft:nether/fast_travel",
        "rewind": "minecraft:end/enter_end_gateway",
        "tempo": "minecraft:adventure/whos_the_pillager_now",
        "singularity": "minecraft:end/levitate",
        "nullveil": "minecraft:adventure/ol_betsy",
        "eclipse": "minecraft:end/dragon_egg",
        "leviathan": "minecraft:husbandry/tactical_fishing",
        "undertow": "minecraft:husbandry/ride_a_boat_with_a_goat",
        "springtide": "minecraft:husbandry/kill_axolotl_target",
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
        # v0.3.0: one Mythical V boss goal per new family pair so all 12 categories have boss targets.
        ("phoenix_5", "minecraft:wither", 4.0),
        ("wildfire_5", "minecraft:wither", 4.0),
        ("timewarp_5", "minecraft:warden", 4.0),
        ("rewind_5", "minecraft:ender_dragon", 4.0),
        ("singularity_5", "minecraft:ender_dragon", 4.0),
        ("leviathan_5", "minecraft:elder_guardian", 4.0),
    ]
    for rune_path, entity, chance in mythical_boss_drops:
        short = entity.split(":", 1)[1]
        write_json(disc_dir / f"keystone_{rune_path}_{short}.json", {
            "source": "entity_kill",
            "rune": f"skylla:{rune_path}",
            "entities": [entity],
            "chance_percent": chance,
        })

    # Ultra-rare Relic VI world drops (Ascension remains the reliable VI/VII path).
    relic_boss_drops = [
        ("phoenix_6", "minecraft:wither", 2.0),
        ("timewarp_6", "minecraft:warden", 2.0),
        ("eclipse_6", "minecraft:ender_dragon", 2.5),
        ("leviathan_6", "minecraft:elder_guardian", 2.0),
    ]
    for rune_path, entity, chance in relic_boss_drops:
        short = entity.split(":", 1)[1]
        write_json(disc_dir / f"relic_{rune_path}_{short}.json", {
            "source": "entity_kill",
            "rune": f"skylla:{rune_path}",
            "entities": [entity],
            "chance_percent": chance,
        })


def main() -> None:
    generate_chests()
    generate_loot()
    generate_discovery()
    print("Generated v0.3.0 chests (7), world loot (7), and discovery rules (36 families).")


if __name__ == "__main__":
    main()
