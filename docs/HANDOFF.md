> **Tarihsel kayıt.** Güncel marka, çalışma dalı ve yayın sınırları için [Gözet devir notuna](GOZET-HANDOFF.md) ve [denetime](LEGAL-AUDIT.md) bakın.

# Kesit: devir notu (17 Aralık 2026)

Bu belge, Claude'un kotası dolduğu için Ege'nin Cumartesi akşamına kadar Codex ile çalışabilmesi için yazıldı. Teknik kurallar `AGENTS.md`'de; bu belge nerede kaldığımızı ve sırada ne olduğunu anlatır.

## 20 Aralık kararı

İlk sürüm ücretsiz ve reklamsız. AdMob, UMP, abonelikler ve reklam izni kapalı. Aşağıdaki eski reklam ve abonelik notları yalnızca ileride açılacak seçenekler için geçerli. [Play hazırlığı](PLAY.md) güncel adımları içerir.

## Sonraki sürüm için yerel değişiklikler

- Duru, Yazgı female-04 sesidir. Ekin, EMA Lightning kullanır. Sistem seçeneği Android sesidir. Kısa MP3 örnekleri 109 sürümünün emülatör kayıtlarında ilk iki cümlenin ardından gelen sessizlikte kesildi.
- E-posta kaydı Firebase e-posta bağlantısına geçti. Dağıtımdan önce [yapılandırma ve test adımlarını](PLAY.md) tamamla. İlk açılışta yaş ve koşullar her iki sürümde de gösterilir. GitHub test sürümünün karar kayıtları ayrıdır.

## 19 Aralık güncellemesi

- İlk içerik göründükten sonra seçili akışlar sırayla hazırlanır. Öncelik Gündem, Son haberler, Bana Özel ve Dünya’dadır. Ekran değişince sıra yeniden kurulur. Güncel listeler üç dakika boyunca tekrar indirilmez.
- Kategorilerde Türkçe yayınlar var. Dünya’da uluslararası yayınlar isteğe bağlı. Havacılık ve Uzay birleşti. [Güncel yayın listesi](KAYNAKLAR.md) doğrudan yayın adreslerini ve yayıncıyla sınırlandırılmış Google Haberler aramalarını içerir.
- Reklamsız Kesit için aylık 29,99 TL ve yıllık 299,90 TL planlandı. Gerçek fiyatları Play Console’da tanımlamak gerekiyor.

## 18 Aralık güncellemesi

