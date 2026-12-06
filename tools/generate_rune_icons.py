"""Generates SKYLLA's 32x32 vanilla+ pixel-art rune icons deterministically.

Run with a Python environment that has Pillow installed:
    python tools/generate_rune_icons.py

Outputs 32x32 RGBA textures to src/main/resources/assets/skylla/textures/gui/runes/.
"""
from __future__ import annotations

import math
import pathlib
from PIL import Image

OUT_DIR = pathlib.Path("src/main/resources/assets/skylla/textures/gui/runes")
CHEST_OUT_DIR = pathlib.Path("src/main/resources/assets/skylla/textures/gui/chests")
PREVIEW_DIR = pathlib.Path.home() / ".cache" / "skylla-tools" / "icon_previews"
SIZE = 32


def hex_rgba(code: str, alpha: int = 255) -> tuple[int, int, int, int]:
    code = code.lstrip("#")
    return (int(code[0:2], 16), int(code[2:4], 16), int(code[4:6], 16), alpha)


def oct_dist(dx: float, dy: float) -> float:
    return max(abs(dx), abs(dy), (abs(dx) + abs(dy)) * math.sqrt(0.5))


def draw_medallion(
    stone_dark: str,
    stone_mid: str,
    stone_light: str,
    stone_shadow: str,
    inner: str,
    inner_glow: str,
    tick_color: str,
) -> Image.Image:
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    c_outline = hex_rgba("#100E15")
    c_dark = hex_rgba(stone_dark)
    c_mid = hex_rgba(stone_mid)
    c_light = hex_rgba(stone_light)
    c_shadow = hex_rgba(stone_shadow)
    c_inner = hex_rgba(inner)
    c_glow = hex_rgba(inner_glow)
    c_tick = hex_rgba(tick_color)

    cx = cy = (SIZE - 1) / 2.0
    for y in range(SIZE):
        for x in range(SIZE):
            dx = x - cx
            dy = y - cy
            d = oct_dist(dx, dy)
            if d > 15.2:
                continue
            if d >= 14.2:
                px[x, y] = c_outline
            elif d >= 12.4:
                if dx + dy <= -5:
                    px[x, y] = c_light
                elif dx + dy >= 5:
                    px[x, y] = c_shadow
                else:
                    px[x, y] = c_mid
            else:
                radial = math.hypot(dx, dy)
                px[x, y] = c_glow if radial < 6.5 else c_inner

            # Carved bevel edge at inner tablet boundary
            if 11.9 <= d < 12.4:
                px[x, y] = c_dark

    # Eight ancient rune notches carved into the ring at radius ~13.3
    for i in range(8):
        angle = math.radians(i * 45)
        for r in (12.8, 13.6):
            tx = int(round(cx + math.cos(angle) * r))
            ty = int(round(cy + math.sin(angle) * r))
            if i % 2 == 0:
                px[tx, ty] = c_tick
            else:
                px[tx, ty] = c_dark
    return img


def stamp_glyph(img: Image.Image, glyph_rows: list[str], palette: dict[str, str], ox: int = 5, oy: int = 5) -> None:
    if len(glyph_rows) != 22 or any(len(r) != 22 for r in glyph_rows):
        bad = [len(r) for r in glyph_rows]
        raise ValueError(f"Glyph must be 22x22, got row lengths {bad}")
    px = img.load()
    for gy, row in enumerate(glyph_rows):
        for gx, ch in enumerate(row):
            if ch == "." or ch == " ":
                continue
            px[ox + gx, oy + gy] = hex_rgba(palette[ch])


def add_mythical_star(img: Image.Image, cx: int = 15, cy: int = 2) -> None:
    """Stamps a tiny 4-point Mythical astral star at the crown notch of a medallion."""
    px = img.load()
    core = hex_rgba("#FFE3EE")
    ray = hex_rgba("#F45B9A")
    shade = hex_rgba("#8E2456")
    for dx, dy, c in (
        (0, -1, ray), (0, 0, core), (0, 1, ray),
        (-1, 0, ray), (1, 0, ray),
        (0, -2, shade), (0, 2, shade), (-2, 0, shade), (2, 0, shade),
    ):
        x, y = cx + dx, cy + dy
        if 0 <= x < SIZE and 0 <= y < SIZE:
            px[x, y] = c


