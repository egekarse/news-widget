"""The whole set in one picture: python3 overview.py RENDER_DIR OUT.png"""
import glob, os, sys
from PIL import Image
src, out = sys.argv[1:]
w, g, m = 430, 36, 80
ims = [Image.open(f).convert("RGB") for f in sorted(glob.glob(f"{src}/png/[1-8]-*.png"))]
h = round(w * ims[0].height / ims[0].width)
s = Image.new("RGB", (2 * m + len(ims) * w + (len(ims) - 1) * g, 2 * m + h), "#E4E0D8")
for i, im in enumerate(ims):
    s.paste(im.resize((w, h), Image.LANCZOS), (m + i * (w + g), m))
s.save(out)
