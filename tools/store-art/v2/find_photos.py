"""Finds public domain and CC0 photo candidates on Wikimedia Commons for the store's sample stories.

Usage: python3 find_photos.py QUERIES.txt OUT_DIR    (one search per line)
Writes one contact sheet per search and candidates.json with file page, creator and licence as Commons gives them.
A candidate is only a lead: open its file page and read the licence before using it.
"""
import io, json, os, re, sys, time, urllib.parse, urllib.request
from PIL import Image, ImageDraw

API = "https://commons.wikimedia.org/w/api.php?"
UA = {"User-Agent": "store-art-photo-search/1.0 (python-urllib)"}

def get(url):
    for wait in (0, 5, 20):
        time.sleep(wait)
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=40).read()
        except Exception as e:
            err = e
    raise err

def text(meta, key):
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", (meta.get(key) or {}).get("value", ""))).strip()

out = sys.argv[2]; os.makedirs(out, exist_ok=True)
found = {}
for n, q in enumerate(l.strip() for l in open(sys.argv[1]) if l.strip()):
    params = dict(action="query", format="json", generator="search", gsrnamespace=6, gsrlimit=30,
                  gsrsearch=f"{q} haslicense:unrestricted filetype:bitmap filew:>2000", prop="imageinfo",
                  iiprop="url|size|extmetadata", iiurlwidth=500)
    pages = json.loads(get(API + urllib.parse.urlencode(params))).get("query", {}).get("pages", {})
    items = []
    for p in sorted(pages.values(), key=lambda p: p["index"]):
        i = p["imageinfo"][0]; m = i.get("extmetadata", {})
        items.append(dict(title=p["title"], page=i["descriptionurl"], url=i["url"], thumb=i.get("thumburl", ""),
                          w=i["width"], h=i["height"], creator=text(m, "Artist")[:120], licence=text(m, "LicenseShortName"),
                          credit=text(m, "Credit")[:160], about=text(m, "ImageDescription")[:200]))
    sheet = Image.new("RGB", (6 * 330, 5 * 260), "white"); d = ImageDraw.Draw(sheet)
    for k, it in enumerate(items):
        try: im = Image.open(io.BytesIO(get(it["thumb"]))).convert("RGB")
        except Exception as e: it["error"] = str(e); continue
        im.thumbnail((322, 236)); x, y = (k % 6) * 330, (k // 6) * 260
        sheet.paste(im, (x, y + 16)); d.text((x, y + 2), f"{k} {it['w']}x{it['h']} {it['licence']}", fill="red")
        time.sleep(0.2)
    slug = f"{n:02d}-" + re.sub(r"\W+", "-", q.lower())
    sheet.save(os.path.join(out, slug + ".jpg"), quality=80)
    found[slug] = items; print(slug, len(items))
json.dump(found, open(os.path.join(out, "candidates.json"), "w"), ensure_ascii=False, indent=1)