def make_skylla_emblem() -> Image.Image:
    img = draw_medallion(
        stone_dark="#221C30",
        stone_mid="#382E4E",
        stone_light="#5E4F7E",
        stone_shadow="#191424",
        inner="#17131F",
        inner_glow="#261B38",
        tick_color="#7C46B8",
    )
    # Angular Nordic S-rune: crimson upper stroke flowing into violet lower stroke.
    # O=outline, R=crimson, H=rose highlight, V=violet, P=violet highlight
    glyph = [
        "......................",
        "....OOOOOOOOOOOOO.....",
        "...ORRRRRRRRRRRRHO....",
        "..ORHHHHHHHHHRRROO....",
        "..ORHOOOOOOOOOOO......",
        "..ORHRO.............",
        "..ORHRO.............",
        "...ORHROOOOOOOOOO.....",
        "....ORRRRRRRRRRVO.....",
        ".....OOOOOOOOOVPVO....",
        "............OVPVO.....",
        "............OVPVO.....",
        "..OOOOOOOOOOOVPVO.....",
        "..OVVVVVVVVVVVPPVO....",
        "...OVPPPPPPPPVVVO.....",
        "....OOOOOOOOOOOO......",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ]
    # Normalize all rows to 22 chars
    fixed = [row[:22].ljust(22, ".") for row in glyph]
    stamp_glyph(img, fixed, {
        "O": "#120C1A",
        "R": "#C23248",
        "H": "#FF8E9B",
        "V": "#7C3ED0",
        "P": "#C69CFF",
    })
    add_mythical_star(img)
    return img


def make_lifesteal() -> Image.Image:
    img = draw_medallion(
        stone_dark="#24212E",
        stone_mid="#393446",
        stone_light="#585168",
        stone_shadow="#1B1922",
        inner="#1B161E",
        inner_glow="#2B1822",
        tick_color="#8E2C40",
    )
    # Symmetric crimson droplet defined by left-half rows (cols 0..10), mirrored to cols 21..11.
    left_halves = [
        "..........O",  # 0 tip
        "..........O",  # 1
        ".........OR",  # 2
        ".........OH",  # 3
        "........ORH",  # 4
        "........OHH",  # 5
        ".......ORHH",  # 6
        ".......ORHR",  # 7
        "......ORRHR",  # 8
        "......ORHRR",  # 9
        ".....ORRHRR",  # 10
        ".....ORHRDR",  # 11
        "....ORRHRDD",  # 12
        "....ORHRDDD",  # 13
        "....ORHRDDD",  # 14
        "....ORRRDDD",  # 15
        "....ORRRDDD",  # 16
        ".....ORRDDD",  # 17
        "......ORDDD",  # 18
        ".......OOOD",  # 19
        "...........",  # 20
        "...........",  # 21
    ]
    grid = [list(row + row[::-1]) for row in left_halves]

    # Diagonal silver fang slicing from lower-left (4,18) to upper-right (17,5) through the droplet.
    for t in range(14):
        bx, by = 4 + t, 18 - t
        for ox, oy, ch in ((-1, 1, "O"), (0, 1, "O"), (0, 0, "L"), (1, 0, "S"), (1, -1, "O"), (2, -1, "O")):
            x, y = bx + ox, by + oy
            if 0 <= x < 22 and 0 <= y < 22:
                grid[y][x] = ch
    # Blade hilt at lower-left end
    for x, y in ((2, 17), (3, 17), (3, 18), (3, 19), (4, 19)):
        grid[y][x] = "O"
    grid[17][3] = "S"
    grid[18][3] = "L"

    # Two crisp 3x3 emerald life-mote diamonds in the open corners.
    for cx, cy in ((18, 15), (3, 4)):
        for dx, dy, ch in ((0, -1, "g"), (-1, 0, "g"), (0, 0, "G"), (1, 0, "g"), (0, 1, "g")):
            grid[cy + dy][cx + dx] = ch

    stamp_glyph(img, ["".join(r) for r in grid], {
        "O": "#1A0B11",
        "S": "#8E99AC",
        "L": "#E4EAF4",
        "D": "#6B1428",
        "R": "#C23248",
        "H": "#FF8E9B",
        "G": "#8CF7A1",
        "g": "#3BA364",
    })
    add_mythical_star(img)
    return img


