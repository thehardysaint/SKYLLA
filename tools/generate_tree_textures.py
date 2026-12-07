"""Deterministically generates SKYLLA v0.2.0 constellation skill-tree UI sprites.

Run with Pillow installed:
    python tools/generate_tree_textures.py

Outputs to src/main/resources/assets/skylla/textures/gui/tree/ and .../gui/categories/.
All tinted masks (soft_glow, oct_ring, oct_disc, sparkle) are white/light-gray so
RenderSystem shader tinting produces exact category/rarity/state colors at any zoom.
"""
from __future__ import annotations

import math
import pathlib
from PIL import Image, ImageDraw

TREE_DIR = pathlib.Path("src/main/resources/assets/skylla/textures/gui/tree")
CAT_DIR = pathlib.Path("src/main/resources/assets/skylla/textures/gui/categories")
SQRT1_2 = math.sqrt(0.5)


def oct_dist(dx: float, dy: float) -> float:
    """Matches tools/generate_rune_icons.py so rings align with 32x32 rune medallions."""
    return max(abs(dx), abs(dy), (abs(dx) + abs(dy)) * SQRT1_2)


def supersample_mask(size: int, ss: int, alpha_fn, color_fn=None) -> Image.Image:
    """Renders at size*ss and box-downsamples analytically for smooth anti-aliased edges."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    big = size * ss
    c = (big - 1) / 2.0
    scale = big / size
    inv = 1.0 / (ss * ss)
    for y in range(size):
        for x in range(size):
            acc_r = acc_g = acc_b = acc_a = 0.0
            for sy in range(ss):
                wy = (y * ss + sy - c) / scale
                for sx in range(ss):
                    wx = (x * ss + sx - c) / scale
                    a = alpha_fn(wx, wy)
                    if a <= 0.0:
                        continue
                    r, g, b = color_fn(wx, wy) if color_fn else (255, 255, 255)
                    acc_r += r * a
                    acc_g += g * a
                    acc_b += b * a
                    acc_a += a
            if acc_a > 0.0:
                a8 = min(255, int(round(acc_a * inv * 255.0)))
                premul = max(1e-6, acc_a)
                r8 = min(255, int(round(acc_r / premul)))
                g8 = min(255, int(round(acc_g / premul)))
                b8 = min(255, int(round(acc_b / premul)))
                px[x, y] = (r8, g8, b8, a8)
    return img


def gen_soft_glow() -> None:
    def alpha(dx: float, dy: float) -> float:
        # Radius normalized to [0, 1] at texture edge (half-size = 32).
        d = math.hypot(dx, dy) / 31.5
        if d >= 1.0:
            return 0.0
        # Smooth core -> falloff with zero derivative at the boundary (no visible square edge).
        core = max(0.0, 1.0 - d)
        return min(1.0, core * core * (0.35 + 0.65 * math.exp(-3.2 * d * d)))

    img = supersample_mask(64, 2, alpha)
    img.save(TREE_DIR / "soft_glow.png")


def gen_oct_ring() -> None:
    def alpha(dx: float, dy: float) -> float:
        d = oct_dist(dx, dy)
        if 25.6 <= d <= 30.2:
            return 1.0
        return 0.0

    def color(dx: float, dy: float) -> tuple[int, int, int]:
        d = oct_dist(dx, dy)
        # Bevel: bright top-left rim, slightly deeper bottom-right, dark 1px outer/inner keyline.
        if d > 29.4 or d < 26.4:
            return (175, 175, 185)
        if dx + dy < -6:
            return (255, 255, 255)
        if dx + dy > 10:
            return (205, 205, 215)
        return (236, 236, 244)

    supersample_mask(64, 4, alpha, color).save(TREE_DIR / "oct_ring.png")


def gen_oct_disc() -> None:
    def alpha(dx: float, dy: float) -> float:
        return 1.0 if oct_dist(dx, dy) <= 30.2 else 0.0

    supersample_mask(64, 4, alpha).save(TREE_DIR / "oct_disc.png")


def gen_sparkle() -> None:
    def alpha(dx: float, dy: float) -> float:
        ax, ay = abs(dx), abs(dy)
        # Four-point concave star: thin near tips, full in center.
        reach = 7.4
        if ax > reach or ay > reach:
            return 0.0
        arm = max(ax, ay)
        other = min(ax, ay)
        width = 1.65 * (1.0 - arm / reach) ** 1.35
        line = max(0.0, 1.0 - other / max(0.12, width)) * (1.0 - arm / reach) ** 0.45
        core = max(0.0, 1.0 - math.hypot(dx, dy) / 2.2)
        return min(1.0, max(line, core))

    supersample_mask(16, 4, alpha).save(TREE_DIR / "sparkle.png")


def gen_nexus_sigil() -> None:
    size = 64
    img = supersample_mask(
        size,
        3,
        lambda dx, dy: 1.0 if oct_dist(dx, dy) <= 30.5 else 0.0,
        lambda dx, dy: (14, 11, 22) if oct_dist(dx, dy) > 28.5 else (26, 20, 40),
    )
    draw = ImageDraw.Draw(img)
    cx = cy = 31.5
    # Outer twin rings (vertices at k*pi/4 with radius r match oct_dist exactly).
    for r, col in ((29.2, (120, 96, 168, 255)), (27.6, (72, 56, 108, 255)), (23.5, (66, 52, 98, 255))):
        pts = []
        for k in range(9):
            ang = (k % 8) * math.pi / 4.0
            pts.append((cx + math.cos(ang) * r, cy + math.sin(ang) * r))
        draw.line(pts, fill=col, width=1)
    # Eight-pointed astral star.
    for k in range(8):
        ang = k * math.pi / 4.0
        tip = 21 if k % 2 == 0 else 14
        left = ang - math.pi / 8.0
        right = ang + math.pi / 8.0
        pts = [
            (cx + math.cos(left) * 5.5, cy + math.sin(left) * 5.5),
            (cx + math.cos(ang) * tip, cy + math.sin(ang) * tip),
            (cx + math.cos(right) * 5.5, cy + math.sin(right) * 5.5),
        ]
        col = (199, 168, 255, 235) if k % 2 == 0 else (169, 123, 255, 210)
        draw.polygon(pts, fill=col)
    draw.ellipse((cx - 4.5, cy - 4.5, cx + 4.5, cy + 4.5), fill=(244, 232, 255, 255))
    draw.ellipse((cx - 2.0, cy - 2.0, cx + 2.0, cy + 2.0), fill=(169, 123, 255, 255))
    img.save(TREE_DIR / "nexus_sigil.png")


def gen_category_emblems() -> None:
    """Crisp 32x32 category sigils drawn at 4x supersampling."""
    ss = 4
    sz = 32 * ss
    specs = {
        "vitality": ((217, 87, 99, 255), (255, 178, 184, 255)),
        "soul": ((169, 123, 255, 255), (228, 210, 255, 255)),
        "fury": ((240, 120, 60, 255), (255, 210, 150, 255)),
        "bulwark": ((111, 183, 214, 255), (205, 240, 255, 255)),
        "storm": ((124, 199, 255, 255), (232, 247, 255, 255)),
        "venom": ((124, 227, 139, 255), (222, 255, 214, 255)),
        "gale": ((158, 232, 226, 255), (234, 255, 252, 255)),
        "astral": ((244, 154, 194, 255), (255, 228, 242, 255)),
    }
    for name, (main, hi) in specs.items():
        img = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        c = sz / 2.0

        def p(x: float, y: float) -> tuple[float, float]:
            return (c + x * ss, c + y * ss)

        if name == "vitality":
            # Crimson life-drop cradled by twin leaf arcs.
            drop = [p(0, -11), p(7.5, -1), p(7, 5), p(3.5, 9), p(0, 10.5),
                    p(-3.5, 9), p(-7, 5), p(-7.5, -1)]
            d.polygon(drop, fill=(16, 10, 18, 255))
            inner = [p(0, -8.5), p(5.5, -0.5), p(5, 4.5), p(0, 8.5), p(-5, 4.5), p(-5.5, -0.5)]
            d.polygon(inner, fill=main)
            d.polygon([p(0, -5.5), p(2.4, 0.5), p(0, 4.5), p(-2.4, 0.5)], fill=hi)
        elif name == "soul":
            # Six-faced astral soul star with crescent halo.
            for k in range(6):
                a = -math.pi / 2 + k * math.pi / 3
                pts = [p(math.cos(a - 0.35) * 3.2, math.sin(a - 0.35) * 3.2),
                       p(math.cos(a) * 11.5, math.sin(a) * 11.5),
                       p(math.cos(a + 0.35) * 3.2, math.sin(a + 0.35) * 3.2)]
                d.polygon(pts, fill=main if k % 2 == 0 else hi)
            d.ellipse((c - 3.4 * ss, c - 3.4 * ss, c + 3.4 * ss, c + 3.4 * ss), fill=(24, 16, 38, 255))
            d.ellipse((c - 1.8 * ss, c - 1.8 * ss, c + 1.8 * ss, c + 1.8 * ss), fill=hi)
        elif name == "fury":
            # Crossed ember cleaver + flame crest.
            d.polygon([p(-8, 9), p(-2, -11), p(2, -11), p(-3, 9)], fill=(16, 10, 14, 255))
            d.polygon([p(-6.5, 8), p(-1.5, -10), p(0.8, -10), p(-4.5, 8)], fill=main)
            flame = [p(3, -11), p(9, -3), p(8, 4), p(4, 9), p(1, 5), p(5, 1), p(2, -3)]
            d.polygon(flame, fill=main)
            d.polygon([p(4, -6), p(7, -1), p(5, 5), p(3.5, 2)], fill=hi)
        elif name == "bulwark":
            # Bastion shield with crenellated crown.
            shield = [p(-9, -9), p(-3, -9), p(-3, -6.5), p(3, -6.5), p(3, -9), p(9, -9),
                      p(8.5, 2), p(5, 7.5), p(0, 11), p(-5, 7.5), p(-8.5, 2)]
            d.polygon(shield, fill=(12, 16, 22, 255))
            inner = [p(-7, -6.5), p(-2, -6.5), p(-2, -4.5), p(2, -4.5), p(2, -6.5), p(7, -6.5),
                     p(6.5, 1.5), p(3.8, 6), p(0, 8.8), p(-3.8, 6), p(-6.5, 1.5)]
            d.polygon(inner, fill=main)
            d.polygon([p(-1.5, -3.5), p(1.5, -3.5), p(1.5, 5.5), p(0, 7), p(-1.5, 5.5)], fill=hi)
        elif name == "storm":
            # Forked lightning bolt striking through a ringed storm halo.
            d.ellipse((c - 10.5 * ss, c - 10.5 * ss, c + 10.5 * ss, c + 10.5 * ss),
                      outline=main, width=max(2, int(1.3 * ss)))
            bolt = [p(2.5, -12), p(-6.5, 1.5), p(-1.0, 1.5), p(-3.5, 12),
                    p(7.0, -2.0), p(1.5, -2.0), p(5.0, -12)]
            d.polygon(bolt, fill=(10, 18, 28, 255))
            inner = [p(2.0, -9.5), p(-4.2, 0.2), p(0.8, 0.2), p(-1.8, 8.8),
                     p(4.8, -0.8), p(0.2, -0.8), p(3.4, -9.5)]
            d.polygon(inner, fill=main)
            d.polygon([p(2.2, -8.5), p(-1.8, -0.8), p(1.6, -0.8), p(0.4, 4.5), p(3.0, -8.5)], fill=hi)
        elif name == "venom":
            # Emerald venom fang cradling a toxic drop above twin leaves.
            fang = [p(-8.5, -10), p(0, -6.5), p(8.5, -10), p(6, -1), p(2.5, 5.5), p(0, 10.5),
                    p(-2.5, 5.5), p(-6, -1)]
            d.polygon(fang, fill=(10, 22, 14, 255))
            inner = [p(-6.0, -7.5), p(0, -4.5), p(6.0, -7.5), p(4.0, -0.5), p(0, 8.0), p(-4.0, -0.5)]
            d.polygon(inner, fill=main)
            d.polygon([p(0, -3.0), p(2.6, 1.0), p(0, 5.5), p(-2.6, 1.0)], fill=hi)
        elif name == "gale":
            # Swept wing feather riding three teal wind ribbons.
            feather = [p(-9, 9), p(-3, -6), p(6, -11), p(9, -8), p(4, 1), p(-6, 10)]
            d.polygon(feather, fill=(12, 22, 24, 255))
            d.polygon([p(-7, 7.5), p(-2, -5), p(6.5, -9.5), p(3, 0)], fill=main)
            d.line([p(-8, 10), p(6, -8)], fill=hi, width=max(2, int(1.1 * ss)))
            for off, span in ((3.5, 8.5), (7.0, 6.0)):
                d.arc((c - span * ss, c + (off - 4) * ss, c + span * ss, c + (off + 2) * ss),
                      start=195, end=345, fill=hi, width=max(2, int(1.1 * ss)))
        else:
            # Eight-point astral star inside a tilted planetary orbit.
            d.ellipse((c - 11.5 * ss, c - 4.5 * ss, c + 11.5 * ss, c + 4.5 * ss),
                      outline=main, width=max(2, int(1.2 * ss)))
            for k in range(8):
                a = -math.pi / 2 + k * math.pi / 4
                tip = 11.0 if k % 2 == 0 else 6.0
                d.polygon([p(math.cos(a - 0.4) * 2.4, math.sin(a - 0.4) * 2.4),
                           p(math.cos(a) * tip, math.sin(a) * tip),
                           p(math.cos(a + 0.4) * 2.4, math.sin(a + 0.4) * 2.4)],
                          fill=main if k % 2 == 0 else hi)
            d.ellipse((c - 2.2 * ss, c - 2.2 * ss, c + 2.2 * ss, c + 2.2 * ss), fill=(30, 14, 26, 255))
            d.ellipse((c - 1.2 * ss, c - 1.2 * ss, c + 1.2 * ss, c + 1.2 * ss), fill=hi)

        out = img.resize((32, 32), Image.Resampling.LANCZOS)
        out.save(CAT_DIR / f"{name}.png")


def main() -> None:
    TREE_DIR.mkdir(parents=True, exist_ok=True)
    CAT_DIR.mkdir(parents=True, exist_ok=True)
    gen_soft_glow()
    gen_oct_ring()
    gen_oct_disc()
    gen_sparkle()
    gen_nexus_sigil()
    gen_category_emblems()
    print("Generated 5 tree sprites + 8 category emblems.")


if __name__ == "__main__":
    main()
