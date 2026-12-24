"""Downloads the chosen photos and saves what their Commons file page says (wikitext and licence fields).

Usage: python3 fetch_photos.py photos.json OUT_DIR
"""
import io, json, os, sys, urllib.parse
from PIL import Image
sys.argv, args = [sys.argv[0], os.devnull, "/tmp/unused"], sys.argv
from find_photos import API, get, text
Image.MAX_IMAGE_PIXELS = None
out = args[2]; os.makedirs(out, exist_ok=True); info = {}
for slug, title in json.load(open(args[1])).items():
    q = dict(action="query", format="json", titles=title, prop="imageinfo|revisions|categories", rvprop="content", rvslots="main",
             cllimit=50, iiprop="url|size|extmetadata|sha1")
    page = next(iter(json.loads(get(API + urllib.parse.urlencode(q)))["query"]["pages"].values()))
    i = page["imageinfo"][0]; m = i["extmetadata"]
    info[slug] = dict(title=title, page=i["descriptionurl"], original=i["url"], size=[i["width"], i["height"]], sha1=i["sha1"],
                      creator=text(m, "Artist"), credit=text(m, "Credit"), licence=text(m, "LicenseShortName"), licence_url=text(m, "LicenseUrl"),
                      terms=text(m, "UsageTerms"), restrictions=text(m, "Restrictions"), date=text(m, "DateTimeOriginal"),
                      description=text(m, "ImageDescription"), categories=[c["title"] for c in page.get("categories", [])],
                      wikitext=page["revisions"][0]["slots"]["main"]["*"])
    im = Image.open(io.BytesIO(get(i["url"]))).convert("RGB"); im.thumbnail((3200, 3200), Image.LANCZOS)
    im.save(os.path.join(out, slug + ".jpg"), quality=90); print(slug, im.size)
    json.dump(info, open(os.path.join(out, "info.json"), "w"), ensure_ascii=False, indent=1)