def make_shura() -> Image.Image:
    img = draw_medallion(
        stone_dark="#221C30",
        stone_mid="#382E4E",
        stone_light="#5E4F7E",
        stone_shadow="#191424",
        inner="#191424",
        inner_glow="#2B1B42",
        tick_color="#7C46B8",
    )
    # 22x22 glyph: horned wrathful mask with third eye, ember sockets, fangs, and a violet soul flame.
    # O=outline, H=horn shadow, T=horn tip, B=bone shadow, W=bone light, E=ember eye, V=violet flame, P=bright violet
    glyph = [
        ".OT...............TO..".replace("TO..", "TOO."),
        ".OTH..............HTO.",
        ".OTTH............OTTO.",
        "..OTTO..OOOOOO..OTTO..",
        "...OTOOOWWWWWWOOOTO...",
        "....OOWWWWWWWWWWO O...".replace(" ", ""),
        "...OWWWWWBOBWWWWWWWO..",
        "..OWWWWWBEOEBWWWWWWWO.",
        "..OWWWWWWOOOWWWWWWWO..",
        ".OWWOOOOOWWWOOOOOWWWO.",
        ".OWWOEEOWWBWWOEEOWWWO.",
        ".OWBWOOOWWWWWOOOWBWO..",
        ".OWWBWWWOEEOWWWBWWO...",
        "..OWWBWWOOOOOWWBWWO...",
        "..OWWWBBWWWWWBBWWWO...",
        "...OWWOWOWWWOWOWOO....",
        "....OOWWWWWWWWWOO.....",
        "......OOVOVVOVOO......",
        ".....OVVPVOVVPVO......",
        ".....OVVPPPPPVVO......",
        "......OVVPPPVVO.......",
        ".......OOOOOOO........",
    ]
    glyph[0] = ".OTO..............OTO."
    glyph[5] = "....OOWWWWWWWWWWO O...".replace(" ", "")
    glyph[5] = "....OOWWWWWWWWWOOOO..."
    glyph[11] = ".OWBWOOOWWWWWOOOWBWOO."
    glyph[12] = ".OWWBWWWOEEOWWWWBWWO.."
    stamp_glyph(img, glyph, {
        "O": "#140D1E",
        "H": "#6E6188",
        "T": "#DDD2EE",
        "B": "#8D7FA3",
        "W": "#DDD2EE",
        "E": "#FF5C7A",
        "V": "#6C32A8",
        "P": "#B36BFF",
    })
    add_mythical_star(img)
    return img


def make_unknown() -> Image.Image:
    img = draw_medallion(
        stone_dark="#201E27",
        stone_mid="#302D3A",
        stone_light="#45404F",
        stone_shadow="#18171E",
        inner="#17161D",
        inner_glow="#1C1A23",
        tick_color="#2C2936",
    )
    glyph = [
        "......................",
        "......................",
        ".......OOOOOOO........",
        "......OSSSSSSSO.......",
        ".....OSSOOOOOSSO......",
        ".....OSO....OSO.......",
        ".....OOO....OSO.......",
        "..........OSSO........",
        ".........OSSO.........",
        "........OSSO..........",
        "........OSO...........",
        "........OSO...........",
        "........OOO...........",
        "......................",
        "........OOO...........",
        "........OSO...........",
        "........OSO...........",
        "........OOO...........",
        "......................",
        "......................",
        "......................",
        "......................",
    ]
    stamp_glyph(img, glyph, {"O": "#121117", "S": "#4A4558"})
    return img


