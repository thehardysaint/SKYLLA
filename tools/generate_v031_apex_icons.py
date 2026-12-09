"""Generates the v0.3.1 apex rune icons: VIII Ascendant, IX Sovereign, and X Eternal (36 families x 3).

Builds directly on the v0.3.0 generator so every existing icon stays byte-identical:

* Levels I-VII are produced by `generate_v021_icons.py` exactly as shipped in v0.3.0.
* VIII-X reuse each family's existing 22x22 glyph and medallion, then stamp an Apex-specific rim, extra
  bezel pips, a second prong ring, a crown star, and tier-unique halo hardware.

Tier identity:
  VIII Ascendant : sun-gold bezel + 8 pips + double prong ring + crown sunburst + gold motes
  IX  Sovereign : regal-violet bezel + 9 pips + interlocked clamps + twin crown gems + violet orbit
  X   Eternal   : jade-nova bezel + 10 pips + full prism cage + four-point eternal star + orbiting halo

Run with Pillow installed (from the tools/ directory):
    python generate_v031_apex_icons.py
"""
from __future__ import annotations

import math
import pathlib
import sys

from PIL import Image

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import generate_rune_icons as base  # noqa: E402
import generate_v021_icons as v030  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "src/main/resources/assets/skylla/textures/gui/runes"
SIZE = v030.SIZE

# Rim palettes for the three apex tiers (same key structure as v030.TIER_RIMS).
APEX_RIMS = {
    8: dict(
        stone_dark="#332A14", stone_mid="#5A481F", stone_light="#8F7530", stone_shadow="#1E180B",
        inner="#1E1A0F", inner_glow="#33290F", tick_color="#FFC94D", pip="#FFC94D", pip_hi="#FFF3C4",
    ),
    9: dict(
        stone_dark="#2B1B3A", stone_mid="#472A5E", stone_light="#6E4592", stone_shadow="#190F22",
        inner="#1B1226", inner_glow="#2C1A40", tick_color="#C77DFF", pip="#C77DFF", pip_hi="#F3E0FF",
    ),
    10: dict(
        stone_dark="#12332B", stone_mid="#1C5548", stone_light="#2C8571", stone_shadow="#0A201B",
        inner="#0D221D", inner_glow="#12352C", tick_color="#7DFFD4", pip="#7DFFD4", pip_hi="#DAFFF5",
    ),
}

APEX_HALO = {8: "#FFE9A8", 9: "#E4C2FF", 10: "#B9FFEE"}


def _ring(px, cx: float, cy: float, radius: float, colour) -> None:
    """Bresenham-ish 8-way symmetric ring so apex halos stay pixel-crisp at 32x32."""
    steps = max(24, int(radius * 8))
    seen = set()
    for i in range(steps):
        rad = 2.0 * math.pi * i / steps
        x = int(round(cx + math.cos(rad) * radius))
        y = int(round(cy + math.sin(rad) * radius))
        if not (0 <= x < SIZE and 0 <= y < SIZE) or (x, y) in seen:
            continue
        seen.add((x, y))
        px[x, y] = colour


