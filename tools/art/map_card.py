#!/usr/bin/env python3
"""Lifts the dark map of map_card.js, so streets and river show behind the text of Home's map card.

python3 tools/art/map_card.py <in.png>
"""

import sys
from pathlib import Path

from PIL import Image, ImageFilter, ImageOps

TARGET = Path(__file__).resolve().parents[2] / "feature/home/src/main/res/drawable-nodpi/map_streets.webp"
# the land, the quiet streets and the river, the main streets: the card's colour, then two steps towards its blue
LAND, MIDDLE, LIGHT = "#1b1a27", "#283148", "#3f5480"

grey = ImageOps.autocontrast(Image.open(sys.argv[1]).convert("L"), cutoff=(0, 0.5))
picture = ImageOps.colorize(grey, LAND, LIGHT, mid=MIDDLE, midpoint=130).filter(ImageFilter.GaussianBlur(0.6))
TARGET.parent.mkdir(parents=True, exist_ok=True)
picture.save(TARGET, "WEBP", quality=82, method=6)
print(f"{picture.width} x {picture.height}, {TARGET.stat().st_size // 1024} KB")
