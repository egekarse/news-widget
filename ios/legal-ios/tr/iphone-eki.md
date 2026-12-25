# Gözet iPhone Sürümü Eki

Sürüm 1.0 · Taslak · 25 Aralık 2026

Bu Ek; Gözet Kullanım Koşullarının, Gizlilik Politikasının ve KVKK Aydınlatma Metninin iPhone sürümüne nasıl uygulandığını açıklar. Bu metinlerle Ek arasında fark varsa iPhone sürümü için Ek uygulanır.

## 1. Dağıtım

iPhone sürümü Apple App Store üzerinden dağıtılır. Metinlerde geçen "Google Play" ve "Android" ifadeleri, iPhone sürümü için "App Store" ve "iOS" olarak okunur.

## 2. iPhone sürümünde bulunmayan özellikler

iPhone sürümünde şunlar yoktur: Gözet Hesabı ve eşitleme, uygulama içi öneri formu, indirilen ses modelleri, reklam engelleme listeleri, reklamlar ve abonelik. Metinlerin bu özelliklere ilişkin bölümleri iPhone sürümüne uygulanmaz.

## 3. Kişisel veriler

- iPhone sürümü, 5. maddedeki uygulama bütünlüğü doğrulaması dışında Geliştiriciye kişisel veri göndermez ve analiz ya da izleme yazılımı içermez.
- Ayarlar ve özet dili seçimi, takip edilen ve gizlenen kelimeler, gizlenen ve eklenen kaynaklar, kaydedilen haberler, Bana Özel'in okuduklarınızdan öğrendiği kaynak, kategori ve kelime puanları, Daha çok ve Daha az seçimleriniz, son açtığınız haberlerin adresleri (en çok 600), gönderilen bildirimlerin başlıklarıyla geçmişi (en çok 50), widget'ta gösterilen son haberler ile yaş beyanı ve koşulların kabul kaydı yalnızca cihazda tutulur. Cihaz yedeklemesi açıksa bu bilgiler Apple'ın yedekleme hizmetindeki kendi yedeğinizde yer alabilir.
- Çevrimdışı okuma için haber metinleri cihazda saklanır: kaydedilen haberlerin metni kayıttan çıkarılana kadar, açılan diğer haberlerin metni yaklaşık üç gün. Süresi dolan metinler Gözet'in bir sonraki açılışında silinir. Bu metinler cihaz yedeklemesine alınmaz.
- Kaydedilen haberler, kelimeler ve kaynaklar uygulama içinde tek tek silinebilir. Bana Özel'in öğrendikleri, Daha çok ve Daha az seçimleri ve açılan haberlerin listesi Ayarlar > Hakkında ve gizlilik > Okuma geçmişini sil yoluyla silinir, öğrenme aynı sayfadan kapatılabilir. Bildirim geçmişi Bildirimler sayfasından silinir. Diğer bilgiler Gözet cihazdan kaldırılarak silinir.
- Geliştiriciye e-posta gönderirseniz yazışmanız Gizlilik Politikasında açıklandığı şekilde işlenir.

## 4. Cihazın doğrudan bağlandığı hizmetler

Haberler Geliştiricinin sunucusundan geçmeden alınır. Bu bağlantılarda IP adresiniz ve standart bağlantı bilgileriniz ilgili hizmete ulaşır:

- Google Haberler (Google LLC): haber listeleri ve haber bağlantılarının çözülmesi. Seçtiğiniz konular, takip ettiğiniz kelimeler ve Ara ekranında yazıp aradığınız ifadeler arama terimi olarak iletilir. Gözet arama geçmişinizi saklamaz. Takip ettiğiniz kelimeler, son dakika bildirimleri açıkken arka planda da aranır. Bu nedenle sağlık gibi hassas bir bilginizi ortaya koyan kelimeleri aramamanızı ve takip etmemenizi öneririz.
- Kaynak siteleri: haber listeleri, görseller ve haber metinleri. Kaynak eklediğinizde yazdığınız siteye bağlanılır, site kendi akışını sunmuyorsa alan adı Google Haberler'de aranır.
- Google (Google LLC): haberin yanında gösterilen yayın simgesi. Yalnızca yayının alan adı iletilir.

Haber ekranındaki site düğmesiyle açılan sayfalar Apple'ın Safari görünümünde gösterilir. Gözet bu sayfalardaki etkinliğinizi göremez.

## 5. Yapay Zekâ Özetleri

- Yapay Zekâ Özetleri haber ekranında kapalı durur ve siz açtığınızda hazırlanır. Haberin adresinden türetilen anahtarla önce ortak saklama alanında (Cloud Firestore) hazır özet aranır. Yoksa haberin metninin bir bölümü, başlığı ve istenen dil Google LLC'nin Gemini API hizmetine gönderilir. Adınız, ayarlarınız, okuma geçmişiniz veya cihaz kimliğiniz eklenmez.
- Akıştaki ilk haberlerden birinin başlığı haberin ne olduğunu söylemiyorsa, yerine yapay zekânın haberden seçtiği bir cümle gösterilebilir. Bu haberlerde kaynak satırında "YZ" yazar. Özgün başlık, haberin üç nokta menüsündeki "Yapay zekâ seçimi · Asıl başlık" satırıyla açılır.
- Bu hizmetlere yalnızca gerçek Gözet uygulamasının erişmesi için Firebase App Check kullanılır. iPhone sürümünde doğrulamayı Play Integrity yerine Apple'ın App Attest hizmeti yapar. Apple ve Google, IP adresiniz dahil bağlantı bilgilerinizi ve doğrulama sonucunu görür.
- Özetler ve başlık seçimi Ayarlar > Haberler nerede açılsın? sayfasındaki "Yapay zeka özetleri" anahtarıyla kapatılır.
- Gemini'nin kullanımına, Google'ın gönderilen metinleri nasıl işlediğine ve özetlerin saklanmasına ilişkin diğer hükümler Gizlilik Politikasında ve Kullanım Koşullarının 8. maddesinde yazdığı gibidir.

## 6. Sesli dinleme

Haberler iPhone'un kendi sesiyle, cihazda okunur.

## 7. Apple'a ilişkin hükümler

- Kullanım Koşulları Kullanıcı ile Geliştirici arasındadır. Apple bu sözleşmenin tarafı değildir ve Gözet'ten ve içeriğinden sorumlu değildir.
- Kullanıcıya tanınan lisans devredilemez ve Gözet'in, App Store Hizmet Koşullarının izin verdiği şekilde, Kullanıcının sahip olduğu veya yönettiği Apple cihazlarında kullanılmasıyla sınırlıdır.
- Bakım ve desteği Geliştirici sağlar. Apple'ın bakım veya destek yükümlülüğü yoktur.
- Gözet'e ilişkin garanti, ürün sorumluluğu, tüketici, gizlilik ve fikrî mülkiyet taleplerinin muhatabı Apple değil Geliştiricidir. Geçerli bir garantiye uyulmaması hâlinde Kullanıcı Apple'a bildirimde bulunabilir ve Apple varsa ödenen bedeli iade edebilir.
- Kullanıcı, ABD hükümetinin ambargo uyguladığı bir ülkede bulunmadığını ve ABD hükümetinin yasaklı veya kısıtlı taraf listelerinde yer almadığını beyan eder.
- Apple ve bağlı şirketleri Kullanım Koşullarının üçüncü kişi lehtarıdır ve bu koşulları Kullanıcıya karşı ileri sürebilir.

Bu maddeler Kullanıcının tüketici mevzuatından doğan haklarını sınırlamaz.