def stamp_apex_hardware(img: Image.Image, level: int, rim: dict[str, str]) -> None:
    px = img.load()
    cx = cy = 15.5
    outline = base.hex_rgba("#0D0912")
    pip = base.hex_rgba(rim["pip"])
    pip_hi = base.hex_rgba(rim["pip_hi"])
    halo = base.hex_rgba(APEX_HALO[level])

    # 8 / 9 / 10 bezel pips along the same bottom arc the legacy tiers use.
    angles = [64.0 + (52.0 * i / (level - 1)) for i in range(level)]
    for deg in angles:
        rad = math.radians(deg)
        x = int(round(cx + math.cos(rad) * 13.4))
        y = int(round(cy + math.sin(rad) * 13.4))
        for dx, dy in ((0, 0), (-1, 0), (1, 0), (0, -1), (0, 1)):
            if 0 <= x + dx < SIZE and 0 <= y + dy < SIZE:
                px[x + dx, y + dy] = outline
        px[x, y] = pip_hi
        for dx, dy in ((-1, 0), (1, 0), (0, 1)):
            if 0 <= x + dx < SIZE and 0 <= y + dy < SIZE:
                px[x + dx, y + dy] = pip

    # Double prong ring: the v0.3.0 metallic diagonal plus an outer apex prong.
    for deg in (45.0, 135.0, 225.0, 315.0):
        rad = math.radians(deg)
        for r, col in ((14.6, outline), (14.0, pip), (13.4, pip_hi), (12.6, pip)):
            x = int(round(cx + math.cos(rad) * r))
            y = int(round(cy + math.sin(rad) * r))
            if 0 <= x < SIZE and 0 <= y < SIZE:
                px[x, y] = col

    # Inner accent ring: a premium bezel line that makes VIII-X read as heavier metal than VII.
    ring_mid = base.hex_rgba(rim["mid"] if "mid" in rim else rim["stone_mid"])
    _ring(px, cx, cy, 11.6, ring_mid)
    _ring(px, cx, cy, 11.0, pip)

    # Crown gem cluster (two gems for IX, three for X).
    gems = ((15, 1), (16, 2)) if level < 10 else ((14, 1), (16, 1), (15, 2))
    for gx, gy in gems:
        px[gx, gy] = pip_hi
        if gy + 1 < SIZE:
            px[gx, gy + 1] = pip

    # Side clamps.
    for deg in (0.0, 180.0):
        rad = math.radians(deg)
        for r, col in ((13.8, pip), (12.9, pip_hi)):
            x = int(round(cx + math.cos(rad) * r))
            y = int(round(cy + math.sin(rad) * r))
            for dy in (-1, 0, 1):
                if 0 <= x < SIZE and 0 <= y + dy < SIZE:
                    px[x, y + dy] = col

    # Sunburst / orbit motes floating outside the bezel.
    motes = ((15, 0), (16, 0), (31, 15), (0, 15), (15, 31), (16, 31), (3, 3), (28, 3), (3, 28), (28, 28))
    for mx, my in motes[: 4 + level]:
        px[mx, my] = halo

    if level == 8:
        # Ascendant: a rising sun crown over the top notch.
        for x, y in ((15, 2), (16, 2), (14, 3), (17, 3), (15, 3), (16, 3)):
            px[x, y] = pip_hi
        for x, y in ((13, 4), (18, 4)):
            px[x, y] = pip
    elif level == 9:
        # Sovereign: interlocked orbital arcs above and below.
        _ring(px, cx, cy, 15.3, halo)
        for x, y in ((15, 0), (16, 0), (15, 31), (16, 31)):
            px[x, y] = pip_hi
    else:
        # Eternal: a full prism cage plus a four-point star that survives the 32x32 crop.
        _ring(px, cx, cy, 15.4, halo)
        star_hi = base.hex_rgba("#FFFFFF")
        for x, y in ((15, 0), (16, 0), (15, 1), (16, 1), (15, 30), (16, 30), (15, 31), (16, 31),
                     (0, 15), (0, 16), (1, 15), (1, 16), (30, 15), (30, 16), (31, 15), (31, 16)):
            px[x, y] = star_hi if (x + y) % 2 == 0 else halo


def render_apex_rune(glyph, level: int) -> Image.Image:
    rim = APEX_RIMS[level]
    img = base.draw_medallion(**{k: v for k, v in rim.items() if k not in ("pip", "pip_hi")})
    px = img.load()
    for gy, row in enumerate(glyph):
        for gx, col in enumerate(row):
            if col is not None:
                px[5 + gx, 5 + gy] = col
    stamp_apex_hardware(img, level, rim)
    return img


def generate() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    glyphs = v030.build_all_glyphs() if hasattr(v030, "build_all_glyphs") else None
    if glyphs is None:
        # Same composition the v0.3.0 generator uses: legacy glyphs + new + v0.3.0 families.
        glyphs = v030.extract_legacy_glyphs()
        glyphs.update(v030.build_new_glyphs())
        glyphs.update(v030.build_v030_glyphs())

    written = 0
    for family in sorted(glyphs):
        glyph = glyphs[family]
        for level in (8, 9, 10):
            icon = render_apex_rune(glyph, level)
            icon.save(OUT_DIR / f"{family}_{level}.png", optimize=True)
            written += 1
    return written


def main() -> None:
    count = generate()
    print(f"Generated {count} apex rune icons (VIII-X) in {OUT_DIR}")


if __name__ == "__main__":
    main()
