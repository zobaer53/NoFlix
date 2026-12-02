"""Generates the app-wide background artwork: three light and three dark backgrounds.

    python3 -m venv /tmp/noflix-bg && /tmp/noflix-bg/bin/pip install numpy pillow
    /tmp/noflix-bg/bin/python tools/branding/backgrounds.py [--preview DIR]

Writes app/src/main/res/drawable-nodpi/bg_{light,dark}_{1,2,3}.webp (1080x2400, WebP q88).
AppBackgrounds.kt draws them full-screen behind the main screens with ContentScale.Crop, so
they stay calm and low-contrast: the glow lives in the top quarter and the middle and lower
areas (where poster rows and text sit) fade to a nearly flat brand base. Every image gets a
fine film grain, which also dithers the gradients so neither the 8-bit output nor WebP bands.

  1  Aurora     soft flowing mesh-gradient light ribbons across the top
  2  Projector  a cinema-projector light cone falling from above, with floating dust
  3  Bokeh      out-of-focus city lights with depth blur along the top

Output is deterministic (fixed seeds). --preview DIR also writes backgrounds-contact-sheet.png
(all six, labelled) and backgrounds-mockup.png (each with poster cards and text on top, to
check readability) to DIR; keep those out of the repo.
"""
import argparse
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "app/src/main/res/drawable-nodpi"
FONT = str(ROOT / "app/src/main/res/font/montserrat_%s.ttf")

W, H = 1080, 2400
ASPECT = H / W
# Coordinates in screen widths: x in [0, 1], y in [0, ASPECT].
X, Y = np.meshgrid(np.linspace(0, 1, W, dtype=np.float32),
                   np.linspace(0, ASPECT, H, dtype=np.float32))
T = Y / ASPECT  # 0 at the top, 1 at the bottom


def rgb(hex_color):
    return np.array([int(hex_color[i:i + 2], 16) for i in (1, 3, 5)], np.float32) / 255


DARK = dict(base=rgb("#1F1D2B"), variant=rgb("#252836"), teal=rgb("#12CDD9"),
            container=rgb("#173A45"), green=rgb("#22B07D"), amber=rgb("#FFB020"),
            violet=rgb("#6647F0"), deep=rgb("#17151F"))
LIGHT = dict(base=rgb("#F5F6FA"), variant=rgb("#E4E7F0"), teal=rgb("#007C86"),
             container=rgb("#D5EDEF"), green=rgb("#00875A"), amber=rgb("#FFB020"),
             violet=rgb("#6647F0"), white=rgb("#FFFFFF"))


# ---------------------------------------------------------------- helpers

def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def ramp(stops, values, t=T):
    """Piecewise-linear profile down the screen (t = 0 top, 1 bottom)."""
    return np.interp(t, stops, values).astype(np.float32)


def sines(t, seed, freqs, count=6):
    """Smooth deterministic 1-D noise in [-1, 1]: a sum of sines with random phases."""
    rng = np.random.default_rng(seed)
    out = np.zeros_like(t)
    total = 0
    for _ in range(count):
        f = rng.uniform(*freqs)
        a = rng.uniform(0.5, 1)
        out += a * np.sin(2 * math.pi * f * t + rng.uniform(0, 2 * math.pi))
        total += a
    return out / total


def gaussian(cx, cy, rx, ry=None, power=2.0):
    ry = rx if ry is None else ry
    return np.exp(-(((X - cx) / rx) ** 2 + ((Y - cy) / ry) ** 2) ** (power / 2))


def vertical(top, bottom, stops=(0, 1)):
    t = smoothstep(stops[0], stops[1], T)[..., None]
    return top * (1 - t) + bottom * t


def lerp(img, color, a):
    return img + (np.asarray(color, np.float32) - img) * a[..., None]


def screen(img, color, a):
    return img + (1 - img) * np.asarray(color, np.float32) * a[..., None]


