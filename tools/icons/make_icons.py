#!/usr/bin/env python3
"""Builds Flove's launcher and splash icons from art/source/flove-app-icon.png.

Needs Pillow and NumPy. Run from the repo root:  python3 tools/icons/make_icons.py [--debug | --partner-b]

The source is a heart on a gradient (no transparency). We cut the heart out with a hand-fitted
silhouette (HEART below, in source pixels), because the source has a soft shadow that makes a
colour-key cut-out ragged. Outputs under app/src/main/res/:
  drawable-nodpi/ic_launcher_foreground.png   heart on a transparent 108 dp canvas (xxxhdpi, 432 px)
  drawable/ic_launcher_background.xml         `warm` gradient
  drawable/ic_launcher_monochrome.xml         white heart vector (themed icons)
  mipmap-<dpi>/ic_launcher(.png|_round.png)   legacy fallbacks
The adaptive icon itself (mipmap-anydpi/ic_launcher.xml) is written by hand and points at these layers. Flove B has its
own background (violet, by hand), monochrome heart with a "B" cut out (by hand) and foreground (with the badge) in
src/partnerB/res.
With --partner-b only the legacy icons for the "Flove B" build are written to app/src/partnerB/res/: a violet
gradient tile and a rose disc with a white "B" at the lower right, so the two apps differ at a glance.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "art/source/flove-app-icon.png"
RES = ROOT / "app/src/main/res"
RES_B = ROOT / "app/src/partnerB/res"
FONT_B = ROOT / "core/designsystem/src/main/res/font/plus_jakarta_sans_800.ttf"
VIOLET = [(0.0, "#A78BFA"), (0.6, "#7C5CE6"), (1.0, "#5B3FC4")]
ROSE = (232, 69, 122)

# Silhouette of the heart in the 1254 x 1254 source: start point + cubic segments (c1, c2, end).
START = (665, 318)
SEGMENTS = [
    ((735, 255), (790, 226), (860, 226)),
    ((990, 226), (1092, 340), (1092, 470)),
    ((1092, 650), (880, 860), (650, 1047)),
    ((420, 850), (175, 650), (175, 455)),
    ((175, 320), (285, 208), (420, 208)),
    ((520, 208), (590, 252), (665, 318)),
]
BBOX = (175, 208, 1092, 1047)  # x0, y0, x1, y1 of the heart in the source

WARM = [(0.0, "#FF9A76"), (0.6, "#E8457A"), (1.0, "#B83C9E")]


def bezier(p0, c1, c2, p1, n=60):
    t = np.linspace(0, 1, n)[:, None]
    p0, c1, c2, p1 = map(np.array, (p0, c1, c2, p1))
    return (1 - t) ** 3 * p0 + 3 * (1 - t) ** 2 * t * c1 + 3 * (1 - t) * t**2 * c2 + t**3 * p1


def outline():
    pts, cur = [], START
    for c1, c2, end in SEGMENTS:
        pts.append(bezier(cur, c1, c2, end))
        cur = end
    return np.vstack(pts)


def heart_mask(size, scale, offset, supersample=4, shrink=0):
    """Antialiased heart mask of `size` px; source pixel p maps to p * scale + offset."""
    s = supersample
    big = Image.new("L", (size * s, size * s), 0)
    pts = [tuple((p * scale + np.array(offset)) * s) for p in outline()]
    ImageDraw.Draw(big).polygon(pts, fill=255)
    if shrink:
        from PIL import ImageFilter
        big = big.filter(ImageFilter.MinFilter(2 * shrink * s + 1))
    return big.resize((size, size), Image.LANCZOS)


def gradient_image(size, palette=None):
    """`warm` gradient (or `palette`) at 135 degrees (top-left to bottom-right)."""
    palette = palette or WARM
    ys, xs = np.mgrid[0:size, 0:size]
    t = (xs + ys) / (2.0 * (size - 1))
    stops = np.array([s[0] for s in palette])
    cols = np.array([[int(h[i:i + 2], 16) for i in (1, 3, 5)] for _, h in palette], dtype=float)
    out = np.stack([np.interp(t, stops, cols[:, c]) for c in range(3)], -1)
    return Image.fromarray(out.astype("uint8"), "RGB")


def foreground(canvas_px, heart_dp=58, canvas_dp=108):
    """Heart cut from the source, centred on a transparent canvas."""
    src = Image.open(SRC).convert("RGB")
    k = heart_dp / canvas_dp * canvas_px / (BBOX[2] - BBOX[0])
    cx, cy = (BBOX[0] + BBOX[2]) / 2, (BBOX[1] + BBOX[3]) / 2
    off = (canvas_px / 2 - cx * k, canvas_px / 2 - cy * k)
    resized = src.resize((round(src.width * k), round(src.height * k)), Image.LANCZOS)
    layer = Image.new("RGB", (canvas_px, canvas_px))
    layer.paste(resized, (round(off[0]), round(off[1])))
    mask = heart_mask(canvas_px, k, off, shrink=max(1, round(canvas_px / 140)))
    out = layer.convert("RGBA")
    out.putalpha(mask)
    return out


def write_vector_assets():
    (RES / "drawable").mkdir(parents=True, exist_ok=True)
    stops = "\n".join(
        f'            <item android:offset="{o}" android:color="{c}" />' for o, c in WARM
    )
    (RES / "drawable/ic_launcher_background.xml").write_text(
        f"""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:startX="0"
                android:startY="0"
                android:endX="108"
                android:endY="108"
                android:type="linear">
{stops}
            </gradient>
        </aapt:attr>
    </path>
