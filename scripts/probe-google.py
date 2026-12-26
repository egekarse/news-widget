"""One-off probe: which Google News searches and feed pages give older stories for a site (Game Rant, VG247)."""
import re, urllib.request, urllib.parse, pathlib
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36"}
def get(u):
    try:
        return urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=25).read().decode("utf-8", "replace")
    except Exception as e:
        return "ERR " + str(e)[:80]
def dates(x): return re.findall(r"<pubDate>([^<]+)</pubDate>", x)
out = []
eds = {"tr": "hl=tr&gl=TR&ceid=TR:tr", "en": "hl=en-US&gl=US&ceid=US:en"}
for q in ["site:gamerant.com", "site:gamerant.com before:2026-12-26", "site:gamerant.com after:2026-11-20 before:2026-12-24",
          "site:gamerant.com when:30d", "gamerant.com before:2026-12-24", "site:vg247.com", "site:vg247.com when:7d", "site:vg247.com when:60d"]:
    for e, loc in eds.items():
        x = get("https://news.google.com/rss/search?q=" + urllib.parse.quote(q) + "&" + loc)
        d = dates(x)
        out.append(f"{e}\t{q}\t{len(d)} items\t{d[0] if d else ''}\t{d[-1] if d else ''}\t{x[:60] if x.startswith('ERR') else ''}")
for u in ["https://gamerant.com/feed/", "https://gamerant.com/feed/?paged=2", "https://gamerant.com/feed?page=2", "https://gamerant.com/feed/?offset=10",
          "https://gamerant.com/gaming/", "https://gamerant.com/gaming/2/", "https://gamerant.com/sitemap.xml", "https://www.vg247.com/feed",
          "https://www.vg247.com/", "https://www.vg247.com/feed/news", "https://www.vg247.com/rss"]:
    x = get(u)
    d = dates(x); links = len(re.findall(r"<item>|<entry>|<url>", x))
    out.append(f"page\t{u}\t{len(x)} bytes\t{links} items\t{d[0] if d else ''}\t{d[-1] if d else ''}\t{x[:60] if x.startswith('ERR') else ''}")
pathlib.Path("feeds").mkdir(exist_ok=True)
pathlib.Path("feeds/probe.txt").write_text("\n".join(out) + "\n")
print("\n".join(out))
