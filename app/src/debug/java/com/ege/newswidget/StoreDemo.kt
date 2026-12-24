package com.ege.newswidget

/**
 * Invented Turkish stories and outlets for the store pictures, with licensed photos
 * (public domain and CC0, listed in tools/store-art/v2/photos.json and the licence file beside it).
 * Debug source set only. No real outlet, person or institution is quoted.
 */
internal object StoreDemo : DemoContent {
    const val IMG = "https://raw.githubusercontent.com/egekarse/news-widget/store/visuals-v2/docs/store-demo/photo/"
    private const val HOST = "https://ornek.gozet.web.app/"
    private val outlets = listOf("Yelkovan Bülteni", "Mavi Satır", "Ihlamur Defteri", "Rıhtım Sayfası", "Poyraz Bülteni")

    private class Story(val slug: String, val minutes: Int, val titles: List<String>, val body: List<String>, val summary: List<String> = emptyList())

    private val stories = listOf(
        Story("gozlemevi", 9, listOf(
            "Gözlemevi kış gecelerinde ziyaretçilere kapılarını açıyor",
            "Kış gecelerinde gözlemevi ziyareti: Yanına kalın mont al",
            "Gözlemevi ziyaretçileri kış gecelerinde Satürn'ü izleyecek",
            "Gözlemevinde kış geceleri başlıyor, ziyaretçiler teleskop başına",
            "Teleskoplar halka açılıyor: Gözlemevi geceleri ziyaret edilecek"),
            listOf(
                "Şehrin yakınındaki gözlemevi, kış boyunca her cumartesi gecesi ziyaretçilere kapılarını açıyor. Katılımcılar uzmanlar eşliğinde teleskopla gökyüzünü izleyebilecek.",
                "Programda önce kısa bir sunum yapılıyor, ardından büyük teleskobun bulunduğu kubbeye geçiliyor. Hava açık olursa Satürn'ün halkaları ve Jüpiter'in uyduları görülebiliyor.",
                "Her gece en fazla kırk kişi ağırlanacak. Kayıtlar gözlemevinin internet sitesinden yapılıyor, on yaşından küçükler bir yetişkinle katılabiliyor.",
                "Yetkililer, kubbenin içi ısıtılmadığı için ziyaretçilere kalın giyinmelerini öneriyor. Bulutlu gecelerde program bir hafta ileri alınacak."),
            listOf(
                "Gözlemevi kış boyunca her cumartesi gecesi ziyarete açık.",
                "Hava açıksa Satürn'ün halkaları ve Jüpiter'in uyduları teleskopla görülebiliyor.",
                "Her gece en fazla 40 kişi katılabiliyor, kayıtlar internet sitesinden yapılıyor.")),
        Story("balon", 21, listOf(
            "Kapadokya'da balonlar karlı vadilerin üzerinde yükseldi",
            "Karlı vadiler üzerinde balon turu: Kapadokya beyaza büründü",
            "Kapadokya'da vadiler beyazladı, balonlar karlı tepeleri aştı",
            "Balonlar karlı Kapadokya vadilerinde gün doğumunu bekledi"),
            listOf("Kapadokya'da sabahın ilk ışıklarıyla havalanan balonlar, karla kaplı vadilerin üzerinde süzüldü.",
                "Rüzgârın hafif olduğu saatlerde yapılan turlarda peribacaları beyaz örtünün altında kaldı. Fotoğraf meraklıları kareler için tepelerde yer tuttu.",
                "Turlar hava koşullarına göre her sabah yeniden planlanıyor.")),
        Story("ruzgar", 38, listOf(
            "Deniz üstü rüzgâr santrali günlük üretim rekoru kırdı",
            "Deniz üstü rüzgârdan günlük elektrik üretiminde rekor",
            "Rüzgâr santralinde günlük rekor: Bir şehre yetecek üretim",
            "Rüzgâr santrali deniz üstünde günlük üretimini ikiye katladı"),
            listOf("Kıyıdan açıkta kurulu rüzgâr santrali, bir günde şimdiye kadarki en yüksek üretimine ulaştı.",
                "Santralin türbinleri gün boyunca tam kapasiteye yakın çalıştı. Üretilen elektrik deniz altı kablolarıyla şebekeye aktarıldı.",
                "Mühendisler, kış aylarında benzer günlerin artmasını bekliyor.")),
        Story("kaplumbaga", 55, listOf(
            "Deniz kaplumbağaları korunan koylara geri dönüyor",
            "Korunan koylarda deniz kaplumbağası sayısı artıyor",
            "Deniz kaplumbağaları için korunan koylar genişliyor"),
            listOf("Yıllardır korunan koylarda yapılan sayımlar, deniz kaplumbağalarının bölgeye geri döndüğünü gösteriyor.",
                "Dalgıçlar bu yıl resiflerin çevresinde geçen yıldan daha çok kaplumbağa gördü. Araştırmacılar, deniz çayırlarının yeniden yayılmasını bu artışın ana nedeni sayıyor.",
                "Koylarda tekne hızı sınırlı tutuluyor ve demirleme yalnızca belirlenen noktalarda yapılıyor. Kıyıdaki ışıklar da yavruların yönünü şaşırmaması için geceleri kısılıyor.",
                "Ekipler sayımı ilkbaharda tekrarlayacak. Sonuçlar, yeni koruma alanlarının sınırları çizilirken kullanılacak.")),
        Story("kuzey-isiklari", 74, listOf(
            "Kuzey ışıkları göl kıyısında geceyi renklendirdi",
            "Kuzey ışıkları göl kıyısında bütün gece göründü",
            "Göl kıyısında kuzey ışıkları nöbeti"),
            listOf("Kuzey ışıkları, göl kıyısında toplanan gökyüzü meraklılarına yeşil ve mor tonlarda bir gece yaşattı.",
                "Işıklar suyun yüzeyine de yansıdı. Gözlemciler, açık havanın ve şehir ışıklarından uzaklığın görüntüyü belirginleştirdiğini söyledi.")),
        Story("kutuphane", 96, listOf(
            "Tarihi kütüphane gece yarısına kadar açık kalacak",
            "Tarihi kütüphanenin okuma salonu gece yarısına kadar açık"),
            listOf("Tarihi kütüphanenin okuma salonu, sınav dönemi boyunca gece yarısına kadar açık kalacak.")),
        Story("gece", 128, listOf(
            "Uzaydan çekilen fotoğraf şehirlerin gece ışıklarını gösterdi",
            "Şehirlerin gece ışıkları uzaydan çekilen fotoğrafta"),
            listOf("Yörüngeden çekilen bir gece fotoğrafı, kıyı boyunca uzanan şehirlerin ışıklarını tek karede topladı.")),
        Story("flamingo", 160, listOf(
            "Flamingolar sulak alana bu yıl erken geldi",
            "Sulak alanda flamingolar bu yıl erken göründü"),
            listOf("Flamingolar sulak alana geçen yıldan iki hafta önce ulaştı.")),
        Story("merdiven", 205, listOf(
            "Yüz yıllık sarmal merdiven aslına uygun onarıldı",
            "Sarmal merdivenin onarımı bitti: Yüz yıllık basamaklar yerinde"),
            listOf("Yüz yıllık sarmal merdivenin onarımı tamamlandı.")),
    )

