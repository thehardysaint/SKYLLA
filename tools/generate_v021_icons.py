"""Generates all 252 SKYLLA v0.3.0 leveled rune icons (36 families x 7 levels I-VII) + v0.3.0 chests.

Every family keeps one recognizable 22x22 pixel-art glyph across its seven levels. Levels I-V keep
their exact v0.2.1 pixel output; VI and VII extend the metalwork:
  I   Uncommon    : verdigris stone rim + 1 emerald pip
  II  Rare        : cobalt steel rim + 2 azure pips
  III Epic        : amethyst rim + 3 violet pips + crown notch
  IV  Legendary   : gilded gold rim + 4 golden pips + corner prongs
  V   Mythical    : rose-astral rim + 5 astral pips + prongs + crown star + outer sparks
  VI  Relic       : ember-copper rim + 6 pips + prongs + crown star + side reliquary clamps + embers
  VII Transcendent: ice-prism rim + 7 pips + prism prongs + four-point apex star + orbiting motes

Run with Pillow installed:
    python tools/generate_v021_icons.py
"""
from __future__ import annotations

import math
import pathlib
from PIL import Image

import generate_rune_icons as base

OUT_DIR = pathlib.Path("src/main/resources/assets/skylla/textures/gui/runes")
PREVIEW_DIR = pathlib.Path("/tmp/skylla-v021-previews")
SIZE = 32

TIER_RIMS = {
    1: dict(stone_dark="#1F2A26", stone_mid="#31453D", stone_light="#4E6B5E", stone_shadow="#141D19",
            inner="#151C1A", inner_glow="#1F2C26", tick_color="#6EE787", pip="#6EE787", pip_hi="#D8FFE2"),
    2: dict(stone_dark="#1C2536", stone_mid="#2D3E59", stone_light="#4A6590", stone_shadow="#121824",
            inner="#141A26", inner_glow="#1E2A40", tick_color="#58A6FF", pip="#58A6FF", pip_hi="#D6EAFF"),
    3: dict(stone_dark="#251D38", stone_mid="#3D2E5C", stone_light="#645090", stone_shadow="#171122",
            inner="#191426", inner_glow="#281D42", tick_color="#BC8CFF", pip="#BC8CFF", pip_hi="#F0E4FF"),
    4: dict(stone_dark="#332817", stone_mid="#544126", stone_light="#8A6D3E", stone_shadow="#1E160D",
            inner="#1E1811", inner_glow="#332814", tick_color="#F0B35A", pip="#F0B35A", pip_hi="#FFF2CC"),
    5: dict(stone_dark="#331C2C", stone_mid="#582E48", stone_light="#8E4E74", stone_shadow="#1E1019",
            inner="#1F131D", inner_glow="#371A30", tick_color="#F45B9A", pip="#F45B9A", pip_hi="#FFE3EE"),
    6: dict(stone_dark="#362016", stone_mid="#5E3322", stone_light="#98583A", stone_shadow="#1F110C",
            inner="#211410", inner_glow="#3A1F16", tick_color="#FF8A5C", pip="#FF8A5C", pip_hi="#FFE0CC"),
    7: dict(stone_dark="#152B36", stone_mid="#24485C", stone_light="#447E98", stone_shadow="#0D1A22",
            inner="#111E28", inner_glow="#1C384A", tick_color="#9BF6FF", pip="#9BF6FF", pip_hi="#ECFEFF"),
}

FAMILY_ORDER = [
    "lifesteal", "renewal", "reaper",
    "shura", "soulbolt", "undying",
    "execution", "bloodrush", "berserker",
    "stoneguard", "aegis", "thorns",
    "tempest", "frostbite", "sunder",
    "venom", "wither", "blight",
    "deadeye", "frenzy", "tailwind",
    "opener", "spellblade", "colossus",
    "cinderwake", "wildfire", "phoenix",
    "timewarp", "rewind", "tempo",
    "singularity", "nullveil", "eclipse",
    "leviathan", "undertow", "springtide",
]


def mirror(left_halves: list[str]) -> list[str]:
    return base._mirror_halves(left_halves)


