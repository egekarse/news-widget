# Gözet iPhone sürümü

Kod `ios/` klasöründe, `ios/gozet` dalında. Android koduna dokunmaz. Ortak veriler (yayıncı listesi, kategori adları, hukuki metinler) Android kaynaklarından üretilir.

## Değerler

| Alan | Değer | Durum |
|---|---|---|
| Uygulama kimliği (Bundle ID) | `com.aegeanworks.gozet` | Ege onayladı, 23 Aralık. İlk yüklemeden sonra değişmez |
| Widget kimliği | `com.aegeanworks.gozet.widget` | Uygulama kimliğine bağlı |
| Bildirim eklentisi | `com.aegeanworks.gozet.notifications` | Sunucudan bildirim için |
| App Group | `group.com.aegeanworks.gozet` | Uygulama kimliğine bağlı |
| Services ID | `com.aegeanworks.gozet.signin` | Apple ile giriş, hesap silmede izni geri vermek için |
| SKU | `gozet-ios` | Öneri |
| Mağaza adı | Gözet: Haber ve Gündem Özeti | Ege, 22 Aralık |
| En düşük iOS | 17.0, yalnızca iPhone | |

Kimlik değişirse şu dosyalarda değişir: `ios/project.yml`, `ios/Shared/Store.swift` (App Group), `ios/Gozet/Alerts.swift` (arka plan görevi), `ios/tools/screenshots.sh`.

## Ege'nin adımları (sırayla)

Tam ve güncel liste, menü adlarıyla: /mnt/project-files/gozet/app-store/ege-adimlari.md. Aşağıdakiler kısa hâlidir.

Sözleşme kabulü, beyanlar ve onay düğmeleri Ege'nindir.

### 1. Üyelik
developer.apple.com/account sayfasında üyeliğin **Active** olduğunu gör. Bekleyen sözleşme varsa oku ve kabul et. **Membership details** altındaki **Team ID** (10 karakter) 4. adımda gerekir.

### 2. Kimlikler
developer.apple.com/account/resources/identifiers sayfasında **+** ile sırayla:

1. **App Groups** > Description `Gozet`, Identifier `group.com.aegeanworks.gozet`.
2. **App IDs > App** > Description `Gozet`, Bundle ID **Explicit** `com.aegeanworks.gozet`. Capabilities: **App Attest**, **App Groups**, **Associated Domains**, **Push Notifications**, **Sign In with Apple** ve **Time Sensitive Notifications**. App Groups yanındaki **Configure** ile yukarıdaki grubu seç.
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

- **App Privacy:** Yapay zekâ özetleri tek başına yanıtı değiştirmez: Google'a haberin metni gider, kullanıcıya ait bir bilgi gitmez, bu yüzden **Data Not Collected** kalır. App Check yalnız uygulamanın gerçek olduğunu doğrular ve Apple'ın listesindeki veri türlerine girmez. Hesapla birlikte **Yes, we collect data**: Name, Email Address, User ID ve Other User Content (App Functionality), Product Interaction (App Functionality ve Product Personalization). Hepsi kimliğe bağlı. Öneri formu için ayrıca Customer Support (App Functionality), kimliğe bağlı değil. Hiçbiri izleme için değil. `PrivacyInfo.xcprivacy` aynı listeyi taşır. Privacy Policy URL: `https://gozet.web.app/gizlilik`
- **Age Rating:** Unrestricted Web Access **Yes** (haber siteleri açılır), haberlerdeki gerçek olaylar için şiddet sorusuna "Infrequent". Son sayfada **Override to Higher Age Rating** ile **18+** seç: Gemini API'nin koşulları ve Gözet'in kendi beyanı 18 yaş ister, hesaplanan değer daha düşük çıkar.
- **Content Rights:** "Third-party content" sorusuna **Yes**. Gerekli haklara sahip olduğunu beyan etmek Ege'nin kararıdır, aşağıdaki riski oku.
- **Price:** Free. **Availability:** Türkiye.
- **EU trader status (DSA):** App Store Connect sorar. Yalnızca Türkiye'de yayımlansa da beyanı Ege yapar.
- **Export compliance:** Uygulama yalnızca standart HTTPS kullanır, dosyada işaretlidir, soru çıkmaz.
- **Sign in with Apple:** Google ile giriş olduğu için Apple da eşdeğer bir giriş ister (4.8). Var. Hesap uygulama içinde silinir (5.1.1) ve Apple'ın izni geri verilir.
- **App Review Information:** Deneme hesabı gerekir. Hesabı ve şifresini Ege girer, buraya yazılmaz.

