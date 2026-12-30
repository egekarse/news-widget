# Yayın başına izinler (haklar.json)

Gözet bir yayının fotoğraflarını, okuyucudaki tam metnini ve yapay zekâ özetini yeni sürüm beklemeden kapatabilir.
Android ve iPhone aynı dosyayı okur: `https://gozet.web.app/haklar.json` (kaynağı `hosting/public/haklar.json`).

```json
{
  "surum": 1,
  "yayinlar": {
    "ornekgazete": { "foto": false },
    "baskagazete": { "metin": false, "ozet": false }
  }
}
```

- **Anahtar:** yayının adından çıkan kısa ad: küçük harf, Türkçe harfler İngilizceye çevrilir (ç→c, ğ→g, ı→i, ö→o, ş→s, ü→u),
  harf ve rakam dışındaki her şey atılır, sondaki `com` ya da `comtr` düşer. "Sözcü" → `sozcu`, "NTV" → `ntv`,
  "Habertürk" → `haberturk`. Ajanslar: `aa`, `iha`, `dha`, `afp` (Android: `Gundem.sourceKey`).
- **Alanlar:** `foto` (haber fotoğrafı), `metin` (okuyucuda tam metin), `ozet` (yapay zekâ özeti). Yalnızca `false` bir şey
  değiştirir; yazılmayan alan izinli sayılır.
- **En katı kural kazanır:** AA, İHA, DHA ve AFP fotoğrafları dosya ne derse desin hiç gösterilmez. Uygulamadaki yayın
  listesinde `photos = false` olan yayının fotoğrafını dosya açamaz.
- **Okunamazsa:** uygulama son indirdiği kopyayla, hiç yoksa bu varsayılanlarla çalışır. Dosya en çok 6 saatte bir
  indirilir; kapatma en geç 6 saat ve bir yenileme sonra telefonlara yansır.
- **Fotoğraf yalnızca beslemeden:** sayfanın paylaşım görseli (og:image) ve sayfadaki resimler hiçbir yerde kullanılmaz.
  Kart, widget, okuyucu ve paylaşım hep aynı kuralı izler.
- **Tam metin yalnızca beslemeden:** yayının beslemesi haberin tamamını vermiyorsa okuyucu kısa açıklamayı ve
  "Haberin devamı sitede" düğmesini gösterir; sesli okuma o açıklamayı okur, yapay zekâ özeti çıkmaz.

Yayımlamak: `firebase deploy --only hosting` (Ege'nin adımı). Dosyayı değiştirmek sürüm gerektirmez.
