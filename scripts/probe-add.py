#!/usr/bin/env python3
"""Can VGC, Polygon and Digital Foundry be added as outlets? Their own feeds, the usual feed addresses, and Google
News for the site, as the app's Feeds.find tries them."""
import re, urllib.request, urllib.parse, os
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36"}
def get(u):
    try:
        with urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=20) as f:
            return f.status, f.read().decode("utf-8", "replace")
    except Exception as e:
        return getattr(e, "code", type(e).__name__), ""
SITES = ["www.videogameschronicle.com", "www.polygon.com", "www.digitalfoundry.net", "www.eurogamer.net"]
out = []
for host in SITES:
    st, page = get(f"https://{host}/")
    out.append(f"== {host}: ana sayfa {st}")
    links = re.findall(r'<link[^>]+type="application/(?:rss|atom)\+xml"[^>]*>', page)
    feeds = [re.search(r'href="([^"]+)"', l).group(1) for l in links if re.search(r'href="([^"]+)"', l)]
    feeds = [urllib.parse.urljoin(f"https://{host}/", f) for f in feeds]
    for path in ["/feed", "/feed/", "/rss", "/rss.xml", "/feed.xml", "/rss/index.xml", "/feeds/news", "/news/feed"]:
        feeds.append(f"https://{host}{path}")
    seen = set()
    for f in feeds:
        if f in seen: continue
        seen.add(f); st, x = get(f)
        n = len(re.findall(r"<item[ >]|<entry[ >]", x))
        if n or f in feeds[:len(links)]: out.append(f"   {f}: {st}, {n} haber")
    for f in list(seen):
        st, x = get(f)
        links = re.findall(r"<item>.*?<link>(.*?)</link>", x, re.S) or re.findall(r'<entry>.*?<link[^>]+href="([^"]+)"', x, re.S)
        if links:
            for a in links[:2]:
                st2, pg = get(a.strip())
                paras = [q for q in re.findall(r"<p[^>]*>(.*?)</p>", pg, re.S) if len(re.sub("<[^>]+>", "", q).strip()) > 80]
                out.append(f"   haber sayfası {a.strip()[:80]}: {st2}, {len(paras)} paragraf")
            break
    q = urllib.parse.quote(f"site:{host.removeprefix('www.')} when:14d")
    st, x = get(f"https://news.google.com/rss/search?q={q}&hl=en-US&gl=US&ceid=US:en")
    out.append(f"   Google site araması: {st}, {len(re.findall('<item>', x))} haber")
print("\n".join(out)); os.makedirs("feeds", exist_ok=True); open("feeds/eklenemeyen.txt", "w").write("\n".join(out))
