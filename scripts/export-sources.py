"""Writes the shared outlet list (kaynaklar.json) from Publishers.kt, so Android and iPhone read the same outlets.
Usage: python3 scripts/export-sources.py OUT.json  (older-page support from scripts/candidates/paged.tsv)."""
import json, re, sys, datetime
from pathlib import Path

src = Path("app/src/main/java/com/ege/newswidget/Publishers.kt").read_text()
paged = {}
p = Path("scripts/candidates/paged.tsv")
if p.exists():
    for line in p.read_text().splitlines():
        url, status = line.split("\t")
        if status.startswith("PAGED"): paged[url] = status.split()[1].split("=")[0]

def blocks(start, end=None):
    body = src[src.index(start):] if end is None else src[src.index(start):src.index(end)]
    out = {}
    for m in re.finditer(r'\n    (Region\.\w+|"[\w:]+"|KKTC_TOPIC) to (listOf\((.*?)\n    \)|PUBLISHERS\.getValue\(Region\.KKTC\))', body, re.S):
        key = m.group(1).strip('"').replace("KKTC_TOPIC", "s:kktc")
        out[key] = [{"name": n, "url": u, **({"google": True} if u.startswith("https://news.google.com/") else {}),
                     **({"older": paged[u]} if u in paged else {})}
                    for n, u in re.findall(r'Publisher\("([^"]+)", "([^"]+)"\)', m.group(3) or "")]
        if m.group(2).startswith("PUBLISHERS"): out[key] = None
    return out

regions = blocks("val PUBLISHERS", "val TRADE_FEEDS")
trade = blocks("val TRADE_FEEDS", "val ENGLISH_FEEDS")
english = blocks("val ENGLISH_FEEDS")
trade["s:kktc"] = regions["Region.KKTC"]
categories = {}
for key in list(trade) + [k for k in english if k not in trade and k != "gundem"]:
    en = regions["Region.WORLD"] if key == "WORLD" else english.get(key, [])
    categories[key] = {"tr": trade.get(key) or [], "en": en or []}
data = {
    "version": 1,
    "updated": datetime.date.today().isoformat(),
    "about": "Gözet's shared outlet list. gundem: top stories and latest news by language; categories: by category id and "
             "language. google: a Google News feed scoped to the outlet; older: the feed's page parameter for older stories "
             "(?paged=2 or ?page=2). Every direct feed answered with recent stories on the date above.",
    "gundem": {"tr": regions["Region.TURKIYE"], "en": regions["Region.WORLD"] + english.get("gundem", [])},
    "categories": categories,
}
Path(sys.argv[1]).write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n")
n = sum(len(v["tr"]) + len(v["en"]) for v in categories.values()) + sum(len(v) for v in data["gundem"].values())
print("outlets:", n, "categories:", len(categories))
