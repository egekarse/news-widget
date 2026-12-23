# Gözet: Play mağaza girdileri (taslak, 22 Aralık 2026)

Ege bunları Play Console'a kendisi girer. Beyan ve onay adımları onundur. Hukuki eksikler için [LEGAL-AUDIT.md](LEGAL-AUDIT.md), yayın sırası için [PLAY.md](PLAY.md).

## Mağaza metni · Türkçe

- **Uygulama adı (30):** Gözet: Haber ve Gündem Özeti
- **Kısa açıklama (80):** Gündemin özü: önemli haberler, yapay zekâ özetleri ve ana ekran widget'ı.
- **Tam açıklama:**

Gözet, gündemin özünü sade bir akışta sunar.

Gündem'de yalnızca günün önemli gelişmeleri var. Aynı haberi farklı kaynaklardan karşılaştır, tekrar eden haberlerle uğraşma. Ülkeleri, konuları ve kaynakları seçerek kendi akışını oluştur. Bana Özel, okuduklarına göre sana uygun haberleri öne çıkarır.

Ana ekran widget'ı seçtiğin ülke ve konulardan öne çıkan başlıkları gösterir. Duvar kağıdına uyan renkler dahil farklı temalar ve boyutlar var.

Bildirimleri kendine göre ayarla:
• Son dakika: birçok kaynağın aynı anda verdiği önemli gelişmeler
• Günün Özeti: öğlen ve akşam günün üç önemli haberi
• Öne çıkanlar: günde en fazla üç dikkat çeken haber
• Takip ettiğin kelimeler için ayrıca bildirim

Okuyucu modunda haberi sade biçimde oku. Yazı boyutunu ayarla, haberi kaydet veya sesli dinle. Yapay zekâ özetleri haberi birkaç maddede anlatır. Özetlerde hata olabilir. Ayrıntılar için kaynak haberi aç. Ücretli içeriklerde yalnızca yayıncının ücretsiz sunduğu kısım gösterilir.

Gözet ücretsizdir ve reklam içermez. Hesap açmadan başlayabilirsin.

## Store listing · English

- **App name (30):** Gözet: News Digest & Headlines
- **Short description (80):** The gist of the news: key stories, AI summaries and a home screen widget.
- **Full description:**

Gözet brings you the gist of the news in a clean feed.

Gündem shows only the day's important stories. Compare the same story across outlets without wading through repeats. Pick countries, topics and outlets to build your own feed. For You surfaces stories based on what you read.

The home screen widget shows top headlines from the countries and topics you choose, with themes that include your wallpaper colours.

Choose your notifications:
• Breaking news: major developments many outlets report at once
• Gözet Daily: the day's top three stories at noon and in the evening
• Top stories: up to three notable stories a day
• Alerts for the words you follow

Read stories in a clean reader, adjust the text size, save them or listen to them. AI summaries sum up a story in a few points and can contain mistakes, so open the original for details. Paywalled stories only show what the publisher offers for free.

Gözet is free and has no ads. You can start without an account.

## Mağaza ayarları

| Alan | Öneri | Not |
|---|---|---|
| Kategori | Haberler ve Dergiler | |
| Reklam içerir | Hayır | İlk sürüm reklamsız |
| Uygulama içi satın alma | Yok | |
| Hedef kitle | 18 ve üzeri | Gemini şartları ve uygulamadaki 18+ beyanı |
| Haber uygulaması beyanı | Evet, birden çok yayıncıdan haber toplayan uygulama | Yayıncı iletişim bilgisi ve künye Ege'den |
| Gizlilik politikası URL'si | https://gozet.web.app/gizlilik | Yayında |
| Hesap silme URL'si | https://gozet.web.app/hesap-silme | Uygulama içi silme de var |
| İletişim e-postası | aegeanworks.studio@gmail.com | |
| Ülkeler | Yalnızca Türkiye | |

### İçerik derecelendirmesi (IARC) için yanıt önerisi

