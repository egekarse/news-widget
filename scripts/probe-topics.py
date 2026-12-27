"""For each category and language: every outlet's latest headlines, with the ones that match none of the category's
words listed for a look (off-topic candidates), the feed's own <category> tags, and the category's Google search.
Also, for the game outlets, where a picture could come from. Writes feeds/topics.txt. Run in CI (feed-check.yml)."""
import concurrent.futures as cf, json, re, subprocess, sys, urllib.parse, urllib.request, xml.etree.ElementTree as ET
from pathlib import Path

subprocess.run([sys.executable, "scripts/export-sources.py", "/tmp/k.json"], check=True)
cats = json.load(open("/tmp/k.json"))["categories"]
SKIP = {"NATION", "WORLD", "s:kktc", "s:politics", "s:economy"}   # broad: anything in them is on topic
W = {
 "TECHNOLOGY": "teknoloj|telefon|iphone|android|samsung|apple|google|yazılım|uygulama|bilgisayar|internet|yapay zeka|çip|işlemci|ekran|tech|software|app|phone|laptop|ai\\b|chip|cyber|siber|robot|elektrikli|tesla|microsoft|meta|oyun|5g|güncelleme|update|x\\b|whatsapp|instagram",
 "BUSINESS": "şirket|ekonomi|borsa|piyasa|dolar|euro|faiz|enflasyon|ihracat|ithalat|yatırım|satış|zam|fiyat|banka|kredi|hisse|milyon|milyar|business|market|stock|company|ceo|deal|sales|bank|price|economy|trade|firma|sektör|ticaret|vergi|maaş|asgari|altın|gold",
 "HEALTH": "sağlık|hastal|tedavi|doktor|hastane|ilaç|kanser|kalp|virüs|grip|aşı|beslen|diyet|vitamin|uyku|beyin|tıp|health|disease|cancer|drug|medical|doctor|hospital|virus|vaccine|diet|sleep|brain|study|patient|hasta|ağrı|bağışık|şeker|tansiyon|obez",
 "SCIENCE": "bilim|araştırma|keşif|uzay|nasa|gezegen|evren|fizik|kimya|biyoloj|fosil|arkeolo|dinozor|genetik|deney|science|research|study|space|planet|fossil|scientist|discover|species|tür|galaksi|kara delik|iklim|okyanus|deprem|evrim|hücre",
 "SPORTS": "maç|gol|futbol|basketbol|voleybol|lig|transfer|teknik direktör|galatasaray|fenerbahçe|beşiktaş|trabzon|şampiyon|kupa|milli takım|tenis|formula|f1|olimpiyat|sport|match|goal|league|nba|nfl|cup|coach|season|final|derbi|antrenman|oyuncu",
 "ENTERTAINMENT": "dizi|film|sinema|oyuncu|şarkı|albüm|konser|ünlü|magazin|televizyon|tv|netflix|reality|yarışma|müzik|sanatçı|movie|film|series|show|music|singer|actor|actress|album|concert|celebrity|star|hollywood|oscar|grammy|episode|season",
 "s:aviation": "havacılık|uçak|havayolu|havalimanı|thy|türk hava|pegasus|airbus|boeing|uçuş|pilot|kabin|roket|uzay|uydu|nasa|spacex|aviation|airline|airport|aircraft|flight|plane|rocket|space|satellite|drone|iha|siha|jet|hava yolu|sefer",
 "s:travel": "seyahat|tatil|otel|turizm|gezi|rota|müze|plaj|vize|uçuş|destinasyon|kamp|şehir|travel|hotel|tourism|trip|destination|beach|visa|flight|resort|cruise|museum|tur\\b|yolculuk|keşfet|kayak",
 "s:startups": "girişim|startup|yatırım|fon|melek|tohum|seri a|unicorn|kuruluş|kurucu|founder|funding|raise|venture|vc\\b|seed|series|acquire|satın al|değerleme|valuation|hızlandırıcı|accelerator|milyon dolar",
 "s:defense": "savunma|silah|ordu|tsk|aselsan|roketsan|tusaş|baykar|iha|siha|tank|füze|savaş|asker|nato|harp|donanma|fırkateyn|denizaltı|mühimmat|radar|defense|defence|military|army|missile|weapon|navy|air force|drone|war\\b|troops",
 "s:energy": "enerji|elektrik|doğalgaz|doğal gaz|petrol|akaryakıt|benzin|motorin|güneş|rüzgar|nükleer|yenilenebilir|santral|hidrojen|batarya|şebeke|kömür|energy|power|oil|gas|solar|wind|nuclear|renewable|grid|battery|hydrogen|coal|lng|opec",
 "s:logistics": "lojistik|kargo|taşıma|liman|nakliye|tedarik|depo|antrepo|konteyner|navlun|gemi|tır|demiryolu|e-ticaret|kurye|ihracat|gümrük|logistics|shipping|freight|supply chain|port|warehouse|container|cargo|trucking|rail|delivery|filo",
 "s:marketing": "pazarlama|reklam|marka|kampanya|ajans|medya|dijital|sosyal medya|influencer|tüketici|iletişim|marketing|advertis|brand|campaign|agency|consumer|media|social|creative|seo|e-ticaret|satış",
 "s:ai": "yapay zeka|yapay zekâ|ai\\b|chatgpt|openai|gemini|claude|anthropic|llm|model|makine öğren|nvidia|robot|otomasyon|artificial|machine learning|agent|ajan|copilot|deepseek|grok",
 "s:crypto": "bitcoin|btc|kripto|coin|ethereum|eth\\b|altcoin|token|blockchain|borsa|binance|stablecoin|xrp|solana|defi|nft|etf|crypto|madenc|cüzdan|wallet|usdt",
 "s:climate": "iklim|karbon|emisyon|küresel ısın|sera|sıcaklık|kuraklık|sel|yangın|çevre|enerji|yenilenebilir|sürdürülebilir|atık|plastik|geri dönüşüm|doğa|biyoçeşitlilik|cop\\d|climate|carbon|emission|warming|environment|sustainab|drought|flood|wildfire|renewable|green|yeşil|su\\b|orman|ekoloj|ekosistem|yapı",
 "s:cars": "otomobil|araba|araç|model|motor|elektrikli|suv|sedan|tesla|togg|bmw|mercedes|audi|volkswagen|toyota|renault|fiat|ford|hyundai|kia|honda|byd|fiyat listesi|test sürüş|car\\b|cars\\b|vehicle|ev\\b|engine|drive|lansman|kampanya|otv|ötv|motosiklet",
 "s:culture": "sanat|kültür|sergi|müze|kitap|roman|yazar|şair|şiir|tiyatro|sinema|film|festival|konser|müzik|opera|bale|edebiyat|arkeolo|kazı|antik|tarih|mimar|resim|heykel|art\\b|culture|exhibition|museum|book|novel|theatre|theater|festival|poet|architecture|ödül|yönetmen|galeri",
 "s:gaming": "oyun|game|gaming|playstation|ps5|ps4|xbox|nintendo|switch|steam|pc\\b|konsol|console|espor|esports|e-spor|turnuva|valorant|lol\\b|league of legends|cs2|counter|fortnite|minecraft|gta|dlc|güncelleme|beta|patch|yama|stüdyo|studio|rpg|mmo|fps|ubisoft|ea\\b|activision|blizzard|sony|riot|epic|trailer|fragman|indie|switch 2|remaster|remake|sezon",
}
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) Gozet feed check"}

