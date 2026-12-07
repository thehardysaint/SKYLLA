"""Generates SKYLLA v0.2.1's polished high-resolution mod logo and pack icon.

Rendered at 1024x1024 and LANCZOS-downsampled to 256x256 (skylla_logo.png) and 256x256 (pack.png):
a beveled obsidian-amethyst octagonal relic framed by an eight-spoke constellation filigree (one node
per rune category) around a faceted crimson-to-violet SKYLLA rune.

Run with Pillow installed:
    python tools/generate_logo.py
"""
from __future__ import annotations

import math
import pathlib
from PIL import Image, ImageChops, ImageDraw, ImageFilter

SS_SIZE = 1024
OUT_LOGO = pathlib.Path("src/main/resources/skylla_logo.png")
OUT_PACK = pathlib.Path("src/main/resources/pack.png")
SQRT1_2 = math.sqrt(0.5)


def oct_points(cx: float, cy: float, r: float, rot_deg: float = 22.5) -> list[tuple[float, float]]:
    return [
        (cx + math.cos(math.radians(rot_deg + k * 45.0)) * r,
         cy + math.sin(math.radians(rot_deg + k * 45.0)) * r)
        for k in range(8)
    ]


def lerp(a: tuple[int, ...], b: tuple[int, ...], t: float) -> tuple[int, ...]:
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


def make_radial_glow(size: int, cx: float, cy: float, radius: float, color: tuple[int, int, int], peak: int) -> Image.Image:
    small = 256
    scale = small / size
    img = Image.new("RGBA", (small, small), (0, 0, 0, 0))
    px = img.load()
    scx, scy, sr = cx * scale, cy * scale, radius * scale
    for y in range(small):
        for x in range(small):
            d = math.hypot(x - scx, y - scy) / sr
            if d >= 1.0:
                continue
            a = (1.0 - d) ** 2.2
            px[x, y] = (*color, int(round(peak * a)))
    return img.resize((size, size), Image.Resampling.BILINEAR)


def draw_sparkle(layer: Image.Image, x: float, y: float, r: float, core: tuple[int, int, int, int],
                 ray: tuple[int, int, int, int]) -> None:
    d = ImageDraw.Draw(layer)
    d.polygon([(x, y - r), (x + r * 0.22, y - r * 0.22), (x + r, y), (x + r * 0.22, y + r * 0.22),
               (x, y + r), (x - r * 0.22, y + r * 0.22), (x - r, y), (x - r * 0.22, y - r * 0.22)],
              fill=ray)
    cr = r * 0.28
    d.ellipse((x - cr, y - cr, x + cr, y + cr), fill=core)


