# Son dakika sunucusu

Durum (24 Aralık 2026): saat 15.52'de Ege tarafından dinleme kipinde kuruldu (sürüm `gozet-son-dakika-00001-skg`). Kimseye bildirim göndermiyor ve gönderme izni yok. Birleştirme, yayımlama ve gönderimi açma Ege'nin onayını bekliyor.

**24–26 Aralık arası hiçbir haber okunmadı.** Kontroller her dakika çalıştı ama 28 akışın hepsi 9 saniyelik sınırda kaldı, liste bu yüzden boştu. Neden: istekler sanal iş parçacığında kilit tutarak bekliyordu; tek işlemcili serviste bu, akışları okuyacak iş parçacıklarının hiç başlamaması demek. Dinleme denemesi aynı kodu başka yoldan çağırdığı için görmemişti. Artık istekler normal iş parçacığında çalışır, testler tek işlemciyle ve gerçek `POST /check` yolundan geçer. Okunamayan kaynaklar nedeniyle birlikte günlüğe yazılır, `liste.sh` önce sunucunun haber alıp almadığını söyler.

**27 Aralık:** düzeltilmiş sürüm kuruldu (`00002-wfs`), 25 yayın okunuyor; Halk TV ve Odatv 403 veriyor. Ardından 1023'ün kuralları alındı (kurum kararları, Türkçe büyük harfler). KAAN düzeltmesi yalnızca Günün Özeti'ndedir, sunucuyu ilgilendirmez. 24 Aralık 21.53 kaydında yeni sürüm BDDK'nın kart limiti kararını 22.00'de seçiyor, eskisi hiç seçmiyordu. Hız kuralı aynı gün üç sıradan haber daha seçti (iki görüşme, bir duruşma).

Yeni kurulan sürüm, 15 dakikadan eski haberleri ilk turda yalnızca öğrenir. Kurallar değiştiğinde eski haber geç gitmesin diye, hafıza dosyasında son yazan sürümün adı durur.

## Nasıl çalışır

1. Cloud Scheduler dakikada bir `gozet-son-dakika` servisini (Cloud Run, Belçika) çağırır.
2. Servis Türkiye kaynaklarından sırası gelenlere aynı anda bakar. ETag ve Last-Modified kullanır, yayıncının önbellek süresini bekler, hata verene giderek daha seyrek sorar (1, 2, 4 … 30 dakika; "hayır" diyene saatte bir).
3. Haberleri **uygulamanın kendi dosyalarıyla** gruplar ve seçer. `server/build.gradle.kts` kuralları `app/src/main` içinden derler, kopyası yoktur. Uygulamada kural değişince sunucuda da değişir. Paylaşılmayan bölümler `phone-only`, paylaşılan parçalar `shared with the server build` satırlarıyla işaretlidir.
4. Seçimi kendi kovasındaki tek dosyaya yazar, sonra gönderir. Aynı haber bir gün içinde ikinci kez gitmez. İki kopya aynı anda çalışırsa yalnızca ilk yazan gönderir.
5. Mesaj sessiz veri olarak gider. Telefon ayarlara bakar, uygunsa bildirimi kendisi gösterir.

Servisin Firestore'a, yani hesaplara erişimi yoktur. Telefon veya kullanıcı listesi tutmaz.

## Öne çıkan ve seçilen kategoriler (`server/kategoriler` dalı, hazırlık)

Bu dal kurulu değil. Kurulu deneme `server/breaking` dalındandır ve yalnızca Son dakika'yı seçer.

| Tür | Kim seçer | FCM grubu | Durum |
|---|---|---|---|
| Son dakika | Sunucu, dakikada bir | `son-dakika_TURKIYE_NORMAL` | Kurulu, dinliyor |
| Öne çıkan | Sunucu, 5 dakikada bir | `one-cikan_TURKIYE` | Hazır, `HIGHLIGHTS=on` ile çalışır |
| Seçilen konular | Sunucu, konu başına 15 dakikada bir | `kategori_TURKIYE_s.gaming` gibi, konu başına bir | Hazır, `CATEGORIES=on` ile çalışır. Kural uygulamanın kendi `TopicAlerts.kt` dosyası |
| Günün Özeti | Telefon | yok | Taşınmıyor |
| Takip edilen kelimeler, yazarak eklenen konular | Telefon | yok | Telefondan çıkmaz |

