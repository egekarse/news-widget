"""Prints current headlines from every feed in Publishers.kt that mention a term. Read-only diagnostics."""
import re, sys, concurrent.futures as cf, requests
from bs4 import BeautifulSoup
term = sys.argv[1].lower()
src = open("app/src/main/java/com/ege/newswidget/Publishers.kt", encoding="utf-8").read()
pubs = re.findall(r'Publisher\("([^"]+)", "([^"]+)"\)', src)
def titles(p):
    name, url = p
    try:
        r = requests.get(url.replace("&amp;", "&"), headers={"User-Agent": "Mozilla/5.0 (Linux; Android) Gozet"}, timeout=20)
        s = BeautifulSoup(r.content, "xml")
        return [(name, (i.find("title").text or "").strip()) for i in s.find_all(["item", "entry"]) if i.find("title")]
    except Exception:
        return []
with cf.ThreadPoolExecutor(16) as ex:
    rows = [t for res in ex.map(titles, pubs) for t in res]
seen = set()
for name, t in rows:
    if term in t.lower() and t not in seen:
        seen.add(t); print(f"TITLE\t{name}\t{t}")
