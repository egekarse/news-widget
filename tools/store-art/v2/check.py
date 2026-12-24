"""Checks before delivery: python3 check.py FINAL_DIR metinler.json ICON.png. Stops at the first broken rule."""
import sys, os, glob, json, re
from PIL import Image, ImageFont
d, texts, icon = sys.argv[1:]; F = os.environ.get("INTER_DIR", "/usr/share/fonts/opentype/inter")
T = json.load(open(texts)); f = ImageFont.truetype(f"{F}/InterDisplay-SemiBold.otf", 100); g = ImageFont.truetype(f"{F}/Inter-Medium.otf", 42)
shots = sorted(glob.glob(d + "/[1-8]-*.png")); assert len(shots) == 8
for p, s in zip(shots, T["slaytlar"]):
    i = Image.open(p); size = 196 if s["ad"].startswith("1-") else 134; sub = [s["alt"]] if isinstance(s["alt"], str) else s["alt"]
    assert i.size == (1080, 1920) and i.mode == "RGB" and os.path.getsize(p) < 8e6, p
    w = max(f.getlength(l) for l in s["baslik"]) * size / 100 * .93; area = w * size * .99 * len(s["baslik"]) + max(g.getlength(l) for l in sub) * 55 * len(sub)
    assert area / (1080 * 1920) <= .20, (p, area); assert w + 72 < 1040, p; assert len(s["altMetin"]) <= 140, s["ad"]
    print(os.path.basename(p), f"{os.path.getsize(p) // 1024} KB", f"yazı alanı %{100 * area / 1080 / 1920:.0f}")
o = Image.open(glob.glob(d + "/*one-cikan*.png")[0]); assert o.size == (1024, 500) and o.mode == "RGB"
i = Image.open(icon); assert i.size == (512, 512) and i.mode == "RGBA" and os.path.getsize(icon) <= 1024 * 1024
assert len(T["oneCikan"]["altMetin"]) <= 140
every = json.dumps(T["slaytlar"], ensure_ascii=False) + json.dumps(T["oneCikan"], ensure_ascii=False)
for bad in (";", "Kesit", "Pulse", "en iyi", "ücretsiz", "indir", "#1", "—"): assert bad.lower() not in every.lower(), bad
assert not re.search(r"\bhem\b.*\bhem\b|yalnızca.*aynı zamanda", every)
print("Bütün denetimler geçti")
