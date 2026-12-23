"""Play and App Store screenshots with a headline, from the store-shots branch's captures.

Usage: python3 render.py SHOTS_DIR OUT_DIR [--size 1080x1920] [--look krem|obsidyen] [--only 1,2,3]
Edit SLIDES to change copy or order. **word** marks the word drawn in Kiremit.
Fonts: Inter Display (SIL OFL), https://rsms.me/inter/ ; set INTER_DIR if not in /usr/share/fonts/opentype/inter.
"""
import os, re, sys, argparse
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OBSIDYEN, KREM, KIREMIT = (17, 19, 23), (244, 241, 234), (235, 78, 45)
INTER = os.environ.get("INTER_DIR", "/usr/share/fonts/opentype/inter")

SLIDES = [
    # (capture, headline, one-line subline, part of the capture to show: top and bottom as fractions)
    ("1-gundem.png", "Gündemin **özü**", "Bir haberi kaç kaynağın verdiğini gör.", (0.0, 0.78)),
    ("3-widget.png", "Manşetler|**ana ekranında**", "Boyutunu, temasını ve konularını sen seç.", (0.0, 0.86)),
    ("2-okuyucu-ozet.png", "Uzun haberin **kısası**", "Yapay zekâ özetiyle birkaç maddede öğren.", (0.0, 0.78)),
    ("4-bildirim-ayarlari.png", "Önemli bir şey olursa|**haberin olur**", "Son dakika, Günün Özeti ve kelime takibi.", (0.0, 0.78)),
    ("a-karsilama.png", "Sana göre bir **haber akışı**", "Konuları ve kaynakları sen seç.", (0.0, 0.78)),
    ("5-ses-ve-tema.png", "Vaktin yoksa **dinle**", "Doğal Türkçe sesler, internetsiz.", (0.0, 0.78)),
    ("6-koyu-tema.png", "Gece de **göz yormaz**", "Koyu tema, ayarlanabilir yazı boyutu.", (0.0, 0.78)),
]
def font(name, px):
    return ImageFont.truetype(os.path.join(INTER, name), px)

def runs(text):
    return [(p, i % 2 == 1) for i, p in enumerate(re.split(r"\*\*", text)) if p]

def wrap(draw, text, f, width):
    """Greedy wrap over words, keeping the highlight flag per word."""
    words = [(w, hi) for part, hi in runs(text.replace("|", " | ")) for w in part.split()]
    lines, line = [], []
    for w in words:
        if w[0] == "|":
            lines.append(line); line = []; continue
        trial = " ".join(x for x, _ in line + [w])
        if line and draw.textlength(trial, font=f) > width:
            lines.append(line); line = [w]
        else:
            line.append(w)
    if line: lines.append(line)
    return lines

def render(shot, title, sub, part, size, look):
    W, H = size
    s = W / 1080
    bg, fg, subc = (KREM, OBSIDYEN, (92, 90, 86)) if look == "krem" else (OBSIDYEN, KREM, (178, 174, 166))
    img = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(img)
    # Headline block: at most ~20% of the height, as Play recommends.
    tf, sf = font("InterDisplay-Bold.otf", int(96 * s)), font("Inter-Medium.otf", int(38 * s))
    margin = int(72 * s)
    y = int(96 * s)
    for line in wrap(d, title, tf, W - 2 * margin):
        widths = [d.textlength(w, font=tf) for w, _ in line]
        space = d.textlength(" ", font=tf)
        x = (W - (sum(widths) + space * (len(line) - 1))) / 2
        for (w, hi), wd in zip(line, widths):
            d.text((x, y), w, font=tf, fill=KIREMIT if hi else fg)
            x += wd + space
        y += int(108 * s)
    y = max(y, int(96 * s) + 2 * int(108 * s)) + int(10 * s)  # same subline and card height whether the headline takes one line or two
    for line in wrap(d, sub, sf, W - 2 * margin):
        t = " ".join(w for w, _ in line)
        d.text(((W - d.textlength(t, font=sf)) / 2, y), t, font=sf, fill=subc)
        y += int(50 * s)
    # The real screen, without status bar, as a rounded card (no device frame).
    src = Image.open(shot).convert("RGB")
    top = y + int(44 * s)
    room = H - top - int(64 * s)
    # Show as much of the screen as fits the space, but never past the part's bottom on tall images it was set for.
    first = 66 + int(part[0] * src.height)
    fill = first + int(room * src.width / (W * 0.84))
    last = min(src.height, max(int(part[1] * src.height), fill) if H / W > 1.9 else int(part[1] * src.height))
    src = src.crop((0, first, src.width, last))
    cw = min(int(W * 0.84), int(room * src.width / src.height))
    ch = int(src.height * cw / src.width)
    card = src.resize((cw, ch), Image.LANCZOS)
    r = int(48 * s)
    mask = Image.new("L", (cw, ch), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, cw, ch), r, fill=255)
    cx = (W - cw) // 2
    shadow = Image.new("L", (W, H), 0)
    ImageDraw.Draw(shadow).rounded_rectangle((cx, top + int(18 * s), cx + cw, top + ch + int(18 * s)), r, fill=110 if look == "krem" else 200)
    shadow = shadow.filter(ImageFilter.GaussianBlur(int(36 * s)))
    img.paste((40, 30, 20) if look == "krem" else (0, 0, 0), (0, 0), shadow)
    if look == "obsidyen":
        ImageDraw.Draw(img).rounded_rectangle((cx - 2, top - 2, cx + cw + 2, top + ch + 2), r + 2, outline=(60, 62, 68), width=2)
    img.paste(card, (cx, top), mask)
    return img

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("shots"); ap.add_argument("out")
    ap.add_argument("--size", default="1080x1920"); ap.add_argument("--look", default="krem")
    ap.add_argument("--only", default="")
    a = ap.parse_args()
    size = tuple(int(v) for v in a.size.split("x"))
    os.makedirs(a.out, exist_ok=True)
    pick = {int(v) for v in a.only.split(",") if v}
    for i, (shot, title, sub, part) in enumerate(SLIDES, 1):
        if pick and i not in pick: continue
        name = re.sub(r"^[^-]*-", "", shot)
        render(os.path.join(a.shots, shot), title, sub, part, size, a.look).save(os.path.join(a.out, f"{i}-{name}"))
