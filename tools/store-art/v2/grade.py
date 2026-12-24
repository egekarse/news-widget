"""Brings the photos into the brand palette: python3 grade.py PHOTOS_DIR OUT_DIR APP_DIR

Each tone of a photo moves to the matching step of one ramp (Obsidyen, Kiremit, Krem) and is mixed with the original,
so shapes and light stay as they were taken. OUT_DIR gets the full size for backgrounds, APP_DIR 1600 px copies for the sample stories.
"""
import os, sys
import numpy as np
from PIL import Image
OBS, KRE, KIR = (17, 19, 23), (244, 241, 234), (235, 78, 45)
RAMP = {
    "kiremit": [(0, OBS), (.16, (46, 24, 22)), (.36, (158, 50, 31)), (.56, KIR), (.78, (246, 150, 108)), (1, KRE)],
    "krem": [(0, OBS), (.3, (84, 76, 68)), (.6, (176, 166, 153)), (.85, (229, 223, 212)), (1, KRE)],
    "obsidyen": [(0, (12, 13, 16)), (.25, OBS), (.5, (62, 60, 60)), (.8, (176, 169, 160)), (1, KRE)],
}

def grade(im, ramp, amount, low=.5, high=99.7, gamma=1.0):
    a = np.asarray(im.convert("RGB")).astype(np.float32) / 255
    y = a @ np.array([.2126, .7152, .0722], np.float32)
    lo, hi = np.percentile(y[::7, ::7], [low, high]); t = np.clip((y - lo) / (hi - lo), 0, 1) ** gamma
    xs = [p for p, _ in RAMP[ramp]]; m = np.stack([np.interp(t, xs, [c[k] / 255 for _, c in RAMP[ramp]]) for k in range(3)], -1)
    return Image.fromarray((np.clip(a * (1 - amount) + m * amount, 0, 1) * 255 + .5).astype(np.uint8))
