#!/usr/bin/env python3
"""Gives the four Inter files their own names: the Android subsets are all called "Inter-Regular", and iOS finds fonts by name.

Run once after copying app/src/main/res/font/inter_*.ttf here (needs: pip install fonttools). Inter: SIL Open Font License 1.1.
"""
from pathlib import Path

from fontTools.ttLib import TTFont

FONTS = Path(__file__).resolve().parents[1] / "Gozet/Fonts"
for name, weight in (("Regular", 400), ("Medium", 500), ("SemiBold", 600), ("Bold", 700)):
    path = FONTS / f"Inter-{name}.ttf"
    font = TTFont(path)
    font["OS/2"].usWeightClass = weight
    for i, text in {1: f"Inter {name}", 2: "Regular", 3: f"Gozet Inter {name}", 4: f"Inter {name}", 6: f"Inter-{name}", 16: "Inter", 17: name}.items():
        font["name"].setName(text, i, 3, 1, 0x409)
        font["name"].setName(text, i, 1, 0, 0)
    font.save(path)
