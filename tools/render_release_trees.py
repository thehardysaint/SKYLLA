#!/usr/bin/env python3
"""Render giant (3200x1800) version-authentic SKYLLA rune-constellation posters for GitHub Releases.

For every release tag (v0.0.1 .. v0.2.3+), this tool reads THAT tag's actual Java rune/category
definitions via `git show`, extracts THAT tag's real PNG icons & constellation sprites via `git archive`,
ports `SkillTreeGraph` + `SkillTreeEdge` + the 72-step relaxation verbatim, and renders a poster styled
after that version's own UI era:

  v0.0.1  First Awakening          2-rune twin-spoke proto-constellation (crimson/violet)
  v0.0.2  Rune Store & Selling     2-rune chart + orbiting Runic Coin trade ring (antique gold)
  v0.0.3  Rune Chests              2-rune core + pentagonal wheel of the 5 real chest tiers
  v0.1.0  Fury & Bulwark           6-rune / 4-category rose, new Fury & Bulwark branches ignited
  v0.1.1  Sealed Tomes & HUD       6-rune chart + Sealed Rune tome orbit + first Aegis/Bloodrush HUD
  v0.2.0  Astral Skill Tree        Exact 11-node v0.2.0 SkillTreeGraph + first tree UI & minimap
  v0.2.1  120-Rune Expansion       Exact 129-node tree, clean astral cartography & 8 sigil hubs
  v0.2.2  Abyssal Constellation    Exact 129-node tree + nebula veils, twin Nexus halos, V coronae
  v0.2.3  Glass & Transparency     Exact 129-node tree in translucent glass UI over live-world dusk + HUD
  v0.2.4  Zero-Freeze Hotfix       Glass UI + cached graph/config reads, color-only depth & culled overdraw
  v0.2.5  Scissor & State Stability Balanced nested scissor stack, pose-safe bounds & render fail-safes
  v0.3.0  Constellation Ascension   Exact 265-node organic tree, Relic VI / Transcendent VII & Resonance

Requires: Pillow >= 10, numpy (`python3 -m venv /tmp/skylla-venv && pip install Pillow numpy`).
Optional fonts: place Cinzel.ttf / Inter.ttf in tools/fonts/ (falls back to Pillow's embedded font).

Usage:
  python3 tools/render_release_trees.py --out out/release-art [--tags v0.2.2 v0.2.3]
  python3 tools/render_release_trees.py --out out/release-art --upload   # gh release upload + body embed
"""
from __future__ import annotations

import argparse
import io
import json
import math
import os
import pathlib
import random
import re
import subprocess
import sys
import tarfile
import tempfile
from dataclasses import dataclass, field

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
W, H = 3200, 1800

RARITY_NAMES = ["", "Uncommon", "Rare", "Epic", "Legendary", "Mythical", "Relic", "Transcendent",
                "Ascendant", "Sovereign", "Eternal"]
