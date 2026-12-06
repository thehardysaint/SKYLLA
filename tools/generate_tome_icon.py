"""Generates the 16x16 Sealed Rune item sprite with strict symmetry assertions."""
from __future__ import annotations

import pathlib
from PIL import Image

PALETTE = {
    ".": (0, 0, 0, 0),
    "K": (0x0D, 0x0B, 0x12, 0xFF),
    "B": (0x3A, 0x32, 0x4B, 0xFF),
    "L": (0x5E, 0x4F, 0x7E, 0xFF),
    "S": (0x24, 0x1F, 0x31, 0xFF),
    "G": (0xF0, 0xB3, 0x5A, 0xFF),
    "R": (0xA9, 0x7B, 0xFF, 0xFF),
    "P": (0x8B, 0x5CF6, 0xFF),
    "M": (0xF2, 0xE8, 0xFF, 0xFF),
}

ROWS = [
    ".....KKKKKK.....",
    "...KKLLBBLLKK...",
    "..KLGSSSSSSGLK..",
    "..KGSSSSSSSSGK..",
    "..KSSRRSSRRSSK..",
    "..KSSSSPPSSSSK..",
    "..KSSSPMMPSSSK..",
    "..KPPMMMMMMPPK..",
    "..KPPMMMMMMPPK..",
    "..KSSSPMMPSSSK..",
    "..KSSSSPPSSSSK..",
    "..KSSRRSSRRSSK..",
    "..KGSSSSSSSSGK..",
    "..KLGSSSSSSGLK..",
    "...KKLLBBLLKK...",
    ".....KKKKKK.....",
]


def main() -> None:
    assert len(ROWS) == 16, f"expected 16 rows, got {len(ROWS)}"
    for i, row in enumerate(ROWS):
        assert len(row) == 16, f"row {i} width {len(row)} != 16: {row!r}"
        assert row == row[::-1], f"row {i} not horizontally symmetric: {row!r}"
        unknown = set(row) - set(PALETTE)
        assert not unknown, f"row {i} uses unknown palette chars {unknown}"

    out = pathlib.Path("src/main/resources/assets/skylla/textures/item/sealed_rune.png")
    out.parent.mkdir(parents=True, exist_ok=True)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(ROWS):
        for x, ch in enumerate(row):
            img.putpixel((x, y), PALETTE[ch])
    img.save(out)

    preview_dir = pathlib.Path("/home/user/.cache/skylla-tools/icon_previews")
    preview_dir.mkdir(parents=True, exist_ok=True)
    sheet = Image.new("RGBA", (256, 160), (0x16, 0x14, 0x1D, 0xFF))
    sheet.alpha_composite(img.resize((128, 128), Image.Resampling.NEAREST), (16, 16))
    medallion = Image.open("src/main/resources/assets/skylla/textures/gui/runes/aegis.png").convert("RGBA")
    sheet.alpha_composite(medallion.resize((128, 128), Image.Resampling.NEAREST), (160 - 16, 16))
    sheet.save(preview_dir / "v011_tome.png")
    print(f"Wrote {out} and {preview_dir / 'v011_tome.png'}")


if __name__ == "__main__":
    main()
