"""Compares today's Gündem (Google News top order) with a ranking by coverage that drops filler."""
import re, html, urllib.request, json, sys

def get(u):
    return urllib.request.urlopen(urllib.request.Request(u, headers={"User-Agent": "Mozilla/5.0"}), timeout=20).read().decode("utf-8", "ignore")

FILLER = re.compile(r"(kılavuz|tercih (işlemleri|ekranı)|nasıl (yapılır|başvurulur|alınır)|ne zaman|saat kaçta|hangi kanalda|canlı izle|"
    r"burç|namaz vakt|ezan vakt|imsakiye|iftar vakt|sahur|çekiliş sonuç|milli piyango|şans topu|sayısal loto|on numara|süper loto|"
    r"nöbetçi eczane|elektrik kesinti|su kesinti|kimdir|kaç yaşında|nereli|evli mi|yeni bölüm|fragman|reyting|ne demek|anlamı ne|"
    r"tarifi|puan durumu|başvuru şart|sonuçları açıklandı mı|maç özeti|hangi gün|tatil mi|resmi tatil|altın fiyatları|güncel liste)", re.I)
QUESTION = re.compile(r"\b(mi|mı|mu|mü|ne|nasıl|nedir|kimdir|nerede|kaç)\b[^.]*\?\s*$", re.I)

def caps(t):
    letters = [c for c in t if c.isalpha()]
    return len(letters) > 12 and sum(c.isupper() for c in letters) / len(letters) > 0.6

def filler(t):
    return bool(FILLER.search(t)) or bool(QUESTION.search(t)) or caps(t) or bool(re.search(r"son dakika\W*$", t, re.I))

def items(xml):
    out = []
    for it in re.findall(r"<item>(.*?)</item>", xml, re.S):
        t = html.unescape(re.search(r"<title>(.*?)</title>", it, re.S).group(1))
        src = re.search(r"<source[^>]*>(.*?)</source>", it, re.S)
        d = html.unescape((re.search(r"<description>(.*?)</description>", it, re.S) or [None, ""])[1] if re.search(r"<description>", it) else "")
        srcs = set(re.findall(r"<font color=\"#6f6f6f\">(.*?)</font>", d))
        out.append({"t": t, "src": src.group(1) if src else "", "n": max(1, len(srcs))})
    return out

for loc, name in (("hl=tr&gl=TR&ceid=TR:tr", "TR"), ("hl=en-US&gl=US&ceid=US:en", "WORLD/US")):
    top = items(get("https://news.google.com/rss?" + loc))
    print(f"==== {name}: {len(top)} stories ====")
    print("-- now (Google order) --")
    for i, a in enumerate(top[:25]):
        print(f"{i+1:2}. [{a['n']} src]{' FILLER' if filler(a['t']) else ''} {a['t'][:120]}")
    ranked = []
    for i, a in enumerate(top):
        if filler(a["t"]): continue
        score = min(a["n"], 8) * 1.0 + max(0, 10 - i) * 0.3
        if a["n"] < 2 and i >= 8: continue
        ranked.append((score, a))
    ranked.sort(key=lambda x: -x[0])
    print("-- proposed --")
    for i, (s, a) in enumerate(ranked[:25]):
        print(f"{i+1:2}. ({s:.1f}, {a['n']} src) {a['t'][:120]}")