def tone(x):
    """Soft knee: linear for small values, never above 1 (no hard hotspots)."""
    return 1 - np.exp(-x)


class Lights:
    """Accumulates coloured soft shapes (bokeh discs, dust) in pixel space."""

    def __init__(self):
        self.color = np.zeros((H, W, 3), np.float32)
        self.alpha = np.zeros((H, W), np.float32)

    def disc(self, cx, cy, r, blur, color, amp, rim=0.35):
        pad = int(r + 4 * blur + 2)
        x0, x1 = max(0, int(cx - pad)), min(W, int(cx + pad))
        y0, y1 = max(0, int(cy - pad)), min(H, int(cy + pad))
        if x0 >= x1 or y0 >= y1:
            return
        yy, xx = np.mgrid[y0:y1, x0:x1].astype(np.float32)
        d = np.hypot(xx - cx, yy - cy)
        edge = 0.5 * (1 - np.tanh((d - r) / max(blur, 0.5)))
        q = np.clip(d / r, 0, 1)
        body = (1 - rim) * (0.85 + 0.15 * (1 - q * q)) + rim * q ** 6
        a = edge * body * amp
        self.alpha[y0:y1, x0:x1] += a
        self.color[y0:y1, x0:x1] += a[..., None] * color

    def apply(self, img, gain=1.0, mode="lerp"):
        a = tone(self.alpha * gain)
        col = self.color / np.maximum(self.alpha, 1e-6)[..., None]
        if mode == "add":  # light adds per channel: overlapping colours never turn muddy
            return img + (1 - img) * tone(self.color * gain)
        if mode == "screen":
            return img + (1 - img) * col * a[..., None]
        return img + (col - img) * a[..., None]


