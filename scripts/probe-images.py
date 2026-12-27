"""One-off probe: pictures inside story pages, with their wrappers and links, to find outlets' own promo banners."""
import re, urllib.request, pathlib, html
from html.parser import HTMLParser
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=25).read().decode("utf-8", "replace")
    except Exception as e: return "ERR " + str(e)[:80]
FEEDS = {"Sözcü": "https://www.sozcu.com.tr/feeds-rss-category-gundem", "Hürriyet": "https://www.hurriyet.com.tr/rss/anasayfa",
         "Cumhuriyet": "https://www.cumhuriyet.com.tr/rss/son_dakika.xml", "BirGün": "https://www.birgun.net/rss/home",
         "Odatv": "https://www.odatv.com/export/rss", "NTV": "https://www.ntv.com.tr/gundem.rss", "Sabah": "https://www.sabah.com.tr/rss/gundem.xml"}
class P(HTMLParser):
    def __init__(s): super().__init__(); s.stack = []; s.out = []
    def handle_starttag(s, t, a):
        a = dict(a)
        if t == "img":
            src = next((a[k] for k in ("src", "data-src", "data-lazy-src", "data-original") if (a.get(k) or "").startswith("http")), "")
            chain = [f"{x[0]}.{x[1].get('class','')}#{x[1].get('id','')}" + (f"[href={x[1].get('href','')}]" if x[0]=="a" else "") for x in s.stack[-5:]]
            s.out.append(f"IMG {src} alt={a.get('alt','')!r} w={a.get('width','')} h={a.get('height','')} | " + " > ".join(chain))
        elif t not in ("br","meta","link","input","source","hr"): s.stack.append((t, a))
    def handle_endtag(s, t):
        for i in range(len(s.stack)-1, -1, -1):
            if s.stack[i][0] == t: del s.stack[i:]; break
out = []
for name, f in FEEDS.items():
    links = re.findall(r"<link>(?:<!\[CDATA\[)?\s*(https?://[^<\]\s]+)", get(f))[1:4]
    for u in links:
        page = get(u); p = P()
        try: p.feed(page)
        except Exception as e: out.append("parse error " + str(e))
        out.append(f"\n## {name} {u} ({len(page)} bytes)")
        out += [l[:400] for l in p.out]
pathlib.Path("feeds").mkdir(exist_ok=True); pathlib.Path("feeds/images.txt").write_text("\n".join(out) + "\n")
print(len(out))
