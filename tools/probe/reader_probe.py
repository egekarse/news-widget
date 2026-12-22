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

def first_link(feed):
    r = requests.get(feed, headers={"User-Agent": FEED_UA}, timeout=20)
    s = BeautifulSoup(r.content, "xml")
    for item in s.find_all(["item", "entry"])[:3]:
        link = item.find("link")
        href = (link.get("href") or link.text).strip() if link else ""
        if href.startswith("http"):
            content = item.find("content:encoded") or item.find("encoded")
            return href, len(BeautifulSoup(content.text, "html.parser").get_text()) if content else 0
    return None, 0

def body_len(html):
    s = BeautifulSoup(html, "html.parser")
    ld = 0
    for sc in s.find_all("script", type="application/ld+json"):
        for m in re.finditer(r'"articleBody"\s*:\s*"((?:[^"\\]|\\.)*)"', sc.string or ""):
            ld = max(ld, len(m.group(1)))
    paras = sum(len(t) for t in (p.get_text(" ", strip=True) for p in s.find_all("p")) if len(t) >= 25)
    paywall = bool(re.search(r'isAccessibleForFree"\s*:\s*"?false', html, re.I))
    return ld, paras, paywall

def probe(p):
    name, feed = p
    try:
        link, feed_text = first_link(feed)
        if not link: return name, "no-item", ""
        r = requests.get(link, headers={"User-Agent": UA}, timeout=15, allow_redirects=True)
        ld, paras, paywall = body_len(r.text)
        challenge = bool(re.search(r"cf-chl|challenge-platform|Just a moment|captcha", r.text, re.I))
        ok = r.status_code == 200 and (paras > 200 or ld > 200 or feed_text > 300)
        return name, "ok" if ok else "FAIL", f"{r.status_code} paras={paras} ld={ld} feed={feed_text} paywall={paywall} challenge={challenge} server={r.headers.get('server','')} {link}"
    except Exception as e:
        return name, "FAIL", f"error {type(e).__name__}: {e}"[:200]

targets = [p for p in pubs if not only or any(o.lower() in p[0].lower() for o in only)]
with cf.ThreadPoolExecutor(12) as ex:
    rows = list(ex.map(probe, targets))
fails = [r for r in rows if r[1] != "ok"]
for r in sorted(rows, key=lambda r: r[1]):
    print(f"{r[1]:7} {r[0]:32} {r[2]}")
print(f"\n{len(fails)} of {len(rows)} direct feeds look unreadable")
