"""Checks candidate news feeds: the given address, else the feed the home page points to."""
import re, urllib.request, sys
C = {
 "NL": ["https://feeds.nos.nl/nosnieuwsalgemeen", "https://www.nu.nl/rss/Algemeen", "https://www.telegraaf.nl/rss", "https://www.rtlnieuws.nl/rss.xml",
        "https://www.volkskrant.nl/voorpagina/rss.xml", "https://www.nrc.nl/rss/", "https://www.trouw.nl/voorpagina/rss.xml", "https://www.ad.nl/home/rss.xml", "https://www.parool.nl/voorpagina/rss.xml"],
 "AT": ["https://rss.orf.at/news.xml", "https://www.derstandard.at/rss", "https://www.diepresse.com/rss/", "https://kurier.at/xml/rss", "https://www.krone.at/rss",
        "https://www.kleinezeitung.at/rss/home", "https://www.sn.at/xml/rss", "https://www.heute.at/rss", "https://www.profil.at/rss"],
 "BE": ["https://www.vrt.be/vrtnws/nl.rss.articles.xml", "https://www.standaard.be/rss/section/1f2838d4-99ea-49f0-9102-138784c7ea7c", "https://www.hln.be/home/rss.xml",
        "https://www.lesoir.be/rss/81853/cible_principale", "https://rss.rtbf.be/article/rss/highlight_rtbf_info.xml", "https://www.lalibre.be/arc/outboundfeeds/rss/?outputType=xml",
        "https://www.brusselstimes.com/feed", "https://www.demorgen.be/in-het-nieuws/rss.xml", "https://www.nieuwsblad.be/rss/section/55178e67-15a8-4ddd-a3d8-bfe5708f8932"],
 "SE": ["https://www.svt.se/nyheter/rss.xml", "https://api.sr.se/api/rss/program/83", "https://www.dn.se/rss/", "https://rss.aftonbladet.se/rss2/small/pages/sections/senastenytt/",
        "https://feeds.expressen.se/nyheter/", "https://www.svd.se/feed/articles.rss", "https://www.gp.se/rss/nyheter", "https://www.thelocal.se/feeds/rss.php"],
 "KKTC": ["https://www.kibrispostasi.com/rss", "https://www.yeniduzen.com/rss", "https://www.havadiskibris.com/rss", "https://www.kibrisgenctv.com/rss",
          "https://www.gundemkibris.com/rss", "https://www.detaykibris.com/rss", "https://www.yenibakisgazetesi.com/rss", "https://www.kibrismanset.com/rss.xml",
          "https://www.brtk.net/feed/", "https://www.diyaloggazetesi.com/rss", "https://www.kibrisgazetesi.com/rss", "https://www.kibristime.com/rss"],
}
def get(u):
    r = urllib.request.urlopen(urllib.request.Request(u, headers={"User-Agent": "Mozilla/5.0 (Linux; Android 14) Pulse"}), timeout=15)
    return r.read().decode("utf-8", "ignore")
def items(x): return len(re.findall(r"<item[ >]|<entry[ >]", x))
for region, urls in C.items():
    print("=====", region)
    for u in urls:
        ok = None
        try:
            x = get(u)
            if items(x) >= 3: ok = u
            else:
                host = re.match(r"https://[^/]+", u).group(0)
                h = get(host)
                for f in re.findall(r'<link[^>]+type="application/(?:rss|atom)\+xml"[^>]*>', h):
                    href = re.search(r'href="([^"]+)"', f)
                    if not href: continue
                    v = href.group(1); v = v if v.startswith("http") else host + v
                    try:
                        if items(get(v)) >= 3: ok = v; break
                    except Exception: pass
        except Exception as e:
            print("  FAIL", u, type(e).__name__, str(e)[:60]); continue
        if ok:
            x = get(ok); t = re.findall(r"<title>(?:<!\[CDATA\[)?(.*?)(?:\]\]>)?</title>", x)
            print(f"  OK {ok} items={items(x)} | {t[1][:70] if len(t)>1 else ''}")
        else:
            print("  NOFEED", u)