## Mağaza metni · Türkçe

Ege'nin 23 Aralık'ta seçtiği Play metninden uyarlandı. iPhone sürümünde olmayanlar (duvar kâğıdı rengi) çıkarıldı. Haberlerin tekrar etmediği söylenmez.

- **Name (30):** Gözet: Haber ve Gündem Özeti
- **Subtitle (30):** Son dakika ve haber widget'ı
- **Keywords (100):** gazete,manşet,haberler,arama,dünya,ekonomi,siyaset,teknoloji,spor,bilim,sağlık,magazin,bildirim
- **Promotional text (170):** Son dakika haber bildirimleri, gündem, kelime takibi ve haber widget'ı. Günün öne çıkan haberleri 200'den fazla kaynaktan tek uygulamada.
- **Support URL:** https://gozet.web.app/kunye (adres, telefon ve e-posta orada, Apple iletişim bilgisi ister)
- **Marketing URL:** boş kalabilir
- **Copyright:** 2026 Kaan Ege Karse
- **Ekran görüntüleri:** /mnt/project-files/gozet/app-store/tasarimli (6,9 inç, 1320 × 2868) ve tasarimli-6.1 (1206 × 2622), `tools/store-art/ios` ile üretilir. Haberler ve kaynak adları uydurmadır, fotoğraflar Unsplash lisanslıdır.
- **Description (4000):**

```
Gündemi takip etmek için on ayrı siteyi gezmene gerek yok. Gözet, son dakika haberlerini ve günün önemli gelişmelerini 200'den fazla kaynaktan toplar. Bir olayı başka hangi kaynakların yazdığını haberin altında görür, istediğinden okursun.

ÖNEMLİ BİR ŞEY OLURSA HABERİN OLUR
• Son dakika: Birçok kaynağın aynı anda duyurduğu önemli gelişmeler
• Günün Özeti: Öğlen ve akşam, günün öne çıkan üç haberi
• Öne çıkanlar: Günün en çok yazılan haberleri, normalde en fazla beş
• Kategorilerin: Seçtiğin kategorilerin büyük haberleri, günde en fazla dört
• Kelime takibi: Takımın, şehrin ya da merak ettiğin herhangi bir konu
İstemediğin bildirimi kapatır, geceleri hepsini sessize alırsın.

GÜNDEM, KALABALIK OLMADAN
Gündem sekmesinde o gün öne çıkan haberler var. En üstte, son saatlerde en çok kaynağın yazdığı haber durur. Dünya haberlerini de takip edebilirsin.

HABERLER ANA EKRANINDA
Telefonunun kilidini açtığında manşetler karşında olsun. Haber widget'ının boyutunu ve bölümünü sen seçersin.

SANA GÖRE BİR HABER AKIŞI
Ekonomi, spor, teknoloji, bilim, sağlık, magazin... İlgilendiğin konuları ve güvendiğin kaynakları seç, istersen kendi kaynağını ekle. Görmek istemediğin kaynakları ve kelimeleri gizle. Bana Özel sekmesi, okudukça sana daha uygun haberler getirir. Bir haberde Daha çok ya da Daha az diyerek yolu sen de gösterirsin.

ARADIĞINI BUL
Merak ettiğin konuyu haberlerde ara. Sonuçları son 24 saat ya da son 7 günle sınırla, en yenileri öne al. Sevdiğin kaynağın adını yaz, son haberlerini tek listede gör.

KAYNAĞINDAN OKU, İSTERSEN DİNLE
Bir habere dokununca yayıncının kendi sitesi, uygulamadan çıkmadan açılır. Daha sade bir sayfa istersen tek dokunuşla Gözet okuyucusuna geç: yazı boyutunu, yazı tipini ve sayfa rengini ayarla, haberi sesli dinle. Uzun haberlerin yapay zekâyla hazırlanan kısa özetini açabilirsin. Koyu ve siyah tema da var. Kaydettiğin haberleri internet yokken de okuyabilirsin.

SIK SORULANLAR

Gözet nedir?
Gözet, Türkiye ve dünya haberlerini farklı kaynaklardan bir araya getiren ve ana ekran widget'ı sunan bir haber uygulamasıdır.

Haberleri Gözet mi yazıyor?
Hayır. Haberler yayıncılara aittir. Her haberin kaynağı yazar ve haber kaynağın kendi sitesinde açılır.

Üye olmam gerekiyor mu?
Hayır. Uygulamayı kurup hemen okumaya başlayabilirsin. İstersen Apple, Google ya da e-postanla giriş yap, ayarların ve kaydettiğin haberler başka telefonuna da gelsin.

Ücretli haberleri okuyabilir miyim?
Abonelik isteyen haberlerde yalnızca yayıncının herkese açtığı bölüm görünür.

Önerilerini aegeanworks.studio@gmail.com adresine yazabilirsin. Gözet, Aegean Works tarafından Türkiye'de geliştiriliyor.
```

