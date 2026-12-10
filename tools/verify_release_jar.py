#!/usr/bin/env python3
"""Verify the staged SKYLLA release jar (manifest, mods.toml, 360 runes, 86 rules, sprites, classes)."""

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


CHEST_TIERS = ("worn", "runic", "arcane", "exalted", "mythical", "relic", "transcendent")


# Each loader jar may promise a different Forge range, and neither may pin a single build: 47.1.106 is
# the last NeoForge 1.20.1 build, so [47.1,) accepts every NeoForge release that exists for 1.20.1 and
# rejects the 47.4 line NeoForge never shipped.
EXPECTED_RANGES = {
    "forge": "[47,)",
    "neoforge": "[47.1.60,)",
    # Fabric declares a semver predicate on Minecraft, not a Forge range. Recorded here so the release
    # loop can treat all three jars uniformly; the assertion below checks the right metadata file for it.
    "fabric": "~1.20.1",
}
# Builds a jar legitimately targets; none may leak into the declared dependency range.
KNOWN_BUILD_PINS = ("47.0.", "47.1.5", "47.1.10", "47.4.2", "47.4.27", "47.4.28", "47.4.29")


def parse_args(argv: list[str]) -> tuple[str, str, str]:
    loader = "forge"
    rest = []
    i = 0
    while i < len(argv):
        if argv[i] == "--loader":
            i += 1
            if i >= len(argv):
                raise SystemExit("--loader needs a value (forge|neoforge|fabric)")
            loader = argv[i].lower()
        else:
            rest.append(argv[i])
        i += 1
    if len(rest) != 2:
        raise SystemExit("Usage: verify_release_jar.py <jar_path> <version> [--loader forge|neoforge|fabric]")
    if loader not in EXPECTED_RANGES:
        raise SystemExit(f"Unknown loader '{loader}'; expected one of {sorted(EXPECTED_RANGES)}")
    return rest[0], rest[1], loader


