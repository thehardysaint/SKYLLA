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

ROOT = pathlib.Path(__file__).resolve().parent.parent
TREE_DIR = ROOT / "src/main/resources/assets/skylla/textures/gui/tree"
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
        "ember": ((255, 138, 92, 255), (255, 226, 170, 255)),
        "chronos": ((244, 214, 122, 255), (255, 246, 205, 255)),
        "void": ((155, 123, 224, 255), (226, 206, 255, 255)),
        "tide": ((94, 196, 232, 255), (210, 246, 255, 255)),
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
        elif name == "astral":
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
        elif name == "ember":
            # Triple-tongued phoenix flame cradling a white-hot ember core.
            outer = [p(0, -12), p(3.5, -6.5), p(6.5, -9.0), p(9.5, -2.0), p(9.0, 4.5),
                     p(5.0, 9.5), p(0, 11.0), p(-5.0, 9.5), p(-9.0, 4.5), p(-9.5, -1.5),
                     p(-6.0, -6.5), p(-4.0, -2.5), p(-2.0, -7.5)]
            d.polygon(outer, fill=(28, 12, 10, 255))
            mid = [p(0.5, -9.0), p(3.5, -4.5), p(6.0, -6.0), p(7.5, -0.5), p(6.5, 4.5),
                   p(3.5, 8.0), p(0, 9.0), p(-3.8, 7.8), p(-6.8, 4.0), p(-7.0, -0.5),
                   p(-4.0, -3.5), p(-3.0, 0.5), p(-1.0, -4.5)]
            d.polygon(mid, fill=main)
            core = [p(1.0, -3.5), p(4.2, 1.5), p(3.0, 6.0), p(0, 7.2), p(-3.0, 5.5),
                    p(-3.8, 2.0), p(-1.2, -1.5), p(-0.5, 2.0)]
            d.polygon(core, fill=hi)
        elif name == "chronos":
            # Hourglass suspended inside an arc-broken chronal dial.
            d.arc((c - 11.0 * ss, c - 11.0 * ss, c + 11.0 * ss, c + 11.0 * ss),
                  start=-70, end=95, fill=main, width=max(2, int(1.4 * ss)))
            d.arc((c - 11.0 * ss, c - 11.0 * ss, c + 11.0 * ss, c + 11.0 * ss),
                  start=110, end=250, fill=hi, width=max(2, int(1.1 * ss)))
            d.polygon([p(-6.0, -9.5), p(6.0, -9.5), p(6.0, -6.5), p(1.6, 0.0),
                       p(6.0, 6.5), p(6.0, 9.5), p(-6.0, 9.5), p(-6.0, 6.5),
                       p(-1.6, 0.0), p(-6.0, -6.5)], fill=(22, 18, 12, 255))
            d.polygon([p(-4.5, -8.0), p(4.5, -8.0), p(0.8, -2.0), p(0.0, -0.8),
                       p(-0.8, -2.0)], fill=hi)
            d.polygon([p(-4.5, 8.0), p(4.5, 8.0), p(2.2, 4.8), p(0.0, 1.8), p(-2.2, 4.8)], fill=main)
            d.polygon([p(0.0, -0.5), p(1.2, 3.2), p(-1.2, 3.2)], fill=hi)
        elif name == "void":
            # Eclipsed singularity disc inside a tilted violet accretion ring.
            d.ellipse((c - 12.0 * ss, c - 4.8 * ss, c + 12.0 * ss, c + 4.8 * ss),
                      outline=main, width=max(2, int(1.3 * ss)))
            d.ellipse((c - 7.2 * ss, c - 7.2 * ss, c + 7.2 * ss, c + 7.2 * ss), fill=main)
            d.ellipse((c - 5.4 * ss, c - 5.4 * ss, c + 5.4 * ss, c + 5.4 * ss), fill=(10, 7, 18, 255))
            d.polygon([p(0, -4.2), p(1.4, -1.4), p(4.2, 0), p(1.4, 1.4),
                       p(0, 4.2), p(-1.4, 1.4), p(-4.2, 0), p(-1.4, -1.4)], fill=hi)
        else:
            # Abyssal tide trident crest over a curling leviathan wave.
            wave = [p(-11.0, 5.5), p(-7.5, 1.5), p(-3.0, 0.5), p(1.5, 2.5), p(5.5, 5.5),
                    p(9.5, 5.0), p(11.0, 2.5), p(10.5, 7.5), p(5.5, 10.0), p(-1.0, 10.0),
                    p(-7.5, 8.5)]
            d.polygon(wave, fill=(10, 20, 30, 255))
            inner_wave = [p(-9.5, 6.0), p(-6.5, 3.0), p(-3.0, 2.5), p(1.0, 4.0), p(5.0, 7.0),
                          p(8.5, 6.8), p(6.0, 8.5), p(-1.0, 8.8), p(-6.5, 7.5)]
            d.polygon(inner_wave, fill=main)
            d.polygon([p(-6.5, -9.5), p(-3.5, -4.5), p(-1.2, -5.5), p(-1.2, -11.0),
                       p(1.2, -11.0), p(1.2, -5.5), p(3.5, -4.5), p(6.5, -9.5),
                       p(5.5, -2.0), p(1.2, -1.0), p(1.2, 3.0), p(-1.2, 3.0),
                       p(-1.2, -1.0), p(-5.5, -2.0)], fill=main)
            d.polygon([p(-0.5, -9.5), p(0.5, -9.5), p(0.5, 1.5), p(-0.5, 1.5)], fill=hi)

        out = img.resize((32, 32), Image.Resampling.LANCZOS)
        out.save(CAT_DIR / f"{name}.png")


