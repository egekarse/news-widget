"""Prints the structure of one story page, to see where its text sits. Read-only diagnostics."""
import re, sys, collections, requests
from bs4 import BeautifulSoup
r = requests.get(sys.argv[1], headers={"User-Agent": "Mozilla/5.0 (Linux; Android 14) Gozet"}, timeout=20)
print(r.status_code, len(r.text), r.headers.get("content-type"))
s = BeautifulSoup(r.text, "html.parser")
print("tags", collections.Counter(t.name for t in s.find_all()).most_common(25))
for sc in s.find_all("script"):
    t = sc.get("type", ""); src = sc.get("src", "")
    body = sc.string or ""
    if t or len(body) > 2000: print("script", t, sc.get("id", ""), len(body), body[:300].replace("\n", " "))
for el in s.select("article, [class*=content], [class*=detail], [class*=body], [itemprop=articleBody]")[:15]:
    print("container", el.name, el.get("class"), el.get("id"), len(el.get_text(" ", strip=True)), el.get_text(" ", strip=True)[:150])
