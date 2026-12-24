"""Play feature graphic, 1024 x 500: wordmark, one line of what the app does, and the real widget.

Usage: python3 feature.py WIDGET_CAPTURE OUT.png   (WIDGET_CAPTURE = 3-widget.png from the store-shots branch)
Key content stays in the centre band, away from the edges that Play may crop or cover.
"""
import os, re, sys, cairosvg, io
from PIL import Image, ImageDraw, ImageFilter, ImageFont
sys.path.insert(0, os.path.dirname(__file__))
from render import KREM, OBSIDYEN, KIREMIT, font

HERE = os.path.dirname(os.path.abspath(__file__))
W, H = 1024, 500
img = Image.new("RGB", (W, H), KREM)
d = ImageDraw.Draw(img)
# Wordmark from the approved lockup, without its background.
svg = open(os.path.join(HERE, "../../docs/brand/gozet-lockup-light.svg")).read()
svg = re.sub(r'<rect width="250" height="130"[^>]*/>', "", svg, count=1)
full = Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode(), output_width=1000))).convert("RGBA")
full = full.crop(full.getchannel("A").getbbox())  # the whole lettering, nothing cut
mark = full.resize((190, int(full.height * 190 / full.width)), Image.LANCZOS)
x0 = 140
img.paste(mark, (x0, 142), mark)
tf = font("InterDisplay-Bold.otf", 46)
y = 142 + mark.height + 24
d.text((x0, y), "Önemli haberler,", font=tf, fill=OBSIDYEN)
d.text((x0, y + 54), "kısa ve öz.", font=tf, fill=KIREMIT)
# The widget as it looks on the home screen.
src = Image.open(sys.argv[1]).convert("RGB").crop((60, 64, 1020, 960))
cw = 340; ch = int(src.height * cw / src.width)
card = src.resize((cw, ch), Image.LANCZOS)
mask = Image.new("L", (cw, ch), 0); ImageDraw.Draw(mask).rounded_rectangle((0, 0, cw, ch), 26, fill=255)
cx, cy = W - 130 - cw, (H - ch) // 2
sh = Image.new("L", (W, H), 0); ImageDraw.Draw(sh).rounded_rectangle((cx, cy + 12, cx + cw, cy + ch + 12), 26, fill=120)
img.paste((40, 30, 20), (0, 0), sh.filter(ImageFilter.GaussianBlur(22)))
img.paste(card, (cx, cy), mask)
img.save(sys.argv[2])
