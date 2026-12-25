# Gözet devir notu

## Yayın hazırlığı · 22 Aralık 2026

- `rebrand/gozet` dalı 21 Aralık'ta main'e birleştirilmiş ve silinmiş. ChatGPT'nin raporundaki uygulama tarafı düzeltmeleri main'de: güncelleyici ve paket yükleme izni Play paketinde yok, 18+ ve koşullar ayrı boş kutular, aydınlatma ayrı, SDK'lar onaydan sonra başlıyor, reklam, UMP ve abonelik paket dışında, Android yedekleme ve cihaz aktarımı kapalı.
- Eklenenler: `firestore/firestore.rules` (yalnız hesap sahibi kendi belgesine, özetler yalnız eklenebilir; konsola yüklenmedi), `tools/retention/cleanup.py` (gizlilik politikası §9'daki üç aylık silme, varsayılan kuru çalıştırma; servis hesabı anahtarı gerekiyor), imzalı Play AAB iş akışı, `docs/PLAY-LISTING.md` mağaza metinleri ve form önerileri, `/mnt/project-files/gozet/play/` ekran görüntüleri.
- Play sürümüne Google Play uygulama içi güncelleme eklendi (`src/release/Distribution.kt`, `app-update-ktx`): yeni sürüm varsa akışın altında küçük bir çubuk, indirme arka planda, bitince "Yeniden başlat". Play Developer API ile öncelik 4 veya 5 verilen sürüm kritik sayılır ve tam ekran güncelleme açılır. Haber açıkken çubuk çıkmaz. Gerçek davranış ancak Play dahili test kanalında denenebilir. GitHub sürümü kendi güncelleyicisini kullanmaya devam ediyor.
- Ege'nin kararını bekleyenler: veri sorumlusu kimliği ve adres, iletişim e-postası, Gemini'nin ücretsiz katmanda kalması, gizlilik ve silme sayfalarının barındırılması, yayıncı içerik hakları, Play yükleme anahtarı.

## Öne çıkan bildirimi · 22 Aralık 2026

Bundle'daki "Öne Çıkan" gibi (`Highlights.kt`, 30 dakikada bir bakan `HighlightWorker`): Google'ın öne çıkan haberleri ve Gündem sıralamasından, son 4 saatte en az 3 kaynağın verdiği ve daha önce son dakika ya da Günün Özeti olarak gitmemiş en iyi haber. Günde en fazla 3, 09.00 ile 22.00 arası, aralarında en az 2 saat. Gönderilen haber `digestSeen` geçmişine yazılır, böylece son dakika ve Günün Özeti onu tekrar göndermez. Kendi Android bildirim kanalı ("Öne çıkanlar") var. Ayarlar → Bildirimler'de Son dakika ve Günün Özeti'nin yanında açıklamasız "Öne çıkanlar" anahtarı var, varsayılan açık (Ege önce anahtarları kaldırmayı istedi, sonra vazgeçti). Gelen kutusunda kendi etiketiyle görünür. Kişiselleştirme açıkken Bana Özel'in ilgi puanları (`Interests.score`) seçimi etkiler; okurun görmek istemediği (puanı -2'nin altı) haber Öne çıkan olarak gönderilmez (Ege, 22 Aralık).

## Genel yayılma kuralı · 22 Aralık 2026

