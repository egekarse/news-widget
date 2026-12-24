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
    # (capture, headline, one-line subline, part of the capture as top and bottom fractions, or "widget")
    ("1-gundem.png", "Gündemin **özü**", "Günün önemli haberleri tek akışta.", (0.0, 0.78)),
    ("3-widget.png", "Manşetler|**ana ekranında**", "Boyutunu, temasını ve konularını sen seç.", "widget"),
    ("2-okuyucu-ozet.png", "Uzun haberin **kısası**", "Yapay zekâ özetiyle birkaç maddede öğren.", (0.0, 0.78)),
    ("4-bildirim-ayarlari.png", "Önemli bir şey olursa|**haberin olur**", "Son dakika, Günün Özeti ve kelime takibi.", (0.0, 0.78)),
    ("1-gundem.png", "Kim nasıl **yazmış?**", "Bir haberi kaç kaynağın verdiğini gör.", (0.1333, 0.7153)),
    ("a-karsilama.png", "Sana göre bir|**haber akışı**", "Konuları ve kaynakları sen seç.", (0.0, 0.78)),
    ("5-ses-ve-tema.png", "Vaktin yoksa **dinle**", "Doğal Türkçe sesler, internetsiz.", (0.0, 0.78)),
    ("6-koyu-tema.png", "Gece de **göz yormaz**", "Koyu tema, ayarlanabilir yazı boyutu.", (0.0, 0.78)),
]
# Where the widget sits in 3-widget.png (pixels, 1080 x 2160 capture).
WIDGET_BOX = (61, 67, 1019, 958)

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

def widget_card(src, cw, ch, look):
    """The real widget, large, on a calm home-screen background (the capture's wallpaper is busy)."""
    top_c, bottom_c = ((248, 208, 192), (236, 150, 118)) if look == "krem" else ((64, 58, 66), (38, 38, 46))
    ww = int(cw * 0.94)
    wh = int((WIDGET_BOX[3] - WIDGET_BOX[1]) * ww / (WIDGET_BOX[2] - WIDGET_BOX[0]))
    ch = min(ch, int(wh * 1.28))  # room above and below the widget, nothing more
    card = Image.new("RGB", (cw, ch))
    g = ImageDraw.Draw(card)
    for yy in range(ch):
        k = yy / max(1, ch - 1)
        g.line([(0, yy), (cw, yy)], fill=tuple(int(a + (b - a) * k) for a, b in zip(top_c, bottom_c)))
    w = src.crop(WIDGET_BOX)
    w = w.resize((ww, int(w.height * ww / w.width)), Image.LANCZOS)
    m = Image.new("L", w.size, 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, w.width, w.height), int(ww * 0.065), fill=255)
    wx, wy = (cw - ww) // 2, (ch - w.height) * 2 // 5
    sh = Image.new("L", (cw, ch), 0)
    ImageDraw.Draw(sh).rounded_rectangle((wx, wy + 14, wx + ww, wy + w.height + 14), int(ww * 0.055), fill=90)
    card.paste((20, 16, 12), (0, 0), sh.filter(ImageFilter.GaussianBlur(24)))
    card.paste(w, (wx, wy), m)
    return card

def render(shot, title, sub, part, size, look):
    W, H = size
    s = W / 1080
    bg, fg, subc = (KREM, OBSIDYEN, (92, 90, 86)) if look == "krem" else (OBSIDYEN, KREM, (178, 174, 166))
    img = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(img)
    # Headline and subline as one block, centred in a fixed band, so every image has the same spacing.
    tf, sf = font("InterDisplay-Bold.otf", int(96 * s)), font("Inter-Medium.otf", int(38 * s))
    margin = int(72 * s)
    tlh, gap, slh = int(108 * s), int(18 * s), int(50 * s)
    tlines = wrap(d, title, tf, W - 2 * margin)
    slines = wrap(d, sub, sf, W - 2 * margin)
    band_top, band_bottom = int(70 * s), int(70 * s) + 2 * tlh + gap + slh + int(40 * s)
    block = len(tlines) * tlh + gap + len(slines) * slh
    y = band_top + (band_bottom - band_top - block) // 2
    for line in tlines:
        widths = [d.textlength(w, font=tf) for w, _ in line]
        space = d.textlength(" ", font=tf)
        x = (W - (sum(widths) + space * (len(line) - 1))) / 2
        for (w, hi), wd in zip(line, widths):
            d.text((x, y), w, font=tf, fill=KIREMIT if hi else fg)
            x += wd + space
        y += tlh
    y += gap
    for line in slines:
        t = " ".join(w for w, _ in line)
        d.text(((W - d.textlength(t, font=sf)) / 2, y), t, font=sf, fill=subc)
        y += slh
    top = band_bottom + int(36 * s)
    room = H - top - int(64 * s)
    src = Image.open(shot).convert("RGB")
    if part == "widget":
        card = widget_card(src, int(W * 0.92), room, look)
    else:
        # As much of the screen as fits; tall (iPhone) images may show more than the part's bottom.
        first = 66 + int(part[0] * src.height)
        fill = first + int(room * src.width / (W * 0.84))
        last = min(src.height, max(int(part[1] * src.height), fill) if H / W > 1.9 else int(part[1] * src.height))
        src = src.crop((0, first, src.width, last))
        cw = min(int(W * 0.84), int(room * src.width / src.height))
        card = src.resize((cw, int(src.height * cw / src.width)), Image.LANCZOS)
    cw, ch = card.size
    if ch < room * 0.6:
        top += (room - ch) * 2 // 5  # a short card sits a little above the middle of the space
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
        name = re.sub(r"^[^-]*-", "", shot) if i != 5 else "kaynaklar.png"
        render(os.path.join(a.shots, shot), title, sub, part, size, a.look).save(os.path.join(a.out, f"{i}-{name}"))