def make_chest(
    stone_dark: str,
    stone_mid: str,
    stone_light: str,
    inner_glow: str,
    tick_color: str,
    body_light: str,
    body_mid: str,
    body_dark: str,
    metal_light: str,
    metal_mid: str,
    gem_bright: str,
    gem_core: str,
    mythical: bool = False,
) -> Image.Image:
    img = draw_medallion(
        stone_dark=stone_dark,
        stone_mid=stone_mid,
        stone_light=stone_light,
        stone_shadow=stone_dark,
        inner="#15121B",
        inner_glow=inner_glow,
        tick_color=tick_color,
    )
    # 22x22 chest centered on x=10.5: O=outline, M=metal, m=metal highlight,
    # L=body light, W=body mid, D=body dark, G=gem core, g=gem sparkle.
    glyph = [
        "......................",
        ".......OOOOOOOO.......",
        ".....OOmmmmmmmmOO.....",
        "....OmMMLLLLLLLLMMO...",
        "...OmMLLWWWWWWWWLLMO..",
        "..OMMMMMMMMMMMMMMMMMO.",
        "..OMWWMWWWWWWWWWMWWMO.",
        "..OMWWMWWWWWWWWWMWWMO.",
        "..OMMMMMMOOOOOOMMMMMMO",
        "..ODWWWMWOGGGGOWMWWDO.",
        "..ODWWWMWOgGGGOWMWWDO.",
        "..OMMMMMMOGGGGOMMMMMMO",
        "..ODWWWWWWOGGOWWWWWDO.",
        "..ODWWWWWWOOOOWWWWWDO.",
        "..ODWWWMWWWWWWWWMWWDO.",
        "..ODWWWMWWWWWWWWMWWDO.",
        "..ODDDDDDDDDDDDDDDDDO.",
        "..OMMMMMMMMMMMMMMMMMO.",
        "...OOOOOOOOOOOOOOOOO..",
        "......................",
        "......................",
        "......................",
    ]
    fixed = [r[:22].ljust(22, ".") for r in glyph]
    stamp_glyph(img, fixed, {
        "O": "#0F0C14",
        "M": metal_mid,
        "m": metal_light,
        "L": body_light,
        "W": body_mid,
        "D": body_dark,
        "G": gem_core,
        "g": gem_bright,
    })
    if mythical:
        add_mythical_star(img)
    return img


def _mirror_halves(left_halves: list[str]) -> list[str]:
    if len(left_halves) != 22 or any(len(r) != 11 for r in left_halves):
        raise ValueError("Expected 22 left-half rows of 11 chars")
    return [row + row[::-1] for row in left_halves]


def make_execution() -> Image.Image:
    img = draw_medallion(
        stone_dark="#2A1D18", stone_mid="#432C22", stone_light="#6E4936",
        stone_shadow="#1C120E", inner="#1C1412", inner_glow="#332016", tick_color="#C85A28",
    )
    # Symmetric double-bladed executioner's axe with ember core and bright cutting edges.
    rows = _mirror_halves([
        "...........",
        ".........OO",
        "........OHH",
        "........ORH",
        "...OOOOOORH",
        "..OHHHHHRHR",
        ".OHHRRRRRRH",
        ".OHRRDDDDRH",
        ".OHRDDDDORH",
        ".OHRDDD.OHH",
        ".OHRDD..ORH",
        ".OHRD...ORH",
        "..OHR...ORH",
        "..OH....ORH",
        "...O....ORH",
        "........ORH",
        "........ORH",
        "........ORH",
        ".......OOHH",
        "........OOO",
        "...........",
        "...........",
    ])
    stamp_glyph(img, rows, {
        "O": "#1A0D08", "R": "#C8501E", "H": "#FFB066", "D": "#6E2410",
    })
    return img


