#!/usr/bin/env python3
"""Writes Localizable.strings (tr, en) for the app and the widget.

Country and section names come from the Android resources so both apps use the same words.
UI strings for iOS live in the table below. Usage: python3 ios/tools/gen_strings.py [--check]
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"

UI = {
    "alert.breaking": ("Son dakika", "Breaking news"),
    "alert.highlight": ("Öne çıkan", "Highlight"),
    "alert.digest": ("Günün Özeti", "Gözet Daily"),
    "categories.shown": ("Menüde görünenler", "Shown in the menu"),
    "categories.more": ("Eklenebilecek kategoriler", "More categories"),
    "categories.footer": ("Sıralamak için sürükle. Spor veya Magazin kapalıyken o haberler Gündem'de, widget'ta ve bildirimlerde de görünmez.",
                          "Drag to reorder. With Sports or Showbiz off, those stories stay out of Top stories, the widget and alerts too."),
    "common.done": ("Bitti", "Done"),
    "countries.home": ("Ana ülke", "Home country"),
    "countries.tabs": ("Ülke sekmeleri", "Country tabs"),
    "feed.failed": ("Haberler yüklenemedi", "Couldn't load the news"),
    "feed.failed.detail": ("İnternet bağlantını kontrol edip tekrar dene.", "Check your connection and try again."),
    "feed.retry": ("Tekrar dene", "Try again"),
    "feed.loading": ("Yükleniyor", "Loading"),
    "feed.now": ("az önce", "just now"),
    "feed.outlets": ("+%d kaynak", "+%d outlets"),
    "legal.terms": ("Kullanım koşulları", "Terms of use"),
    "legal.privacy": ("Gizlilik politikası", "Privacy policy"),
    "legal.notice": ("Aydınlatma metni", "Privacy notice (KVKK)"),
    "legal.request": ("Başvuru formu", "Data request form"),
    "legal.iphone": ("iPhone sürümü eki", "iPhone addendum"),
    "legal.iphone_note": ("iPhone sürümünde hesap, yapay zekâ özeti ve reklam yok. Farkları oku.",
                          "The iPhone version has no account, AI summaries or ads. Read what differs."),
    "legal.imprint": ("Künye", "Imprint"),
    "licenses.feeds": ("Haber başlıkları ve metinleri yayıncılarına aittir. Gözet, yayıncıların herkese açık akışlarını ve sayfalarını gösterir; ücretli içeriği açmaz.",
                       "Headlines and articles belong to their publishers. Gözet shows publishers' public feeds and pages and never unlocks paid content."),
    "menu.country": ("Ülke", "Country"),
    "reader.alternative": ("%1$@ açılamadı, aynı haber %2$@ üzerinden gösteriliyor.", "%1$@ couldn't be opened, so the same story is shown from %2$@."),
    "reader.listen": ("Dinle", "Listen"),
    "reader.stop": ("Durdur", "Stop"),
    "reader.minutes": ("%d dk okuma", "%d min read"),
    "reader.open_site": ("Sitede aç", "Open site"),
    "reader.other_outlets": ("Diğer kaynaklar", "Other outlets"),
    "reader.paywall": ("Bu haber yayıncının abonelerine açık. Özeti yukarıda, tamamı yayıncının sitesinde.",
                       "This story is for the publisher's subscribers. The summary is above; the full story is on their site."),
    "reader.unavailable": ("Metin buraya alınamadı. Haberin tamamını yayıncının sitesinde okuyabilirsin.",
                           "The text couldn't be loaded here. You can read the full story on the publisher's site."),
    "reader.text_size": ("Yazı boyutu", "Text size"),
    "settings.title": ("Ayarlar", "Settings"),
    "settings.general": ("Genel", "General"),
    "settings.text_size": ("Yazı boyutu", "Text size"),
    "settings.open_in_browser": ("Haberleri tarayıcıda aç", "Open stories in the browser"),
    "settings.personal": ("Kategoriler ve ülkeler", "Categories and countries"),
    "settings.categories": ("Kategoriler", "Categories"),
    "settings.countries": ("Ülkeler", "Countries"),
    "settings.world_international": ("Dünya'da uluslararası yayınlar", "International outlets in World"),
    "settings.notifications": ("Bildirimler", "Notifications"),
    "settings.breaking": ("Son dakika", "Breaking news"),
    "settings.digest": ("Günün Özeti", "Gözet Daily"),
    "settings.highlights": ("Öne çıkanlar", "Highlights"),
    "settings.notifications_open": ("Bildirim iznini aç", "Allow notifications"),
    "settings.notifications_footer": ("Günün Özeti 12.00 ve 21.00'de gelir. iPhone arka planda yenilemeyi kendi zamanlar, bu yüzden bildirimler gecikebilir, uygulamayı uzun süre açmazsan gelmeyebilir.",
                                      "Gözet Daily comes at 12:00 and 21:00. iPhone schedules background refresh itself, so alerts can be late, or not arrive if you don't open the app for a long time."),
    "settings.widget": ("Widget", "Widget"),
    "settings.widget_country": ("Ülke", "Country"),
    "settings.widget_section": ("Bölüm", "Section"),
    "settings.privacy": ("Gizlilik ve hukuki metinler", "Privacy and legal"),
    "settings.clear_history": ("Okuma geçmişini sil", "Clear reading history"),
    "settings.clear_history_detail": ("Bana Özel'in öğrendiği kaynak ve kategori tercihleri silinir.",
                                      "This deletes the sources and categories For you learned from."),
    "settings.about": ("Hakkında", "About"),
    "settings.licenses": ("Lisanslar", "Licences"),
    "settings.version": ("Sürüm", "Version"),
    "settings.publisher": ("Yayıncı", "Publisher"),
    "size.small": ("Küçük", "Small"),
    "size.normal": ("Normal", "Normal"),
    "size.large": ("Büyük", "Large"),
    "size.huge": ("Çok büyük", "Huge"),
    "welcome.slogan": ("Gündemin özü.", "The gist of the news."),
    "welcome.body": ("Gözet günün önemli haberlerini bir araya getirir, aynı haberi tekrar etmez ve okuyabileceğin kaynaktan açar.",
                     "Gözet brings the day's important stories together, never repeats a story and opens it from an outlet you can read."),
    "welcome.age": ("18 yaşımı doldurdum.", "I am 18 or older."),
    "welcome.terms": ("Kullanım koşullarını okudum ve kabul ediyorum.", "I have read and accept the terms of use."),
    "welcome.continue": ("Başla", "Start"),
    "widget.name": ("Gözet", "Gözet"),
    "widget.description": ("Gündemin özü ana ekranında.", "The day's top stories on your Home Screen."),
    "widget.empty": ("Haberler yüklenemedi.", "Couldn't load the news."),
    "widget.refresh": ("Yenile", "Refresh"),
}


def android(lang_dir: str) -> dict:
    out = {}
    for s in ET.parse(RES / lang_dir / "strings.xml").getroot().iter("string"):
        name = s.get("name", "")
        if re.match(r"^(region|topic)_[a-z]+$", name) and s.text:
            out[name] = s.text.replace("\\'", "'")
    return out


def esc(s: str) -> str:
    return s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n")


def render(lang: int, extra: dict) -> str:
    lines = ["/* GENERATED by ios/tools/gen_strings.py. Edit the table there. */", ""]
    for k in sorted(UI):
        lines.append(f'"{k}" = "{esc(UI[k][lang])}";')
    lines.append("")
    for k in sorted(extra):
        lines.append(f'"{k}" = "{esc(extra[k])}";')
    return "\n".join(lines) + "\n"


def main():
    en, tr = android("values"), android("values-tr")
    files = {}
    for target in ("Gozet", "GozetWidget"):
        files[ROOT / f"ios/{target}/tr.lproj/Localizable.strings"] = render(0, {**en, **tr})
        files[ROOT / f"ios/{target}/en.lproj/Localizable.strings"] = render(1, en)
    stale = [p for p, t in files.items() if not p.exists() or p.read_text(encoding="utf-8") != t]
    if "--check" in sys.argv:
        if stale:
            sys.exit("Stale: " + ", ".join(str(p.relative_to(ROOT)) for p in stale))
        print("Localizable.strings are current")
        return
    for p, t in files.items():
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(t, encoding="utf-8")
    print(f"{len(UI)} UI strings, {len(tr)} Android names")


if __name__ == "__main__":
    main()
