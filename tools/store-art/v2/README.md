# Gözet mağaza seti v2

Google Play için sekiz ekran görseli, öne çıkan grafik ve simge. Kampanyanın adı: **Editorial Contrast**.

## Tasarım kararları

- **Tek vurgu, tek fikir.** Slogan "Gündemin özü." Sondaki nokta "öz"ün kendisi, bu yüzden her başlıkta yalnız son noktalama Kiremit renginde. Başka yerde renkli vurgu yok.
- **Sola hizalı, büyük başlık.** Inter Display SemiBold. Rakip haber uygulamalarının çoğu ortalı başlık ve telefon çerçevesi kullanıyor. Gözet mağaza listesinde bu yüzden ayrışıyor.
- **Çerçeve yok.** Açık ekranlar krem zeminde kâğıt gibi duruyor. Koyu ekranlarda uygulamanın kendi zemini de #111317, ekran zemine karışıyor.
- **Fotoğraf haberin kendisi.** 1. görselin gökyüzü akıştaki ilk haberin, 5. görselin denizi oynatıcıdaki haberin fotoğrafı.
- **Ritim.** Gece mavisi, kuzey ışığı, krem, obsidyen, açık gökyüzü, obsidyen, krem, obsidyen. Yan yana iki görsel aynı zeminde değil.
- **Dürüst ekran.** Bütün arayüzler Android uygulamasının emülatörden alınmış gerçek ekranları. Haberler ve yayın adları örnek, görsellerde "Örnek içerik" yazıyor.

## Yeniden üretmek

1. Ekranlar: `scripts/store-shots-v2.sh` ya da `app/src/debug` değişince "Store screens v2" iş akışı `store/visuals-v2` dalında kendiliğinden çalışır ve PNG'leri `store-v2-shots` dalına koyar. Hiçbir şey yayımlamaz.
2. Fotoğraflar: `photos.json` değişince "Store photos" iş akışı dosyaları ve lisans sayfalarını `store-v2-photos` dalına koyar.
3. `npm i sharp @resvg/resvg-js` ve Inter yazı tipi (`INTER_DIR`, varsayılan `/usr/share/fonts/opentype/inter`).
4. `node build.mjs EKRANLAR FOTOGRAFLAR CIKTI` (`yonler` yalnız üç yönü, `set` yalnız nihai seti üretir).
5. `node icon.mjs icon-512.png`

Metinler ve alternatif metinler `metinler.json` içinde. Her görsel önce SVG olarak yazılır, `svg/` klasöründeki dosyalar Figma, Illustrator ve Inkscape'te açılır. Yazıların düzenlenebilir kalması için bilgisayarda Inter ve Inter Display kurulu olmalı.

Örnek haberler: `app/src/debug/java/com/ege/newswidget/StoreDemo.kt`. Yalnız debug derlemesinde ve emülatördeki işaret dosyasıyla açılır, Play paketine girmez.
