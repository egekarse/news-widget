"""Fetches one recent story from each direct feed with the app's user agent and reports which ones
the reader would likely fail on. Read-only diagnostics; run from the Reader probe workflow."""
import json, re, sys, concurrent.futures as cf
import requests
from bs4 import BeautifulSoup

UA = "Mozilla/5.0 (Linux; Android 14) Gozet"
FEED_UA = "Mozilla/5.0 (Linux; Android) Gozet"
src = open("app/src/main/java/com/ege/newswidget/Publishers.kt", encoding="utf-8").read()
pubs = [(n, u) for n, u in re.findall(r'Publisher\("([^"]+)", "([^"]+)"\)', src) if "news.google.com" not in u]
only = sys.argv[1:] or None

def links(feed):
    r = requests.get(feed, headers={"User-Agent": FEED_UA}, timeout=20)
    if r.status_code != 200: return None
    s = BeautifulSoup(r.content, "xml")
    out = []
    for item in s.find_all(["item", "entry"]):
        link = item.find("link")
        href = ((link.get("href") or link.text) if link else "").strip()
        if href.startswith("http"):
            content = item.find("encoded")
            out.append((href, len(BeautifulSoup(content.text, "html.parser").get_text()) if content else 0))
        if len(out) == 3: break
    return out

def merlin(link):
    m = re.search(r"merlininkazani\.com/[^?#]*-(\d+)/?(?:[?#].*)?$", link)
    if not m: return 0
    j = requests.get(f"https://www.merlininkazani.com/api/article/{m.group(1)}?includeBody=true", headers={"User-Agent": UA}, timeout=15).json()
    if not j.get("bodyAvailable"): return 0
    return len(BeautifulSoup("".join(j.get("body") or []), "html.parser").get_text(" ", strip=True))

def body_len(html):
    s = BeautifulSoup(html, "html.parser")
    ld = 0
    for sc in s.find_all("script", type="application/ld+json"):
        for m in re.finditer(r'"articleBody"\s*:\s*"((?:[^"\\]|\\.)*)"', sc.string or ""):
            ld = max(ld, len(m.group(1)))
    paras = sum(len(t) for t in (p.get_text(" ", strip=True) for p in s.find_all("p")) if len(t) >= 25)
    paywall = bool(re.search(r'isAccessibleForFree"\s*:\s*"?false', html, re.I))
    return ld, paras, paywall

def one(link, feed_text):
    if feed_text > 300: return "full", "feed text"
    if merlin(link) > 200: return "full", "outlet api"
    r = requests.get(link, headers={"User-Agent": UA}, timeout=15, allow_redirects=True)
    ld, paras, paywall = body_len(r.text)
    if r.status_code in (401, 402, 403, 429): return "refused", f"{r.status_code} {r.headers.get('server','')}"
    if r.status_code != 200: return "error", str(r.status_code)
    if paywall: return "paywalled", ""
    if paras > 200 or ld > 200: return "full", ""
    if re.search(r"Just a moment|cf-chl-|captcha-delivery|px-captcha", r.text, re.I): return "refused", "challenge page"
    return "summary", f"paras={paras} ld={ld}"

def probe(p):
    name, feed = p
    try:
        items = links(feed)
    except Exception as e:
        return name, "feed-unreachable", type(e).__name__, 0
    if items is None: return name, "feed-unreachable", "status", 0
    if not items: return name, "feed-empty", "", 0
    results = []
    for link, ft in items:
        try: results.append(one(link, ft))
        except Exception as e: results.append(("error", type(e).__name__))
    kinds = [k for k, _ in results]
    best = max(set(kinds), key=kinds.count)
    return name, best, "; ".join(f"{k}{' ' + d if d else ''}" for k, d in results) + f" | {items[0][0]}", len(items)

targets = [p for p in pubs if not only or any(o.lower() in p[0].lower() for o in only)]
with cf.ThreadPoolExecutor(12) as ex:
    rows = list(ex.map(probe, targets))
import collections
seen = set(); rows = [r for r in rows if not (r[0] in seen or seen.add(r[0]))]
print("| Outlet | Result | Stories tried | Detail |\n|---|---|---|---|")
for r in sorted(rows, key=lambda r: (r[1] == "full", r[1], r[0])):
    print(f"| {r[0]} | {r[1]} | {r[3]} | {r[2][:160]} |")
print("\nCOUNTS", dict(collections.Counter(r[1] for r in rows)), "outlets", len(rows))
gn = sorted({n for n, u in re.findall(r'Publisher\("([^"]+)", "([^"]+)"\)', src) if "news.google.com" in u})
print("GOOGLE_NEWS_NOT_PROBED", len(gn), ", ".join(gn))