def finish(img, grain, seed):
    """Film grain (luma, slightly larger than a pixel) plus dithering, to 8-bit RGB."""
    rng = np.random.default_rng(seed)
    n = rng.normal(0, 1, (H // 2 + 1, W // 2 + 1)).astype(np.float32)
    n = np.asarray(Image.fromarray(n, "F").resize((W + 2, H + 2), Image.BICUBIC))[1:H + 1, 1:W + 1]
    n = n / n.std()
    fine = rng.normal(0, 1, (H, W)).astype(np.float32)
    g = (0.75 * n + 0.45 * fine) * grain
    out = img + g[..., None]
    out = out * 255 + rng.uniform(-0.5, 0.5, (H, W, 3)).astype(np.float32)
    return Image.fromarray(np.clip(np.round(out), 0, 255).astype(np.uint8), "RGB")


# ---------------------------------------------------------------- 1. Aurora

def aurora(p, dark):
    if dark:
        img = vertical(p["variant"], p["base"], (0.0, 0.45))
        img = lerp(img, p["deep"], 0.35 * ramp([0, 0.6, 1], [0, 0, 1]))
    else:
        img = vertical(p["base"], p["base"], (0, 1))
        img = lerp(img, p["variant"], ramp([0, 0.45, 1], [0.0, 0.15, 0.45]))

    # Mesh-gradient colour fields behind the ribbons.
    if dark:
        fields = [  # (cx, cy, rx, ry, colour, strength, blend)
            (0.05, 0.12, 0.80, 0.55, p["teal"], 0.13, screen),
            (0.90, 0.05, 0.60, 0.40, p["green"], 0.08, screen),
            (1.00, 0.45, 0.65, 0.45, p["violet"], 0.09, screen),
            (0.00, 1.15, 0.90, 0.60, p["container"], 0.40, lerp),
            (1.00, 2.10, 0.80, 0.45, p["container"], 0.28, lerp),
        ]
    else:
        fields = [
            (0.05, 0.10, 0.90, 0.60, p["container"] * 0.72 + p["teal"] * 0.28, 0.85, lerp),
            (0.95, 0.05, 0.65, 0.42, p["green"] * 0.26 + 0.74, 0.75, lerp),
            (1.00, 0.50, 0.75, 0.48, p["violet"] * 0.18 + 0.82, 0.75, lerp),
            (0.50, -0.05, 0.45, 0.22, p["amber"] * 0.30 + 0.70, 0.50, lerp),
            (0.00, 1.20, 0.90, 0.60, p["container"], 0.35, lerp),
            (1.00, 2.15, 0.80, 0.45, p["container"], 0.35, lerp),
        ]
    for cx, cy, rx, ry, colour, strength, blend in fields:
        img = blend(img, colour, gaussian(cx, cy, rx, ry) * strength)

    # Ribbons: curtains along tilted curves, a soft lower edge and a slow fade upwards.
    theta = -0.42
    u = X * math.cos(theta) - Y * math.sin(theta)
    v = X * math.sin(theta) + Y * math.cos(theta)
    ribbons = [  # (offset, amplitude, freq, phase, up, down, colour, strength, seed)
        (0.30, 0.060, 0.85, 0.4, 0.24, 0.055, "teal", 1.00, 11),
        (0.47, 0.050, 1.10, 2.1, 0.18, 0.050, "green", 0.65, 23),
        (0.17, 0.045, 0.70, 4.0, 0.15, 0.045, "violet", 0.50, 37),
        (0.64, 0.040, 0.95, 5.2, 0.16, 0.050, "teal", 0.30, 41),
    ]
    for off, amp, freq, phase, up, down, name, strength, seed in ribbons:
        centre = off + amp * np.sin(2 * math.pi * freq * u + phase) + 0.025 * sines(u, seed, (1.5, 3))
        d = v - centre
        a = np.exp(-(np.maximum(-d, 0) / up) ** 1.3) * np.exp(-(np.maximum(d, 0) / down) ** 2)
        a *= 0.88 + 0.12 * sines(u, seed + 1, (12, 30), 8)  # faint curtain striations
        a *= smoothstep(-0.25, 0.6, sines(u, seed + 2, (0.3, 0.7), 3) + 0.35)  # fade along length
        a *= ramp([0, 0.18, 0.42, 0.7, 1], [1, 0.9, 0.35, 0.12, 0.08])
        sheen = np.exp(-(d / (down * 0.6)) ** 2) * a  # brighter crest along the edge
        if dark:
            img = screen(img, p[name] * 0.85 + 0.15, a * 0.36 * strength)
            img = screen(img, p[name] * 0.5 + 0.5, sheen * 0.10 * strength)
        else:
            mix = {"teal": 0.5, "green": 0.42, "violet": 0.32}[name]
            img = lerp(img, p[name] * mix + (1 - mix), np.minimum(a * 0.75 * strength, 0.8))
            img = lerp(img, p["white"], sheen * 0.45 * strength)
    return img


# ---------------------------------------------------------------- 2. Projector

def projector(p, dark, seed=7):
    sx, sy = 0.62, -0.42  # lamp above the frame: the hottest point is never on screen
    vx, vy = X - sx, Y - sy
    r = np.hypot(vx, vy)
    phi = np.arctan2(vx, vy) + 0.16  # tilt: the beam falls slightly to the left
    half = 0.30
    cone = np.exp(-np.abs(phi / half) ** 2.6)
    beams = 0.72 + 0.28 * sines(phi, seed, (6, 18), 7)  # volumetric shafts
    beams = beams * (0.85 + 0.15 * sines(phi + 0.02 * r, seed + 3, (25, 55), 5))
    fall = 1 / (1 + ((r - 0.42) / 0.62) ** 2.2)
    fall *= ramp([0, 0.25, 0.5, 0.75, 1], [1, 0.85, 0.42, 0.2, 0.12])
    light = cone * beams * fall
    warm = smoothstep(1.4, 0.4, r)  # warm near the lamp, cooler teal-white further down

    if dark:
        img = vertical(p["variant"] * 0.9 + p["base"] * 0.1, p["base"], (0, 0.5))
        img = lerp(img, p["deep"], 0.55 * (1 - cone) * ramp([0, 0.4, 1], [0.8, 0.5, 0.3]))
        img = lerp(img, p["container"], 0.35 * gaussian(0.5, 2.25, 0.9, 0.55))
        col_warm = p["amber"] * 0.8 + 0.2
        col_cool = p["teal"] * 0.6 + 0.4
        col = col_warm[None, None] * warm[..., None] + col_cool[None, None] * (1 - warm[..., None])
        img = img + (1 - img) * col * (tone(light * 0.6) * 0.6)[..., None]
        # halo around the beam
        img = screen(img, p["teal"], 0.06 * np.exp(-np.abs(phi / (half * 2.2)) ** 2) * fall)
    else:
        img = vertical(p["variant"], p["base"], (0, 0.55))
        img = lerp(img, p["variant"] * 0.8 + p["teal"] * 0.2,
                   0.8 * (1 - cone) * ramp([0, 0.35, 1], [1, 0.5, 0.25]))
        img = lerp(img, p["container"], 0.5 * gaussian(0.5, 2.3, 0.9, 0.5))
        col_warm = p["amber"] * 0.28 + 0.72
        col = col_warm[None, None] * warm[..., None] + p["white"][None, None] * (1 - warm[..., None])
        img = img + (col - img) * tone(light * 1.2)[..., None] * 0.95

    # Dust: specks drifting through the beam, a few large out-of-focus motes.
    rng = np.random.default_rng(seed + 100)
    dust = Lights()
    for i in range(900):
        cx, cy = rng.uniform(0, W), rng.uniform(0, H * 0.62)
        xi, yi = int(cx), int(cy)
        k = light[yi, xi]
        if k < 0.05 or rng.random() > k * 1.4:
            continue
        big = rng.random() < 0.12
        rad = rng.uniform(5, 14) if big else rng.uniform(0.8, 2.2)
        blur = rad * 0.6 if big else 0.7
        amp = (0.10 if big else rng.uniform(0.25, 0.6)) * k
        if dark:
            c = p["amber"] * 0.3 + 0.7 if rng.random() < 0.5 else p["teal"] * 0.25 + 0.75
        else:
            c = p["amber"] * 0.55 + 0.45 * p["white"] if rng.random() < 0.6 else p["teal"] * 0.6 + 0.4
            amp *= 0.6
        dust.disc(cx, cy, rad, blur, c, amp, rim=0.15 if big else 0)
    img = dust.apply(img, 1.0, "screen" if dark else "lerp")
    return img


# ---------------------------------------------------------------- 3. Bokeh

def bokeh(p, dark, seed=21):
    if dark:
        img = vertical(p["variant"], p["base"], (0, 0.5))
        img = lerp(img, p["container"], 0.55 * gaussian(0.3, 0.38, 0.95, 0.34))
        img = lerp(img, p["deep"], 0.4 * ramp([0, 0.45, 0.7, 1], [0, 0, 0.5, 0.35]))
        img = lerp(img, p["container"], 0.3 * gaussian(0.85, 2.2, 0.6, 0.35))
        palette = [(p["teal"] * 0.85 + 0.15, 3), (p["amber"] * 0.85 + 0.15, 2.5),
                   (p["green"] * 0.85 + 0.15, 1.2), (np.array([0.95, 0.93, 0.88], np.float32), 1.5)]
    else:
        # Daylight bokeh: pale, bright discs on a pastel haze.
        img = vertical(p["base"], p["base"], (0, 1))
        img = lerp(img, p["container"] * 0.62 + p["teal"] * 0.38, 0.8 * gaussian(0.15, 0.30, 0.95, 0.38))
        img = lerp(img, p["amber"] * 0.4 + 0.6, 0.6 * gaussian(0.95, 0.22, 0.6, 0.30))
        img = lerp(img, p["violet"] * 0.2 + 0.8, 0.5 * gaussian(0.6, 0.60, 0.75, 0.26))
        img = lerp(img, p["variant"], ramp([0, 0.45, 1], [0, 0.15, 0.45]))
        img = lerp(img, p["container"], 0.3 * gaussian(0.85, 2.2, 0.6, 0.35))
        palette = [(p["white"], 5), (p["teal"] * 0.3 + 0.7, 1.5), (p["amber"] * 0.45 + 0.55, 1.5),
                   (p["green"] * 0.25 + 0.75, 0.8)]
    weights = np.array([w for _, w in palette], float)
    weights /= weights.sum()

    def pick():
        return palette[rng.choice(len(palette), p=weights)][0]

    rng = np.random.default_rng(seed)
    far, mid, near = Lights(), Lights(), Lights()
    # Background city lights: small, many, in a band across the top quarter.
    for _ in range(110):
        cx = rng.uniform(-40, W + 40)
        cy = rng.normal(0.17, 0.065) * H
        if cy < -40 or cy > H * 0.40:
            continue
        r = rng.uniform(9, 24)
        far.disc(cx, cy, r, r * 0.22 + 1.5, pick(), rng.uniform(0.2, 0.5), rim=0.45)
    # Mid-depth.
    for _ in range(34):
        cx = rng.uniform(-80, W + 80)
        cy = abs(rng.normal(0.13, 0.09)) * H
        r = rng.uniform(40, 85)
        mid.disc(cx, cy, r, r * 0.25, pick(), rng.uniform(0.16, 0.32), rim=0.3)
    # Foreground: a few huge, very soft discs; two drift low, very faint.
    for cx, cy, r, amp in [(0.12, 0.05, 230, 0.20), (0.85, 0.20, 190, 0.17), (0.55, -0.02, 260, 0.12),
                           (0.95, 0.36, 160, 0.10), (0.08, 0.92, 210, 0.05), (0.9, 0.80, 150, 0.04)]:
        near.disc(cx * W, cy * H, r, r * 0.45, pick(), amp, rim=0.15)

    fade = ramp([0, 0.2, 0.36, 0.55, 1], [1, 0.95, 0.55, 0.3, 0.3])
    for layer in (far, mid, near):
        layer.alpha *= fade
        layer.color *= fade[..., None]
        img = layer.apply(img, 0.6, "add") if dark else layer.apply(img, 1.3, "lerp")
    return img


# ---------------------------------------------------------------- previews

def font(weight, size):
    return ImageFont.truetype(FONT % weight, size)


def contact_sheet(images, path):
    tw, th, gap, label = 324, 720, 28, 64
    sheet = Image.new("RGB", (gap + 3 * (tw + gap), gap + 2 * (th + label + gap)), (40, 40, 46))
    d = ImageDraw.Draw(sheet)
    for row, mode in enumerate(("light", "dark")):
        for col in range(3):
            x = gap + col * (tw + gap)
            y = gap + row * (th + label + gap)
            d.text((x, y + 8), f"{mode.title()} {col + 1}", font=font("semibold", 34), fill=(235, 235, 240))
            sheet.paste(images[f"{mode}_{col + 1}"].resize((tw, th), Image.LANCZOS), (x, y + label))
    sheet.save(path, optimize=True)


def mockup(img, dark):
    """A rough home screen on top of the background, at full size."""
    base = img.convert("RGBA")
    over = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(over)
    text = (255, 255, 255, 255) if dark else (31, 29, 43, 255)
    sub = (190, 192, 205, 255) if dark else (90, 92, 110, 255)
    card = (37, 40, 54, 215) if dark else (255, 255, 255, 200)
    accent = (18, 205, 217, 255) if dark else (0, 124, 134, 255)
    d.text((56, 170), "Hello, movie fan", font=font("semibold", 64), fill=text)
    d.text((56, 255), "What do you want to watch today?", font=font("regular", 38), fill=sub)
    d.rounded_rectangle((56, 340, W - 56, 450), 55, fill=card)
    d.text((110, 372), "Search movies and TV shows", font=font("regular", 36), fill=sub)
    y = 520
    for title in ("Trending now", "Popular movies", "Top rated TV", "Upcoming"):
        d.text((56, y), title, font=font("semibold", 46), fill=text)
        d.text((W - 200, y + 8), "See all", font=font("medium", 34), fill=accent)
        for i in range(4):
            x = 56 + i * 300
            d.rounded_rectangle((x, y + 80, x + 270, y + 80 + 400), 28, fill=card)
            d.rounded_rectangle((x + 20, y + 100, x + 110, y + 140), 14, fill=(0, 0, 0, 90))
            d.text((x + 34, y + 104), "7.8", font=font("semibold", 26), fill=(255, 176, 32, 255))
        y += 560
    d.rounded_rectangle((0, H - 190, W, H), 0, fill=card)
    for i in range(4):
        d.ellipse((120 + i * 250, H - 130, 170 + i * 250, H - 80), fill=accent if i == 0 else sub)
    return Image.alpha_composite(base, over).convert("RGB")


def mockup_sheet(images, path):
    tw, th, gap, label = 432, 960, 28, 64
    sheet = Image.new("RGB", (gap + 3 * (tw + gap), gap + 2 * (th + label + gap)), (40, 40, 46))
    d = ImageDraw.Draw(sheet)
    for row, mode in enumerate(("light", "dark")):
        for col in range(3):
            x = gap + col * (tw + gap)
            y = gap + row * (th + label + gap)
            d.text((x, y + 8), f"{mode.title()} {col + 1}", font=font("semibold", 34), fill=(235, 235, 240))
            m = mockup(images[f"{mode}_{col + 1}"], mode == "dark")
            sheet.paste(m.resize((tw, th), Image.LANCZOS), (x, y + label))
    sheet.save(path, optimize=True)


# ---------------------------------------------------------------- main

# At q80 WebP smooths the grain away and the dark gradients show faint chroma steps; q88
# keeps the grain and each file stays well under 250 KB.
QUALITY = 88

BACKGROUNDS = {  # name: (generator, palette, dark, grain)
    "light_1": (aurora, LIGHT, False, 0.010),
    "light_2": (projector, LIGHT, False, 0.011),
    "light_3": (bokeh, LIGHT, False, 0.010),
    "dark_1": (aurora, DARK, True, 0.011),
    "dark_2": (projector, DARK, True, 0.013),
    "dark_3": (bokeh, DARK, True, 0.011),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--preview", type=Path, help="also write the contact sheet and mockup here")
    parser.add_argument("--only", nargs="*", help="generate only these (e.g. dark_2)")
    args = parser.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    images = {}
    for i, (name, (fn, palette, dark, grain)) in enumerate(BACKGROUNDS.items()):
        if args.only and name not in args.only:
            images[name] = Image.open(OUT / f"bg_{name}.webp").convert("RGB")
            continue
        img = finish(np.clip(fn(palette, dark), 0, 1), grain, seed=1000 + i)
        path = OUT / f"bg_{name}.webp"
        img.save(path, "WEBP", quality=QUALITY, method=6)
        images[name] = Image.open(path).convert("RGB")  # preview what ships
        lum = np.asarray(images[name].convert("L"), np.float32).mean() / 255
        print(f"{path.relative_to(ROOT)}  {path.stat().st_size / 1024:.0f} KB  mean luma {lum:.3f}")
    if args.preview:
        args.preview.mkdir(parents=True, exist_ok=True)
        contact_sheet(images, args.preview / "backgrounds-contact-sheet.png")
        mockup_sheet(images, args.preview / "backgrounds-mockup.png")


if __name__ == "__main__":
    main()
