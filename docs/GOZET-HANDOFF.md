# Gözet marka dönüşümü: Codex devir notu

Tarih: 20 Aralık 2026
Çalışma dalı: `rebrand/gozet`
Başlangıç commit'i: `5f48a690faeebdcc85d4310e917e7fe88205cb16`

## Kapsam ve kullanıcı kararları

- Kesit'in yeni adı Gözet. Aegean Works yayıncı markasıdır.
- Onaylanan görsel konsept A2 V4: G sembolü kelimenin ilk harfidir. Ayrı bir G harfi yazılmaz. Özet kısmı küçültülmüş ve taban çizgisine hizalanmıştır. Palet #111317, #F4F1EA, #EB4E2D.
- İlk sürüm ücretsiz ve reklamsız. AdMob ve abonelikler kapalı kalacak. Özel alan adı şimdilik alınmayacak.
- Bu dalda çalış. Main'e merge, release, hosting deploy veya mağaza yayını yapma. Önce Ege ile inceleme.
- Önce AGENTS.md ve docs/HANDOFF.md belgelerini oku. Tarihsel Kesit notlarını güncel marka kararından ayır.

## Yapılanlar

- Main'deki marka kiti commit'i: 5f48a690faeebdcc85d4310e917e7fe88205cb16. docs/brand altında 11 Gözet SVG dosyası ve README mevcut. Eski 11 Kesit SVG dosyası özgün yollarında ve içerikleri değişmeden korunuyor.
- de024f06ef1f9d6af5297dcb788939d82d55df61: Android launcher foreground, monochrome, bildirim ve iki wordmark vector drawable güncellendi. TR/EN string kaynakları, hosting index başlığı, lisans metni ve emülatör testindeki günlük özet etiketi güncellendi. Günün Kesiti -> Günün Özeti (EN: Gözet Daily). Drawable dosya isimleri referansları bozmamak için eski kaldı.
- 7af80ae22b130568ee1d22625886f6748c333b16: docs/legal/en ve docs/legal/tr altındaki 16 hukuki taslakta marka adı değiştirildi. Reklam rızası ve abonelik metinleri iki dilde gelecekteki monetized sürüm taslağı olarak işaretlendi. Mevcut hukuki içerik, madde numaraları, iletişim yer tutucuları, sürüm ve tarih bilgileri korunmuştur. Bu çalışma hukuki onay değildir.

## Codex'in yapacağı doğrulamalar

1. `git fetch origin` ile güncel dalı al. `git switch rebrand/gozet` (yerel dal yoksa `git switch --track origin/rebrand/gozet`). Yerel değişiklikleri önce kontrol et. Main'e ait yeni işleri ezme. `git diff origin/main...HEAD` ile tüm değişiklikleri incele.
2. `rg -in 'kesit|günün kesiti|kesit_wordmark|pulse' app docs hosting scripts .github tools AGENTS.md README.md` ile kapsamlı tarama yap. Çıktıyı kullanıcıya görünen marka, dahili teknik kimlik, eski marka arşivi ve tarihsel kayıt olarak sınıflandır. Önceki tarama kısmi kaldı. Görünen eski markaları TR ve EN düzelt. Teknik anahtarları topluca değiştirme.
3. SVG kaynakları ve Android VectorDrawable'ları karşılaştır. Onaylanan V4 arşiviyle görsel ve mümkünse dosya düzeyinde doğrula. Önceki commit'te SVG'ler yeniden oluşturuldu, onaylanan ZIP ile birebir eşitlik bağımsız doğrulanmadı. Gerekirse Ege'den V4 ZIP'ini al ve onu kaynak kabul et. Wordmark hizası, ölçek, boşluk, clipping, açık/koyu kontrast, Android adaptive mask ve küçük bildirim ikonu kontrolü yap. Mevcut kaynak isimleri korunabilir.
4. TR/EN kaynak anahtarları ve format argümanları, Türkçe ekler (Gözet'in, Gözet'i, Gözet'e), widget, açılış ekranı, ayarlar, hesap, e-posta akışları, bildirim ve gizli monetized ekranları kontrol et. Günün Özeti etiketiyle test beklentileri uyumlu olmalı.
5. Hukuki dosyaların paketlenme ve görünürlük mekanizmasını kontrol et. Reklam ve ücretli abonelik taslakları ücretsiz sürümde kullanıcıya sunulmamalı. Kimlik, adres, KEP, e-posta, web adresi ve diğer yer tutucularını tahmin ederek doldurma. Firebase e-posta şablonları, Auth ekranları, gizlilik beyanları ve Play Console marka adları dış sistemlerde ayrı kontrol gerektirir. Tarih ve hukuki sürüm numarası politikasını Ege ile belirle, kabul sürümünü kendiliğinden sıfırlama. Hukuki doğruluk ve İspanya'ya taşınma etkileri ayrı uzman kontrolü gerektirir.
6. applicationId com.ege.newswidget, Kotlin paketleri, PulseApp, Firebase pulse-9353c, signing, App Check, DataStore anahtarları, Firestore koleksiyonları, deep links, pulse_ad_free ve monthly/yearly, kesitMonetized, KESIT_ARTICLE_HOST, KESIT_FEEDBACK_DEPLOYMENT gibi kimlikleri koru. Değişiklik gerçekten gerekiyorsa önce uyumluluk planı çıkar. Güncelleyicinin Kesit.apk ve Kesit_x86_64.apk beklentileri şu anda bilerek korunuyor. İleride dosya adlarını değiştirmek için eski kurulumlarla uyumluluk sağla.
7. Derleme ve test: `./gradlew --no-daemon testDebugUnitTest assembleDebug` ve uygun ortam varsa `./gradlew --no-daemon assembleGithub -PgithubApks`. Android SDK ve Java 17 gerekli. Emulator/cihazda gerçek logo, widget, bildirim, ilk açılış, açık/koyu tema ve güncelleme uyumluluğunu görsel olarak doğrula. Hem ücretsiz hem gelecekteki monetized varyantların derlenmesini kontrol et, ancak monetized sürümü yayımlama.
8. build.yml workflow_dispatch mevcut haliyle release oluşturabilir ve ortak screenshots dalını değiştirebilir. Bu dalda çalıştırma. preview-android.yml şu anda yalnızca kesit-night push'larını dinliyor. Gerekirse ayrı, yayın yapmayan, contents: read izinli doğrulama workflow'u oluştur. Main veya screenshots dalına yazma ve release oluşturma.
9. Sonuçları, açık sorunları, kalan marka referanslarını, görsel kanıtları ve gerçekten koşulan testleri Ege'ye raporla. Merge onayı al.

## Test durumu

- GitHub commit ve dal yazma işlemleri başarılı.
- Android derlemesi, unit testler, emülatör, cihaz ve onaylanan V4 dosyalarıyla birebir karşılaştırma bu devir öncesinde yapılmadı.
- Bu dal merge'e hazır kabul edilmemeli.
