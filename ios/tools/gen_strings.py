#!/usr/bin/env python3
"""Writes Localizable.strings (tr, en) for the app and the widget.

Section names come from the Android resources so both apps use the same words.
UI strings for iOS live in the table below. Usage: python3 ios/tools/gen_strings.py [--check]
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"

UI = {
    "common.back": ("Geri", "Back"),
    "common.remove": ("Kaldır", "Remove"),
    "common.expanded": ("Açık", "Expanded"),
    "common.collapsed": ("Kapalı", "Collapsed"),
    "common.change": ("Değiştir", "Change"),
    "common.save": ("Kaydet", "Save"),
    "common.ok": ("Tamam", "OK"),
    "common.close": ("Kapat", "Close"),
    "common.on": ("Açık", "On"),
    "common.off": ("Kapalı", "Off"),
    "time.minutes": ("%d dk", "%d min"),
    "time.hours": ("%d sa", "%d hr"),
    "time.days": ("%d g", "%d d"),
    "feed.edit": ("Düzenle", "Edit"),
    "menu.title": ("Menü", "Menu"),
    "menu.edit": ("Kategorileri düzenle", "Edit categories"),
    "menu.top": ("Listeyi başa alır", "Goes to the top of the list"),
    "sort.top": ("Öne çıkanlar", "Top picks"),
    "foryou.empty": ("Bana Özel için bir konu ekle", "Add a topic for For you"),
    "foryou.empty_detail": ("Kişiselleştirme kapalı. Burada yalnızca takip ettiğin konuların haberleri görünür.", "Personalisation is off, so only stories on topics you follow show up here."),
    "foryou.none": ("Takip ettiğin konularda yeni haber yok", "No new stories on the topics you follow"),
    "foryou.add": ("Konu ekle", "Add a topic"),
    "following.detail": ("Yeni haberleri Bana Özel'de görürsün", "New stories show up in For you"),
    "rate.more": ("Daha çok", "More"),
    "rate.less": ("Daha az", "Less"),
    "rate.more_like": ("Bunun gibi haberler daha çok", "More stories like this"),
    "rate.less_like": ("Bunun gibi haberler daha az", "Fewer stories like this"),
    "rate.more_notice": ("Bunun gibi haberler Bana Özel'de öne çıkar", "You'll see more like this in For you"),
    "rate.less_notice": ("Bunun gibi haberler Bana Özel'de azalır", "You'll see less like this in For you"),
    "outlets.more": ("%d kaynak daha", "Other outlets: %d"),
    "outlets.title": ("Bu haberi yazan %d kaynak", "%d outlets with this story"),
    "notices.title": ("Bildirimler", "Notifications"),
    "notices.new": ("Yeni bildirim var", "New notifications"),
    "notices.empty": ("Henüz bildirim yok", "No notifications yet"),
    "notices.empty_detail": ("Son dakika, takip ettiğin konular ve Günün Özeti geldikçe burada birikir.", "Breaking news, topics you follow and Gözet Daily will collect here."),
    "notices.clear": ("Bildirim geçmişini temizle", "Clear notification history"),
    "notices.kind.breaking": ("Son dakika", "Breaking news"),
    "notices.kind.following": ("Takip ettiğin konu", "A topic you follow"),
    "notices.kind.digest": ("Günün Özeti", "Gözet Daily"),
    "notices.kind.highlight": ("Öne çıkan", "Highlight"),
    "reader.site": ("Haber sitesinde aç", "Open on the outlet's site"),
    "reader.settings": ("Okuma ayarları", "Reading settings"),
    "reader.font": ("Yazı tipi", "Typeface"),
    "reader.font.plain": ("Düz", "Sans"),
    "reader.font.serif": ("Tırnaklı", "Serif"),
    "reader.colors": ("Renkler", "Colours"),
    "reader.theme.app": ("Uygulama", "App"),
    "reader.theme.paper": ("Kâğıt", "Paper"),
    "reader.theme.dark": ("Koyu", "Dark"),
    "reader.theme.black": ("Siyah", "Black"),
    "reader.mode": ("Okuma modu", "Reading mode"),
    "reader.mode_detail": ("Görselleri gizler, yalnızca metin kalır", "Hides pictures and keeps the text"),
    "language.title": ("Haber dili", "News language"),
    "language.tr": ("Türkçe", "Turkish"),
    "language.en": ("İngilizce", "English"),
    "language.both": ("Türkçe ve İngilizce", "Turkish and English"),
    "language.note": ("Gündem, kategoriler, son dakika bildirimleri ve özetler bu dilde gelir. Kendi eklediğin kaynaklar Kaynaklarım'da her zaman görünür.", "Top stories, categories, breaking alerts and summaries come in this language. Outlets you add yourself always show in My sources."),
    "sources.mine": ("Kaynaklarım", "My sources"),
    "select.all": ("Tümünü seç", "Select all"),
    "select.none": ("Tümünü kaldır", "Clear all"),
    "setup.topics_hint": ("Seçtiğin kategorilerin önemli haberleri bildirim olarak da gelir.", "You'll also get notifications for the big stories in the categories you pick."),
    "setup.pick_one": ("Devam etmek için en az bir kategori seç.", "Pick at least one category to continue."),
    "saved.search": ("Kayıtlarda ara", "Search saved stories"),
    "saved.none": ("Kayıtlarda bu kelime yok.", "No saved stories match."),
    "search.close": ("Aramayı kapat", "Close search"),
    "search.in_outlet": ("%@ içinde ara", "Search %@"),
    "older.title": ("Daha eski haberler", "Older stories"),
    "older.none": ("Daha eski haber bulamadık.", "No older stories found."),
    "advanced.title": ("Gelişmiş arama", "Advanced search"),
    "advanced.words": ("İçersin", "Include"),
    "advanced.without": ("İçermesin", "Exclude"),
    "advanced.only": ("Yalnızca bunlar", "Only these"),
    "advanced.except": ("Bunlar hariç", "All but these"),
    "advanced.date": ("Tarih", "Date"),
    "advanced.range": ("Tarih aralığı seç", "Pick dates"),
    "advanced.from": ("Başlangıç", "From"),
    "advanced.to": ("Bitiş", "To"),
    "advanced.clear": ("Temizle", "Clear"),
    "advanced.add_word": ("Kelime ekle", "Add a word"),
    "advanced.all": ("Hepsi", "All"),
    "advanced.only_count": ("Yalnızca %d kaynak", "Only %d sources"),
    "advanced.only_count.one": ("Yalnızca %d kaynak", "Only %d source"),
    "advanced.except_count": ("%d kaynak hariç", "All but %d sources"),
    "advanced.except_count.one": ("%d kaynak hariç", "All but %d source"),
    "advanced.apply_count": ("%d kaynağı uygula", "Apply %d sources"),
    "advanced.apply_count.one": ("%d kaynağı uygula", "Apply %d source"),
    "advanced.apply_none": ("Tüm kaynaklar", "All sources"),
    "advanced.apply": ("Ara", "Search"),
    "search.clear": ("Aramayı temizle", "Clear search"),
    "search.follow": ("“%@” konusunu kaçırma", "Don't miss “%@”"),
    "search.follow_button": ("Takip et", "Follow"),
    "settings.feed": ("Haber akışın", "Your news"),
    "settings.look": ("Görünüm ve okuma", "Look and reading"),
    "settings.app": ("Uygulama", "App"),
    "settings.other": ("Diğer", "More"),
    "settings.categories_words": ("Kategoriler ve kelimeler", "Categories and words"),
    "settings.sources_language": ("Kaynaklar ve dil", "Sources and language"),
    "settings.general": ("Genel", "General"),
    "settings.background": ("Arka planda yenileme", "Background refresh"),
    "settings.background_footer": ("Bildirimler ve widget bununla güncel kalır. iPhone'un ayarlarından açılıp kapanır.", "Keeps alerts and the widget up to date. You turn it on or off in your iPhone's settings."),
    "settings.open_in": ("Haberler nerede açılsın?", "Open stories in"),
    "settings.open_in.reader": ("Gözet okuyucusu", "Gözet reader"),
    "settings.open_in.reader_detail": ("Haberin metni sade bir sayfada açılır.", "The article's text on a clean page."),
    "settings.open_in.in_app_detail": ("Haber yayıncının kendi sitesinde, Gözet'in içinde açılır.", "The publisher's own site, inside Gözet."),
    "settings.open_in.browser_detail": ("Haber iPhone'unda seçili tarayıcıda açılır.", "The browser chosen on your iPhone."),
    "ad_block.footer": ("EasyList, EasyPrivacy ve AdGuard'ın Türkçe listesi telefonuna iner ve haftada bir yenilenir.", "EasyList, EasyPrivacy and AdGuard's Turkish list are kept on your phone and refreshed every week."),
    "tour.menu": ("Kategoriler menüde. Akışta sağa sola kaydırarak da geçebilir, menünün altındaki Kategorileri düzenle ile değiştirebilirsin.",
                  "Categories are in the menu. You can also swipe the feed to change category, and Edit categories in the menu changes them."),
    "settings.personalize": ("Bana Özel okuduklarından öğrensin", "Let For you learn from what you read"),
    "settings.personalize_footer": ("Öğrendikleri yalnızca bu telefonda kalır. Kapatırsan Bana Özel yalnızca takip ettiğin konuları gösterir.", "What it learns stays on this phone. Turned off, For you only shows topics you follow."),
    "settings.history_cleared": ("Okuma geçmişi silindi", "Reading history cleared"),
    "settings.about_app": ("Uygulama", "App"),
    # What the phone's own voice says as a sample; Duru and Ekin say the same with their names (Ege, Dec 27).
    "sample_text": ("Merhaba, haberlerini istersen sana ben okuyayım.", "Hello, I can read your news to you if you like."),
    "size.sample": ("Haberlerin metni bu boyutta görünür.", "Article text will look like this."),
    "size.footer": ("Listeler iPhone'un kendi yazı boyutunu izler.", "Lists follow the iPhone's own text size."),
    "sources.turkiye": ("Türkiye", "Türkiye"),
    "sources.mine_empty": ("Eklediğin kaynaklar burada durur.", "Outlets you add are kept here."),
    "common.add": ("Ekle", "Add"),
    "common.more": ("Diğer seçenekler", "More options"),
    "common.share": ("Paylaş", "Share"),
    "feed.hidden": ("Gösterilecek haber kalmadı", "No stories left to show"),
    "feed.hidden.detail": ("Bu listedeki haberler kapattığın kategorilerden, gizlediğin kaynaklardan veya kelimelerden geliyor.",
                           "The stories here are from categories, sources or words you turned off."),
    "following.follow": ("Bu konuyu takip et", "Follow this topic"),
    "following.word": ("Kişi veya konu", "Name or topic"),
    "following.hint": ("Son dakika bildirimleri açıksa ilgili haberler için uyarı alırsın. iPhone'da uyarılar gecikebilir.",
                       "If breaking news alerts are on, you'll get alerts for matching stories. On iPhone they can be late."),
    "following.done": ("Takip ettiklerine eklendi", "Added to following"),
    "search.prompt": ("Haber veya kaynak ara", "News or outlet"),
    "search.press": ("Haberlerde aramak için klavyede Ara'ya dokun.", "Tap Search on the keyboard to look in the news."),
    "search.any": ("Tümü", "All"),
    "search.day": ("Bugün", "Today"),
    "search.three": ("Son 3 gün", "Last 3 days"),
    "search.week": ("Son 7 gün", "Last 7 days"),
    "search.sort": ("Sırala", "Sort"),
    "search.sort.relevant": ("En ilgili sonuçlar", "Most relevant"),
    "search.sort.popular": ("Çok konuşulanlar", "Most talked about"),
    "search.sort.recent": ("Önce en yeniler", "Newest first"),
    "search.none": ("Haber bulunamadı. Farklı kelimelerle ara veya tarih aralığını genişlet.", "No matches. Try fewer words or a wider date range."),
    "search.outlet_none": ("Bu kaynaktan gösterilecek yeni haber yok.", "No recent stories from this outlet."),
    "search.outlet_no_match": ("Bu kaynakta aramana uyan haber bulamadık.", "No stories from this outlet match your search."),
    "saved.empty": ("Haber kaydetmek için yer imine dokun.", "Tap the bookmark to save a story."),
    "saved.save": ("Kaydet", "Save"),
    "saved.remove": ("Kaydedilenlerden çıkar", "Remove from saved"),
    "saved.added": ("Haber kaydedildi", "Story saved"),
    "saved.removed": ("Haber kayıtlardan çıkarıldı", "Removed from saved stories"),
    "settings.theme": ("Tema", "Theme"),
    "sources.title": ("Kaynaklar", "Sources"),
    "sources.search": ("Kaynak ara", "Search sources"),
    "sources.none": ("Kaynak bulunamadı.", "No sources found."),
    "sources.other": ("Diğer kaynaklar", "Other sources"),
    "sources.hidden_notice": ("Kaynak gizlendi. Ayarlar > Kaynaklar ve dil'den geri alabilirsin.", "Source hidden. You can undo this in Settings > Sources and language."),
    "sources.hide": ("%@ kaynağını gizle", "Hide %@"),
    "sources.sectors": ("Sektör yayınları", "Industry sources"),
    "pick_sources_hint": ("Seçtiğin kategorilere göre sektör yayınları da eklenir.", "Industry sources are added based on your topics."),
    "sources.add_title": ("Kaynak ekle", "Add an outlet"),
    "sources.site": ("Web sitesi, ör. reuters.com", "Website, e.g. reuters.com"),
    "sources.added": ("%@ eklendi.", "Added %@."),
    "sources.added_quiet": ("%@ eklendi, ancak bu site son iki haftada yeni haber yayımlamamış.", "%@ added, but this site hasn't published anything new in the last two weeks."),
    "sources.refused": ("Bu site haberlerini okumamıza izin vermiyor.", "This site doesn't let us read its news."),
    "sources.not_found": ("Haber akışını bulamadık. Site adresini kontrol edip tekrar dene.", "No news feed found on that site. Check the address and try again."),
    "tab.news": ("Akış", "Feed"),
    "tab.search": ("Ara", "Search"),
    "tab.saved": ("Kayıtlar", "Saved"),
    "theme.system": ("Sistem", "System"),
    "theme.light": ("Açık", "Light"),
    "theme.dark": ("Koyu", "Dark"),
    "theme.black": ("Siyah", "Black"),
    "words.followed": ("Takip ettiğin kelimeler", "Followed words"),
    "words.followed_footer": ("Takip ettiğin konuların haberleri Bana Özel'de öne çıkar, orada tek tek de seçebilirsin. Son dakika bildirimleri açıksa ilgili haberler için uyarı alırsın.", "Stories on topics you follow come first in For you, where you can also pick one. If breaking news alerts are on, you'll get alerts for them too."),
    "words.hidden": ("Gizlediğin kelimeler", "Muted words"),
    "words.hidden_footer": ("Başlığında bu kelimeler geçen haberler gösterilmez.", "Stories with these words in the headline are hidden."),
    "words.add": ("Bir isim veya konu yaz", "Add a name or topic"),
    "alert.breaking": ("Son dakika", "Breaking news"),
    "alert.highlight": ("Öne çıkan", "Highlight"),
    "alert.digest": ("Günün Özeti", "Gözet Daily"),
    "categories.shown": ("Menüde görünenler", "Shown in the menu"),
    "categories.more": ("Eklenebilecek kategoriler", "More categories"),
    "categories.footer": ("Sıralamak için sürükle. Buradakilerin büyük haberleri bildirim olarak da gelir. Spor veya Magazin kapalıyken o haberler Gündem'de, widget'ta ve bildirimlerde de görünmez.",
                          "Drag to reorder. Big stories from these come as notifications too. With Sports or Showbiz off, those stories stay out of Top stories, the widget and alerts too."),
    "feed.failed": ("Haberler yüklenemedi", "Couldn't load the news"),
    "feed.failed.detail": ("İnternet bağlantını kontrol edip tekrar dene.", "Check your connection and try again."),
    "feed.retry": ("Tekrar dene", "Try again"),
    "feed.loading": ("Yükleniyor", "Loading"),
    "feed.now": ("az önce", "just now"),
    "feed.outlets": ("+%d kaynak", "+%d more"),
    "account.title": ("Hesap", "Account"),
    "account.android": ("Android'de giriş için şifre belirle", "Set a password for Android"),
    "account.android_note": ("Android'de Apple düğmesi yok. Bu adrese gelen bağlantıyla bir şifre belirlersen orada e-posta ve şifreyle giriş yapabilirsin.",
                             "Android has no Apple button. Set a password with the link sent to this address, then sign in there with the address and the password."),
    "sign_in_apple": ("Apple ile giriş yap", "Sign in with Apple"),
    "apple_continue": ("Apple ile devam et", "Continue with Apple"),
    "apple_first_signin": ("Apple hesabınla Gözet’e giriş yaparsın. Henüz hesabın yoksa senin için bir hesap oluşturulur.",
                           "You’ll sign in with your Apple Account. If you don’t have a Gözet account yet, one will be created for you."),
    "delete_apple_info": ("Hesabını silmeden önce Apple ile yeniden doğrula. Doğrulamadan sonra son kez onayını isteyeceğiz.",
                          "Verify with Apple again. You will confirm deletion separately."),
    "err_email_used": ("Bu e-postayla zaten bir Gözet hesabı var. İlk nasıl girdiysen öyle giriş yap: Google, Apple ya da e-posta. Şifreni bilmiyorsan Şifremi unuttum'a dokun.",
                       "This email already has a Gözet account. Sign in the way you first did: Google, Apple or email. If you don't know the password, tap Forgot password."),
    "err_unavailable": ("Bu giriş yolu şu an kullanılamıyor. Diğerlerini deneyebilir ya da aegeanworks.studio@gmail.com adresine yazabilirsin.",
                        "This way to sign in isn't available right now. Try another one or write to aegeanworks.studio@gmail.com."),
    "wait_seconds": ("%d saniye sonra tekrar dene.", "Try again in %d seconds."),
    "ai.summary": ("Yapay zekâ özeti", "AI summary"),
    "ai.summaries": ("Yapay zeka özetleri", "AI summaries"),
    "ai.unavailable": ("Şu anda özet oluşturulamıyor.", "AI summaries are unavailable right now."),
    "ai.loading": ("Özet hazırlanıyor", "Writing the summary"),
    "ai.language": ("Özet dili", "Summary language"),
    "ai.original": ("Haberin özgün dili", "Original article language"),
    "ai.language_hint": ("Seçimin sonraki özetlerde de geçerli olacak. Ayarlardan değiştirebilirsin.", "This choice applies to future summaries. You can change it in Settings."),
    "ai.sends": ("Özeti Google Gemini yazar. Bunun için haberin metni Google'a gönderilir, adın ve ayarların gönderilmez.",
                 "Google Gemini writes the summary. The story's text is sent to Google for this, never your name or settings."),
    "ai.show": ("Özeti göster", "Show summary"),
    "ai.footer": ("Haberin metni Google Gemini'ye gönderilir. Özetlerde hata olabilir, asıl haberi kontrol et.",
                  "The story's text is sent to Google Gemini. Summaries can contain errors, so check the original story."),
    "ai.mark": ("YZ", "AI"),
    "ai.headline": ("Yapay zekâ seçimi · Asıl başlık", "AI selection · Original headline"),
    "ai.sentence": ("Haberdeki cümleyi göster", "Show selected sentence"),
    "legal.terms": ("Kullanım koşulları", "Terms of use"),
    "legal.privacy": ("Gizlilik politikası", "Privacy policy"),
    "legal.notice": ("Aydınlatma metni", "Privacy notice (KVKK)"),
    "legal.request": ("Başvuru formu", "Data request form"),
    "legal.iphone": ("iPhone sürümü eki", "iPhone addendum"),
    "legal.iphone_note": ("iPhone sürümünde reklam yok, Apple ile giriş var. Farkları oku.",
                          "The iPhone version has no ads and adds Sign in with Apple. Read what differs."),
    "legal.imprint": ("Künye", "Imprint"),
    "licenses.feeds": ("Haber başlıkları ve metinleri yayıncılarına aittir. Gözet, yayıncıların herkese açık akışlarını ve sayfalarını gösterir; ücretli içeriği açmaz.",
                       "Headlines and articles belong to their publishers. Gözet shows publishers' public feeds and pages and never unlocks paid content."),
    "reader.alternative": ("%1$@ açılamadı, aynı haber %2$@ üzerinden gösteriliyor.", "%1$@ couldn't be opened, so the same story is shown from %2$@."),
    "reader.listen": ("Dinle", "Listen"),
    "reader.stop": ("Durdur", "Stop"),
    "reader.minutes": ("%d dk okuma", "%d min read"),
    "reader.open_site": ("%@ sitesinde aç", "Open on %@"),
    "reader.paywall": ("Bu haber yayıncının abonelerine açık. Özeti yukarıda, tamamı yayıncının sitesinde.",
                       "This story is for the publisher's subscribers. The summary is above; the full story is on their site."),
    "reader.unavailable": ("Metin buraya alınamadı. Haberin tamamını yayıncının sitesinde okuyabilirsin.",
                           "The text couldn't be loaded here. You can read the full story on the publisher's site."),
    "reader.text_size": ("Yazı boyutu", "Text size"),
    "settings.title": ("Ayarlar", "Settings"),
    "settings.text_size": ("Yazı boyutu", "Text size"),
    "settings.personal": ("Kişiselleştirme", "Personalisation"),
    "settings.categories": ("Kategoriler", "Categories"),
    "settings.world_international": ("Dünya haberlerinde yabancı kaynaklar", "International outlets in World"),
    "settings.notifications": ("Bildirimler", "Notifications"),
    "breaking.categories_note": ("Seçtiğin kategorilerin büyük haberleri de gelir, günde en fazla 4.", "Big stories from your categories come too, at most 4 a day."),
    "highlights.detail": ("Günün en çok yazılan haberleri, spor hariç.", "The day's most covered stories, sports left out."),
    "settings.notifications_footer": ("iPhone arka planda yenilemeyi kendi zamanlar, bu yüzden bildirimler gecikebilir, uygulamayı uzun süre açmazsan gelmeyebilir.",
                                      "iPhone schedules background refresh itself, so alerts can be late, or not arrive if you don't open the app for a long time."),
    "settings.widget": ("Widget", "Widget"),
    "settings.widget_section": ("Bölüm", "Section"),
    "settings.privacy": ("Hukuki metinler", "Legal"),
    "settings.clear_history": ("Okuma geçmişini sil", "Clear reading history"),
    "settings.clear_history_detail": ("Bana Özel'in öğrendikleri, Daha çok ve Daha az seçimlerin ve okunmuş haber işaretleri silinir.", "This deletes what For you learned, your More and Less choices and the marks on stories you've read."),
    "settings.about": ("Hakkında", "About"),
    "settings.licenses": ("Lisanslar", "Licences"),
    "settings.version": ("Sürüm", "Version"),
    "settings.publisher": ("Yayıncı", "Publisher"),
    "size.normal": ("Normal", "Normal"),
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


# The account's words come from Android too, but for the ones that name Apple (in the table above).
NOTIFICATIONS = set("""breaking_alerts alert_sensitivity sens_low sens_normal sens_high frequency_summary alerts_per_hour single_breaking
    alert_words quiet_label quiet_hours digest_title daily_description digest_times add_time remove_time highlights_title notifications_disabled
    selection_summary notification_more notification_less""".split())
AUDIO = set("""reader_listen previous next listen_speed pause resume playback_failed off minutes_short back15 ahead15 player_close player_making
    player_phone_voice player_speed player_sleep player_sleep_in player_sleep_end_on player_sleep_end player_stop voice_yazgi voice_ema voice_phone
    voice_title voice_ready play_sample stop_sample sample_error voice_size voice_downloading voice_waiting_wifi
    voice_failed voice_not_downloaded voice_download voice_mobile_title voice_mobile_text voice_download_now voice_wait_wifi voice_pending_player
    voice_pending_wifi voice_missing_player set_audio""".split())
FEATURES = set("""search_settings no_settings search feedback_title feedback_idea feedback_bug feedback_idea_prompt feedback_bug_prompt
    feedback_privacy feedback_failed feedback_sent feedback_send feedback_sending feedback_clear density balanced compact show_images
    open_reader open_in_app_browser open_browser ad_block link_unavailable refresh done_legal layout_preview_compact layout_preview_image
    layout_preview_text welcome_title pick_sources pick_style pick_voice pick_voice_hint reading_default topics selected_count
    start_reading revisit_setup skip_tour tour_save tour_library save_article nav_saved back""".split())
ACCOUNT = set("""sign_in_google last_synced sign_out delete_account delete account_failed err_network email password sign_in create_account
    forgot_password reset_sent err_weak_password err_wrong_login name password_new password_again err_mismatch err_too_many have_account
    verify_sent verify_needed verify_done verify_not_yet verify_resend google_first_signin google_continue verify_owner delete_google_info
    delete_password_info verify_google verify_owner_error email_login account_methods verify_open guest_continue paste_link link_invalid
    complete_registration link_expired delete_without_plan delete_pending account_sign_in_title account_sign_in_sub account_manage or_email
    no_account send_link current_password cancel""".split())


def android(lang_dir: str) -> dict:
    out = {}
    for s in ET.parse(RES / lang_dir / "strings.xml").getroot().iter("string"):
        name = s.get("name", "")
        if (re.match(r"^(region_kktc|topic_[a-z]+)$", name) or name in ACCOUNT | NOTIFICATIONS | AUDIO | FEATURES) and s.text:
            # Two values keep their places, as Android writes them.
            text = s.text.replace("\\'", "'")
            out[name] = re.sub(r"%(\d)\$([sd])", lambda m: ("%" + m[1] + "$" if "%2$" in text else "%") + ("@" if m[2] == "s" else "d"), text).replace("%s", "%@")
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