</vector>
""",
        encoding="utf-8",
    )
    # Monochrome heart in the 108 dp viewport, same size and place as the foreground.
    k = 58 / (BBOX[2] - BBOX[0])
    cx, cy = (BBOX[0] + BBOX[2]) / 2, (BBOX[1] + BBOX[3]) / 2
    f = lambda p: (54 + (p[0] - cx) * k, 54 + (p[1] - cy) * k)  # noqa: E731
    d = "M%.2f,%.2f" % f(START)
    for c1, c2, end in SEGMENTS:
        d += " C%.2f,%.2f %.2f,%.2f %.2f,%.2f" % (*f(c1), *f(c2), *f(end))
    d += " Z"
    (RES / "drawable/ic_launcher_monochrome.xml").write_text(
        f"""<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{d}" />
</vector>
""",
        encoding="utf-8",
    )


def badge(tile, big):
    """Rose disc with a white B at the lower right (Flove B)."""
    from PIL import ImageFont
    r = int(big * 0.21)
    cx, cy = int(big * 0.72), int(big * 0.72)
    d = ImageDraw.Draw(tile)
    d.ellipse((cx - r - big // 40, cy - r - big // 40, cx + r + big // 40, cy + r + big // 40), fill=(255, 255, 255, 255))
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=ROSE + (255,))
    font = ImageFont.truetype(str(FONT_B), int(r * 1.35))
    d.text((cx, cy), "B", font=font, fill=(255, 255, 255, 255), anchor="mm")


def legacy(px, round_shape, partner_b=False):
    """Legacy launcher icon: gradient tile (squircle or circle) with the heart."""
    big = px * 4
    tile = gradient_image(big, VIOLET if partner_b else None).convert("RGBA")
    fg = foreground(big, heart_dp=70 if partner_b else 78).resize((big, big), Image.LANCZOS)
    tile.alpha_composite(fg)
    if partner_b:
        badge(tile, big)
    mask = Image.new("L", (big, big), 0)
    d = ImageDraw.Draw(mask)
    if round_shape:
        d.ellipse((0, 0, big - 1, big - 1), fill=255)
    else:
        d.rounded_rectangle((0, 0, big - 1, big - 1), radius=int(big * 0.22), fill=255)
    tile.putalpha(mask)
    return tile.resize((px, px), Image.LANCZOS)


def adaptive_b(px=432):
    """Flove B's adaptive foreground: the heart with the B badge, inside the 66 dp that every launcher shape shows."""
    fg = foreground(px * 2)
    inner = int(px * 2 * 66 / 108)
    tile = Image.new("RGBA", (inner, inner), (0, 0, 0, 0))
    badge(tile, inner)
    at = (px * 2 - inner) // 2
    fg.alpha_composite(tile, (at, at))
    return fg.resize((px, px), Image.LANCZOS)


def main_partner_b():
    (RES_B / "drawable-nodpi").mkdir(parents=True, exist_ok=True)
    adaptive_b().save(RES_B / "drawable-nodpi/ic_launcher_foreground.png", optimize=True)
    for dpi, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        d = RES_B / f"mipmap-{dpi}"
        d.mkdir(parents=True, exist_ok=True)
        legacy(px, False, True).save(d / "ic_launcher.png", optimize=True)
        legacy(px, True, True).save(d / "ic_launcher_round.png", optimize=True)


def main():
    if "--partner-b" in sys.argv:
        return main_partner_b()
    write_vector_assets()
    (RES / "drawable-nodpi").mkdir(parents=True, exist_ok=True)
    foreground(432).save(RES / "drawable-nodpi/ic_launcher_foreground.png", optimize=True)
    for dpi, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        d = RES / f"mipmap-{dpi}"
        d.mkdir(parents=True, exist_ok=True)
        legacy(px, False).save(d / "ic_launcher.png", optimize=True)
        legacy(px, True).save(d / "ic_launcher_round.png", optimize=True)
    if "--debug" in sys.argv:
        src = Image.open(SRC).convert("RGB")
        ImageDraw.Draw(src).line([tuple(p) for p in outline()] + [tuple(outline()[0])], fill=(0, 255, 0), width=3)
        src.save(ROOT / "heart-outline-debug.png")


if __name__ == "__main__":
    main()