## Store listing · English

- **Name (30):** Gözet: News Digest & Headlines
- **Subtitle (30):** Breaking news and a widget
- **Keywords (100):** newspaper,search,world,economy,politics,technology,sports,science,health,turkey,alerts,offline
- **Promotional text (170):** Breaking news alerts, top stories, followed topics and a Home Screen widget. The day's main news from more than 200 outlets in one app.
- **Description (4000):**

```
You don't need ten sites to follow the news. Gözet gathers breaking news and the day's main stories from more than 200 outlets. Under a story you can see which other outlets carry it and read the one you like.

KNOW WHEN SOMETHING IMPORTANT HAPPENS
• Breaking news: major developments many outlets report at once
• Gözet Daily: the day's top three stories at noon and in the evening
• Highlights: the day's most covered stories, normally up to five
• Your topics: big stories from the topics you choose, up to four a day
• Followed words: your team, your city or any topic you care about
Turn off the alerts you don't want, and silence them all at night.

TOP STORIES WITHOUT THE CLUTTER
Top stories shows the day's main news, led by the story most outlets have covered in the last few hours. Follow world news too.

NEWS ON YOUR HOME SCREEN
See the headlines as soon as you unlock your phone. Choose the widget's size and section.

A FEED THAT SUITS YOU
Pick the topics you care about and the outlets you trust, or add your own. Hide outlets and words you don't want to see. For You brings more fitting stories as you read, and you can steer it with More and Less on any story.

FIND WHAT YOU'RE LOOKING FOR
Search the news for any topic. Narrow the results to the past 24 hours or week, or put the newest first. Type an outlet's name to see its latest stories in one list.

READ AT THE SOURCE, OR LISTEN
Tap a story and the publisher's own site opens without leaving the app. For a cleaner page, switch to the Gözet reader with one tap: set the text size, typeface and page colour, or listen. Open a short AI summary when a story is long. There are dark and black themes too. Saved stories open without a connection.

FREQUENTLY ASKED

Does Gözet write the news?
No. Stories belong to their publishers. Each one names its outlet and opens on the outlet's own site.

Do I need an account?
No. Install the app and start reading. If you like, sign in with Apple, Google or email to bring your settings and saved stories to another phone.

Can I read paywalled stories?
For stories that need a subscription, only the part the publisher offers to everyone is shown.

Send your suggestions to aegeanworks.studio@gmail.com. Gözet is made in Türkiye by Aegean Works.
```

## Android'de olup iPhone'da olmayanlar

duvar kağıdı renkli widget (iki platformdan da çıkıyor), uygulama içinden dil seçimi (iOS Ayarlar > Gözet > Dil), arka plan pil ayarı.

## Android'den farklı çalışanlar

