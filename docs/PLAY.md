# Kesit için mağaza hazırlığı

## Fiyat ve ölçüm

Türkiye için önerilen liste fiyatı aylık 19,90 TL, yıllık 199 TL. Yıllık plan 12 ayrı aylık ödemeye göre 39,80 TL daha ucuz. Google Play Console'da `pulse_ad_free` aboneliğinin `monthly` ve `yearly` temel planlarına girilir. Satın alma ekranında Play'in döndürdüğü yerel fiyat geçerlidir. GitHub sürümündeki örnek fiyat satın alma teklifi değildir.

Gerçek reklam geliri henüz ölçülmedi. Örnek ayda 15 gün × 2 oturum × (akışta 2 reklam + haber sonunda 1 reklam) × %75 gösterim oranı = 67,5 gösterim. Bin gösterim başına 30 TL varsayımıyla gelir yaklaşık 2,03 TL olur. 10–70 TL aralığında 0,68–4,73 TL eder. Bunlar piyasa verisi değil, duyarlılık hesabıdır. Fiyat seçimi reklam kaybını, yoğun okurların daha çok reklam görmesini, vergi ve mağaza kesintilerini hesaba katacak pay bırakır. Talep garantisi yoktur. İlk tam ay sonunda gerçekleşen gösterim gelirini, abonelik dönüşümünü ve iptalleri birlikte değerlendir.

## Yayın sırası

1. Avukat onayından sonra kimlik ve iletişim alanlarını, aktarım dayanaklarını, silme sürelerini ve web bağlantılarını iki dilde tamamla. Gizlilik ve hesap silme sayfalarını herkese açık HTTPS adreslerinde doğrula. Metin değişikliğinde Decisions.VERSION değerini güncelle.
2. Üretim AdMob uygulama ve birim kimliklerini yapılandır. Testleri test kimlikleriyle yap. UMP, rızanın geri alınması ve reklamsız abonede reklam isteği oluşmamasını doğrula.
3. Play App Signing ve ayrı yükleme anahtarı kullan. GitHub APK'sının debug sertifikasını kullanma. Play sertifikasını Firebase ve App Check'e kaydet. Üretim Firestore kurallarını ve veri silme işlemlerini doğrula.
4. Artan sürüm koduyla bundleRelease çalıştır. API 36, 16 KB sayfa uyumu, cihaz raporu, veri güvenliği, hedef kitle, haber uygulaması beyanı ve içerik haklarını kontrol et.
5. Dahili testte satın alma, bekleyen ödeme, iade, sona erme, geri yükleme ve çevrimdışı erişimi dene. Yetkiyi sunucuda doğrula. Abonelik şartlarını ve sipariş teyidini kalıcı veri saklayıcısıyla iletme sürecini denetle.
6. GitHub ve Play imzaları farklıysa geçişte kaldırıp yeniden kurmak gerekir. Yerel verileri önceden koru.

## Mağaza metni taslağı

**Kesit – Haber ve Gündem**

Türkiye ve dünyadan haberleri takip et, kaydet veya dinle.

Gündem’de öne çıkan gelişmelere göz at. Aynı haberi farklı kaynaklardan karşılaştır. Ülkeleri, konuları ve kaynakları seçerek kendi akışını oluştur. Takip etmek istediğin kelimeler için bildirim al.

Vaktin azsa haberleri dinle veya daha sonra okumak için kaydet. Yabancı dildeki haberleri Türkçeye çevirebilir, istediğin zaman orijinaline dönebilirsin. Yapay zekâ özetlerinde hata olabilir. Ayrıntılar için kaynak haberi aç.

Hesap açmadan başlayabilirsin. İsteğe bağlı Reklamsız Kesit aboneliği uygulamanın kendi reklamlarını kaldırır. Yayıncıların sitelerinde reklam görebilirsin.
