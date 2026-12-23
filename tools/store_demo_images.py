"""Draws the plain illustrations used by the store screenshots' sample stories. No photos, no logos."""
import math, random
from PIL import Image, ImageDraw
W, H = 1200, 675
out = "docs/store-demo/img/"
def grad(top, bottom):
    im = Image.new("RGB", (W, H)); d = ImageDraw.Draw(im)
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=tuple(int(top[i] * (1 - t) + bottom[i] * t) for i in range(3)))
    return im, d
def wind():
    im, d = grad((120, 170, 215), (230, 240, 248))
    d.polygon([(0, 520), (300, 430), (650, 500), (1000, 420), (1200, 470), (1200, 675), (0, 675)], fill=(96, 140, 90))
    for x, s in [(260, 1.0), (620, 1.25), (950, 0.9)]:
        top = 520 - 330 * s
        d.polygon([(x - 8 * s, 520), (x + 8 * s, 520), (x + 4 * s, top), (x - 4 * s, top)], fill=(245, 245, 245))
        for a in (90, 210, 330):
            r = math.radians(a)
            d.line([(x, top), (x + 150 * s * math.cos(r), top - 150 * s * math.sin(r))], fill=(250, 250, 250), width=int(10 * s))
        d.ellipse([x - 10 * s, top - 10 * s, x + 10 * s, top + 10 * s], fill=(220, 220, 220))
    im.save(out + "ruzgar.jpg", quality=88)
def train():
    im, d = grad((250, 200, 140), (250, 235, 210))
    d.rectangle([0, 470, W, H], fill=(140, 130, 120))
    for i in range(-10, 30):
        d.line([(600 + i * 60, 470), (600 + i * 160, H)], fill=(110, 100, 92), width=6)
    d.line([(560, 470), (0, H)], fill=(80, 80, 80), width=10); d.line([(640, 470), (W, H)], fill=(80, 80, 80), width=10)
    d.rounded_rectangle([330, 250, 870, 470], 60, fill=(235, 78, 45))
    d.rectangle([380, 290, 820, 360], fill=(40, 50, 60))
    d.ellipse([420, 400, 470, 450], fill=(255, 240, 200)); d.ellipse([730, 400, 780, 450], fill=(255, 240, 200))
    im.save(out + "tren.jpg", quality=88)
def bridge():
    im, d = grad((40, 70, 120), (230, 150, 110))
    d.rectangle([0, 470, W, H], fill=(30, 60, 100))
    d.rectangle([0, 380, W, 400], fill=(50, 50, 60))
    for x in (300, 900):
        d.rectangle([x - 18, 120, x + 18, 470], fill=(60, 60, 70))
        for k in range(0, 300, 24):
            d.line([(x, 130), (x - 300 + k, 385)], fill=(90, 90, 100), width=2); d.line([(x, 130), (x + 300 - k, 385)], fill=(90, 90, 100), width=2)
    for i in range(40):
        y = 480 + i * 5; d.line([(random.Random(i).randint(0, W), y), (random.Random(i + 99).randint(0, W), y)], fill=(70, 100, 150), width=2)
    im.save(out + "kopru.jpg", quality=88)
def solar():
    im, d = grad((90, 160, 230), (200, 225, 245))
    d.ellipse([950, 60, 1080, 190], fill=(255, 220, 110))
    d.rectangle([0, 470, W, H], fill=(150, 170, 110))
    for row in range(3):
        for col in range(5):
            x0 = 80 + col * 220 + row * 30; y0 = 420 + row * 70
            d.polygon([(x0, y0), (x0 + 190, y0), (x0 + 170, y0 + 55), (x0 - 20, y0 + 55)], fill=(30, 55, 110))
            for k in range(1, 4):
                d.line([(x0 + k * 47, y0), (x0 + k * 47 - 20, y0 + 55)], fill=(110, 140, 200), width=2)
    im.save(out + "gunes.jpg", quality=88)