- **Yazı:** Android'de Inter, iPhone'da sistem yazısı (San Francisco, haberde New York). Boyutlar ortak ölçü notundan gelir ve telefonun yazı ayarını izler.
- **Bildirimler listesi:** iPhone'da Bugün, Dün ve tarih başlıkları altında son 50 bildirim durur. Yalnızca telefonda tutulur.
- **Arama:** Android'de kapalı kategorilerin haberleri (ör. spor kapalıyken maç haberi) aramada da gizlenir, iPhone'da görünür. Gizlenen kaynaklar ve kelimeler iki uygulamada da aramaya girmez. Arama geçmişi tutulmaz.
- **Takip bildirimi:** Kelimeler her arka plan geçişinde aranır. Geçişlerin arası uzayabildiği için son altı saate kadar bakılır.
- **Tarih ve saat:** iPhone'da Apple'ın kendi takvimi ve saat tekerleği, Android'de Google'ınkiler. İki uygulamada da renkler Gözet'in.
- **Ayarlar > Genel:** iPhone'da widget'ın bölümü ve arka planda yenilemenin durumu. Uygulama dili iPhone'un ayarlarındadır.
- **Öne çıkan:** kurallar Android ile aynı (`Highlights.swift`, `davranis.md` 28). iPhone bildirimleri iOS arka planda uyandırdığında seçer, bu yüzden saatler Android'den kayabilir.
- **Seçilen kategorilerin bildirimleri:** kurallar Android ile aynı (`TopicAlerts.swift`). Android her 15 dakikada bakar ve her kategoriyi saatte bir okur; iPhone yalnızca iOS uygulamayı arka planda uyandırdığında bakar. Haberin en yeni başlığı üç saatten eskiyse bildirim gitmez, bu yüzden iPhone bir haberi hiç göndermeyebilir. Aynı geçişte Öne çıkan gittiyse kategori bildirimi sonraki geçişe kalır.
- **Bildirim biçimi:** Başlık türün adı ya da takip edilen kelime, metin bütün başlık, kaynak adı yok (`NoticeFormat`). Uygulamanın adını ve saati iOS yazar.
- **Listedeki yer:** Aşağı kaydırılmış bir liste bir saat boyunca kendiliğinden yenilenmez, çekince yenilenir.
- **Tema:** Uygulama içindir. Widget telefonun açık veya koyu görünümünü izler.
- **Reklam engelleyici:** Listeler Android'dekilerle aynı, kurallar WebKit'in kendi engelleyicisine çevrilir (`AdBlockRules.swift`, `SiteView.swift`). WebKit kaç öge engellendiğini söylemediği için sayı gösterilmez. Listeler ilk kez tarayıcı açıldığında iner, o ilk sayfada henüz çalışmayabilir.
- **Uygulama içi tarayıcı:** Kendi içinde geri gitmek için ekranın kenarından kaydırılır. Yalnızca https açar, http adreslerini https olarak dener.
- **Tur:** Menü adımının cümlesi iPhone'daki menüye göre yazıldı.
- **Kaynak ekleme:** iOS yalnızca güvenli (https) akışları açar.

## Haber dili, kaynak listesi ve arama

- Kaynaklar ve dil sayfası (`SourcesView.swift`): kısa sayfa, her satır Apple'ın kendi alttan açılan sayfasını açar. Kaynak başına bir anahtar; Kaynaklarım'da silme, Apple listelerindeki gibi Düzenle ya da sola kaydırma ile.
- Kaynaklar iki dosyadan üretilir: Android'in `Publishers.kt` dosyası ve iki uygulamanın ortak listesi `ios/tools/kaynaklar.json`. Değişince `python3 ios/tools/gen_publishers.py` çalıştırılır.
- Haber dili (`content_language`: TR, EN, BOTH) Gündem'i, Son haberler'i, kategorileri ve bildirimleri değiştirir. Widget ve Günün Özeti Türkçe kalır.
- Birden çok konuda yazan kaynakların haberleri kategoride süzülür (`TopicFilter.swift`, kurallar `kaynaklar.json` içindeki `filters`).
- Akışta görseli olmayan haberin görseli kendi sayfasından alınır (`PagePictures.swift`): ekranda duran satırlar için, aynı anda en çok üç sayfa, Düşük Veri Modu'nda hiç.
- Gelişmiş arama (`AdvancedSearch.swift`, `NewsQuery.swift`): Google Haberler araması ile kaynakların kendi akışları aynı süzgeçten geçer. Aranan kelimeler ve filtreler saklanmaz.
- Daha eski haberler yalnızca listede `older` işareti olan akışlarda sayfa sayfa, diğerlerinde sitenin Google Haberler aramasıyla gelir. Yeni bir şey yoksa düğme görünmez.

