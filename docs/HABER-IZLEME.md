# Haber izleme

Amaç: Gözet'in bildirimle vermesi gerekirken kaçırdığı haberi (örnek: 27 Aralık Antalya seli) aynı gün fark etmek, nedenini söylemek ve kuralı eski günlerde deneyerek düzeltmek.

Durum: 27 Aralık 2026'da Ege'nin onayıyla ana dala alındı, zamanlama açık.

## Nasıl çalışır

1. `.github/workflows/haber-izleme.yml` kesintisiz çalışır: bir tur yaklaşık 5,5 saat açık kalır, her saatin 07 ve 37. dakikalarında (01.00–06.00 arası saatte bir) toplar, biterken sıradakini başlatır (`zincir.sh`). GitHub'ın zamanlaması yalnızca yedektir: son kayıt 80 dakikadan eskiyse zinciri yeniden başlatır, değilse hemen çıkar. Aynı anda tek zincir çalışır; art arda üç başarısız toplama zinciri durdurur.
2. **Toplama** (`Kayit.kt`): Google'ın Türkiye başlıklarını ve 27 yayını uygulamanın kendi koduyla okur (`Feeds.fetchTopic`, `Feeds.publisher`).
3. **Telefon** (`Telefon.kt`): varsayılan ayarlı bir telefonun gününü 15 dakikalık adımlarla baştan yaşatır. Son dakika, Öne çıkan ve Günün Özeti kararlarını uygulamanın kendi fonksiyonları verir; gönderilmişler, saatlik sınır, iki saat arası, günlük hak ve gece sessizliği dahildir.
4. **Denetim** (`Kontrol.kt`): kelime listesi, uygulamanın grupları ve eşikleri olmadan ikinci bir göz. Başlıkları o günün seyrek kelimelerine göre gruplar; kaç yayının ne kadar hızlı verdiğine, Google'daki sırasına ve son dakika etiketine bakar.
5. **Neden**: uygulamanın fonksiyonuna aynı soru tek şey değiştirilerek yeniden sorulur ("Google'ın ilk 10'unda olsaydı", "iki yayın daha verseydi"). Sonucu değiştiren şey nedendir. Kural değişince bu bölüm kendiliğinden yeni kuralı anlatır.

Kural değiştiğinde ek iş yoktur, her çalışma ana dalın o anki kodunu kullanır. Tek istisna: `BreakingWorker`, `HighlightWorker` ve `DigestWorker` sınıflarının gövdesi `Telefon.kt` içinde yinelenir, çünkü bunlar Android telefonu ister. Biri değişirse raporun başında `uyari:` çıkar; `Telefon.kt` gözden geçirilir ve `bash tools/izleme/esas.sh > tools/izleme/esas.sha256` çalıştırılır.

## Veri: `haber-takibi` dalı

| Dosya | Satır (sekmeyle ayrılır) | Saklama |
|---|---|---|
| `kayit/GÜN.haber.tsv` | ilk görülme, son görülme, yayın saati (saniye), yayın, başlık, bağlantı, site, özet var mı (0/1) | 14 gün |
| `kayit/GÜN.ilk.tsv` | toplama saati, Google sırasıyla bağlantılar | 14 gün |
| `kayit/GÜN.kaynak.tsv` | toplama saati, yayın, haber sayısı, en yeni haber, hata | 14 gün |
| `rapor/GÜN.md` | günün raporu, her toplamada yeniden yazılır | 60 gün |

- Haber metni, özet, resim, kişisel veri veya anahtar yoktur. Depo herkese açıkken bu dal da açıktır; içinde yalnızca yayınların kendi akışlarındaki başlıklar ve adresler vardır. Depo gizlenince dal da gizlenir.
- Dalda her zaman tek kayıt (commit) durur, geçmiş birikmez.
- `tools/izleme/beklenen.tsv` içindeki günler 14 gün sonra silinmez.

## Günlük rapor

`git fetch origin haber-takibi && git show origin/haber-takibi:rapor/$(TZ=Europe/Istanbul date +%F).md`

Okuma saati **21.45**: Ege'nin sessiz saatleri 22.00'de başlar. 21.37 turu gecikebilir, o zaman raporda 21.00 özeti yoktur. Dosya gece boyunca yenilenir ve ertesi günün raporu dün 20.45'ten sonra başlayan haberleri ve giden bildirimleri de taşır (`Dün akşam giden` bölümü). Böylece akşamki raporun yetişemediği hiçbir şey kaybolmaz; dün yazılmış olan yinelenmez.

Bölümler: üst bilgiler, Kaçan olabilir (en çok 8), Giden bildirimler, Gereksiz olabilir, Aynı olay birden fazla, Geç giden, Kaynaklar. Boş bölümde `yok` yazar. Tamamı yaklaşık 1.500 kelimeyi geçmez; bir model günde bir kez okur ve Ege'ye en çok beş satır yazar:

