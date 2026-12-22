"""Prints the structure of one story page, to see where its text sits. Read-only diagnostics."""
import re, sys, collections, requests
from bs4 import BeautifulSoup
r = requests.get(sys.argv[1], headers={"User-Agent": "Mozilla/5.0 (Linux; Android 14) Gozet"}, timeout=20)
print(r.status_code, len(r.text), r.headers.get("content-type"))
if "json" in (r.headers.get("content-type") or ""):
    def walk(o, path=""):
        if isinstance(o, dict):
            for k, v in o.items(): walk(v, path + "." + k)
        elif isinstance(o, list):
            if o: walk(o[0], path + "[0]")
        else:
            print("json", path, type(o).__name__, str(o)[:200].replace("\n", " "))
    walk(r.json()); sys.exit(0)
s = BeautifulSoup(r.text, "html.parser")
print("tags", collections.Counter(t.name for t in s.find_all()).most_common(25))
for sc in s.find_all("script"):
    t = sc.get("type", ""); src = sc.get("src", "")
    body = sc.string or ""
    if t or len(body) > 2000: print("script", t, sc.get("id", ""), len(body), body[:300].replace("\n", " "))
for el in s.select("article, [class*=content], [class*=detail], [class*=body], [itemprop=articleBody]")[:15]:
    print("container", el.name, el.get("class"), el.get("id"), len(el.get_text(" ", strip=True)), el.get_text(" ", strip=True)[:150])

import json as _j
for sc in s.find_all("script"):
    body = sc.string or ""
    if len(body) > 20000:
        for m in re.finditer(r'fetch\(|/api/|https?://[a-z0-9.-]+/[a-z0-9/_-]*\{?|content|body', body):
            pass
        for m in re.finditer(r'.{0,160}(fetch\(|/api/|\.json).{0,200}', body):
            print("js:", m.group(0).replace("\n", " ")[:360])
for sc in s.find_all("script", type="application/ld+json"):
    print("ld keys", list(_j.loads(sc.string).keys()) if sc.string and sc.string.strip().startswith("{") else "")