def get(url, n=600_000):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=20) as r:
        return r.read(n)

def items(url):
    root = ET.fromstring(get(url))
    out = []
    for it in list(root.iter("item"))[:12] + list(root.iter("{http://www.w3.org/2005/Atom}entry"))[:12]:
        t = (it.findtext("title") or it.findtext("{http://www.w3.org/2005/Atom}title") or "").strip()
        tags = [c.text or c.get("term") or "" for c in it.findall("category") + it.findall("{http://www.w3.org/2005/Atom}category")]
        out.append((t, [x.strip() for x in tags if x and x.strip()][:3], it))
    return out

def gquery(cid, lang):
    from_model = Path("app/src/main/java/com/ege/newswidget/Model.kt").read_text()
    m = re.search(r'Topic\("%s".*?queries = (q\((.*?)\)|mapOf\((.*?)\))\)' % re.escape(cid), from_model)
    if not m: return None
    if m.group(2):
        parts = re.findall(r'"([^"]*)"', m.group(2)); qs = dict(zip(["en", "tr", "es", "de", "fr", "it"], parts))
    else:
        qs = dict(re.findall(r'"(\w+)" to "((?:[^"\\]|\\.)*)"', m.group(3)))
    q = qs.get(lang)
    if not q: return None
    loc = "hl=tr&gl=TR&ceid=TR:tr" if lang == "tr" else "hl=en-US&gl=US&ceid=US:en"
    return "https://news.google.com/rss/search?q=" + urllib.parse.quote(q.replace('\\"', '"') + " when:2d") + "&" + loc

