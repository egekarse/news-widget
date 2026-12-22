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
    for name, (light, dark) in colors.items():
        def comp(hexv):
            r, g, b = (int(hexv[i:i + 2], 16) / 255 for i in (1, 3, 5))
            return {"color": {"color-space": "srgb", "components": {
                "red": f"{r:.3f}", "green": f"{g:.3f}", "blue": f"{b:.3f}", "alpha": "1.000"}}, "idiom": "universal"}
        dark_entry = comp(dark)
        dark_entry["appearances"] = [{"appearance": "luminosity", "value": "dark"}]
        write_json(base / f"{name}.colorset", {"colors": [comp(light), dark_entry], **INFO})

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


def main():
    app = ROOT / "ios/Gozet/Assets.xcassets"
    widget = ROOT / "ios/GozetWidget/Assets.xcassets"
    catalog(app)
    catalog(widget)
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
