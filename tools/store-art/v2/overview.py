"""Two overview pictures: python3 overview.py RENDER_DIR ICON.png OUT_DIR (the whole set, the three directions)."""
import sys, os, glob
from PIL import Image, ImageDraw, ImageFont
src, icon, out = sys.argv[1:]; F = os.environ.get("INTER_DIR", "/usr/share/fonts/opentype/inter")
font = lambda n, s: ImageFont.truetype(f"{F}/{n}.otf", s)
INK, SOFT, BG = "#111317", "#56514B", "#E4E0D8"
load = lambda n, w: (lambda i: i.resize((w, round(i.height * w / i.width)), Image.LANCZOS))(Image.open(n).convert("RGB"))
png = lambda n: f"{src}/png/{n}.png"

def whole():
    w, g, m = 430, 36, 80; W = 2 * m + 8 * w + 7 * g; fh = 470; s = Image.new("RGB", (W, m + fh + 70 + 764 + m), BG); d = ImageDraw.Draw(s)
    f = load(png("C-one-cikan"), round(fh * 1024 / 500)); s.paste(f, (m, m))
    ic = Image.open(icon).convert("RGB").resize((fh, fh), Image.LANCZOS); mask = Image.new("L", (fh, fh)); ImageDraw.Draw(mask).rounded_rectangle((0, 0, fh - 1, fh - 1), fh * .2, 255)
    x = m + f.width + 60; s.paste(ic, (x, m), mask); x += fh + 70
    d.text((x, m + 60), "Gözet mağaza seti v2", font=font("InterDisplay-SemiBold", 84), fill=INK)
    d.text((x, m + 190), "Öne çıkan grafik 1024×500, simge 512×512\nve sekiz ekran görseli 1080×1920", font=font("Inter-Medium", 42), fill=SOFT, spacing=18)
    for i, n in enumerate(sorted(glob.glob(f"{src}/png/[1-8]-*.png"))): s.paste(load(n, w), (m + i * (w + g), m + fh + 70))
    s.save(f"{out}/gozet-v2-tum-set.png")

def directions():
    w, g, m = 520, 32, 80; fw = 2 * w + g; col = fw + 90; s = Image.new("RGB", (2 * m + 3 * fw + 180, m + 190 + round(fw * 500 / 1024) + g + 924 + m), BG); d = ImageDraw.Draw(s)
    for i, (k, t, n) in enumerate([("A", "Editorial Cream", "Kâğıt sakinliği, krem zemin"), ("B", "Obsidian Premium", "Ekran zemine karışıyor, tek renk"), ("C", "Editorial Contrast", "Fotoğraf, krem ve obsidyen. Seçilen yön")]):
        x = m + i * col; d.text((x, m - 10), f"{k}  {t}", font=font("InterDisplay-SemiBold", 72), fill=INK); d.text((x, m + 88), n, font=font("Inter-Medium", 36), fill=SOFT)
        f = load(png(f"{k}-one-cikan"), fw); y = m + 190; s.paste(f, (x, y)); y += f.height + g
        for j in (1, 2): s.paste(load(png(f"{k}-{j}"), w), (x + (j - 1) * (w + g), y))
    s.save(f"{out}/gozet-v2-uc-yon.png")
whole(); directions()