- Güncel APK için [son GitHub sürümünü](https://github.com/egekarse/news-widget/releases/latest) kontrol et. Alt menü, abonelik, otomatik eşitleme ve kişisel akış yenilendi.
- API 36 hedefleniyor. GitHub sürümü uygulama içinden güncellenir. Play paketinde APK yükleme ve doğrudan pil muafiyeti izinleri yoktur. Play için ayrı yükleme anahtarı gerekir.
- Yasal taslaklar çevrimdışı okunur. GitHub sürümündeki onay ve reklam tercihleri test amaçlıdır. Play sürümünde onay ve reklam tercihi cihazda tutulur. Sunucuya rıza kaydı gönderilmez. Okuma geçmişi eşitlenmez.
- Güncel kontrol listeleri [Play hazırlığı](PLAY.md) ve [hukuk incelemesi](AVUKAT.md) belgelerinde. Aşağıdaki 17 Aralık notları önceki durumun kaydıdır.

## 17 Aralık durumu

- **Son sürüm:** build-89 ([Releases](https://github.com/egekarse/news-widget/releases/latest), dosya `Kesit.apk`). İçeriği build-87 ile aynı, üstüne yeni Kesit ikonları geldi. Eskisinin üzerine kurulur, ayarlar kalır.
- **Ad:** Uygulamanın adı 17 Aralık'ta Kesit olarak kesinleşti. Ekranlar, bildirimler, widget ve indirme dosyası Kesit. Paket adı (`com.ege.newswidget`) ve Firebase projesi (`pulse-9353c`) bilerek aynı kaldı.
- **Logo • Ayraç** — Ege’nin seçtiği K simgesi uygulama, bildirim ve temalı ikonlarda kullanılıyor. SVG dosyaları `docs/brand/` içinde. Renkler Obsidyen `#111317`, Sıcak Krem `#F4F1EA` ve Kiremit `#EB4E2D`.

### Bitenler

- Oynatıcı: uygulama genelinde görünen çubuk, arka planda çalma, hız, ±15 sn, önceki/sonraki, uyku zamanlayıcı, kapatma (X).
- Ses: yazgı female-04 telefonda çalışıyor (yaklaşık 150 MB, Wi-Fi ile iner); EMA ve telefonun sesi yedek.
- Gündem (yalnızca önemli haberler, boş haberler eleniyor), Bana özel (menünün en üstünde, tamamen kişisel), ülke sekmeleri (başlangıçta Türkiye, “+” ile 11 ülke veya bölge daha).
- Dünya sol menüde bir kategori. Başlangıçta 15 Türkçe dış haber akışı var. Dünya ekranındaki anahtar 18 uluslararası yayını da ekliyor. [Kategoriler ve kaynaklar](KAYNAKLAR.md)
- Sol menüdeki kalem Ayarlar → Kategoriler ve kişiselleştirme sayfasını açar. “Çok okuduğun kaynaklar” bölümünde bir yayını kaldırmak o yayının öneri puanını siler. Temizleme dahil değişiklikler “Kaydet ve uygula” ile geçerli olur. Haberlerini gizlemek için Ülkeler ve kaynaklar kullanılır.
- Yabancı haberler yeni kurulumlarda orijinal dilinde açılır. Ayarlar → Genel → Yabancı haberleri otomatik çevir seçeneği, ML Kit ile cihazda Türkçeye çeviriyi açar. Kayıtlı tercih korunur. Okuyucuda tek haber için çeviri yapılabilir.
- Ayarlar → Ülkeler ve kaynaklar bölümünde ülkeye dokununca yayınlar açılır. Düzenle ile ana ülke ve sekme sırası değişir.
- Ayarlar → Görünüm → Yazı boyutu tercihi cihazda saklanır. Okuyucunun Aa ayarları görselli ve metin görünümlerinde çalışır. Widget boyutu ayrı kalır.
- Sabah sesli gündemi rafa kaldırıldı: menüden ve ayarlardan gizli, kodu duruyor (`Morning.SHOWN = false`). Bir kullanıcı kitlesi oluşursa yeniden düşünülecek. Gemini ile 1.000 kullanıcıya sesli özet maliyeti hesaplandı: kişiye özel yaklaşık 3.000 $/ay, haber başına ortak ses yaklaşık 250 $/ay, telefonda yazgı 0 $.
- Günün Kesiti bildirimi kapalıyken ilk başlığı üç noktayla, genişletilince haberleri madde madde gösterir. Varsayılan olarak 12.00 ve 21.00’de Gündem sıralamasını ve son dakika bildirim geçmişini kullanır. Başlıklar veya kaynaktaki tam cümleler gösterilir. Üç uygun haber yoksa daha az gönderilir, hiç yoksa bildirim gönderilmez.
- Reklamlar (AdMob, Google test kimlikleri): akışta yaklaşık her 7 haberde bir. Okuyucuda 2.400 karakterden kısa metinlerin sonunda, daha uzunlarında paragraf arasında bir kart var. 7.200 ve üzeri karakterde iki uygun aralık varsa iki kart gösterilebilir. Reklamlar "Reklam" etiketi taşır. Geçiş reklamı yok; widget, bildirim ve oynatıcıda reklam yok. Reklamdan önce Google onay penceresi (UMP), ayarlarda reklam gizlilik seçenekleri.
- Reklamsız abonelik (Google Play Faturalandırma): ürün `pulse_ad_free`, temel planlar `monthly` ve `yearly`. Planlanan ücretler aylık 29,99 TL ve yıllık 299,90 TL. Play dışında yalnızca fiyatlar gösterilir, satın alma kapalıdır.
- Reklam engelleyici kontrolü: Google Play yalnızca başka uygulamaların reklamlarını engellemeyi yasaklıyor; Kesit'in kendi tarayıcısında site reklamlarını engellemek serbest.
- Hukuki metinler (TR + EN, 8 metin) hazır: `docs/legal/`. Avukat notlarının tamamı Ege'nin proje klasöründe (`AVUKAT-NOTLARI.md`); yayından önceki işler aşağıda.

### Bilinen sorunlar

- **Test reklamı emülatörde yüklenmiyor:** "Incorrect native ad response. Click actions were not properly specified" hatası, Google'ın forumlarında emülatörlerde bilinen bir durum. Gerçek telefonda 7. haberden sonra "Test Ad" kartı görünmeli. Ege'nin telefonda kontrol etmesi bekleniyor; görünmezse ilk iş bu.
- **APK büyük (yaklaşık 142 MB):** test sürümü tüm işlemci türlerini içeriyor (onnxruntime, ML Kit, reklam SDK'sı). Play için AAB'ye geçince işlemciye göre bölünür ve küçülür.
- **Emülatör testi takılabiliyor:** bir kez `am start -W` 55 dakika takıldı; artık her başlatma 90 saniyeyle sınırlı. Test yaklaşık 30 dakika sürüyor.
- **Emülatör testi yalnızca gerektiğinde (Ege'nin kuralı):** her değişiklikte testin gerekip gerekmediğine karar ver. Mantık ya da ekran davranışı değiştiyse test çalışsın. İkon, metin, belge, reklam kimliği gibi düşük riskli değişikliklerde commit mesajına `[skip test]` yaz (elle başlatılan derlemede `skip_test` seçeneği); APK yine derlenir ve yayımlanır. Yalnızca belge değişen commit'ler hiç derlenmez.
- **Reklam onayı ile hukuki metin uyuşmuyor:** kod Google'ın UMP penceresini kullanıyor; avukat notları eşit "Kabul ediyorum / Kabul etmiyorum" düğmeli kendi rıza ekranımızı ve Firestore'da rıza kaydını istiyor (aşağıda madde 4 ve 5). Yayından önce karar verilmeli.
- **Gündem öncesi/sonrası listesi** Ege'ye henüz gönderilmedi (önce KPSS kılavuzu, dizi fragmanı gibi haberler giriyordu; şimdi kırmızı bülten iadesi, BoE faiz kararı, Ataşehir yangını gibi önemli haberler).

## Sıradaki işler (öncelik sırasıyla)

1. İlk kurulumdaki kategori seçimini, kart önizlemelerini, bildirim iznini ve turu doğrula.
2. Reklam kartı, boşluk, abonelik teklifi veya reklam izni görünmediğini doğrula.
3. Play'e hazırlık: imzalı AAB derlemesi (aynı imza anahtarı), sürüm notları, Play sayfası metinleri (mağaza başlığı fikri: "Kesit: Haber Özeti").
4. Uygulamadaki hukuki taslakları iki dilde tamamla ve incelet.
5. İsteğe bağlı: Ege kendi sesiyle yazgı eğitmek isterse RTX 5080 deneme adımları `tools/yazgi_finetune_smoke.py` içinde.

## Yayından önce uygulamada yapılacaklar (avukat notları, bölüm 4)

1. Kendi kendini güncellemeyi kaldır: Play sürümünden `Updates.kt` ve `REQUEST_INSTALL_PACKAGES` izni çıkmalı (Play bunu reddeder).
2. Okuma geçmişi senkronize edilmesin: `Account.kt` içindeki `LOCAL_ONLY` listesine `"read"` eklenmeli.
3. Ayarlar > Hukuki Metinler bölümü; ilk açılışta Kullanım Koşulları onayı (sürüm ve tarih cihazda, hesap varsa hesapta saklanır); hesap açma ekranında Aydınlatma Metni bağlantısı.
4. Reklam rıza ekranı: AdMob başlamadan önce, eşit "Kabul ediyorum" ve "Kabul etmiyorum" düğmeleri; Ayarlar > Gizlilik > Reklam tercihleri'nden değiştirilebilir. Rıza yoksa kişiselleştirilmemiş reklam (npa=1).
5. Rıza kaydı: Firestore'da `consents` koleksiyonu (rastgele kimlik, tercih, metin sürümü, zaman); kural yalnızca oluşturma ve kendi kaydını güncellemeye izin vermeli.
6. AdMob: "Reklam" etiketi (var), AD_ID izni; arabulucu ağ eklenirse metinler güncellenmeli.
7. Abonelik ekranında Abonelik Koşulları bağlantısı ve cayma hakkı onay kutusu; Ayarlar > Reklamsız Kesit > Aboneliği yönet / Aboneliği geri yükle.
8. 3 ayda bir Ege'nin çalıştıracağı silme betiği (Firebase Admin SDK): 24 ay girişsiz hesaplar, 30 günde doğrulanmayan e-posta hesapları, 30 günden eski anonim kimlikler, 10 yılı geçen rıza kayıtları.
9. Firebase: Ege'nin Google hesabında iki adımlı doğrulama, Firebase konsolunda veri işleme şartlarının kabulü, standart sözleşme.
10. Ayar adları metinlerle aynı olmalı: Ayarlar > Hesap > Hesabımı sil, Ayarlar > Kişiselleştirme, Ayarlar > Lisanslar.
11. Metinler bir web adresinde yayımlanmalı (ücretsiz seçenek: GitHub Pages), eski sürümler `/gizlilik/arsiv` altında.
12. `Interests.kt`'deki "Nothing leaves the phone" yorumu düzeltilmeli (giriş yapılmışsa puanlar hesaba kaydediliyor).

### Yayından önce kontroller

- Google'ın KVKK standart sözleşmesini imzalayıp imzalamadığı belirsiz; Firebase desteğinden Türkiye standart sözleşmesi istenmeli. İmzalanmazsa Gizlilik Politikası 8.2, Aydınlatma Metni 4. bölüm ve Açık Rıza metni değişir.
- Barselona'ya taşındıktan sonra yayına çıkılırsa: VERBİS kaydı, Türkiye'de veri sorumlusu temsilcisi ve GDPR metinlere eklenmeli.
- Gemini ücretsiz katmanı AEA, İsviçre ve Birleşik Krallık'ta kullanılamaz; Play dağıtımı yalnızca Türkiye ile sınırlı varsayıldı. Uygulama 18+.
- Play Console Veri Güvenliği formu ve beyanlar avukat notlarının 5. bölümünde.
- Metinlerdeki boşluklar (ad, adres, telefon, e-posta, KEP, web adresi, vergi numarası) Ege tarafından doldurulacak.

## Ege'nin kendi adımları

1. **AdMob:** hesabı aç, şartları kabul et, uygulama kimliğini ve reklam birimi kimliğini ver.
2. **Play Console:** geliştirici hesabı; `pulse_ad_free` aboneliği, `monthly` ve `yearly` planları (yıllık = aylığın 10 katı).
3. **Ayrı bir stüdyo Google hesabı** (Play Console, AdMob ve Firebase için).
4. **TÜRKPATENT:** "Kesit" için 9, 35, 38, 41 ve 42. sınıflarda marka araştırması ve başvuru. Not: Kesit adlı bir Mac uygulaması var; kesit.com ve kesit.app alınmış.
5. **Alan adı:** getkesit.com.
6. İsteğe bağlı: RTX 5080'de kendi sesiyle yazgı deneme testi.

## Ege ile çalışma şekli

- Türkçe yaz; sade ve kısa.
- En iyi seçeneği (ücretsizler dahil) seç, kısaca söyle ve uygula. Gereksiz token harcama.
- Ege'nin önerdiği bir ad yalnızca kontrol içindir; açıkça onaylamadan hiçbir şeyi yeniden adlandırma.
- Para harcatan, şart kabul eden, hesap açan ya da geri alınamayan her şeyden önce Ege'ye sor.
- Kapiş projesine (egekarse/sideby) dokunma.