## Yapay zekâ özetleri ve Firebase

- Kod `AiSummary.swift`, `SummaryText.swift` ve `Services.swift` içinde. Android'in `AiSummary.kt`, `LocalSummary.kt`, `SharedSummaries.kt` ve `Editorial.kt` dosyalarının karşılığıdır: aynı model, aynı istem, aynı sınırlar, aynı ortak özet adresi. İki telefon birbirinin özetini okur.
- Simülatörde Gemini'ye hiç gidilmez ve haberin kendi cümleleri gösterilir. `Services.swift` içindeki değerler iki Firebase projesinin `GoogleService-Info.plist` dosyalarından gelir, Android'deki gibi herkese açık bağlantı bilgileridir.
- App Check, App Attest kullanır. Simülatörde çalışmaz, bu yüzden simülatörde Firebase başlatılmaz ve testler uydurma bir servisle yapılır. Gerçek özet ilk kez TestFlight'ta denenir.
- Firebase'in kullanım verisi toplaması ve uygulama temsilcisine karışması `Info.plist` içinde kapalıdır.

## Hesap

- Kod `Account.swift` (Firebase Authentication, Google ve Apple ile giriş), `AccountSync.swift` (eşitleme ve silme kuralları) ve `AccountView.swift` içinde. Belge Android'inkiyle aynıdır: Firestore `users/{uid}` içinde `settings`, `interests`, `updatedAt`. Firestore kurallarının değişmesi gerekmez.
- iPhone'un tanımadığı Android ayarları (ses, bildirim saatleri, eski ülkeler) hesapta olduğu gibi kalır. Aynı anlama gelen bir değer yeniden yazılmaz.
- Eşitleme Android'deki gibidir: giriş yapan telefona hesaptaki ayarlar gelir, sonra her telefon kendi değişikliğini yazar. İki telefon birden kullanılırsa son yazan kalır.
- **Apple ile giren biri Android'de:** Android'de Apple düğmesi yok. iPhone'daki hesap sayfasında "Android'de giriş için şifre belirle" satırı hesabın adresine Firebase'in şifre bağlantısını gönderir. Android'de o adres ve şifreyle girilir. Gizli iletim adresinde de çalışır, yeter ki `noreply@pulse-9353c.firebaseapp.com` Apple'ın e-posta iletim listesinde olsun.
- **Aynı e-posta, iki yol:** Bir adresin tek hesabı vardır. Android'de Google ile açılmış bir hesaba iPhone'da aynı adresle Apple üzerinden girilmek istenirse Firebase reddedebilir, ekranda ilk giriş yolunu kullanması yazar.
- `hosting/auth/.well-known/apple-app-site-association` Ege'nin Team ID'si ile hazır. `hosting/` içinde `firebase deploy --only hosting:auth` ile, Ege'nin onayıyla yayına alınır. O zamana kadar e-postadaki bağlantı kopyalanıp yapıştırılır.
- Google ile giriş, `Services.swift` içindeki istemci kimliğini ve `project.yml` içindeki `CFBundleURLSchemes` listesinde onun tersini kullanır (`GoogleService-Info.plist`: `CLIENT_ID`, `REVERSED_CLIENT_ID`).

## iPhone'a özgü sınırlar