def lake():
    im, d = grad((150, 190, 230), (240, 245, 250))
    d.polygon([(0, 420), (250, 160), (430, 380), (620, 120), (900, 400), (1050, 260), (1200, 380), (1200, 460), (0, 460)], fill=(90, 110, 140))
    d.polygon([(250, 160), (300, 220), (200, 220)], fill=(250, 250, 250)); d.polygon([(620, 120), (680, 190), (565, 190)], fill=(250, 250, 250))
    d.rectangle([0, 460, W, H], fill=(70, 130, 170))
    im.save(out + "gol.jpg", quality=88)
def city():
    im, d = grad((25, 30, 60), (90, 70, 120))
    rnd = random.Random(3)
    x = 0
    while x < W:
        w = rnd.randint(60, 140); h = rnd.randint(150, 420)
        d.rectangle([x, H - h, x + w, H], fill=(20, 22, 40))
        for wy in range(H - h + 20, H - 20, 28):
            for wx in range(x + 12, x + w - 12, 24):
                if rnd.random() < 0.45: d.rectangle([wx, wy, wx + 10, wy + 14], fill=(255, 210, 120))
        x += w + 6
    im.save(out + "sehir.jpg", quality=88)
def books():
    im, d = grad((245, 235, 220), (225, 210, 190))
    rnd = random.Random(5)
    for shelf in (230, 470):
        d.rectangle([60, shelf, 1140, shelf + 18], fill=(120, 80, 50))
        x = 80
        while x < 1120:
            w = rnd.randint(26, 54); h = rnd.randint(140, 200)
            d.rectangle([x, shelf - h, x + w, shelf], fill=rnd.choice([(235, 78, 45), (40, 60, 90), (90, 130, 90), (200, 160, 60), (110, 70, 120)]))
            x += w + 4
    im.save(out + "kitap.jpg", quality=88)
def field():
    im, d = grad((60, 140, 70), (40, 110, 55))
    for i in range(0, W, 120): d.rectangle([i, 0, i + 60, H], fill=(55, 130, 65))
    d.rectangle([80, 60, 1120, 615], outline=(245, 245, 245), width=6)
    d.line([(600, 60), (600, 615)], fill=(245, 245, 245), width=6)
    d.ellipse([500, 237, 700, 437], outline=(245, 245, 245), width=6)
    d.rectangle([80, 207, 260, 467], outline=(245, 245, 245), width=6); d.rectangle([940, 207, 1120, 467], outline=(245, 245, 245), width=6)
    im.save(out + "saha.jpg", quality=88)
def lighthouse():
    im, d = grad((240, 170, 120), (110, 90, 140))
    d.rectangle([0, 500, W, H], fill=(50, 70, 110))
    d.polygon([(560, 500), (640, 500), (625, 200), (575, 200)], fill=(245, 245, 240))
    for y in (260, 340, 420): d.polygon([(570 - (y - 200) // 20, y), (630 + (y - 200) // 20, y), (632 + (y - 200) // 18, y + 30), (568 - (y - 200) // 18, y + 30)], fill=(235, 78, 45))
    d.rectangle([565, 170, 635, 200], fill=(60, 60, 70)); d.polygon([(560, 170), (640, 170), (600, 130)], fill=(60, 60, 70))
    d.polygon([(600, 185), (1200, 80), (1200, 240)], fill=(255, 235, 170))
    im.save(out + "fener.jpg", quality=88)
def satellite():
    im, d = grad((5, 10, 30), (20, 30, 70))
    rnd = random.Random(7)
    for _ in range(160):
        x, y = rnd.randint(0, W), rnd.randint(0, H); d.point((x, y), fill=(255, 255, 255))
    d.ellipse([-200, 420, 700, 1100], fill=(40, 100, 170))
    d.rectangle([700, 260, 800, 340], fill=(200, 200, 210))
    d.rectangle([480, 275, 690, 325], fill=(40, 60, 130)); d.rectangle([810, 275, 1020, 325], fill=(40, 60, 130))
    im.save(out + "uydu.jpg", quality=88)
for f in (wind, train, bridge, solar, lake, city, books, field, lighthouse, satellite): f()
