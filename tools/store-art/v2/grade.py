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

def neutral(im, warm=.35, strength=1.0):
    """For story photos: cool colours lose their tint and go to warm greys, warm ones stay and lean towards Kiremit."""
    a = np.asarray(im.convert("RGB")).astype(np.float32) / 255; y = (a @ np.array([.2126, .7152, .0722], np.float32))[..., None]
    grey = np.clip(y * np.array([1.025, 1.0, .965], np.float32), 0, 1)
    keep = np.clip((a[..., :1] - a[..., 2:3]) * 5 - .1, 0, 1) * np.clip((a[..., :1] - a[..., 1:2]) * 8 + .55, 0, 1)
    k = np.asarray(KIR, np.float32) / 255; lean = np.clip(k * (y / float(k @ np.array([.2126, .7152, .0722], np.float32))), 0, 1)
    hot = a * (1 - warm * .6) + lean * warm * .6
    return Image.fromarray((np.clip(a * (1 - strength) + (grey * (1 - keep) + hot * keep) * strength, 0, 1) * 255 + .5).astype(np.uint8))

# Backgrounds: full size, on the ramp. Story photos: crop (left, top, right, bottom as parts of the photo), cool tints removed.
GROUNDS = {"trafik": ("kiremit", .85, 1.0), "vapur": ("kiremit", .85, 1.0), "kopru": ("kiremit", .9, .9), "kumul": ("obsidyen", 1, 1.0), "yol": ("kiremit", .55, 1.3), "ruzgar": ("krem", .8, 1.0), "ay": ("obsidyen", .7, .9)}
STORIES = {"trafik": ("yol", (0, 0, 1, 1)), "milli-takim": ("milli-takim", (0, .1, 1, 1)), "ruzgar": ("ruzgar", (0, 0, 1, 1)), "liman": ("ihracat", (.1, 0, .95, .97)),
           "ay": ("ay", (.145, .2, .70, 1)), "vapur": ("sis", (0, .12, 1, 1)), "kar": ("kar", (0, .18, 1, .72)), "batarya": ("batarya", (.08, .1, .95, .66))}
LEAN = {"milli-takim": .8, "liman": .7}
if __name__ == "__main__":
    src, out, app = sys.argv[1:]; os.makedirs(out, exist_ok=True); os.makedirs(app, exist_ok=True)
    for n, (ramp, amount, gamma) in GROUNDS.items(): grade(Image.open(f"{src}/{n}.jpg"), ramp, amount, gamma=gamma).save(f"{out}/{n}.jpg", quality=95, subsampling=0)
    for n, (f, c) in STORIES.items():
        im = Image.open(f"{src}/{f}.jpg").convert("RGB"); w, h = im.size
        im = neutral(im.crop((round(c[0] * w), round(c[1] * h), round(c[2] * w), round(c[3] * h))), warm=LEAN.get(n, .35)); im.thumbnail((1600, 1600), Image.LANCZOS); im.save(f"{app}/{n}.jpg", quality=88)
