"""Offline source and optional APK/AAB audit. Run from project root with Python 3.10+."""
import re
import subprocess
import sys
import tempfile
from pathlib import Path
from xml.etree import ElementTree as ET
from zipfile import ZipFile

res = Path("app/src/main/res")
brand = Path("docs/brand")
ns = "{http://schemas.android.com/apk/res/android}"
android = res / "drawable"
palette = {"#111317", "#F4F1EA", "#EB4E2D", "#FFFFFF", "#000000"}
identity = (1., 1., 0., 0.)


def paths(node, transform=identity, color=None):
    """Compare accumulated scale + translation, including mirrored font coordinates."""
    sx, sy, x, y = transform
    attrs = node.attrib
    color = attrs.get("fill", attrs.get(ns+"fillColor", color))
    if color:
        color = color.replace("#FF", "#", 1) if len(color) == 9 and color.startswith("#FF") else color
        assert color in palette, color
    kind = node.tag.split("}")[-1]
    if kind == "group":
        assert not any(ns+k in attrs for k in ("rotation", "pivotX", "pivotY"))
        x += sx * float(attrs.get(ns+"translateX", 0))
        y += sy * float(attrs.get(ns+"translateY", 0))
        sx *= float(attrs.get(ns+"scaleX", 1))
        sy *= float(attrs.get(ns+"scaleY", 1))
    for op, args in re.findall(r"(\w+)\(([^)]+)\)", attrs.get("transform", "")):
        a, *rest = map(float, args.split())
        if op == "scale":
            sx *= a
            sy *= rest[0] if rest else a
        else:
            assert op == "translate"
            x += sx * a
            y += sy * (rest or [0])[0]
    if kind == "path":
        data = attrs.get("d") or attrs[ns+"pathData"]
        yield color, re.sub(r"[ ,]", "", data), tuple(round(q, 7) for q in (sx, sy, x, y))
    else:
        assert kind in {"vector", "svg", "rect", "g", "group"}
        for child in node:
            yield from paths(child, (sx, sy, x, y), color)


def svg(name):
    return ET.parse(brand / ("gozet-" + name + ".svg")).getroot()


def vector(name):
    return ET.parse(android / (name + ".xml")).getroot()


def compare(src, dst, wh, offset=identity):
    v = vector(dst)
    assert tuple(float(v.get(ns + "viewport" + side)) for side in ("Width", "Height")) == wh
    assert list(paths(svg(src), offset)) == list(paths(v)), dst


assert len(list(brand.glob("gozet-*.svg"))) == len(list(brand.glob("kesit-*.svg"))) == 11
for theme, bg in [("light", "#F4F1EA"), ("dark", "#111317")]:
    logo = svg("lockup-" + theme)
    assert [n.get("aria-label") for n in logo.iter() if "aria-label" in n.attrib] == ["özet"]
    assert len(list(paths(logo))) == 6
    for name in ("icon-", "adaptive-background-", "lockup-"):
        assert svg(name + theme)[0].get("fill") == bg
    assert list(paths(svg("icon-" + theme))) == list(paths(svg("adaptive-foreground-" + theme)))
    compare("lockup-" + theme, "kesit_wordmark_" + theme, (208, 64), (1, 1, -20, -34))
compare("adaptive-foreground-dark", "ic_launcher_fg", (108, 108))
compare("adaptive-monochrome", "ic_launcher_mono", (108, 108))
compare("notification", "ic_notification", (100, 100))
assert list(paths(svg("symbol"))) == list(paths(svg("adaptive-foreground-light")[0][0]))
assert "#111317" in (res / "values/themes.xml").read_text()
print("11 SVGs, both wordmarks, adaptive, monochrome and notification paths OK")


def resources(name):
    root = ET.parse(res / name / "strings.xml").getroot()
    values = {item.get("name"): "".join(item.itertext()) for item in root}
    assert len(root) == len(values)
    assert not any(re.search(r"kesit|\bpulse\b", text, re.I) for text in values.values())
    assert values["app_name"] == "Gözet" and values["publisher_brand"] == "Aegean Works"
    return values


en, tr = resources("values"), resources("values-tr")
assert en.keys() == tr.keys(), en.keys() ^ tr.keys()
assert tr["digest_title"] == "Günün Özeti" and en["digest_title"] == "Gözet Daily"
for key in en:
    fmt = r"%(?:\d+\$)?[\d.]*[a-zA-Z]"
    assert sorted(re.findall(fmt, en[key])) == sorted(re.findall(fmt, tr[key])), key
print(len(en), "localised keys and format arguments OK")
legal = Path("docs/legal")
documents = list(legal.glob("*/*.md"))
assert len(documents) == 16
agreement = Path("app/src/main/java/com/ege/newswidget/AccountAgreement.kt").read_text()
for k, names in [("TERMS", ["terms-of-use", "kullanim-kosullari"]),
                 ("NOTICE", ["kvkk-information-notice", "kvkk-aydinlatma-metni"]),
                 ("PRIVACY", ["privacy-policy", "gizlilik-politikasi"])]:
    version = re.search(r'const val ' + k + r' = "([\d.]+)"', agreement)[1]
    for lang, doc in zip(("en", "tr"), names):
        assert version in (legal/lang/(doc+".md")).read_text().splitlines()[2]
print("TR/EN gate versions OK. Legal completeness and approval require separate review.")

future = {"subscription-terms", "abonelik-kosullari", "consent-personalised-ads", "acik-riza-kisisellestirilmis-reklam"}
for arg in sys.argv[1:]:
    paid = arg.startswith("future=")
    file = arg.removeprefix("future=")
    with ZipFile(file) as z, tempfile.TemporaryDirectory() as folder:
        expected = {str(p.relative_to(legal)) for p in documents if paid or p.stem not in future}
        actual = {m[1] for n in z.namelist() if (m := re.fullmatch(r"(?:base/)?assets/((?:tr|en)/.+\.md)", n))}
        assert actual == expected, actual ^ expected
        libs = [n for n in z.namelist() if n.endswith(".so")]
        assert libs
        for n in libs:
            f = Path(folder)/"lib.so"
            f.write_bytes(z.read(n))
            out = subprocess.check_output(["readelf", "-lW", str(f)], text=True)
            align = [int(line.split()[-1], 16) for line in out.splitlines() if line.strip().startswith("LOAD ")]
            assert align and min(align) >= 16384, (n, align)
        print(file, len(actual), "legal assets,", len(libs), "ELF files with >=16 KB LOAD alignment")
    if file.endswith(".apk"):
        subprocess.run(["zipalign", "-c", "-P", "16", "4", file], check=True)
        permissions = subprocess.check_output(["aapt", "dump", "permissions", file], text=True)
        assert "com.ege.newswidget" in permissions
        if not paid:
            assert not re.search("permission.(AD_ID|ACCESS_ADSERVICES|BILLING)", permissions)
        print("APK alignment and permissions checked")