jobs = []
for cid, langs in cats.items():
    for lang in ("tr", "en"):
        for o in langs.get(lang) or []:
            jobs.append((cid, lang, o["name"], o["url"]))
        g = gquery(cid, lang)
        if g: jobs.append((cid, lang, "(Google arama)", g))

def run(j):
    cid, lang, name, url = j
    try:
        return j, items(url), None
    except Exception as e:
        return j, [], str(e)[:80]

res = {}
with cf.ThreadPoolExecutor(12) as ex:
    for j, its, err in ex.map(run, jobs):
        res[j] = (its, err)

lines = []
for cid in cats:
    if cid in SKIP: continue
    rx = re.compile(W.get(cid, "."), re.I)
    for lang in ("tr", "en"):
        lines.append(f"\n## {cid} {lang}")
        for j, (its, err) in res.items():
            if j[0] != cid or j[1] != lang: continue
            if err: lines.append(f"- {j[2]}: ERROR {err}"); continue
            miss = [(t, tags) for t, tags, _ in its if not rx.search(t + " " + " ".join(tags))]
            lines.append(f"- {j[2]}: {len(its) - len(miss)}/{len(its)} match" + (f" | tags: {', '.join(sorted({x for _, tg, _ in its for x in tg})[:12])}" if any(tg for _, tg, _ in its) else ""))
            for t, tags in miss:
                lines.append(f"    ? {t[:95]}" + (f"  [{', '.join(tags)}]" if tags else ""))

# Pictures: per category and language, the 30 newest stories across its outlets and its Google search. "feed" is
# what the app's feed reader finds (media/enclosure, or an https <img> in the text for non-Google feeds); "page" adds
# the story page's og:image, the way PagePictures.kt does (Google links decoded first).
import email.utils, base64, html as H
MEDIA = ("{http://search.yahoo.com/mrss/}content", "{http://search.yahoo.com/mrss/}thumbnail", "enclosure")
IMG = re.compile(r"""<img[^>]+src=["'](https://[^"']+)["']""", re.I)
def feed_image(it, google):
    for tag in MEDIA:
        for e in it.findall(tag):
            u = e.get("url") or ""; t = e.get("type") or ""
            if u.startswith("https://") and (not t or "image" in t or re.search(r"\.(jpe?g|png|webp)", u, re.I)): return u
    if google: return ""
    text = (it.findtext("description") or "") + (it.findtext("{http://purl.org/rss/1.0/modules/content/}encoded") or "")
    m = IMG.search(text); return m.group(1) if m else ""
