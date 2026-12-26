"""Checks candidate feeds for the shared outlet list (gozet/halit-paketi/kaynaklar.json), older-page support of every
direct feed, and what the app's outlet discovery finds for a few sites. Writes results to feeds/ (TSV and text)."""
import concurrent.futures, datetime as dt, email.utils, importlib.util, re, time, urllib.parse, urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

UA = {"User-Agent": "Mozilla/5.0 (Linux; Android) Gozet"}
out = Path("feeds"); out.mkdir(exist_ok=True)

def fetch(url, timeout=15):
    t = time.time()
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=timeout) as r:
        body = r.read(8_000_000)
        return r.status, body, time.time() - t, r.geturl()

def published(value):
    try:
        i = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        try: i = email.utils.parsedate_to_datetime(value)
        except (ValueError, TypeError, OverflowError): return None
    return i if i.tzinfo else i.replace(tzinfo=dt.timezone.utc)

def items(body):
    doc = ET.fromstring(body.strip())
    rows = []
    for it in doc.findall(".//{*}item") or doc.findall(".//{*}entry"):
        title = (it.findtext("{*}title") or "").strip()
        link = (it.findtext("{*}link") or "").strip()
        if not link:
            for l in it.findall("{*}link"):
                if l.get("rel", "alternate") == "alternate" and l.get("href"): link = l.get("href"); break
        date = None
        for k in ("pubDate", "date", "published", "updated"):
            v = it.findtext("{*}" + k)
            if v and (date := published(v.strip())): break
        if title and link.startswith("http"): rows.append((title, link, date))
    return rows

def check(url):
    try:
        status, body, secs, final = fetch(url)
        rows = items(body)
        if not rows: return "FAIL", "no stories", secs, len(body)
        dates = [d for _, _, d in rows if d]
        if not dates: return "UNDATED", f"{len(rows)}", secs, len(body)
        age = (dt.datetime.now(dt.timezone.utc) - max(dates)).days
        return ("STALE" if age > 10 else "OK"), f"{len(rows)} latest={max(dates).date()} age={age}d", secs, len(body)
    except Exception as e:
        return "FAIL", type(e).__name__ + ":" + str(e)[:60], 0, 0

def paged(url):
    """Whether page 2 of the feed gives other, older stories."""
    try:
        first = items(fetch(url)[1])
        sep = "&" if "?" in url else "?"
        for param in ("paged=2", "page=2"):
            try: second = items(fetch(url + sep + param)[1])
            except Exception: continue
            a = {l for _, l, _ in first}; b = {l for _, l, _ in second}
            if second and not (b & a): return "PAGED " + param
        return "NO"
    except Exception as e:
        return "FAIL " + type(e).__name__

rows = []
for f in sorted(Path("scripts/candidates").glob("*.tsv")):
    for line in f.read_text().splitlines():
        if line.strip(): rows.append(line.split("\t"))
with concurrent.futures.ThreadPoolExecutor(12) as pool:
    results = list(pool.map(lambda r: check(r[3]), rows))
with open(out / "candidates.tsv", "w") as w:
    for r, (s, d, secs, size) in zip(rows, results):
        w.write("\t".join(r + [s, d, f"{secs:.1f}s", str(size)]) + "\n")

catalog = Path("app/src/main/java/com/ege/newswidget/Publishers.kt").read_text()
direct = sorted({u for u in re.findall(r'Publisher\("[^"]+", "(https://[^"]+)"', catalog) if "news.google.com" not in u})
direct += [r[3] for r, (s, *_ ) in zip(rows, results) if s == "OK"]
direct = sorted(set(direct))
with concurrent.futures.ThreadPoolExecutor(12) as pool:
    pages = list(pool.map(paged, direct))
with open(out / "paged.tsv", "w") as w:
    for u, p in zip(direct, pages): w.write(f"{u}\t{p}\n")

# What the app's discovery finds for Halit's three sites, and how long their feeds take.
with open(out / "discover.txt", "w") as w:
    for host in ["gamespot.com", "vg247.com", "gamerant.com"]:
        for base in (f"https://{host}", f"https://www.{host}"):
            try:
                st, body, secs, final = fetch(base)
                html = body.decode("utf-8", "replace")
                links = re.findall(r'<link[^>]+rel=["\']alternate["\'][^>]*>', html)
                w.write(f"{base} -> {st} {final} {secs:.1f}s {len(body)}B alternates={links[:4]}\n")
            except Exception as e:
                w.write(f"{base} -> FAIL {type(e).__name__} {str(e)[:80]}\n")
        for path in ["/feed", "/feed/", "/rss", "/rss.xml", "/feeds/mashup/", "/feeds/news/"]:
            for pre in ("https://", "https://www."):
                u = pre + host + path
                s, d, secs, size = check(u)
                w.write(f"  {u} {s} {d} {secs:.1f}s {size}B\n")
print(open(out / "discover.txt").read())
print("\n".join(l for l in open(out / "candidates.tsv").read().splitlines() if "\tOK\t" not in l))
