"""Two overview pictures: python3 overview.py RENDER_DIR ICON.png OUT_DIR PREVIOUS_OVERVIEW.png (the whole set, before and after)."""
import sys, os, glob
from PIL import Image, ImageDraw, ImageFont
src, icon, out, before = sys.argv[1:]; F = os.environ.get("INTER_DIR", "/usr/share/fonts/opentype/inter")
font = lambda n, s: ImageFont.truetype(f"{F}/{n}.otf", s)
INK, SOFT, BG = "#111317", "#56514B", "#E4E0D8"
load = lambda n, w: (lambda i: i.resize((w, round(i.height * w / i.width)), Image.LANCZOS))(Image.open(n).convert("RGB"))
png = lambda n: f"{src}/png/{n}.png"

def whole():
    w, g, m = 430, 36, 80; W = 2 * m + 8 * w + 7 * g; fh = 470; s = Image.new("RGB", (W, m + fh + 70 + 764 + m), BG); d = ImageDraw.Draw(s)
    f = load(png("one-cikan"), round(fh * 1024 / 500)); s.paste(f, (m, m))
    ic = Image.open(icon).convert("RGB").resize((fh, fh), Image.LANCZOS); mask = Image.new("L", (fh, fh)); ImageDraw.Draw(mask).rounded_rectangle((0, 0, fh - 1, fh - 1), fh * .2, 255)
    x = m + f.width + 60; s.paste(ic, (x, m), mask); x += fh + 70
    d.text((x, m + 60), "Gözet mağaza seti v2.1", font=font("InterDisplay-SemiBold", 84), fill=INK)
    d.text((x, m + 190), "Öne çıkan grafik 1024×500, simge 512×512\nve sekiz ekran görseli 1080×1920", font=font("Inter-Medium", 42), fill=SOFT, spacing=18)
    for i, n in enumerate(sorted(glob.glob(f"{src}/png/[1-8]-*.png"))): s.paste(load(n, w), (m + i * (w + g), m + fh + 70))
    s.save(f"{out}/gozet-v2-1-tum-set.png")

def before_after():
    """The new overview under the previous one, same width, each with a label."""
    new, old = (Image.open(f).convert("RGB") for f in (f"{out}/gozet-v2-1-tum-set.png", before)); w = 2800; m = 60
    row = lambda i: i.resize((w, round(i.height * w / i.width)), Image.LANCZOS)
    a, b = row(old), row(new); s = Image.new("RGB", (w, 2 * (110 + a.height) + m), BG); d = ImageDraw.Draw(s); f = font("InterDisplay-SemiBold", 60)
    d.text((58, 60), "Önce", font=f, fill=INK); s.paste(a, (0, 120)); d.text((58, 60 + 110 + a.height), "Sonra", font=f, fill=INK); s.paste(b, (0, 230 + a.height))
    s.save(f"{out}/gozet-v2-1-once-sonra.png")
whole(); before_after()