- Kategori: Referans, haber veya eğitim.
- Şiddet, cinsellik, kumar, uyuşturucu: uygulamanın kendi içeriği yok. Haberler gerçek olayları anlatabilir; anket haber uygulamaları için bunu ayrı sorar, "gerçek dünya olaylarına ait haber içeriği" seçilir.
- Kullanıcılar birbiriyle iletişim kurabilir mi: Hayır.
- Konum paylaşımı: Hayır.
- Dijital satın alma: Hayır.
- Sınırsız internet erişimi: Evet, uygulama içi tarayıcı haber sitelerini açar.

### Veri güvenliği formu (23 Aralık 2026, koda ve gizlilik politikasına göre kontrol edildi)

Hiçbir veri türü "paylaşılan" olarak işaretlenmez: Firebase hizmet sağlayıcıdır; Google Haberler'e giden arama terimleri kullanıcının kendi başlattığı arama ve takip ettiği kelimeler içindir. Aktarımda şifreleme: Evet. Silme: uygulama içinde ve https://gozet.web.app/hesap-silme üzerinden.

| Veri türü | Toplanıyor mu | Amaç | Zorunlu mu |
|---|---|---|---|
| Ad, e-posta | Evet, yalnız hesap açılırsa | Hesap yönetimi | İsteğe bağlı |
| Kullanıcı kimlikleri | Evet, yalnız hesap açılırsa | Hesap yönetimi, uygulama işlevi | İsteğe bağlı |
| Uygulama etkileşimleri (kaydedilen haberler, ayarlar, ilgi puanları) | Evet, yalnız hesap açılırsa eşitlenir | Uygulama işlevi, kişiselleştirme | İsteğe bağlı |
| Uygulama içi arama geçmişi (aranan kelime, takip edilen ve bildirim kelimeleri) | Evet, Google Haberler'e arama terimi olarak gider; Gözet saklamaz | Uygulama işlevi | İsteğe bağlı |
| Diğer kullanıcı içeriği (geri bildirim iletisi) | Evet, gönderilirse; 12 ay saklanır | Uygulama işlevi | İsteğe bağlı |
| Cihaz veya diğer kimlikler (Firebase kurulum kimliği, App Check / Play Integrity) | Evet | Güvenlik, uygulama işlevi | Zorunlu |
| Konum, rehber, fotoğraf, mikrofon, finans, sağlık, tanılama, reklam kimliği | Hayır | | |

- Yapay zekâ özetleri: Gemini'ye yalnızca haberin metni gider, kullanıcıya ait veri gitmez; bu yüzden formda ayrı bir satır yok.
- Başlık çevirisi: bu sürümde yok (ML Kit derlemeden çıkarıldı), cihaz dışına bir şey göndermiyor.
- Tanılama: Crashlytics ve Analytics yok.

### Uygulama erişimi

"Uygulamanın tamamı ya da bir kısmı kısıtlı" seçilir. Hesap özellikleri (eşitleme, hesap silme) için inceleme ekibine bir test hesabı verilir: e-posta ve şifre yalnızca Play Console'daki forma yazılır, hiçbir dosyaya veya mesaja yazılmaz. Haber akışı, okuyucu ve widget hesap olmadan çalışır.

## Görseller

| Dosya | Durum |
|---|---|
| Telefon ekran görüntüleri (1080 × 2160) | Hazır: `/mnt/project-files/gozet/play/` içinde Gündem, okuyucu, widget, bildirim ayarları, koyu tema, karşılama |
| Uygulama simgesi 512 × 512 | Hazır: `/mnt/project-files/gozet/play/icon-512.png` |
| Öne çıkan görsel 1024 × 500 | Hazır: `/mnt/project-files/gozet/play/feature-1024x500.png` |

## Yükleme

`Gözet Play bundle` iş akışı (Actions sekmesinde elle başlatılır) imzalı AAB üretir ve yalnızca iş akışı dosyası olarak saklar, yayımlamaz. İmza için dört gizli değer gerekir: `UPLOAD_KEYSTORE_B64`, `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD`. Bunlar yoksa AAB imzasız çıkar ve Play kabul etmez. Play sürüm kodları 1000'den başlar.
