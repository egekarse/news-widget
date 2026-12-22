# Gözet için mağaza hazırlığı

Güncel engeller ve test kanıtları [hukuk ve sürüm denetiminde](LEGAL-AUDIT.md). Yayın, barındırma ve birleştirme için ayrıca Ege onayı gerekir.

İlk sürüm ücretsiz ve reklamsızdır. AdMob, UMP ve Play Billing bu pakete eklenmez. Uygulama içi tarayıcının yayıncı siteleri için sunduğu reklam engelleme seçeneği bağımsızdır.

## İleride reklam ve abonelik açılırsa

Önce iki dildeki sözleşmeleri ve mağaza beyanlarını güncelle. Deneme derlemelerinde `-PkesitMonetized=true` seçeneğini yalnızca bu aşamada kullan.

- AdMob uygulama ve yerel reklam birimi kimliklerini aynı yayıncıdan al. Mağaza derlemesi için ikisini birlikte Gradle özellikleri olarak tanımla (`admobAppId` ve `admobNativeUnitId`). GitHub ve debug paketleri her zaman Google test kimliklerini kullanır. Özellikler verilmediyse Play de test kimlikleriyle derlenir. Üretime çıkmadan önce son pakette gerçek kimlikleri doğrula. Testleri test kimlikleriyle yap. UMP, rızanın geri alınması ve reklamsız abonede reklam isteği oluşmamasını doğrula.
- Dahili testte satın alma, bekleyen ödeme, iade, sona erme, geri yükleme ve çevrimdışı erişimi dene. Yetkiyi sunucuda doğrula. Abonelik şartlarını ve sipariş teyidini kalıcı veri saklayıcısıyla iletme sürecini denetle.

### Fiyat ve ölçüm

Türkiye için önerilen liste fiyatı aylık 29,99 TL, yıllık 299,90 TL. Yıllık plan 12 ayrı aylık ödemeye göre 59,98 TL daha ucuz. Google Play Console'da `pulse_ad_free` aboneliğinin `monthly` ve `yearly` temel planlarına girilir. Satın alma ekranında Play'in döndürdüğü yerel fiyat geçerlidir. Google Play fiyatı alınamadığında satın alma başlatılmaz. Bu durumda GitHub sürümünde Türkiye için planlanan fiyatlar “Yakında” bilgisiyle gösterilir. Mağaza sürümünde yalnızca Play teklifleri gösterilir.

Gerçek reklam geliri henüz ölçülmedi. Örnek ayda 15 gün × 2 oturum × (akışta 2 reklam + okuyucuda ortalama 1 reklam) × %75 gösterim oranı = 67,5 gösterim. Bin gösterim başına 30 TL varsayımıyla gelir yaklaşık 2,03 TL olur. 10–70 TL aralığında 0,68–4,73 TL eder. Bunlar piyasa verisi değil, duyarlılık hesabıdır. Fiyat seçimi reklam kaybını, yoğun okurların daha çok reklam görmesini, vergi ve mağaza kesintilerini hesaba katacak pay bırakır. Talep garantisi yoktur. İlk tam ay sonunda gerçekleşen gösterim gelirini, abonelik dönüşümünü ve iptalleri birlikte değerlendir.

## E-posta ile kayıt testi