Ege'nin isteğiyle, Google Haberler ve Bundle gibi konu fark etmeksizin: son bir saatte Google'ın ön sayfasında olan ve en az 4 kaynağın (Az: 5, Sık: 3) farklı başlıklarla verdiği haber bildirim olur, şu üçünden biri varsa: en az iki ayrı "son dakika" etiketi, 2 kaynak daha (Normal'de 6), ya da asgari ücret, emekli ve memur maaşı, vergi, enflasyon, faiz kararı, akaryakıt, doğalgaz ve elektrik zammı gibi herkesin bütçesine dokunan bir konu (bu konularda açıklama ve plan da sayılır). Örnek: 22 Aralık'taki Cem Küçük ve Tahir Sarıkaya tahliyesi ve Özgür Özel'in asgari ücret açıklaması. Bu değişiklik yalnızca seçim mantığı olduğu ve birim testleriyle sınandığı için emülatör testi atlandı.

## Son dakika listesi genişledi · 22 Aralık 2026

Ege'nin seçimiyle eklendi (`AlertPriority.kt`):
- Karar grubuna (2 kaynak): herhangi bir bakanın istifası ya da görevden alınması. Bakanın duyurduğu başka bir görevden alma sayılmaz.
- Büyük gelişme grubuna: askeri, kargo ve eğitim uçakları dahil her uçak ve helikopter düşmesi; pistten çıkma, kaza kırım, yangın ya da bomba ihbarıyla acil iniş.
- Afet grubuna (Gündem'de de öne çıkar): doğalgaz, tüp ve bina patlaması, maden kazası ve mahsur kalma, yangında can kaybı, zincirleme kaza, tır ve tanker kazası, 3 ve üstü ölümlü kaza.
- Yerel olaylar (3 kaynak ve ön sayfa veya iki son dakika etiketi): orman yangınında ve yerleşimde tahliye, okul, cami, adliye gibi yerlerde silahlı saldırı ve çok ölümlü saldırı, rehine, suikast, ülke genelinde elektrik ya da internet kesintisi, borsada devre kesici ve sert düşüş, dolarda ani sıçrama, şehit haberleri ve sınırda çatışma, havalimanı ve uçuşların kapanması, Boğaz ve köprülerin kapanması, izdiham, cezaevi isyanı, toplu zehirlenme ve kimyasal sızıntı, il genelinde kar tatili ve yol kapanması, belediye başkanı, milletvekili ve eski bakan gözaltısı.
- Ülke çapında kesinti ve borsa çöküşü artık "dolgu haber" filtresine takılmıyor.

## Okuyucu üst bilgisi · 22 Aralık 2026

- "Alternatif kaynak" yazısı kaynak adları harfi harfine farklı olduğunda da çıkıyordu (Google Haberler ve yayının kendi akışı aynı yayını farklı yazabiliyor). Artık `Gundem.sourceKey` ile karşılaştırılıyor ve yalnızca metin gerçekten başka bir yayından geldiğinde "X açılamadı, aynı haber Y üzerinden gösteriliyor" yazıyor.
- Yapay zekâ özeti kartı kaydırınca kapanıyordu: durumu listenin öğesinde tutuluyordu ve öğe ekrandan çıkınca sıfırlanıyordu. Durum ve özet üretimi artık okuyucu düzeyinde; kart kullanıcı kapatana kadar açık kalır, üretim de kaydırınca kesilmez.
- "Sitede aç" üst çubuğa simge olarak taşındı (dinle ile Aa arasında). Kaynak, zaman ve okuma süresi satırı artık bütün genişliği kullanıyor, uzun yayın adı kısaltılmadan tam yazılıyor ve düğmeyi kaydırmıyor.

## Widget yenileme · 22 Aralık 2026

- Yenile'ye basınca saat yaklaşık 30 saniye eski kalıyordu. Nedenleri: widget yeni başlıkları ve saati ancak bütün küçük görseller indikten sonra çiziyordu; ülkeler ve kategoriler sırayla indiriliyordu; dokunuşta hiçbir işaret yoktu.
- Şimdi dokunur dokunmaz "Güncelleniyor…" görünür, ülkeler ve kategoriler paralel iner, başlıklar ve saat hemen çizilir, görseller ardından gelir. Otomatik yenileme 30 dakikadan 15 dakikaya indi (Android'in alt sınırı). Uygulamadan çıkınca widget yenilenir (`MainActivity.onStop`).

## Afet bildirimleri · 22 Aralık 2026

- Konya'da 5 katlı binanın çöktüğü haber (22 Aralık 00.10) birçok kaynakta çıktığı halde bildirim gitmedi ve Gündem'de "Diğer gelişmeler"e düştü. Nedeni: son dakika seçimi yalnızca deprem, karar ve sınırlı bir "büyük olay" sözlüğünü tanıyordu; bina çökmesi orada yoktu. Ayrıca "arama kurtarma çalışmaları sürüyor" ekli ilk haberler takip haberi sayılıp eleniyordu.
- `AlertPriority.disaster`: bina, köprü, baraj çökmesi, göçük, enkaz, maden, rafineri ve fabrika patlaması, tren kazası, yolcu otobüsü devrilmesi, gemi batması, can kaybıyla sel, heyelan ve çığ. Diğer büyük olaylar gibi en az 3 kaynak (Yüksek'te 2), ön sayfa veya iki son dakika etiketi ve farklı başlıklar gerekir. Gündem'de bu haberler kararlar ve büyük depremlerle aynı öne çıkarma puanını alır.

## Widget düzeni · 22 Aralık 2026

- Widget başlığını değiştirme ayarı kaldırıldı. Üst satırda solda güncellenme saati, ortada Gözet logosu, sağda yenile ve ayarlar düğmeleri var. Ayardaki anahtarın adı "Logo ve düğmeler".
- (25 Aralık: "Duvar kağıdı renkleri" Ege'nin isteğiyle kaldırıldı; kayıtlı seçim Sistem'e döner, saydamlık kalır.) "Duvar kağıdı renkleri" eskiden neredeyse renksiz nötr tonlar kullanıyordu, bu yüzden sistem temasından ayırt edilmiyordu. Artık Android 12+ duvar kağıdı paletinin vurgu tonlarını renk kaynağı olarak kullanıyor; başlatıcı duvar kağıdı değişince widget'ı kendisi yeniden boyuyor. Android 12 altında sistem temasına düşer.
- Widget seçicideki önizleme gerçek widget'ın düzenini gösteriyor: üst satır, ülke etiketi ve küçük görselli üç örnek satır.

## 142 sonrası · 21 Aralık 2026

`a8bd112` değişiklikleri henüz yayımlanmadı. Yenileme göstergesi çekme sırasında yalnız halka kullanıyor. Gizlenen kaynak bildirimi ilgili ayara gider. Alternatif yayının ücretsiz olduğu ileri sürülmez. Çevirinin kaldırılması ve yenilenen kabul için [denetim ekine](LEGAL-AUDIT.md) bakın.

Normal ve sık bildirimlerde geniş kapsamlı önemli olaylar için kaynak sayısı 3 ve 2, ön sayfa aralığı ilk 10 oldu. Ön sayfa yoksa en az 3 önemli haber ve 2 son dakika etiketi gerekir. Az ayarı ve kesin gelişme eşiği korundu. Sıradaki en fazla dört aday boş veya tekrar eden metinlerin yerini doldurabilir.

126 yerel birim testi ve [çevrimdışı Android doğrulaması](https://github.com/egekarse/news-widget/actions/runs/50848873447) geçti. Emülatörde eski kayıtlı haber, yeniden kabul, kaynak gizleme uyarısından ayarlara geçiş, geri ekleme ve özet dili seçimi doğrulandı. Gerçek bildirim sıklığı ve düşük donanımda kare süreleri ölçülmedi.

## 141 sonrası geliştirme · 21 Aralık 2026

Bu değişiklikler [Gözet 142](https://github.com/egekarse/news-widget/releases/tag/build-142) ile yayımlandı. Geliştirme artık `main` üzerinde. Eski marka dönüşümü dalı kaldırıldı. Yayın yapmadan çevrimdışı doğrulama için Actions üzerinden `Gözet offline verification` elle çalıştırılabilir.

- İlk kurulumda koşul ve yaş beyanının güncel kaydı en fazla 15 dakika boyunca Google ve e-posta adımlarında yeniden kullanılır. Ayarlardan kayıt ayrı kalır. İspat değerlendirmesi AVUKAT.md içinde.
- Futbol tercihi Spor’a taşınır. Yeni kurulumda uygulama içi tarayıcı varsayılandır. Görünümde kart örneği ve özet dili bulunur. Aynı haberin özeti hedef dile göre paylaşılır. İlk tercihi okuyucu veya tarayıcıdan kaydetmek mümkün.
- Gündem ilk boş yüklemeyi bir kez tekrarlar. Yenileme göstergesi çekme mesafesini izler. Ana ülke sabitken diğer ülkeler sürüklenebilir.
- Günün Özeti bekleyen görevi saatler değişmedikçe korunur. Android kanal denetimi ve geçici hata denemeleri eklendi. Haber ve bülten bağlantıları açıldığında pil istemi ertelenir.
- 125 yerel test, 551 metin anahtarı ve [Android doğrulaması](https://github.com/egekarse/news-widget/actions/runs/50819944490) geçti. API 34 çevrimdışı denemede yükseltme, kabul kimliği, kayıtlı haber, giriş ekranları, misafir, ülke ekleme ve kaldırma, özet dili seçimi ve yeniden açılış, örnek bülten doğrulandı. İlk denemede pil uyarısı okuyucuyu örtmüştü. Play, ilerideki ücretli sürüm ve güncelleyicili sürüm derlendi.
- Gerçek OAuth, Gemini dil kalitesi, canlı ilk yükleme, zamanlanmış teslimat ve fiziksel cihazda sürükleme ayrıca sınanmalı.

## Önceki marka dönüşümü

21 Aralık 2026 · `rebrand/gozet` · Başlangıç `e48bf44` · Sınanan Android kodu `73b4722`

**141 öncesi denetim kaydı.** [Hukuk ve teknik denetim](LEGAL-AUDIT.md), [Play hazırlığı](PLAY.md), [avukat notu](AVUKAT.md), [vektör ölçüleri](brand/README.md) ve [test dosyaları](audit/2026-12-21/) birlikte incelenmeli. Önce AGENTS.md ve tarihsel HANDOFF.md okunmalı. Güncel kararlar için bu dosya esas alınmalı.

## Marka ve ilk sürüm

- **Gözet: Haber ve Gündem Özeti** · **Gündemin özü.** · **Aegean Works**. Uygulama etiketi Gözet. Günlük bülten Günün Özeti, İngilizcede Gözet Daily.
- A2 V4 konseptinde ilk harf G simgesi, kalan dört harf özet. Palette #111317, #F4F1EA ve #EB4E2D var. İki kelime işareti, adaptive foreground, monochrome ve bildirim geometrileri SVG’lerle örtüşüyor. Android wordmark 208 × 64 viewport, 130 × 40 dp. Eski 11 Legacy SVG, 741d734 ile aynı. Orijinal A2 V4 ZIP çalışma alanında yok. Yeniden oluşturulan kitin orijinal dışa aktarımla birebir eşitliği açık.
- İlk sürüm ücretsiz ve reklamsız. AdMob, UMP, abonelik akışı ve bunların iki dildeki dört belgesi ücretsiz pakete girmiyor. Gelecek kodu korunuyor. Özel alan adı alınmadı. Barındırma için yeni onay gerekiyor.

## Bu dalda yapılan işler

| Commit | Değişiklik |
|---|---|
| `bc3d59d` | Firebase ve ML Kit başlangıcını bilgilendirme sonrasına aldı, ONNX telemetrisini kapattı. Ayrı yaş ve sözleşme kutuları, yerel sürüm ve sunum kaydı, Google ve e-posta kayıt kontrolü, silme sırasında eşitleme engeli, ücretli içerik işaretleri ve görünür marka düzeltmeleri. Ülke seçicide ekleme ve kaldırma. |
| `4b3128d` | Yalnızca bu dalın belirli dosyalarını izleyen, yayın yapmayan doğrulama işi ve eski APK üzerine kurulum testi. |
| `961d646` | WebView oturum içeriğini model girdisinden çıkardı, sınırlı bir genel haber isteği kullandı. Silme hata testleri ve iki MIT bildirimi. |
| `b361507` | Kotlin 2.2 için AGP 8.10.1, tema ve açılış renkleri, widget önizlemesi, SVG ve paket denetimi, ek varyant testleri. |
| `932e79e` | İki dilde taslakların teknik açıklamaları, eski 5651 m.9 atfı ve kısmi silme açıklaması. Sözleşme 1.4, aydınlatma 1.1 ve gizlilik 1.3 sürümleri ve tarihler onaysız değiştirilmedi. |
| `73b4722` | İlk turdaki pil ayarı penceresini sonraki açılışa bıraktı. Desteklenmeyen View nedeniyle hata veren RemoteViews widget önizlemesini düzeltti. |
| `e6f487e` | Yayın başlığı, açıklaması, iş akışlarının görünen adları ve gelecekte üretilen iki ses modeli bildirimi. Tetikleyiciler ve dosya adları korundu. |

### Korunan kimlikler ve kalan eski adlar

- com.ege.newswidget, pulse-9353c, Kotlin paket ve sınıfları, Firebase yapılandırması, App Check sağlayıcısı, users / summaries, DataStore anahtarları, bağlantı filtreleri ve imza ayarları korunuyor. Mevcut kabul kimliği yalnız yeniden bilgilendirmede değişmiyor. Test ve Play kayıtları ayrı.
- pulse_ad_free, monthly, yearly, kesitMonetized, KESIT_ARTICLE_HOST, KESIT_FEEDBACK_DEPLOYMENT, kesit://vote, eski drawable ve sınıf adları teknik uyumluluk için duruyor. Kesit.apk ve Kesit_x86_64.apk önceki güncelleyiciler tarafından aranıyor. Bunları tek taraflı değiştirmeyin.
- Arşiv, geçmiş notları, test örnekleri, log etiketleri, dahili araç ve CI tanımları tutuldu. 546 metin çiftinde ve 16 hukuk belgesinde eski marka kalmadı. Apps Script gönderim konusu yalnız kaynakta değişti. Çalışan dağıtım, Firebase şablonları, Google izin ekranı ve Play Console dışarıdan doğrulanmalı.

## Son doğrulama

[50739870927](https://github.com/egekarse/news-widget/actions/runs/50739870927) çalışmasının iki işi geçti. `gozet-check.yml` depoda yalnızca okuma yetkili. Test APK’ları yüklenmedi. GitHub geçici görsel çıktısının süresi beş gün. Seçilmiş emülatör kanıtları bu dalda saklandı.

| Açık tema | Koyu tema | Widget | Günün Özeti |
|---|---|---|---|
| [![Açık](audit/2026-12-21/light-tr.png)](audit/2026-12-21/light-tr.png) | [![Koyu](audit/2026-12-21/dark-tr.png)](audit/2026-12-21/dark-tr.png) | [![Widget](audit/2026-12-21/pin.png)](audit/2026-12-21/pin.png) | [![Bildirim](audit/2026-12-21/digest.png)](audit/2026-12-21/digest.png) |

- Java 17, 118/118 yerel test. Ücretsiz debug, imzasız Play APK ve AAB, gelecekteki ücretli debug ve GitHub güncelleyici derlendi. Her üç denetlenen pakette 12 ELF dosyası 16 KB LOAD kontrolünden geçti. Gerçek 16 KB cihaz ve Play split APK testi açık.
- API 34 x86_64 çevrimdışı emülatörde ilk giriş, üç belge, iki kutu, Google ve e-posta ekranları, misafir, ülke ekleme/çıkarma, Türkçe temalar, widget ve bildirim kontrol edildi. 139 → 140 geçici imzalı yükseltme önceki kabulü, kurulum durumunu ve örnek kaydı korudu. Önceki iki kırmızı çalışmanın nedenleri ve giderilmesi denetim §7’de.
- Yeniden denetim için `python3 scripts/audit-gozet.py`, `node tools/feedback/test.cjs`, `./gradlew testDebugUnitTest assembleDebug`, `./gradlew assembleRelease bundleRelease`, `./gradlew assembleDebug testDebugUnitTest -PkesitMonetized=true` ve `./gradlew assembleGithub -PgithubApks`. Üretim anahtarı kullanmayın.

## Ege ve hukukçu kararları

1. İşletmeci, kimlik ve iletişim bilgileri, KVKK m.9 aktarım dayanağı, GDPR kapsamı, sözleşme sürümü ve imha süreleri kesinleşmeli. Kimlik veya adres tahmin edilmedi. Ücretsiz Gemini’nin kişisel veri ve bölge hükümleri nedeniyle AI kullanımı yayından önce çözülmeli. Yayıncı, model ve yazılım hakları kontrol edilmeli.
2. Yetkili test kimlikleriyle gerçek kayıt, giriş, geri yükleme ve silme, Firestore kuralları, App Check, otomatik silme, çevrimdışı kuyruklar, aynı hesabın ikinci cihazı ve sunucu kanıtları açık. KVKK ve hesap silme yolları çalışır hale getirilmeli.
3. Barındırma, kamuya açık gizlilik ve silme URL’leri, Play form ve imza zinciri, gerçek cihaz sınamaları ayrıca onaylanmalı. [Teknik envanter](audit/2026-12-21/releaseRuntimeClasspath.csv) ve denetim §6 incelenmeli.
4. **Ege onayından önce merge yapılmaz.** Mevcut build.yml main üzerinde otomatik yayın yapabilir. Birleştirme onayı yalnızca kodu kapsıyorsa önce otomatik yayını önleyecek ayrı plan yapılmalı. Bu çalışmada main, screenshots, models, üretim konsolları ve Kapiş değiştirilmedi. Yayın, hosting veya ücretli hizmet açılışı yapılmadı.

## Önceki devirdeki çalışmalar (20 Aralık)

- İlk marka kiti commit’i 5f48a690faeebdcc85d4310e917e7fe88205cb16. docs/brand altında 11 Gözet SVG dosyası ve README mevcut. Eski 11 Kesit SVG dosyası özgün yollarında ve içerikleri değişmeden korunuyor.
- de024f06ef1f9d6af5297dcb788939d82d55df61: Android launcher foreground, monochrome, bildirim ve iki wordmark vector drawable güncellendi. TR/EN string kaynakları, hosting index başlığı, lisans metni ve emülatör testindeki günlük özet etiketi güncellendi. Günün Kesiti -> Günün Özeti (EN: Gözet Daily). Drawable dosya isimleri referansları bozmamak için eski kaldı.
- 7af80ae22b130568ee1d22625886f6748c333b16: docs/legal/en ve docs/legal/tr altındaki 16 hukuki taslakta marka adı değiştirildi. Reklam rızası ve abonelik metinleri iki dilde gelecekteki monetized sürüm taslağı olarak işaretlendi. Mevcut hukuki içerik, madde numaraları, iletişim yer tutucuları, sürüm ve tarih bilgileri korunmuştur. Bu çalışma hukuki onay değildir.

## Legal texts filled (Dec 22)
- Data controller Kaan Ege Karse (natural person, brand Aegean Works), address in Kadıköy (Ege approved publishing), email aegeanworks.studio@gmail.com, web https://gozet.web.app. KEP removed (not required: not an e-commerce seller). Texts already cover AdMob ads (section 8.4 of the privacy policy) so ads can open without rewriting.
- Phone added to the imprint (5651 Usul ve Esaslar Yönetmeliği m.5). Still open: tax ID (= TCKN) line to add to the imprint the day ads go live; Gemini/AI summary wording depends on Ege's choice; KVKK m.9: Google offers no Turkish SCC yet (Dec 22: Privacy & Security shows only the Cloud DPA). Texts say the DPA applies and the SCC will be signed and notified once Google offers it. Known gap. AdMob: Google offers no Turkish SCC for ads; check at the ads step. Subscription terms keep KEP/phone/tax placeholders (subscriptions may make the app an e-commerce seller).
- Public legal site: `sh tools/site/build.sh` turns docs/legal into hosting/public pages (/gizlilik, /kosullar, /kvkk, /hesap-silme, /kvkk-basvuru, /kunye, same under /en). cleanUrls on; CSP allows /legal.css. Rebuild after every legal text change. Deploy to the gozet site is Ege's step (needs credentials).
- Feedback now writes feedback/{uuid} in Firestore (create-only rule). It fails until firestore/firestore.rules is deployed.
- No more anonymous sign-in (AiSummary.legacyAuth still signs in anonymously on PERMISSION_DENIED until the new rules are deployed; delete it then): summaries and feedback work without an account; rules allow read/create of summaries and create of feedback without auth, so App Check enforcement for Cloud Firestore (and Firebase AI Logic) must be ON in the console. Order: (1) deploy rules, (2) publish a Play build, (3) register the GitHub/test phone's debug secret (shown in About on GitHub builds) under App Check > Manage debug tokens, (4) turn on enforcement. Enforcing earlier breaks summaries on builds that can't pass Play Integrity.

## After the first Play release (checklist)
- Add the Play app signing key SHA-256 (Play Console > Test and release > App integrity) to App Check in pulse-9353c and gozet-ai, and to hosting/public/.well-known/assetlinks.json (then redeploy hosting) so gozet.web.app share links open the app.
- Add the same Play app signing key SHA-1 and SHA-256 to the Android app in pulse-9353c Project settings, or Google sign-in fails on Play installs.
- Ege makes egekarse/news-widget private (GitHub Settings > General > Change visibility), Ege approved Dec 22. Then: Actions on the free plan gets 2,000 min/month (macOS counts ×10, ~200 min for iPhone builds); GitHub-release self-updates stop working, so the GitHub build gets updates by hand.
- Turn on App Check enforcement in the order above.
- Retention runs keyless (Workload Identity Federation): repository variable GCP_WIF_PROVIDER; the org policy iam.disableServiceAccountKeyCreation blocks JSON keys, keep it that way.
- Gemini (Firebase AI Logic) runs in the separate unbilled project gozet-ai (secondary FirebaseApp "gozet-ai", PulseApp), so it stays on the free tier while pulse-9353c is on Blaze. Both projects need App Check: the upload key SHA-256 B8:4A:9B:66:1B:24:59:39:63:9A:21:0C:DF:62:51:55:F6:83:56:DD:04:B0:8E:89:53:C4:96:2A:A7:E1:B7:EC now, the Play app signing key SHA-256 after the Play Console app exists. GitHub builds show one debug secret per project in About; register each in its project.