**Günlük sınırlar iki yerde uygulanır.** Sunucu, hiçbir ayarı değiştirilmemiş bir telefon gibi davranır: günde 5, iki haber arası 90 dakika, 4. ve 5. için son 4 saatte 6 yayın, Son dakika'dan sonra 30 dakika, çok büyük haberde ayrıca. Ölçüsü uygulamanın kendi `Highlights` ve `Digest` kodudur. Sonra her telefon kendi geçmişiyle yeniden bakar: bugün kaç tane gösterdi, en son ne zaman, bu haberi Son dakika, Günün Özeti veya kendi kontrolü zaten söyledi mi. 

Konularda sunucu her konuyu, yalnızca o konuyu seçmiş biri gibi seçer: günde en çok 2. Telefon üstüne kendi sınırını koyar: bütün konulardan günde 4, üç ya da daha çok konu seçende her birinden 1, ikisi arasında 90 dakika, başka bildirimden sonra 15 dakika. Bu yüzden çok konu seçen kişi, yayın sayısı en büyük olanı değil önce geleni alır; elenen haber hâlâ tazeyse telefonun kendi kontrolü onu sonra bulabilir. Gece (23.00–07.00) sunucu konu haberi göndermez, gece sessizliğini kapatan kişide telefonun kendi kontrolü çalışır. Öne çıkan'da herkese giden haber konuya ayrıca gitmez; Öne çıkan'ı kapatmış ama konuyu seçmiş kişide onu yine telefonun kontrolü bulur.

**Aynı haber iki kez çıkmaz.** Sunucudan gelen Öne çıkan ve konu haberi, telefonun kendi kontrolüyle aynı kilidi ve aynı geçmişi kullanır. Aralar sunucunun seçtiği saate göre sayılır, geç gelen bir mesaj sıradakini engellemez. Bir saatten eski mesaj gösterilmez.

**Sunucu durursa telefon devralır.** Telefonun yarım saatlik kontrolü kapanmaz. Sunucudan haber gelmediği sürece geçmiş boş kalır ve telefon bugünkü gibi kendisi seçer. Kişinin gizlediği kelime yüzünden sunucunun haberi elenirse telefon kendi kontrolünde ona uygun olanı bulur.

`tools/izleme/esas.sha256` bu dalda yenilendi: üç arka plan işinin kodu taşındı, işaret satırları eklendi ve telefonun Son dakika kontrolü kilidi artık haberleri indirdikten sonra alıyor. Seçim değişmedi. Böylece sunucudan gelen haber, telefonun o sırada süren indirmesinin bitmesini beklemez. Birleştirirken bir kez daha yenilenir.

### Kazanılan süre (27 Aralık, haber izleme kaydı)

Günün kaydı onaylanan kurallarla iki kez oynatıldı: bir kez sunucu gibi (5 dakikada bir), bir kez telefon gibi (Öne çıkan 30 dakikada bir; konular 15 dakikada bir, her konu saatte bir), telefonun başlama saati üç farklı dakikaya kaydırılarak.

| Haber | Sunucu | Telefon |
|---|---|---|
| Pendik'te patlama (Öne çıkan) | 09.00 | 09.05–09.25 |
| Bahçeli'nin barış çağrısı (Öne çıkan) | 10.30 | 10.35–10.55 |
| Muradiye afet bölgesi (Öne çıkan) | 12.00 | 12.05–12.25 |
| Antalya'da sağanak (Öne çıkan) | 14.45 | 14.45–15.05 |
| Yılın voleybolcusu Vargas (Spor) | 15.40 | 16.17–16.27 |
| Mert Hakan Yandaş (Spor) | 18.10 | 18.47–18.57 |
| Epic Games'in ücretsiz oyunu (Oyun) | 10.45 | 11.17–11.27 |