    private fun articles(i: Int, s: Story, now: Long) = s.titles.mapIndexed { j, title ->
        Article(title, "$HOST${s.slug}-$j", outlets[(i + j) % outlets.size], now - (s.minutes + j * 6) * 60_000L,
            summary = s.body.first(), image = IMG + s.slug + ".jpg")
    }

    fun groups(): List<List<Article>> { val now = System.currentTimeMillis(); return stories.mapIndexed { i, s -> articles(i, s, now) } }
    fun leads() = groups().map { it.first() }
    fun lead(slug: String) = groups()[stories.indexOfFirst { it.slug == slug }].first()

    override fun feed(): List<Article> = groups().flatten()

    private fun story(link: String) = link.takeIf { it.startsWith(HOST) }?.removePrefix(HOST)?.substringBeforeLast('-')
        ?.let { slug -> stories.firstOrNull { it.slug == slug } }

    override fun text(link: String): ReadResult.Text? = story(link)?.let { s ->
        ReadResult.Text(listOf(Block.Img(IMG + s.slug + ".jpg")) + s.body.map { Block.Para(it) })
    }

    override fun summary(link: String): String? = story(link)?.let { s ->
        s.summary.ifEmpty { s.body.take(3) }.joinToString("\n") { "• $it" }
    }
}
