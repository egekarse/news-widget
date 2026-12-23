# Gözet iPhone sürümü

Kod `ios/` klasöründe, `ios/gozet` dalında. Android koduna dokunmaz. Ortak veriler (yayıncı listesi, ülke ve kategori adları, hukuki metinler) Android kaynaklarından üretilir.

## Değerler

| Alan | Değer | Durum |
|---|---|---|
| Uygulama kimliği (Bundle ID) | `com.aegeanworks.gozet` | Ege onayladı, 23 Aralık. İlk yüklemeden sonra değişmez |
| Widget kimliği | `com.aegeanworks.gozet.widget` | Uygulama kimliğine bağlı |
| App Group | `group.com.aegeanworks.gozet` | Uygulama kimliğine bağlı |
| SKU | `gozet-ios` | Öneri |
| Mağaza adı | Gözet: Haber ve Gündem Özeti | Ege, 22 Aralık |
| En düşük iOS | 17.0, yalnızca iPhone | |

Kimlik değişirse şu dosyalarda değişir: `ios/project.yml`, `ios/Shared/Store.swift` (App Group), `ios/Gozet/Alerts.swift` ve `ios/Gozet/Offline.swift` (arka plan görevleri), `ios/tools/screenshots.sh`.

## Ege'nin adımları (sırayla)

Sözleşme kabulü, beyanlar ve onay düğmeleri Ege'nindir.

### 1. Üyelik
developer.apple.com/account sayfasında üyeliğin **Active** olduğunu gör. Bekleyen sözleşme varsa oku ve kabul et. **Membership details** altındaki **Team ID** (10 karakter) 4. adımda gerekir.

### 2. Kimlikler
developer.apple.com/account/resources/identifiers sayfasında **+** ile sırayla:

1. **App Groups** > Description `Gozet`, Identifier `group.com.aegeanworks.gozet`.
2. **App IDs > App** > Description `Gozet`, Bundle ID **Explicit** `com.aegeanworks.gozet`. Capabilities: **App Groups** ve **Time Sensitive Notifications**. App Groups yanındaki **Configure** ile yukarıdaki grubu seç.
3. **App IDs > App** > Description `Gozet Widget`, Bundle ID **Explicit** `com.aegeanworks.gozet.widget`. Capabilities: **App Groups**, aynı grup.

### 3. Uygulama kaydı
appstoreconnect.apple.com > **Apps** > **+** > **New App**:

- Platform: iOS
- Name: `Gözet: Haber ve Gündem Özeti`
- Primary Language: Turkish
- Bundle ID: `com.aegeanworks.gozet`
- SKU: `gozet-ios`
- User Access: Full Access