- **Öne çıkan:** ortalama 14 dakika, en çok 25 dakika erken. Dört haberin dördü de aynı.
- **Tek konu seçen (Spor ya da Oyun):** ortalama 40 dakika erken, haberler aynı.
- **Sekiz konu seçen:** iki yolda da gelen haberler ortalama 27 dakika erken. Sunucunun gönderdiği üç habere ek olarak telefonun kendi kontrolü bir haber daha bulabilir (günlük sınır 4).
- Android, uykudaki telefonun kontrolünü geciktirir, gerçekte farkın daha fazla olması beklenir. Bu ölçülmedi.
- Kaydın sınırı: yayınlar o gün 15 kez, konu akışları yalnızca akşam bir kez toplandı. Aradaki anlar yayın saatlerinden kuruldu.
- Yeniden çalıştırma: `gozet-server day <kayit klasörü> 2026-12-27` (birkaç dakika sürer).

### iPhone'da uygulanamayanlar

Ekranda görünen bildirimi iPhone'da uygulama eleyemez (yukarıdaki Apple izni olmadan). Bu yüzden Öne çıkan ve kategoriler için de:

- Gizlenen kelime ve kaynak, oylar ve "bunu zaten gördü" denetimi sunucudan gelene uygulanamaz. Kelime veya kaynak gizleyen kişi gruplara alınmaz, telefonun kendi kontrolüyle kalır.
- Kişiye göre günlük sınır yoktur, herkes sunucunun ortak ölçüsünü alır. Birkaç kategori seçen kişide toplamı sınırlayan bir şey de yoktur; iPhone'da sunucunun konu başına günde 2 olan ölçüsü 1'e indirilmeli ya da en çok iki konuya izin verilmelidir.
- Aynı haber hem Öne çıkan'da hem kategoride çıkmasın diye kategori mesajı koşullu gönderilir: kategoride olan ama Öne çıkan grubunda olmayanlara. Son dakika için de aynı koşul gerekir.
- Telefonun kendi kontrolü sunucunun gösterdiğini bilemez. Gruba giren iPhone'da telefonun aynı türdeki kontrolü durur. Sunucu susarsa kendiliğinden devralmaz; uygulama açıldığında son sunucu haberinin saatine bakıp geri açabilir.

## Kipler

| MODE | Ne yapar |
|---|---|
| `LISTEN` | Seçer, "gönderirdim" diye günlüğe yazar. FCM'ye hiç bağlanmaz. Kurulum bu kiple başlar ve servisin gönderme izni yoktur. |
| `VALIDATE` | Mesajı FCM'ye yalnızca biçim denetimi için yollar, kimseye ulaşmaz. |
| `SEND` | Gönderir. |

`FAST_RULE=on` ek hız kuralını açar: 6 dakika içinde en az 3 ayrı yayın (Sık: 10 dakikada 3, Az: 15 dakikada 5) ve en az birinde "son dakika" etiketi. Telefon bunu göremez, çünkü haberlere seyrek bakar. `liste.sh` bu kuralla seçilenleri ayrıca işaretler.

## Kişisel ayarlar

| Ayar | Nerede uygulanır |
|---|---|
| Son dakika açık/kapalı | Kapalıysa telefon hiçbir gruba üye değildir, FCM kimliği silinir |
| Ülke ve sıklık (Az, Normal, Sık) | FCM grubu: `son-dakika_TURKIYE_NORMAL` |
| Gece sessizliği | Geceleri (23.00–07.00) yalnızca `gece-acik` grubundakilere gider; telefon ayrıca kendi saatine bakar |
| Gizlenen kaynaklar ve kelimeler, kategoriler, saatlik sınır, oylar | Yalnızca telefonda. Haber ekrana gelmeden elenir |
| Takip edilen kelimeler | Yalnızca telefonda, telefonun kendi 15 dakikalık kontrolüyle |
| Tek kaynak seçeneği | Yalnızca telefonun kendi kontrolüyle |

Mesajda kategori de var (`disaster`, `economy`, `politics`, `general`). İleride "yalnız ekonomi" gibi bir seçenek istenirse gruplara eklenebilir.

