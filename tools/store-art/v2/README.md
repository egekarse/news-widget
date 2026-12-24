# Gözet mağaza seti v2

Google Play için sekiz ekran görseli, öne çıkan grafik ve simge. Kampanyanın adı: **Editorial Contrast**.

## Tasarım kararları

- **Tek vurgu, tek fikir.** Slogan "Gündemin özü." Sondaki nokta "öz"ün kendisi, bu yüzden her başlıkta yalnız son noktalama Kiremit renginde. Başka yerde renkli vurgu yok.
- **Sola hizalı, büyük başlık.** Inter Display SemiBold. Rakip haber uygulamalarının çoğu ortalı başlık ve telefon çerçevesi kullanıyor. Gözet mağaza listesinde bu yüzden ayrışıyor.
- **Çerçeve yok.** Açık ekranlar krem zeminde kâğıt gibi duruyor. Koyu ekranlarda uygulamanın kendi zemini de #111317, ekran zemine karışıyor.
- **Fotoğraf haberin kendisi.** 1. görselin gökyüzü akıştaki ilk haberin, 5. görselin denizi oynatıcıdaki haberin fotoğrafı.
- **Ritim.** Gece mavisi, kuzey ışığı, krem, obsidyen, açık gökyüzü, obsidyen, krem, obsidyen. Yan yana iki görsel aynı zeminde değil.
- **Dürüst ekran.** Bütün arayüzler Android uygulamasının emülatörden alınmış gerçek ekranları. Haberler ve yayın adları örnek, görsellerde "Örnek içerik" yazıyor.

## Neden C yönü

| | A Editorial Cream | B Obsidian Premium | C Editorial Contrast |
|---|---|---|---|
| Kalite | Zarif, sakin | Güçlü, sinematik | En zengin, fotoğraf haberi anlatıyor |
| Mağaza boyutunda okunurluk | Çok iyi | Çok iyi | Çok iyi, zemin değişimi görselleri ayırıyor |
| Marka uyumu | Çok iyi | Çok iyi | Çok iyi, üç renk de kullanılıyor |
| Faydanın anlaşılması | İyi | İyi | En iyi, haber ve arayüz aynı karede |
| Risk | Rakiplerin krem setlerine benziyor | Google öne çıkan grafikte siyah ve koyu gri zemini önermiyor | Fotoğraf seçimi özen istiyor |

C, haber uygulaması olduğunu ilk bakışta anlattığı ve sekiz görselde kendini tekrar etmediği için seçildi.

## Play kurallarıyla ilgili seçimler

- Öne çıkan grafiğin zemini obsidyen değil, gece mavisi fotoğraf. Google beyaz, siyah ve koyu griden kaçınmayı öneriyor. Telefon çizimi de yok.
- "En iyi", "yeni", "ücretsiz", "indir" gibi sözler, ödül, puan ve sayı yok. Başlık alanı her görselin yüzde 20'sinin altında.
- Uygulamanın verdiği sözler gerçek özelliklerle sınırlı. Bildirim görseli hiçbir gelişmenin kaçmayacağını söylemiyor.

## Yeniden üretmek

1. Ekranlar: `scripts/store-shots-v2.sh` ya da `app/src/debug` değişince "Store screens v2" iş akışı `store/visuals-v2` dalında kendiliğinden çalışır ve PNG'leri `store-v2-shots` dalına koyar. Hiçbir şey yayımlamaz.
2. Fotoğraflar: `photos.json` değişince "Store photos" iş akışı dosyaları ve lisans sayfalarını `store-v2-photos` dalına koyar.
3. `npm i sharp @resvg/resvg-js` ve Inter yazı tipi (`INTER_DIR`, varsayılan `/usr/share/fonts/opentype/inter`).
4. `node build.mjs EKRANLAR FOTOGRAFLAR CIKTI` (`yonler` yalnız üç yönü, `set` yalnız nihai seti üretir).
5. Simge marka kitindeki `play-simge-512.png` dosyasının kendisidir. `node icon.mjs icon-512.png` aynısını onaylı vektörden üretir.
6. Genel bakışlar: `python3 overview.py CIKTI SIMGE.png KLASOR`. Hepsini denetleyip paketlemek: `bash pack.sh EKRANLAR FOTOGRAFLAR SIMGE.png CALISMA HEDEF`.

Metinler ve alternatif metinler `metinler.json` içinde. Her görsel önce SVG olarak yazılır, `svg/` klasöründeki dosyalar Figma, Illustrator ve Inkscape'te açılır. Yazıların düzenlenebilir kalması için bilgisayarda Inter ve Inter Display kurulu olmalı.

Örnek haberler: `app/src/debug/java/com/ege/newswidget/StoreDemo.kt`. Yalnız debug derlemesinde ve emülatördeki işaret dosyasıyla açılır, Play paketine girmez.
