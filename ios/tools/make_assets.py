#!/usr/bin/env python3
"""Builds the iOS asset catalogs from docs/brand (needs: pip install cairosvg).

Outputs ios/Gozet/Assets.xcassets and ios/GozetWidget/Assets.xcassets. The PNGs are committed,
so CI needs nothing extra. Run again only when the brand SVGs change.
"""
import json
import re
from pathlib import Path

import cairosvg

ROOT = Path(__file__).resolve().parents[2]
BRAND = ROOT / "docs/brand"

INFO = {"info": {"author": "xcode", "version": 1}}


def write_json(path: Path, data: dict):
    path.mkdir(parents=True, exist_ok=True)
    (path / "Contents.json").write_text(json.dumps(data, indent=2) + "\n")


def wordmark_svg(name: str) -> str:
    svg = (BRAND / name).read_text()
    svg = re.sub(r'<rect[^>]*/>', "", svg, count=1)
    # The Android wordmark viewport: (20, 34) 208 x 64.
    svg = svg.replace('width="250" height="130" viewBox="0 0 250 130"', 'width="208" height="64" viewBox="20 34 208 64"')
    return svg


def catalog(base: Path):
    write_json(base, INFO)
    colors = {
        # The same tones as Android's kesitColors (Ui.kt): accent, ink, page and panel.
        "AccentColor": ("#A23015", "#FF997B"),
        "Ink": ("#111317", "#F4F1EA"),
        "Paper": ("#FFFEFA", "#111317"),
        "Card": ("#F4F1EA", "#23262B"),
    }
    if base.parent.name == "Gozet":
        colors |= {
            "Muted": ("#56514B", "#CAC4BD"),
            "ReadTitle": ("#56514B", "#99938D"),
            "Line": ("#DEDAD3", "#414349"),
            "RowLine": ("#EEECE7", "#292B30"),
            # Kil, and what stands on it.
            "Selected": ("#DDB08E", "#47261F"),
            "OnSelected": ("#6E1E0B", "#FF997B"),
            "Chip": ("#EEEAE3", "#2B2E33"),
            "Track": ("#E7E3DC", "#34373D"),
            "Brand": ("#EB4E2D", "#EB4E2D"),
        }
    for name, (light, dark) in colors.items():
        def comp(hexv):
            r, g, b = (int(hexv[i:i + 2], 16) / 255 for i in (1, 3, 5))
            return {"color": {"color-space": "srgb", "components": {
                "red": f"{r:.3f}", "green": f"{g:.3f}", "blue": f"{b:.3f}", "alpha": "1.000"}}, "idiom": "universal"}
        dark_entry = comp(dark)
        dark_entry["appearances"] = [{"appearance": "luminosity", "value": "dark"}]
        write_json(base / f"{name}.colorset", {"colors": [comp(light), dark_entry], **INFO})


def wordmark(base: Path):
    wm = base / "Wordmark.imageset"
    wm.mkdir(parents=True, exist_ok=True)
    images = []
    for variant, src in (("light", "gozet-lockup-light.svg"), ("dark", "gozet-lockup-dark.svg")):
        svg = wordmark_svg(src).encode()
        for scale in (1, 2, 3):
            fname = f"wordmark-{variant}@{scale}x.png"
            cairosvg.svg2png(bytestring=svg, write_to=str(wm / fname), output_width=130 * scale, output_height=40 * scale)
            entry = {"filename": fname, "idiom": "universal", "scale": f"{scale}x"}
            if variant == "dark":
                entry["appearances"] = [{"appearance": "luminosity", "value": "dark"}]
            images.append(entry)
    write_json(wm, {"images": images, **INFO})


# The same drawings as on Android: its own vector files (ANDROID), and the ones the shared design draws itself (ICONS).
THUMB = ("M7.7,10.7 L11.1,4.3 Q11.6,3.3 12.7,3.6 C14.2,4 15,5.3 14.7,6.8 L14.2,9.3 H18.3 C19.9,9.3 21,10.8 20.6,12.3 "
         "L18.9,18.2 C18.5,19.6 17.4,20.4 16,20.4 H7.7ZM7.7,10.7H4.9Q3.4,10.7 3.4,12.2V18.9Q3.4,20.4 4.9,20.4H7.7")
THUMB_FILLED = ("M8.9,10.7 L11.1,4.3 Q11.6,3.3 12.7,3.6 C14.2,4 15,5.3 14.7,6.8 L14.2,9.3 H18.3 C19.9,9.3 21,10.8 20.6,12.3 "
                "L18.9,18.2 C18.5,19.6 17.4,20.4 16,20.4 H8.9Z")
STROKE = 'fill="none" stroke="#000000" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"'
UP = f'<path d="{THUMB}" {STROKE}/>'
UP_FILLED = (f'<path d="{THUMB_FILLED}" fill="#000000" stroke="#000000" stroke-width="1.85" stroke-linejoin="round"/>'
             '<rect x="2.5" y="9.8" width="3.9" height="11.5" rx="1.6" fill="#000000"/>')


def line(path, width=1.8):
    return f'<path d="{path}" fill="none" stroke="#000000" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"/>'


