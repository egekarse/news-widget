"""Side-by-side overview: python3 sheet.py OUT.png WIDTH COLUMNS BACKGROUND FILE..."""
import sys
from PIL import Image
out, w, cols, bg, *files = sys.argv[1:]; w, cols = int(w), int(cols); gap = round(w * .06)
ims = [Image.open(f).convert("RGB") for f in files]; ims = [i.resize((w, round(i.height * w / i.width)), Image.LANCZOS) for i in ims]
rows = [ims[i:i + cols] for i in range(0, len(ims), cols)]; hs = [max(i.height for i in r) for r in rows]
s = Image.new("RGB", (gap + cols * (w + gap), gap + sum(h + gap for h in hs)), bg); y = gap
for r, h in zip(rows, hs):
    for k, i in enumerate(r): s.paste(i, (gap + k * (w + gap), y))
    y += h + gap
s.save(out)
