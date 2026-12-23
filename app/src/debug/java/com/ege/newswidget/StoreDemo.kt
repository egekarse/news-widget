package com.ege.newswidget

/** Invented Turkish stories, outlets and plain drawn pictures for the store screenshots. */
internal object StoreDemo : DemoContent {
    private const val IMG = "https://raw.githubusercontent.com/egekarse/news-widget/main/docs/store-demo/img/"
    private const val HOST = "https://ornek.gozet.web.app/"
    private val outlets = listOf("Kent Postası", "Günlük Bülten", "Haber Masası", "Yeni Satır", "Ortak Gazete")

    private class Story(val slug: String, val image: String, val minutes: Int, val titles: List<String>, val summary: String)

    private val stories = listOf(
        Story("ruzgar", "ruzgar", 12, listOf(
            "Rüzgârdan elektrik üretiminde yeni rekor",
            "Rüzgâr santralleri dün tüketimin üçte birini karşıladı",
            "Rüzgâr enerjisinde günlük üretim rekoru kırıldı"),
            "Rüzgâr santralleri dün günlük üretimde yeni bir rekor kırdı."),
        Story("tren", "tren", 34, listOf(
            "Hızlı tren hattında sefer sayısı artırılıyor",
            "Hızlı trende ocak ayından itibaren ek seferler",
            "Hızlı tren seferleri günde 12'ye çıkıyor"),
            "Hızlı tren hattında günlük sefer sayısı ocak ayından itibaren artıyor."),
        Story("kopru", "kopru", 58, listOf(
            "Köprüdeki bakım çalışması hafta sonu tamamlanıyor",
            "Köprü bakımında sona gelindi: şeritler pazartesi açılıyor"),
            "Köprüdeki bakım çalışması hafta sonu bitiyor."),
        Story("gunes", "gunes", 75, listOf(
            "Çatı tipi güneş panellerine başvuru süresi uzatıldı",
            "Güneş paneli desteğinde başvurular şubat sonuna kadar sürecek",
            "Çatıya güneş paneli kuracaklara ek süre"),
            "Çatı tipi güneş paneli desteğine başvuru süresi uzatıldı."),
        Story("kitap", "kitap", 96, listOf(
            "Şehir kütüphaneleri hafta sonu gece yarısına kadar açık",
            "Kütüphanelerde sınav dönemi için uzun çalışma saatleri"),
            "Şehir kütüphaneleri sınav dönemi boyunca geç saate kadar açık kalacak."),
        Story("uydu", "uydu", 130, listOf(
            "Yeni hava gözlem uydusu yörüngeye yerleşti",
            "Hava tahminlerini iyileştirecek uydu görevine başladı",
            "Gözlem uydusundan ilk görüntüler geldi"),
            "Yeni hava gözlem uydusu yörüngesine yerleşti ve ilk görüntüleri gönderdi."),
        Story("gol", "gol", 160, listOf(
            "Göl kıyısındaki yürüyüş yolu yeniden ziyarete açıldı",
            "Yenilenen göl kıyısı yürüyüş yolu ziyaretçilerini bekliyor"),
            "Göl kıyısındaki yürüyüş yolu yenilenerek yeniden açıldı."),
        Story("saha", "saha", 190, listOf(
            "Haftanın maçında üç gol, iki kırmızı kart",
            "Derbide gol düellosu: maç 2-1 bitti"),
            "Haftanın maçı 2-1 sona erdi."),
        Story("fener", "fener", 230, listOf(
            "Kıyıdaki tarihi deniz feneri müze olarak açılıyor",
            "Tarihi fener restorasyonun ardından ziyarete açılacak"),
            "Kıyıdaki tarihi deniz feneri restorasyonun ardından müze oluyor."),
        Story("sehir", "sehir", 270, listOf(
            "Akıllı ulaşım kartında aktarmalar ücretsiz oluyor",
            "Toplu taşımada 60 dakika içindeki aktarmalar ücretsiz"),
            "Toplu taşımada 60 dakika içindeki aktarmalar ücretsiz oluyor."),
    )

    override fun feed(): List<Article> {
        val now = System.currentTimeMillis()
        return stories.flatMapIndexed { i, s ->
            s.titles.mapIndexed { j, title ->
                Article(title, "$HOST${s.slug}-$j", outlets[(i + j) % outlets.size], now - (s.minutes + j * 7) * 60_000L,
                    summary = s.summary, image = IMG + s.image + ".jpg")
            }
        }
    }

    private val body = mapOf(
        "ruzgar" to listOf(
            "Rüzgâr santralleri dün gün boyunca toplam elektrik tüketiminin üçte birini karşılayarak yeni bir günlük üretim rekoru kırdı.",
            "Kuvvetli ve kesintisiz esen rüzgâr, kıyı bölgelerindeki santrallerin neredeyse tam kapasiteyle çalışmasını sağladı. Önceki rekor geçen yılın şubat ayında kırılmıştı.",
            "Enerji uzmanları, yeni kurulan türbinlerin ve iletim hatlarındaki iyileştirmelerin bu sonuçta önemli rol oynadığını belirtiyor. Şebekeye verilen fazla elektrik, depolama tesislerinde biriktirildi.",
            "Önümüzdeki yıl devreye girmesi planlanan yeni santrallerle rüzgârın toplam üretimdeki payının daha da artması bekleniyor.",
        ),
    )

    override fun text(link: String): ReadResult.Text? {
        if (!link.startsWith(HOST)) return null
        val slug = link.removePrefix(HOST).substringBeforeLast('-')
        val story = stories.firstOrNull { it.slug == slug } ?: return null
        val paragraphs = body[slug] ?: listOf(
            story.summary,
            "Yetkililer, çalışmanın planlandığı gibi ilerlediğini ve vatandaşların günlük yaşamını en az düzeyde etkileyeceğini açıkladı.",
            "Ayrıntılı takvim ve değişiklikler önümüzdeki günlerde duyurulacak. Konuyla ilgili gelişmeler takip edilecek.",
        )
        return ReadResult.Text(listOf(Block.Img(IMG + story.image + ".jpg")) + paragraphs.map { Block.Para(it) })
    }

    override fun summary(link: String): String? = when {
        !link.startsWith(HOST) -> null
        link.contains("ruzgar") -> "• Rüzgâr santralleri dün tüketimin üçte birini karşılayarak günlük üretim rekoru kırdı.\n" +
            "• Önceki rekor geçen yılın şubat ayında kırılmıştı.\n" +
            "• Uzmanlar yeni türbinlerin ve iletim hatlarındaki iyileştirmelerin etkili olduğunu söylüyor."
        else -> text(link)?.blocks?.filterIsInstance<Block.Para>()?.take(3)?.joinToString("\n") { "• " + it.text }
    }
}
