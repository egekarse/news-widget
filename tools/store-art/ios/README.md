# App Store görselleri

Android'in v3 mağaza setinin (`store/visuals-v2` dalı, `tools/store-art/v2`) iPhone karşılığı: aynı sekiz başlık, aynı zeminler, aynı örnek haberler ve fotoğraflar. Ekranların hepsi iPhone uygulamasının simülatörden alınmış gerçek ekranlarıdır. Çerçeve yoktur.

1. **Ekranlar:** Commit mesajında `[set:magaza] [skip widget]` sekiz ekranı ve widget'ı, `[set:magazases] [skip widget]` oynatıcıyı çeker (iPhone 17, 1206 × 2622). Haberler `ios/Shared/StoreDemoTurkiye.swift` içinde, yalnız debug derlemesinde. `magaza-oynatici-2.png` dosyasını `magaza-oynatici-acik.png` adıyla koy.
2. **Zeminler:** `store/visuals-v2` dalındaki `grade.py` ile aynı fotoğraflardan üretilir (`trafik`, `kumul`, `ruzgar`, `ay`).
3. **Kurmak:** `npm i sharp @resvg/resvg-js`, sonra `node build.mjs EKRANLAR ZEMINLER CIKTI` ve `python3 overview.py CIKTI genel.png`. Çıktı 1320 × 2868, saydamlıksız PNG (App Store Connect'in 6,9 inç ölçüsü).

Kesimler ekranlardan ölçüldü. Yeni çekimde `build.mjs` içindeki noktalara yeniden bak. Fotoğraf lisansları: `store/visuals-v2`, `tools/store-art/v2/LISANSLAR.md`. `yol` (trafik haberi: 1, 2 ve 3. görsel) ile `kumul` (2. görselin zemini) fotoğraflarının Commons'taki lisans incelemesi beklemede.
