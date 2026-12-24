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
    "alert.following": ("Takip ettiğin konu: %@", "You follow: %@"),
    "common.add": ("Ekle", "Add"),
    "common.cancel": ("İptal", "Cancel"),
    "common.more": ("Diğer", "More"),
    "common.share": ("Paylaş", "Share"),
    "countries.home_of": ("Hangi ülkede görünsün?", "Show it under"),
    "feed.hidden": ("Gösterilecek haber kalmadı", "No stories left to show"),
    "feed.hidden.detail": ("Bu listedeki haberler kapattığın kategorilerden, gizlediğin kaynaklardan veya kelimelerden geliyor.",
                           "The stories here are from categories, sources or words you turned off."),
    "following.title": ("Takip ettiklerim", "Following"),
    "following.follow": ("Konuyu takip et", "Follow topic"),
    "following.word": ("Kişi veya konu", "Name or topic"),
    "following.hint": ("Son dakika bildirimleri açıksa ilgili haberler için uyarı alırsın. iPhone'da uyarılar gecikebilir.",
                       "If breaking news alerts are on, you'll get alerts for matching stories. On iPhone they can be late."),
    "following.done": ("Takip ettiklerine eklendi", "Added to following"),
    "following.none": ("Son 7 günde bu konularda haber bulunamadı.", "No stories on these topics in the past 7 days."),
    "search.prompt": ("Haber veya kaynak ara", "News or outlet"),
    "search.press": ("Haberlerde aramak için klavyede Ara'ya dokun.", "Tap Search on the keyboard to look in the news."),
    "search.when": ("Tarih aralığı", "Date range"),
    "search.any": ("Her zaman", "Any time"),
    "search.day": ("Son 24 saat", "Past 24 hours"),
    "search.week": ("Son 7 gün", "Past week"),
    "search.sort": ("Sırala", "Sort"),
    "search.sort.relevant": ("En ilgili sonuçlar", "Most relevant"),
    "search.sort.popular": ("Çok konuşulanlar", "Most talked about"),
    "search.sort.recent": ("Önce en yeniler", "Newest first"),
    "search.none": ("Haber bulunamadı. Farklı kelimelerle ara veya tarih aralığını genişlet.", "No matches. Try fewer words or a wider date range."),
    "search.outlet_none": ("Bu kaynaktan gösterilecek yeni haber yok.", "No recent stories from this outlet."),
    "saved.title": ("Kaydedilenler", "Saved"),
    "saved.daily": ("İndirilen gündem", "Downloaded"),
    "saved.empty": ("Haber kaydetmek için haberdeki yer imine dokun veya listede habere basılı tut.",
                    "To save a story, tap the bookmark in it, or touch and hold it in the list."),
    "saved.hint": ("Tam metnine erişebildiğimiz haberleri çevrimdışı okuyabilmen için kaydediyoruz. Görseller internet ister.",
                   "We keep the article text we can reach so you can read it offline. Pictures need a connection."),
    "saved.ready": ("Çevrimdışı okunabilir", "Ready offline"),
    "saved.save": ("Kaydet", "Save"),
    "saved.remove": ("Kaydedilenlerden çıkar", "Remove from saved"),
    "saved.added": ("Haber kaydedildi", "Story saved"),
    "saved.removed": ("Haber kayıtlardan çıkarıldı", "Removed from saved stories"),
    "settings.offline": ("Çevrimdışı okuma", "Offline reading"),
    "settings.offline_daily": ("Gündemi her gün Wi-Fi ile indir", "Download top stories daily over Wi-Fi"),
    "settings.offline_footer": ("Günün ilk on haberi Kaydedilenler'e iner. İndirme sabah 05.00'ten sonra, iPhone'un uygun gördüğü anda veya uygulamayı açtığında yapılır.",
                                "The day's top ten stories appear under Saved. They download after 5 AM when iPhone allows it, or when you open the app."),
    "settings.quiet_nights": ("Gece sessize al (23.00–07.00)", "Silent at night (11 PM–7 AM)"),
    "settings.theme": ("Tema", "Theme"),
    "sources.title": ("Kaynaklar", "Sources"),
    "sources.search": ("Kaynak ara", "Search sources"),
    "sources.none": ("Kaynak bulunamadı.", "No sources found."),
    "sources.hidden": ("Gizlenen kaynaklar", "Hidden sources"),
    "sources.hidden_count": ("%d gizli", "%d hidden"),
    "sources.hidden_notice": ("Kaynak gizlendi. Ayarlar > Kaynaklar'dan geri alabilirsin.", "Source hidden. You can undo this in Settings > Sources."),
    "sources.hide": ("%@ kaynağını gizle", "Hide %@"),
    "sources.show_again": ("Yeniden göster", "Show again"),
    "sources.active": ("%1$d/%2$d kaynak", "%1$d/%2$d sources"),
    "sources.sectors": ("Sektör yayınları", "Specialist outlets"),
    "sources.footer": ("Kapattığın kaynak akışta, widget'ta ve bildirimlerde görünmez.", "A source you turn off stays out of the feed, the widget and alerts."),
    "sources.yours": ("Eklediğin kaynaklar", "Added outlets"),
    "sources.add_title": ("Kaynak ekle", "Add an outlet"),
    "sources.add": ("Kaynağı ekle", "Add outlet"),
    "sources.site": ("Web sitesi, ör. reuters.com", "Website, e.g. reuters.com"),
    "sources.added": ("%@ eklendi.", "Added %@."),
    "sources.not_found": ("Haber akışını bulamadık. Site adresini kontrol edip tekrar dene.", "No news feed found on that site. Check the address and try again."),
    "tab.news": ("Akış", "Feed"),
    "tab.search": ("Ara", "Search"),
    "tab.following": ("Takip", "Following"),
    "tab.saved": ("Kayıtlar", "Saved"),
    "theme.system": ("Sistem", "System"),
    "theme.light": ("Açık", "Light"),
    "theme.dark": ("Koyu", "Dark"),
    "theme.black": ("Siyah", "Black"),
    "words.followed": ("Takip ettiğin kelimeler", "Followed words"),
    "words.followed_footer": ("Takip ettiğin konuların son 7 gündeki haberleri Takip sekmesinde görünür. Son dakika bildirimleri açıksa ilgili haberler için uyarı alırsın.",
                              "See the past week's stories on topics you follow in the Following tab. If breaking news alerts are on, you'll also get alerts for them."),
    "words.hidden": ("Gizlenen kelimeler", "Muted words"),
    "words.hidden_footer": ("Başlığında bu kelimeler geçen haberler gösterilmez.", "Stories with these words in the headline are hidden."),
    "words.add": ("Bir isim veya konu yaz", "Add a name or topic"),
    "words.remove": ("%@ kelimesini çıkar", "Remove %@"),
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
    "welcome.body": ("Gözet günün önemli haberlerini farklı kaynaklardan bir araya getirir ve okuyabileceğin kaynaktan açar.",
                     "Gözet brings the day's important stories together from many outlets and opens each one from an outlet you can read."),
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