RARITY_ROMAN = ["", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"]
RARITY_COLORS = {
    1: 0x6EE787,
    2: 0x58A6FF,
    3: 0xBC8CFF,
    4: 0xF0B35A,
    5: 0xF45B9A,
    6: 0xFF8A5C,
    7: 0x9BF6FF,
    8: 0xFFC94D,   # v0.3.1 VIII Ascendant
    9: 0xC77DFF,   # v0.3.1 IX Sovereign
    10: 0x7DFFD4,  # v0.3.1 X Eternal
}
RARITY_SORT = {
    "UNCOMMON": 1, "RARE": 2, "EPIC": 3, "LEGENDARY": 4,
    "MYTHICAL": 5, "RELIC": 6, "TRANSCENDENT": 7,
    "ASCENDANT": 8, "SOVEREIGN": 9, "ETERNAL": 10,
}
NEXUS_COLOR = 0xA97BFF

RELEASES = {
    "v0.0.1": dict(
        title="First Release",
        tagline="The First Two Runes Awaken",
        accent=0xE05360,
        secondary=0xB36BFF,
        era="proto2",
        protocol="1",
        bullets=[
            "Lifesteal & Shura found the Rune Codex",
            "Adventure & boss discovery, fully server-authoritative",
            "Vitality and Soul ignite the first Nexus spark",
        ],
    ),
    "v0.0.2": dict(
        title="Rune Store & Item Selling",
        tagline="The Runic Coin Economy",
        accent=0xF0B35A,
        secondary=0xD95763,
        era="coins",
        protocol="2",
        bullets=[
            "Sell spare loot in the Runic Exchange for Runic Coins",
            "Purchase Lifesteal (500) & Shura (1,500) in the Rune Store",
            "Atomic server-side balances & trade validation",
        ],
    ),
    "v0.0.3": dict(
        title="Rune Chests",
        tagline="Five Tiers of Sealed Fate",
        accent=0xBC8CFF,
        secondary=0xF0B35A,
        era="chests",
        protocol="3",
        bullets=[
            "Worn, Runic, Arcane, Exalted & Mythical Rune Chests",
            "Transparent rune-versus-coin odds on every tier",
            "Duplicate protection & atomic server rolls",
        ],
    ),
    "v0.1.0": dict(
        title="Fury & Bulwark Expansion",
        tagline="Six Runes Across Four Categories",
        accent=0xF0783C,
        secondary=0x6FB7D6,
        era="proto6",
        protocol="4",
        bullets=[
            "Execution & Bloodrush unleash the Fury branch",
            "Stoneguard & Aegis raise the Bulwark branch",
            "Hardened 2-player PvP, economy & death-persistence isolation",
        ],
    ),
    "v0.1.1": dict(
        title="Sealed Tomes & Ability HUD",
        tagline="Ancient Tomes, Live Cooldowns & Audit Hardening",
        accent=0x78C6E8,
        secondary=0xA97BFF,
        era="tomes",
        protocol="5",
        bullets=[
            "Sealed Rune Tomes in 20 vanilla structure loot tables",
            "Live Aegis & Bloodrush status HUD + spoiler-safe search",
            "Exploit-proof ally, pet & Armor-Stand farming rules",
        ],
    ),
    "v0.2.0": dict(
        title="Astral Skill Tree & UI Overhaul",
        tagline="The First Constellation Skill Tree",
        accent=0xA97BFF,
        secondary=0xF45B9A,
        era="tree_v020",
        protocol="6",
        bullets=[
            "Full-window pan/zoom Astral Constellation with category sigils",
            "Energy-flow prerequisite curves, search spotlight & live minimap",
            "Unified Rune Inspector + skylla-client.toml preferences",
        ],
    ),
    "v0.2.1": dict(
        title="The 120-Rune Expansion",
        tagline="24 Families · 5 Tiers · 129 Constellation Nodes",
        accent=0xA97BFF,
        secondary=0x7CC7FF,
        era="tree_v021",
        protocol="7",
        bullets=[
            "8 categories × 3 families × 5 leveled tiers (I–V)",
            "Storm, Venom, Gale & Astral join the compass rose",
            "24 Mythical-V keystones woven into the Ascension perimeter",
        ],
    ),
    "v0.2.2": dict(
        title="Abyssal Constellation Renderer",
        tagline="Single-Bind Atlas & Frame-Rate-Independent Motion",
        accent=0xF45B9A,
        secondary=0x8B5CF6,
        era="tree_v022",
        protocol="7",
        bullets=[
            "~16 batched draw calls & 134-icon single-texture atlas",
            "Eldritch nebula veils, twin Nexus rune halos & comet trails",
            "Mythical-V spike coronae & stall-safe native-Hz springs",
        ],
    ),
    "v0.2.3": dict(
        title="Transparent HUD & Glass Interface",
        tagline="Live-World Glass Menu & Fully Adjustable Ability HUD",
        accent=0x7CF79B,
        secondary=0xA97BFF,
        era="tree_v023",
        protocol="7",
        bullets=[
            "35–100% glass panels & live-world backdrop",
            "0–100% HUD opacity, horizontal flow & +N overflow chips",
            "Draggable HUD preview, one-click presets & 10 audit fixes",
        ],
    ),
    "v0.2.4": dict(
        title="Zero-Freeze Menu & HUD Hotfix",
        tagline="Instant Rune Menu Opens & Fluid Constellation Frames",
        accent=0x6FD3FF,
        secondary=0x7CF79B,
        era="tree_v023",
        protocol="7",
        bullets=[
            "Single cached 129-node DAG — no double graph build on open",
            "Volatile config snapshot & shared UI-state memo tables",
            "Color-only GUI depth, culled glows & coalesced TOML saves",
        ],
    ),
    "v0.2.5": dict(
        title="Full-Screen Stability Hotfix",
        tagline="Balanced Scissor Stack & Hardened Menu / HUD Render State",
        accent=0x8BE9FD,
        secondary=0xA97BFF,
        era="tree_v023",
        protocol="7",
        bullets=[
            "Strict 1:1 scissor push/pop — no leaked GL clip box on close",
            "Pose-aware ScissorMath bounds & per-frame unwind fail-safe",
            "try/finally HUD poses, finite guards & throttled error boundary",
        ],
    ),
    "v0.3.0": dict(
        title="Constellation Ascension",
        tagline="36 Families · 7 Tiers · 265 Organic Nodes",
        accent=0xFF8A5C,
        secondary=0x9BF6FF,
        era="tree_v030",
        protocol="8",
        bullets=[
            "Ember, Chronos, Void & Tide — 12 new families, I–VII lineages",
            "Ascend V→VI Relic & VI→VII Transcendent with Resonance + Coins",
            "3 loadout presets, /skylla, 16-chip HUD & tier-lens star canopy",
        ],
    ),
    "v0.3.1": dict(
        title="Tenfold Ascension",
        tagline="36 Families · 10 Tiers · 373 Organic Nodes",
        accent=0xFFC94D,
        secondary=0x7DFFD4,
        era="tree_v031",
        protocol="9",
        bullets=[
            "VIII Ascendant, IX Sovereign & X Eternal — 108 new apex runes, I–X",
            "Five-step Ascension V→VI→VII→VIII→IX→X with 40/120/450/1500/5000 Resonance",
            "373-node constellation, VIII+/IX+ tier lens & apex coronae",
        ],
        # The tag does not exist until release; render the poster from this commit instead of silently
        # falling back to an older tag's catalog.
        rev="HEAD",
    ),
    "v0.3.2": dict(
        title="Whole-Line Forge",
        tagline="One Jar · Every 1.20.1 Forge Build",
        accent=0xFFC94D,
        secondary=0x9BF6FF,
        era="tree_v031",
        protocol="9",
        bullets=[
            "forge_version_range relaxed to [47,) — loads on 47.0.0 through 47.4.29",
            "Built on 47.4.29; CI boots a dedicated server on 47.0.0 with 85/85 tests",
            "Static guard keeps the range honest; no gameplay or data changes",
        ],
        rev="HEAD",
    ),
    "v0.3.3": dict(
        title="Second Forge",
        tagline="One Mod · Forge + NeoForge",
        accent=0x7BE0C4,
        secondary=0xFFC94D,
        era="tree_v031",
        protocol="9",
        loaders="FORGE + NEOFORGE 1.20.1",
        bullets=[
            "Two jars: forge-1.20.1 [47,) and neoforge-1.20.1 [47.1,47.2)",
            "Each built, booted and 85/85-tested on its own loader in CI",
            "Fabric arrives as v0.4.0 with full parity, not as a stub",
        ],
        rev="HEAD",
    ),
    "v0.3.4": dict(
        title="Third Loader",
        tagline="One Mod · Forge + NeoForge + Fabric",
        accent=0x8AB4FF,
        secondary=0xE8B4FF,
        era="tree_v031",
        protocol="9",
        loaders="FORGE + NEOFORGE + FABRIC 1.20.1",
        bullets=[
            "Three jars: forge-1.20.1 [47,), neoforge-1.20.1 [47.1,47.2), fabric-1.20.1 ~1.20.1",
            "Each built, booted and tested on its own loader in CI",
            "Fabric is a real port: 73/73 of the shared suite, item, network, datapacks, profiles",
            "Damage mutation differs on Fabric: applied after the hit, not to it",
        ],
        rev="HEAD",
    ),
    "v0.3.5": dict(
        title="Fabric Parity",
        # One line per bullet on purpose: the editorial column shares its width with the tier panel
        # and the footer strip, so a wrapped bullet here lands text on top of the card below it.
        tagline="Commands · Config · No Lock on the Hit",
        accent=0x9BE8C0,
        secondary=0x8AB4FF,
        era="tree_v031",
        protocol="9",
        loaders="FORGE + NEOFORGE + FABRIC 1.20.1",
        bullets=[
            "Fabric shipped with no /skylla and never read its config",
            "One command tree in shared code, two registration seams",
            "Fabric now applies Forge's sectioned TOML in full",
            "Two discovery defaults were fractions, not percentages",
            "Config parity checker fails the build on any drift",
            "RuneRegistry lookups no longer lock or allocate",
        ],
        rev="HEAD",
    ),
    "v0.3.6": dict(
        title="Loader Lines",
        tagline="Forged Ranges · No Build Pins",
        accent=0xFFD8A8,
        secondary=0x9BE8C0,
        era="tree_v031",
        protocol="9",
        loaders="FORGE + NEOFORGE + FABRIC 1.20.1",
        bullets=[
            "NeoForge opens to [47.1.60,) — first build that boots",
            "47.1.0-47.1.59 crash on their own bundled loader",
            "47.1.106 stays the build, never the promise",
            "Fabric loader floor lowered from 0.16.14 to 0.15.6",
            "Every bound booted by CI on a real server",
            "No gameplay, config or save changes; protocol 9",
        ],
        rev="HEAD",
    ),
    "v0.3.7": dict(
        title="Client Entrypoints",
        tagline="Fabric Boots · Reflection-Safe Wiring",
        accent=0x9BD7FF,
        secondary=0xFFC9A8,
        era="tree_v031",
        protocol="9",
        loaders="FORGE + NEOFORGE + FABRIC 1.20.1",
        bullets=[
            "Fabric client crash fixed: private ctor to public",
            "Loader instantiates entrypoints by reflection, not by hand",
            "New CI job builds a client runtime and constructs each one",
            "4 Fabric-only tests cover client classes off-GL",
            "Forge and NeoForge jars unchanged in behaviour",
            "No gameplay, config or save changes; protocol 9",
        ],
        rev="HEAD",
    ),
}

MODERN_TREE_ERAS = ("tree_v021", "tree_v022", "tree_v023", "tree_v030", "tree_v031")
ABYSSAL_FX_ERAS = ("tree_v022", "tree_v023", "tree_v030", "tree_v031")


# --------------------------------------------------------------------------- Git data extraction

def resolve_ref(tag: str) -> str:
    """Tag commit when it exists; otherwise the explicit ``rev`` override; otherwise HEAD."""
    ok = subprocess.run(
        ["git", "rev-parse", "--verify", "--quiet", f"{tag}^{{commit}}"],
        cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    ).returncode == 0
    if ok:
        return tag
    return RELEASES.get(tag, {}).get("rev", "HEAD")


def git_show(tag: str, rel: str) -> str:
    return subprocess.check_output(["git", "show", f"{resolve_ref(tag)}:{rel}"], cwd=ROOT, text=True)


def tag_texture_root(tag: str, cache: pathlib.Path) -> pathlib.Path:
    ref = resolve_ref(tag)
    sha = subprocess.check_output(["git", "rev-parse", "--short=12", ref], cwd=ROOT, text=True).strip()
    dest = cache / f"{tag}-{sha}"
    marker = dest / ".done"
    if not marker.exists():
        dest.mkdir(parents=True, exist_ok=True)
        raw = subprocess.check_output(
            ["git", "archive", ref, "src/main/resources/assets/skylla/textures"], cwd=ROOT
        )
        with tarfile.open(fileobj=io.BytesIO(raw)) as tf:
            tf.extractall(dest)
        marker.write_text("ok")
    return dest / "src/main/resources/assets/skylla/textures"


@dataclass
class Category:
    id: str
    name: str
    color: int
    sort: int


@dataclass
class Rune:
    id: str
    family: str
    level: int
    category: str
    rarity: int
    color: int
    branch_index: int
    name: str


@dataclass
class Node:
    id: str
    kind: str  # NEXUS | CATEGORY | RUNE
    x: float
    y: float
    radius: int
    color: int
    weight: float
    category: str | None = None
    rune: Rune | None = None
    angle: float = 0.0


@dataclass
class Edge:
    a: str
    b: str
    style: str  # TRUNK | BRANCH | ASCENSION
    x0: float
    y0: float
    cx: float
    cy: float
    x1: float
    y1: float
    color: int

    def pt(self, t: float) -> tuple[float, float]:
        u = 1.0 - t
        return (
            u * u * self.x0 + 2 * u * t * self.cx + t * t * self.x1,
            u * u * self.y0 + 2 * u * t * self.cy + t * t * self.y1,
        )


def java_hash(s: str) -> int:
    h = 0
    for ch in s:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    return h if h < 0x80000000 else h - 0x100000000


def parse_categories(tag: str) -> list[Category]:
    src = git_show(tag, "src/main/java/com/hardysaint/skylla/rune/RuneCategories.java")
    lang = json.loads(git_show(tag, "src/main/resources/assets/skylla/lang/en_us.json"))
    cats = []
    for m in re.finditer(r'Skylla\.id\("(\w+)"\),\s*(0x[0-9A-Fa-f]+),\s*(\d+)\)', src):
        cid, col, sort = m.group(1), int(m.group(2), 16), int(m.group(3))
        name = lang.get(f"rune_category.skylla.{cid}", cid.capitalize())
        cats.append(Category(cid, name, col, sort))
    cats.sort(key=lambda c: (c.sort, c.id))
    return cats


def parse_runes(tag: str, cats: list[Category]) -> list[Rune]:
    lang = json.loads(git_show(tag, "src/main/resources/assets/skylla/lang/en_us.json"))
    ref = resolve_ref(tag)
    has_catalog = subprocess.run(
        ["git", "cat-file", "-e", f"{ref}:src/main/java/com/hardysaint/skylla/rune/RuneCatalog.java"],
        cwd=ROOT,
        stderr=subprocess.DEVNULL,
    ).returncode == 0
    runes: list[Rune] = []
    if has_catalog:
        src = git_show(tag, "src/main/java/com/hardysaint/skylla/rune/RuneCatalog.java")
        pat = re.compile(
            r'register\("(\w+)",\s*RuneCategories\.(\w+),\s*RuneMechanic\.\w+,\s*(0x[0-9A-Fa-f]+),\s*[\d_]+L,\s*(\d+),(.*?\)\)\);)',
            re.S,
        )
        # v0.3.1+ derives VIII-X from the seven authored rows via RuneTierCurve.extendToMax(), so the
        # source only ever lists I-VII; honour the generator instead of under-counting the poster.
        generated_max = 10 if "extendToMax(" in src else 7
        for m in pat.finditer(src):
            fam, cat_name, col, bidx = m.group(1), m.group(2), int(m.group(3), 16), int(m.group(4))
            spec_levels = [int(lv) for lv in re.findall(
                r"(?:new RuneLevelSpec|\bspec)\(\s*(\d+)\s*,", m.group(5))]
            # When the catalog generates its tail, the authored row count is the floor, not the ceiling.
            authored = max(spec_levels, default=5)
            n_levels = generated_max if "extendToMax(" in src else max(1, min(7, authored))
            cid = cat_name.lower()
            for lvl in range(1, n_levels + 1):
                rid = fam if lvl == 1 else f"{fam}_{lvl}"
                base_name = lang.get(f"rune_family.skylla.{fam}", fam.replace("_", " ").title())
                runes.append(Rune(rid, fam, lvl, cid, lvl, col, bidx, f"{base_name} {RARITY_ROMAN[lvl]}"))
    else:
        src = git_show(tag, "src/main/java/com/hardysaint/skylla/rune/SkyllaRunes.java")
        id_map = dict(re.findall(r"(\w+)_ID\s*=\s*Skylla\.id\(\"(\w+)\"\)", src))
        pat = re.compile(
            r"builder\((\w+)_ID,\s*RuneCategories\.(\w+),\s*RuneRarity\.(\w+)\)\s*\.accentColor\((0x[0-9A-Fa-f]+)\)",
            re.S,
        )
        for m in pat.finditer(src):
            rid = id_map[m.group(1)]
            cid = m.group(2).lower()
            rar = RARITY_SORT[m.group(3)]
            col = int(m.group(4), 16)
            name = lang.get(f"rune.skylla.{rid}", rid.replace("_", " ").title())
            runes.append(Rune(rid, rid, 1, cid, rar, col, 0, name))
    return runes


# --------------------------------------------------------------------------- SkillTreeGraph port

def category_angle(index: int, count: int) -> float:
    if count <= 1:
        return -math.pi / 2.0
    start = -3.0 * math.pi / 4.0 if count == 4 else -math.pi / 2.0
    if count == 2:
        # Steep symmetric left/right fan for the 2-category pre-tree codex (vitality upper-left, soul upper-right).
        return -math.pi / 2.0 + (index - 0.5) * (math.pi * 0.62)
    return start + index * (2.0 * math.pi / count)


U64 = (1 << 64) - 1


def mix64(z: int) -> int:
    z &= U64
    z = ((z ^ (z >> 33)) * 0xFF51AFD7ED558CCD) & U64
    z = ((z ^ (z >> 33)) * 0xC4CEB9FE1A85EC53) & U64
    return (z ^ (z >> 33)) & U64


def signed_noise(key: str, salt: int) -> float:
    h = (0xCBF29CE484222325 ^ mix64((salt + 0x9E3779B97F4A7C15) & U64)) & U64
    for ch in key:
        h = ((h ^ ord(ch)) * 0x100000001B3) & U64
    h = mix64(h ^ (h >> 32))
    return ((h >> 11) / float(1 << 53)) * 2.0 - 1.0


def build_graph_v030(cats: list[Category], runes: list[Rune]) -> tuple[list[Node], list[Edge]]:
    """Exact port of OrganicTreeLayout + SkillTreeGraph (v0.3.0 265 nodes, v0.3.1 373 nodes)."""
    tau = math.pi * 2.0
    golden = math.pi * (3.0 - math.sqrt(5.0))
    nexus_r, cat_r, hub_r = 34, 24, 360.0
    first_r, step_r, gap, max_world_r = 580.0, 245.0, 40.0, 7600.0
    active_cats = [c for c in cats if any(r.category == c.id for r in runes)]
    cat_count = len(active_cats)
    sector_w = tau / cat_count if cat_count > 1 else tau
    max_lvl = max((r.level for r in runes), default=5)
    rad_table = {1: 18, 2: 19, 3: 21, 4: 23, 5: 26, 6: 29, 7: 32, 8: 35, 9: 37, 10: 39} \
        if max_lvl > 5 else {1: 17, 2: 18, 3: 20, 4: 22, 5: 25}

    pos: dict[str, Node] = {"tree/nexus": Node("tree/nexus", "NEXUS", 0.0, 0.0, nexus_r, NEXUS_COLOR, 0.0)}
    angle_by_cat: dict[str, float] = {}
    for i, cat in enumerate(active_cats):
        start = -3.0 * math.pi / 4.0 if cat_count == 4 else -math.pi / 2.0
        base = start if cat_count <= 1 else start + i * sector_w
        warp = 0.0 if cat_count <= 1 else math.sin((i + 1) * golden) * min(0.032, sector_w * 0.16)
        ang = base + warp
        angle_by_cat[cat.id] = ang
        hid = f"tree/category/{cat.id}"
        pos[hid] = Node(hid, "CATEGORY", math.cos(ang) * hub_r, math.sin(ang) * hub_r,
                        cat_r, cat.color, 0.30, category=cat.id, angle=ang)

    by_cat: dict[str, list[Rune]] = {c.id: [] for c in active_cats}
    for r in runes:
        by_cat[r.category].append(r)
    for cat in active_cats:
        branch = by_cat[cat.id]
        base_ang = angle_by_cat[cat.id]
        fams = sorted({r.family for r in branch},
                      key=lambda f: (next(r.branch_index for r in branch if r.family == f), f"skylla:{f}"))
        fcount = len(fams)
        final_sector = sector_w if cat_count > 1 else min(1.6, tau / max(1, fcount))
        for fi, fam in enumerate(fams):
            fkey = f"skylla:{fam}"
            yaw = signed_noise(fkey, 11)
            if fcount <= 1:
                fang = base_ang + yaw * final_sector * 0.04
            else:
                spread = min(final_sector * 0.68, 0.19 * (fcount - 1))
                t = fi / float(fcount - 1) - 0.5
                fang = base_ang + t * spread + yaw * final_sector * 0.04
            rjit = signed_noise(fkey, 23)
            vphase = (signed_noise(fkey, 37) * 0.5 + 0.5) * tau
            lineage = sorted([r for r in branch if r.family == fam], key=lambda r: (r.level, r.id))
            for idx, r in enumerate(lineage):
                k = max(0, min(15, idx))
                j = max(-1.0, min(1.0, rjit))
                flare = k * k * (step_r * 0.045)
                lift = step_r * 0.40 if k >= 6 else (step_r * 0.18 if k == 5 else 0.0)
                radius = first_r + k * step_r + flare + lift + j * step_r * 0.09
                amp = 10.0 + k * 7.5
                wave = math.sin(k * 0.92 + vphase) * 0.78 + math.sin(k * 0.47 + vphase * 1.7) * 0.22
                n53 = max(-1.0, min(1.0, signed_noise(f"skylla:{r.id}", 53)))
                sway = wave * amp + n53 * (4.0 + k * 2.5)
                curl = 0.0 if fcount <= 1 else (fi / float(fcount - 1) - 0.5) * k * 0.011
                gang = fang + curl
                rx = math.cos(gang) * radius - math.sin(gang) * sway
                ry = math.sin(gang) * radius + math.cos(gang) * sway
                nr = rad_table[max(1, min(max(5, max_lvl), r.level))]
                pos[r.id] = Node(r.id, "RUNE", rx, ry, nr, r.color, 1.0, category=cat.id, rune=r, angle=gang)

    ordered = sorted(pos.values(), key=lambda n: (n.kind != "NEXUS", n.id))
    for it in range(120):
        max_overlap = 0.0
        for i, a in enumerate(ordered):
            for b in ordered[i + 1:]:
                min_dist = a.radius + b.radius + gap
                dx, dy = b.x - a.x, b.y - a.y
                dsq = dx * dx + dy * dy
                if dsq >= min_dist * min_dist:
                    continue
                dist = math.sqrt(dsq)
                if dist < 1.0e-6:
                    h = java_hash("skylla:" + a.id) * 31 + java_hash("skylla:" + b.id)
                    ang = ((h & 0xFFFF) / 65536.0) * tau
                    dx, dy, dist = math.cos(ang), math.sin(ang), 1.0
                overlap = min_dist - dist
                max_overlap = max(max_overlap, overlap)
                wsum = a.weight + b.weight
                if wsum <= 0.0:
                    continue
                ux, uy = dx / dist, dy / dist
                push = overlap * 1.04
                a.x -= ux * push * (a.weight / wsum)
                a.y -= uy * push * (a.weight / wsum)
                b.x += ux * push * (b.weight / wsum)
                b.y += uy * push * (b.weight / wsum)
        for nd in ordered:
            if nd.kind == "NEXUS":
                nd.x = nd.y = 0.0
                continue
            rr = math.hypot(nd.x, nd.y)
            min_r = nexus_r + nd.radius + 22.0
            if rr < min_r:
                ang = (((java_hash("skylla:" + nd.id) & 0xFFFF) / 65536.0) * tau if rr < 1.0e-6
                       else math.atan2(nd.y, nd.x))
                nd.x, nd.y = math.cos(ang) * min_r, math.sin(ang) * min_r
            elif rr > max_world_r:
                nd.x, nd.y = nd.x / rr * max_world_r, nd.y / rr * max_world_r
        if max_overlap < 0.001 and it >= 8:
            break

    by_id = {n.id: n for n in ordered}
    edges: list[Edge] = []
    seen: set[str] = set()

    def add_edge(aid: str, bid: str, style: str) -> None:
        a, b = by_id[aid], by_id[bid]
        dx, dy = b.x - a.x, b.y - a.y
        dist = math.hypot(dx, dy)
        if dist < 1.0e-6:
            dx, dy, dist = 1.0, 0.0, 1.0
        ux, uy = dx / dist, dy / dist
        mx, my = (a.x + b.x) * 0.5, (a.y + b.y) * 0.5
        px, py = -uy, ux
        dot = mx * px + my * py
        sign = -1.0 if dot < -1.0e-6 else 1.0
        if abs(dot) <= 1.0e-6 and ((java_hash("skylla:" + a.id) ^ java_hash("skylla:" + b.id)) & 1) != 0:
            sign = -1.0
        ratio = {"CONVERGENCE": 0.26, "ASCENSION": 0.22, "TRUNK": 0.08, "BRANCH": 0.13}[style]
        bend = min(110.0, dist * ratio) * sign
        cx, cy = mx + px * bend, my + py * bend
        sp = a.radius + (4.0 if a.kind == "NEXUS" else 2.0)
        ep = b.radius + 3.0
        sx, sy = a.x + ux * min(sp, dist * 0.4), a.y + uy * min(sp, dist * 0.4)
        ex, ey = b.x - ux * min(ep, dist * 0.4), b.y - uy * min(ep, dist * 0.4)
        edges.append(Edge(aid, bid, style, sx, sy, cx, cy, ex, ey, b.color))

    for cat in active_cats:
        hid = f"tree/category/{cat.id}"
        if seen.add(f"tree/nexus->{hid}"):
            add_edge("tree/nexus", hid, "TRUNK")
        fams = sorted({r.family for r in by_cat[cat.id]},
                      key=lambda f: (next(r.branch_index for r in by_cat[cat.id] if r.family == f), f))
        for fam in fams:
            prev = hid
            for r in sorted([r for r in by_cat[cat.id] if r.family == fam], key=lambda r: r.level):
                if seen.add(f"{prev}->{r.id}"):
                    add_edge(prev, r.id, "BRANCH")
                prev = r.id

    def polar_key(nid: str):
        nd = by_id[nid]
        a = math.atan2(nd.y, nd.x)
        return (a + tau if a < -math.pi / 2.0 else a, nid)

    def add_ring(ids: list[str], style: str) -> None:
        if len(ids) < 2:
            return
        for i in range(1 if len(ids) == 2 else len(ids)):
            aid, bid = ids[i], ids[(i + 1) % len(ids)]
            if aid == bid:
                continue
            ab = seen.add(f"{aid}->{bid}")
            ba = seen.add(f"{bid}->{aid}")
            if ab and ba:
                add_edge(aid, bid, style)

    add_ring(sorted([r.id for r in runes if r.rarity == 5], key=polar_key), "ASCENSION")
    for cat in active_cats:
        triad = [r.id for r in runes if r.rarity == 6 and r.category == cat.id]
        triad.sort(key=lambda nid: (math.atan2(by_id[nid].y, by_id[nid].x), nid))
        add_ring(triad, "CONVERGENCE")
    add_ring(sorted([r.id for r in runes if r.rarity == 7], key=polar_key), "CONVERGENCE")

    style_ord = {"TRUNK": 0, "BRANCH": 1, "ASCENSION": 2, "CONVERGENCE": 3}
    edges.sort(key=lambda e: (style_ord[e.style], e.a, e.b))
    return sorted(ordered, key=lambda n: (n.kind == "RUNE", n.id)), edges


def build_graph(tag: str, cats: list[Category], runes: list[Rune]) -> tuple[list[Node], list[Edge]]:
    if RELEASES[tag]["era"] in ("tree_v030", "tree_v031"):
        return build_graph_v030(cats, runes)
    v21 = tag not in ("v0.0.1", "v0.0.2", "v0.0.3", "v0.1.0", "v0.1.1", "v0.2.0")
    pre_tree = tag in ("v0.0.1", "v0.0.2", "v0.0.3", "v0.1.0", "v0.1.1")
    max_world_r = 3800.0 if v21 else 2950.0
    hub_r = 250.0 if v21 else (210.0 if pre_tree else 175.0)
    first_r = 380.0 if v21 else (400.0 if pre_tree else 315.0)
    step_r = 240.0 if v21 else (210.0 if pre_tree else 135.0)
    node_gap = 36.0
    cat_by_id = {c.id: c for c in cats}
    active_cats = [c for c in cats if any(r.category == c.id for r in runes)]

    pos: dict[str, Node] = {
        "tree/nexus": Node("tree/nexus", "NEXUS", 0.0, 0.0, 26, NEXUS_COLOR, 0.0)
    }
    n_cats = len(active_cats)
    angle_by_cat: dict[str, float] = {}
    for i, cat in enumerate(active_cats):
        ang = category_angle(i, n_cats)
        angle_by_cat[cat.id] = ang
        hid = f"tree/category/{cat.id}"
        pos[hid] = Node(
            hid, "CATEGORY", math.cos(ang) * hub_r, math.sin(ang) * hub_r,
            20 if v21 else 18, cat.color, 0.35 if v21 else 0.45, category=cat.id, angle=ang,
        )

    by_cat: dict[str, list[Rune]] = {c.id: [] for c in active_cats}
    for r in runes:
        by_cat[r.category].append(r)

    tips: list[str] = []
    for cat in active_cats:
        branch = sorted(by_cat[cat.id], key=lambda r: (r.rarity, r.id))
        base_ang = angle_by_cat[cat.id]
        if v21:
            fams = sorted({r.family for r in branch}, key=lambda f: (
                next(r.branch_index for r in branch if r.family == f), f
            ))
            fcount = len(fams)
            spread = 0.0 if fcount <= 1 else (0.32 if fcount == 2 else min(0.62, 0.22 * (fcount - 1)))
            for fi, fam in enumerate(fams):
                fang = base_ang if fcount <= 1 else base_ang - spread * 0.5 + spread * fi / (fcount - 1)
                lineage = sorted([r for r in branch if r.family == fam], key=lambda r: (r.level, r.rarity, r.id))
                for idx, r in enumerate(lineage):
                    rad = first_r + idx * step_r
                    sway = -12.0 if idx % 2 == 0 else 12.0
                    rx = math.cos(fang) * rad - math.sin(fang) * sway
                    ry = math.sin(fang) * rad + math.cos(fang) * sway
                    nr = {1: 17, 2: 18, 3: 20, 4: 22, 5: 25}[r.level]
                    pos[r.id] = Node(r.id, "RUNE", rx, ry, nr, r.color, 1.0, category=cat.id, rune=r, angle=fang)
        else:
            m = len(branch)
            spread = 0.0 if m <= 1 else min(1.10 if pre_tree else 1.45, (0.42 if pre_tree else 0.42) * (m - 1))
            for idx, r in enumerate(branch):
                keystone = r.rarity >= 4
                rad = first_r + idx * step_r + (0.0 if pre_tree else (18.0 if idx % 2 == 1 else 0.0))
                ang = base_ang if m <= 1 else base_ang - spread * 0.5 + spread * idx / (m - 1)
                nr = 24 if keystone else 19
                pos[r.id] = Node(r.id, "RUNE", math.cos(ang) * rad, math.sin(ang) * rad,
                                 nr, r.color, 1.0, category=cat.id, rune=r, angle=ang)

    ordered = sorted(pos.values(), key=lambda n: (n.kind != "NEXUS", n.id))

    # Verbatim 72-step relaxation pass from SkillTreeGraph.relax()
    for it in range(72):
        max_overlap = 0.0
        for i, a in enumerate(ordered):
            for b in ordered[i + 1:]:
                min_dist = a.radius + b.radius + node_gap
                dx, dy = b.x - a.x, b.y - a.y
                dsq = dx * dx + dy * dy
                if dsq >= min_dist * min_dist:
                    continue
                dist = math.sqrt(dsq)
                if dist < 1.0e-6:
                    h = java_hash(a.id) * 31 + java_hash(b.id)
                    ang = ((h & 0xFFFF) / 65536.0) * 2.0 * math.pi
                    dx, dy, dist = math.cos(ang), math.sin(ang), 1.0
                overlap = min_dist - dist
                max_overlap = max(max_overlap, overlap)
                wsum = a.weight + b.weight
                if wsum <= 0.0:
                    continue
                ux, uy = dx / dist, dy / dist
                push = overlap * 1.04
                a.x -= ux * push * (a.weight / wsum)
                a.y -= uy * push * (a.weight / wsum)
                b.x += ux * push * (b.weight / wsum)
                b.y += uy * push * (b.weight / wsum)
        for p in ordered:
            if p.kind == "NEXUS":
                p.x = p.y = 0.0
                continue
            r = math.hypot(p.x, p.y)
            min_r = 26.0 + p.radius + 18.0
            if r < min_r:
                ang = ((java_hash(p.id) & 0xFFFF) / 65536.0) * 2.0 * math.pi if r < 1.0e-6 else math.atan2(p.y, p.x)
                p.x, p.y = math.cos(ang) * min_r, math.sin(ang) * min_r
            elif r > max_world_r:
                p.x, p.y = p.x / r * max_world_r, p.y / r * max_world_r
        if max_overlap < 0.001 and it >= 8:
            break

    by_id = {n.id: n for n in ordered}
    edges: list[Edge] = []

    def add_edge(aid: str, bid: str, style: str) -> None:
        a, b = by_id[aid], by_id[bid]
        dx, dy = b.x - a.x, b.y - a.y
        dist = math.hypot(dx, dy)
        if dist < 1.0e-6:
            dx, dy, dist = 1.0, 0.0, 1.0
        ux, uy = dx / dist, dy / dist
        mx, my = (a.x + b.x) * 0.5, (a.y + b.y) * 0.5
        px, py = -uy, ux
        dot = mx * px + my * py
        sign = -1.0 if dot < -1.0e-6 else 1.0
        if abs(dot) <= 1.0e-6 and ((java_hash(a.id) ^ java_hash(b.id)) & 1) != 0:
            sign = -1.0
        ratio = 0.22 if style == "ASCENSION" else (0.10 if style == "TRUNK" else 0.14)
        bend = min(72.0, dist * ratio) * sign
        cx, cy = mx + px * bend, my + py * bend
        sp = a.radius + (4.0 if a.kind == "NEXUS" else 2.0)
        ep = b.radius + 3.0
        sx, sy = a.x + ux * min(sp, dist * 0.4), a.y + uy * min(sp, dist * 0.4)
        ex, ey = b.x - ux * min(ep, dist * 0.4), b.y - uy * min(ep, dist * 0.4)
        edges.append(Edge(aid, bid, style, sx, sy, cx, cy, ex, ey, b.color))

    for cat in active_cats:
        hid = f"tree/category/{cat.id}"
        add_edge("tree/nexus", hid, "TRUNK")
        branch = by_cat[cat.id]
        if v21:
            fams = sorted({r.family for r in branch}, key=lambda f: (
                next(r.branch_index for r in branch if r.family == f), f
            ))
            for fam in fams:
                lineage = sorted([r for r in branch if r.family == fam], key=lambda r: r.level)
                prev = hid
                for r in lineage:
                    add_edge(prev, r.id, "BRANCH")
                    prev = r.id
        else:
            lineage = sorted(branch, key=lambda r: (r.rarity, r.id))
            prev = hid
            for r in lineage:
                add_edge(prev, r.id, "BRANCH")
                prev = r.id
            if prev != hid:
                tips.append(prev)

    if v21:
        myth = [n for n in ordered if n.kind == "RUNE" and n.rune and n.rune.rarity == 5]
        myth.sort(key=lambda n: (
            (math.atan2(n.y, n.x) + 2 * math.pi if math.atan2(n.y, n.x) < -math.pi / 2 else math.atan2(n.y, n.x)),
            n.id,
        ))
        ring = [n.id for n in myth]
    else:
        ring = tips
    if len(ring) >= 2:
        count = 1 if len(ring) == 2 else len(ring)
        for i in range(count):
            add_edge(ring[i], ring[(i + 1) % len(ring)], "ASCENSION")

    style_ord = {"TRUNK": 0, "BRANCH": 1, "ASCENSION": 2}
    edges.sort(key=lambda e: (style_ord[e.style], e.a, e.b))
    draw_nodes = sorted(ordered, key=lambda n: (n.kind == "RUNE", n.id))
    return draw_nodes, edges


# --------------------------------------------------------------------------- Rendering helpers

def rgba(col: int, a: int = 255) -> tuple[int, int, int, int]:
    return ((col >> 16) & 0xFF, (col >> 8) & 0xFF, col & 0xFF, max(0, min(255, int(a))))


def mix_rgb(c1: int, c2: int, t: float) -> int:
    t = max(0.0, min(1.0, t))
    r = round(((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t)
    g = round(((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t)
    b = round((c1 & 255) * (1 - t) + (c2 & 255) * t)
    return (r << 16) | (g << 8) | b


class Fonts:
    def __init__(self) -> None:
        candidates = [
            ROOT / "tools" / "fonts",
            pathlib.Path("/tmp/skylla_fonts"),
        ]
        self.serif_path = next((p / "Cinzel.ttf" for p in candidates if (p / "Cinzel.ttf").is_file()), None)
        self.sans_path = next((p / "Inter.ttf" for p in candidates if (p / "Inter.ttf").is_file()), None)
        self._cache: dict[tuple[str, int], ImageFont.FreeTypeFont | ImageFont.ImageFont] = {}

    def get(self, kind: str, size: int):
        key = (kind, size)
        if key not in self._cache:
            path = self.serif_path if kind == "serif" else self.sans_path
            if path is not None:
                try:
                    f = ImageFont.truetype(str(path), size)
                    if kind == "serif":
                        try:
                            f.set_variation_by_axes([700])
                        except Exception:
                            pass
                    self._cache[key] = f
                    return f
                except Exception:
                    pass
            self._cache[key] = ImageFont.load_default(size=size)
        return self._cache[key]


class SpriteBank:
    def __init__(self, tex_root: pathlib.Path) -> None:
        self.root = tex_root
        self._raw: dict[str, Image.Image | None] = {}
        self._tinted: dict[tuple[str, int, int], Image.Image] = {}

    def raw(self, rel: str) -> Image.Image | None:
        if rel not in self._raw:
            p = self.root / rel
            if p.is_file():
                self._raw[rel] = Image.open(p).convert("RGBA")
            elif rel.endswith("soft_glow.png"):
                self._raw[rel] = self._procedural_glow(64)
            else:
                self._raw[rel] = None
        return self._raw[rel]

    @staticmethod
    def _procedural_glow(size: int) -> Image.Image:
        yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
        d = np.hypot((xx + 0.5) / size * 2 - 1, (yy + 0.5) / size * 2 - 1)
        a = np.clip(1.0 - d, 0.0, 1.0) ** 2.2
        arr = np.zeros((size, size, 4), dtype=np.uint8)
        arr[..., :3] = 255
        arr[..., 3] = (a * 190).astype(np.uint8)
        return Image.fromarray(arr, "RGBA")

    def tinted(self, rel: str, col: int, size: int, angle: float = 0.0, keep_rgb: bool = False) -> Image.Image | None:
        size = max(2, int(size))
        key = (f"{rel}@{angle:.1f}@{int(keep_rgb)}", col, size)
        if key in self._tinted:
            return self._tinted[key]
        src = self.raw(rel)
        if src is None:
            return None
        img = src.resize((size, size), Image.Resampling.BICUBIC)
        if abs(angle) > 0.05:
            img = img.rotate(angle, resample=Image.Resampling.BICUBIC, expand=False)
        if not keep_rgb:
            arr = np.array(img, dtype=np.float32)
            lum = arr[..., :3].mean(axis=-1, keepdims=True) / 255.0 if rel.endswith("oct_disc.png") else 1.0
            # Mask sprites store shape in alpha (white RGB); multiply by tint color.
            if rel.endswith("oct_disc.png"):
                arr[..., 0] = ((col >> 16) & 255) * lum[..., 0]
                arr[..., 1] = ((col >> 8) & 255) * lum[..., 0]
                arr[..., 2] = (col & 255) * lum[..., 0]
            else:
                arr[..., 0] = (col >> 16) & 255
                arr[..., 1] = (col >> 8) & 255
                arr[..., 2] = col & 255
            arr[..., 3] *= ((col >> 24) & 255) / 255.0 if col > 0xFFFFFF else 1.0
            img = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA")
        self._tinted[key] = img
        return img


def paste_center(dst: Image.Image, spr: Image.Image | None, cx: float, cy: float) -> None:
    if spr is None:
        return
    dst.alpha_composite(spr, (int(round(cx - spr.width / 2)), int(round(cy - spr.height / 2))))


def screen_blend(base: np.ndarray, layer: Image.Image) -> np.ndarray:
    la = np.asarray(layer, dtype=np.float32) / 255.0
    alpha = la[..., 3:4]
    # Additive-lite (screen) blend weighted by layer alpha
    blended = 1.0 - (1.0 - base) * (1.0 - la[..., :3] * alpha)
    return np.clip(blended, 0.0, 1.0)


def draw_text_tracked(
    draw: ImageDraw.ImageDraw, xy: tuple[float, float], text: str,
    font, fill, tracking: float = 0.0,
) -> float:
    x, y = xy
    if tracking == 0:
        draw.text((x, y), text, font=font, fill=fill)
        return draw.textlength(text, font=font)
    for ch in text:
        draw.text((x, y), ch, font=font, fill=fill)
        x += draw.textlength(ch, font=font) + tracking
    return x - xy[0]


def chamfer_rect(draw: ImageDraw.ImageDraw, box: tuple[int, int, int, int], cut: int, fill, outline=None, width: int = 1) -> None:
    x0, y0, x1, y1 = box
    pts = [(x0 + cut, y0), (x1 - cut, y0), (x1, y0 + cut), (x1, y1 - cut),
           (x1 - cut, y1), (x0 + cut, y1), (x0, y1 - cut), (x0, y0 + cut)]
    draw.polygon(pts, fill=fill)
    if outline is not None:
        draw.line(pts + [pts[0]], fill=outline, width=width, joint="curve")


def make_background(tag: str, accent: int, secondary: int) -> Image.Image:
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    nx, ny = xx / W, yy / H
    rng = random.Random(9001 + sum(ord(c) for c in tag))

    if tag in ("v0.2.3", "v0.2.4", "v0.2.5"):
        # Live-world twilight valley behind translucent glass: dusk sky, distant mountains, misty forest floor.
        top = np.array([0.16, 0.21, 0.33], dtype=np.float32)
        mid = np.array([0.38, 0.30, 0.42], dtype=np.float32)
        bot = np.array([0.08, 0.13, 0.14], dtype=np.float32)
        t = np.clip(ny / 0.68, 0, 1)[..., None]
        sky = top * (1 - t) + mid * t
        t2 = np.clip((ny - 0.68) / 0.32, 0, 1)[..., None]
        img = sky * (1 - t2) + bot * t2
        # Warm horizon glow
        glow = np.exp(-((nx - 0.72) ** 2 / 0.08 + (ny - 0.60) ** 2 / 0.025))[..., None]
        img += glow * np.array([0.22, 0.12, 0.08], dtype=np.float32)
        # Layered mountain silhouettes
        for layer_i, (base_y, amp, col, seed) in enumerate([
            (0.60, 0.10, np.array([0.20, 0.19, 0.28]), 11),
            (0.68, 0.13, np.array([0.12, 0.14, 0.20]), 23),
            (0.79, 0.09, np.array([0.06, 0.10, 0.12]), 37),
        ]):
            r2 = random.Random(seed)
            phases = [r2.uniform(0, 6.28) for _ in range(5)]
            ridge = np.full(W, base_y, dtype=np.float32)
            for k in range(1, 6):
                ridge -= amp / k * np.abs(np.sin(nx[0] * (2.1 * k) + phases[k - 1]))
            mask = ny > ridge[None, :]
            img[mask] = col
        return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), "RGB").convert("RGBA")

    # Deep-space void gradient + tinted nebula clouds
    c_top = np.array([0.027, 0.023, 0.051], dtype=np.float32)
    c_bot = np.array([0.051, 0.039, 0.086], dtype=np.float32)
    if tag in ("v0.0.1", "v0.0.2"):
        c_top = np.array([0.035, 0.024, 0.032], dtype=np.float32)
        c_bot = np.array([0.055, 0.032, 0.055], dtype=np.float32)
    img = c_top * (1 - ny[..., None]) + c_bot * ny[..., None]

    palettes = {
        "v0.0.1": [0xE05360, 0xB36BFF],
        "v0.0.2": [0xF0B35A, 0x8B5CF6],
        "v0.0.3": [0x8B5CF6, 0x58A6FF],
        "v0.1.0": [0xF0783C, 0x6FB7D6],
        "v0.1.1": [0x78C6E8, 0xA97BFF],
        "v0.2.0": [0x8B5CF6, 0xF49AC2],
        "v0.2.1": [0x6D4FD0, 0x7CC7FF],
        "v0.2.2": [0x291B4D, 0x4D142E, 0x12352A],
    }
    pal = palettes.get(tag, [accent, secondary])
    strength = 0.42 if tag == "v0.2.2" else 0.22
    for i in range(10):
        cx = rng.uniform(0.25, 1.0)
        cy = rng.uniform(0.1, 0.95)
        sx = rng.uniform(0.06, 0.20)
        sy = rng.uniform(0.05, 0.16)
        col = np.array(rgba(pal[i % len(pal)])[:3], dtype=np.float32) / 255.0
        g = np.exp(-(((nx - cx) / sx) ** 2 + ((ny - cy) / sy) ** 2))[..., None]
        img = 1.0 - (1.0 - img) * (1.0 - col * g * strength)

    vign = 1.0 - (0.55 if tag == "v0.2.2" else 0.30) * np.clip(
        ((nx - 0.58) ** 2 / 0.42 + (ny - 0.52) ** 2 / 0.42), 0, 1
    )[..., None]
    img *= vign
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), "RGB").convert("RGBA")


def add_starfield(img: Image.Image, tag: str, count: int = 850) -> None:
    rng = random.Random(4242 + sum(ord(c) for c in tag))
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for _ in range(count):
        x = rng.uniform(0, W)
        y = rng.uniform(0, H)
        u = rng.random()
        r = 0.8 + u * u * 2.6
        tint = rng.choice([(239, 234, 247), (189, 179, 220), (169, 139, 255), (124, 199, 255)])
        a = int(50 + u * 170)
        if u > 0.965:
            s = r * 4.5
            d.line([(x - s, y), (x + s, y)], fill=(*tint, a // 2), width=1)
            d.line([(x, y - s), (x, y + s)], fill=(*tint, a // 2), width=1)
            d.ellipse([x - r, y - r, x + r, y + r], fill=(*tint, min(255, a + 50)))
        else:
            d.ellipse([x - r * 0.5, y - r * 0.5, x + r * 0.5, y + r * 0.5], fill=(*tint, a))
    img.alpha_composite(layer)


def draw_grid_and_orbits(img: Image.Image, cx: float, cy: float, zoom: float, v21: bool, accent: int) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    step = 200.0 * zoom
    if step >= 18:
        kx0 = int((0 - cx) / step) - 1
        ky0 = int((0 - cy) / step) - 1
        for k in range(kx0, int((W - cx) / step) + 2):
            x = cx + k * step
            major = k % 4 == 0
            d.line([(x, 0), (x, H)], fill=(70, 56, 105, 26 if major else 12), width=1)
        for k in range(ky0, int((H - cy) / step) + 2):
            y = cy + k * step
            major = k % 4 == 0
            d.line([(0, y), (W, y)], fill=(70, 56, 105, 26 if major else 12), width=1)
    radii = [250.0, 380.0, 620.0, 860.0, 1100.0, 1340.0] if v21 else [210.0, 400.0, 610.0]
    for i, r in enumerate(radii):
        rr = r * zoom
        alpha = 44 if i == len(radii) - 1 else 22 + i * 3
        col = rgba(accent if i == len(radii) - 1 else 0x6A5890, alpha)
        # Dashed orbit ring
        circ = 2 * math.pi * rr
        dash_ang = (10.0 / max(1.0, circ)) * 2 * math.pi
        a = 0.0
        while a < 2 * math.pi:
            b = min(2 * math.pi, a + dash_ang * 2.2)
            d.arc([cx - rr, cy - rr, cx + rr, cy + rr], math.degrees(a), math.degrees(b), fill=col, width=1)
            a += dash_ang * 4.0
    # Cardinal axes through Nexus
    d.line([(cx - 1400 * zoom, cy), (cx + 1400 * zoom, cy)], fill=(90, 75, 130, 26), width=1)
    d.line([(cx, cy - 1400 * zoom), (cx, cy + 1400 * zoom)], fill=(90, 75, 130, 26), width=1)
    img.alpha_composite(layer)


# --------------------------------------------------------------------------- Main poster renderer

def render_poster(tag: str, meta: dict, tex_root: pathlib.Path, out_path: pathlib.Path) -> None:
    cats = parse_categories(tag)
    runes = parse_runes(tag, cats)
    nodes, edges = build_graph(tag, cats, runes)
    cat_by_id = {c.id: c for c in cats}
    active_cats = [c for c in cats if any(r.category == c.id for r in runes)]
    era = meta["era"]
    v21 = era in MODERN_TREE_ERAS
    fonts = Fonts()
    bank = SpriteBank(tex_root)

    base = make_background(tag, meta["accent"], meta["secondary"])
    if era != "tree_v023":
        add_starfield(base, tag, 1050 if era in ("tree_v022", "tree_v030") else 700)

    # v0.2.3: translucent glass Rune Menu window over the live world; others: framed chart / subtle frame
    glass = era == "tree_v023"
    frame_box = (34, 30, W - 34, H - 30)
    if era.startswith("tree_"):
        chrome = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        cd = ImageDraw.Draw(chrome)
        if glass:
            chamfer_rect(cd, frame_box, 14, fill=(19, 16, 30, 158), outline=(169, 139, 255, 165), width=2)
            chamfer_rect(cd, (38, 34, W - 38, H - 34), 12, fill=None, outline=(255, 255, 255, 38), width=1)
            cd.rectangle([35, 31, W - 35, 128], fill=(26, 21, 37, 172))
        else:
            chamfer_rect(cd, frame_box, 12, fill=(15, 13, 23, 214), outline=(106, 88, 144, 220), width=2)
            chamfer_rect(cd, (38, 34, W - 38, H - 34), 10, fill=None, outline=(183, 155, 255, 42), width=1)
            cd.rectangle([35, 31, W - 35, 128], fill=(26, 21, 37, 245))
        cd.line([(35, 128), (W - 35, 128)], fill=rgba(meta["accent"], 210), width=2)
        base.alpha_composite(chrome)

    # Constellation viewport: giant circular tree right-of-center, editorial legend column on the left.
    if era == "tree_v030":
        tree_cx, tree_cy, fit_r = 2010.0, 895.0, 690.0
    elif era == "tree_v023":
        tree_cx, tree_cy, fit_r = 2085.0, 888.0, 650.0
    elif v21:
        tree_cx, tree_cy, fit_r = 2085.0, 908.0, 710.0
    elif era == "tree_v020":
        tree_cx, tree_cy, fit_r = 2050.0, 900.0, 640.0
    elif era in ("chests", "coins"):
        tree_cx, tree_cy, fit_r = 2080.0, 890.0, 520.0
    else:
        tree_cx, tree_cy, fit_r = 2060.0, 905.0, 640.0

    outer_world = max(math.hypot(n.x, n.y) for n in nodes)
    max_world = outer_world + 60.0
    zoom = fit_r / max_world
    node_by_id = {n.id: n for n in nodes}
    # Boost medallion visual size slightly vs strict edge-trim zoom so icons read crisply on a giant poster.
    node_boost = 2.05 if era == "tree_v030" else (1.85 if v21 else (1.55 if era == "tree_v020" else 2.25))

    def sx(wx: float) -> float:
        return tree_cx + wx * zoom

    def sy(wy: float) -> float:
        return tree_cy + wy * zoom

    draw_grid_and_orbits(base, tree_cx, tree_cy, zoom, v21, meta["accent"])

    # v0.2.2 Abyssal nebula veil sprites on world lattice behind edges
    if era in ABYSSAL_FX_ERAS and bank.raw("gui/tree/nebula_veil.png") is not None:
        veil_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        rng = random.Random(71)
        veil_cols = ([0x6B3424, 0x1F4E5E, 0x5B3FA8, 0x1F5E46] if era == "tree_v030"
                     else [0x5B3FA8, 0x7A1F44, 0x1F5E46, 0x3B2D7A])
        for i in range(9):
            wx = rng.uniform(-900, 900)
            wy = rng.uniform(-900, 900)
            sz = int(rng.uniform(900, 1400) * zoom)
            spr = bank.tinted("gui/tree/nebula_veil.png", veil_cols[i % 4], sz, angle=rng.uniform(0, 360))
            if spr is not None:
                a = spr.getchannel("A").point(
                    lambda p: int(p * (0.55 if era == "tree_v022" else (0.42 if era == "tree_v030" else 0.30))))
                spr.putalpha(a)
                paste_center(veil_layer, spr, sx(wx), sy(wy))
        arr = screen_blend(np.asarray(base.convert("RGB"), dtype=np.float32) / 255.0, veil_layer)
        base = Image.fromarray((arr * 255).astype(np.uint8), "RGB").convert("RGBA")

    # Twin counter-rotating Nexus rune halos & ley-line waves (v0.2.2+)
    if era in ABYSSAL_FX_ERAS:
        halo_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        for ang, mult, alpha in [(18.0, 6.2, 150), (-31.0, 8.0, 95)]:
            spr = bank.tinted("gui/tree/halo_rune.png", 0xC69CFF, int(60 * zoom * mult), angle=ang)
            if spr is not None:
                spr.putalpha(spr.getchannel("A").point(lambda p, a=alpha: int(p * a / 255)))
                paste_center(halo_layer, spr, tree_cx, tree_cy)
        hd = ImageDraw.Draw(halo_layer)
        for rr, aa in [(230, 90), (390, 55), (560, 35)]:
            r = rr * zoom
            hd.ellipse([tree_cx - r, tree_cy - r, tree_cx + r, tree_cy + r], outline=(198, 156, 255, aa), width=2)
        arr = screen_blend(np.asarray(base.convert("RGB"), dtype=np.float32) / 255.0, halo_layer)
        base = Image.fromarray((arr * 255).astype(np.uint8), "RGB").convert("RGBA")

    # Node ambient blooms (behind edges)
    bloom_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    for n in nodes:
        sr = n.radius * zoom * node_boost
        col = NEXUS_COLOR if n.kind == "NEXUS" else n.color
        mult = 6.5 if n.kind == "NEXUS" else (4.6 if n.kind == "CATEGORY" else (4.4 if n.rune and n.rune.rarity >= 4 else 3.2))
        spr = bank.tinted("gui/tree/soft_glow.png", col, max(16, int(sr * mult)))
        if spr is not None:
            paste_center(bloom_layer, spr, sx(n.x), sy(n.y))
        else:
            bd = ImageDraw.Draw(bloom_layer)
            bd.ellipse([sx(n.x) - sr * 1.5, sy(n.y) - sr * 1.5, sx(n.x) + sr * 1.5, sy(n.y) + sr * 1.5],
                       fill=rgba(col, 35))
    arr = screen_blend(np.asarray(base.convert("RGB"), dtype=np.float32) / 255.0, bloom_layer)
    base = Image.fromarray((arr * 255).astype(np.uint8), "RGB").convert("RGBA")

    # Bezier edges: soft outer glow pass + crisp inner filament pass
    glow_lines = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    core_lines = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow_lines)
    cd = ImageDraw.Draw(core_lines)
    energized_fams = {"lifesteal", "aegis", "bloodrush", "shura", "tempest", "tailwind"}
    if era == "tree_v030":
        energized_fams |= {"phoenix", "timewarp", "tempo", "leviathan", "rewind", "eclipse"}
    for e in edges:
        a_node = node_by_id[e.a]
        b_node = node_by_id[e.b]
        ax, ay = a_node.x, a_node.y
        bx, by = b_node.x, b_node.y
        dx, dy = bx - ax, by - ay
        dist = math.hypot(dx, dy)
        ux, uy = dx / dist, dy / dist
        boost_pad_a = a_node.radius * (node_boost - 1.0)
        boost_pad_b = b_node.radius * (node_boost - 1.0)
        pts = []
        for k in range(41):
            t = k / 40.0
            px, py = e.pt(t)
            # Extend trim to boosted medallion rim along parent->child axis
            px += ux * (boost_pad_a * (1 - t) - boost_pad_b * t)
            py += uy * (boost_pad_a * (1 - t) - boost_pad_b * t)
            pts.append((sx(px), sy(py)))
        if e.style == "CONVERGENCE":
            col = 0x9BF6FF if (b_node.rune and b_node.rune.rarity >= 7) else 0xFF8A5C
            gd.line(pts, fill=rgba(col, 80), width=6)
            for k in range(0, 40, 3):
                cd.line([pts[k], pts[min(40, k + 1)]], fill=rgba(mix_rgb(col, 0xFFFFFF, 0.40), 205), width=2)
        elif e.style == "ASCENSION":
            col = 0xF45B9A if v21 else meta["secondary"]
            gd.line(pts, fill=rgba(col, 95), width=7)
            # Dashed ascension core
            for k in range(0, 40, 2):
                cd.line([pts[k], pts[k + 1]], fill=rgba(mix_rgb(col, 0xFFFFFF, 0.35), 190), width=2)
        elif e.style == "TRUNK":
            gd.line(pts, fill=rgba(e.color, 150), width=10)
            cd.line(pts, fill=rgba(mix_rgb(e.color, 0xFFFFFF, 0.30), 235), width=3)
        else:
            is_hot = b_node.rune is not None and (
                b_node.rune.family in energized_fams if v21 else True
            )
            ga = 125 if is_hot else 65
            ca = 235 if is_hot else 145
            gd.line(pts, fill=rgba(e.color, ga), width=7 if is_hot else 5)
            cd.line(pts, fill=rgba(mix_rgb(e.color, 0xFFFFFF, 0.22 if is_hot else 0.05), ca), width=3 if is_hot else 2)

        # Star knots at t=0.36 & t=0.70 on long edges (exact SkillTreeGraph rule)
        if math.hypot(e.x1 - e.x0, e.y1 - e.y0) >= 95.0:
            for t in (0.36, 0.70):
                kx, ky = e.pt(t)
                kx += ux * (boost_pad_a * (1 - t) - boost_pad_b * t)
                ky += uy * (boost_pad_a * (1 - t) - boost_pad_b * t)
                px, py = sx(kx), sy(ky)
                s = 6.5 if e.style in ("ASCENSION", "CONVERGENCE") else 5.0
                cd.polygon([(px, py - s), (px + s * 0.45, py), (px, py + s), (px - s * 0.45, py)],
                           fill=rgba(0xEFEAF7, 210))

        # Comet / energy motes flowing outward along energized branches (v0.2.1+)
        if v21 and e.style == "BRANCH" and b_node.rune and b_node.rune.family in energized_fams:
            for j in range(3):
                t = (0.18 + j * 0.27 + (sum(ord(c) for c in e.b) % 7) * 0.03) % 0.92 + 0.04
                px, py = e.pt(t)
                px += ux * (boost_pad_a * (1 - t) - boost_pad_b * t)
                py += uy * (boost_pad_a * (1 - t) - boost_pad_b * t)
                cxp, cyp = sx(px), sy(py)
                gd.ellipse([cxp - 9, cyp - 9, cxp + 9, cyp + 9], fill=rgba(e.color, 150))
                cd.ellipse([cxp - 2.8, cyp - 2.8, cxp + 2.8, cyp + 2.8], fill=(255, 250, 240, 245))

    glow_lines = glow_lines.filter(ImageFilter.GaussianBlur(radius=5.0))
    arr = np.asarray(base.convert("RGB"), dtype=np.float32) / 255.0
    arr = screen_blend(arr, glow_lines)
    base = Image.fromarray((arr * 255).astype(np.uint8), "RGB").convert("RGBA")
    base.alpha_composite(core_lines)

    # Keystone coronae: Mythical V spikes (v0.2.2+), Relic VI / Transcendent VII crowns (v0.3.0),
    # and the v0.3.1 apex corona for VIII Ascendant / IX Sovereign / X Eternal.
    apex_col = {8: 0xFFC94D, 9: 0xC77DFF, 10: 0x7DFFD4}
    if era in ABYSSAL_FX_ERAS and bank.raw("gui/tree/corona_spikes.png") is not None:
        cor_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        for idx, n in enumerate(nodes):
            if n.kind == "RUNE" and n.rune and n.rune.rarity == 5:
                sr = n.radius * zoom * node_boost
                col = 0x7CF79B if n.rune.family in energized_fams else 0xF45B9A
                spr = bank.tinted("gui/tree/corona_spikes.png", col, max(24, int(sr * 5.6)), angle=(idx * 23) % 360)
                if spr is not None:
                    spr.putalpha(spr.getchannel("A").point(lambda p: int(p * 0.85)))
                    paste_center(cor_layer, spr, sx(n.x), sy(n.y))
            elif era == "tree_v031" and n.kind == "RUNE" and n.rune and n.rune.rarity >= 8:
                # Apex metal: the 16-lance corona plus a keystone ring, brightest at X.
                sr = n.radius * zoom * node_boost
                lvl = min(10, n.rune.rarity)
                col = apex_col[lvl]
                cname = "gui/tree/corona_apex.png"
                if bank.raw(cname) is None:
                    cname = "gui/tree/corona_transcendent.png"
                # Apex rings are the outermost, most crowded part of the poster: keep the corona as a
                # faint halo so 108 new nodes read as depth, not noise.
                spr = bank.tinted(cname, col, max(16, int(sr * 2.5)),
                                  angle=(idx * (37 if lvl == 10 else 19)) % 360)
                if spr is not None:
                    spr.putalpha(spr.getchannel("A").point(
                        lambda p: int(p * (0.24 if lvl == 10 else 0.18))))
                    paste_center(cor_layer, spr, sx(n.x), sy(n.y))
            elif era in ("tree_v030", "tree_v031") and n.kind == "RUNE" and n.rune \
                    and 6 <= n.rune.rarity <= 7:
                sr = n.radius * zoom * node_boost
                is_vii = n.rune.rarity >= 7
                col = 0x9BF6FF if is_vii else 0xFF8A5C
                cname = "gui/tree/corona_transcendent.png" if is_vii else "gui/tree/corona_relic.png"
                if bank.raw(cname) is None:
                    cname = "gui/tree/corona_spikes.png"
                spr = bank.tinted(cname, col, max(28, int(sr * (6.2 if is_vii else 5.8))),
                                  angle=(idx * (31 if is_vii else 17)) % 360)
                if spr is not None:
                    spr.putalpha(spr.getchannel("A").point(lambda p: int(p * (0.92 if is_vii else 0.82))))
                    paste_center(cor_layer, spr, sx(n.x), sy(n.y))
                kring = bank.tinted("gui/tree/ring_keystone.png", col, max(20, int(sr * 2.9)),
                                    angle=(idx * 13) % 360)
                if kring is not None:
                    kring.putalpha(kring.getchannel("A").point(lambda p: int(p * 0.85)))
                    paste_center(cor_layer, kring, sx(n.x), sy(n.y))
        arr = screen_blend(np.asarray(base.convert("RGB"), dtype=np.float32) / 255.0, cor_layer)
        base = Image.fromarray((arr * 255).astype(np.uint8), "RGB").convert("RGBA")

    # Node medallions: oct_disc -> pixel-art icon (NEAREST) -> oct_ring
    for n in nodes:
        cx, cy = sx(n.x), sy(n.y)
        sr = n.radius * zoom * node_boost
        if n.kind == "NEXUS":
            sig = bank.raw("gui/tree/nexus_sigil.png")
            if sig is not None:
                sz = max(32, int(sr * 2.35))
                paste_center(base, sig.resize((sz, sz), Image.Resampling.BICUBIC), cx, cy)
            else:
                # Pre-v0.2.0 Nexus: radiant 8-point astral sigil core with twin orbital rings.
                nd = ImageDraw.Draw(base)
                nd.ellipse([cx - sr * 1.15, cy - sr * 1.15, cx + sr * 1.15, cy + sr * 1.15],
                           fill=(20, 15, 34, 255), outline=rgba(NEXUS_COLOR, 230), width=3)
                nd.ellipse([cx - sr * 0.78, cy - sr * 0.78, cx + sr * 0.78, cy + sr * 0.78],
                           outline=rgba(0xF0B35A, 170), width=2)
                star = []
                for k in range(16):
                    rr = sr * (0.92 if k % 2 == 0 else 0.34)
                    a = -math.pi / 2 + k * math.pi / 8
                    star.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
                nd.polygon(star, fill=rgba(0xE9DDFF, 255), outline=rgba(NEXUS_COLOR, 255))
                nd.ellipse([cx - sr * 0.18, cy - sr * 0.18, cx + sr * 0.18, cy + sr * 0.18],
                           fill=rgba(0xF45B9A, 255))
            continue

        disc_col = 0x1B1629 if n.kind == "CATEGORY" else 0x16121F
        if n.kind == "CATEGORY" and era in ("proto2", "coins", "chests", "proto6", "tomes"):
            # Early releases had no category sigil PNGs: draw an 8-point sigil hub in category color.
            pass
        disc = bank.tinted("gui/tree/oct_disc.png", disc_col, max(12, int(sr * 2.08)))
        if disc is not None:
            paste_center(base, disc, cx, cy)
        else:
            nd = ImageDraw.Draw(base)
            pts = [(cx + math.cos(math.pi / 8 + k * math.pi / 4) * sr,
                    cy + math.sin(math.pi / 8 + k * math.pi / 4) * sr) for k in range(8)]
            nd.polygon(pts, fill=(22, 18, 32, 255))

        # Icon
        if n.kind == "CATEGORY":
            icon = bank.raw(f"gui/categories/{n.category}.png")
            if icon is not None:
                isz = max(8, int(sr * 1.15))
                paste_center(base, icon.resize((isz, isz), Image.Resampling.NEAREST), cx, cy)
            else:
                nd = ImageDraw.Draw(base)
                r1, r2 = sr * 0.55, sr * 0.22
                star = []
                for k in range(8):
                    rr = r1 if k % 2 == 0 else r2
                    a = -math.pi / 2 + k * math.pi / 4
                    star.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
                nd.polygon(star, fill=rgba(n.color, 245))
        elif n.rune is not None:
            icon = bank.raw(f"gui/runes/{n.rune.id}.png")
            if icon is not None:
                isz = max(8, int(sr * 1.22))
                paste_center(base, icon.resize((isz, isz), Image.Resampling.NEAREST), cx, cy)

        ring_col = cat_by_id[n.category].color if n.kind == "CATEGORY" else (
            RARITY_COLORS[n.rune.rarity] if (v21 or era == "tree_v020") else n.color
        )
        if n.kind == "RUNE" and not v21 and era != "tree_v020":
            ring_col = mix_rgb(n.color, RARITY_COLORS[n.rune.rarity], 0.45)
        ring = bank.tinted("gui/tree/oct_ring.png", ring_col, max(12, int(sr * 2.08)))
        if ring is not None:
            paste_center(base, ring, cx, cy)
        else:
            nd = ImageDraw.Draw(base)
            pts = [(cx + math.cos(math.pi / 8 + k * math.pi / 4) * sr,
                    cy + math.sin(math.pi / 8 + k * math.pi / 4) * sr) for k in range(8)]
            nd.line(pts + [pts[0]], fill=rgba(ring_col), width=2)

    # Category nameplates around the outer tips of each category spoke (de-overlapped per side).
    label_layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ld = ImageDraw.Draw(label_layer)
    plates = []
    for cat in active_cats:
        cnodes = [n for n in nodes if n.category == cat.id and n.kind == "RUNE"]
        if not cnodes:
            continue
        tip = max(cnodes, key=lambda n: math.hypot(n.x, n.y))
        ang = tip.angle
        tip_r = outer_world + (380.0 if v21 else 210.0)
        lx = tree_cx + math.cos(ang) * tip_r * zoom
        ly = tree_cy + math.sin(ang) * tip_r * zoom
        fname = fonts.get("serif", 30 if v21 else 32)
        fsub = fonts.get("sans", 18)
        label = cat.name.upper()
        tw = ld.textlength(label, font=fname)
        count_r = sum(1 for r in runes if r.category == cat.id)
        sub = f"{count_r} Rune{'s' if count_r != 1 else ''}" + (" · 3 Families" if v21 else "")
        sw = ld.textlength(sub, font=fsub)
        pw = max(tw, sw) + 36
        lx = max(1030.0 + pw / 2, min(W - 60.0 - pw / 2, lx))
        ly_max = 1450.0 if (era == "tree_v030" and lx + pw / 2 > 2300.0) else H - 145.0
        ly = max(195.0, min(ly_max, ly))
        rx0 = tree_cx + math.cos(ang) * (outer_world + 45.0) * zoom
        ry0 = tree_cy + math.sin(ang) * (outer_world + 45.0) * zoom
        plates.append(dict(cat=cat, label=label, sub=sub, tw=tw, sw=sw, pw=pw, lx=lx, ly=ly,
                           rx0=rx0, ry0=ry0, fname=fname, fsub=fsub,
                           side=0 if lx < tree_cx else 1))
    for side in (0, 1):
        grp = sorted([pl for pl in plates if pl["side"] == side], key=lambda pl: pl["ly"])
        min_gap = 84.0
        lo, hi = 195.0, (1450.0 if (era == "tree_v030" and side == 1) else H - 145.0)
        for k in range(1, len(grp)):
            if grp[k]["ly"] < grp[k - 1]["ly"] + min_gap:
                grp[k]["ly"] = grp[k - 1]["ly"] + min_gap
        if grp and grp[-1]["ly"] > hi:
            grp[-1]["ly"] = hi
            for k in range(len(grp) - 2, -1, -1):
                if grp[k]["ly"] > grp[k + 1]["ly"] - min_gap:
                    grp[k]["ly"] = max(lo, grp[k + 1]["ly"] - min_gap)
    for pl in plates:
        cat, lx, ly, pw = pl["cat"], pl["lx"], pl["ly"], pl["pw"]
        tw, sw = pl["tw"], pl["sw"]
        ld.line([(pl["rx0"], pl["ry0"]), (lx, ly + 2)], fill=rgba(cat.color, 110), width=1)
        chamfer_rect(ld, (int(lx - pw / 2), int(ly - 32), int(lx + pw / 2), int(ly + 40)), 5,
                     fill=(14, 12, 24, 235), outline=rgba(cat.color, 160), width=1)
        ld.text((lx - tw / 2, ly - 27), pl["label"], font=pl["fname"],
                fill=rgba(mix_rgb(cat.color, 0xFFFFFF, 0.40), 255))
        ld.text((lx - sw / 2, ly + 11), pl["sub"], font=pl["fsub"], fill=(200, 192, 218, 235))
        ld.line([(lx - tw * 0.35, ly + 7), (lx + tw * 0.35, ly + 7)], fill=rgba(cat.color, 210), width=2)
    base.alpha_composite(label_layer)

    # Era-specific constellation ornaments
    draw_era_ornaments(base, bank, fonts, era, tree_cx, tree_cy, zoom, nodes, runes, meta)

    # Left editorial column (title, version, feature bullets, category legend / rune spotlight)
    draw_editorial_column(base, bank, fonts, tag, meta, active_cats, runes, nodes)

    # Header chrome & footer strip for tree-era posters
    if era.startswith("tree_"):
        draw_menu_chrome(base, bank, fonts, tag, meta, len(runes), len(active_cats), len(nodes), tree_cx, tree_cy, zoom, nodes)
    else:
        draw_early_chrome(base, bank, fonts, tag, meta, len(runes), len(active_cats))

    if tag == "v0.3.0":
        assert len(runes) == 252 and len(nodes) == 265 and len(active_cats) == 12, (
            f"v0.3.0 poster roster mismatch: {len(runes)} runes / {len(nodes)} nodes / {len(active_cats)} cats")
    if tag in ("v0.3.1", "v0.3.2", "v0.3.3"):
        assert len(runes) == 360 and len(nodes) == 373 and len(active_cats) == 12, (
            f"{tag} poster roster mismatch: {len(runes)} runes / {len(nodes)} nodes / {len(active_cats)} cats")
    out_path.parent.mkdir(parents=True, exist_ok=True)
    base.convert("RGB").save(out_path, "PNG", optimize=True)
    print(f"Rendered {tag}: {out_path} ({out_path.stat().st_size / 1024:.0f} KiB, "
          f"{len(runes)} runes, {len(active_cats)} categories, {len(nodes)} nodes)")


def draw_hud_chip(
    img: Image.Image, bank: SpriteBank, fonts: Fonts, x: int, y: int, w: int, h: int,
    rune_id: str, label: str, color: int, frac: float, opacity: float = 0.88,
) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    ca = int(255 * opacity)
    chamfer_rect(d, (x, y, x + w, y + h), 4, fill=(26, 22, 36, int(ca * 0.9)), outline=(106, 88, 144, ca), width=2)
    d.rectangle([x + 2, y + 3, x + 5, y + h - 3], fill=rgba(color, 255))
    icon = bank.raw(f"gui/runes/{rune_id}.png") if rune_id else None
    tx = x + 14
    if icon is not None:
        isz = h - 12
        layer.alpha_composite(icon.resize((isz, isz), Image.Resampling.NEAREST), (x + 12, y + 6))
        tx = x + 12 + isz + 10
    f = fonts.get("sans", max(16, int(h * 0.38)))
    d.text((tx, y + h * 0.18), label, font=f, fill=rgba(color, 255))
    bar_x0, bar_x1 = tx, x + w - 12
    bar_y = y + h - 12
    d.rectangle([bar_x0, bar_y, bar_x1, bar_y + 4], fill=(59, 50, 80, ca))
    d.rectangle([bar_x0, bar_y, bar_x0 + (bar_x1 - bar_x0) * max(0.0, min(1.0, frac)), bar_y + 4],
                fill=rgba(color, 255))
    img.alpha_composite(layer)


def draw_era_ornaments(
    base: Image.Image, bank: SpriteBank, fonts: Fonts, era: str,
    cx: float, cy: float, zoom: float, nodes: list[Node], runes: list[Rune], meta: dict,
) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    by_id = {n.id: n for n in nodes}

    if era == "coins":
        # Orbiting Runic Coin trade ring around the twin-rune chart
        rx, ry = 640.0, 600.0
        d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], outline=(240, 179, 90, 70), width=2)
        for k in range(24):
            a = k * (2 * math.pi / 24)
            px, py = cx + math.cos(a) * rx, cy + math.sin(a) * ry
            r = 16 if k % 3 == 0 else 9
            pts = [(px + math.cos(math.pi / 8 + j * math.pi / 4) * r,
                    py + math.sin(math.pi / 8 + j * math.pi / 4) * r) for j in range(8)]
            d.polygon(pts, fill=(64, 44, 18, 235), outline=(255, 217, 138, 245))
            if k % 3 == 0:
                d.line([(px, py - r * 0.45), (px, py + r * 0.45)], fill=(255, 217, 138, 255), width=2)
        f = fonts.get("sans", 24)
        for rid, price in [("lifesteal", "500 Coins"), ("shura", "1,500 Coins")]:
            if rid in by_id:
                n = by_id[rid]
                px, py = cx + n.x * zoom, cy + n.y * zoom
                tw = d.textlength(price, font=f)
                d.text((px - tw / 2, py + 95), price, font=f, fill=(255, 217, 138, 245))
        base.alpha_composite(layer)

    elif era == "chests":
        # Outer pentagonal fate wheel with the 5 actual chest-tier icons shipped in v0.0.3
        tiers = [
            ("worn", "Worn Chest", 0xB8A894),
            ("runic", "Runic Chest", 0x58A6FF),
            ("arcane", "Arcane Chest", 0xBC8CFF),
            ("exalted", "Exalted Chest", 0xF0B35A),
            ("mythical", "Mythical Chest", 0xF45B9A),
        ]
        rr = 630.0
        ring_pts = []
        for k in range(5):
            a = -math.pi / 2 + k * (2 * math.pi / 5)
            ring_pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
        d.line(ring_pts + [ring_pts[0]], fill=(188, 140, 255, 110), width=3)
        f = fonts.get("serif", 24)
        for (tid, name, col), (px, py) in zip(tiers, ring_pts):
            pts = [(px + math.cos(math.pi / 8 + j * math.pi / 4) * 78,
                    py + math.sin(math.pi / 8 + j * math.pi / 4) * 78) for j in range(8)]
            d.polygon(pts, fill=(22, 18, 32, 245), outline=rgba(col, 255))
            icon = bank.raw(f"gui/chests/{tid}.png")
            if icon is not None:
                layer.alpha_composite(icon.resize((96, 96), Image.Resampling.NEAREST), (int(px - 48), int(py - 48)))
            tw = d.textlength(name, font=f)
            ly = py + 86 if py < H - 190 else py - 122
            d.text((px - tw / 2, ly), name, font=f, fill=rgba(mix_rgb(col, 0xFFFFFF, 0.35), 250))
        base.alpha_composite(layer)

    elif era == "tomes":
        # Sealed Rune tomes drifting along an outer discovery orbit + v0.1.1 Aegis/Bloodrush HUD chips
        tome = bank.raw("item/sealed_rune.png")
        for k in range(8):
            a = k * (2 * math.pi / 8) + 0.42
            px, py = cx + math.cos(a) * 725, cy + math.sin(a) * 615
            d.line([(cx + math.cos(a) * 540, cy + math.sin(a) * 445), (px, py)], fill=(120, 198, 232, 55), width=1)
            if tome is not None:
                timg = tome.resize((72, 72), Image.Resampling.NEAREST)
                # Subtle enchant glint halo
                d.ellipse([px - 42, py - 42, px + 42, py + 42], outline=(120, 198, 232, 90), width=2)
                layer.alpha_composite(timg, (int(px - 36), int(py - 36)))
        base.alpha_composite(layer)
        draw_hud_chip(base, bank, fonts, W - 490, H - 330, 260, 64, "bloodrush", "6.0s", 0xFF5A36, 0.60)
        draw_hud_chip(base, bank, fonts, W - 490, H - 250, 260, 64, "aegis", "Ready", 0x7CF79B, 1.0)

    elif era == "tree_v030":
        hx, hy = 2352, 1608
        chamfer_rect(d, (hx - 14, hy - 36, W - 60, H - 78), 6,
                     fill=(14, 12, 24, 242), outline=(255, 138, 92, 110), width=1)
        f = fonts.get("sans", 18)
        d.text((hx, hy - 28), "ASCENDANT HUD · RELIC RIMS · TEMPO ×3/5 · PROC PULSES", font=f,
               fill=(235, 226, 240, 240))
        chamfer_rect(d, (hx, hy + 72, hx + 746, hy + 108), 6,
                     fill=(20, 28, 34, 235), outline=(126, 232, 250, 200), width=1)
        d.polygon([(hx + 18, hy + 90), (hx + 26, hy + 82), (hx + 34, hy + 90), (hx + 26, hy + 98)],
                  fill=(126, 232, 250, 255))
        d.text((hx + 46, hy + 80), "285 Resonance    ·    12,450 Runic Coins    ·    Loadout Sets 1–3",
               font=fonts.get("sans", 18), fill=(206, 244, 252, 245))
        base.alpha_composite(layer)
        draw_hud_chip(base, bank, fonts, hx, hy, 242, 60, "tempo", "3.2s · ×3/5", 0xB6A6FF, 0.53)
        draw_hud_chip(base, bank, fonts, hx + 252, hy, 242, 60, "aegis_6", "14.0s", 0xFF8A5C, 0.72)
        draw_hud_chip(base, bank, fonts, hx + 504, hy, 242, 60, "berserker", "Rage", 0xFF6B4A, 1.0)
        return

    elif era == "tree_v023":
        # v0.2.3 signature: bottom-right Glass HUD preview dock (horizontal flow, low opacity over live world)
        hx, hy = 2290, 1552
        f = fonts.get("sans", 19)
        d.text((hx, hy - 28), "GLASS HUD PRESET · 28% OPACITY · HORIZONTAL FLOW", font=f,
               fill=(220, 214, 240, 235))
        base.alpha_composite(layer)
        draw_hud_chip(base, bank, fonts, hx, hy, 250, 62, "bloodrush", "6.4s", 0xFF5A36, 0.64, opacity=0.28)
        draw_hud_chip(base, bank, fonts, hx + 262, hy, 250, 62, "aegis", "Ready", 0x7CF79B, 1.0, opacity=0.28)
        draw_hud_chip(base, bank, fonts, hx + 524, hy, 250, 62, "berserker", "Rage", 0xFF6B4A, 1.0, opacity=0.28)
        return


def draw_editorial_column(
    base: Image.Image, bank: SpriteBank, fonts: Fonts, tag: str, meta: dict,
    active_cats: list[Category], runes: list[Rune], nodes: list[Node],
) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    x0 = 96.0
    y = 188.0 if not meta["era"].startswith("tree_") else 178.0

    # Version pill
    pill_w = 168
    chamfer_rect(d, (int(x0), int(y), int(x0 + pill_w), int(y + 48)), 6,
                 fill=rgba(mix_rgb(meta["accent"], 0x0F0D17, 0.72), 245), outline=rgba(meta["accent"], 255), width=2)
    fv = fonts.get("sans", 26)
    vt = tag.upper()
    vw = d.textlength(vt, font=fv)
    d.text((x0 + (pill_w - vw) / 2, y + 9), vt, font=fv, fill=rgba(mix_rgb(meta["accent"], 0xFFFFFF, 0.45), 255))
    fp = fonts.get("sans", 22)
    loaders = meta.get("loaders", "FORGE 1.20.1")
    proto = f"PROTOCOL {meta['protocol']}  ·  {loaders}"
    d.text((x0 + pill_w + 22, y + 12), proto, font=fp, fill=(189, 179, 207, 235))

    y += 78
    ftitle = fonts.get("serif", 62 if len(meta["title"]) < 26 else 52)
    # Word-wrap title onto up to 2 lines at max width 860px
    words = meta["title"].split()
    lines: list[str] = []
    cur = ""
    for w in words:
        test = f"{cur} {w}".strip()
        if d.textlength(test, font=ftitle) > 850 and cur:
            lines.append(cur)
            cur = w
        else:
            cur = test
    if cur:
        lines.append(cur)
    for ln in lines:
        d.text((x0, y), ln, font=ftitle, fill=(246, 242, 255, 255))
        y += 72
    y += 6
    ftag = fonts.get("sans", 27)
    # Wrap tagline if long
    tw_words = meta["tagline"].split()
    tcur = ""
    for w in tw_words:
        test = f"{tcur} {w}".strip()
        if d.textlength(test, font=ftag) > 830 and tcur:
            d.text((x0, y), tcur, font=ftag, fill=rgba(mix_rgb(meta["accent"], 0xFFFFFF, 0.35), 245))
            y += 36
            tcur = w
        else:
            tcur = test
    d.text((x0, y), tcur, font=ftag, fill=rgba(mix_rgb(meta["accent"], 0xFFFFFF, 0.35), 245))
    y += 54

    d.line([(x0, y), (x0 + 860, y)], fill=rgba(meta["accent"], 120), width=1)
    y += 30

    # Feature bullets
    fb = fonts.get("sans", 25)
    for b in meta["bullets"]:
        d.polygon([(x0 + 5, y + 10), (x0 + 13, y + 18), (x0 + 5, y + 26), (x0 - 3, y + 18)],
                  fill=rgba(meta["accent"], 255))
        words = b.split()
        cur = ""
        for w in words:
            test = f"{cur} {w}".strip()
            if d.textlength(test, font=fb) > 820 and cur:
                d.text((x0 + 28, y), cur, font=fb, fill=(218, 211, 232, 245))
                y += 34
                cur = w
            else:
                cur = test
        d.text((x0 + 28, y), cur, font=fb, fill=(218, 211, 232, 245))
        y += 48

    # Category legend / roster cards
    y = y + 34
    v21 = meta["era"] in MODERN_TREE_ERAS
    dense_cats = v21 and len(active_cats) > 8
    if v21:
        fhead = fonts.get("serif", 26)
        cat_heading = {8: "THE EIGHT CATEGORIES", 12: "THE TWELVE CATEGORIES"}.get(
            len(active_cats), f"THE {len(active_cats)} CATEGORIES")
        d.text((x0, y), cat_heading, font=fhead, fill=(239, 234, 247, 245))
        y += 44 if dense_cats else 48
        fc = fonts.get("sans", 23 if dense_cats else 25)
        fs = fonts.get("sans", 17 if dense_cats else 19)
        card_h = 76 if dense_cats else 92
        row_step = 84 if dense_cats else 108
        for i, cat in enumerate(active_cats):
            col_i, row_i = i % 2, i // 2
            bx = x0 + col_i * 430
            by = y + row_i * row_step
            chamfer_rect(d, (int(bx), int(by), int(bx + 408), int(by + card_h)), 6,
                         fill=(24, 20, 36, 210 if meta["era"] != "tree_v023" else 150),
                         outline=rgba(cat.color, 140), width=1)
            d.rectangle([bx + 1, by + 10, bx + 4, by + card_h - 10], fill=rgba(cat.color, 255))
            icon = bank.raw(f"gui/categories/{cat.id}.png")
            if icon is not None:
                isz = 46 if dense_cats else 56
                layer.alpha_composite(icon.resize((isz, isz), Image.Resampling.NEAREST),
                                      (int(bx + 18), int(by + (card_h - isz) // 2)))
            d.text((bx + 78 if dense_cats else bx + 90, by + (10 if dense_cats else 14)), cat.name,
                   font=fc, fill=rgba(mix_rgb(cat.color, 0xFFFFFF, 0.35), 255))
            fams = sorted({r.family for r in runes if r.category == cat.id})
            fam_txt = " · ".join(f.capitalize() for f in fams)
            if dense_cats or d.textlength(fam_txt, font=fs) > 300:
                n_r = sum(1 for r in runes if r.category == cat.id)
                fam_txt = f"{len(fams)} families · {n_r} runes"
            d.text((bx + 78 if dense_cats else bx + 90, by + (44 if dense_cats else 50)),
                   fam_txt, font=fs, fill=(170, 162, 190, 235))
    else:
        fhead = fonts.get("serif", 26)
        d.text((x0, y), "RUNE ROSTER" if len(runes) <= 6 else "RUNES", font=fhead, fill=(239, 234, 247, 245))
        y += 48
        fc = fonts.get("sans", 25)
        fs = fonts.get("sans", 19)
        for i, r in enumerate(runes):
            col_i, row_i = i % 2, i // 2
            bx = x0 + col_i * 430
            by = y + row_i * 112
            chamfer_rect(d, (int(bx), int(by), int(bx + 408), int(by + 96)), 6,
                         fill=(24, 20, 36, 225), outline=rgba(r.color, 140), width=1)
            icon = bank.raw(f"gui/runes/{r.id}.png")
            if icon is not None:
                layer.alpha_composite(icon.resize((64, 64), Image.Resampling.NEAREST), (int(bx + 14), int(by + 16)))
            d.text((bx + 92, by + 16), r.name, font=fc, fill=(244, 240, 252, 255))
            cat_name = next(c.name for c in active_cats if c.id == r.category)
            sub = f"{RARITY_NAMES[r.rarity]} · {cat_name}"
            d.text((bx + 92, by + 52), sub, font=fs, fill=rgba(RARITY_COLORS[r.rarity], 245))

    # Lower-left version-specific detail panel
    cat_rows = (len(active_cats) + 1) // 2 if v21 else min(3, (len(runes) + 1) // 2)
    grid_pitch = (84 if dense_cats else 108) if v21 else 112
    grid_end = y + cat_rows * grid_pitch + 16 if v21 else y + 3 * 112 + 18
    draw_detail_panel(layer, bank, fonts, tag, meta, x0, grid_end, v21)
    base.alpha_composite(layer)


def parse_chest_odds(tag: str) -> list[dict]:
    out = []
    for tid in ("worn", "runic", "arcane", "exalted", "mythical", "relic", "transcendent"):
        try:
            data = json.loads(git_show(tag, f"src/main/resources/data/skylla/skylla/chests/{tid}.json"))
        except Exception:
            continue
        rune_w = sum(data.get("runes", {}).values())
        coin_w = sum(data.get("cashback_weights", {}).values())
        tot = rune_w + coin_w
        out.append({
            "id": tid,
            "name": tid.capitalize(),
            "price": int(data.get("price", 0)),
            "color": int(str(data.get("color", "#BC8CFF")).lstrip("#"), 16),
            "rune_pct": round(100.0 * rune_w / tot) if tot else 0,
            "coin_pct": round(100.0 * coin_w / tot) if tot else 0,
            "cashback": int(data.get("duplicate_cashback_percent", 50)),
        })
    return out


def draw_detail_panel(
    layer: Image.Image, bank: SpriteBank, fonts: Fonts, tag: str, meta: dict,
    x0: float, y: float, v21: bool,
) -> None:
    d = ImageDraw.Draw(layer)
    panel_a = 150 if meta["era"] == "tree_v023" else 218
    fhead = fonts.get("serif", 24)
    fbody = fonts.get("sans", 22)
    fsmall = fonts.get("sans", 19)

    if v21:
        # Tier I-V (v0.2.x), I-VII (v0.3.0), or I-X (v0.3.1) rarity key
        max_tier = 10 if meta["era"] == "tree_v031" else (7 if meta["era"] == "tree_v030" else 5)
        gap_t = 4 if max_tier > 7 else (6 if max_tier > 5 else 13)
        chip_w = (838 - 44 - (max_tier - 1) * gap_t) / max_tier
        ftier = fonts.get("sans", 19)
        froman = fonts.get("serif", 15)
        # 10 chips leave ~75px each, so the rarity word needs to step down to stay inside its chip.
        fname_t = fonts.get("sans", 10 if max_tier > 7 else 13)
        chamfer_rect(d, (int(x0), int(y), int(x0 + 838), int(y + 118)), 6,
                     fill=(22, 18, 34, panel_a), outline=(106, 88, 144, 170), width=1)
        d.text((x0 + 22, y + 14), "LINEAGE TIERS & RARITY", font=fhead, fill=(239, 234, 247, 250))
        for lvl in range(1, max_tier + 1):
            bx = x0 + 22 + (lvl - 1) * (chip_w + gap_t)
            by = y + 56
            col = RARITY_COLORS[lvl]
            chamfer_rect(d, (int(bx), int(by), int(bx + chip_w), int(by + 44)), 4,
                         fill=rgba(mix_rgb(col, 0x0F0D17, 0.82), 245), outline=rgba(col, 210), width=1)
            tcol = rgba(mix_rgb(col, 0xFFFFFF, 0.25), 255)
            if max_tier > 5:
                rom, nam = RARITY_ROMAN[lvl], RARITY_NAMES[lvl]
                rw = d.textlength(rom, font=froman)
                nw = d.textlength(nam, font=fname_t)
                d.text((bx + (chip_w - rw) / 2, by + 3), rom, font=froman, fill=tcol)
                d.text((bx + (chip_w - nw) / 2, by + 23), nam, font=fname_t, fill=tcol)
            else:
                d.text((bx + 12, by + 10), f"{RARITY_ROMAN[lvl]} · {RARITY_NAMES[lvl]}", font=ftier, fill=tcol)
        y += 136

    cards = {
        "v0.0.1": ("FIRST AWAKENING · MILESTONES 1–3", [
            "Lifesteal — 0.5% HP restored per hit vs living foes",
            "Shura — 2% on-kill full heal; undead & allies excluded",
            "Earn via Monsters Hunted (0.5%) or Free the End (2%)",
            "Survives death, dimension travel & full server restarts",
        ]),
        "v0.0.2": ("RUNIC EXCHANGE · MILESTONE 4", [
            "Data-driven sell prices for vanilla & modded loot",
            "Atomic C2S validation: item count, balance & overflow",
            "Persistent per-player Runic Coin wallet (SavedData)",
            "Store: Lifesteal 500c · Shura 1,500c · owned-run lockout",
        ]),
        "v0.0.3": ("CHEST DATAPACK ODDS · MILESTONE 5", []),
        "v0.1.0": ("COMBAT & PERSISTENCE HARDENING · M7", [
            "Stoneguard −10% DR & Aegis 50% heavy-hit ward (20s CD)",
            "Execution +25% below 30% HP · Bloodrush Speed/Strength",
            "2-player PvP: no self, tamed-pet or cross-owner exploits",
            "Cross-restart, death & simultaneous-logout audit clean",
        ]),
        "v0.1.1": ("SEALED TOMES & LIVE ABILITY HUD", [
            "Sealed Rune item injected into 20 vanilla loot tables",
            "Right-click deciphering with spoiler-safe Codex search",
            "Live Bloodrush timer & Aegis readiness above hotbar",
            "Ally, Armor-Stand & indirect-kill farming fully blocked",
        ]),
        "v0.2.0": ("ASTRAL ENGINE & UNIFIED INSPECTOR", [
            "Nexus + 4 category sigil hubs + 6 rune keystones",
            "Trimmed quadratic edges, star knots & energy flow motes",
            "Live minimap viewport & fuzzy spotlight search",
            "Client prefs saved to config/skylla-client.toml",
        ]),
        "v0.2.1": ("PROTOCOL 7 · 24 FAMILIES · ONE ACTIVE PER FAMILY", [
            "Upgrading a tier supersedes lower levels automatically",
            "Equal/higher owned: 35% salvage or 50% chest cashback",
            "Legacy v0.2.0 runes auto-upgrade to matching new tiers",
            "New Storm, Venom, Gale & Astral mechanics wired end-to-end",
        ]),
        "v0.2.2": ("ABYSSAL RENDERER & ECONOMY AUDIT", [
            "134-icon runes_atlas.png — single bind for every icon",
            "Fixed-dt 120 Hz springs: identical at 30 / 144 / 240 FPS",
            "Mythical-V coronae, nebula veils & comet edge trails",
            "35% salvage + 50% duplicate cashback verified atomic",
        ]),
        "v0.2.3": ("GLASS SETTINGS & I18N · 65/65 GAMETESTS", [
            "Tabbed Settings popover: HUD, Glass, Camera & Motion",
            "Glass vs Cozy presets + draggable live HUD preview",
            "0–100% HUD opacity & 35–100% glass panel opacity",
            "ClientLang runtime locale switching (en_us + template)",
        ]),
        "v0.2.4": ("ZERO-FREEZE HOTFIX · 67/67 GAMETESTS", [
            "SkillTreeGraphCache: build & relax the 129-node DAG once",
            "ReadCache replaces per-primitive NightConfig lookups",
            "COLOR_WRITE on all 2D render types + off-screen glow cull",
            "250 ms coalesced preference saves; protocol 7 / schema 2",
        ]),
        "v0.2.5": ("SCISSOR & GL STATE HOTFIX · 68/68 GAMETESTS", [
            "Balanced push/pop: canvas -> minimap never leaks scissor",
            "ScissorMath: 4-corner affine AABB + window clamp",
            "finally-unwind on Screen & throttled HUD error guard",
            "Includes v0.2.4 caches & depth fix · protocol 7 / schema 2",
        ]),
        "v0.3.5": ("FABRIC PARITY · 75/75 GAMETESTS", [
            "/skylla exists on Fabric: one tree, two registrations",
            "Config applies Forge's [section] tables, not just flat keys",
            "Two discovery defaults were fractions, not percentages",
            "Salvage overflowed long at extreme prices; now floorPercent",
            "Parity checker fails CI on any drift between the two",
        ]),
        "v0.3.4": ("THIRD LOADER · FORGE + NEOFORGE + FABRIC", [
            "Fabric jar: real port, 73/73 of the shared gameplay suite on a Fabric server",
            "Fabric registers item, config, network, datapacks, profile storage, HUD",
            "Damage mutation is deferred one tick on Fabric — the one behavioural difference",
            "Shipped bugs fixed: empty sell datapack wiped prices; Fabric config drift",
        ]),
        "v0.3.3": ("SECOND FORGE · 85/85 GAMETESTS ×3", [
            "Forge [47,) built on 47.4.29; NeoForge [47.1,47.2) built on 47.1.106",
            "Checks: 85/85 on Forge 47.4.29, 85/85 on Forge 47.0.0, 85/85 on NeoForge 47.1.106",
            "Identical sources, one -Ploader switch, two audited jars",
            "Protocol stays 9 — no wire change from 0.3.2",
        ]),
        "v0.3.2": ("WHOLE-LINE FORGE · 85/85 GAMETESTS ×2", [
            "forge_version_range [47,) — 1.20.1 builds 47.0.0 → 47.4.29 all load",
            "Built & tested on 47.4.29, then rebuilt & server-tested on 47.0.0",
            "No gameplay, protocol, data, or config changes from 0.3.1",
            "Static guard fails the build if the supported range is narrowed",
        ]),
        "v0.3.1": ("TENFOLD ASCENSION · 85/85 GAMETESTS", [
            "360 runes · 36 families × I–X · VIII Ascendant / IX Sovereign / X Eternal",
            "X averages +82% power over VII with −12–29% cooldowns",
            "Five-step Ascension V→X · 40/120/450/1500/5000 Resonance",
            "373 nodes · VIII+/IX+ tier lens · protocol 9 / schema 3",
        ]),
        "v0.3.0": ("CONSTELLATION ASCENSION · 84/84 GAMETESTS", [
            "252 runes · 36 families × I–VII · 121 legacy icons untouched",
            "V→VI & VI→VII server-atomic Ascension + keystone Resonance",
            "Relic Cache (3,200c) & Transcendent Vault (7,500c) join Chests",
            "3 intent-only loadout presets · /skylla · protocol 8 / schema 3",
        ]),
    }
    heading, lines = cards.get(tag, ("RELEASE HIGHLIGHTS", meta["bullets"]))
    if tag == "v0.0.3":
        rows = parse_chest_odds(tag)
        ph = 104 + len(rows) * 44 + 44
        chamfer_rect(d, (int(x0), int(y), int(x0 + 838), int(y + ph)), 6,
                     fill=(22, 18, 34, panel_a), outline=(106, 88, 144, 170), width=1)
        d.text((x0 + 22, y + 16), heading, font=fhead, fill=(239, 234, 247, 250))
        d.text((x0 + 66, y + 56), "TIER", font=fsmall, fill=(170, 162, 190, 235))
        for col_x, col_t in [(280, "PRICE"), (430, "RUNE"), (565, "COINS"), (700, "DUP. BACK")]:
            d.text((x0 + col_x, y + 56), col_t, font=fsmall, fill=(170, 162, 190, 235))
        d.line([(x0 + 18, y + 82), (x0 + 820, y + 82)], fill=(106, 88, 144, 110), width=1)
        ry = y + 92
        for r in rows:
            icon = bank.raw(f"gui/chests/{r['id']}.png")
            if icon is not None:
                layer.alpha_composite(icon.resize((36, 36), Image.Resampling.NEAREST), (int(x0 + 18), int(ry - 4)))
            d.text((x0 + 66, ry + 2), r["name"], font=fbody, fill=rgba(mix_rgb(r["color"], 0xFFFFFF, 0.3), 255))
            d.text((x0 + 280, ry + 2), f"{r['price']:,}c", font=fbody, fill=(255, 217, 138, 255))
            d.text((x0 + 430, ry + 2), f"{r['rune_pct']}%", font=fbody,
                   fill=(124, 247, 155, 255) if r["rune_pct"] == 100 else (239, 234, 247, 245))
            d.text((x0 + 565, ry + 2), f"{r['coin_pct']}%", font=fbody, fill=(189, 179, 207, 245))
            d.text((x0 + 712, ry + 2), f"{r['cashback']}%", font=fbody, fill=(189, 179, 207, 245))
            ry += 44
        d.text((x0 + 22, ry + 8), "Exact odds loaded from data/skylla/skylla/chests/*.json", font=fsmall,
               fill=(150, 142, 172, 230))
        return

    ph = 72 + len(lines) * 34 + 16
    if y + ph > H - 100:
        y = H - 100 - ph
    chamfer_rect(d, (int(x0), int(y), int(x0 + 838), int(y + ph)), 6,
                 fill=(22, 18, 34, panel_a), outline=(106, 88, 144, 170), width=1)
    d.text((x0 + 22, y + 16), heading, font=fhead, fill=rgba(mix_rgb(meta["accent"], 0xFFFFFF, 0.4), 255))
    ly = y + 60
    for ln in lines:
        if d.textlength(ln, font=fbody) > 838 - 42 - 22:
            raise SystemExit(
                f"poster for {tag}: footer line is wider than the panel, it will overrun the border: {ln!r}")
        d.polygon([(x0 + 26, ly + 9), (x0 + 31, ly + 14), (x0 + 26, ly + 19), (x0 + 21, ly + 14)],
                  fill=rgba(meta["accent"], 230))
        d.text((x0 + 42, ly), ln, font=fbody, fill=(214, 207, 230, 245))
        ly += 34


def draw_menu_chrome(
    base: Image.Image, bank: SpriteBank, fonts: Fonts, tag: str, meta: dict,
    rune_count: int, cat_count: int, node_count: int, cx: float, cy: float, zoom: float, nodes: list[Node],
) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    # Top window header bar (inside 35..W-35, y 31..128)
    # Astral diamond crest + SKYLLA wordmark
    x, y = 68, 62
    d.line([(x + 12, y - 14), (x + 12, y + 14)], fill=rgba(meta["accent"]), width=3)
    d.line([(x - 2, y), (x + 26, y)], fill=rgba(meta["accent"]), width=3)
    d.rectangle([x + 8, y - 4, x + 16, y + 4], fill=(239, 234, 247, 255))
    fbrand = fonts.get("serif", 38)
    draw_text_tracked(d, (x + 40, y - 22), "SKYLLA", fbrand, (246, 242, 255, 255), tracking=4)

    # Nav tabs
    tabs = [("Collection", meta["accent"]), ("Store", 0xF0B35A), ("Chests", 0xF45B9A), ("Sell", 0x7CF79B)]
    ft = fonts.get("sans", 24)
    tx = 380
    for i, (name, col) in enumerate(tabs):
        sel = i == 0
        chamfer_rect(d, (tx, 54, tx + 170, 104), 5,
                     fill=(56, 44, 82, 220) if sel else (29, 25, 40, 190),
                     outline=rgba(col, 230 if sel else 70), width=2 if sel else 1)
        tw = d.textlength(name, font=ft)
        d.text((tx + (170 - tw) / 2, 64), name, font=ft, fill=(246, 242, 255, 255) if sel else (189, 179, 207, 235))
        tx += 182

    # Right header pills: Runic Coins + Active count + ⚙
    fp = fonts.get("sans", 24)
    px = W - 790
    if tag == "v0.3.0":
        rx = px - 240
        chamfer_rect(d, (rx, 52, rx + 224, 104), 6, fill=(22, 32, 40, 235), outline=(126, 232, 250, 215), width=2)
        d.polygon([(rx + 26, 78), (rx + 36, 68), (rx + 46, 78), (rx + 36, 88)], fill=(126, 232, 250, 255))
        d.text((rx + 54, 65), "285 Resonance", font=fonts.get("sans", 21), fill=(198, 242, 252, 255))
    chamfer_rect(d, (px, 52, px + 240, 104), 6, fill=(33, 26, 43, 230), outline=(240, 179, 90, 220), width=2)
    # Gold octagon coin pip
    pts = [(px + 28 + math.cos(math.pi / 8 + j * math.pi / 4) * 11,
            78 + math.sin(math.pi / 8 + j * math.pi / 4) * 11) for j in range(8)]
    d.polygon(pts, fill=(240, 179, 90, 255))
    d.text((px + 50, 64), "12,450 Coins", font=fp, fill=(255, 217, 138, 255))

    ax = px + 256
    chamfer_rect(d, (ax, 52, ax + 270, 104), 6, fill=(26, 32, 36, 230), outline=(124, 247, 155, 190), width=2)
    d.text((ax + 18, 64), f"{min(6, rune_count)} Active Runes", font=fp, fill=(124, 247, 155, 255))

    for bx, glyph in [(W - 235, "gear"), (W - 165, "L"), (W - 95, "×")]:
        active_btn = glyph == "gear" and tag in ("v0.2.3", "v0.2.4", "v0.2.5", "v0.3.0")
        chamfer_rect(d, (bx, 52, bx + 52, 104), 5,
                     fill=(52, 40, 76, 235) if active_btn else (29, 25, 40, 230),
                     outline=rgba(meta["accent"] if active_btn else 0x6A5890, 230), width=2)
        if glyph == "gear":
            gx, gy = bx + 26, 78
            gcol = rgba(meta["accent"] if active_btn else 0xEFEAF7, 255)
            d.ellipse([gx - 9, gy - 9, gx + 9, gy + 9], outline=gcol, width=3)
            for k in range(8):
                a = k * math.pi / 4
                d.line([(gx + math.cos(a) * 10, gy + math.sin(a) * 10),
                        (gx + math.cos(a) * 15, gy + math.sin(a) * 15)], fill=gcol, width=3)
        else:
            fg = fonts.get("sans", 26)
            gw = d.textlength(glyph, font=fg)
            d.text((bx + (52 - gw) / 2, 63), glyph, font=fg, fill=(239, 234, 247, 255))

    # Footer strip
    d.line([(35, H - 66), (W - 35, H - 66)], fill=(106, 88, 144, 140), width=1)
    ff = fonts.get("sans", 21)
    stats = f"{rune_count} RUNES   ·   {cat_count} CATEGORIES   ·   {node_count} NODES"
    d.text((68, H - 50), stats, font=ff, fill=rgba(mix_rgb(meta["accent"], 0xFFFFFF, 0.35), 245))
    hints = ("Drag: pan  ·  Wheel: zoom  ·  F: fit  ·  /: search  ·  All/V+/VI+/VII: tier lens  ·  P: loadouts"
             if tag == "v0.3.0" else "Drag: pan   ·   Wheel: zoom   ·   WASD: navigate   ·   /: search")
    hw = d.textlength(hints, font=ff)
    d.text((W - 68 - hw, H - 50), hints, font=ff, fill=(170, 162, 190, 225))

    # v0.2.0 minimap in bottom-right of canvas (v0.2.3 uses that space for Glass HUD chips instead)
    if tag == "v0.2.0":
        mx0, my0, mw, mh = W - 420, H - 370, 340, 250
        chamfer_rect(d, (mx0, my0, mx0 + mw, my0 + mh), 6, fill=(12, 10, 20, 235), outline=(106, 88, 144, 240), width=2)
        mcx, mcy = mx0 + mw / 2, my0 + mh / 2 + 8
        mzoom = 95.0 / max(math.hypot(n.x, n.y) for n in nodes)
        for n in nodes:
            px, py = mcx + n.x * mzoom, mcy + n.y * mzoom
            r = 4 if n.kind != "NEXUS" else 6
            d.ellipse([px - r, py - r, px + r, py + r], fill=rgba(n.color, 240))
        d.rectangle([mcx - 42, mcy - 32, mcx + 42, mcy + 32], outline=(239, 234, 247, 180), width=1)
        fm = fonts.get("sans", 17)
        d.text((mx0 + 12, my0 + 8), "MINIMAP", font=fm, fill=(189, 179, 207, 235))

    base.alpha_composite(layer)


def draw_early_chrome(
    base: Image.Image, bank: SpriteBank, fonts: Fonts, tag: str, meta: dict, rune_count: int, cat_count: int,
) -> None:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    chamfer_rect(d, (28, 26, W - 28, H - 26), 14, fill=None, outline=rgba(meta["accent"], 150), width=2)
    chamfer_rect(d, (36, 34, W - 36, H - 34), 10, fill=None, outline=(255, 255, 255, 28), width=1)
    # Top-right wordmark
    fb = fonts.get("serif", 34)
    fs = fonts.get("sans", 20)
    tw = d.textlength("SKYLLA", font=fb) + 5 * 4
    draw_text_tracked(d, (W - 92 - tw, 66), "SKYLLA", fb, (239, 234, 247, 235), tracking=4)
    sub = "RUNE CODEX · PRE-CONSTELLATION ERA"
    sw = d.textlength(sub, font=fs)
    d.text((W - 92 - sw, 110), sub, font=fs, fill=(189, 179, 207, 210))

    # Bottom stat bar
    d.line([(68, H - 92), (W - 68, H - 92)], fill=rgba(meta["accent"], 90), width=1)
    ff = fonts.get("sans", 22)
    stats = f"{rune_count} RUNES   ·   {cat_count} CATEGORIES   ·   MINECRAFT 1.20.1 FORGE   ·   {tag.upper()}"
    d.text((92, H - 70), stats, font=ff, fill=rgba(mix_rgb(meta["accent"], 0xFFFFFF, 0.35), 245))
    motto = "Discover. Collect. Empower. Transcend."
    mw = d.textlength(motto, font=ff)
    d.text((W - 92 - mw, H - 70), motto, font=ff, fill=(189, 179, 207, 225))
    base.alpha_composite(layer)


# ------------------------------------------------------------------------------------- poster publishing

def publish_posters(out_dir: pathlib.Path, tags: list[str]) -> None:
    import shutil

    for tag in tags:
        png = out_dir / f"skylla-{tag}-constellation.png"
        if not png.is_file():
            raise FileNotFoundError(png)
        dest = ROOT / "docs" / "art" / "posters" / f"{tag}.png"
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(png, dest)
    cmd = [sys.executable, str(ROOT / "tools" / "sync_release_art.py"), "--tags", *tags, "--verify"]
    subprocess.run(cmd, cwd=ROOT, check=True)


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--out", default="out/release-art", help="Output directory for rendered PNG posters")
    ap.add_argument("--tags", nargs="*", default=list(RELEASES.keys()), help="Subset of tags to render")
    ap.add_argument("--upload", action="store_true",
                    help="Copy the rendered posters into docs/art/posters/ (nothing is uploaded to GitHub)")
    ap.add_argument("--skip-render", action="store_true", help="Reuse existing PNGs in --out (with --upload)")
    args = ap.parse_args()

    out_dir = (ROOT / args.out).resolve()
    if not args.skip_render:
        with tempfile.TemporaryDirectory(prefix="skylla_tex_") as tmp:
            cache = pathlib.Path(os.environ.get("SKYLLA_TEX_CACHE", tmp))
            for tag in args.tags:
                if tag not in RELEASES:
                    print(f"Unknown tag {tag}; add its metadata to RELEASES first.", file=sys.stderr)
                    return 1
                tex_root = tag_texture_root(tag, cache)
                render_poster(tag, RELEASES[tag], tex_root, out_dir / f"skylla-{tag}-constellation.png")

    if args.upload:
        publish_posters(out_dir, args.tags)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