def extract_legacy_glyphs() -> dict[str, list[list[tuple[int, int, int, int]]]]:
    """Diffs the six original v0.2.0 makers against their blank medallions to preserve exact pixel art."""
    blanks = {
        "lifesteal": dict(stone_dark="#24212E", stone_mid="#393446", stone_light="#585168",
                          stone_shadow="#1B1922", inner="#1B161E", inner_glow="#2B1822", tick_color="#8E2C40"),
        "shura": dict(stone_dark="#221C30", stone_mid="#382E4E", stone_light="#5E4F7E",
                      stone_shadow="#191424", inner="#191424", inner_glow="#2B1B42", tick_color="#7C46B8"),
        "execution": dict(stone_dark="#2A1D18", stone_mid="#432C22", stone_light="#6E4936",
                          stone_shadow="#1C120E", inner="#1C1412", inner_glow="#332016", tick_color="#C85A28"),
        "bloodrush": dict(stone_dark="#2B1716", stone_mid="#472422", stone_light="#743B35",
                          stone_shadow="#1D0F0E", inner="#1E1212", inner_glow="#361A15", tick_color="#D94F2B"),
        "stoneguard": dict(stone_dark="#1B252C", stone_mid="#2B3D47", stone_light="#476372",
                           stone_shadow="#121A1F", inner="#141C22", inner_glow="#1E303A", tick_color="#5E93AC"),
        "aegis": dict(stone_dark="#2B2317", stone_mid="#473A24", stone_light="#78623C",
                      stone_shadow="#1C160E", inner="#1E1912", inner_glow="#342915", tick_color="#D9A94E"),
    }
    makers = {
        "lifesteal": base.make_lifesteal,
        "shura": base.make_shura,
        "execution": base.make_execution,
        "bloodrush": base.make_bloodrush,
        "stoneguard": base.make_stoneguard,
        "aegis": base.make_aegis,
    }
    out = {}
    for name, maker in makers.items():
        art = maker().load()
        blank = base.draw_medallion(**blanks[name]).load()
        grid = []
        for gy in range(22):
            row = []
            for gx in range(22):
                x, y = 5 + gx, 5 + gy
                row.append(None if art[x, y] == blank[x, y] else art[x, y])
            grid.append(row)
        out[name] = grid
    return out


def from_ascii(rows: list[str], palette: dict[str, str]) -> list[list[tuple[int, int, int, int] | None]]:
    fixed = [r[:22].ljust(22, ".") for r in rows]
    if len(fixed) != 22:
        raise ValueError(f"Glyph must have 22 rows, got {len(fixed)}")
    rgba = {ch: base.hex_rgba(code) for ch, code in palette.items()}
    return [[None if ch in ". " else rgba[ch] for ch in row] for row in fixed]