- Arka plan yenilemesinin zamanını iOS belirler. Son dakika bildirimi gecikebilir veya uygulama uzun süre açılmazsa hiç gelmeyebilir. Bunu kesin çözmek sunucudan bildirim (APNs) gerektirir.
- Günün Özeti, saatten önceki üç saat içinde taze haber alınabildiyse gelir. Seçim kuralları Android'dekiyle aynıdır: üç farklı konu, yalnızca Türkçe satırlar, önceki özette söylenen haber tekrar edilmez, Son dakika ya da Öne çıkan olarak gelen haber özette yer alabilir, ama özet saatinden önceki 90 dakikada geldiyse almaz (Ege, 28 Aralık). Özet üç saate kadar önceden hazırlanır, o arada giden bir bildirim özeti yeniden yazdırır. Deneme günleri `GozetTests/OzetGunleri` içinde, yalnızca testte.
- Orta boy widget başlık uzunluğuna göre iki veya üç haber gösterir.
- Widget en erken yarım saatte bir yenilenir ve uygulamanın az önce indirdiği haberleri yeniden indirmez. Sıklığa son kararı iOS verir. Yenile düğmesi hemen indirir.

## Yayın öncesi riskler

- **İçerik hakkı (App Review 5.2):** Okuyucu haber metnini uygulama içinde gösterir. Apple yayıncı izni sorabilir. Ege, 28 Aralık: haber ilk kurulumda yayıncının sitesinde açılır, okuyucu seçenek olarak durur. Ret gelirse en küçük adım okuyucuyu kapatmaktır.
- **Mağaza görüntüleri (App Review 2.3):** Görüntülerde gerçek haber fotoğrafları ve mecra adları var. Apple bunların kullanım hakkını sorabilir. Sorarsa akış görüntüleri yerine ayarlar ve kategoriler öne alınabilir.
- **Google Haberler RSS:** Google bu akışları kişisel ve ticari olmayan kullanım için sunar. Aynı durum Android için de geçerlidir.
- **Hukuki metinler:** Ana metinler Android'e göre yazıldı. Fark, `ios/legal-ios` altındaki "iPhone sürümü eki" ile kapatıldı. Ege onaylamadan yayımlanmaz. Onaydan sonra gozet.web.app/iphone-eki adresine konur (`tools/site/build.sh` sayfayı üretir).

## Derleme ve test

- `.github/workflows/ios.yml`: `ios/**` dallarına her gönderimde derler, birim testlerini çalıştırır, simülatör görüntülerini `ios-screenshots` dalına koyar. İmza ve yükleme yoktur.
- Commit mesajında `[skip screens]` görüntüleri, `[skip widget]` ana ekran testini atlar; `[full]` bütün ekranları, `[ortak]` ortak tasarımın ekranlarını çizimlerdeki uydurma haberlerle açık ve koyu, `[store]` mağaza için iPhone Pro Max boyunda (1320 × 2868) görüntüleri çeker.
- Mac çalıştırıcıları ücretsiz ama bazen dolu. İş "not acquired" ile düşerse yeniden başlatmak yeterli.
- Duru ve Ekin'in çalıştığı ONNX Runtime, Microsoft'un NuGet paketinden iner (`ios/tools/onnx.sh`, sürüm 1.28.0, parmak izi denetlenir). Daha yeni sürümlerde Microsoft'un varsayılan olarak açık telemetrisi var, 1.28.0'da hiç ağ kodu yok, bu yüzden yükseltmeden önce içine bakılmalı. Microsoft'un Swift paketi ve eski iOS arşivleri Kasım 2026'da kapandı.
- Mac'te elle: `brew install xcodegen && cd ios && bash tools/onnx.sh && xcodegen generate && open Gozet.xcodeproj`.
- Depo gizli yapılırsa macOS dakikaları ücretsiz kotadan 10 kat sayılır.

## Yükleme

`.github/workflows/ios-testflight.yml` App Store derlemesini yapar, imzalar ve TestFlight'a yükler. İncelemeye göndermez. Sırlar yoksa yalnızca arşivi yapar ve durur. Dosya ana dala girene kadar şöyle başlar: `git push origin ios/gozet:ios/testflight`. Yapı numarası çalışma numarasıdır, kendiliğinden artar. 23 Aralık'ta sırlar olmadan denendi: arşiv, kimlikler, App Group ve gizlilik dosyaları doğru; imzalama ve yükleme Apple anahtarı olmadan denenemedi.