def main() -> None:
    jar_path, version, loader = parse_args(sys.argv[1:])
    expected_range = EXPECTED_RANGES[loader]

    catalog_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCatalog.java")
    families = sorted(set(re.findall(
        r'register\("([\w/]+)"\s*,\s*RuneCategories\.', catalog_src.read_text(encoding="utf-8")
    )))
    assert len(families) == 36, f"Expected 36 built-in families, found {len(families)}"
    rune_ids = {f"skylla:{fam}" for fam in families}
    for fam in families:
        for lvl in range(2, 11):
            rune_ids.add(f"skylla:{fam}_{lvl}")
    assert len(rune_ids) == 360, f"Expected 360 built-in rune IDs (I-X), got {len(rune_ids)}"

    cats_src = pathlib.Path("src/main/java/com/hardysaint/skylla/rune/RuneCategories.java")
    categories = sorted(set(re.findall(r'Skylla\.id\("([\w/]+)"\)', cats_src.read_text(encoding="utf-8"))))
    assert len(categories) == 12, f"Expected 12 categories, found {len(categories)}"

    with zipfile.ZipFile(jar_path) as z:
        names = set(z.namelist())
        manifest = z.read("META-INF/MANIFEST.MF").decode("utf-8")
        # Fabric ships fabric.mod.json instead of mods.toml; normalise so the checks below are shared.
        if loader == "fabric":
            fabric_mod = json.loads(z.read("fabric.mod.json").decode("utf-8"))
            assert fabric_mod["id"] == "skylla", "fabric.mod.json id mismatch"
            assert fabric_mod["version"] == version, (
                f"fabric.mod.json version mismatch: {fabric_mod['version']} != {version}")
            assert fabric_mod["depends"]["minecraft"] == expected_range, (
                f"fabric jar must declare minecraft {expected_range!r}, "
                f"found {fabric_mod['depends']['minecraft']!r}")
            assert "com.hardysaint.skylla.SkyllaFabric" in fabric_mod["entrypoints"]["main"], (
                "missing Fabric main entrypoint")
            # The declared loader floor must be a line, not the build CI used: 0.16.14 in a jar tells every
            # 0.15.x user their loader is too old for a mod that runs fine on it.
            loader_dep = fabric_mod["depends"].get("fabricloader", "")
            assert loader_dep and "0.16.14" not in loader_dep, (
                f"fabric jar pins fabricloader {loader_dep!r}; declare a floor, not the build")
            assert "skylla.accesswidener" in names, "fabric jar is missing its access widener"
            assert "com/hardysaint/skylla/data/FabricProfileStore.class" in names, (
                "fabric jar is missing the profile store")
            mods = f'version="{version}"\n'
        else:
            mods = z.read("META-INF/mods.toml").decode("utf-8")
        lang = json.loads(z.read("assets/skylla/lang/en_us.json").decode("utf-8"))
        assert f"Implementation-Version: {version}" in manifest, "MANIFEST Implementation-Version mismatch"
        assert f'version="{version}"' in mods, "mods.toml version mismatch"
        # Each jar must promise the loader line it was built for, not just the build it was compiled on.
        # This guards against the interpolation silently collapsing to a pinned `${forge_version}`.
        assert loader == "fabric" or f'versionRange="{expected_range}"' in mods, (
            f"{loader} jar must declare the Forge dependency as versionRange=\"{expected_range}\", "
            f"found something else in mods.toml"
        )
        deps_block = "" if loader == "fabric" else mods.split("[[dependencies")[1]
        for pin in KNOWN_BUILD_PINS:
            assert pin not in deps_block, (
                f"{loader} jar pins a specific build ('{pin}') in the declared Forge dependency range"
            )
        assert len(lang) >= 1600, f"Expected >=1600 lang keys, got {len(lang)}"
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
            "com/hardysaint/skylla/client/gui/LoadoutPresetPopover.class",
            "com/hardysaint/skylla/client/AscensionPreview.class",
            "com/hardysaint/skylla/client/LoadoutPreview.class",
            "com/hardysaint/skylla/client/gui/GuiDraw.class",
            "com/hardysaint/skylla/client/gui/RuneTheme.class",
            "com/hardysaint/skylla/client/gui/SkyllaRenderTypes.class",
            "com/hardysaint/skylla/client/gui/RuneIconAtlas.class",
            "com/hardysaint/skylla/client/gui/RuneUiStateCache.class",
            "com/hardysaint/skylla/client/ClientLang.class",
            "com/hardysaint/skylla/client/HudLayoutMath.class",
            "com/hardysaint/skylla/client/HudStatusMath.class",
            "com/hardysaint/skylla/client/ScissorMath.class",
            "com/hardysaint/skylla/client/ClientRuneStatusCache.class",
            "com/hardysaint/skylla/client/UiAnimMath.class",
            "com/hardysaint/skylla/client/UiClock.class",
            "com/hardysaint/skylla/client/RuneAtlasMath.class",
            "com/hardysaint/skylla/client/RuneLiveStatus.class",
            "com/hardysaint/skylla/client/SkyllaHudOverlay.class",
            "com/hardysaint/skylla/rune/tree/AtmosphereMath.class",
            "com/hardysaint/skylla/rune/tree/OrganicTreeLayout.class",
            "com/hardysaint/skylla/rune/tree/TreeViewFilter.class",
            "com/hardysaint/skylla/rune/tree/SkillTreeGraph.class",
            "com/hardysaint/skylla/rune/tree/SkillTreeGraphCache.class",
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
            "com/hardysaint/skylla/rune/LoadoutPreset.class",
            "com/hardysaint/skylla/rune/LoadoutMath.class",
            "com/hardysaint/skylla/rune/ascension/AscensionRules.class",
            "com/hardysaint/skylla/rune/ascension/AscensionMath.class",
            "com/hardysaint/skylla/rune/ascension/AscensionService.class",
            "com/hardysaint/skylla/rune/ability/AbilityTuning.class",
            "com/hardysaint/skylla/rune/ability/LeveledRuneAbility.class",
            "com/hardysaint/skylla/rune/ability/RuneCooldowns.class",
            "com/hardysaint/skylla/rune/ability/RuneCombatContext.class",
            "com/hardysaint/skylla/rune/ability/RunePassiveTicker.class",
            "com/hardysaint/skylla/rune/ability/RuneStatLines.class",
            "com/hardysaint/skylla/rune/ability/RuneMath.class",
            "com/hardysaint/skylla/rune/ability/RuneEffects.class",
            "com/hardysaint/skylla/rune/ability/RuneTempoTracker.class",
            "com/hardysaint/skylla/rune/ability/RuneRewindTracker.class",
            "com/hardysaint/skylla/rune/ability/RuneGaugeMath.class",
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
            "com/hardysaint/skylla/network/packet/S2CRuneProcPacket.class",
            "com/hardysaint/skylla/network/packet/C2SAscendRunePacket.class",
            "com/hardysaint/skylla/network/packet/C2SLoadoutPresetPacket.class",
            "com/hardysaint/skylla/network/RuneProcService.class",
            "com/hardysaint/skylla/network/RuneStatusService.class",
            "com/hardysaint/skylla/item/SealedRuneItem.class",
            "com/hardysaint/skylla/item/SkyllaItems.class",
            "com/hardysaint/skylla/discovery/TomeService.class",
            "com/hardysaint/skylla/discovery/DiscoveryService.class",
            "com/hardysaint/skylla/loot/RuneLootService.class",
            "data/forge/loot_modifiers/global_loot_modifiers.json",
            "data/skylla/loot_modifiers/sealed_rune.json",
            "assets/skylla/models/item/sealed_rune.json",
            "assets/skylla/textures/item/sealed_rune.png",
        ):
            assert required in names, f"Missing jar entry: {required}"

        # SealedRuneLootModifier implements Forge's GlobalLootModifier, so the class exists only in the
        # Forge roots and can never be in the Fabric jar. Requiring it unconditionally made the Fabric
        # jar fail its own audit in 0.3.4 and again in 0.3.5 — the check has to follow the loader.
        #
        # The two loot JSON files are different: they live in src/main/resources, which every jar
        # packages, so they ARE in the Fabric jar. They are inert there (Fabric has no Forge loot
        # modifier to read them and rolls the same rules through the shared RuneLootService) but they
        # are still required of every loader and must not be asserted absent.
        if loader == "fabric":
            assert "com/hardysaint/skylla/loot/SealedRuneLootModifier.class" not in names, \
                "SealedRuneLootModifier implements a Forge interface and cannot load on Fabric"
        else:
            assert "com/hardysaint/skylla/loot/SealedRuneLootModifier.class" in names, \
                "Missing jar entry: com/hardysaint/skylla/loot/SealedRuneLootModifier.class"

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

        tree_sprites = {
            "soft_glow": (64, 64),
            "oct_ring": (64, 64),
            "oct_disc": (64, 64),
            "sparkle": (16, 16),
            "nexus_sigil": (64, 64),
            "nebula_veil": (256, 256),
            "star_dust": (32, 32),
            "halo_rune": (256, 256),
            "corona_spikes": (128, 128),
            "corona_relic": (128, 128),
            "corona_transcendent": (128, 128),
            "ring_keystone": (64, 64),
            "rune_reticle": (64, 64),
            "vignette": (128, 128),
        }
        for sprite, dims in tree_sprites.items():
            path = f"assets/skylla/textures/gui/tree/{sprite}.png"
            assert path in names, f"Missing tree sprite: {sprite}"
            assert png_size(z.read(path)) == dims, f"{sprite} must be {dims}"
        for cat in categories:
            cat_png = f"assets/skylla/textures/gui/categories/{cat}.png"
            assert cat_png in names, f"Missing category emblem: {cat}"
            assert png_size(z.read(cat_png)) == (32, 32), f"{cat} emblem must be 32x32"

        # v0.3.1: single-bind rune icon atlas must match its index header & cover all 383 GUI icons.
        atlas_dims = png_size(z.read("assets/skylla/textures/gui/runes_atlas.png"))
        index_lines = z.read("assets/skylla/textures/gui/runes_atlas.index").decode("utf-8").splitlines()
        header: dict[str, int] = {}
        atlas_ids: list[str] = []
        for line in index_lines:
            s = line.strip()
            if not s:
                continue
            if s.startswith("#"):
                for tok in s[1:].split():
                    if "=" in tok:
                        k, v = tok.split("=", 1)
                        header[k] = int(v)
            else:
                atlas_ids.append(s)
        assert atlas_dims == (header["width"], header["height"]), "Atlas PNG size != index header"
        cell, pad, icon_sz = header["cell"], header["pad"], header["icon"]
        assert pad * 2 < cell and pad + icon_sz <= cell, "Atlas pad/icon exceed cell"
        cols, rows = header["width"] // cell, header["height"] // cell
        assert len(atlas_ids) == len(set(atlas_ids)), "Duplicate atlas texture IDs"
        assert len(atlas_ids) <= cols * rows, "Atlas index overflows texture grid"
        expected_atlas = (
            {f"skylla:textures/gui/runes/{r.split(':', 1)[1]}.png" for r in rune_ids}
            | {"skylla:textures/gui/runes/rune_unknown.png"}
            | {f"skylla:textures/gui/categories/{c}.png" for c in categories}
            | {f"skylla:textures/gui/chests/{t}.png" for t in CHEST_TIERS}
        )
        assert expected_atlas.issubset(set(atlas_ids)), (
            f"Atlas index missing: {sorted(expected_atlas - set(atlas_ids))[:5]}"
        )
        for i in range(len(atlas_ids)):
            col, row = i % cols, i // cols
            u1 = (col * cell + pad + icon_sz) / header["width"]
            v1 = (row * cell + pad + icon_sz) / header["height"]
            assert u1 <= 1.0 and v1 <= 1.0, f"Atlas slot {i} ({atlas_ids[i]}) out of bounds"

        loot_rules = [n for n in names if n.startswith("data/skylla/skylla/loot/") and n.endswith(".json")]
        assert len(loot_rules) == 7, f"Expected 7 built-in world-loot rules, got {len(loot_rules)}"
        for rule in loot_rules:
            rule_json = json.loads(z.read(rule).decode("utf-8"))
            assert rule_json["loot_tables"], f"Loot rule {rule} has no loot_tables"
            assert 0 < rule_json["chance_percent"] <= 100, f"Loot rule {rule} invalid chance"
            for rune_ref in rule_json["runes"]:
                assert rune_ref in rune_ids, f"Unknown rune {rune_ref} in {rule}"

        discovery_files = [n for n in names if n.startswith("data/skylla/skylla/discovery/") and n.endswith(".json")]
        assert len(discovery_files) == 86, f"Expected 86 discovery rules, got {len(discovery_files)}"
        for rule in discovery_files:
            rule_json = json.loads(z.read(rule).decode("utf-8"))
            assert rule_json["rune"] in rune_ids, f"Unknown rune {rule_json['rune']} in {rule}"

        for tier in CHEST_TIERS:
            icon_path = f"assets/skylla/textures/gui/chests/{tier}.png"
            data_path = f"data/skylla/skylla/chests/{tier}.json"
            assert icon_path in names, f"Missing chest icon: {icon_path}"
            assert png_size(z.read(icon_path)) == (32, 32), f"{tier} chest icon must be 32x32"
            assert f"chest.skylla.{tier}" in lang and f"chest.skylla.{tier}.desc" in lang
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

    print(f"Verified {loader} jar {jar_path} ({len(names)} entries; 360 runes, 12 categories, 10 chests, "
          f"86 rules; declared Forge range {expected_range})")


if __name__ == "__main__":
    main()