def _hash2(ix: int, iy: int, seed: int = 1337) -> float:
    h = (ix * 0x8DA6B343) ^ (iy * 0xD8163841) ^ (seed * 0xCB1AB31F)
    h &= 0xFFFFFFFF
    h ^= h >> 15
    h = (h * 0x2C1B3C6D) & 0xFFFFFFFF
    h ^= h >> 12
    h = (h * 0x297A2D39) & 0xFFFFFFFF
    h ^= h >> 15
    return (h & 0xFFFFFF) / float(0x1000000)


def _value_noise(x: float, y: float, seed: int) -> float:
    ix, iy = math.floor(x), math.floor(y)
    fx, fy = x - ix, y - iy
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    a = _hash2(ix, iy, seed)
    b = _hash2(ix + 1, iy, seed)
    c = _hash2(ix, iy + 1, seed)
    d = _hash2(ix + 1, iy + 1, seed)
    return (a * (1.0 - ux) + b * ux) * (1.0 - uy) + (c * (1.0 - ux) + d * ux) * uy


def _fbm(x: float, y: float, seed: int, octaves: int = 4) -> float:
    total = 0.0
    amp = 0.5
    norm = 0.0
    freq = 1.0
    for o in range(octaves):
        total += amp * _value_noise(x * freq, y * freq, seed + o * 101)
        norm += amp
        amp *= 0.5
        freq *= 2.03
    return total / norm


def gen_nebula_veil() -> None:
    """256x256 domain-warped cosmic gas veil: wispy filaments, dark voids, guaranteed zero border alpha."""
    size = 256
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    half = size / 2.0
    for y in range(size):
        ny = (y + 0.5 - half) / half
        for x in range(size):
            nx = (x + 0.5 - half) / half
            r = math.hypot(nx, ny)
            if r >= 0.98:
                continue
            # Smooth radial window: 1 inside 0.30, 0 at 0.98 (no visible square boundary ever).
            t = min(1.0, max(0.0, (0.98 - r) / 0.68))
            envelope = t * t * (3.0 - 2.0 * t)
            u = nx * 2.1 + 3.7
            v = ny * 2.1 + 8.1
            wx = _fbm(u * 0.85 + 1.3, v * 0.85 + 9.2, 71, 3)
            wy = _fbm(u * 0.85 + 8.3, v * 0.85 + 2.8, 193, 3)
            density = _fbm(u + 2.4 * (wx - 0.5), v + 2.4 * (wy - 0.5), 557, 5)
            # Ridged filament channel gives sharp luminous gas veins between deep pockets of void.
            ridge = 1.0 - abs(density * 2.0 - 1.0)
            filament = (ridge ** 2.6) * (0.35 + 0.65 * density)
            veil = max(0.0, density - 0.30) / 0.70
            alpha = envelope * min(1.0, 0.28 * veil + 0.95 * filament)
            if alpha < 0.004:
                continue
            lum = int(round(195 + 60 * min(1.0, filament * 1.4)))
            px[x, y] = (lum, lum, min(255, lum + 3), int(round(min(1.0, alpha) * 255.0)))
    img.save(TREE_DIR / "nebula_veil.png")


