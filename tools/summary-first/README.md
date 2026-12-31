# Özet odaklı Android denemesi

Bu dalda kartlar mevcut kişiselleştirme sırasını korur ve özeti doğrudan açar. Girdi, aynı olay için en fazla dört ayrı yayının RSS başlığı ve kısa açıklamasıdır. Özet, mevcut Gemini entegrasyonuyla üretilir. Kaynak düğmeleri yayıncının haberine gider. Paylaşım mevcut haber bağlantısını kullanır. Bu bağlantının kaynak kümesini karşı cihazda yeniden kurması henüz uygulanmadı.

Görünür akışların ilk iki olayı önceden denenir. Ön üretim süreç başına 12 denemeyle sınırlıdır. Hazır sonuç bellekten gelir. Mevcut ortak önbellek aynı olay girdisi ve dil için kullanılır. Küme değişirse yeni bir üretim yapılabilir.

`adb logcat -s GozetSummary:I` çıktısında okuyucu ve özet kare süreleri, bellek isabetleri ve çözümleme süreleri bulunur. Gemini modelinin toplam süresini ve faturalanabilir tokenlarını ayrı ölçmek için yetkili bir Gemini API anahtarını ortamda `GEMINI_API_KEY` olarak tanımlayıp `python3 benchmark.py ornek-kaynaklar.txt --runs 5` çalıştırın. Örnek girdiler kurgudur. Elde edilen maliyet liste fiyatı üzerinden hesaplanır.

Debug APK, Gözet Deneme adıyla ayrı paket kimliği kullanır. Firebase canlı erişimi test ortamında ayrıca doğrulanmalıdır.
