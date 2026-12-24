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
        Story("trafik", 9, listOf(
            "İstanbul'da trafik ışıkları yapay zekâya emanet",
            "Yapay zekâ İstanbul'un trafik ışıklarında: Bekleme süresi yarıya iniyor",
            "Uzmanlar temkinli: Yapay zekâ İstanbul'da trafik sorununu tek başına çözmez",
            "Kırmızı ışıkta beklemeye son: İstanbul'da trafik yapay zekâda",
            "İstanbul'un trafik ışıklarını yapay zekâ yönetecek"),
            listOf(
                "İstanbul'un en yoğun kavşaklarında trafik ışıklarının süresini artık yapay zekâ belirleyecek. Sistem, yoldaki araç sayısını kameralardan okuyup ışıkları anında ayarlıyor.",
                "Denemelerin yapıldığı kavşaklarda kırmızı ışıkta bekleme süresi neredeyse yarıya indi. Ambulans ve itfaiye yaklaştığında ışıklar güzergâh boyunca kendiliğinden yeşile dönüyor.",
                "Uzmanlar, uygulamanın olumlu olduğunu ama toplu taşıma büyümeden trafiğin kalıcı olarak rahatlamayacağını söylüyor.",
                "Sistemin bir yıl içinde bütün ana arterlere yayılması planlanıyor."),
            listOf(
                "Trafik ışıklarının süresi yoldaki yoğunluğa göre anında değişecek.",
                "Denemelerde kırmızı ışıkta bekleme süresi neredeyse yarıya indi.",
                "Uzmanlara göre kalıcı çözüm için toplu taşımanın da büyümesi gerekiyor.")),
        Story("milli-takim", 21, listOf(
            "Milli takım finalde: Uzatmada gelen gol turu getirdi",
            "Uzatmada gelen gol milli takımı finale taşıdı",
            "Milli takım finalde: Meydanlar sabaha kadar uyumadı",
            "Uzatmada bir gol yetti, milli takım finalde"),
            listOf("Milli takım, uzatmada bulduğu golle rakibini geçti ve adını finale yazdırdı.",
                "Normal süresi golsüz biten maçta düğümü uzatmanın son dakikasında gelen kafa golü çözdü. Bitiş düdüğüyle birlikte taraftarlar meydanlara akın etti.",
                "Final pazar akşamı oynanacak.")),
        Story("ruzgar", 38, listOf(
            "Elektrikte rüzgâr rekoru: Tüketimin yarısı karşılandı",
            "Rüzgâr rekor kırdı: Elektrik tüketiminin yarısı türbinlerden",
            "Rüzgâr türbinleri elektrik tüketiminin yarısını karşıladı",
            "Elektrikte yeni rekor: Tüketimin yarısı rüzgâr enerjisinden"),
            listOf("Rüzgâr santralleri, bir gün içinde tüketilen elektriğin yarısını tek başına karşıladı. Bu, şimdiye kadar ölçülen en yüksek pay.",
                "Üretim özellikle gece saatlerinde arttı. Kıyıdan açıkta kurulu türbinler gün boyunca tam kapasiteye yakın çalıştı, fazla elektrik depolama tesislerine aktarıldı.",
                "Enerji uzmanları, rekorun faturalara hemen yansımayacağını ama ithal yakıta duyulan ihtiyacı azaltacağını söylüyor.",
                "Yeni türbinler devreye girdikçe benzer günlerin sıklaşması bekleniyor. Bahar aylarında iki yeni sahada kurulum başlayacak.")),
        Story("ihracat", 47, listOf(
            "İhracatta yeni rekor: Limanlar gece gündüz çalışıyor",
            "Limanlar gece gündüz çalışıyor, ihracatta rekor geldi",
            "İhracatta rekor kırıldı: Limanlar gece gündüz dolu"),
            listOf("İhracatta aylık rekor kırıldı. Artan siparişlere yetişmek için limanlarda gece vardiyaları başladı.",
                "En büyük artış makine ve otomotivde görüldü. Nakliye şirketleri yeni seferler ekliyor.")),
        Story("ay", 55, listOf(
            "Ay'a iniş başarılı: İlk görüntüler Dünya'ya ulaştı",
            "Ay yüzeyine iniş başarılı, ilk görüntüler geldi",
            "Ay'dan ilk görüntüler geldi: Başarılı iniş canlı izlendi"),
            listOf("İnsansız uzay aracı Ay yüzeyine sorunsuz indi. Aracın gönderdiği ilk görüntüler, inişten yirmi dakika sonra Dünya'ya ulaştı.",
                "Karelerde aracın indiği düzlük ve ufuktaki tepeler görülüyor. Kontrol merkezi, güneş panellerinin açıldığını ve bütün sistemlerin çalıştığını duyurdu.",
                "Araç iki hafta boyunca yüzeyden örnek toplayacak ve toprağın altında buz arayacak. Bulgular, Ay'da kurulacak ilk üssün yerini belirlemeye yardım edecek.",
                "Bir sonraki görevde toplanan örneklerin Dünya'ya getirilmesi planlanıyor.")),
        Story("sis", 64, listOf(
            "Yoğun sis: Boğaz gemi trafiğine kapatıldı",
            "Boğaz yoğun sis nedeniyle gemi trafiğine kapatıldı",
            "Boğaz'da yoğun sis: Gemi trafiği durduruldu, vapurlar iskelede"),
            listOf("Boğaz, sabah saatlerinde bastıran yoğun sis nedeniyle gemi trafiğine çift yönlü kapatıldı.",
                "Görüş mesafesinin yer yer yüz metrenin altına düştüğü Boğaz'da vapur seferlerine de ara verildi. Sisin öğleden sonra dağılması bekleniyor.")),
        Story("kar", 96, listOf(
            "Bu kış bol kar yağacak: Uzmanlar tahminini yeniledi",
            "Uzmanlar kış tahminini yeniledi: Bol kar yağacak"),
            listOf("Uzmanlar uzun dönem tahminini yeniledi. Yeni haritalara göre kış, son yılların en karlı mevsimi olacak.",
                "Kar yağışının iç kesimlerden başlayıp kıyı kentlerine yayılması bekleniyor.")),
        Story("batarya", 128, listOf(
            "Elektrikli otomobilde 10 dakikada tam şarj dönemi",
            "Elektrikli otomobil 10 dakikada şarj oldu"),
            listOf("Yeni nesil batarya, elektrikli bir otomobili on dakikada tam şarj etti.",
                "Araştırmacılar, bataryanın iki yıl içinde seri üretime geçeceğini söylüyor.")),
    )

    private fun articles(i: Int, s: Story, now: Long) = s.titles.mapIndexed { j, title ->
        Article(title, "$HOST${s.slug}-$j", outlets[(i + j) % outlets.size], now - (s.minutes + j * 6) * 60_000L,
            summary = s.body.first(), image = IMG + s.slug + ".jpg")
    }

    fun groups(): List<List<Article>> { val now = System.currentTimeMillis(); return stories.mapIndexed { i, s -> articles(i, s, now) } }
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