def build_new_glyphs() -> dict[str, list[list[tuple[int, int, int, int] | None]]]:
    glyphs: dict[str, list[list[tuple[int, int, int, int] | None]]] = {}

    # Renewal: radiant sun seed above twin emerald leaves and stem.
    glyphs["renewal"] = from_ascii(mirror([
        "..........W",
        ".........OW",
        "....O....HW",
        "...OHO..OHW",
        "....O..OHHW",
        ".......OHHW",
        "........OWW",
        "..O......OO",
        ".OHO.....OM",
        ".OHHO...OMH",
        "..OHHO.OMHH",
        "...OHHOMHHD",
        "....OHHHHD.",
        ".....OHHDO.",
        "........OD.",
        "........OM.",
        "........OM.",
        "........OM.",
        ".......OMD.",
        "......OOOO.",
        "...........",
        "...........",
    ]), {"O": "#0E1F14", "W": "#FFF7C2", "H": "#9CF7A8", "M": "#4CC978", "D": "#236B3E"})

    # Reaper: silver crescent scythe arcing over a crimson soul heart.
    glyphs["reaper"] = from_ascii(mirror([
        "....O......",
        "...OWWO....",
        "..OWLLOO...",
        ".OWLO.OOO..",
        "OWLO..OHHO.",
        "OWO..OHHHMO",
        "OO..OHHMMMO",
        "....OHMMMMO",
        "...OHDMMMDO",
        "..OH.ODDDDO",
        ".OH..ODDDO.",
        ".OO...ODDO.",
        "OH.....OO..",
        "OO.........",
        "O..........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#1B0E14", "W": "#F2F6FF", "L": "#9AA8BE", "H": "#FF9EB4", "M": "#D94362", "D": "#7E1A32"})

    # Soulbolt: upward spectral soul-fire arrow with twin wisp trails.
    glyphs["soulbolt"] = from_ascii(mirror([
        "..........O",
        ".........OW",
        "........OWH",
        "........OWH",
        ".......OWHM",
        "...O...OWHM",
        "..OWO.OWHMM",
        "..OWHOWHMMM",
        "...OWHHMMMM",
        "....OMMMDD.",
        "...O.ODDO..",
        "..OVO.ODO..",
        "..OVVO.O...",
        "...OVVO....",
        "....OO.....",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#13122B", "W": "#E6FBFF", "H": "#7FE8FF", "M": "#8A7BFF", "D": "#4B3596", "V": "#B36BFF"})

    # Undying: golden phoenix cross with outstretched wings beneath a halo.
    glyphs["undying"] = from_ascii([
        "..........WW..........",
        ".........OWWO.........",
        "........OWWWWO........",
        "........OGGGGO........",
        ".........OGGO.........",
        ".OO......OGGO......OO.",
        "OWWO.....OGGO.....OWWO",
        "OWGWO...OWGGWO...OWGWO",
        ".OWGWO.OGWWWWGO.OWGWO.",
        "..OWGWOGWWWWWWGOWGWO..",
        "...OWGGGWWGGWWWGGWO...",
        "....OGGGWGGGGGWGGO....",
        ".....OGGGGDDGGGGO.....",
        ".......OGGDDGGO.......",
        "........OGDDGO........",
        ".......OWGDDGWO.......",
        "........OWWWWO........",
        ".........OOOO.........",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#211408", "W": "#FFF6D6", "G": "#F0B35A", "D": "#9C6624"})

    # Berserker: horned fury helm with ember eyes and central crest.
    glyphs["berserker"] = from_ascii([
        ".OO................OO.",
        ".OLLO............OLLO.",
        ".OLWLO..OOOOOO..OLWLO.",
        "..OLWLOOHHHHHHOOOLWLO.",
        "..OOLWHHHHHHHHHHLWOO..",
        "....ODDDDDDDDDDDDD....",
        "...ODMMMMMMMMMMMMDO...",
        "..ODMMMOOOOOOOOMMMMDO.",
        "..ODMMOEEOOOOEEMMMMDO.",
        "..ODMMMEEEOOOEEMMMDDO.",
        "...ODMMMMOOOOOMMMMDO..",
        "...ODDMDDHHHHDDMDDO...",
        "....ODMDDMDDMDDMDO....",
        "....ODDDMDDDMDDDDO....",
        ".....OODDDDDDDDOO.....",
        ".......OOOOOOOO.......",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#1C0D08", "L": "#E8D8C8", "W": "#FFFFFF", "H": "#FFB066", "M": "#C8501E", "D": "#5E2412", "E": "#FFE08A"})

    # Thorns: jade heart-gem ringed by briar thorns.
    glyphs["thorns"] = from_ascii([
        "..........OO..........",
        ".........OHO..........",
        "....O....OO....O......",
        "...OHO..OHHW..OHO.....",
        "....O..OHHMMWW.O......",
        "......OHHMMMMMWW......",
        ".....OHMMMMMMMMWO.....",
        "....OHMMMMMMMMMMO.....",
        "O...OMMMMMMMMMMMDO...O",
        "OHO.OMMMMMMMMMMMDO.OHO",
        ".OO..ODMMMMMMMMMDO..OO",
        "......ODMMMMMMMDO.....",
        "..O....ODMMMMMDO...O..",
        ".OHO....ODMMDDO...OHO.",
        "..O......ODDDO.....O..",
        ".........ODO..........",
        "..........O...........",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#0C1A14", "H": "#B8F5D0", "W": "#F2FFF8", "M": "#5BC796", "D": "#27684B"})

    # Frostbite: eight-point ice crystal snowflake.
    glyphs["frostbite"] = from_ascii(mirror([
        "..........H",
        ".O.......OW",
        ".OHO.....OW",
        "..OHO..O.OW",
        "...OHOOHOOW",
        "....OHHHHHW",
        "O....OHHWWW",
        "OHO..OHWWWW",
        "OOHHHHWWWWW",
        "...OHHHHWWW",
        "....OHHHHHW",
        "...OHHOWHOW",
        "..OHOOHO.OW",
        ".OHO..O..OW",
        ".O.......OW",
        ".O........H",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#122236", "W": "#FFFFFF", "H": "#A8E6FF"})

    # Wither: charcoal three-crowned skull with sickly green eyes.
    glyphs["wither"] = from_ascii([
        ".....OO....OO.....OO..",
        ".....ODO..ODOO...ODO..",
        ".....ODDOODDDDOOODDO..",
        "......ODDDDDDDDDDO....",
        "....ODDDDDDDDDDDDDDO..",
        "...ODDDDDDDDDDDDDDDDO.",
        "..ODDDOOOOOOOOOOODDDDO",
        "..ODDDOGEEOOGEEOODDDDO",
        "..ODDDOGEEOOGEEOODDDDO",
        "...ODDDOOOOOOOOODDDDO.",
        "....ODDDDOOOOODDDDDO..",
        ".....ODDODDODDODDDO...",
        "......OOOOOOOOOOOO....",
        ".........V..V.........",
        "........VV..V.........",
        ".........V............",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#0D120E", "D": "#3A4740", "G": "#B7E39A", "E": "#5E9C52", "V": "#5A7862"})

    # Blight: cursed spore-eye with wilting petals.
    glyphs["blight"] = from_ascii([
        ".....OO..........OO...",
        "....OMMO........OMMO..",
        ".....OO..........OO...",
        "..........OO..........",
        ".......OOOMMMOOO......",
        ".....OOMMHHHHHMMOO....",
        "....OMHHHHHHHHHHHMO...",
        "...OMHHDDDDDDDDDHHMO..",
        "..OMHDDOOOWWWOOODDHMO.",
        "..OMHDDOWOOOOOWODDHMO.",
        "...OMHHDDOOOWOODHHMO..",
        "....OMMHHHDDDDHHMMO...",
        "......OOOMMMMMMOO.....",
        "....OO....OOO......OO.",
        "...OMMO.............OM",
        "....OO..............OO",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#18200C", "M": "#8FB844", "H": "#DDF39A", "D": "#4F6B1E", "W": "#F4FFD6"})

    # Colossus: crowned titan monolith heart between twin pillars.
    glyphs["colossus"] = from_ascii([
        "..........OO..........",
        ".........OHWHO........",
        "........OHHWWHO.......",
        ".......OHHWWHHHO......",
        "......OHHWWHHHHHO.....",
        ".....OHHWWHHHHHHHO....",
        "....OHHWWHHHHHHHHHO...",
        "...OHHWWHHHHHHHHHHDO..",
        "...OHHWHHHHHHHHHHDDO..",
        "....OHHHHHHHHHHHDDO...",
        ".....OHHHHHHHHHDDO....",
        "......OHHHHHHHDDO.....",
        "..OOOOOHHHHHHDDOOOOO..",
        ".ODDDDHHHHHHHHHDDDDDO.",
        ".ODHHHHHHHHHHHHHHHHDO.",
        ".ODHWHHHHHHHHHHHHHHDO.",
        ".ODHHHHHHHHHHHHHHHHDO.",
        ".ODDDDDDDDDDDDDDDDDDO.",
        "..OOOOOOOOOOOOOOOOOO..",
        "......................",
        "......................",
        "......................",
    ], {"O": "#241322", "H": "#F4A6C8", "W": "#FFE8F2", "D": "#8E4E74"})

    # Asymmetric glyphs (tempest, sunder, venom, deadeye, frenzy, tailwind, opener, spellblade).
    glyphs["tempest"] = from_ascii([
        "..........OOOOO.......",
        ".........OWWWWHO......",
        "........OWWHHHHO......",
        ".......OWHMMOOO.......",
        "......OWHMMO..........",
        ".....OWHMMO...O.......",
        "....OWHMMMMMMWO.......",
        "...OWHMMMMMMWWHO......",
        "...OOOOOWHMMWWHO......",
        "..O...OWHMMMWHO.......",
        ".OHO.OWHMMMWHO........",
        "..OHOOWHMMWHO.........",
        "...OOOWHMWHO..........",
        ".....OWHMWO.....O.....",
        "....OWHMWO.....OHO....",
        "...OWHMWO.......O.....",
        "...OWMWO..............",
        "...OWO.......O........",
        "...OO.......OHO.......",
        ".............O........",
        "......................",
        "......................",
    ], {"O": "#10203A", "W": "#FFFFFF", "H": "#BFE8FF", "M": "#58A6FF"})

    glyphs["sunder"] = from_ascii([
        ".........O....O.......",
        ".....OOOOO..OOOOO.....",
        "....OHHHHHO.OHHHHHO...",
        "...OHHWWHHOOOHHWWHHHO.",
        "..OHHWWHHHO.OHHWWHHHHO",
        "..OHWHHHHHO..OHHHHHHDO",
        "..OHHHHHHDO...OHHHHHDO",
        "..OHHHHHDDO.O..OHHHHDO",
        "...OHHHHDO..OHO.OHHDO.",
        "...OHHDDO..OHHHO.ODDO.",
        "....OHDDO.OHHHHHOODO..",
        ".....OODOOHHOWHHHOO...",
        "......OOOHHHO.OHHHO...",
        ".......OHHHO...OHHO...",
        "........OHO.....OHO...",
        ".........O.......O....",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#101A33", "W": "#FFF2CC", "H": "#8FC0FF", "D": "#283E78"})

    glyphs["venom"] = from_ascii([
        "..OO.............OO...",
        ".OWWO...........OWWO..",
        ".OWLWO.........OWLWO..",
        "..OWLWO.......OWLWO...",
        "..OWLWO.......OWLWO...",
        "...OWLO.......OLWO....",
        "...OWLO..O....OLWO....",
        "....OO..OHO....OO.....",
        "........OHO...........",
        ".......OHHHO..........",
        "......OHHHHMO.........",
        ".....OHHMMMMMO........",
        ".....OHMMMMMDO........",
        ".....OMMMMMDDO........",
        ".....OMMDDDDO.........",
        "......ODDDDO....O.....",
        ".......OOOO....OHO....",
        "...............OHO....",
        "................O.....",
        "......................",
        "......................",
        "......................",
    ], {"O": "#0E1E12", "W": "#F2FFF4", "L": "#A8D8B8", "H": "#8CF7A1", "M": "#3DBE68", "D": "#1E6E3A"})

    glyphs["deadeye"] = from_ascii([
        "..........O...........",
        ".........OHO..........",
        ".........OHO..........",
        "....OO...OHO...OO.....",
        "...OWLWO.OOO.OWLWO....",
        "....OWLWO...OWLWO.....",
        "..OOOOOHHHHHOOOOO.....",
        "OOOOHHDDDDDDDHHOOOO...",
        "OHHHDDOWWWWWOODHHHO...",
        "OHHHDOWHOOOHWODHHO....",
        "OOOOHDDOWWWOODHOOOO...",
        "..OOOOHDDDDDHOOOO.....",
        "....OWLWOOOOOWLWO.....",
        "...OWLWO.OOO.OWLWO....",
        "....OO...OHO...OO.....",
        ".........OHO..........",
        ".........OHO..........",
        "..........O...........",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#0E1F22", "W": "#FFFFFF", "H": "#9EE8E2", "D": "#2E8C8A", "L": "#B8C7D9"})

    glyphs["frenzy"] = from_ascii([
        "....OOOO..............",
        "...OWWWHO.............",
        "..OWHHMWWO............",
        ".OWHMO.OWWO...........",
        "OWHMO...OWWO..........",
        "OWMO.....OWWO.........",
        "OWO..OO...OWO.........",
        "OO..OWWO..OO..........",
        "....OWMWO.............",
        "...OWMMWO.............",
        "..OWMMWO..OO..OO......",
        ".OWMMWO..OWWO..OWO....",
        ".OWMWO..OWWO...OMWO...",
        "..OWWO.OWWO....OMHWO..",
        "...OWWOWWO....OMHHWO..",
        "....OWWWO....OMHHHWO..",
        ".....OO.....OWWWWO....",
        "...........OOOOO......",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#0D211E", "W": "#F0FFFC", "H": "#7FFFD4", "M": "#3BBFA0"})

    glyphs["tailwind"] = from_ascii([
        "..........OOOOOO......",
        "........OOWWWWWHO.....",
        "......OOWWHHHHHHO.....",
        "....OOWWHHHHHMMMO.....",
        "..OOWWHHHHMMMMOOO.....",
        ".OWWHHHHMMMMOOO.......",
        ".OWHHHMMMMOOO.........",
        "..OWHMMMOO............",
        "...OWWO..OOOOOOOO.....",
        "....OO.OHHHHHHHHHHO...",
        "........OOOOOOOOOO....",
        "..OOOOOOOO...........",
        ".OHHHHHHHHOOOO.......",
        "..OOOOOOOOOHHOOOOO...",
        "...........OHHHHHO...",
        "....OOOO....OOOOO.....",
        "...OHHHHOOOO.........",
        "....OOOOOOOO.........",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#102124", "W": "#F4FFFE", "H": "#B5F5EC", "M": "#5EC8C2"})

    glyphs["opener"] = from_ascii([
        "...............O......",
        "..............OWO.....",
        "......O......OWWO.....",
        ".....OHO....OWHHO..O..",
        "......O....OWHHHO.OHO.",
        ".........OWHHHHHOOO...",
        "..O.....OWHHWWWWWWO...",
        "...OOO.OHHWWWWWWWWO...",
        "....OWWOHWWWWWWWWWO...",
        ".....OWWWWWWWWWWHO....",
        "......OWWWWWWWHHHO....",
        ".......OWWWHHHHHHO....",
        "....OOO.OHHHHHHOOO....",
        "...OWWO..OOOOO..OHO...",
        "..OWWO..........O.....",
        "..OOO.................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
        "......................",
    ], {"O": "#241020", "W": "#FFFFFF", "H": "#F49AC2"})

    glyphs["spellblade"] = from_ascii(mirror([
        "..........O",
        ".........OW",
        "........OWH",
        ".......OWHM",
        "........OWM",
        ".........OO",
        ".........OL",
        "........OLW",
        "........OLW",
        "........OLW",
        "........OLW",
        "........OLW",
        "..OOOOOOOLW",
        "..OMMMMMWWW",
        "..OOOOOOOLW",
        "........OMO",
        "........OMO",
        "........OMO",
        ".......OOHO",
        "........OO.",
        "...........",
        "...........",
    ]), {"O": "#181026", "W": "#FFFFFF", "H": "#F0ABFC", "M": "#A855F7", "L": "#C4B5FD"})

    return glyphs


def build_v030_glyphs() -> dict[str, list[list[tuple[int, int, int, int] | None]]]:
    """Twelve v0.3.0 lineage glyphs (22x22 mirrored pixel art).

    mirror() emits ``row + row[::-1]`` so columns 10 & 11 are the center seam: central motifs keep
    col 10 filled on their body rows to read as ONE emblem rather than two mirrored halves.
    """
    g: dict[str, list[list[tuple[int, int, int, int] | None]]] = {}

    # Cinderwake: single kindled flame rising from a struck ember-coal base.
    g["cinderwake"] = from_ascii(mirror([
        "..........W",
        ".........OW",
        ".........HW",
        "........OHW",
        "....O...OHH",
        "...OHO.OHHM",
        "....OHOHHMM",
        ".....OHHHMM",
        "....OHHHMMM",
        "....OHHMMMD",
        ".....OMMMDD",
        "..O..OMMDD.",
        ".OMOOOMDDO.",
        ".OMMMHMMDO.",
        "..OMMMMMDO.",
        "...ODDDDO..",
        ".....OOO...",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#2A120C", "W": "#FFF3C4", "H": "#FFB066", "M": "#E85D2A", "D": "#8A2C16"})

    # Wildfire: three spreading flame tongues joined into one crown of fire.
    g["wildfire"] = from_ascii(mirror([
        "..W......OW",
        ".OHO.....HW",
        ".OHMO...OHH",
        "..OHMO..OHM",
        "...OHMO.OHH",
        ".O..OHMOHHM",
        "OHO..OHHHHM",
        "OHMO.OHHHMM",
        "OHMMOOHHMMM",
        ".OHMMHHMMMM",
        "..OHHHHMMMD",
        "...OHHHMMMD",
        "....OMMMMMD",
        ".....OOOMD.",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#2A120C", "W": "#FFF7D6", "H": "#FFC46B", "M": "#F2762E", "D": "#9E3418"})

    # Phoenix: upswept wings framing one crowned fire-bird head & central tail plume.
    g["phoenix"] = from_ascii(mirror([
        ".O........W",
        "OMO......OW",
        "OMMO....OHH",
        "OMHMO...OHH",
        ".OMHHMO.OHH",
        "..OMHHMOHHM",
        "O..OMHHHHMM",
        "OMO.OHHHHMM",
        "OMMO.OWWWMM",
        ".OMMO.OHWMO",
        "..OMMOOHMMO",
        "...OMMHMMM.",
        "....OMHMMO.",
        "....OMHMMO.",
        ".....OMHMO.",
        ".....OMHMO.",
        "......OMMO.",
        ".......OO..",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#2E130D", "W": "#FFFBE0", "H": "#FFD27A", "M": "#FF8A3D", "D": "#B43E22"})

    # Timewarp: one centered hourglass inside a tilted chrono-orbit ring.
    g["timewarp"] = from_ascii(mirror([
        "....OOOOOOO",
        ".....OWWWWO",
        "......OWWWO",
        "........OWO",
        ".........OO",
        ".........OO",
        "........OWO",
        "......OMWWO",
        ".....OMWHWO",
        "....OMWHHWO",
        "....OOOOOOO",
        ".O.........",
        "OMO.....O..",
        ".OMO....O..",
        "..OLMO..O..",
        "...OLOMO...",
        ".....OO....",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#18122E", "W": "#F4EEFF", "H": "#C8B8FF", "M": "#8B74E8", "L": "#B9A8FF"})

    # Rewind: counterclockwise return arrow coiling around one restored heart core.
    g["rewind"] = from_ascii(mirror([
        "..OW.......",
        ".OWWO......",
        "OWWWOOOOOOO",
        "OWWWOMHHHMO",
        ".OWWOMHWWMO",
        "..OOMHWWHMO",
        "...OMHWHHMO",
        "...OMHHHHMO",
        "....OMHHMO.",
        "....OMHHHMO",
        ".....OMMMO.",
        "......OMMMO",
        ".......OMO.",
        ".......OMO.",
        "....O..OO..",
        "...OMO.....",
        "....OMMO...",
        "......OOO..",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#1B1530", "W": "#FFFFFF", "H": "#DFD4FF", "M": "#A894F0"})

    # Tempo: central rhythm blade flanked by shorter beat blades above a pulse rail.
    g["tempo"] = from_ascii(mirror([
        "..........W",
        ".........OW",
        ".........OW",
        "....W....OW",
        "...OWO...OW",
        "W.OWO..WOWO",
        "OWOWO.OWOHO",
        ".OWOHOOWOHO",
        "..OWHHOWHHO",
        "...OHHHHHMO",
        "..OHHHHHMMO",
        ".OMMMMMMMMO",
        "..OOOOOOOO.",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#1D1433", "W": "#FFF6D6", "H": "#C9B8FF", "M": "#7E63D8"})

    # Singularity: one dark event horizon wrapped in a luminous accretion ring.
    g["singularity"] = from_ascii(mirror([
        "......OOOOO",
        "....OOLWLOO",
        "...OLWWLWLO",
        "..OLWDDDWLO",
        ".OLWDDDDWLO",
        "OLWDDDDDDWO",
        "OLWDDDDDDDD",
        ".OLWDDDDWLO",
        ".OLWDDDDWLO",
        "..OLWDDDWLO",
        "...OLWWLWLO",
        "....OOLWLOO",
        "......OOOOO",
        "..M........",
        "........M..",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#140E26", "W": "#E8DCFF", "L": "#A988FF", "M": "#6E4BD8", "D": "#090612"})

    # Nullveil: centered layered void kite-shield deflecting a spectral bolt on its left flank.
    g["nullveil"] = from_ascii(mirror([
        "....OOOOOOO",
        "...OWWWWWWO",
        "..OWHHHHHWO",
        "..OHHHHHHHO",
        "..OHMMMMMHO",
        "..OHMMMMMHO",
        "W..OHMMMMHO",
        "OW.OHMMMMHO",
        ".W..OHMMMHO",
        "....OHMMMHO",
        "W....OHMMHO",
        "OW...OHMMHO",
        ".O....OMMMO",
        ".......OMMO",
        "........OMO",
        ".........OO",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#17112B", "W": "#F2EAFF", "H": "#B89CFF", "M": "#6F58B8"})

    # Eclipse: occluded star disc with burning corona rim & shadow rays (seam joined).
    g["eclipse"] = from_ascii(mirror([
        ".........OW",
        "........OLO",
        "..OOO..OLOO",
        ".OLDDOOOLLO",
        ".ODDDDDDDLO",
        "WODDDDDDDDL",
        "OLDDDDDDDDD",
        "LODDDDDDDDD",
        "WOLDDDDDDDL",
        ".OLDDDDDDLO",
        ".OLLDDDDOLO",
        "..OOOLLOOLO",
        "........OLO",
        ".........LO",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#170F2E", "W": "#F6E8FF", "L": "#9B7BFF", "D": "#0A0614"})

    # Leviathan: one central abyssal fang-trident rising out of joined deep waves.
    g["leviathan"] = from_ascii(mirror([
        "..W.......W",
        ".OWO.....OW",
        ".OWO....OWW",
        ".OWWO...OWW",
        "..OWWO..OWW",
        "..OWWO.OWWO",
        "...OWWOWWO.",
        "....OWWWO..",
        ".....OWO...",
        ".O...OWO..O",
        "OWO..OWO.OW",
        "OHHO.OWOOHH",
        ".OHHHHHHHHO",
        "..ODDHHHDDO",
        ".O..ODDDO.O",
        "OHHOOODOOHH",
        ".OOOOO.OOOO",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#0E2429", "W": "#E4FFFB", "H": "#5EEAD4", "D": "#1F8A84"})

    # Undertow: one curling whirlpool wave breaking over a foaming spiral eye.
    g["undertow"] = from_ascii(mirror([
        ".......WWWW",
        ".....WWHHHH",
        "....WHHOHHM",
        "...WHHO..OM",
        "..WHHO...OM",
        ".WHHO..WW.O",
        ".WHO..WHHWO",
        "WHO..WHHHO.",
        "WHO..WHHO..",
        "WHO...OO...",
        "OWHO.......",
        ".OHHO......",
        "..OHHHO....",
        "...OHHHHOOO",
        "....OOHHHHH",
        ".......OOOO",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#0F262B", "W": "#E8FFFC", "H": "#7FE7DC", "M": "#38B2A8"})

    # Springtide: one luminous cleansing drop above joined spring ripples.
    g["springtide"] = from_ascii(mirror([
        "..........W",
        ".........OW",
        ".........OW",
        "........OWH",
        "........OWH",
        ".......OWHH",
        ".......OWHH",
        "......OWHHW",
        "......OWHHH",
        ".....OWHWHH",
        ".....OHMWHH",
        "......OMMMM",
        ".......OOOO",
        "..O.......O",
        ".OHO.....OH",
        "..OHO...OHO",
        "...OOOOOOO.",
        "...........",
        "...........",
        "...........",
        "...........",
        "...........",
    ]), {"O": "#102829", "W": "#F2FFFC", "H": "#B2FFF3", "M": "#5AD8C8"})

    return g


def generate_v030_chest_icons() -> None:
    """Recolors the 32x32 Mythical chest pixel template into Relic & Transcendent chest emblems."""
    chest_dir = pathlib.Path("src/main/resources/assets/skylla/textures/gui/chests")
    template_path = chest_dir / "mythical.png"
    if not template_path.is_file():
        return
    template = Image.open(template_path).convert("RGBA")
    # Exact Mythical palette roles -> (Relic ember-copper, Transcendent ice-prism).
    role_map = {
        (46, 24, 38, 255): ((48, 27, 22, 255), (20, 38, 48, 255)),
        (89, 30, 62, 255): ((96, 44, 26, 255), (30, 86, 104, 255)),
        (224, 83, 154, 255): ((232, 104, 62, 255), (92, 214, 236, 255)),
        (126, 62, 104, 255): ((138, 74, 50, 255), (68, 132, 150, 255)),
        (54, 18, 38, 255): ((58, 24, 16, 255), (16, 42, 56, 255)),
        (78, 38, 64, 255): ((86, 44, 28, 255), (36, 74, 90, 255)),
        (244, 91, 154, 255): ((255, 138, 92, 255), (155, 246, 255, 255)),
        (122, 45, 85, 255): ((150, 62, 34, 255), (46, 112, 138, 255)),
        (255, 194, 219, 255): ((255, 210, 180, 255), (220, 253, 255, 255)),
        (142, 36, 86, 255): ((168, 70, 38, 255), (54, 132, 160, 255)),
        (255, 227, 238, 255): ((255, 236, 220, 255), (240, 254, 255, 255)),
        (255, 240, 246, 255): ((255, 240, 228, 255), (246, 255, 255, 255)),
    }
    for idx, name in enumerate(("relic", "transcendent")):
        out = Image.new("RGBA", template.size, (0, 0, 0, 0))
        tp, op = template.load(), out.load()
        for yy in range(template.height):
            for xx in range(template.width):
                col = tp[xx, yy]
                op[xx, yy] = role_map.get(col, (col, col))[idx] if col[3] == 255 else col
        # Extra tier signature: ember motes (Relic) / prism star tips (Transcendent).
        hi = (255, 236, 220, 255) if idx == 0 else (240, 254, 255, 255)
        mid = (255, 138, 92, 255) if idx == 0 else (155, 246, 255, 255)
        for sx, sy in ((4, 4), (27, 4)) if idx == 0 else ((15, 1), (16, 1), (15, 2), (16, 2)):
            op[sx, sy] = hi if (sx + sy) % 2 == 0 else mid
        out.save(chest_dir / f"{name}.png", optimize=True)


def stamp_tier_hardware(img: Image.Image, level: int, rim: dict[str, str]) -> None:
    px = img.load()
    cx = cy = 15.5
    # Level pips along the bottom outer bezel arc (52 deg .. 128 deg from +X axis).
    angles = [90.0] if level == 1 else [64.0 + (52.0 * i / (level - 1)) for i in range(level)]
    pip = base.hex_rgba(rim["pip"])
    pip_hi = base.hex_rgba(rim["pip_hi"])
    outline = base.hex_rgba("#0D0912")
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

    if level >= 3:
        # Crown gem notch at the top of the bezel.
        tx, ty = 15, 2
        px[tx, ty] = pip_hi
        px[tx + 1, ty] = pip
        px[tx, ty + 1] = pip
        px[tx + 1, ty + 1] = outline

    if level >= 4:
        # Four gilded/astral corner prongs gripping the medallion at diagonals.
        prong = base.hex_rgba("#FFE3A3" if level == 4 else "#FFC2DB")
        prong_mid = base.hex_rgba("#D99A3E" if level == 4 else "#E0539A")
        for deg in (45.0, 135.0, 225.0, 315.0):
            rad = math.radians(deg)
            for r, col in ((14.3, outline), (13.6, prong_mid), (12.9, prong)):
                x = int(round(cx + math.cos(rad) * r))
                y = int(round(cy + math.sin(rad) * r))
                if 0 <= x < SIZE and 0 <= y < SIZE:
                    px[x, y] = col

    if level >= 5:
        base.add_mythical_star(img)
        # Tiny outer astral sparks floating off the four cardinal tips.
        spark = base.hex_rgba("#FFE3EE" if level == 5 else rim["pip_hi"])
        shade = base.hex_rgba("#F45B9A" if level == 5 else rim["pip"])
        for x, y in ((15, 0), (31, 15), (0, 15)):
            px[x, y] = spark
        px[16, 0] = shade
        px[31, 16] = shade
        px[0, 16] = shade

    if level >= 6:
        # Relic VI & Transcendent VII: recolor diagonal prongs to this tier's metal and add side clamps.
        prong_hi = base.hex_rgba(rim["pip_hi"])
        prong_mid = base.hex_rgba(rim["pip"])
        for deg in (45.0, 135.0, 225.0, 315.0):
            rad = math.radians(deg)
            for r, col in ((14.3, outline), (13.6, prong_mid), (12.9, prong_hi)):
                x = int(round(cx + math.cos(rad) * r))
                y = int(round(cy + math.sin(rad) * r))
                if 0 <= x < SIZE and 0 <= y < SIZE:
                    px[x, y] = col
        for deg in (0.0, 180.0):
            rad = math.radians(deg)
            for r, col in ((13.4, prong_mid), (12.5, prong_hi)):
                x = int(round(cx + math.cos(rad) * r))
                y = int(round(cy + math.sin(rad) * r))
                for dy in (-1, 0, 1):
                    if 0 <= x < SIZE and 0 <= y + dy < SIZE:
                        px[x, y + dy] = col

    if level == 7:
        # Transcendent VII apex: four-point north star extension + diagonal orbiting motes.
        star_hi = base.hex_rgba("#FFFFFF")
        star_mid = base.hex_rgba("#9BF6FF")
        for x, y, col in ((15, 0, star_hi), (16, 0, star_hi), (15, 1, star_hi), (16, 1, star_mid),
                          (14, 2, star_mid), (17, 2, star_mid), (15, 31, star_mid), (16, 31, star_hi),
                          (3, 3, star_mid), (28, 3, star_mid), (3, 28, star_mid), (28, 28, star_mid)):
            px[x, y] = col


def render_rune(glyph: list[list[tuple[int, int, int, int] | None]], level: int) -> Image.Image:
    rim = TIER_RIMS[level]
    img = base.draw_medallion(**{k: v for k, v in rim.items() if k not in ("pip", "pip_hi")})
    px = img.load()
    for gy, row in enumerate(glyph):
        for gx, col in enumerate(row):
            if col is not None:
                px[5 + gx, 5 + gy] = col
    stamp_tier_hardware(img, level, rim)
    return img


def generate_all_runes() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    glyphs = extract_legacy_glyphs()
    glyphs.update(build_new_glyphs())
    glyphs.update(build_v030_glyphs())
    missing = [name for name in FAMILY_ORDER if name not in glyphs]
    if missing:
        raise RuntimeError(f"Missing glyphs for families: {missing}")

    scale = 4
    pad = 10
    cell = SIZE * scale + pad
    sheet = Image.new("RGBA", (7 * cell + pad, len(FAMILY_ORDER) * cell + pad), (18, 17, 24, 255))
    count = 0
    for row, family in enumerate(FAMILY_ORDER):
        for level in range(1, 8):
            rune_id = family if level == 1 else f"{family}_{level}"
            icon = render_rune(glyphs[family], level)
            icon.save(OUT_DIR / f"{rune_id}.png", optimize=True)
            big = icon.resize((SIZE * scale, SIZE * scale), Image.Resampling.NEAREST)
            sheet.alpha_composite(big, (pad + (level - 1) * cell, pad + row * cell))
            count += 1
    # Split contact sheet into two halves for crisp visual review.
    third_h = sheet.height // 3
    for part in range(3):
        y0 = part * third_h
        y1 = sheet.height if part == 2 else (part + 1) * third_h
        sheet.crop((0, y0, sheet.width, y1)).save(PREVIEW_DIR / f"runes_sheet_{part + 1}.png")
    print(f"Generated {count} leveled rune icons in {OUT_DIR}")


def main() -> None:
    generate_all_runes()
    generate_v030_chest_icons()


if __name__ == "__main__":
    main()
