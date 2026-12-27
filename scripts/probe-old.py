#!/usr/bin/env python3
"""Advanced search limited to one old year, as the app asks Google News: how many stories come back, from which
outlets, whether their dates fall in the year, and whether the story page still opens with readable text."""
import json, re, sys, urllib.parse, urllib.request, base64, collections, html
from email.utils import parsedate_to_datetime
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/124 Mobile Safari/537.36"}
def get(u, data=None, headers=None, timeout=20):
    r = urllib.request.Request(u, data=data, headers={**UA, **(headers or {})})
    with urllib.request.urlopen(r, timeout=timeout) as f: return f.status, f.geturl(), f.read().decode("utf-8", "replace")
def decode(link):
    m = re.search(r"/articles/([^?/]+)", link)
    if not m: return link
    i = m.group(1)
    try:
        s = base64.urlsafe_b64decode(i + "=" * (-len(i) % 4)).decode("latin-1")
        if "AU_yqL" not in s:
            u = re.search(r"https?://[\x21-\x7e]+", s)
            if u: return u.group(0)
    except Exception: pass
    try:
        _, _, page = get("https://news.google.com/rss/articles/" + i)
        sg = re.search(r'data-n-a-sg="([^"]+)"', page).group(1); ts = re.search(r'data-n-a-ts="([^"]+)"', page).group(1)
        inner = json.dumps(["garturlreq", [["X", "X", ["X", "X"], None, None, 1, 1, "US:en", None, 1, None, None, None, None, None, 0, 1],
                                          "X", "X", 1, [1, 1, 1], 1, 1, None, 0, 0, None, 0], i, int(ts), sg], separators=(",", ":"))
        freq = json.dumps([[["Fbv4je", inner, None, "generic"]]], separators=(",", ":"))
        _, _, body = get("https://news.google.com/_/DotsSplashUi/data/batchexecute",
                         data=urllib.parse.urlencode({"f.req": freq}).encode(),
                         headers={"Content-Type": "application/x-www-form-urlencoded;charset=UTF-8"})
        for line in body.split("\n"):
            if line.startswith("[[") and "garturlres" in line:
                return json.loads(json.loads(line)[0][2])[1]
    except Exception as e:
        return None
    return None
def readable(url):
    try:
        st, final, page = get(url, timeout=20)
    except Exception as e:
        return "hata: " + type(e).__name__ + (" " + str(getattr(e, "code", "")) if hasattr(e, "code") else "")
    paras = [p for p in re.findall(r"<p[^>]*>(.*?)</p>", page, re.S) if len(re.sub("<[^>]+>", "", p).strip()) > 80]
    moved = urllib.parse.urlsplit(final).path.strip("/") in ("", "index.html") and urllib.parse.urlsplit(url).path.strip("/") != ""
    return "ana sayfaya yönlendi" if moved else (f"açılıyor ({len(paras)} paragraf)" if len(paras) >= 3 else f"metin yok ({len(paras)} paragraf)")
TERMS = ["deprem", "seçim", "Galatasaray", "ekonomi", "İstanbul"]
out = []
for year in (2010, 2015, 2020):
    total, inside, sources, sample = 0, 0, collections.Counter(), []
    for t in TERMS:
        q = f"{t} after:{year - 1}-12-31 before:{year + 1}-01-01"
        u = "https://news.google.com/rss/search?q=" + urllib.parse.quote(q) + "&hl=tr&gl=TR&ceid=TR:tr"
        try: _, _, x = get(u)
        except Exception as e: out.append(f"{year} {t}: arama hatası {e}"); continue
        items = re.findall(r"<item>(.*?)</item>", x, re.S)
        n_in = 0
        for it in items:
            src = html.unescape((re.search(r"<source[^>]*>(.*?)</source>", it) or [None, "?"])[1])
            d = re.search(r"<pubDate>(.*?)</pubDate>", it)
            y = parsedate_to_datetime(d.group(1)).year if d else None
            sources[src] += 1
            if y == year: n_in += 1
            if len(sample) < 6 and y == year:
                sample.append((html.unescape(re.search(r"<title>(.*?)</title>", it, re.S).group(1)), src, re.search(r"<link>(.*?)</link>", it).group(1)))
        total += len(items); inside += n_in
        out.append(f"{year} '{t}': {len(items)} haber, {n_in} tanesi {year} tarihli")
    out.append(f"== {year}: toplam {total}, yıl içinde {inside}; kaynaklar: " + ", ".join(f"{s} {n}" for s, n in sources.most_common(10)))
    for title, src, link in sample:
        real = decode(link)
        out.append(f"   {src} | {title[:70]} | {real or 'adres çözülemedi'} | {readable(real) if real else '-'}")
print("\n".join(out))
import os; os.makedirs("feeds", exist_ok=True); open("feeds/eski-arama.txt", "w").write("\n".join(out))