def gen_star_dust() -> None:
    """32x32 luminous star with subtle 4-point diffraction spikes for bright background stars."""
    def alpha(dx: float, dy: float) -> float:
        r2 = dx * dx + dy * dy
        core = math.exp(-r2 / 1.35)
        halo = 0.22 * math.exp(-r2 / 9.0)
        ax, ay = abs(dx), abs(dy)
        reach = 13.5
        spike_h = 0.0
        if ax < reach:
            w = 0.42 * (1.0 - ax / reach) ** 0.8 + 0.06
            spike_h = max(0.0, 1.0 - ay / w) * (1.0 - ax / reach) ** 1.7
        spike_v = 0.0
        if ay < reach:
            w = 0.42 * (1.0 - ay / reach) ** 0.8 + 0.06
            spike_v = max(0.0, 1.0 - ax / w) * (1.0 - ay / reach) ** 1.7
        return min(1.0, core + halo + 0.55 * max(spike_h, spike_v))

    supersample_mask(32, 2, alpha).save(TREE_DIR / "star_dust.png")


def _seg_dist(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    vx, vy = bx - ax, by - ay
    wx, wy = px - ax, py - ay
    vv = vx * vx + vy * vy
    t = 0.0 if vv <= 1e-9 else max(0.0, min(1.0, (wx * vx + wy * vy) / vv))
    return math.hypot(px - (ax + vx * t), py - (ay + vy * t))


def _stroke_alpha(dist: float, half_width: float) -> float:
    return max(0.0, min(1.0, half_width - dist + 0.5))


def gen_halo_rune() -> None:
    """256x256 eldritch summoning halo: ticked double ring, segmented arcs, glyph band, {8/3} octagram."""
    size = 256
    ss = 2
    # Precompute static line segments once (world units in [-128, 128]).
    segments: list[tuple[float, float, float, float, float, float]] = []  # ax, ay, bx, by, half_w, strength

    def add_poly(pts: list[tuple[float, float]], half_w: float, strength: float, closed: bool = True) -> None:
        n = len(pts)
        limit = n if closed else n - 1
        for i in range(limit):
            ax, ay = pts[i]
            bx, by = pts[(i + 1) % n]
            segments.append((ax, ay, bx, by, half_w, strength))

    # Segmented middle arc ring at r=106 (16 arcs, alternating long/short gaps).
    for k in range(16):
        a0 = k * math.tau / 16.0 + 0.035
        span = math.tau / 16.0 - (0.09 if k % 2 == 0 else 0.16)
        pts = [(math.cos(a0 + span * s / 6.0) * 106.0, math.sin(a0 + span * s / 6.0) * 106.0) for s in range(7)]
        add_poly(pts, 0.85, 0.95, closed=False)

    # Inner interlocked {8/3} octagram at r=80 + secondary rotated square web at r=68.
    oct_pts = [(math.cos(k * math.tau / 8.0) * 80.0, math.sin(k * math.tau / 8.0) * 80.0) for k in range(8)]
    star_order = [(k * 3) % 8 for k in range(8)]
    add_poly([oct_pts[i] for i in star_order], 0.75, 0.82)
    sq_a = [(math.cos(k * math.tau / 4.0 + 0.2) * 66.0, math.sin(k * math.tau / 4.0 + 0.2) * 66.0) for k in range(4)]
    sq_b = [(math.cos(k * math.tau / 4.0 + math.pi / 4.0 - 0.2) * 66.0,
             math.sin(k * math.tau / 4.0 + math.pi / 4.0 - 0.2) * 66.0) for k in range(4)]
    add_poly(sq_a, 0.60, 0.55)
    add_poly(sq_b, 0.60, 0.55)

    # Eight spokes linking r=52 inner ring to octagram tips.
    for k in range(8):
        ang = k * math.tau / 8.0
        segments.append((math.cos(ang) * 52.0, math.sin(ang) * 52.0,
                         math.cos(ang) * 80.0, math.sin(ang) * 80.0, 0.65, 0.75))

    # 24 procedural runic glyphs in band r=88..99.
    for g in range(24):
        ang = (g + 0.5) * math.tau / 24.0
        ca, sa = math.cos(ang), math.sin(ang)

        def local(rad: float, tan: float) -> tuple[float, float]:
            return (ca * rad - sa * tan, sa * rad + ca * tan)

        kind = g % 4
        if kind == 0:
            pts = [local(88.5, -2.6), local(98.0, 0.0), local(88.5, 2.6)]
            add_poly(pts, 0.65, 0.9, closed=True)
        elif kind == 1:
            add_poly([local(89.0, -2.2), local(97.5, -2.2)], 0.65, 0.85, closed=False)
            add_poly([local(89.0, 2.2), local(97.5, 2.2)], 0.65, 0.85, closed=False)
            add_poly([local(93.2, -2.2), local(93.2, 2.2)], 0.65, 0.85, closed=False)
        elif kind == 2:
            add_poly([local(89.0, 0.0), local(98.0, 0.0)], 0.7, 0.9, closed=False)
            add_poly([local(93.5, -2.8), local(98.0, 0.0), local(93.5, 2.8)], 0.65, 0.9, closed=False)
        else:
            add_poly([local(90.0, -2.5), local(96.5, 0.0), local(90.0, 2.5), local(93.5, 0.0)], 0.65, 0.85)

    def alpha(dx: float, dy: float) -> float:
        r = math.hypot(dx, dy)
        if r < 49.0 or r > 125.5:
            return 0.0
        a = 0.0
        # Outer double ring at r=121.5 and r=115.0.
        a = max(a, _stroke_alpha(abs(r - 121.5), 0.85))
        a = max(a, _stroke_alpha(abs(r - 115.0), 0.65) * 0.85)
        # 48 radial ticks between 115 and 121.5.
        ang = math.atan2(dy, dx)
        if 115.0 <= r <= 121.5:
            sector = (ang % math.tau) / math.tau * 48.0
            frac = abs(sector - round(sector))
            k = int(round(sector)) % 48
            tick_r0 = 115.0 if k % 8 == 0 else (116.4 if k % 4 == 0 else 118.0)
            if r >= tick_r0 and frac * (math.tau * r / 48.0) < 0.65:
                a = max(a, 0.95)
        # Inner hairline ring at r=52 and glyph-band guide at r=85.5.
        a = max(a, _stroke_alpha(abs(r - 52.0), 0.65) * 0.8)
        a = max(a, _stroke_alpha(abs(r - 85.5), 0.40) * 0.45)
        # Bounding-box reject for segment strokes.
        for ax, ay, bx, by, hw, strength in segments:
            pad = hw + 1.0
            if dx < min(ax, bx) - pad or dx > max(ax, bx) + pad or dy < min(ay, by) - pad or dy > max(ay, by) + pad:
                continue
            a = max(a, _stroke_alpha(_seg_dist(dx, dy, ax, ay, bx, by), hw) * strength)
        return a

    supersample_mask(size, ss, alpha).save(TREE_DIR / "halo_rune.png")


def gen_corona_spikes() -> None:
    """128x128 Mythical-V thorned corona: 8 long barbed rays + 8 short needles around an open center."""
    main_rays = []
    barb_segs = []
    for k in range(8):
        for ang, r1, w0 in ((k * math.tau / 8.0, 61.0, 4.6), ((k + 0.5) * math.tau / 8.0, 50.0, 2.8)):
            main_rays.append((ang, 38.0, r1, w0))
            ca, sa = math.cos(ang), math.sin(ang)
            tx, ty = -sa, ca
            rb = 38.0 + (r1 - 38.0) * 0.42
            for sign in (-1.0, 1.0):
                bx, by = ca * rb + tx * sign * w0 * 0.45, sa * rb + ty * sign * w0 * 0.45
                ex = ca * (rb + (r1 - 38.0) * 0.24) + tx * sign * w0 * 1.9
                ey = sa * (rb + (r1 - 38.0) * 0.24) + ty * sign * w0 * 1.9
                barb_segs.append((bx, by, ex, ey))

    def alpha(dx: float, dy: float) -> float:
        r = math.hypot(dx, dy)
        if r < 34.5 or r > 62.5:
            return 0.0
        # Serrated crown base ring 37..42 with 16 inner teeth.
        ang = math.atan2(dy, dx)
        teeth = 0.5 + 0.5 * math.cos(ang * 16.0)
        crown_edge = 39.8 + 1.8 * teeth
        a = 0.0
        if 37.0 <= r <= crown_edge:
            edge_fade = min(1.0, (r - 37.0) / 0.8) * min(1.0, (crown_edge - r) / 0.8 + 0.35)
            a = max(a, min(1.0, edge_fade))
        a = max(a, _stroke_alpha(abs(r - 37.5), 0.75))
        for rang, r0, r1, w0 in main_rays:
            ca, sa = math.cos(rang), math.sin(rang)
            along = dx * ca + dy * sa
            if along < r0 or along > r1 + 0.5:
                continue
            perp = abs(-dx * sa + dy * ca)
            t = min(1.0, max(0.0, (along - r0) / (r1 - r0)))
            width = w0 * ((1.0 - t) ** 1.15)
            if perp <= width + 0.5:
                a = max(a, _stroke_alpha(perp - width * 0.5, max(0.25, width * 0.5)) * (1.0 - 0.35 * t))
        for bx, by, ex, ey in barb_segs:
            if abs(dx - (bx + ex) * 0.5) > 8 or abs(dy - (by + ey) * 0.5) > 8:
                continue
            d = _seg_dist(dx, dy, bx, by, ex, ey)
            a = max(a, _stroke_alpha(d, 0.75) * 0.85)
        return min(1.0, a)

    supersample_mask(128, 3, alpha).save(TREE_DIR / "corona_spikes.png")


def gen_corona_relic() -> None:
    """128x128 Relic-VI solar corona: 12 curved flame petals + ember bead ring around an open center."""
    petals = []
    for k in range(12):
        base = k * math.tau / 12.0
        tip_r = 61.5 if k % 2 == 0 else 55.5
        petals.append((base, 37.5, tip_r, 5.2 if k % 2 == 0 else 3.6, 0.22))

    def alpha(dx: float, dy: float) -> float:
        r = math.hypot(dx, dy)
        if r < 34.5 or r > 62.8:
            return 0.0
        ang = math.atan2(dy, dx)
        a = _stroke_alpha(abs(r - 37.2), 0.95)
        # Inner scalloped flame collar.
        collar = 40.0 + 1.4 * (0.5 + 0.5 * math.cos(ang * 24.0))
        if 37.5 <= r <= collar:
            a = max(a, 0.75 * min(1.0, (collar - r) / 0.9 + 0.25))
        for base, r0, r1, w0, twist in petals:
            # Curved petal: angle sweeps slightly outward like a solar prominence.
            if r < r0 - 0.5 or r > r1 + 0.5:
                continue
            t = min(1.0, max(0.0, (r - r0) / (r1 - r0)))
            ca = base + twist * (t * t)
            da = (ang - ca + math.pi) % math.tau - math.pi
            perp = abs(da) * r
            width = w0 * (math.sin(math.pi * min(0.98, t * 0.85 + 0.12)) ** 0.9) * (1.0 - 0.35 * t)
            if perp <= width + 0.6:
                a = max(a, _stroke_alpha(perp - width * 0.45, max(0.3, width * 0.45)) * (1.0 - 0.25 * t))
        # Twelve ember beads at r=43.5 between petals.
        for k in range(12):
            ba = (k + 0.5) * math.tau / 12.0
            bx, by = math.cos(ba) * 43.5, math.sin(ba) * 43.5
            if abs(dx - bx) <= 2.2 and abs(dy - by) <= 2.2:
                d = math.hypot(dx - bx, dy - by)
                a = max(a, _stroke_alpha(d, 1.05))
        return min(1.0, a)

    supersample_mask(128, 3, alpha).save(TREE_DIR / "corona_relic.png")


def gen_corona_transcendent() -> None:
    """128x128 Transcendent-VII celestial starburst: 6 long lances + 6 short prisms + {6/2} hexagram."""
    lances = [(k * math.tau / 12.0, 38.0, 62.5 if k % 2 == 0 else 52.0,
               3.4 if k % 2 == 0 else 2.2) for k in range(12)]
    hexa_tris = []
    for offset in (0.0, math.pi / 3.0):
        pts = [(math.cos(offset + j * math.tau / 3.0) * 49.0,
                math.sin(offset + j * math.tau / 3.0) * 49.0) for j in range(3)]
        hexa_tris.extend((pts[j][0], pts[j][1], pts[(j + 1) % 3][0], pts[(j + 1) % 3][1]) for j in range(3))

    def alpha(dx: float, dy: float) -> float:
        r = math.hypot(dx, dy)
        if r < 34.0 or r > 63.5:
            return 0.0
        a = _stroke_alpha(abs(r - 37.5), 0.65) * 0.85
        a = max(a, _stroke_alpha(abs(r - 40.5), 0.45) * 0.55)
        for x0, y0, x1, y1 in hexa_tris:
            if abs(dx - (x0 + x1) * 0.5) > 26 or abs(dy - (y0 + y1) * 0.5) > 26:
                continue
            a = max(a, _stroke_alpha(_seg_dist(dx, dy, x0, y0, x1, y1), 0.55) * 0.70)
        for rang, r0, r1, w0 in lances:
            ca, sa = math.cos(rang), math.sin(rang)
            along = dx * ca + dy * sa
            if along < r0 or along > r1 + 0.5:
                continue
            perp = abs(-dx * sa + dy * ca)
            t = (along - r0) / (r1 - r0)
            # Diamond-lance profile: widens slightly then tapers to a needle tip.
            prof = math.sin(math.pi * min(1.0, t * 0.85 + 0.15)) if t < 0.35 else (1.0 - t) / 0.65
            width = w0 * max(0.0, prof)
            if perp <= width + 0.5:
                a = max(a, _stroke_alpha(perp - width * 0.4, max(0.25, width * 0.5)) * (1.0 - 0.2 * t))
        return min(1.0, a)

    supersample_mask(128, 3, alpha).save(TREE_DIR / "corona_transcendent.png")


def gen_corona_apex() -> None:
    """128x128 v0.3.1 apex corona for VIII Ascendant / IX Sovereign / X Eternal.

    Heavier than the Transcendent hexagram: 16 long lances (every other one doubled), a triple orbital
    band, and a 16-point prism star — so the three apex tiers read as denser metal than VII at any zoom.
    Tint is applied per-tier in SkillTreeView (gold / violet / jade).
    """
    lances = [(k * math.tau / 16.0, 40.0, 63.0 if k % 2 == 0 else 55.0,
               3.8 if k % 2 == 0 else 2.6) for k in range(16)]
    bands = (36.5, 40.0, 43.5)
    star16 = [(math.cos(k * math.tau / 16.0) * (60.0 if k % 2 == 0 else 44.0),
               math.sin(k * math.tau / 16.0) * (60.0 if k % 2 == 0 else 44.0)) for k in range(16)]

    def alpha(dx: float, dy: float) -> float:
        r = math.hypot(dx, dy)
        if r < 33.0 or r > 63.8:
            return 0.0
        a = 0.0
        for idx, band in enumerate(bands):
            a = max(a, _stroke_alpha(abs(r - band), 0.62) * (0.92 - 0.14 * idx))
        # 16-point prism star chords.
        for k in range(16):
            x0, y0 = star16[k]
            x1, y1 = star16[(k + 1) % 16]
            if abs(dx - (x0 + x1) * 0.5) > 26 or abs(dy - (y0 + y1) * 0.5) > 26:
                continue
            a = max(a, _stroke_alpha(_seg_dist(dx, dy, x0, y0, x1, y1), 0.5) * 0.62)
        for rang, r0, r1, w0 in lances:
            ca, sa = math.cos(rang), math.sin(rang)
            along = dx * ca + dy * sa
            if along < r0 or along > r1 + 0.5:
                continue
            perp = abs(-dx * sa + dy * ca)
            t = (along - r0) / (r1 - r0)
            prof = math.sin(math.pi * min(1.0, t * 0.8 + 0.2)) if t < 0.4 else (1.0 - t) / 0.6
            width = w0 * max(0.0, prof)
            if perp <= width + 0.5:
                a = max(a, _stroke_alpha(perp - width * 0.35, max(0.25, width * 0.5)) * (1.0 - 0.15 * t))
        return min(1.0, a)

    supersample_mask(128, 3, alpha).save(TREE_DIR / "corona_apex.png")


def gen_ring_keystone() -> None:
    """64x64 ascended double-octagon keystone rim with four cardinal lozenge studs."""
    def alpha(dx: float, dy: float) -> float:
        d = oct_dist(dx, dy)
        ax, ay = abs(dx), abs(dy)
        a = 0.0
        if 26.0 <= d <= 30.6:
            a = 1.0
        elif 22.8 <= d <= 24.2:
            a = 0.85
        # Cardinal diamond studs protruding to r=31.8 on both axes.
        for cx, cy in ((0.0, 29.0), (0.0, -29.0), (29.0, 0.0), (-29.0, 0.0)):
            if abs(dx - cx) <= 3.6 and abs(dy - cy) <= 3.6:
                md = abs(dx - cx) + abs(dy - cy)
                if md <= 3.2:
                    a = max(a, min(1.0, 3.2 - md + 0.6))
        return a

    def color(dx: float, dy: float) -> tuple[int, int, int]:
        d = oct_dist(dx, dy)
        if d > 29.5 or d < 23.6:
            return (185, 185, 198)
        return (255, 255, 255) if dx + dy < 4 else (214, 214, 228)

    supersample_mask(64, 4, alpha, color).save(TREE_DIR / "ring_keystone.png")


def gen_rune_reticle() -> None:
    """64x64 precision selection reticle: four octagonal corner brackets + cardinal diamond ticks."""
    corners: list[tuple[float, float, float, float]] = []
    for sx in (-1.0, 1.0):
        for sy in (-1.0, 1.0):
            # L-bracket with 45-degree chamfered outer corner at (+/-28, +/-28).
            corners.append((sx * 18.0, sy * 28.5, sx * 24.5, sy * 28.5))
            corners.append((sx * 24.5, sy * 28.5, sx * 28.5, sy * 24.5))
            corners.append((sx * 28.5, sy * 24.5, sx * 28.5, sy * 18.0))

    def alpha(dx: float, dy: float) -> float:
        ax, ay = abs(dx), abs(dy)
        if max(ax, ay) > 30.5 or (ax < 15.5 and ay < 15.5):
            # Cardinal ticks live on axes only.
            if not (ax < 2.0 and 27.0 <= ay <= 30.5) and not (ay < 2.0 and 27.0 <= ax <= 30.5):
                return 0.0
        a = 0.0
        for x0, y0, x1, y1 in corners:
            if dx < min(x0, x1) - 1.5 or dx > max(x0, x1) + 1.5 or dy < min(y0, y1) - 1.5 or dy > max(y0, y1) + 1.5:
                continue
            a = max(a, _stroke_alpha(_seg_dist(dx, dy, x0, y0, x1, y1), 0.85))
        # Tiny cardinal diamonds at (0, +/-29) and (+/-29, 0).
        for cx, cy in ((0.0, 29.0), (0.0, -29.0), (29.0, 0.0), (-29.0, 0.0)):
            if abs(dx - cx) <= 2.5 and abs(dy - cy) <= 2.5:
                d = abs(dx - cx) + abs(dy - cy)
                if d <= 2.0:
                    a = max(a, min(1.0, 2.2 - d))
        return a

    supersample_mask(64, 4, alpha).save(TREE_DIR / "rune_reticle.png")


def gen_vignette() -> None:
    """128x128 edge-darkening mask (deep void purple-black) with fully transparent center."""
    size = 128
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    half = size / 2.0
    for y in range(size):
        ny = (y + 0.5 - half) / half
        for x in range(size):
            nx = (x + 0.5 - half) / half
            # Aspect-corrected radial falloff relative to inscribed circle (edge midpoint r=1).
            r = math.hypot(nx, ny)
            t = min(1.0, max(0.0, (r - 0.58) / 0.48))
            a = (t * t) * 0.62
            px[x, y] = (5, 3, 11, int(round(a * 255.0)))
    img.save(TREE_DIR / "vignette.png")


def main() -> None:
    TREE_DIR.mkdir(parents=True, exist_ok=True)
    CAT_DIR.mkdir(parents=True, exist_ok=True)
    gen_soft_glow()
    gen_oct_ring()
    gen_oct_disc()
    gen_sparkle()
    gen_nexus_sigil()
    gen_category_emblems()
    gen_nebula_veil()
    gen_star_dust()
    gen_halo_rune()
    gen_corona_spikes()
    gen_corona_relic()
    gen_corona_transcendent()
    gen_corona_apex()
    gen_ring_keystone()
    gen_rune_reticle()
    gen_vignette()
    print("Generated 15 tree sprites + 12 category emblems.")


if __name__ == "__main__":
    main()
