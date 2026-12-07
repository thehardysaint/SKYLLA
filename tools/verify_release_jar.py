#!/usr/bin/env python3
"""Verify the staged SKYLLA release jar (manifest, mods.toml, 120 runes, 52 rules, sprites, classes)."""

import json
import pathlib
import re
import struct
import sys
import zipfile


def png_size(data: bytes) -> tuple[int, int]:
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    return struct.unpack(">II", data[16:24])


def main() -> None:
    if len(sys.argv) != 3:
        raise SystemExit("Usage: verify_release_jar.py <jar_path> <version>")
    jar_path, version = sys.argv[1], sys.argv[2]

    catalog_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCatalog.java")
    families = sorted(set(re.findall(
        r'register\("([\w/]+)"\s*,\s*RuneCategories\.', catalog_src.read_text(encoding="utf-8")
    )))
    assert len(families) == 24, f"Expected 24 built-in families, found {len(families)}"
    rune_ids = {f"skylla:{fam}" for fam in families}
    for fam in families:
        for lvl in range(2, 6):
            rune_ids.add(f"skylla:{fam}_{lvl}")
    assert len(rune_ids) == 120, f"Expected 120 built-in rune IDs, got {len(rune_ids)}"

    cats_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCategories.java")
    categories = sorted(set(re.findall(r'Skylla\.id\("([\w/]+)"\)', cats_src.read_text(encoding="utf-8"))))
    assert len(categories) == 8, f"Expected 8 categories, found {len(categories)}"

    with zipfile.ZipFile(jar_path) as z:
        names = set(z.namelist())
        manifest = z.read("META-INF/MANIFEST.MF").decode("utf-8")
        mods = z.read("META-INF/mods.toml").decode("utf-8")
        lang = json.loads(z.read("assets/skylla/lang/en_us.json").decode("utf-8"))
        assert f"Implementation-Version: {version}" in manifest, "MANIFEST Implementation-Version mismatch"
        assert f'version="{version}"' in mods, "mods.toml version mismatch"
        assert len(lang) >= 889, f"Expected >=889 lang keys, got {len(lang)}"
        assert "item.skylla.sealed_rune" in lang, "Missing sealed_rune item lang key"
        assert "gui.skylla.tree.nexus" in lang, "Missing constellation tree lang key"

        for required in (
            "skylla_logo.png",
            "pack.png",
            "com/hardysaint/skylla/client/gui/RuneMenuScreen.class",
            "com/hardysaint/skylla/client/gui/SkillTreeView.class",
            "com/hardysaint/skylla/client/gui/RuneInspectorPanel.class",
            "com/hardysaint/skylla/client/gui/StoreView.class",
            "com/hardysaint/skylla/client/gui/ChestsView.class",
            "com/hardysaint/skylla/client/gui/SellView.class",
            "com/hardysaint/skylla/client/gui/SettingsPopover.class",
            "com/hardysaint/skylla/client/HudLayoutMath.class",
            "com/hardysaint/skylla/client/RuneLiveStatus.class",
            "com/hardysaint/skylla/client/SkyllaHudOverlay.class",
            "com/hardysaint/skylla/rune/tree/SkillTreeGraph.class",
            "com/hardysaint/skylla/rune/tree/SkillTreeNode.class",
            "com/hardysaint/skylla/rune/tree/SkillTreeEdge.class",
            "com/hardysaint/skylla/rune/tree/TreeCamera.class",
            "com/hardysaint/skylla/rune/tree/MinimapMath.class",
            "com/hardysaint/skylla/rune/tree/StarfieldMath.class",
            "com/hardysaint/skylla/rune/RuneCatalog.class",
            "com/hardysaint/skylla/rune/RuneFamily.class",
            "com/hardysaint/skylla/rune/RuneLevelSpec.class",
            "com/hardysaint/skylla/rune/RuneLoadout.class",
            "com/hardysaint/skylla/rune/RuneListFilter.class",
            "com/hardysaint/skylla/rune/ability/AbilityTuning.class",
            "com/hardysaint/skylla/rune/ability/LeveledRuneAbility.class",
            "com/hardysaint/skylla/rune/ability/RuneCooldowns.class",
            "com/hardysaint/skylla/rune/ability/RuneCombatContext.class",
            "com/hardysaint/skylla/rune/ability/RunePassiveTicker.class",
            "com/hardysaint/skylla/rune/ability/RuneStatLines.class",
            "com/hardysaint/skylla/rune/ability/AegisAbility.class",
            "com/hardysaint/skylla/rune/ability/BloodrushAbility.class",
            "com/hardysaint/skylla/economy/CoinFormat.class",
            "com/hardysaint/skylla/economy/SellConfirmationPolicy.class",
            "com/hardysaint/skylla/economy/EconomyService.class",
            "com/hardysaint/skylla/chest/ChestService.class",
            "com/hardysaint/skylla/chest/ChestReloadListener.class",
            "com/hardysaint/skylla/network/packet/C2SOpenChestPacket.class",
            "com/hardysaint/skylla/network/packet/S2CChestOpenedPacket.class",
            "com/hardysaint/skylla/network/packet/S2CSyncRuneStatusPacket.class",
            "com/hardysaint/skylla/item/SealedRuneItem.class",
            "com/hardysaint/skylla/item/SkyllaItems.class",
            "com/hardysaint/skylla/discovery/TomeService.class",
            "com/hardysaint/skylla/discovery/DiscoveryService.class",
            "com/hardysaint/skylla/loot/SealedRuneLootModifier.class",
            "com/hardysaint/skylla/loot/RuneLootService.class",
            "assets/skylla/models/item/sealed_rune.json",
            "assets/skylla/textures/item/sealed_rune.png",
            "data/forge/loot_modifiers/global_loot_modifiers.json",
            "data/skylla/loot_modifiers/sealed_rune.json",
        ):
            assert required in names, f"Missing jar entry: {required}"

        for logo in ("skylla_logo.png", "pack.png"):
            assert png_size(z.read(logo)) == (256, 256), f"{logo} must be 256x256"

        for rune in sorted(rune_ids) + ["skylla:rune_unknown"]:
            short = rune.split(":", 1)[1]
            icon = f"assets/skylla/textures/gui/runes/{short}.png"
            assert icon in names, f"Missing rune icon: {icon}"
            assert png_size(z.read(icon)) == (32, 32), f"{icon} must be 32x32"
            if rune != "skylla:rune_unknown":
                for suffix in ("", ".desc", ".lore", ".hint"):
                    assert f"rune.skylla.{short}{suffix}" in lang, f"Missing lang for {rune}{suffix}"

        for fam in families:
            assert f"rune_family.skylla.{fam}" in lang, f"Missing family lang {fam}"
            assert f"message.skylla.proc.{fam}" in lang, f"Missing proc lang {fam}"

        for sprite in ("soft_glow", "oct_ring", "oct_disc", "sparkle", "nexus_sigil"):
            assert f"assets/skylla/textures/gui/tree/{sprite}.png" in names, f"Missing tree sprite: {sprite}"
        for cat in categories:
            assert f"assets/skylla/textures/gui/categories/{cat}.png" in names, f"Missing category emblem: {cat}"

        loot_rules = [n for n in names if n.startswith("data/skylla/skylla/loot/") and n.endswith(".json")]
        assert len(loot_rules) == 5, f"Expected 5 built-in world-loot rules, got {len(loot_rules)}"
        for rule in loot_rules:
            rule_json = json.loads(z.read(rule).decode("utf-8"))
            assert rule_json["loot_tables"], f"Loot rule {rule} has no loot_tables"
            assert 0 < rule_json["chance_percent"] <= 100, f"Loot rule {rule} invalid chance"
            for rune_ref in rule_json["runes"]:
                assert rune_ref in rune_ids, f"Unknown rune {rune_ref} in {rule}"

        discovery_files = [n for n in names if n.startswith("data/skylla/skylla/discovery/") and n.endswith(".json")]
        assert len(discovery_files) == 52, f"Expected 52 discovery rules, got {len(discovery_files)}"
        for rule in discovery_files:
            rule_json = json.loads(z.read(rule).decode("utf-8"))
            assert rule_json["rune"] in rune_ids, f"Unknown rune {rule_json['rune']} in {rule}"

        for tier in ("worn", "runic", "arcane", "exalted", "mythical"):
            icon_path = f"assets/skylla/textures/gui/chests/{tier}.png"
            data_path = f"data/skylla/skylla/chests/{tier}.json"
            assert icon_path in names, f"Missing chest icon: {icon_path}"
            assert data_path in names, f"Missing chest datapack file: {data_path}"
            tier_json = json.loads(z.read(data_path).decode("utf-8"))
            assert tier_json["price"] > 0, f"Chest {tier} must have positive price"
            rune_weights = tier_json.get("runes", {})
            cb_weights = tier_json.get("cashback_weights", {})
            rune_sum = sum(rune_weights.values())
            cb_sum = sum(cb_weights.values())
            assert rune_sum > 0 and rune_sum + cb_sum > 0, f"Chest {tier} must have positive total weight"
            assert min(rune_weights.values()) >= 0 and min(cb_weights.values()) >= 0, f"Chest {tier} negative weight"
            for rune_ref in rune_weights:
                assert rune_ref in rune_ids, f"Unknown rune {rune_ref} in {tier}"

    print(f"Verified jar contents of {jar_path} ({len(names)} entries; 120 runes, 8 categories, 52 rules)")


if __name__ == "__main__":
    main()