def decode(link):
    if "news.google.com" not in link: return link
    m = re.search(r"/articles/([^?/]+)", link)
    if not m: return None
    gid = m.group(1)
    try:
        page = get("https://news.google.com/rss/articles/" + gid, 300_000).decode("utf-8", "replace")
        sg = re.search(r'data-n-a-sg="([^"]+)"', page).group(1); ts = re.search(r'data-n-a-ts="([^"]+)"', page).group(1)
        inner = '["garturlreq",[["X","X",["X","X"],null,null,1,1,"US:en",null,1,null,null,null,null,null,0,1],"X","X",1,[1,1,1],1,1,null,0,0,null,0],"%s",%s,"%s"]' % (gid, ts, sg)
        freq = json.dumps([[["Fbv4je", inner, None, "generic"]]])
        req = urllib.request.Request("https://news.google.com/_/DotsSplashUi/data/batchexecute",
            data=("f.req=" + urllib.parse.quote(freq)).encode(), headers={**UA, "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8"})
        body = urllib.request.urlopen(req, timeout=20).read().decode("utf-8", "replace")
        m = re.search(r'garturlres\\",\\"(https?://[^\\"]+)', body)
        return m.group(1) if m else None
    except Exception:
        return None
BAD = re.compile(r"logo|favicon|icon|placeholder|default[-_]?(image|og|share)|og[-_]default|share[-_]default|apple-touch", re.I)
def page_image(link):
    try:
        url = decode(link)
        if not url: return "", "no address"
        page = get(url, 800_000).decode("utf-8", "replace")
        for m in re.finditer(r"<meta[^>]+>", page):
            tag = m.group(0)
            if re.search(r"""(property|name)=["'](og:image|og:image:url|twitter:image)["']""", tag):
                c = re.search(r"""content=["']([^"']+)""", tag)
                if c:
                    u = H.unescape(c.group(1))
                    if u.startswith("https://") and not re.search(r"\.(svg|gif|ico)(\?|$)", u, re.I) and not BAD.search(u.split("://")[-1].split("/", 1)[-1]):
                        return u, ""
        return "", "no og:image"
    except Exception as e:
        return "", "page " + str(e)[:40]
def when(it):
    d = it.findtext("pubDate") or it.findtext("{http://www.w3.org/2005/Atom}updated") or ""
    try: return email.utils.parsedate_to_datetime(d).timestamp()
    except Exception: return 0
lines.append("\n## pictures: first 30 stories per category (feed only -> with page pictures)")
tasks = []
for cid in cats:
    for lang in ("tr", "en"):
        pool = []
        for j, (its, err) in res.items():
            if j[0] == cid and j[1] == lang:
                g = "news.google.com" in j[3]
                for t, tags, it in its:
                    pool.append((when(it), j[2], t, (it.findtext("link") or "").strip(), feed_image(it, g)))
        if not pool: continue
        pool.sort(key=lambda x: -x[0])
        tasks.append((cid, lang, pool[:30]))
def fill(task):
    cid, lang, top = task
    out = []
    for w, src, t, link, img in top:
        why = ""
        if not img and link: page, why = page_image(link)
        else: page = ""
        out.append((src, t, bool(img), bool(img or page), why))
    return cid, lang, out
with cf.ThreadPoolExecutor(8) as ex:
    for cid, lang, out in ex.map(fill, tasks):
        n = len(out); a = sum(x[2] for x in out); b = sum(x[3] for x in out)
        lines.append(f"- {cid} {lang}: {a}/{n} -> {b}/{n}")
        missing = {}
        for src, t, f, pg, why in out:
            if not pg: missing.setdefault(src, []).append(why)
        for src, whys in missing.items():
            lines.append(f"    still none: {src} x{len(whys)} ({', '.join(sorted(set(whys)))})")
Path("feeds").mkdir(exist_ok=True)
Path("feeds/topics.txt").write_text("\n".join(lines) + "\n")
print(len(lines), "lines")