ICONS = {
    "More": UP, "MoreFilled": UP_FILLED,
    "Less": f'<g transform="rotate(180 12 12)">{UP}</g>', "LessFilled": f'<g transform="rotate(180 12 12)">{UP_FILLED}</g>',
    "ic_menu": line("M3.5,6.5H20.5M3.5,12H20.5M3.5,17.5H20.5"),
    "ic_tag": line("M9.5,4L7.5,20M16.5,4L14.5,20M4.5,9H20.5M3.5,15H19.5"),
    "ic_eyeoff": line("M4,4L20,20M10,5.7Q17.5,4.4 21.5,12Q20.4,14 18.9,15.4M6.4,7.3Q4,9 2.5,12Q6.5,19 13,18.4Q14.7,18.2 16.1,17.5M9.7,10.2A3,3 0,0 0,14 14.3"),
    "ic_chevron": line("M9,5 L16,12 L9,19", 2),
    "ic_check": line("M5,12.5L10,17.5L19,7", 2.2),
    "ic_dots": "".join(f'<circle cx="{x}" cy="12" r="1.9" fill="#000000"/>' for x in (5, 12, 19)),
}


ANDROID = ["add", "back", "bell", "close", "external", "feed", "globe", "info", "layout", "listen", "mail_verify", "more", "refresh", "save", "saved",
           "person", "search", "settings", "share", "stop", "timer", "edit",
           "play", "pause", "skip_next", "skip_previous", "forward", "replay", "check_circle", "download", "feedback"]
# The shared design's own drawings that this branch's Android part doesn't have.
OWN = sorted(f.stem[3:] for f in (ROOT / "ios/tools/icons").glob("ic_*.xml"))


def android(name):
    """An Android vector drawing as SVG, 24 x 24."""
    xml = (ROOT / ("ios/tools/icons" if name in OWN else "app/src/main/res/drawable") / f"ic_{name}.xml").read_text()
    out = ""
    for p in re.findall(r"<path[^>]*/>", xml, re.S):
        def get(key):
            m = re.search(rf'android:{key}="([^"]*)"', p)
            return m and m[1]
        fill, stroke = get("fillColor"), get("strokeColor")
        out += f'<path d="{get("pathData")}" fill="{"none" if not fill or "transparent" in fill else "#000000"}"'
        if stroke:
            out += f' stroke="#000000" stroke-width="{get("strokeWidth")}" stroke-linecap="round" stroke-linejoin="round"'
        out += "/>"
    size = float(re.search(r'viewportWidth="([\d.]+)"', xml)[1])
    return out if size == 24 else f'<g transform="scale({24 / size})">{out}</g>'


def vector(base: Path, name: str, files: list, template=False):
    """One vector drawing, or a light and a dark one."""
    d = base / f"{name}.imageset"
    d.mkdir(parents=True, exist_ok=True)
    images = []
    for i, svg in enumerate(files):
        fname = f"{name.lower()}{'-dark' if i else ''}.pdf"
        cairosvg.svg2pdf(bytestring=svg.encode(), write_to=str(d / fname))
        e = {"filename": fname, "idiom": "universal"}
        if i:
            e["appearances"] = [{"appearance": "luminosity", "value": "dark"}]
        images.append(e)
    props = {"preserves-vector-representation": True}
    if template:
        props["template-rendering-intent"] = "template"
    write_json(d, {"images": images, **INFO, "properties": props})


def logo_parts():
    """The G and the letters after it, so the letters can fold away while reading."""
    g, letters = [], []
    for src in ("gozet-lockup-light.svg", "gozet-lockup-dark.svg"):
        svg = re.sub(r'<rect[^>]*/>', "", (BRAND / src).read_text(), count=1)
        body = svg[svg.index(">") + 1:svg.rindex("</svg>")]
        cut = body.index('<g fill="')
        def page(x, w, inner):
            # 0.4 points a unit: 24 points high in the top bar.
            return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w * 0.4:.2f}" height="24" viewBox="{x} 36.5 {w} 60">{inner}</svg>')
        g.append(page(21.6, 60.5, body[:cut]))
        letters.append(page(82.1, 142.5, body[cut:]))
    return g, letters


def main():
    app = ROOT / "ios/Gozet/Assets.xcassets"
    widget = ROOT / "ios/GozetWidget/Assets.xcassets"
    catalog(app)
    catalog(widget)
    wordmark(app)
    wordmark(widget)
    g, letters = logo_parts()
    vector(app, "LogoG", g)
    vector(app, "LogoLetters", letters)
    for name, body in (ICONS | {f"ic_{n}": android(n) for n in ANDROID + OWN}).items():
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24">{body}</svg>'
        vector(app, name, [svg], template=True)
    icon = app / "AppIcon.appiconset"
    icon.mkdir(parents=True, exist_ok=True)
    entries = []
    for variant, src in (("", "gozet-icon-dark.svg"), ("dark", "gozet-icon-dark.svg"), ("tinted", "gozet-icon-dark.svg")):
        fname = f"icon{('-' + variant) if variant else ''}-1024.png"
        cairosvg.svg2png(url=str(BRAND / src), write_to=str(icon / fname), output_width=1024, output_height=1024)
        e = {"filename": fname, "idiom": "universal", "platform": "ios", "size": "1024x1024"}
        if variant:
            e["appearances"] = [{"appearance": "luminosity", "value": variant}]
        entries.append(e)
    write_json(icon, {"images": entries, **INFO})
    # App Store icons must not have an alpha channel.
    from PIL import Image
    for p in icon.glob("*.png"):
        im = Image.open(p).convert("RGB")
        # iOS colours the tinted icon itself and expects greys.
        (im.convert("L").convert("RGB") if "tinted" in p.name else im).save(p)
    print("assets written")


if __name__ == "__main__":
    main()
