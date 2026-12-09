"""Generates the three v0.3.1 apex chest emblems (Ascendant Reliquary, Sovereign Sanctum, Eternal Apex).

Same approach as the v0.3.0 chest recolour: take the shipped 32x32 Mythical template and remap its exact
palette roles, then stamp a tier signature so each chest is distinguishable at HUD size.

  ascendant : sun-gold metal, crown sunburst corners
  sovereign : regal-violet metal, twin crown gems
  eternal   : jade-nova metal, four-point prism star

Run with Pillow installed (from the tools/ directory):
    python generate_v031_chest_icons.py
"""
from __future__ import annotations

import pathlib

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
CHEST_DIR = ROOT / "src/main/resources/assets/skylla/textures/gui/chests"

# Mythical palette role -> (Ascendant sun-gold, Sovereign violet, Eternal jade).
ROLE_MAP = {
    (46, 24, 38, 255): ((52, 40, 16, 255), (40, 26, 56, 255), (14, 50, 42, 255)),
    (89, 30, 62, 255): ((104, 78, 26, 255), (72, 44, 96, 255), (24, 86, 72, 255)),
    (224, 83, 154, 255): ((255, 201, 77, 255), (199, 125, 255, 255), (125, 255, 212, 255)),
    (126, 62, 104, 255): ((150, 116, 44, 255), (118, 74, 150, 255), (44, 132, 112, 255)),
    (54, 18, 38, 255): ((30, 24, 10, 255), (24, 16, 34, 255), (10, 32, 27, 255)),
    (78, 38, 64, 255): ((92, 68, 24, 255), (66, 40, 88, 255), (22, 74, 62, 255)),
    (244, 91, 154, 255): ((255, 231, 168, 255), (228, 194, 255, 255), (185, 255, 238, 255)),
    (122, 45, 85, 255): ((164, 126, 48, 255), (130, 82, 164, 255), (52, 146, 124, 255)),
    (255, 194, 219, 255): ((255, 243, 196, 255), (243, 224, 255, 255), (218, 255, 245, 255)),
    (142, 36, 86, 255): ((186, 142, 52, 255), (146, 92, 180, 255), (60, 164, 140, 255)),
    (255, 227, 238, 255): ((255, 249, 224, 255), (249, 238, 255, 255), (236, 255, 250, 255)),
    (255, 240, 246, 255): ((255, 252, 236, 255), (252, 246, 255, 255), (245, 255, 252, 255)),
}

SIGNATURE = {
    "ascendant": dict(hi=(255, 249, 224, 255), mid=(255, 201, 77, 255),
                      pixels=((4, 4), (27, 4), (4, 3), (27, 3), (15, 0), (16, 0))),
    "sovereign": dict(hi=(249, 238, 255, 255), mid=(199, 125, 255, 255),
                      pixels=((15, 1), (16, 1), (15, 2), (16, 2), (4, 27), (27, 27))),
    "eternal": dict(hi=(255, 255, 255, 255), mid=(125, 255, 212, 255),
                    pixels=((15, 0), (16, 0), (15, 31), (16, 31), (0, 15), (31, 15), (0, 16), (31, 16))),
}


def _recolour(col, idx: int):
    """Maps a source pixel to the idx-th apex palette; unmapped opaque colours fall back to their own RGB."""
    roles = ROLE_MAP.get(col)
    if roles is not None:
        return roles[idx]
    return col


def main() -> None:
    template = Image.open(CHEST_DIR / "mythical.png").convert("RGBA")
    for idx, name in enumerate(("ascendant", "sovereign", "eternal")):
        out = Image.new("RGBA", template.size, (0, 0, 0, 0))
        tp, op = template.load(), out.load()
        for yy in range(template.height):
            for xx in range(template.width):
                col = tp[xx, yy]
                op[xx, yy] = _recolour(col, idx) if col[3] == 255 else col
        sig = SIGNATURE[name]
        for sx, sy in sig["pixels"]:
            op[sx, sy] = sig["hi"] if (sx + sy) % 2 == 0 else sig["mid"]
        out.save(CHEST_DIR / f"{name}.png", optimize=True)
        print(f"wrote {CHEST_DIR / f'{name}.png'}")


if __name__ == "__main__":
    main()
