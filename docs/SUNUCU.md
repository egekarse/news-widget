# Son dakika sunucusu

Durum (24 Aralık 2026): saat 15.52'de Ege tarafından dinleme kipinde kuruldu (sürüm `gozet-son-dakika-00001-skg`). Kimseye bildirim göndermiyor ve gönderme izni yok. Birleştirme, yayımlama ve gönderimi açma Ege'nin onayını bekliyor.

## Nasıl çalışır

1. Cloud Scheduler dakikada bir `gozet-son-dakika` servisini (Cloud Run, Belçika) çağırır.
2. Servis Türkiye kaynaklarından sırası gelenlere aynı anda bakar. ETag ve Last-Modified kullanır, yayıncının önbellek süresini bekler, hata verene giderek daha seyrek sorar (1, 2, 4 … 30 dakika; "hayır" diyene saatte bir).
3. Haberleri **uygulamanın kendi dosyalarıyla** gruplar ve seçer. `server/build.gradle.kts` kuralları `app/src/main` içinden derler, kopyası yoktur. Uygulamada kural değişince sunucuda da değişir. Paylaşılmayan bölümler `phone-only`, paylaşılan parçalar `shared with the server build` satırlarıyla işaretlidir.
4. Seçimi kendi kovasındaki tek dosyaya yazar, sonra gönderir. Aynı haber bir gün içinde ikinci kez gitmez. İki kopya aynı anda çalışırsa yalnızca ilk yazan gönderir.
5. Mesaj sessiz veri olarak gider. Telefon ayarlara bakar, uygunsa bildirimi kendisi gösterir.

Servisin Firestore'a, yani hesaplara erişimi yoktur. Telefon veya kullanıcı listesi tutmaz.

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

## iPhone

Durum (25 Aralık 2026): sunucu kısmı `server/breaking-ios` dalında, uygulama kısmı `ios/ozellikler` dalında hazır ve ikisi de kapalı. Kurulmadı, hiçbir mesaj gönderilmedi.

- iOS sessiz mesajla uygulamayı güvenilir biçimde uyandırmaz. Bu yüzden iPhone mesajı ekranda görünen bildirimdir (`ApplePush.kt`) ve kişisel ayarlar mümkün olduğunca grup olarak uygulanır.
- Gruplar: `ios_son-dakika_TURKIYE_NORMAL_3` (ülke, sıklık, saatlik sınır). Gece sessizliğini kapatanlar ayrıca `ios_gece_…` grubundadır, gece mesajı yalnız oraya gider. Sunucu son bir saatte kaç haber gönderdiğini bilir ve sınırı dolan gruba göndermez.
- Mesajı telefonda eleyip hiç göstermemek [Apple'ın ayrı iznine](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.usernotifications.filtering) bağlı. İzin gelene kadar **kaynak veya kelime gizleyenler gruplara alınmaz**, telefonun kendi kontrolüyle devam eder. Gizledikleri sunucuya gitmez.
- Uygulamanın bildirim eklentisi (`com.aegeanworks.gozet.notifications`) mesajı gösterilmeden önce görür: haberi geçmişe yazar ki telefonun kendi kontrolü aynısını yeniden bildirmesin. Telefon o haberi zaten bildirdiyse ya da haber kapalı bir kategoridense bildirim sessiz gelir. İzin gelince aynı eklenti hiç göstermez.
- Telefon kapalıyken biriken mesajlar yarım saat sonra düşer.

### iPhone'a gönderimi açmadan önce

1. Yukarıdaki "Gönderimi açmadan önce" listesi iPhone için de geçerli, KVKK açık noktası dahil.
2. Apple Developer hesabında APNs anahtarı üretilir ve Firebase'de `pulse-9353c` projesinin iPhone uygulamasına yüklenir. App ID'de Push Notifications açılır, eklenti için ayrı App ID gerekir.
3. Uygulama `GOZET_PUSH=YES` ile derlenir (`ios/push.yml`). Bu olmadan uygulamada FCM kütüphanesi, eklenti ve bildirim izni (`aps-environment`) yoktur.
4. App Privacy yanıtlarına Device ID eklenir (App Functionality, kimliğe bağlı değil), iPhone ekine FCM paragrafı girer.
5. Gerçek iPhone'da denenir. Simülatör yalnızca eklentiyi sınayabilir.
6. Filtre izni gelirse: hak `ios/push.yml` içine, `GozetCanFilter` YES yapılır. O zaman kaynak ve kelime gizleyenler de gruplara girer.
7. Servise `IPHONE=on` verilir: `gcloud run services update gozet-son-dakika --region europe-west1 --update-env-vars IPHONE=on`. `MODE=SEND` olmadan bu da bir şey göndermez.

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

1. Birkaç günlük liste Ege ile incelenir, `FAST_RULE` kararı verilir.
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
- Koşullar metni değişmiyor: bildirimler cihazda, kullanıcının seçimlerine göre oluşturulmaya devam ediyor (9.1).
- **Açık nokta, yurt dışına aktarım:** FCM, [Google Cloud hizmet listesinde](https://cloud.google.com/terms/services) yok; [Firebase'in ayrı veri işleme şartlarına](https://firebase.google.com/terms/data-processing-terms) tabi ve bu şartlarda Türkiye bölümü yok. Google Cloud için beklenen Türkiye standart sözleşmesi bir gün sunulsa bile FCM'yi kapsamayabilir. KVKK m. 9 bakımından bugün FCM için imzalanabilecek bir standart sözleşme görünmüyor. Taslak metin bunu açıkça yazar ve veriyi en aza indirir, ama bu, eksiği tamamen kapatmaz.