def build_emblem(size: int = SS_SIZE) -> Image.Image:
    s = size / 1024.0
    cx = cy = size * 0.5
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # 1. Outer astral aura (violet core halo with a crimson lower-right undertone).
    canvas.alpha_composite(make_radial_glow(size, cx, cy + 12 * s, 470 * s, (124, 58, 210), 115))
    canvas.alpha_composite(make_radial_glow(size, cx + 40 * s, cy + 90 * s, 340 * s, (220, 48, 96), 55))

    # 2. Outer octagon drop shadow.
    shadow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).polygon(oct_points(cx, cy + 16 * s, 452 * s), fill=(4, 2, 10, 200))
    canvas.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(14 * s)))

    # 3. Faceted octagonal stone body: per-edge shading gives a carved 3D bevel.
    body = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bd = ImageDraw.Draw(body)
    outer = oct_points(cx, cy, 452 * s)
    bd.polygon(outer, fill=(14, 10, 24, 255))
    mid_r = 432 * s
    inner_r = 356 * s
    mid = oct_points(cx, cy, mid_r)
    inner = oct_points(cx, cy, inner_r)
    bd.polygon(mid, fill=(48, 36, 72, 255))
    # Bevel quads between outer ring (452) and mid ring (432).
    for k in range(8):
        k2 = (k + 1) % 8
        ang = math.radians(22.5 + k * 45 + 22.5)
        light = -(math.cos(ang) + math.sin(ang)) / 2.0  # top-left lit
        base = (92, 72, 128) if light > 0.45 else (66, 50, 96) if light > -0.3 else (28, 20, 44)
        bd.polygon([outer[k], outer[k2], mid[k2], mid[k]], fill=(*base, 255))
        # Inner sloped bevel from mid ring down into the recessed dial.
        dark = lerp((36, 26, 54), (16, 12, 26), max(0.0, -light))
        hi = lerp((74, 56, 108), (36, 26, 54), max(0.0, -light))
        bd.polygon([mid[k], mid[k2], inner[k2], inner[k]], fill=(*((hi if light > 0 else dark)), 255))
    bd.polygon(inner, fill=(18, 13, 30, 255))

    # Subtle radial nebula inside the recessed dial.
    dial_glow = make_radial_glow(size, cx, cy, 355 * s, (86, 44, 148), 120)
    dial_mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(dial_mask).polygon(inner, fill=255)
    dial_glow.putalpha(ImageChops.multiply(dial_glow.getchannel("A"), dial_mask))
    body.alpha_composite(dial_glow)
    canvas.alpha_composite(body)

    # 4. Gilded rose-gold inner trim ring + tick marks.
    trim = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    td = ImageDraw.Draw(trim)
    td.line(inner + [inner[0]], fill=(214, 154, 190, 190), width=max(2, int(4 * s)), joint="curve")
    inner2 = oct_points(cx, cy, 342 * s)
    td.line(inner2 + [inner2[0]], fill=(110, 72, 148, 150), width=max(1, int(2 * s)), joint="curve")
    for k in range(32):
        a = math.radians(k * 11.25 - 90)
        r0 = (388 if k % 4 == 0 else 394) * s
        r1 = 408 * s
        col = (255, 216, 236, 235) if k % 4 == 0 else (168, 124, 210, 170)
        td.line([(cx + math.cos(a) * r0, cy + math.sin(a) * r0),
                 (cx + math.cos(a) * r1, cy + math.sin(a) * r1)],
                fill=col, width=max(2, int((4 if k % 4 == 0 else 2) * s)))
    canvas.alpha_composite(trim)

    # 5. Eight-spoke constellation filigree inside the dial (8 category nodes around the rim).
    web = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    wd = ImageDraw.Draw(web)
    cat_colors = [
        (217, 87, 99), (169, 123, 255), (240, 120, 60), (111, 183, 214),
        (124, 199, 255), (124, 227, 139), (158, 232, 226), (244, 154, 194),
    ]
    nodes = []
    ring_r = 318 * s
    for k in range(8):
        a = -math.pi / 2.0 + k * math.pi / 4.0
        nodes.append((cx + math.cos(a) * ring_r, cy + math.sin(a) * ring_r))
    for k in range(8):
        x0, y0 = nodes[k]
        x1, y1 = nodes[(k + 1) % 8]
        wd.line([(x0, y0), (x1, y1)], fill=(*cat_colors[k], 120), width=max(1, int(3 * s)))
        # Inner chord toward the sigil shoulder.
        a = -math.pi / 2.0 + (k + 0.5) * math.pi / 4.0
        ix, iy = cx + math.cos(a) * 205 * s, cy + math.sin(a) * 205 * s
        wd.line([(x0, y0), (ix, iy)], fill=(190, 150, 255, 55), width=max(1, int(2 * s)))
    for k, (nx, ny) in enumerate(nodes):
        nr = (13 if k % 2 == 0 else 10) * s
        halo = make_radial_glow(size, nx, ny, nr * 3.4, cat_colors[k], 150)
        web.alpha_composite(halo)
        wd.polygon([(nx, ny - nr), (nx + nr, ny), (nx, ny + nr), (nx - nr, ny)],
                   fill=(16, 10, 26, 255), outline=(*cat_colors[k], 255))
        cr = nr * 0.42
        wd.ellipse((nx - cr, ny - cr, nx + cr, ny + cr), fill=(245, 238, 255, 255))
    canvas.alpha_composite(web)

    # 6. Central faceted SKYLLA "S" sigil (crimson ruby top -> astral violet base).
    # Angular Nordic lightning-S ribbon on a 1024-grid, scaled around center.
    s_poly_local = [
        (-178, -212), (182, -212), (150, -118), (-64, -118), (-84, -86), (-70, -54),
        (138, -26), (178, 18), (162, 150), (98, 214), (-182, 214), (-150, 116),
        (52, 116), (74, 84), (58, 56), (-150, 26), (-186, -16), (-172, -152),
    ]
    s_poly = [(cx + x * s, cy + y * s) for x, y in s_poly_local]

    # Soft glow + hard offset shadow beneath the rune.
    rune_mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(rune_mask).polygon(s_poly, fill=255)
    outline_mask = rune_mask.filter(ImageFilter.MaxFilter(int(19 * s) | 1))
    rune_glow = Image.new("RGBA", (size, size), (160, 70, 255, 0))
    rune_glow.putalpha(rune_mask.filter(ImageFilter.GaussianBlur(28 * s)).point(lambda a: int(a * 0.55)))
    canvas.alpha_composite(rune_glow)
    dark_frame = Image.new("RGBA", (size, size), (8, 5, 16, 255))
    dark_frame.putalpha(outline_mask)
    canvas.alpha_composite(dark_frame)

    # Vertical gradient fill clipped to the rune mask.
    grad = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gd = ImageDraw.Draw(grad)
    top_y = cy - 214 * s
    bot_y = cy + 214 * s
    steps = 128
    for i in range(steps):
        t = i / (steps - 1)
        y0 = top_y + (bot_y - top_y) * (i / steps)
        y1 = top_y + (bot_y - top_y) * ((i + 1) / steps) + 1
        if t < 0.5:
            col = lerp((244, 74, 96, 255), (196, 40, 78, 255), t / 0.5)
        else:
            col = lerp((168, 52, 172, 255), (124, 68, 232, 255), (t - 0.5) / 0.5)
        gd.rectangle((cx - 220 * s, y0, cx + 220 * s, y1), fill=col)
    grad.putalpha(ImageChops.multiply(grad.getchannel("A"), rune_mask))
    canvas.alpha_composite(grad)

    # Facet shading + specular bevel highlights along top-left edges.
    bevel = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    bv = ImageDraw.Draw(bevel)
    bv.line(s_poly + [s_poly[0]], fill=(255, 190, 225, 210), width=max(2, int(5 * s)), joint="curve")
    # Dark lower-right inner shadow via shifted mask subtraction.
    shifted = ImageChops.offset(rune_mask, int(-6 * s), int(-7 * s))
    shade_mask = ImageChops.subtract(rune_mask, shifted).point(lambda a: int(a * 0.45))
    shade = Image.new("RGBA", (size, size), (32, 8, 52, 0))
    shade.putalpha(shade_mask)
    canvas.alpha_composite(shade)
    hi_mask = ImageChops.subtract(rune_mask, ImageChops.offset(rune_mask, int(5 * s), int(6 * s)))
    hi = Image.new("RGBA", (size, size), (255, 226, 244, 0))
    hi.putalpha(hi_mask.point(lambda a: int(a * 0.75)))
    canvas.alpha_composite(hi)
    canvas.alpha_composite(bevel)

    # 7. Radiant four-point astral star at the heart + crown star & micro-sparks.
    sparks = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    heart_glow = make_radial_glow(size, cx, cy, 95 * s, (255, 215, 245), 170)
    sparks.alpha_composite(heart_glow)
    draw_sparkle(sparks, cx, cy, 42 * s, (255, 255, 255, 255), (255, 224, 250, 235))
    draw_sparkle(sparks, cx, cy - 420 * s, 26 * s, (255, 248, 252, 255), (244, 110, 170, 235))
    for sx, sy, sr in ((-385, -165, 13), (390, -120, 11), (-368, 220, 10), (372, 250, 14), (-210, -345, 9)):
        draw_sparkle(sparks, cx + sx * s, cy + sy * s, sr * s, (255, 250, 255, 245), (205, 168, 255, 200))
    canvas.alpha_composite(sparks)
    return canvas


def main() -> None:
    emblem = build_emblem(SS_SIZE)
    logo = emblem.resize((256, 256), Image.Resampling.LANCZOS)
    pack = emblem.resize((256, 256), Image.Resampling.LANCZOS)
    OUT_LOGO.parent.mkdir(parents=True, exist_ok=True)
    logo.save(OUT_LOGO, optimize=True)
    pack.save(OUT_PACK, optimize=True)
    preview = Image.new("RGBA", (512, 512), (22, 20, 30, 255))
    preview.alpha_composite(emblem.resize((512, 512), Image.Resampling.LANCZOS))
    preview.save("/tmp/v021_logo_preview.png")
    print(f"Wrote {OUT_LOGO} (256x256) and {OUT_PACK} (256x256)")


if __name__ == "__main__":
    main()
