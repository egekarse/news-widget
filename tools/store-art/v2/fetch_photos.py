"""Downloads the chosen photos (Commons' own 3840 px rendering) and saves what their file page says.

Usage: python3 fetch_photos.py photos.json OUT_DIR
One request for all file pages, then one slow request per photo. A photo that fails is reported, the rest are kept.
"""
import json, os, sys, urllib.parse
ARGS = sys.argv[1:]
sys.argv = [sys.argv[0], os.devnull, "/tmp/unused"]
from find_photos import API, get, text

photos = json.load(open(ARGS[0])); out = ARGS[1]; os.makedirs(out, exist_ok=True)
slugs = {title: slug for slug, title in photos.items()}
q = dict(action="query", format="json", titles="|".join(slugs), prop="imageinfo|revisions", rvprop="content", rvslots="main",
         iiprop="url|size|extmetadata|sha1", iiurlwidth=3840)
info = {}
for page in json.loads(get(API + urllib.parse.urlencode(q)))["query"]["pages"].values():
    i = page["imageinfo"][0]; m = i["extmetadata"]
    info[slugs[page["title"]]] = dict(
        title=page["title"], page=i["descriptionurl"], original=i["url"], thumb=i.get("thumburl"), size=[i["width"], i["height"]], sha1=i["sha1"],
        creator=text(m, "Artist"), credit=text(m, "Credit"), licence=text(m, "LicenseShortName"), licence_url=text(m, "LicenseUrl"),
        terms=text(m, "UsageTerms"), restrictions=text(m, "Restrictions"), date=text(m, "DateTimeOriginal"),
        description=text(m, "ImageDescription"), wikitext=page["revisions"][0]["slots"]["main"]["*"])
json.dump(info, open(os.path.join(out, "info.json"), "w"), ensure_ascii=False, indent=1)
for slug, i in info.items():
    for url in (i["thumb"], (i["thumb"] or "").replace("/3840px-", "/1920px-")):
        try: data = get(url)
        except Exception as e: print(slug, url[:80], e, flush=True); continue
        open(os.path.join(out, slug + ".jpg"), "wb").write(data); print(slug, len(data), flush=True); break
