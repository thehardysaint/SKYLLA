"""Packs every SKYLLA 32x32 GUI icon (runes, categories, chests) into one gutter-padded texture atlas.

Run with Pillow installed after icon generation:
    python tools/build_icon_atlas.py

Outputs:
    src/main/resources/assets/skylla/textures/gui/runes_atlas.png    (16 columns, 36px cells, 2px gutters)
    src/main/resources/assets/skylla/textures/gui/runes_atlas.index  (slot-ordered skylla:textures/... IDs)

Why gutters: the constellation canvas scales icons to arbitrary fractional zoom with bilinear filtering.
A 2px transparent border around each 32x32 icon prevents neighboring medallions from bleeding into each
other at any zoom while collapsing 134 separate texture binds into a single batched draw call.
"""
from __future__ import annotations

import pathlib
from PIL import Image

GUI_DIR = pathlib.Path("src/main/resources/assets/skylla/textures/gui")
ATLAS_PNG = GUI_DIR / "runes_atlas.png"
ATLAS_INDEX = GUI_DIR / "runes_atlas.index"
CELL = 36
ICON = 32
PAD = (CELL - ICON) // 2
COLS = 16


def collect_icons() -> list[str]:
    rels: list[str] = []
    for folder in ("runes", "categories", "chests"):
        base = GUI_DIR / folder
        for png in sorted(base.glob("*.png"), key=lambda p: p.name):
            rels.append(f"{folder}/{png.name}")
    return rels


def main() -> None:
    icons = collect_icons()
    rows = (len(icons) + COLS - 1) // COLS
    atlas = Image.new("RGBA", (COLS * CELL, rows * CELL), (0, 0, 0, 0))
    lines: list[str] = []
    for slot, rel in enumerate(icons):
        img = Image.open(GUI_DIR / rel).convert("RGBA")
        if img.size != (ICON, ICON):
            raise ValueError(f"Expected 32x32 icon, got {img.size} for {rel}")
        col, row = slot % COLS, slot // COLS
        atlas.paste(img, (col * CELL + PAD, row * CELL + PAD))
        lines.append(f"skylla:textures/gui/{rel}")
    atlas.save(ATLAS_PNG, optimize=True)
    ATLAS_INDEX.write_text(
        f"# width={atlas.width} height={atlas.height} cell={CELL} pad={PAD} icon={ICON}\n"
        + "\n".join(lines)
        + "\n",
        encoding="utf-8",
    )
    print(f"Packed {len(icons)} icons into {atlas.width}x{atlas.height} ({rows} rows) -> {ATLAS_PNG}")


if __name__ == "__main__":
    main()