- Firebase Authentication’da e-posta/şifre ve e-posta bağlantısıyla giriş yöntemlerini etkinleştir. Projenin yetkili alan adlarında `pulse-9353c.firebaseapp.com` adresini ve Firebase Hosting bağlantılarını kontrol et.
- `com.ege.newswidget` için dağıtımda kullanılan imzaların SHA-1 ve SHA-256 değerlerini Firebase’e ekle. Play App Signing sertifikasını da doğrula. Android App Links ile `https://pulse-9353c.firebaseapp.com/__/auth/links` bağlantısının uygulamaya açıldığını test et.
- Ayrı bir test adresinde bağlantı istemenin tek başına yeni bir e-posta hesabı oluşturmadığını, misafir seçiminin bekleyen adresi temizlediğini ve süresi dolan bağlantının üyelik oluşturmadığını doğrula. Yeni bağlantıyla kayıt, şifreyle tekrar giriş, eski hesabın şifresinin korunması ve iptal bağlantısının doğru ürünü açması da kontrol edilmeli.
- [Firebase Android e-posta bağlantısı belgeleri](https://firebase.google.com/docs/auth/android/email-link-auth)

## Geri bildirim

[Ayarlar’daki form](../tools/feedback/README.md) Google Apps Script üzerinden dağıtımı yapan hesaba ileti gönderir. Mağaza öncesinde gelen kutusunu, gizlilik metnini, saklama süresini ve başarısız gönderimde yeniden denemeyi doğrula. Google yanıtı, iletinin gelen kutusuna ulaştığını garanti etmez.

## Yayın sırası

1. Avukat onayından sonra kimlik ve iletişim alanlarını, aktarım dayanaklarını, silme sürelerini ve web bağlantılarını iki dilde tamamla. Gizlilik ve hesap silme sayfalarını herkese açık HTTPS adreslerinde doğrula. Metin değişikliğinde onaylanan sürüm ve bildirim takvimini AccountAgreement ile Decisions içinde ayrı yönet.
2. Son AAB dosyasında reklam ve faturalandırma izinlerinin, AdMob başlangıç bileşenlerinin ve abonelik belgelerinin bulunmadığını doğrula.
3. Play App Signing ve ayrı yükleme anahtarı kullan. GitHub APK'sının debug sertifikasını kullanma. Play sertifikasını Firebase ve App Check'e kaydet. Üretim Firestore kurallarını ve veri silme işlemlerini doğrula.
4. Artan sürüm koduyla bundleRelease çalıştır. API 36, 16 KB sayfa uyumu, cihaz raporu, veri güvenliği, hedef kitle, haber uygulaması beyanı ve içerik haklarını kontrol et.
5. Dahili testte ilk kurulumu, izinleri, hesap açma ve silmeyi, akışı ve okuyucuyu kontrol et.
6. Eski kullanıcıların üzerine kurulum için paket, sürüm kodu ve imzalama sertifikası zincirini karşılaştır. Uyumsuzlukta dağıtımı durdur ve veri kaybını önleyecek geçiş planını onaylat. Uygulamayı kaldırmak yerel verileri siler.

## Mağaza metni taslağı

**Gözet: Haber ve Gündem Özeti**

Gündemin özü.

Yayıncı markası **Aegean Works**

Türkiye ve dünyadan haberleri takip et, kaydet veya dinle.

Gündem’de öne çıkan gelişmelere göz at. Aynı haberi farklı kaynaklardan karşılaştır. Ülkeleri, konuları ve kaynakları seçerek kendi akışını oluştur. Takip etmek istediğin kelimeler için bildirim al.

Vaktin azsa haberleri dinle veya daha sonra okumak için kaydet. Yabancı dildeki haberleri Türkçeye çevirebilir, istediğin zaman orijinaline dönebilirsin. Yapay zekâ özetlerinde hata olabilir. Ayrıntılar için kaynak haberi aç.

Gözet ücretsizdir. Hesap açmadan başlayabilirsin.

## Haber paylaşımı

- Gözet bağlantıları için mevcut projede ayrı bir Firebase Hosting sitesi kullan. Varsayılan sitenin e-posta bağlantılarına dokunma. Yayın izninden sonra, yalnızca seçilen siteyi `hosting/` dizininde `firebase target:apply hosting share SITE_ID --project pulse-9353c` ile eşleştir.
- `hosting/public/.well-known/assetlinks.json` GitHub APK imzasını içeriyor. Play dağıtımından önce Play Console’daki **uygulama imzalama** sertifikasının SHA-256 değerini de ekle. Yükleme anahtarının imzası farklı olabilir.
- Mağaza sayfası herkese açılınca `hosting/` içinden `firebase deploy --only hosting:share --project pulse-9353c` ile yalnızca paylaşım sitesini yayınla. `/.well-known/assetlinks.json` adresinin yönlendirmesiz JSON döndürdüğünü ve `/h` yolunun tarayıcıda Gözet’in Google Play sayfasına gittiğini doğrula.
- GitHub Actions değişkeni `KESIT_ARTICLE_HOST` ve Play derlemesinde `-ParticleHost=SITE_ID.web.app` aynı ana makine adını kullanır. Boşsa mevcut yayıncı bağlantısı paylaşılır. Kullanıcıların eklediği doğrulanmamış siteler de özgün bağlantıyla paylaşılır.
- İmzalı APK'da `adb shell pm get-app-links com.ege.newswidget` çıktısını kontrol et. Paylaşımı başka telefonda, uygulama açıkken ve kapalıyken dene. Uygulama kurulu değilken yalnızca Google Play açılır. Kurulumdan sonra haberi açmak için bağlantıya yeniden dokunmak gerekir.