Sunucudan gelen haberle telefonun bulduğu haber aynı geçmişi ve aynı kilidi kullanır, bu yüzden aynı olay iki kez çıkmaz. Sunucu durursa telefonun kontrolü eskisi gibi çalışır.

## Android'de teslim

- Yüksek öncelikli mesaj telefonu uykudayken (Doze) uyandırır. [Android](https://developer.android.com/topic/performance/power/power-details) bu mesajlara Doze sırasında sınır koymuyor.
- FCM son 7 güne bakar. Mesajlar sık sık bildirime dönüşmüyorsa [önceliği düşürür](https://firebase.google.com/docs/cloud-messaging/android-message-priority), o zaman mesaj uykudaki telefona geç ulaşır. Bu yüzden sıklık ve gece tercihi grup olarak sunucuda uygulanır; telefonda elenen az sayıda haber kalır.
- Çok kaynak gizleyen bir kullanıcıda öncelik yine de düşebilir. O telefonda en kötü durumda bugünkü hız geçerli olur.
- Kullanıcı uygulamayı ayarlardan zorla durdurursa hiçbir bildirim gelmez.
- Google'ın yeni `android_v2` mesaj türü ön izlemede. Elenen mesaj oranını arka planda yüzde 25 ile sınırlıyor. Kararlı sürüm çıkınca yeniden bakılmalı.
- Grup mesajı 2048 bayttır. Sığmayan başlık kesilmez, listeden çıkar.

## iPhone (`ios/gozet`, başka görev)

- Sessiz mesajla uygulama uyandırmaya güvenilemez; ekranda görünen mesaj gerekir.
- Mesajı telefonda eleyip hiç göstermemek [Apple'ın ayrı iznine](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.usernotifications.filtering) bağlı. Başvuru onaya tabi ve geri çevrilen uygulamalar var.
- İzin olmadan ülke, sıklık ve gece grupları çalışır. Gizlenen kelime ve kaynaklar sunucudan gelen bildirimde uygulanamaz; bu ayarlarda ne yapılacağı ayrıca kararlaştırılmalı (örneğin kelime gizleyen kullanıcıyı gruba almamak).
- iPhone için ayrı gruplar (`ios_son-dakika_…`) ve mesaja `apns` bölümü gerekir. Apple Developer hesabında APNs anahtarı üretilip Firebase'e yüklenir.

## Barındırma seçimi

| Yol | Sonuç |
|---|---|
| **Cloud Run + Cloud Scheduler** | Seçilen. Mevcut Firebase projesinde, ücretsiz payı var, bakım istemiyor, uygulamanın kurallarını olduğu gibi çalıştırıyor. |
| Compute Engine e2-micro | Makine ücretsiz ama dış IP adresi saatte 0,005 dolar, ayda yaklaşık 3,65 dolar. Güncellemesi de bize kalır. |
| Cloudflare Workers | Ücretsiz planda çalışma başına 10 ms işlemci süresi var, akışları okumaya yetmez. Kuralların JavaScript'e yeniden yazılması gerekir. |
| GitHub Actions zamanlaması | En sık 5 dakikada bir ve gecikebiliyor. |
| Cloud Run Jobs | Her çalışma en az 1 dakika faturalanır. |

## Maliyet

24 Aralık'ta bir işlemci ve 512 MB bellekle, GitHub makinesinde, gerçek akışlarla 32 kontrol ölçüldü.

| | Bir kontrol | Dakikada bir (ayda 43.800) | İki dakikada bir | Aylık ücretsiz pay |
|---|---|---|---|---|
| Süre | ortalama 2 sn, en çok 2,5 sn | 92.000 vCPU-sn | 46.000 vCPU-sn | 180.000 |
| Bellek (512 MB ayrılır, en çok 115 MB kullanıldı) | 1 GiB-sn | 46.000 GiB-sn | 23.000 GiB-sn | 360.000 |
| İndirilen | yaklaşık 0,6 MB | 26 GB | 13 GB | gelen veri ücretsiz |
| Giden veri | 56 KB | 2,3 GiB | 1,1 GiB | ilk 1 GiB |

- İşlemci, bellek, zamanlayıcı (ilk 3 iş) ve FCM ücretsiz payın içinde.
- Ücretli kalan tek kalem giden veri: dakikada bir kontrolde ayda yaklaşık 0,15–0,20 dolar, iki dakikada bir kontrolde birkaç sent. Kova işlemleri bir sentin altında.
- Kullanıcı sayısı bu maliyeti değiştirmez, çünkü her haber için grup başına tek mesaj gider.
- Belçika'dan Türkiye kaynaklarına uzaklık GitHub makinesininkinden kısa, sürenin artması beklenmez. Kesin sayı dinleme günlerinde faturadan görülür. Fiyatlar: [Cloud Run](https://cloud.google.com/run/pricing), [ağ](https://cloud.google.com/vpc/network-pricing), [Scheduler](https://cloud.google.com/scheduler/pricing).

### Öne çıkan ve kategorilerle (27 Aralık ölçümü)

Aynı koşullarda 40 dakika, gerçek akışlarla ölçüldü. Kategoriler 23 sayfa ve 249 akış ekler; hepsi 15 dakikada bir okunur, okumalar dakikalara yayılır, 4 saniyede cevap vermeyen beklenmez. 249 akışın 9'u okunamadı, 22'si boştu. Her kategori sayfası doldu.

| | Yalnızca Son dakika | Öne çıkan ile | Kategoriler de | Aylık ücretsiz pay |
|---|---|---|---|---|
| İşlemci (dakikada bir, ayda) | 92.000 vCPU-sn | aynı | 105.000 vCPU-sn | 180.000 |
| Bellek | 46.000 GiB-sn, en çok 115 MB | aynı | 52.000 GiB-sn, en çok 158 MB | 360.000 |
| Giden veri | 2,3 GiB | aynı | 4,2 GiB | ilk 1 GiB |
| Aylık tutar | 0,15–0,20 dolar | aynı | 0,40–0,45 dolar | |

Ücretli tek kalem yine giden veri. Kategoriler 30 dakikada bir okunursa toplam yaklaşık 0,30 dolar olur. Tamamen ücretsiz kalmak için kontrolü 3 dakikaya indirmek gerekir, o da Son dakika'yı geciktirir. FCM mesajları kaç kategori ve kaç kişi olursa olsun ücretsizdir. Seçim kuralının işlemci payı ölçüme dahil değil, ama sayfaların kurulması dahil.

@@COST@@

## Seçim denemesi (24 Aralık)

Kaynakların verdiği yayın saatleriyle günün haberleri dakika dakika yeniden oynatıldı. Çoğu akış yalnızca o sabaha kadar geri gidiyor, bu yüzden sonuç bir sabahı gösterir, birkaç günü değil.

| Kural | S-400 haberi | Yanlış alarm |
|---|---|---|
| 1016 ve öncesinin kuralı | 12.44, haber Google'ın ön sayfasına çıkınca (canlı ölçüm) | 0 |
| Hız kuralı (`FAST_RULE`) | 12.00 | 0 |
| 1017'deki resmî açıklama kuralı (artık ana dalda) | 12.00 | 0 |

Akış düzeltmelerinden sonra 15.29'a kadarki haberlerle yinelendi: S-400 11.59'da seçildi. Hız kuralı 13.37'de "Erdoğan, Aliyev ile görüştü" haberini de seçti, bu bir yanlış alarm sayılır. Hız kuralı kapalıyken seçilmezdi.

Bundle 12.14'te bildirdi. Haberin akışa düşmesi yayın saatinden genellikle 1–5 dakika sonra, bu yüzden gerçek gönderim 12.02–12.05 arası beklenir.

Doğru şekilde elenenler: Hazine atamaları (gece 4 kaynak), Van'daki otobüs kazası (12 yaralı, 4 kaynak), Fenerbahçe'nin reform çağrısı (spor), Sağlık Vadisi ilanı.

### Kaynaklar

Uygulamanın akış okuması 1018'de düzeldi, sunucuyla aynı 26 kaynağı okuyor. Sunucunun kendi okuyucusu `Rss.kt` içinde. **Halk TV** sunuculara bot denetimi gösteriyor (403), atlanıyor.

## Kurulum

Cloud Shell'de, depo klasöründe:

```
bash server/kur.sh
```

Dört hizmet açar (Cloud Run, Cloud Scheduler, Cloud Storage, IAM), iki kimlik, bir kapalı kova, bir servis ve bir zamanlanmış iş oluşturur. Dinleme kipindedir. Yarıda kalırsa yeniden çalıştırılır: olanı atlar, eksiği tamamlar. Takılan adım süresi dolunca durur ve adını yazar.

İmaj indirilmez ve derlenmez. 24 Aralık'ta Cloud Shell'in bağlantısı büyük imaj katmanlarında iki kez takıldı (5 dakikada 1–2 MB), bu yüzden yol değişti:

1. `server-package.yml` testleri GitHub'da çalıştırır, programı 2,3 MB'lık pakete çevirir, Cloud Run'ın kendi Java 21 ortamında bir dakika gerçek akışlarla dener ve `server-package` dalına koyar. Google Cloud'a erişimi yoktur.
2. `kur.sh` paketi indirir. SHA-256'sı `server/paket.sha256` ile aynı değilse kurmaz.
3. `gcloud beta run deploy --no-build` paketi Cloud Run'a yükler. Google bu özelliğe henüz ön izleme diyor.

Kurallar değişince iş akışı yeni parmak izini söyler; `paket.sha256` güncellenir ve `kur.sh` yeniden çalıştırılır. Depo gizli yapılırsa paketin adresi açılmaz, o zaman paket başka bir yere taşınmalı.

| Yol | Cloud Shell'den geçen | Ek izin ve hizmet |
|---|---|---|
| **Hazır paket, `--no-build`** | 2,3 MB iner, 2,3 MB yüklenir | Yok. Artifact Registry de gerekmez |
| Cloud Build | yalnızca kaynak kod | Cloud Build ve Artifact Registry. Yeni projelerde Compute Engine'in varsayılan kimliğiyle derler, ona derleme rolü gerekir. Ayda 2.500 dakika ücretsiz |
| GitHub Actions'tan imaj göndermek | yok | GitHub'a kayıt deposuna yazma rolü ve Artifact Registry |

- Seçilenleri görmek: `bash server/liste.sh 3` (son 3 gün)
- Durdurmak: `gcloud scheduler jobs pause gozet-son-dakika --location europe-west1`

## Gönderimi açmadan önce

1. Birkaç günlük liste Ege ile incelenir, `FAST_RULE` kararı verilir. Ardından bu dal kurulur (`git fetch && git checkout server/kategoriler && bash server/kur.sh`), yine dinleme kipinde, ve Öne çıkan'ın listesine de 2–3 gün bakılır.
2. `server/breaking-legal` dalındaki gizlilik politikası 1.5 ve aydınlatma metni 1.3 yayımlanır (tarih yazılır, site güncellenir). Sürüm değiştiği için her telefonda bilgilendirme yeniden gösterilir ve uygulama bir kez açılana kadar arka plan kontrolleri bekler. Bu yüzden herkese açık yayından önce, kapalı test sırasında yapılması daha iyidir.
3. Paket `-PgozetServerPush=true` ile derlenir. Bu bayrak kapalıyken uygulamada FCM kütüphanesi, servisi ve kimliği yoktur.
4. Gerçek telefonda denenir: kilitli ekran, Doze, pil tasarrufu, gece, aynı haberin iki yoldan gelmesi.
5. Servise gönderme izni verilir ve kip değiştirilir:

```
gcloud projects add-iam-policy-binding pulse-9353c --member serviceAccount:gozet-son-dakika@pulse-9353c.iam.gserviceaccount.com --role roles/firebasecloudmessaging.admin --condition None
gcloud run services update gozet-son-dakika --region europe-west1 --update-env-vars MODE=SEND
```

## Hukuki durum

- Yeni kişisel veri: Firebase kurulum kimliği, ona bağlı FCM bildirim adresi, uygulama sürümü ve grup üyeliği (ülke, sıklık, gece). Hesapla eşleşmez.
- Play Veri güvenliği formu: "Cihaz veya diğer kimlikler" zaten "toplanıyor, zorunlu, uygulama işlevi" olarak işaretli. Firebase'in [kendi açıklamasına](https://firebase.google.com/docs/android/play-data-disclosure) göre yeni bir veri türü eklenmiyor, cevaplar değişmiyor. Yalnızca kendi tablomuzdaki açıklama güncellendi.
- **Öne çıkan ve kategoriler için eklenecek satırlar** (taslak, `server/breaking-legal` üzerine; yayımlanmadı). "Son dakika bildirimleri" geçen yerler "sunucudan gönderilen bildirimler (Son dakika, Öne çıkan, seçilen kategoriler)" olur.
  - KVKK aydınlatma, TR: "Sunucudan gönderilen bildirimler açıksa, Google'ın Firebase Cloud Messaging hizmetinde uygulama kurulumunuza verilen rastgele kimliğe şu grup üyelikleri bağlanır: Son dakika için ülke, bildirim sıklığı ve gece tercihi; Öne çıkan için ülke; Son dakika bildirimleri açıkken seçtiğiniz her hazır haber konusunun adı (örneğin Ekonomi, Spor). Konu seçimi yalnızca hangi haberlerin gönderileceğini belirler. Bundan siyasi görüşünüz, sağlığınız veya başka bir özelliğiniz hakkında sonuç çıkarılmaz ve profil oluşturulmaz. Yazarak eklediğiniz konular, takip ettiğiniz ve gizlediğiniz kelimeler, gizlediğiniz kaynaklar ve oylarınız gönderilmez, telefonunuzda kalır. Bir konuyu Konular'dan çıkardığınızda veya bildirimleri kapattığınızda ilgili üyelik için silme isteği gönderilir."
  - Privacy notice, EN: "If notifications sent by the server are on, these group memberships are linked to the random identifier that Google's Firebase Cloud Messaging gives your installation: country, frequency and night preference for Breaking news; country for Top stories; and the name of each ready-made news topic you chose while Breaking news notifications are on (for example Economy or Sports). The topic only decides which news is sent. We draw no conclusion from it about your political opinion, health or any other characteristic, and build no profile. Topics you type, words you follow or hide, outlets you hide and your votes are not sent and stay on your phone. When you remove a topic or turn off notifications, a request to delete that membership is sent."
  - Gizlilik politikası veri tablosu, bildirim grubu satırı, TR: "…, Öne çıkan üyeliği ve seçilen hazır haber konuları". EN: "…, membership of Top stories and the ready-made news topics you chose".
  - Saklama satırı, TR: "Konu üyeliği, konu Konular'dan çıkarılana veya bildirimler kapatılana kadar." EN: "Topic membership is kept until the topic is removed or notifications are turned off."
  - Kategori tercihi ilgi alanı verisidir. Siyaset ve Sağlık seçimi özel nitelikli veri sayılmasın diye metin yalnızca haber ilgisini anlatır; yine de en dikkat isteyen iki kategori bunlardır. İstenirse bu ikisi gruba yazılmayıp telefonda bırakılabilir.
  - Play Veri güvenliği formunda kategori üyeliği için "Uygulama etkileşimleri" veya "Diğer kullanıcı içeriği" başlığı gerekip gerekmediği gönderim öncesi yeniden okunacak.
- Koşullar metni değişmiyor: bildirimler cihazda, kullanıcının seçimlerine göre oluşturulmaya devam ediyor (9.1).
- **Açık nokta, yurt dışına aktarım:** FCM, [Google Cloud hizmet listesinde](https://cloud.google.com/terms/services) yok; [Firebase'in ayrı veri işleme şartlarına](https://firebase.google.com/terms/data-processing-terms) tabi ve bu şartlarda Türkiye bölümü yok. Google Cloud için beklenen Türkiye standart sözleşmesi bir gün sunulsa bile FCM'yi kapsamayabilir. KVKK m. 9 bakımından bugün FCM için imzalanabilecek bir standart sözleşme görünmüyor. Taslak metin bunu açıkça yazar ve veriyi en aza indirir, ama bu, eksiği tamamen kapatmaz.