- `son_toplama` 20.30'dan önceyse ya da `en_uzun_ara_dk` 120'yi geçiyorsa bunu söyle, eksik günden kesin sonuç çıkarma. 21.00 özeti henüz yoksa ertesi gün değerlendir.
- Listedekiler adaydır. Çok yayının verdiği her haber bildirimlik değildir (kabul, görüşme, ilginç olay). Gerçekten kaçanı seç, nedenini `son dakika:` ve `öne çıkan:` satırlarından bir cümleyle anlat.
- Gereksiz, tanıtım niteliğinde veya yinelenen bildirimi Giden bildirimler listesinden de ara.
- `uyari:` satırı varsa bildir. `Kaynaklar` satırını yalnızca daha önce okunan bir yayın durduysa yaz.

## Kuralı iyileştirme

1. Kaçan haber: `beklenen.tsv` dosyasına gün, kelimeler ve `gitmeli` yazılır. Gereksiz bildirim için `gitmemeli`.
2. `kural/kısa-ad` dalında kural değiştirilir. Haberin başlıklarıyla bir birim testi eklenir; başlıkları `olay` komutu listeler.
3. İletisinde `[dene]` geçen bir gönderim, saklanan bütün günleri ana dalın ve bu dalın kurallarıyla oynatır. Günlükte üç şey görünür: beklenenler tamam mı, bu dal ne gönderirdi, ana daldan farkı ne.
4. Fark Ege'ye kısa yazılır: ne düzeliyor, yanında başka ne değişiyor. Ana dala ancak Ege "evet" deyince girer. Hiçbir adım kendiliğinden birleştirme yapmaz. iPhone'un kuralları ayrı dalda olduğu için aynı değişiklik oraya da taşınır.

Komutlar (derlenmiş `izleme-sinif/` ile): `topla`, `rapor`, `oynat`, `olay`, `aktar`. Kullanımları `Izleme.kt` başında.

Deneme (27 Aralık): günlük Öne çıkan hakkı dörde çıkarılınca Antalya seli 15.00'te gidiyor, saklanan günde başka bir şey değişmiyor. Bu yalnızca karşılaştırmanın sınanmasıydı, öneri değildir.

## Ana dala alma

Birleştirme iletisine `[skip ci]` yazılır, yoksa `build.yml` gereksiz yere yeni sürüm yayımlar. Uygulamanın kodunda değişiklik yoktur. Durdurmak için GitHub'da Actions > Haber izleme > Disable workflow, sonra açık olan turda Cancel workflow.

## Neyi göremez

- Toplamalar arasında kalan anlar yayınların verdiği saatten hesaplanır. Google sırası yalnızca toplama anında bilinir.
- Gerçek telefonun kişisel ayarı, oyları, ilgi alanları ve Android'in geciktirdiği kontroller yoktur.
- Uygulama bazen başlık yerine yayının özetinden bir cümle seçer. Özet saklanmadığı için böyle bir haber raporda eksik görünebilir.
- Zincir koparsa yedek zamanlama gecikebilir (GitHub turların çoğunu atlıyor). Haber kaybolmaz, bir sonraki toplamada alınır; yalnızca aradaki Google sırası eksik kalır.
- Halk TV sunuculara kapalıdır (403), Euronews Türkçe bazı turlarda açılmaz (406). İkisi telefonda çalışır; raporda hata sayılmaz.

## Maliyet

Depo herkese açıkken GitHub'da ücretsizdir. Gizli depoda kesintisiz bir tur ayda yaklaşık 43.000 dakika yerdi (ücretsiz pay 2.000); bu yüzden `zincir.sh` gizli depoda açık kalmaz, tek toplama yapıp çıkar. **Depo gizlenmeden önce** toplama Google sunucusuna taşınır.

## Depo gizlenince Google sunucusuna geçiş

Ege'nin kararı (27 Aralık): şimdilik GitHub, zamanı gelince Google.

1. `server/breaking` dalındaki sunucu 27 yayını ve Google'ı zaten dakikada bir okuyor. Yeni gördüğü başlıkları, Google sırasını ve kaynak durumunu yukarıdaki üç dosya biçiminde yarım saatte bir kendi kovasına yazar. Ek maliyet ayda bir sentin altındadır.
2. GitHub'da günde tek tur kalır (21.40): kovadan günün dosyalarını alır, `rapor` komutunu çalıştırır, dalı günceller. Ayda yaklaşık 60 dakika. Anahtar gerekmez; `retention.yml` dosyasındaki anahtarsız Google girişi kullanılır, yalnızca bu kovayı okuyabilen ayrı bir kimlikle.
3. Bu iş akışından yarım saatlik zamanlama kaldırılır. Telefon, Denetim, rapor biçimi ve okunduğu yer değişmez.
4. Kova izni ve sunucunun yeniden kurulması Ege'nin adımıdır.
5. Sunucunun farkı: haberi `Rss.kt` ile kendi okur, adres olarak Belçika'dan bağlanır, Halk TV ve Odatv ona kapalıdır. Google aynı adresle aynı Türkiye baskısını verir ama sırası biraz farklı olabilir.
