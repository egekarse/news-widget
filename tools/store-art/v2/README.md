# Gözet mağaza seti v3

Google Play için sekiz ekran görseli, öne çıkan grafik ve simge. Kampanyanın adı: **Editorial Contrast**.

## Tasarım kararları

- **Tek vurgu, tek fikir.** Slogan "Gündemin özü." Sondaki nokta "öz"ün kendisi, bu yüzden her başlıkta yalnız son noktalama Kiremit renginde. Kiremit zeminli ilk görselde nokta obsidyen, simge tek renk (marka kitindeki tek renkli simge gibi), çünkü ikisi de o zeminde kaybolurdu.
- **Sola hizalı, büyük başlık.** Inter Display SemiBold. Rakip haber uygulamalarının çoğu ortalı başlık ve telefon çerçevesi kullanıyor. Gözet mağaza listesinde bu yüzden ayrışıyor.
- **Çerçeve yok.** Açık ekranlar krem zeminde kâğıt gibi duruyor. Koyu ekranlarda uygulamanın kendi zemini de #111317, ekran zemine karışıyor.
- **Tek palet.** Bütün zeminler ve fotoğraflar Obsidyen, Krem ve Kiremit ailesinde. `grade.py` fotoğrafın ışığını koruyup rengini bu tonlara çekiyor. İlk görsel İstanbul'da gün batımı, widget'ın duvar kâğıdı obsidyen gökyüzü altında krem kumul, dinleme ekranının arkası krem gökyüzünde rüzgâr türbinleri, okuma ayarlarının arkası Ay yüzeyi.
- **Ritim.** Kiremit, obsidyen, krem, obsidyen, krem, obsidyen, krem, obsidyen. Yan yana iki görsel aynı zeminde değil.
- **Türkiye gündemi.** Örnek haberler gerçek bir ön sayfanın karışımında: trafik, spor, enerji, limanlar, uzay, ulaşım, teknoloji. Kişi, parti, kulüp, şirket ve kurum adı yok, öfke ya da korku üzerinden çarpıcılık yok. Belli bir gün ve yer için gerçek sanılabilecek haber de yok (kapanan yol, tatil, zam, uyarı gibi). Son dakika kartındaki Ay'a iniş, bütün kaynakların aynı anda verdiği türden bir haber. Spor haberi takip edilen kelimeyle geliyor, çünkü uygulama sporu son dakika olarak göndermiyor.
- **Dürüst ekran.** Bütün arayüzler Android uygulamasının emülatörden alınmış gerçek ekranları. Haberler ve yayın adları örnek, haber görünen görsellerde "Örnek içerik" yazıyor. Ekranlar 360 dp genişlikte çekildi, widget 411 dp genişlikte (dar ekranda beşinci haber yarım kalıyor).

## Yönün seçimi

Üç yönün karşılaştırması ilk sürümün paketinde (`gozet-store-assets-v2.zip`). Seçilen yön aynı: Editorial Contrast. v2.1 bu yönü marka renklerine topladı. v3 aynı tasarımı, 1022 sürümünün yeni arayüzünden çekilmiş ekranlarla kuruyor.

## Play kurallarıyla ilgili seçimler

- Öne çıkan grafiğin zemini obsidyen değil, krem ve Kiremit gün batımı. Google bembeyaz, siyah ve koyu gri zeminden kaçınmayı öneriyor. Telefon çizimi de yok.
- "En iyi", "yeni", "ücretsiz", "indir" gibi sözler, ödül, puan ve sayı yok. Başlık alanı her görselin yüzde 20'sinin altında.
- Uygulamanın verdiği sözler gerçek özelliklerle sınırlı. Bildirim görseli hiçbir gelişmenin kaçmayacağını söylemiyor.

## Yeniden üretmek

1. Ekranlar: `scripts/store-shots-v2.sh` ya da `app/src/debug` değişince "Store screens v2" iş akışı `store/visuals-v2` dalında kendiliğinden çalışır ve PNG'leri `store-v2-shots` dalına koyar. Hiçbir şey yayımlamaz.
2. Fotoğraflar: `photos.json` değişince "Store photos" iş akışı dosyaları ve lisans sayfalarını `store-v2-photos` dalına koyar. `queries.txt` değişince "Store photo search" yeni adayları `store-v2-candidates` dalına koyar.
3. Renk: `python3 grade.py FOTOGRAFLAR ZEMINLER ../../../docs/store-demo/photo`
4. `npm i sharp @resvg/resvg-js` ve Inter yazı tipi (`INTER_DIR`, varsayılan `/usr/share/fonts/opentype/inter`).
5. `node build.mjs EKRANLAR ZEMINLER CIKTI`. Durum çubuğunun yüksekliği emülatörde çekimden çekime 40 piksel kadar oynayabiliyor. Kesimler paketteki `3-emulator-ekranlari` ile ölçüldü, yeni çekimde yeniden ölçülmeli.
6. Simge marka kitindeki `play-simge-512.png` dosyasının kendisidir. `node icon.mjs icon-512.png` aynısını onaylı vektörden üretir.
7. Hepsini üretmek, denetlemek ve paketlemek: `bash pack.sh EKRANLAR FOTOGRAFLAR ZEMINLER SIMGE.png CALISMA HEDEF ONCEKI_SET.png`.

Metinler ve alternatif metinler `metinler.json` içinde. Her görsel önce SVG olarak yazılır, `svg/` klasöründeki dosyalar Figma, Illustrator ve Inkscape'te açılır. Yazıların düzenlenebilir kalması için bilgisayarda Inter ve Inter Display kurulu olmalı.

Örnek haberler: `app/src/debug/java/com/ege/newswidget/StoreDemo.kt`. Yalnız debug derlemesinde ve emülatördeki işaret dosyasıyla açılır, Play paketine girmez.