def make_bloodrush() -> Image.Image:
    img = draw_medallion(
        stone_dark="#2B1716", stone_mid="#472422", stone_light="#743B35",
        stone_shadow="#1D0F0E", inner="#1E1212", inner_glow="#361A15", tick_color="#D94F2B",
    )
    # Twin surging flame wings around a bright central fire tongue splitting into two tails.
    rows = _mirror_halves([
        "..........O",
        ".........OH",
        "........OHH",
        "........OFH",
        "...O....ORF",
        "..OHO...ORF",
        "..OFHO..ORF",
        ".OFHHO.ORRF",
        ".OFHFHOORRF",
        "OFHFRFHHRRF",
        "OFRRRFFRRRR",
        "ORRDDRRRRDR",
        "ORRDRRRRDDR",
        ".ORDRRRDDRR",
        ".O.ORDDDRRR",
        "....ODDDRDR",
        ".....ODDDRD",
        "......ODDRD",
        ".......ODD.",
        "........O..",
        "...........",
        "...........",
    ])
    stamp_glyph(img, rows, {
        "O": "#1C0908", "H": "#FFE08A", "F": "#FF8A3D", "R": "#D9382B", "D": "#7A161C",
    })
    return img


def make_stoneguard() -> Image.Image:
    img = draw_medallion(
        stone_dark="#1B252C", stone_mid="#2B3D47", stone_light="#476372",
        stone_shadow="#121A1F", inner="#141C22", inner_glow="#1E303A", tick_color="#5E93AC",
    )
    # Crenellated steel-cyan tower shield with raised central boss.
    rows = _mirror_halves([
        "...........",
        "..OOOOOOOOO",
        "..OLSSLOLSL",
        "..OOOOOOOOO",
        "..OLSSSSSSD",
        "..OLSSSSHHD",
        "..OLSSSSHWD",
        "..OLSSSHWWD",
        "..OLSHHHHWW",
        "..OLSSSHWWD",
        "..OLSSSSHWD",
        "..OLSSSSHHD",
        "..OLSSSSSSD",
        "...OLSSSSSD",
        "....OLSSSSD",
        "....OLSSSSD",
        ".....OLSSSD",
        "......OLSSD",
        ".......OLSD",
        "........OSD",
        ".........OO",
        "...........",
    ])
    stamp_glyph(img, rows, {
        "O": "#0D141A", "L": "#A9DCEF", "H": "#7FB3C8", "S": "#5E93AC", "D": "#2F4E60", "W": "#E2F7FF",
    })
    return img


def make_aegis() -> Image.Image:
    img = draw_medallion(
        stone_dark="#2B2317", stone_mid="#473A24", stone_light="#78623C",
        stone_shadow="#1C160E", inner="#1E1912", inner_glow="#342915", tick_color="#D9A94E",
    )
    # Ornate golden kite shield bearing a radiant four-point ward star.
    rows = _mirror_halves([
        "...........",
        "....OOOOOOO",
        "...OHHHHHHH",
        "..OHHGGGGGD",
        "..OHGDDDDGD",
        "..OHGDSSSSW",
        "..OHGDSGSSW",
        "..OHGSSGSHH",
        "..OHGWWWWWW",
        "..OHGSSGSHH",
        "...OHDSGSSW",
        "...OHGSSSSW",
        "....OHGSSGD",
        "....OHGSGDD",
        ".....OHGGDD",
        ".....OHGGDD",
        "......OHGDD",
        ".......OHDD",
        "........ODD",
        ".........OO",
        "...........",
        "...........",
    ])
    stamp_glyph(img, rows, {
        "O": "#1A1206", "H": "#FFE9A8", "G": "#E8B954", "D": "#8C6324", "S": "#4A3518", "W": "#FFFBEB",
    })
    return img


