# Kesit bildirimleri

## Telefonda çalışan sürüm

Kesit açıksa Android’in iş planlayıcısına yaklaşık üç dakikada bir kontrol isteği verir. Telefon arka planda 15 dakikalık dönemlerle kontrol planlar. Bu süre gönderim taahhüdü değildir. Doze, ağ erişimi, üreticinin pil yönetimi ve kaynakların RSS gecikmesi süreyi uzatabilir.

Aynı anda çalışan iki kontrolün aynı uyarıyı göndermemesi için denetimler sıraya girer. Ülke, kaynak ve anahtar kelime sorguları eşzamanlı başlatılır. Bir kaynağın etiketlediği son dakika haberleri için tek kaynak seçeneği geçerlidir. Gündemin başındaki yüksek etkili olaylarda normal ve yüksek hassasiyette iki farklı yayın yeterli olabilir. Yayın sayısı bağımsız doğrulama sayısı değildir. Etiketler, ajans kopyaları ve başlık benzerlikleri hatalı eşleşebilir.

Son dakika bildirimi özgün başlıktan hazırlanır. Gemini ve haber sayfasının yüklenmesi beklenmez. Günlük özetler farklı bir işte hazırlanır. Sessiz saatler, bildirim izni, saatlik sınır, takip edilen ülkeler ve engellenen içerik önemlidir. Saatlik sınır yüzünden gönderilemeyen haber tekrar değerlendirilebilir. Bir saatten eski kayıtlar için geriye dönük toplu uyarı yapılmaz.

## Önerilen sunucu mimarisi

Bu bölüm henüz etkin değildir. Uygulama kapalıyken düşük gecikme için yayıncıların izin verdiği güncelleme sıklığına uyan merkezi bir haber toplayıcı ve Firebase Cloud Messaging (FCM) gerekir.

1. Sunucu her kaynağı kendi yayın koşullarına göre kontrol eder. Varsa yayıncının bildirim akışı veya WebSub kullanılır. HTTP isteklerinde ETag ve Last-Modified desteklenir. Geçici hatalarda bekleme süresi artırılır.
2. Sunucu haberleri olay bazında birleştirir. Kaynak URL’si, yayın zamanı, ilk görülme zamanı ve önemli değişiklikler ayrı izlenir. Kaynak sayısı tek başına alarm tetiklemez.
3. FCM üzerinden yalnızca bölgesel kritik gelişmeler gönderilir. Kimlik bilgileri uygulama paketine girmez. Kişisel takip kelimeleri ve okuma geçmişi cihazda kalır. Cihaz kimlikleri, FCM ve yurt dışı aktarımları için envanter ve gizlilik metni yayından önce güncellenir.
4. Cihaz, aynı olayın yerel kontrol ve FCM üzerinden iki kez görünmesini kalıcı olay kimliğiyle engeller. Yetkisiz bağlantılara izin vermez. Sessiz saatler ve kaynak filtreleri korunur. Yüksek öncelik yalnızca gerçekten zamana duyarlı ve kullanıcıya görünen uyarılar için kullanılır. Süresi geçen haberlerin teslimi engellenir.
5. Denemede önce bildirim yayınlamadan adaylar karşılaştırılır. Ardından yalnızca gönüllü test cihazlarına açılır. Sunucu devre dışı kaldığında mevcut yerel kontrol yedek olarak çalışır. Barındırma ve veri trafiği maliyeti onaylanmadan ücretli hizmet açılmaz.

## Nasıl ölçülür?

Aynı olay için yayıncıdaki saat, RSS’de ilk görülme, karar zamanı ve telefonda gösterim zamanı ayrı kaydedilir. Başka uygulamaların bildirimlerine erişim gerekmez. Denemede ekran açık, kilitli, pil tasarruflu ve bağlantısız cihaz senaryoları bulunur. Sonuçlar medyan ve en yavaş yüzde beşin eşiğiyle raporlanır. Gecikmenin yanında kaçırılan önemli haber, yanlış alarm ve aynı olayı tekrar gönderme oranları izlenir. Hız kazanmak için güven veya sessiz saatler feda edilmez.

- [Android WorkManager süreleri](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)
- [Android için FCM mesaj önceliği](https://firebase.google.com/docs/cloud-messaging/android-message-priority)
