# Kesit geri bildirim formu

Mesaj yalnızca Gönder’e dokunulduğunda iletilir. Kullanıcı gönderimi başlattığında metin, tür ve işlem numarası cihazda saklanır. Sunucudan aynı numarayla onay geldiğinde kayıt silinir. Bağlantı koparsa aynı numarayla yeniden denenebilir. Eski taslaklar kendiliğinden gönderilmez. Dağıtım adresi olmayan test paketlerinde gönderim devre dışıdır. Mağaza paketinde adres yoksa form gizlenir.

Yerel testler için `node tools/feedback/test.cjs` ve `./gradlew testDebugUnitTest --tests "*FeedbackTest"` çalıştır. Bu testler gerçek e-posta göndermez.

## Dağıtım

Kesit için dağıtım kimliği `app/build.gradle.kts` içindeki `defaultFeedbackDeployment` alanında tanımlı. Adres herkese açık ve yalnızca gönderim içindir. Betiği güncellerken mevcut dağıtımı düzenleyip yeni sürümü seçerek adresi koru. Formu gönderime kapalı sınamak için `-PfeedbackDeployment=` kullan.

## Yeni bir dağıtım gerekirse

1. Destek için seçilen Google hesabında [Apps Script](https://script.google.com/) ile bağımsız bir proje aç. `Feedback.gs` dosyasını ekle. Google’ın izin ekranını ve posta gönderim kotasını gözden geçir. Alıcı, uygulamayı kendi adına çalıştıran hesap sahibidir.
2. Yasal metinlerde destek mesajlarını, işleme amacını, hizmeti veren tarafı, saklama süresini ve aktarım koşullarını doğrula. Kullanıcının yazdığı metin kişisel bilgi içerebilir. Uygulama ayrıca cihaz bilgisi, e-posta adresi, haber geçmişi veya günlük eklemez. Bir mesaj için tek bir rastgele işlem numarası kullanılır.
3. Web uygulamasını hesap sahibi olarak çalışacak biçimde dağıt. Oturumsuz kullanıcıların POST isteği gönderebilmesi için herkese erişim seçeneği gerekir. Kodu veya proje düzenleme erişimini paylaşma. Adres dışarıdan erişilebilir. Uç nokta kimliği parola değildir. Kötüye kullanım riskini değerlendirmeden canlıya açma.
4. URL içindeki `/s/` ile `/exec` arasındaki kimliği varsayılan dağıtım için güncelle. Geçici olarak Gradle özelliği `feedbackDeployment` veya derleme ortamı değişkeni `KESIT_FEEDBACK_DEPLOYMENT` ile farklı bir dağıtım seçebilirsin. Gmail adresi, parola, erişim anahtarı veya Google oturum bilgisi girme.
5. Kendi test mesajınla Gelen Kutusu’nu doğrula. Aynı kaydı tekrar denemenin ikinci bir mesaj üretmediğini, iletim hatalarında metnin ekranda kaldığını ve Kapat ile hiçbir gönderim yapılmadığını kontrol et. Uygulamanın başarı mesajı sunucunun gönderim yanıtını doğrular. Gelen kutusuna teslim garantisi vermez.

## Sınırlar

Bu ilk sürüm küçük ölçekli test içindir. İstekler anonimdir. Sunucu tek bir sabit alıcıya dakikada en çok 5 ve son 24 saat içinde en çok 60 mesaj iletir. Bu sınırlar tüm kullanıcılar arasında ortaktır. Aynı işlem numarası aynı 24 saatlik pencerede tekrar kabul edilirse yeniden posta gönderilmez. Gönderim anı ve işlem numarası bir sonraki başarılı gönderimde temizlenir. Mesaj gövdesi betik özelliklerinde tutulmaz. Gmail’deki iletiler için ayrıca bir saklama ve silme süreci gerekir. Daha geniş dağıtım öncesinde uygulama kimliğini doğrulayan bir sunucu ve kullanıcı başına sınırlandırma değerlendirilmeli.