### 4. Yükleme anahtarı
appstoreconnect.apple.com > **Users and Access** > **Integrations**. İlk kez kullanılıyorsa **Request Access** çıkar: koşulları okuyup kabul etmek hesap sahibinindir ve Apple isteği inceler. Sonra **Team Keys** > **Generate API Key**. Name `GitHub`, Access **Admin**. (Daha dar roller Apple'ın bulut imzasında "Cloud signing permission error" verir.) `.p8` dosyası yalnızca bir kez indirilir.

github.com/egekarse/news-widget > **Settings** > **Secrets and variables** > **Actions** > **New repository secret** ile dört değer:

| Ad | Değer |
|---|---|
| `ASC_KEY_ID` | Anahtarın Key ID değeri |
| `ASC_ISSUER_ID` | Team Keys sayfasının üstündeki Issuer ID |
| `ASC_KEY_P8` | İndirilen `.p8` dosyasının metni, BEGIN ve END satırları dahil |
| `APPLE_TEAM_ID` | 1. adımdaki Team ID |

Bu değerleri sohbete yazma. Anahtar dosyasını güvenli bir yerde sakla.

### 5. TestFlight
Değerler girilince `ios/testflight` dalına gönderim yüklemeyi başlatır (bkz. "Yükleme"). İşlem bitince App Store Connect > uygulama > **TestFlight** > **Internal Testing** > **+** ile bir grup aç ve kendini ekle. İç test Apple incelemesi istemez. iPhone'a App Store'dan **TestFlight** uygulamasını kur.

### 6. Mağaza bilgileri ve inceleme
Metinler aşağıda. Ayrıca:

- **App Privacy:** Bu sürüm için **Data Not Collected**. Privacy Policy URL: `https://gozet.web.app/gizlilik`
- **Age Rating:** Unrestricted Web Access **Yes** (haber siteleri açılır), haberlerdeki gerçek olaylar için şiddet sorusuna "Infrequent". Sonuç düşük çıkarsa yaş sınırını **18+** olarak yükselt, uygulama 18+ beyanı istiyor.
- **Content Rights:** "Third-party content" sorusuna **Yes**. Gerekli haklara sahip olduğunu beyan etmek Ege'nin kararıdır, aşağıdaki riski oku.
- **Price:** Free. **Availability:** Türkiye.
- **EU trader status (DSA):** App Store Connect sorar. Yalnızca Türkiye'de yayımlansa da beyanı Ege yapar.
- **Export compliance:** Uygulama yalnızca standart HTTPS kullanır, dosyada işaretlidir, soru çıkmaz.
- **Sign in with Apple:** Gerekmez, bu sürümde giriş yok.

## Mağaza metni · Türkçe

- **Name (30):** Gözet: Haber ve Gündem Özeti
- **Subtitle (30):** Gündemin özü, ana ekranında
- **Keywords (100):** son dakika,gazete,manşet,widget,dünya,ekonomi,siyaset,teknoloji,spor,bilim,sağlık,haberler
- **Promotional text (170):** Günün önemli haberleri tek sade akışta. Aynı haber tekrar etmez, başlıklar ana ekran widget'ında.
- **Support URL:** https://gozet.web.app
- **Ekran görüntüleri (6,9 inç, 1320 × 2868):** /mnt/project-files/gozet/app-store/ içinde sekiz görüntü hazır
- **Description:**

Gözet, gündemin özünü sade bir akışta sunar.

Gündem'de yalnızca günün önemli gelişmeleri var. Aynı haberi veren kaynaklar tek kartta toplanır, tekrar eden haberlerle uğraşmazsın. Ülkeleri ve konuları seçerek kendi akışını oluştur. Bana Özel, en çok okuduğun konu ve kaynakları öne alır.

Ana ekran widget'ı üç boyda, seçtiğin ülke ve bölümün başlıklarını gösterir.

Bildirimleri kendine göre ayarla:
• Son dakika: birçok kaynağın aynı anda verdiği önemli gelişmeler
• Günün Özeti: öğlen ve akşam günün üç önemli haberi
• Öne çıkanlar: günde en fazla üç dikkat çeken haber

Haberi kaydet, metni internetsizken de okunsun. İstersen günün ilk on haberi her gün Wi-Fi ile insin.

İstediğin kaynağı kapat, kendi kaynağını ekle. Takip ettiğin isim ve konular tek listede toplanır, görmek istemediğin kelimeler gizlenir.

Okuyucuda haberi sade biçimde oku, yazı boyutunu ayarla veya sesli dinle. Açık, koyu ve siyah temadan birini seç. Ücretli içeriklerde yalnızca yayıncının ücretsiz sunduğu kısım gösterilir.

Gözet ücretsizdir, reklam içermez, hesap istemez ve verilerini toplamaz.

## Store listing · English

- **Name (30):** Gözet: News Digest & Headlines
- **Subtitle (30):** The gist, on your Home Screen
- **Keywords (100):** breaking,newspaper,widget,world,economy,politics,technology,sports,science,health,turkey
- **Description:**

Gözet brings you the gist of the news in a clean feed.

Top stories shows only the day's important news. Outlets carrying the same story share one card, so you don't wade through repeats. Pick countries and topics to build your own feed. For You puts the topics and outlets you read most first.

The Home Screen widget comes in three sizes and shows headlines from the country and section you choose.

Choose your notifications:
• Breaking news: major developments many outlets report at once
• Gözet Daily: the day's top three stories at noon and in the evening
• Highlights: up to three notable stories a day

Save a story and read its text offline. If you like, the day's top ten stories download over Wi-Fi every day.

Turn off any source or add your own. Names and topics you follow get their own list, and words you mute stay out.

Read stories in a clean reader, adjust the text size or listen to them. Pick the light, dark or black theme. Paywalled stories only show what the publisher offers for free.

Gözet is free, has no ads, needs no account and doesn't collect your data.

## Android'de olup iPhone'da olmayanlar

Yapay zekâ özetleri, Google/e-posta hesabı ve eşitleme (Ege, 23 Aralık: ilk sürümde yok), haber arama ve tek kaynağın sayfası, bildirim kutusu, haberi beğenme ve azaltma, liste sıralaması, görünüm yoğunluğu ve görselsiz liste, bildirim saatleri, sıklığı ve hassasiyeti, okuyucuda yazı tipi ve satır aralığı, duvar kağıdı renkli widget, yazgı sesi ve oynatıcı çubuğu, uygulama içi öneri formu, reklam engelleyici, kurulum turu.

## Android'den farklı çalışanlar

- **Günlük indirme:** Android'de saat seçilir. iPhone'da indirme 05.00'ten sonra iOS'un izin verdiği anda (çoğu zaman telefon şarjdayken) veya uygulama açılınca yapılır.
- **Takip bildirimi:** Kelimeler her arka plan geçişinde aranır. Geçişlerin arası uzayabildiği için son altı saate kadar bakılır.
- **Takip listesi:** Kategorisi kapalı olsa da takip edilen konunun haberleri görünür (Android'de spor kapalıyken spor haberleri takip listesinde de gizlenir).
- **Tema:** Uygulama içindir. Widget telefonun açık veya koyu görünümünü izler.
- **Kaynak ekleme:** iOS yalnızca güvenli (https) akışları açar.

## iPhone'a özgü sınırlar

- Arka plan yenilemesinin zamanını iOS belirler. Son dakika bildirimi gecikebilir veya uygulama uzun süre açılmazsa hiç gelmeyebilir. Bunu kesin çözmek sunucudan bildirim (APNs) gerektirir.
- Günün Özeti, saatten önceki üç saat içinde taze haber alınabildiyse gelir.
- Orta boy widget başlık uzunluğuna göre iki veya üç haber gösterir.
- Widget en erken yarım saatte bir yenilenir ve uygulamanın az önce indirdiği haberleri yeniden indirmez. Sıklığa son kararı iOS verir. Yenile düğmesi hemen indirir.

## Yayın öncesi riskler

- **İçerik hakkı (App Review 5.2):** Okuyucu haber metnini uygulama içinde gösterir. Apple yayıncı izni sorabilir. En güvenli geri adım: okuyucuyu kapatıp haberi yayıncının sitesinde açmak ("Haberleri tarayıcıda aç" varsayılan yapılır).
- **Mağaza görüntüleri (App Review 2.3):** Görüntülerde gerçek haber fotoğrafları ve mecra adları var. Apple bunların kullanım hakkını sorabilir. Sorarsa akış görüntüleri yerine ayarlar ve kategoriler öne alınabilir.
- **Google Haberler RSS:** Google bu akışları kişisel ve ticari olmayan kullanım için sunar. Aynı durum Android için de geçerlidir.
- **Hukuki metinler:** Ana metinler Android'e göre yazıldı. Fark, `ios/legal-ios` altındaki taslak "iPhone sürümü eki" ile kapatıldı. Ege onaylamadan yayımlanmaz. Onaydan sonra gozet.web.app'e de konmalıdır.

## Derleme ve test

- `.github/workflows/ios.yml`: `ios/**` dallarına her gönderimde derler, birim testlerini çalıştırır, simülatör görüntülerini `ios-screenshots` dalına koyar. İmza ve yükleme yoktur.
- Commit mesajında `[skip screens]` görüntüleri, `[skip widget]` ana ekran testini atlar; `[full]` bütün ekranları, `[store]` mağaza için iPhone Pro Max boyunda (1320 × 2868) görüntüleri çeker.
- Mac çalıştırıcıları ücretsiz ama bazen dolu. İş "not acquired" ile düşerse yeniden başlatmak yeterli.
- Mac'te elle: `brew install xcodegen && cd ios && xcodegen generate && open Gozet.xcodeproj`.
- Depo gizli yapılırsa macOS dakikaları ücretsiz kotadan 10 kat sayılır.

## Yükleme

`.github/workflows/ios-testflight.yml` App Store derlemesini yapar, imzalar ve TestFlight'a yükler. İncelemeye göndermez. Sırlar yoksa yalnızca arşivi yapar ve durur. Dosya ana dala girene kadar şöyle başlar: `git push origin ios/gozet:ios/testflight`. Yapı numarası çalışma numarasıdır, kendiliğinden artar. 23 Aralık'ta sırlar olmadan denendi: arşiv, kimlikler, App Group ve gizlilik dosyaları doğru; imzalama ve yükleme Apple anahtarı olmadan denenemedi.