CHEST_PALETTES = {
    "worn": dict(
        stone_dark="#20222A", stone_mid="#313642", stone_light="#4B5262",
        inner_glow="#232833", tick_color="#5A6475",
        body_light="#7B5B43", body_mid="#5C4231", body_dark="#3A291E",
        metal_light="#B8BEC7", metal_mid="#6E7684",
        gem_bright="#E4EAF4", gem_core="#8E99AC",
    ),
    "runic": dict(
        stone_dark="#17282A", stone_mid="#244044", stone_light="#3B6668",
        inner_glow="#1D3B3E", tick_color="#58C9B9",
        body_light="#8A6648", body_mid="#664B34", body_dark="#3F2D20",
        metal_light="#8CF0DF", metal_mid="#3F9E90",
        gem_bright="#D8FFF8", gem_core="#58C9B9",
    ),
    "arcane": dict(
        stone_dark="#221C30", stone_mid="#382E4E", stone_light="#5E4F7E",
        inner_glow="#2B1B42", tick_color="#A97BFF",
        body_light="#5B4478", body_mid="#43315B", body_dark="#291D39",
        metal_light="#D9C2FF", metal_mid="#8A63D6",
        gem_bright="#F3EAFF", gem_core="#A97BFF",
    ),
    "exalted": dict(
        stone_dark="#2D2417", stone_mid="#4A3A22", stone_light="#7A6136",
        inner_glow="#3D2E18", tick_color="#F0B35A",
        body_light="#8F5E2E", body_mid="#69421F", body_dark="#412912",
        metal_light="#FFE3A3", metal_mid="#D99A3E",
        gem_bright="#FFF6D6", gem_core="#F0B35A",
    ),
    "mythical": dict(
        stone_dark="#2E1826", stone_mid="#4E2640", stone_light="#7E3E68",
        inner_glow="#3A1A31", tick_color="#F45B9A",
        body_light="#7A2D55", body_mid="#591E3E", body_dark="#361226",
        metal_light="#FFC2DB", metal_mid="#E0539A",
        gem_bright="#FFF0F6", gem_core="#F45B9A",
        mythical=True,
    ),
}


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    rune_makers = (
        ("lifesteal", make_lifesteal),
        ("shura", make_shura),
        ("execution", make_execution),
        ("bloodrush", make_bloodrush),
        ("aegis", make_aegis),
        ("stoneguard", make_stoneguard),
        ("rune_unknown", make_unknown),
    )
    rune_sheet = Image.new("RGBA", (6 * (32 * 6 + 12) + 12, 2 * (32 * 6 + 12) + 12), (18, 17, 24, 255))
    for idx, (name, maker) in enumerate(rune_makers):
        icon = maker()
        out = OUT_DIR / f"{name}.png"
        icon.save(out)
        # 8x nearest-neighbor preview on dark charcoal UI background for visual inspection
        preview = Image.new("RGBA", (32 * 8 + 32, 32 * 8 + 32), (18, 17, 24, 255))
        big = icon.resize((32 * 8, 32 * 8), Image.Resampling.NEAREST)
        preview.alpha_composite(big, (16, 16))
        preview.save(PREVIEW_DIR / f"{name}_preview.png")
        col, row = idx % 6, idx // 6
        rune_sheet.alpha_composite(icon.resize((32 * 6, 32 * 6), Image.Resampling.NEAREST),
                                   (12 + col * (32 * 6 + 12), 12 + row * (32 * 6 + 12)))
        print(f"Wrote {out}")
    rune_sheet.save(PREVIEW_DIR / "v010_runes.png")

    emblem = make_skylla_emblem()
    logo = emblem.resize((128, 128), Image.Resampling.NEAREST)
    pack = emblem.resize((64, 64), Image.Resampling.NEAREST)
    logo.save("src/main/resources/skylla_logo.png")
    pack.save("src/main/resources/pack.png")
    emblem.resize((256, 256), Image.Resampling.NEAREST).save(PREVIEW_DIR / "emblem_preview.png")
    print("Wrote src/main/resources/skylla_logo.png and src/main/resources/pack.png")

    CHEST_OUT_DIR.mkdir(parents=True, exist_ok=True)
    scale = 6
    pad = 16
    sheet = Image.new("RGBA", (len(CHEST_PALETTES) * (32 * scale + pad) + pad, 32 * scale + 2 * pad), (18, 17, 24, 255))
    for idx, (name, palette) in enumerate(CHEST_PALETTES.items()):
        icon = make_chest(**palette)
        icon.save(CHEST_OUT_DIR / f"{name}.png")
        sheet.alpha_composite(icon.resize((32 * scale, 32 * scale), Image.Resampling.NEAREST),
                              (pad + idx * (32 * scale + pad), pad))
        print(f"Wrote {CHEST_OUT_DIR / f'{name}.png'}")
    sheet.save(PREVIEW_DIR / "v003_chests.png")


if __name__ == "__main__":
    main()
