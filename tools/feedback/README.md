# Kesit geri bildirim formu

Formun iki çalışma biçimi var. Bir dağıtım kimliği tanımlanmamışsa yalnızca bu cihazda bir taslak kaydedilebilir. Kimlik tanımlanmışsa mesaj ancak kullanıcı Gönder’e dokunduğunda iletilir. Eski taslaklar kendiliğinden gönderilmez. Test için `node tools/feedback/test.cjs` çalıştırılabilir. Bu test e-posta göndermez.

## Hesap sahibiyle yapılacaklar

1. Destek için seçilen Google hesabında [Apps Script](https://script.google.com/) ile bağımsız bir proje aç. `Feedback.gs` dosyasını ekle. Google’ın izin ekranını ve posta gönderim kotasını gözden geçir. Alıcı, uygulamayı kendi adına çalıştıran hesap sahibidir.
2. Yasal metinlerde destek mesajlarını, işleme amacını, hizmeti veren tarafı, saklama süresini ve aktarım koşullarını doğrula. Kullanıcının yazdığı metin kişisel bilgi içerebilir. Uygulama ayrıca cihaz bilgisi, e-posta adresi, haber geçmişi veya günlük eklemez. Bir mesaj için tek bir rastgele işlem numarası kullanılır.
3. Web uygulamasını hesap sahibi olarak çalışacak biçimde dağıt. Oturumsuz kullanıcıların POST isteği gönderebilmesi için herkese erişim seçeneği gerekir. Kodu veya proje düzenleme erişimini paylaşma. Adres dışarıdan erişilebilir. Uç nokta kimliği parola değildir. Kötüye kullanım riskini değerlendirmeden canlıya açma.
4. URL içindeki `/s/` ile `/exec` arasındaki kimliği Gradle özelliği `feedbackDeployment` veya derleme ortamı değişkeni `KESIT_FEEDBACK_DEPLOYMENT` olarak tanımla. Gmail adresi, parola, erişim anahtarı veya Google oturum bilgisi girme.
5. Kendi test mesajınla Gelen Kutusu’nu doğrula. Aynı kaydı tekrar denemenin ikinci bir mesaj üretmediğini, iletim hatalarında metnin ekranda kaldığını ve Kapat ile hiçbir gönderim yapılmadığını kontrol et. Uygulamanın başarı mesajı sunucunun gönderim yanıtını doğrular. Gelen kutusuna teslim garantisi vermez.

## Sınırlar

Bu ilk sürüm küçük ölçekli test içindir. İstekler anonimdir. Sunucu tek bir sabit alıcıya dakikada en çok 5 ve son 24 saat içinde en çok 60 mesaj iletir. Bu sınırlar tüm kullanıcılar arasında ortaktır. Aynı işlem numarası aynı 24 saatlik pencerede tekrar kabul edilirse yeniden posta gönderilmez. Gönderim anı ve işlem numarası bir sonraki başarılı gönderimde temizlenir. Mesaj gövdesi betik özelliklerinde tutulmaz. Gmail’deki iletiler için ayrıca bir saklama ve silme süreci gerekir. Daha geniş dağıtım öncesinde uygulama kimliğini doğrulayan bir sunucu ve kullanıcı başına sınırlandırma değerlendirilmeli.
