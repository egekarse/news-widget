#!/bin/bash
# Builds, checks and packs the whole delivery: bash pack.sh SHOTS PHOTOS GROUNDS ICON.png WORK_DIR TARGET_DIR PREVIOUS_OVERVIEW.png
set -euo pipefail
S=$1 P=$2 G=$3 I=$4 K=$5 T=$6 B=$7; H=$(cd "$(dirname "$0")" && pwd); R="$K/render"; Z="$K/gozet-store-assets-v2.1"
[ -e "$Z" ] && { echo "$Z already exists, choose an empty WORK_DIR"; exit 1; }
mkdir -p "$R" "$Z"/{1-play-icin-yukle,2-genel-bakis,3-emulator-ekranlari,4-duzenlenebilir-svg,5-fotograflar,6-yazi-tipi,7-uretim-scriptleri}
node "$H/build.mjs" "$S" "$G" "$R"
cp "$R"/png/[1-8]-*.png "$Z/1-play-icin-yukle/"; cp "$R/png/one-cikan.png" "$Z/1-play-icin-yukle/one-cikan-grafik-1024x500.png"; cp "$I" "$Z/1-play-icin-yukle/simge-512.png"
python3 "$H/check.py" "$Z/1-play-icin-yukle" "$H/metinler.json" "$Z/1-play-icin-yukle/simge-512.png"
python3 "$H/overview.py" "$R" "$I" "$Z/2-genel-bakis" "$B"
cp "$S"/[1-8]-*.png "$Z/3-emulator-ekranlari/"; rm -f "$Z"/3-emulator-ekranlari/8-yazi-ayarlari-*.png; cp "$R"/svg/*.svg "$Z/4-duzenlenebilir-svg/"
for n in trafik kumul ruzgar yol milli-takim ihracat ay sis kar batarya; do cp "$P/$n.jpg" "$Z/5-fotograflar/"; done
cp "$H/LISANSLAR.md" "$Z/5-fotograflar/"; F=${INTER_DIR:-/usr/share/fonts/opentype/inter}; cp "$F"/{InterDisplay-SemiBold,Inter-Medium}.otf "$Z/6-yazi-tipi/"
cp "${INTER_LICENSE:-/usr/share/doc/fonts-inter/copyright}" "$Z/6-yazi-tipi/OFL-lisansi.txt"
cp "$H"/*.{mjs,py,sh,json,txt} "$H/../../../scripts/store-shots-v2.sh" "$H/../../../app/src/debug/java/com/ege/newswidget/"StoreDemo*.kt "$Z/7-uretim-scriptleri/"
cp "$H/README.md" "$Z/BENI-OKU.md"
python3 - "$H/metinler.json" "$Z/metinler.md" <<'P'
import json, sys
t = json.load(open(sys.argv[1])); o = ["# Görsellerdeki metinler", ""]
for s in t["slaytlar"]: o += [f"## {s['ad']}", f"- Başlık: {' '.join(s['baslik'])}", f"- Alt satır: {s['alt'] if isinstance(s['alt'], str) else ' '.join(s['alt'])}", f"- Play alternatif metni: {s['altMetin']}", ""]
o += ["## Öne çıkan grafik", f"- Başlık: {' '.join(t['oneCikan']['baslik'])}", f"- Play alternatif metni: {t['oneCikan']['altMetin']}", "", f"Örnek akış görünen görsellerin köşesindeki not: {t['not']}"]
open(sys.argv[2], "w").write("\n".join(o) + "\n")
P
(cd "$K" && python3 -m zipfile -c gozet-store-assets-v2.1.zip gozet-store-assets-v2.1)
# The small one holds only what goes into Play Console, with the alt texts.
mkdir -p "$K/gozet-v2.1-play-yukleme"; cp "$Z"/1-play-icin-yukle/* "$Z/metinler.md" "$K/gozet-v2.1-play-yukleme/"
(cd "$K" && python3 -m zipfile -c gozet-v2.1-play-yukleme.zip gozet-v2.1-play-yukleme)
mkdir -p "$T"; cp "$K"/gozet-store-assets-v2.1.zip "$K"/gozet-v2.1-play-yukleme.zip "$Z"/2-genel-bakis/*.png "$T/"
